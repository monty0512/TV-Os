package com.jhonatan.tvos.system

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import com.jhonatan.tvos.MainActivity
import kotlin.math.abs

/**
 * Puntero que mueve el móvil. Lo dibuja el servicio de accesibilidad encima de cualquier app.
 * Todo se llama en el hilo principal.
 *
 * El clic prueba, en orden: la propia pantalla de TV-Os, el elemento pulsable bajo el cursor y un toque simulado.
 * Muchas TV ignoran el toque simulado, por eso va el último.
 */
class TvPointer(private val service: AccessibilityService) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private val screen = Point().also { @Suppress("DEPRECATION") windows.defaultDisplay.getRealSize(it) }
    private val scale = screen.x / BASE_WIDTH

    private var view: View? = null
    private val params = WindowManager.LayoutParams(
        (SIZE * scale).toInt(), (SIZE * scale).toInt(),
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    // Destino y lo ya dibujado: el cursor alcanza el destino en unos fotogramas y disimula los huecos de la Wi-Fi.
    var x = screen.x / 2f
        private set
    var y = screen.y / 2f
        private set
    private var drawnX = x
    private var drawnY = y
    private var moving = false
    private var hovering: MainActivity? = null

    private val hideLater = Runnable { hide() }
    private val frame = Choreographer.FrameCallback { step() }

    /** Desplaza el cursor; las distancias son píxeles de una pantalla de 1920 × 1080. */
    fun move(dx: Int, dy: Int): Boolean {
        if (!show()) return false
        x = (x + dx * scale).coerceIn(0f, screen.x - 1f)
        y = (y + dy * scale).coerceIn(0f, screen.y - 1f)
        if (!moving) {
            moving = true
            Choreographer.getInstance().postFrameCallback(frame)
        }
        hover()
        return true
    }

    private fun step() {
        val v = view
        if (v == null) {
            moving = false
            return
        }
        val near = abs(x - drawnX) < 1f && abs(y - drawnY) < 1f
        drawnX = if (near) x else drawnX + (x - drawnX) * EASE
        drawnY = if (near) y else drawnY + (y - drawnY) * EASE
        place()
        runCatching { windows.updateViewLayout(v, params) }
        moving = !near
        if (moving) Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun place() {
        params.x = (drawnX - TIP * scale).toInt()
        params.y = (drawnY - TIP * scale).toInt()
    }

    private fun show(): Boolean {
        val v = view ?: Arrow(service, scale).also { fresh ->
            drawnX = x
            drawnY = y
            place()
            runCatching { windows.addView(fresh, params) }.onFailure {
                Log.w(TAG, "puntero: ${it.javaClass.simpleName} ${it.message}")
                return false
            }
            view = fresh
        }
        v.removeCallbacks(hideLater)
        v.postDelayed(hideLater, HIDE_MS)
        return true
    }

    fun hide() {
        val v = view ?: return
        view = null
        v.removeCallbacks(hideLater)
        Choreographer.getInstance().removeFrameCallback(frame)
        moving = false
        hovering?.let { send(it, MotionEvent.ACTION_HOVER_EXIT) }
        hovering = null
        runCatching { windows.removeView(v) }
    }

    /** En TV-Os, lo que queda bajo el cursor toma el foco, como en el boceto. */
    private fun hover() {
        val own = MainActivity.onTop()
        val before = hovering
        if (before != null && before !== own) send(before, MotionEvent.ACTION_HOVER_EXIT)
        hovering = own
        if (own != null) send(own, if (before === own) MotionEvent.ACTION_HOVER_MOVE else MotionEvent.ACTION_HOVER_ENTER)
    }

    /** Pulsa bajo el cursor. Devuelve por qué vía, o null si no hay ninguna. */
    fun click(): String? {
        if (!show()) return null
        MainActivity.onTop()?.let { own ->
            // Compose no necesita los eventos de roce mientras se pulsa.
            send(own, MotionEvent.ACTION_HOVER_EXIT)
            val at = SystemClock.uptimeMillis()
            send(own, MotionEvent.ACTION_DOWN, at)
            send(own, MotionEvent.ACTION_UP, at)
            hovering = null
            return "tvos"
        }
        if (root()?.let { target(it, x.toInt(), y.toInt()) }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return "elemento"
        val tap = Path().apply { moveTo(x, y) }
        return if (gesture(tap, TAP_MS)) "toque" else null
    }

    /** Pasos positivos enseñan lo que está más abajo. */
    fun scroll(steps: Int): Boolean {
        if (steps == 0) return true
        if (!show()) return false
        MainActivity.onTop()?.let { own ->
            send(own, MotionEvent.ACTION_SCROLL, wheel = -steps.toFloat())
            return true
        }
        val action = if (steps > 0) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        if (root()?.let { target(it, x.toInt(), y.toInt(), scroll = true) }?.performAction(action) == true) return true
        val to = (y - steps * SCROLL_STEP * scale).coerceIn(1f, screen.y - 2f)
        return gesture(Path().apply { moveTo(x, y); lineTo(x, to) }, SCROLL_MS)
    }

    private fun root(): AccessibilityNodeInfo? = runCatching { service.rootInActiveWindow }.getOrNull()

    private fun gesture(path: Path, ms: Long): Boolean = runCatching {
        service.dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build(), null, null)
    }.getOrDefault(false)

    private fun send(to: MainActivity, action: Int, downAt: Long = SystemClock.uptimeMillis(), wheel: Float = 0f) {
        val touch = action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = if (touch) MotionEvent.TOOL_TYPE_FINGER else MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            this.x = this@TvPointer.x
            this.y = this@TvPointer.y
            pressure = 1f
            setAxisValue(MotionEvent.AXIS_VSCROLL, wheel)
        })
        val event = MotionEvent.obtain(
            downAt, SystemClock.uptimeMillis(), action, 1, props, coords, 0, 0, 1f, 1f, 0, 0,
            if (touch) InputDevice.SOURCE_TOUCHSCREEN else InputDevice.SOURCE_MOUSE, 0,
        )
        // Directo a la ventana: no pasa por el modo táctil de Android, que quitaría el foco del mando.
        runCatching { to.window.decorView.let { if (touch) it.dispatchTouchEvent(event) else it.dispatchGenericMotionEvent(event) } }
        event.recycle()
    }

    /** Flecha blanca con borde oscuro, como en el boceto. */
    private class Arrow(context: Context, private val scale: Float) : View(context) {
        private val shape = Path().apply {
            moveTo(0f, 0f); lineTo(12f, 54f); lineTo(25f, 33f); lineTo(49f, 32f); close()
            offset(TIP, TIP)
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0x10, 0x11, 0x14)
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeJoin = Paint.Join.ROUND
        }

        override fun onDraw(canvas: Canvas) {
            canvas.scale(scale, scale)
            canvas.drawPath(shape, fill)
            canvas.drawPath(shape, edge)
        }
    }

    companion object {
        private const val TAG = "TvOs"
        const val BASE_WIDTH = 1920f
        private const val SIZE = 62f
        private const val TIP = 4f
        private const val EASE = 0.55f
        const val HIDE_MS = 5_000L
        private const val TAP_MS = 60L
        private const val SCROLL_MS = 180L
        private const val SCROLL_STEP = 160f
        private const val MAX_NODES = 1_500

        /**
         * El elemento pulsable (o desplazable) más pequeño que contiene el punto.
         * Uno que ocupa casi toda la pantalla no dice qué se quiso pulsar: se deja al toque simulado.
         */
        internal fun target(root: AccessibilityNodeInfo, x: Int, y: Int, scroll: Boolean = false): AccessibilityNodeInfo? {
            val box = Rect()
            root.getBoundsInScreen(box)
            val limit = if (scroll) Long.MAX_VALUE else box.width().toLong() * box.height() * 6 / 10
            var best: AccessibilityNodeInfo? = null
            var bestArea = Long.MAX_VALUE
            var left = MAX_NODES
            val queue = ArrayDeque(listOf(root))
            while (queue.isNotEmpty() && left-- > 0) {
                val node = queue.removeFirst()
                node.getBoundsInScreen(box)
                val inside = box.contains(x, y)
                val area = box.width().toLong() * box.height()
                if (inside && node.isEnabled && node.isVisibleToUser && area <= bestArea && area <= limit && (if (scroll) node.isScrollable else node.isClickable)) {
                    best = node
                    bestArea = area
                }
                // Solo se baja por lo que contiene el punto; una caja vacía no dice nada de sus hijos.
                if (inside || node === root || box.isEmpty) for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
            }
            return best
        }
    }
}

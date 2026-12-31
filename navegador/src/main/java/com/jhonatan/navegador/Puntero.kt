package com.jhonatan.navegador

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import org.json.JSONObject
import kotlin.math.abs

/**
 * Puntero que se mueve con las flechas. Un toque salta al enlace más cercano en esa dirección;
 * mantener la flecha lo mueve libre, y en el borde desplaza la página.
 */
class Puntero(c: Context, private val web: () -> WebView?, private val subirAlTope: () -> Unit) : View(c), Choreographer.FrameCallback {
    private var x = -1f
    private var y = -1f
    private var dx = 0
    private var dy = 0
    private var desde = 0L
    private var cuadro = 0L
    private var libre = false
    private var enTope = 0L
    private var ultimoHover = 0L
    private var anillo: RectF? = null
    private var pedido = 0
    /** La página sigue al elemento marcado y avisa si se mueve. */
    private var anclado = false
    private val forma = Path().apply {
        val e = c.dp(1).toFloat()
        moveTo(0f, 0f); lineTo(0f, 24 * e); lineTo(6.5f * e, 18.5f * e); lineTo(11 * e, 28 * e)
        lineTo(15.5f * e, 26 * e); lineTo(11 * e, 16.5f * e); lineTo(19 * e, 16.5f * e); close()
    }
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111111"); style = Paint.Style.STROKE; strokeWidth = c.dp(2).toFloat(); strokeJoin = Paint.Join.ROUND
    }
    private val marca = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.acento; style = Paint.Style.STROKE; strokeWidth = c.dp(3).toFloat() }

    init {
        isFocusable = false
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (x < 0 && w > 0) {
            x = w / 2f
            y = h * 0.4f
        }
    }

    override fun onDraw(c: Canvas) {
        anillo?.let {
            val r = dp(8).toFloat()
            c.drawRoundRect(it, r, r, marca)
        }
        c.save()
        c.translate(x, y)
        c.drawPath(forma, relleno)
        c.drawPath(forma, borde)
        c.restore()
    }

    /** true si la tecla era para el puntero. */
    fun tecla(e: KeyEvent): Boolean {
        val (hx, hy) = when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> -1 to 0
            KeyEvent.KEYCODE_DPAD_RIGHT -> 1 to 0
            KeyEvent.KEYCODE_DPAD_UP -> 0 to -1
            KeyEvent.KEYCODE_DPAD_DOWN -> 0 to 1
            else -> return false
        }
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (e.repeatCount == 0) {
                dx = hx
                dy = hy
                desde = SystemClock.uptimeMillis()
                libre = false
                enTope = 0
                pedido++
                pantalla.removeCallbacks(quieto)
                Choreographer.getInstance().removeFrameCallback(this)
                Choreographer.getInstance().postFrameCallback(this)
            }
        } else if (hx == dx && hy == dy) {
            parar()
            if (libre) descansar() else saltar(hx, hy)
        }
        return true
    }

    fun parar() {
        dx = 0
        dy = 0
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(t: Long) {
        if (dx == 0 && dy == 0) return
        val ahora = SystemClock.uptimeMillis()
        val lleva = ahora - desde
        if (lleva >= TOQUE_MS) {
            if (!libre) {
                libre = true
                soltar()
                cuadro = t
            }
            val seg = ((t - cuadro) / 1e9f).coerceIn(0f, 0.05f)
            // Empieza despacio y acelera, para poder afinar.
            val v = dp(220 + minOf(lleva - TOQUE_MS, 900L).toFloat() * 0.65f) * seg
            mover(dx * v, dy * v, seg, ahora)
        }
        cuadro = t
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun mover(mx: Float, my: Float, seg: Float, ahora: Long) {
        val m = dp(2).toFloat()
        val ny = y + my
        x = (x + mx).coerceIn(m, width - m - dp(8))
        val baja = ny > height - dp(24) && my > 0
        val sube = ny < m && my < 0
        y = ny.coerceIn(m, height - dp(24).toFloat())
        if (baja) rueda(-6f * seg)
        if (sube) {
            rueda(6f * seg)
            if (enTope == 0L) enTope = ahora
            if (ahora - enTope > 350) {
                enTope = ahora
                js("hayArriba(${fx()},${fy()})") { if (it != "true" && dy < 0) { parar(); subirAlTope() } }
            }
        }
        if (ahora - ultimoHover > 120) {
            ultimoHover = ahora
            hover()
        }
        invalidate()
    }

    private fun fx() = x / width
    private fun fy() = y / height

    private fun js(orden: String, listo: (String) -> Unit) {
        val w = web() ?: return
        w.evaluateJavascript("window.__nav?JSON.stringify(__nav.$orden):null") { r ->
            listo(r?.trim('"')?.replace("\\\"", "\"") ?: "null")
        }
    }

    private fun saltar(hx: Int, hy: Int) {
        val n = ++pedido
        js("ir(${fx()},${fy()},$hx,$hy)") { r ->
            if (n != pedido || dx != 0 || dy != 0) return@js
            if (seguir(leer(r))) {
                hover()
            } else if (hy != 0 && web() != null) {
                // No hay enlaces por ahí: un paso y, en el borde, la página avanza.
                val paso = dp(90).toFloat()
                if (hy > 0 && y + paso > height - dp(24)) rueda(-2.2f)
                else if (hy < 0 && y - paso < 0) {
                    js("hayArriba(${fx()},${fy()})") { if (it == "true") rueda(2.2f) else subirAlTope() }
                } else {
                    y += hy * paso
                    descansar()
                }
            } else if (!anclado) {
                x = (x + hx * dp(90)).coerceIn(dp(2).toFloat(), width - dp(10).toFloat())
                descansar()
            }
        }
    }

    /** Al quedarse quieto marca lo que hay debajo. Si la página aún se desplaza, ella avisa después. */
    fun descansar() {
        hover()
        invalidate()
        val n = ++pedido
        js("bajo(${fx()},${fy()})") { if (n == pedido) seguir(leer(it)) }
    }

    private val quieto = Runnable { if (dx == 0 && dy == 0 && !anclado && visibility == VISIBLE) descansar() }
    /** La página terminó de desplazarse. */
    fun alQuedarQuieta() {
        pantalla.removeCallbacks(quieto)
        pantalla.postDelayed(quieto, 60)
    }

    /** El elemento marcado cambió de sitio, o ya no está si [o] es null. */
    fun ancla(o: JSONObject?) {
        if (anclado && !(libre && (dx != 0 || dy != 0))) seguir(o)
    }

    /** Pone el puntero y el recuadro sobre el elemento, siempre juntos. */
    private fun seguir(o: JSONObject?): Boolean {
        // Al entrar o salir de la pantalla completa la página puede no tener tamaño y no mandar números.
        val a = o?.optJSONArray("r")?.let { r -> List(4) { r.optDouble(it) } }?.takeIf { r -> r.all(Double::isFinite) && width > 0 && height > 0 }
        val px = o?.optDouble("x") ?: Double.NaN
        val py = o?.optDouble("y") ?: Double.NaN
        anclado = a != null && px.isFinite() && py.isFinite()
        if (a == null || !anclado) anillo = null
        else {
            x = (px * width).toFloat().coerceIn(0f, width - 1f)
            y = (py * height).toFloat().coerceIn(0f, height - 1f)
            val g = dp(4)
            val l = (a[0] * width).toFloat() - g
            val t = (a[1] * height).toFloat() - g
            anillo = RectF(l, t, l + (a[2] * width).toFloat() + 2 * g, t + (a[3] * height).toFloat() + 2 * g)
        }
        invalidate()
        return anclado
    }

    private fun leer(r: String): JSONObject? = try {
        JSONObject(r)
    } catch (_: Exception) {
        null
    }

    private fun soltar() {
        if (anclado) js("soltar()") {}
        anclado = false
        anillo = null
    }

    fun quitarAnillo() {
        soltar()
        invalidate()
    }

    fun pulsar() {
        val w = web() ?: return
        // Sin un movimiento previo, el WebView puede perder el primer toque de una página recién cargada.
        hover()
        w.postDelayed({
            if (web() !== w) return@postDelayed
            val t = SystemClock.uptimeMillis()
            tocar(w, t, t, MotionEvent.ACTION_DOWN)
            w.postDelayed({ if (web() === w) tocar(w, t, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP) }, 60)
        }, 40)
        pantalla.postDelayed({ if (web() === w && dx == 0 && dy == 0) descansar() }, 500)
    }

    private fun tocar(w: WebView, ini: Long, ahora: Long, accion: Int) {
        val e = MotionEvent.obtain(ini, ahora, accion, x, y, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        w.dispatchTouchEvent(e)
        w.postInvalidateOnAnimation() // Con la página quieta, el WebView espera al siguiente cuadro para entregar el toque.
        e.recycle()
    }

    private fun raton(accion: Int, giro: Float = 0f) {
        val w = web() ?: return
        val t = SystemClock.uptimeMillis()
        val p = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE })
        val c = arrayOf(MotionEvent.PointerCoords().also { it.x = x; it.y = y; if (giro != 0f) it.setAxisValue(MotionEvent.AXIS_VSCROLL, giro) })
        val e = MotionEvent.obtain(t, t, accion, 1, p, c, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
        w.dispatchGenericMotionEvent(e)
        e.recycle()
    }

    private fun hover() = raton(MotionEvent.ACTION_HOVER_MOVE)
    fun rueda(giro: Float) {
        if (abs(giro) > 0f) raton(MotionEvent.ACTION_SCROLL, giro)
        soltar()
        invalidate()
    }

    private companion object {
        const val TOQUE_MS = 190L
    }
}

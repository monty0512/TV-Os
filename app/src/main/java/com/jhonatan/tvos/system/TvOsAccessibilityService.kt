package com.jhonatan.tvos.system

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.jhonatan.tvos.BuildConfig
import android.graphics.PixelFormat
import android.view.View
import android.view.WindowManager
import com.jhonatan.tvos.MainActivity
import com.jhonatan.tvos.data.ProfileStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import com.jhonatan.tvos.link.TvDeckLink

/**
 * Servicio de accesibilidad mínimo:
 * - Mantener ≡ o pulsar SET → Centro de control, desde cualquier app (ver [onKeyEvent]).
 * - Apagar pantalla (botón Apagar y temporizador), porque Xiaomi bloquea el administrador de dispositivo.
 * - Puntero del móvil (ver [TvPointer]). Solo al pulsar o desplazar con él busca qué elemento hay debajo;
 *   no lee textos ni guarda ni envía nada de la pantalla.
 */
class TvOsAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "accesibilidad conectada")
        TvDeckLink.start(this)
        dreaming = false
        ContextCompat.registerReceiver(
            this, dreamReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_DREAMING_STARTED)
                addAction(Intent.ACTION_DREAMING_STOPPED)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        // El filtro de imagen sigue a la escena del perfil activo, se cambie desde la TV o desde el móvil.
        filterJob?.cancel()
        filterJob = scope.launch {
            ProfileStore(applicationContext).state
                .map { s -> s.active?.settings?.let { set -> set.activeScene?.let { set.scene(it).filter() } } ?: 0 }
                .distinctUntilChanged()
                .collect(::showFilter)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(homeLongPress)
        pointer?.hide()
        pointer = null
        if (instance === this) instance = null
        scope.cancel()
        runCatching { unregisterReceiver(dreamReceiver) }
        showFilter(0)
        super.onDestroy()
    }

    private var pointer: TvPointer? = null

    private val dreamReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            dreaming = i.action == Intent.ACTION_DREAMING_STARTED
        }
    }

    private val scope = MainScope()
    private var filterJob: Job? = null
    private var filterView: View? = null

    /**
     * Capa de color sobre toda la imagen: oscurece y da calidez en cualquier app.
     * Es de accesibilidad porque Android 10 con poca RAM bloquea las superposiciones normales.
     */
    private fun showFilter(color: Int) {
        val windows = getSystemService(WindowManager::class.java) ?: return
        val shown = filterView
        if (color == 0) {
            filterView = null
            if (shown != null) runCatching { windows.removeView(shown) }
            return
        }
        if (shown != null) {
            shown.setBackgroundColor(color)
            return
        }
        val view = View(this).apply { setBackgroundColor(color) }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        runCatching { windows.addView(view, params) }
            .onSuccess { filterView = view }
            .onFailure { Log.w(TAG, "filtro de imagen: ${it.javaClass.simpleName} ${it.message}") }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var homeLongFired = false
    private val homeLongPress = Runnable {
        homeLongFired = true
        openControlCenter()
    }

    /**
     * Mando de Xiaomi (verificado con getevent):
     * - ≡ envía KEY_HOMEPAGE → KEYCODE_HOME: pulsación corta = Inicio; mantener = Centro de control.
     * - SET envía KEY_TASKMANAGER → KEYCODE_SETTINGS: Centro de control (los Ajustes están dentro).
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            Log.d(TAG, "a11y key ${KeyEvent.keyCodeToString(event.keyCode)} (${event.keyCode}) scan=${event.scanCode}")
        }
        return when (event.keyCode) {
            KeyEvent.KEYCODE_HOME -> handleHome(event)
            KeyEvent.KEYCODE_SETTINGS, KeyEvent.KEYCODE_MENU -> {
                if (event.action == KeyEvent.ACTION_UP) openControlCenter()
                true
            }
            else -> false
        }
    }

    private fun handleHome(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                homeLongFired = false
                handler.removeCallbacks(homeLongPress)
                handler.postDelayed(homeLongPress, LONG_PRESS_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(homeLongPress)
                // Pulsación corta: Inicio normal. Si la acción fallara, se abre el Inicio con un intent.
                // En Google TV (variante kalley) el Inicio del sistema vuelve a su launcher: se abre TV-Os directamente.
                if (!homeLongFired && BuildConfig.HOME_KEY_OPENS_TVOS) {
                    openHome()
                } else if (!homeLongFired && !performGlobalAction(GLOBAL_ACTION_HOME)) {
                    runCatching {
                        startActivity(
                            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
                homeLongFired = false
            }
        }
        return true
    }

    /** Vuelve al Inicio y, cuando la app ya no se ve, la cierra. */
    private fun goHomeAndClose(packageName: String) {
        openHome()
        // Android solo deja cerrar apps en segundo plano. El segundo intento cubre a las que tardan en salir.
        val am = getSystemService(ActivityManager::class.java) ?: return
        for (delay in CLOSE_AFTER_MS) handler.postDelayed({ if (MainActivity.isVisible) runCatching { am.killBackgroundProcesses(packageName) } }, delay)
    }

    private fun openHome() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
            )
        }
    }

    private fun openControlCenter() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_CONTROL_CENTER)
                    // Si TV-Os ya está en pantalla, el botón abre o cierra el panel.
                    .putExtra(MainActivity.EXTRA_TOGGLE, MainActivity.isVisible)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        private const val TAG = "TvOs"
        private const val LONG_PRESS_MS = 600L

        @Volatile
        private var instance: TvOsAccessibilityService? = null

        /** El salvapantallas está puesto. */
        @Volatile
        var dreaming = false
            private set

        val isRunning: Boolean get() = instance != null

        private val CLOSE_AFTER_MS = longArrayOf(1_500L, 4_000L)
        private const val MAIN_WAIT_MS = 1_500L

        /** Ejecuta [what] en el hilo principal del servicio y espera el resultado. Se llama desde el enlace con el móvil. */
        private fun <T> onMain(what: (TvOsAccessibilityService) -> T): T? {
            val service = instance ?: return null
            val done = CompletableFuture<T?>()
            service.handler.post { done.complete(runCatching { what(service) }.onFailure { Log.w(TAG, "puntero: ${it.javaClass.simpleName} ${it.message}") }.getOrNull()) }
            return runCatching { done.get(MAIN_WAIT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
        }

        /** Usa el puntero del móvil; null si el servicio está apagado o falló. */
        fun <T> pointer(what: (TvPointer) -> T): T? = onMain { s -> what(s.pointer ?: TvPointer(s).also { s.pointer = it }) }

        fun close(packageName: String): Boolean = onMain { it.goHomeAndClose(packageName); true } ?: false

        /** Apaga la pantalla como el botón de encendido (Android 9+). */
        fun lockScreen(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
    }
}

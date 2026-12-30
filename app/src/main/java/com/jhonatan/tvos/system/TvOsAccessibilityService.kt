package com.jhonatan.tvos.system

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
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

/**
 * Servicio de accesibilidad mínimo:
 * - Mantener ≡ o pulsar SET → panel, encima de cualquier app y sin salir de ella (ver [onKeyEvent] y [OverlayPanel]).
 * - Apagar pantalla (botón Apagar y temporizador), porque Xiaomi bloquea el administrador de dispositivo.
 * No lee el contenido de la pantalla: solo sabe qué app está abierta, para decir su nombre en el panel.
 */
class TvOsAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.i(TAG, "accesibilidad conectada")
        if (level == null) watchVolume()
        hold.start()
        listenToKeys(true)
        // El filtro de imagen sigue a la escena del perfil activo.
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
        handler.removeCallbacks(listenAgain)
        hold.stop()
        volumeThread.quitSafely()
        level?.let(contentResolver::unregisterContentObserver)
        panel.close()
        if (instance === this) instance = null
        scope.cancel()
        showFilter(0)
        super.onDestroy()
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
     * - ≡ envía KEY_HOMEPAGE → KEYCODE_HOME: pulsación corta = Inicio; mantener = panel.
     * - SET envía KEY_TASKMANAGER → KEYCODE_SETTINGS: panel (los Ajustes están dentro).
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

    /** Hilo aparte: el volumen debe parar al soltar aunque la pantalla esté ocupada. */
    private val volumeThread by lazy { android.os.HandlerThread("volumen-pasos", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() } }
    private val hold by lazy { VolumeHold(this, android.os.Handler(volumeThread.looper)) }

    /** El nivel de volumen, si se está vigilando. */
    private var level: ContentObserver? = null
    private var lastLevel = -1
    private val listenAgain = Runnable { listenToKeys(true) }

    /**
     * Respaldo de [VolumeHold]. Mientras se leen las teclas, Android 10 atiende el volumen antes de enseñarlo aquí, da un paso y descarta la tecla:
     * mantenerla no repite ni se puede saber que sigue pulsada (`KeyboardInterceptor`). Por eso, al cambiar el volumen se
     * dejan de leer unos segundos: la pulsación siguiente ya repite. En ese rato ≡ hace lo que haga la TV.
     */
    private fun watchVolume() {
        lastLevel = Volume.level(this).first
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                val now = Volume.level(this@TvOsAccessibilityService).first
                if (now == lastLevel) return
                lastLevel = now
                if (hold.works) return
                listenToKeys(false)
                handler.removeCallbacks(listenAgain)
                handler.postDelayed(listenAgain, VOLUME_PAUSE_MS)
            }
        }
        level = observer
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
    }

    /** false durante la pausa por el volumen. */
    internal var reading = true
        private set

    private fun listenToKeys(on: Boolean) {
        reading = on
        val info = serviceInfo ?: return
        val filter = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        if ((info.flags and filter != 0) == on) return
        // Si ≡ quedó a medias, su suelta ya no llega.
        if (!on) handler.removeCallbacks(homeLongPress)
        info.flags = if (on) info.flags or filter else info.flags and filter.inv()
        serviceInfo = info
        Log.d(TAG, if (on) "teclas: se vuelven a leer" else "teclas: en pausa por el volumen")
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
                if (!homeLongFired) panel.close()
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

    private val panel by lazy { OverlayPanel(this) }

    /** Última app que abrió una ventana. */
    internal var front: String? = null
        private set

    private fun openControlCenter() {
        // En TV-Os, el panel completo. En otra app se dibuja encima: la app no se entera y sigue como estaba.
        if (!MainActivity.isVisible) {
            panel.toggle(front)
            return
        }
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_CONTROL_CENTER)
                    .putExtra(MainActivity.EXTRA_TOGGLE, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val app = event.packageName?.toString() ?: return
        if (app == packageName || app == SYSTEM_UI) return
        // Solo cuentan las pantallas de las apps: el indicador de volumen, los avisos y el teclado también abren ventanas.
        val screen = ComponentName(app, event.className?.toString() ?: return)
        if (runCatching { packageManager.getActivityInfo(screen, 0) }.isSuccess) front = app
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val TAG = "TvOs"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val VOLUME_PAUSE_MS = 5_000L
        private const val LONG_PRESS_MS = 600L

        @Volatile
        private var instance: TvOsAccessibilityService? = null

        val isRunning: Boolean get() = instance != null

        /** Apaga la pantalla como el botón de encendido (Android 9+). */
        fun lockScreen(): Boolean =
            instance?.let {
                it.panel.close()
                it.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            } ?: false
    }
}

package com.jhonatan.tvos.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import kotlin.concurrent.thread

/**
 * Mantener el volumen del mando corre desde la primera pulsación. Mientras se leen las teclas (para ≡), Android 10 da un
 * paso y descarta la tecla sin avisar aquí; lo único que dice que sigue pulsada es la línea que `WindowManager` anota en el
 * registro al pulsar y al soltar. Exige READ_LOGS, que se da por ADB; sin él, el servicio usa la pausa de siempre.
 * La línea de soltar puede llegar tarde o perderse con la TV cargada. Por eso cada paso exige antes que una marca propia
 * vuelva por el mismo registro: si viene retrasado, el volumen espera. Y nunca da más de [MAX_STEPS] por pulsación.
 * De todo el registro solo se piden las líneas de WindowManager y solo se miran las teclas de volumen. No se guarda nada.
 */
internal class VolumeHold(
    private val context: Context,
    private val handler: Handler,
    private val mark: (String) -> Unit = { Log.d(MARK_TAG, it) },
) {
    /** Ya se vio alguna tecla en el registro: esta TV las anota. */
    @Volatile var works = false
        private set

    @Volatile private var process: Process? = null
    @Volatile private var running = false
    private var held = 0
    private var steps = 0
    private var since = 0L

    private var marks = 0

    private val tick = Runnable { if (held != 0) mark("$MARK${++marks}") }

    /** La marca volvió: todo lo anotado antes, también soltar, ya se leyó. */
    private fun onMark(n: Int) {
        if (held == 0 || n != marks) return
        Volume.step(context, held == UP)
        if (++steps >= MAX_STEPS) return release()
        handler.postDelayed(tick, STEP_MS)
    }

    fun start() {
        if (running || context.checkSelfPermission(Manifest.permission.READ_LOGS) != PackageManager.PERMISSION_GRANTED) return
        running = true
        thread(name = "volumen", isDaemon = true) {
            // Con la TV ocupada (video), leer tarde la línea de soltar deja el volumen corriendo.
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY)
            while (running) {
                runCatching {
                    val p = ProcessBuilder("logcat", "-v", "raw", "-T", "1", "-s", "WindowManager:D", "$MARK_TAG:D").redirectErrorStream(true).start()
                    process = p
                    if (!running) p.destroy()
                    p.inputStream.bufferedReader().useLines { lines -> lines.forEach(::onLine) }
                }
                works = false
                handler.post(::release)
                if (running) runCatching { Thread.sleep(RETRY_MS) }
            }
        }
    }

    fun stop() {
        running = false
        process?.destroy()
        handler.post(::release)
    }

    fun onLine(line: String) {
        if (line.startsWith(MARK)) {
            line.removePrefix(MARK).trim().toIntOrNull()?.let { n -> handler.post { onMark(n) } }
            return
        }
        val (code, down, repeat) = KEY.find(line)?.destructured ?: return
        works = true
        val key = code.toInt()
        val volume = key == UP || key == DOWN
        handler.post { if (volume && down == "true") press(key, repeat.toInt()) else release() }
    }

    private fun press(key: Int, repeat: Int) {
        // Si la TV repite sola, no se duplica.
        if (repeat > 0) return release()
        val now = SystemClock.uptimeMillis()
        // Cada pulsación se anota dos veces, con unos 145 ms: la segunda no cuenta. Más tarde es otra pulsación: se perdió la suelta.
        if (key == held && now - since < TWICE_MS) return
        release()
        held = key
        since = now
        handler.postDelayed(tick, HOLD_MS)
    }

    private fun release() {
        handler.removeCallbacks(tick)
        if (steps > 0) Log.d("TvOs", "volumen: $steps pasos al mantener")
        held = 0
        steps = 0
        marks++
    }

    private companion object {
        val KEY = Regex("interceptKeyTi keyCode=(\\d+) down=(true|false) repeatCount=(\\d+)")
        const val UP = android.view.KeyEvent.KEYCODE_VOLUME_UP
        const val DOWN = android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        const val MARK_TAG = "TvOsVol"
        const val MARK = "marca "
        const val TWICE_MS = 300L
        const val HOLD_MS = 400L
        const val STEP_MS = 50L
        const val MAX_STEPS = 30
        const val RETRY_MS = 5_000L
    }
}

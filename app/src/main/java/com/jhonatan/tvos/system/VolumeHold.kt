package com.jhonatan.tvos.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.util.Log
import kotlin.concurrent.thread

/**
 * Mantener el volumen del mando corre desde la primera pulsación. Mientras se leen las teclas (para ≡), Android 10 da un
 * paso y descarta la tecla sin avisar aquí; lo único que dice que sigue pulsada es la línea que `WindowManager` anota en el
 * registro al pulsar y al soltar. Exige READ_LOGS, que se da por ADB; sin él, el servicio usa la pausa de siempre.
 * De todo el registro solo se piden las líneas de WindowManager y solo se miran las teclas de volumen. No se guarda nada.
 */
internal class VolumeHold(private val context: Context, private val handler: Handler) {
    /** Ya se vio alguna tecla en el registro: esta TV las anota. */
    @Volatile var works = false
        private set

    @Volatile private var process: Process? = null
    @Volatile private var running = false
    private var held = 0
    private var steps = 0

    private val tick = object : Runnable {
        override fun run() {
            // Tope de seguridad, por si se perdiera la línea de soltar.
            if (held == 0 || steps++ >= MAX_STEPS) return
            Volume.step(context, held == UP)
            handler.postDelayed(this, STEP_MS)
        }
    }

    fun start() {
        if (running || context.checkSelfPermission(Manifest.permission.READ_LOGS) != PackageManager.PERMISSION_GRANTED) return
        running = true
        thread(name = "volumen", isDaemon = true) {
            while (running) {
                runCatching {
                    val p = ProcessBuilder("logcat", "-v", "raw", "-T", "1", "-s", "WindowManager:D").redirectErrorStream(true).start()
                    process = p
                    if (!running) p.destroy()
                    p.inputStream.bufferedReader().useLines { lines -> lines.forEach(::onLine) }
                }
                works = false
                if (running) runCatching { Thread.sleep(RETRY_MS) }
            }
        }
    }

    fun stop() {
        running = false
        process?.destroy()
        release()
    }

    fun onLine(line: String) {
        val (code, down, repeat) = KEY.find(line)?.destructured ?: return
        works = true
        val key = code.toInt()
        if (key != UP && key != DOWN) return
        handler.post { if (down == "true") press(key, repeat.toInt()) else release() }
    }

    private fun press(key: Int, repeat: Int) {
        // Si la TV repite sola, no se duplica.
        if (repeat > 0) return release()
        // Cada pulsación se anota dos veces: la segunda no cuenta.
        if (key == held) return
        release()
        held = key
        handler.postDelayed(tick, HOLD_MS)
    }

    private fun release() {
        handler.removeCallbacks(tick)
        if (steps > 0) Log.d("TvOs", "volumen: $steps pasos al mantener")
        held = 0
        steps = 0
    }

    private companion object {
        val KEY = Regex("interceptKeyTi keyCode=(\\d+) down=(true|false) repeatCount=(\\d+)")
        const val UP = android.view.KeyEvent.KEYCODE_VOLUME_UP
        const val DOWN = android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        const val HOLD_MS = 400L
        const val STEP_MS = 50L
        const val MAX_STEPS = 120
        const val RETRY_MS = 5_000L
    }
}

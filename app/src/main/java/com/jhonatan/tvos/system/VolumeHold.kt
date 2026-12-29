package com.jhonatan.tvos.system

import android.content.Context
import android.os.Handler
import android.util.Log
import android.view.KeyEvent

/**
 * Mantener el volumen del mando. La TV da el primer paso con la tecla y no sigue mientras está pulsada
 * (visto en el MiTV): aquí se dan los siguientes. Si la TV sí sigue sola, no se toca.
 */
internal class VolumeHold(private val context: Context, private val handler: Handler) {
    private var up = true
    private var before = 0
    private var steps = 0

    private val settle = Runnable { before = Volume.level(context).first }
    private val tick = object : Runnable {
        override fun run() {
            if (steps == 0 && Volume.level(context).first != before) {
                Log.d(TAG, "volumen: la TV ya repite sola")
                return
            }
            // Tope de seguridad: si no llegara la tecla al soltarla, el volumen no sigue solo.
            if (steps++ >= MAX_STEPS) return
            Volume.step(context, up)
            handler.postDelayed(this, STEP_MS)
        }
    }

    fun onKey(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount > 0) {
            // Que llegue la repetición no dice si la TV la atiende: eso se ve en el nivel. Queda anotado para saberlo.
            if (event.repeatCount == 1) Log.d(TAG, "volumen: llega la repetición")
            return
        }
        stop()
        if (event.action != KeyEvent.ACTION_DOWN) {
            if (steps > 0) Log.d(TAG, "volumen: $steps pasos al mantener, nivel $before a ${Volume.level(context).first}")
            steps = 0
            return
        }
        up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        steps = 0
        // La TV tarda un poco en dar su primer paso; después el nivel solo cambia si ella repite.
        handler.postDelayed(settle, SETTLE_MS)
        handler.postDelayed(tick, HOLD_MS)
    }

    fun stop() {
        handler.removeCallbacks(settle)
        handler.removeCallbacks(tick)
    }

    private companion object {
        const val TAG = "TvOs"
        const val SETTLE_MS = 250L
        const val HOLD_MS = 550L
        const val STEP_MS = 110L
        const val MAX_STEPS = 100
    }
}

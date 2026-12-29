package com.jhonatan.tvos.ui.deck

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

/** Lo que dura el acercamiento: algo más que cada sugerido, para que no se detenga antes de pasar al siguiente. */
private const val ZOOM_MS = 11_000f
private const val ZOOM = 0.12f
private const val FADE_MS = 600f

/**
 * Mide si la TV puede con el movimiento. Si en los primeros segundos no llega a [MIN_FPS], se apaga hasta que
 * TV-Os vuelva a arrancar: mejor una imagen quieta que un mando lento.
 */
class Motion {
    var allowed by mutableStateOf(true)
        private set
    private var frames = 0
    private var millis = 0f
    private var measured = false

    fun frame(ms: Float) {
        if (measured) return
        frames++
        millis += ms
        if (millis < MEASURE_MS) return
        measured = true
        val fps = frames * 1000 / millis
        allowed = fps >= MIN_FPS
        runCatching { Log.i("TvOs", "movimiento: ${fps.toInt()} cuadros/s${if (allowed) "" else ", apagado"}") }
    }

    private companion object {
        const val MEASURE_MS = 5_000f
        const val MIN_FPS = 24
    }
}

private class Layer(val art: Art) {
    var elapsed by mutableFloatStateOf(0f)
    val zoom get() = 1f + ZOOM * (elapsed / ZOOM_MS).coerceAtMost(1f)
}

/**
 * Fondo del Inicio: la imagen se acerca despacio y la siguiente entra fundiéndose.
 * Solo se redibuja la capa de la imagen (nada se recompone) y uno de cada dos cuadros. Con [run] en false se queda quieta.
 */
@Composable
fun MovingBackdrop(art: Art, run: Boolean, motion: Motion = remember { Motion() }) {
    var current by remember { mutableStateOf(Layer(art)) }
    var before by remember { mutableStateOf<Layer?>(null) }
    var fade by remember { mutableFloatStateOf(1f) }
    val moves = run && motion.allowed
    LaunchedEffect(art, moves) {
        if (current.art != art) {
            // La primera imagen, o sin movimiento: directa.
            before = current.takeIf { moves && it.art.image != null && art.image != null }
            fade = if (before != null) 0f else 1f
            current = Layer(art)
        } else if (!moves) {
            before = null
            fade = 1f
        }
        if (!moves || art.image == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        var pending = 0f
        var odd = false
        while (current.elapsed < ZOOM_MS || fade < 1f) {
            val now = withFrameNanos { it }
            val ms = (now - last) / 1_000_000f
            last = now
            motion.frame(ms)
            // Tras una pausa no da un salto.
            pending += ms.coerceAtMost(100f)
            odd = !odd
            if (odd) continue
            current.elapsed += pending
            before?.let { it.elapsed += pending }
            if (fade < 1f) {
                fade = (fade + pending / FADE_MS).coerceAtMost(1f)
                if (fade == 1f) before = null
            }
            pending = 0f
        }
    }
    Box(Modifier.fillMaxSize()) {
        listOfNotNull(before, current).forEach { layer ->
            key(layer) {
                // Cada dibujo lleva su transparencia: sin una copia intermedia de toda la pantalla.
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = if (layer === current) fade else 1f
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                ) { Backdrop(layer.art, zoom = { layer.zoom }) }
            }
        }
    }
}

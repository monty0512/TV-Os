package com.jhonatan.tvos.ui.components

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.jhonatan.tvos.R
import com.jhonatan.tvos.ui.theme.LocalTv

/** Con una app tomada, las flechas la mueven y OK la suelta. El OK que se mantuvo para tomarla no cuenta. */
fun Modifier.moveKeys(active: Boolean, onStep: (Int, Int) -> Unit, onDrop: () -> Unit): Modifier = composed {
    val armed = remember(active) { BooleanArray(1) }
    val step by rememberUpdatedState(onStep)
    val drop by rememberUpdatedState(onDrop)
    if (!active) return@composed this
    onPreviewKeyEvent { event ->
        val n = event.nativeKeyEvent
        val down = n.action == NativeKeyEvent.ACTION_DOWN
        when (n.keyCode) {
            NativeKeyEvent.KEYCODE_DPAD_LEFT -> if (down) step(-1, 0)
            NativeKeyEvent.KEYCODE_DPAD_RIGHT -> if (down) step(1, 0)
            // ▲ ▼ cambian de sección: al mantenerlas no se pasa de largo.
            NativeKeyEvent.KEYCODE_DPAD_UP -> if (down && n.repeatCount == 0) step(0, -1)
            NativeKeyEvent.KEYCODE_DPAD_DOWN -> if (down && n.repeatCount == 0) step(0, 1)
            NativeKeyEvent.KEYCODE_DPAD_CENTER, NativeKeyEvent.KEYCODE_ENTER, NativeKeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (down && n.repeatCount == 0) armed[0] = true
                else if (!down && armed[0]) drop()
                else return@onPreviewKeyEvent false
            else -> return@onPreviewKeyEvent false
        }
        true
    }
}

/** Flechas alrededor de la app que se mueve. */
@Composable
fun BoxScope.MoveArrows(vertical: Boolean) {
    val fg = LocalTv.current.fg
    Box(Modifier.zIndex(3f).fillMaxWidth().aspectRatio(16f / 9).offset(y = (-8).dp)) {
        Glyph(R.drawable.ic_chevron, 16.dp, fg, Modifier.align(Alignment.CenterStart).offset(x = (-18).dp).graphicsLayer { rotationZ = 180f })
        Glyph(R.drawable.ic_chevron, 16.dp, fg, Modifier.align(Alignment.CenterEnd).offset(x = 18.dp))
        if (vertical) {
            Glyph(R.drawable.ic_chevron, 16.dp, fg, Modifier.align(Alignment.TopCenter).offset(y = (-18).dp).graphicsLayer { rotationZ = -90f })
            Glyph(R.drawable.ic_chevron, 16.dp, fg, Modifier.align(Alignment.BottomCenter).offset(y = 18.dp).graphicsLayer { rotationZ = 90f })
        }
    }
}

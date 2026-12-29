package com.jhonatan.tvos.ui.components

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

private val SELECT_KEYS = setOf(
    NativeKeyEvent.KEYCODE_DPAD_CENTER,
    NativeKeyEvent.KEYCODE_ENTER,
    NativeKeyEvent.KEYCODE_NUMPAD_ENTER,
)

/** Lo último que tuvo el foco en una pantalla, para volver a ello al cerrar lo que se abrió encima. */
class LastFocus { var at: FocusRequester? = null }

val LocalLastFocus = staticCompositionLocalOf<LastFocus?> { null }

/**
 * Elemento enfocable con el mando: OK = clic, mantener OK = pulsación larga.
 * También responde a ratón/táctil: el puntero del móvil enfoca lo que tiene debajo.
 */
fun Modifier.remoteClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onFocus: (Boolean) -> Unit = {},
): Modifier = composed {
    // [0] = se vio ACTION_DOWN aquí, [1] = ya se disparó la pulsación larga
    val state = remember { BooleanArray(2) }
    val self = remember { FocusRequester() }
    val last = LocalLastFocus.current
    this
        .focusRequester(self)
        .onFocusChanged {
            if (it.isFocused) last?.at = self
            onFocus(it.isFocused)
        }
        .focusable()
        .onPreviewKeyEvent { event ->
            val native = event.nativeKeyEvent
            if (native.keyCode !in SELECT_KEYS) return@onPreviewKeyEvent false
            when (native.action) {
                NativeKeyEvent.ACTION_DOWN -> {
                    // Las repeticiones de una pulsación que empezó en otro sitio no cuentan: al mantener OK, el foco puede cambiar.
                    if (native.repeatCount == 0) state[0] = true
                    if (native.repeatCount > 0 && state[0] && onLongClick != null && !state[1]) {
                        state[1] = true
                        onLongClick()
                    }
                    true
                }
                NativeKeyEvent.ACTION_UP -> {
                    // Ignora el UP de una pulsación que empezó en otra pantalla.
                    if (state[0] && !state[1]) onClick()
                    state[0] = false
                    state[1] = false
                    true
                }
                else -> false
            }
        }
        .pointerInput(self) {
            awaitPointerEventScope {
                while (true) if (awaitPointerEvent().type == PointerEventType.Enter) runCatching { self.requestFocus() }
            }
        }
        .pointerInput(onClick, onLongClick) {
            detectTapGestures(
                onTap = { onClick() },
                onLongPress = { onLongClick?.invoke() },
            )
        }
}

/** Marca de selección: borde blanco (casi negro en el tema claro). Se dibuja por fuera sin mover nada. */
fun Modifier.focusRing(focused: Boolean, radius: Dp, gap: Dp = 3.dp): Modifier = composed {
    val t = LocalTv.current
    if (!focused) return@composed this
    drawWithContent {
        drawContent()
        val stroke = t.borderWidth.toPx()
        val out = gap.toPx() + stroke / 2
        drawRoundRect(
            color = t.focusBorder,
            topLeft = Offset(-out, -out),
            size = Size(size.width + out * 2, size.height + out * 2),
            cornerRadius = CornerRadius(radius.toPx() + out),
            style = Stroke(stroke),
        )
    }
}

/** Al mover el foco deja aire alrededor: se ve el nombre de debajo y se intuye lo que sigue. */
@OptIn(ExperimentalFoundationApi::class)
class Margin(private val px: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val end = offset + size
        return when {
            offset < px -> offset - px
            end > containerSize - px -> end - containerSize + px
            else -> 0f
        }
    }
}

/** Botón de texto. */
@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val bg = when {
        selected -> t.fg
        focused -> t.tileFocused
        else -> t.tile
    }
    val fg = when {
        selected -> t.bg
        focused -> t.tileFocusedFg
        else -> t.fg
    }
    Box(
        modifier = modifier
            .focusRing(focused, 12.dp)
            .background(bg, shape)
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        TvText(text, 16.sp, weight = FontWeight.SemiBold, color = fg)
    }
}

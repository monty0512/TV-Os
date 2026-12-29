package com.jhonatan.tvos.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.ui.theme.TvText

/** Radio de los iconos, como en Phone Deck y en la app del móvil. */
private const val ICON_RADIUS = 0.23f

/** App: icono real en cuadrado redondeado y su nombre debajo. [grabbed] = se está moviendo en la edición. */
@Composable
fun AppTile(
    app: TvApp,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    grabbed: Boolean = false,
    onKey: ((KeyEvent) -> Boolean)? = null,
) = IconTile(app.label, size, onClick, modifier, onLongClick, onFocused, grabbed, onKey) {
    // Sin icono (volviendo de otra app) se ve el color de la app mientras se recarga.
    Box(Modifier.fillMaxSize().background(app.color)) {
        app.icon?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Entrada física (HDMI, AV…) con el mismo aspecto que una app. */
@Composable
fun InputTile(label: String, size: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) =
    IconTile(label, size, onClick, modifier) {
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF4B4F5C), Color(0xFF24262E)))),
            contentAlignment = Alignment.Center,
        ) { Glyph(R.drawable.ic_tv, size * 0.55f, Color.White) }
    }

@Composable
private fun IconTile(
    label: String,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    grabbed: Boolean = false,
    onKey: ((KeyEvent) -> Boolean)? = null,
    face: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Un único nodo enfocable: el foco no se pierde cuando el icono se libera o se recarga.
        Box(
            modifier
                .size(size)
                .rotate(if (grabbed) -4f else 0f)
                .focusRing(focused || grabbed, size * ICON_RADIUS)
                .clip(RoundedCornerShape(size * ICON_RADIUS))
                .semantics { contentDescription = label }
                .then(if (onKey != null) Modifier.onPreviewKeyEvent(onKey) else Modifier)
                .remoteClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onFocus = {
                        focused = it
                        if (it) onFocused()
                    },
                ),
        ) {
            face()
            // Contorno casi invisible: separa los iconos negros del fondo oscuro.
            Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(size * ICON_RADIUS)))
        }
        Spacer(Modifier.height(10.dp))
        TvText(label, 13.5.sp, weight = FontWeight.SemiBold)
    }
}

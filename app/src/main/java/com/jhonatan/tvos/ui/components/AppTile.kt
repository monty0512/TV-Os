package com.jhonatan.tvos.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.ui.theme.LocalReducedEffects
import com.jhonatan.tvos.ui.theme.TvText

private val Corner = 12.dp

/** Cuándo se ve el nombre debajo. FOCUSED no ocupa sitio: se dibuja en el hueco entre filas. */
enum class TileName { ALWAYS, FOCUSED, NEVER }

/**
 * App como imagen horizontal; la elegida crece. [width] null = todo el ancho disponible.
 * [grabbed] = se está moviendo: queda levantada.
 */
@Composable
fun AppTile(
    app: TvApp,
    width: Dp?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    name: TileName = TileName.ALWAYS,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    grabbed: Boolean = false,
    onKey: ((KeyEvent) -> Boolean)? = null,
) = Tile(app.label, width, onClick, modifier, name, onLongClick, onFocused, grabbed, onKey) { AppFace(app) }

/** Entrada física (HDMI, AV…) con el mismo aspecto que una app. */
@Composable
fun InputTile(label: String, width: Dp?, onClick: () -> Unit, modifier: Modifier = Modifier, name: TileName = TileName.ALWAYS) =
    Tile(label, width, onClick, modifier, name) {
        Row(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF4B4F5C), Color(0xFF24262E)))),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(R.drawable.ic_tv, 22.dp, Color.White)
            TvText(label, 15.sp, weight = FontWeight.Bold, color = Color.White)
        }
    }

/** Imagen de la app sin foco. Sin ella (volviendo de otra app) se ve su color mientras se recarga. */
@Composable
fun AppFace(app: TvApp, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(app.color)) {
        app.banner?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Crece al recibir el foco y queda por encima de sus vecinos. */
@Composable
fun Modifier.grow(focused: Boolean, to: Float): Modifier {
    val scale by animateFloatAsState(if (focused) to else 1f, tween(if (LocalReducedEffects.current) 90 else 160), label = "crece")
    return zIndex(if (focused) 1f else 0f).graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
private fun Tile(
    label: String,
    width: Dp?,
    onClick: () -> Unit,
    modifier: Modifier,
    name: TileName,
    onLongClick: (() -> Unit)? = null,
    onFocused: () -> Unit = {},
    grabbed: Boolean = false,
    onKey: ((KeyEvent) -> Boolean)? = null,
    face: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        (if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()).zIndex(if (focused) 1f else 0f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Un único nodo enfocable: el foco no se pierde cuando la imagen se libera o se recarga.
        Box(
            modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9)
                .grow(focused, 1.09f)
                .graphicsLayer { translationY = if (grabbed) -8.dp.toPx() else 0f }
                .focusRing(focused || grabbed, Corner, gap = 0.dp)
                .clip(RoundedCornerShape(Corner))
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
            // Contorno casi invisible: separa las imágenes negras del fondo oscuro.
            Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(Corner)))
        }
        when (name) {
            TileName.ALWAYS -> {
                Spacer(Modifier.height(9.dp))
                TvText(label, 13.5.sp, weight = FontWeight.SemiBold)
            }
            TileName.FOCUSED -> if (focused) {
                Box(Modifier.fillMaxWidth().height(0.dp).wrapContentSize(Alignment.TopCenter, unbounded = true)) {
                    TvText(label, 13.5.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                }
            }
            TileName.NEVER -> Unit
        }
    }
}

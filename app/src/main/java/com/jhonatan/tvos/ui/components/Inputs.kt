package com.jhonatan.tvos.ui.components

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.PhotoKind
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.ProfileColors
import com.jhonatan.tvos.ui.theme.TvText

/** Nombre visible de un perfil (el migrado de la Fase 1 no tiene nombre). */
fun Profile.displayName(fallback: String) = name.ifBlank { fallback }

/** Círculo con la inicial del perfil. */
@Composable
fun ProfileAvatar(profile: Profile, size: Dp, fallbackName: String, modifier: Modifier = Modifier, shape: Shape = CircleShape) {
    val context = LocalContext.current
    val uri = Backgrounds.uri(context, PhotoKind.AVATAR, profile)
    var photo by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) { photo = uri?.let { Images.load(context, it, PhotoKind.AVATAR.width, PhotoKind.AVATAR.height) } }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(ProfileColors.getOrElse(profile.color) { ProfileColors[0] }),
        contentAlignment = Alignment.Center,
    ) {
        val image = photo
        if (image != null) {
            Image(image, contentDescription = profile.displayName(fallbackName), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            TvText(
                text = profile.displayName(fallbackName).take(1).uppercase(),
                size = (size.value * 0.42f).sp,
                weight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

/**
 * Campo de texto para el mando: OK abre el teclado en pantalla, "Hecho" lo cierra.
 */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    width: Dp = 320.dp,
    onDone: () -> Unit = {},
    pill: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    /** ◀ con el campo vacío. */
    onLeft: (() -> Unit)? = null,
) {
    val t = LocalTv.current
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(if (pill) 26.dp else 12.dp)
    val textSize = if (pill) 20.sp else 18.sp
    val fg = if (pill) Color(0xFF111111) else t.fg
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.take(20)) },
        singleLine = true,
        textStyle = TextStyle(color = fg, fontSize = textSize * t.textScale),
        cursorBrush = SolidColor(t.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            keyboard?.hide()
            onDone()
        }),
        modifier = modifier
            .then(if (pill) Modifier.height(52.dp).focusRing(focused, 26.dp) else Modifier.width(width))
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val n = event.nativeKeyEvent
                val down = n.action == NativeKeyEvent.ACTION_DOWN
                when (n.keyCode) {
                    NativeKeyEvent.KEYCODE_DPAD_UP -> return@onPreviewKeyEvent true.also { if (down) focus.moveFocus(FocusDirection.Up) }
                    NativeKeyEvent.KEYCODE_DPAD_DOWN -> return@onPreviewKeyEvent true.also { if (down) focus.moveFocus(FocusDirection.Down) }
                    NativeKeyEvent.KEYCODE_DPAD_LEFT -> if (value.isEmpty() && onLeft != null) return@onPreviewKeyEvent true.also { if (down) onLeft() }
                }
                if (n.action == NativeKeyEvent.ACTION_UP &&
                    (n.keyCode == NativeKeyEvent.KEYCODE_DPAD_CENTER || n.keyCode == NativeKeyEvent.KEYCODE_ENTER)
                ) {
                    keyboard?.show()
                    true
                } else {
                    false
                }
            }
            .background(if (pill) Color.White else t.tile, shape)
            .then(if (pill) Modifier.padding(horizontal = 20.dp) else Modifier
                .border(if (focused) t.borderWidth else 1.dp, if (focused) t.focusBorder else t.fgMuted.copy(alpha = 0.4f), shape)
                .padding(horizontal = 16.dp, vertical = 12.dp)),
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                leading?.invoke()
                Box {
                    if (value.isEmpty()) TvText(placeholder, textSize, color = if (pill) Color(0xFF6B7180) else t.fgMuted)
                    inner()
                }
            }
        },
    )
}

/** Selector de color de perfil (círculos). */
@Composable
fun ProfileColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    val t = LocalTv.current
    androidx.compose.foundation.layout.Row(
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileColors.forEachIndexed { i, color ->
            var focused by remember { mutableStateOf(false) }
            val ring = when {
                focused -> Modifier.border(4.dp, t.fg, CircleShape)
                selected == i -> Modifier.border(3.dp, t.fgMuted, CircleShape)
                else -> Modifier
            }
            Box(
                Modifier
                    .size(44.dp)
                    .then(ring)
                    .padding(5.dp)
                    .background(color, CircleShape)
                    .remoteClickable(onClick = { onSelect(i) }, onFocus = { focused = it }),
            )
        }
    }
}

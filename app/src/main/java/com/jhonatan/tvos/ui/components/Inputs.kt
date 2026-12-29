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
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.PhotoKind
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.colorsAt
import com.jhonatan.tvos.data.on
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
    // El color de la persona sale de su tema (el de día, si tiene dos).
    val accent = remember(profile.settings.pick, profile.settings.ownThemes, profile.look) { profile.colorsAt(12)?.accent }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(accent?.let { Color(it) } ?: ProfileColors.getOrElse(profile.color) { ProfileColors[0] }),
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
                color = accent?.let { Color(on(it)) } ?: Color.White,
            )
        }
    }
}

/** Persona que se puede elegir. El aro del color principal es la que usa la TV; el blanco, el foco. */
@Composable
fun PersonFace(profile: Profile, size: Dp, active: Boolean, description: String, modifier: Modifier = Modifier, onFocus: (Boolean) -> Unit = {}, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.focusRing(focused, size / 2, gap = 1.dp).then(if (active && !focused) Modifier.border(2.dp, t.accent, CircleShape) else Modifier)
            .semantics { contentDescription = description }
            .remoteClickable(onClick = onClick, onLongClick = onLongClick, onFocus = {
                focused = it
                onFocus(it)
            }).padding(if (active) 4.dp else 0.dp),
    ) { ProfileAvatar(profile, if (active) size - 8.dp else size, description) }
}

@Composable
fun NewPerson(size: Dp, modifier: Modifier = Modifier, onFocus: (Boolean) -> Unit = {}, onClick: () -> Unit) {
    val t = LocalTv.current
    val name = stringResource(R.string.person_new)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.size(size).focusRing(focused, size / 2, gap = 1.dp).background(t.fg.copy(alpha = 0.12f), CircleShape).semantics { contentDescription = name }
            .remoteClickable(onClick = onClick, onFocus = {
                focused = it
                onFocus(it)
            }),
        contentAlignment = Alignment.Center,
    ) { Glyph(R.drawable.ic_plus, 22.dp, t.fg) }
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
            .then(if (pill) Modifier.height(52.dp).focusRing(focused, 26.dp) else if (width.isSpecified) Modifier.width(width) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val n = event.nativeKeyEvent
                val down = n.action == NativeKeyEvent.ACTION_DOWN
                when (n.keyCode) {
                    NativeKeyEvent.KEYCODE_DPAD_UP -> return@onPreviewKeyEvent !down || focus.moveFocus(FocusDirection.Up)
                    NativeKeyEvent.KEYCODE_DPAD_DOWN -> return@onPreviewKeyEvent true.also { if (down) focus.moveFocus(FocusDirection.Down) }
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

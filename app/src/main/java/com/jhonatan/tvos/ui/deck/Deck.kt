package com.jhonatan.tvos.ui.deck

import android.text.format.DateFormat
import android.view.KeyEvent as NativeKeyEvent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.jhonatan.tvos.ui.components.LocalLastFocus
import com.jhonatan.tvos.ui.components.LastFocus
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.ThemeColors
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.Sky
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.data.darken
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import com.jhonatan.tvos.ui.theme.brush
import kotlinx.coroutines.delay
import java.util.Date

/** Margen lateral de todas las pantallas (deja libre el borde que algunas TV recortan). */
val SidePadding = 48.dp

/** Secciones, en el orden del panel. */
enum class Section(@StringRes val label: Int, @DrawableRes val icon: Int) {
    HOME(R.string.section_home, R.drawable.ic_home),
    SEARCH(R.string.section_search, R.drawable.ic_search),
    SCENES(R.string.section_scenes, R.drawable.ic_bolt),
    THEMES(R.string.section_themes, R.drawable.ic_palette),
    SETTINGS(R.string.section_settings, R.drawable.ic_settings),
}

@StringRes
fun SceneId.label() = when (this) {
    SceneId.DAY -> R.string.scene_day
    SceneId.AFTERNOON -> R.string.scene_afternoon
    SceneId.NIGHT -> R.string.scene_night
}

/** Imagen de fondo del momento y el color de su app, para cuando no hay imagen o no llena la pantalla. */
data class Art(
    val image: ImageBitmap?,
    val tint: Color,
    /** La misma imagen desenfocada, si no llena la pantalla. */
    val soft: ImageBitmap? = null,
) {
    /** Ancha y con detalle suficiente para ocupar toda la pantalla sin recortar lo importante. */
    val wide: Boolean get() = image != null && image.width >= 480 && image.width >= image.height * 1.3f
}

/** Fondo a pantalla completa. Una imagen vertical o pequeña se ve entera sobre ella misma desenfocada, que es la que se mueve con [zoom]. */
@Composable
fun Backdrop(art: Art, modifier: Modifier = Modifier, zoom: () -> Float = { 1f }) {
    val closer = Modifier.fillMaxSize().graphicsLayer {
        scaleX = zoom()
        scaleY = scaleX
        // Hacia la derecha, donde no está el título.
        transformOrigin = TransformOrigin(0.68f, 0.45f)
    }
    val image = art.image
    Box(modifier.fillMaxSize().clipToBounds().background(Brush.linearGradient(listOf(darken(art.tint, 0.72f), darken(art.tint, 0.4f))))) {
        if (image == null) return@Box
        if (art.wide) Image(image, null, contentScale = ContentScale.Crop, modifier = closer)
        else {
            art.soft?.let {
                Image(it, null, contentScale = ContentScale.Crop, modifier = closer)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
            }
            val ratio = image.width.toFloat() / image.height
            val size = if (ratio < 1) Modifier.height(330.dp) else Modifier.width(300.dp)
            Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.align(Alignment.TopEnd).padding(top = 34.dp, end = 224.dp).then(size).aspectRatio(ratio).clip(RoundedCornerShape(16.dp)))
        }
    }
}

/** Fondo del tema, con su foto. */
@Composable
fun ThemeBackdrop(theme: ThemeColors, photo: ImageBitmap?) {
    val brush = remember(theme) { theme.brush() }
    Box(Modifier.fillMaxSize().background(brush)) {
        if (photo != null) {
            Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (theme.dim > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = theme.dim / 100f)))
        }
    }
}

/**
 * Marco de las secciones. El panel se abre desde el perfil, arriba a la derecha:
 * si ▲ no encuentra nada más arriba, llega a él ([content] recibe con qué marcarlo).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DeckFrame(
    /** El panel está encima: al cerrarse, el foco vuelve a donde estaba. */
    covered: Boolean,
    content: @Composable BoxScope.(pill: FocusRequester) -> Unit,
) {
    val focus = LocalFocusManager.current
    val last = remember { LastFocus() }
    val pill = remember { FocusRequester() }
    var wasCovered by remember { mutableStateOf(false) }
    val holds = remember { BooleanArray(1) }
    LaunchedEffect(covered) {
        if (!covered && wasCovered) {
            runCatching { last.at?.requestFocus() }
            // Si lo que tenía el foco ya no está ni la sección pidió el suyo, a lo primero que haya: nunca se queda sin foco.
            repeat(3) { withFrameNanos { } }
            if (!holds[0]) focus.moveFocus(FocusDirection.Enter)
            if (!holds[0]) runCatching { pill.requestFocus() }
        }
        wasCovered = covered
    }
    Box(
        Modifier
            .fillMaxSize()
            .onKeyEvent { event ->
                val n = event.nativeKeyEvent
                if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_UP || n.action != NativeKeyEvent.ACTION_DOWN) return@onKeyEvent false
                if (!focus.moveFocus(FocusDirection.Up)) runCatching { pill.requestFocus() }
                true
            }
            .onFocusChanged { holds[0] = it.hasFocus }
            .focusGroup(),
    ) { CompositionLocalProvider(LocalLastFocus provides last) { content(pill) } }
}

/** Fila que se rellena al recibir el foco. */
@Composable
fun MenuRow(
    description: String,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    current: Boolean = false,
    onFocused: () -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.RowScope.(Color) -> Unit,
) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(if (focused) t.accent else if (current) t.tile else Color.Transparent, RoundedCornerShape(13.dp))
            .semantics { contentDescription = description }
            .remoteClickable(onClick = onClick, onFocus = {
                focused = it
                if (it) onFocused()
            })
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content(if (focused) t.onAccent else t.fg) }
}

/** Hora, que se actualiza al cambiar el minuto. */
@Composable
fun clock(): String {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    return DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Date(now)).toString()
}

/** Clima, hora y quién usa la TV, arriba a la derecha. OK abre el panel. */
@Composable
fun BoxScope.StatusPill(weather: WeatherNow?, profile: Profile?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = LocalTv.current
    val fallback = stringResource(R.string.profile_default)
    val name = stringResource(R.string.panel_open)
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.align(Alignment.TopEnd).padding(top = 26.dp, end = 40.dp).height(40.dp).then(modifier)
            .focusRing(focused, 20.dp, gap = 0.dp)
            .background(t.card.copy(alpha = 0.76f), RoundedCornerShape(20.dp))
            .semantics { contentDescription = name }
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(start = 16.dp, end = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (weather != null) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(weather.icon(), 18.dp, t.fg)
            TvText("${weather.tempC}°", 15.sp, weight = FontWeight.SemiBold)
        }
        TvText(clock(), 15.sp, weight = FontWeight.SemiBold)
        if (profile != null) ProfileAvatar(profile, 30.dp, fallback) else Glyph(R.drawable.ic_control, 22.dp, t.fg, Modifier.padding(horizontal = 4.dp))
    }
}

@DrawableRes
fun WeatherNow.icon(): Int = when (Weather.sky(code)) {
    Sky.CLEAR -> {
        // Con la hora de la ciudad, que puede no ser la de la TV.
        val offset = utcOffsetSeconds ?: (java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000)
        val minute = Math.floorMod(System.currentTimeMillis() / 1000 + offset, 86_400L).toInt() / 60
        if (minute in sunrise until sunset) R.drawable.ic_sun else R.drawable.ic_moon
    }
    Sky.CLOUDY -> R.drawable.ic_cloud
    Sky.FOG -> R.drawable.ic_fog
    Sky.RAIN -> R.drawable.ic_rain
    Sky.SNOW -> R.drawable.ic_snow
    Sky.STORM -> R.drawable.ic_storm
}

/** Título grande de una sección. */
@Composable
fun BoxScope.SectionTitle(text: String) = TvText(text, 30.sp, weight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.TopStart).padding(start = SidePadding, top = 34.dp))

/** Panel translúcido. Sin desenfoque: en una TV con poca memoria costaría fluidez. */
@Composable
fun Panel(modifier: Modifier = Modifier, alpha: Float = 0.92f, content: @Composable BoxScope.() -> Unit) {
    val t = LocalTv.current
    val shape = RoundedCornerShape(t.radius)
    Box(modifier.background(t.card.copy(alpha = alpha), shape).border(1.dp, t.line, shape), content = content)
}

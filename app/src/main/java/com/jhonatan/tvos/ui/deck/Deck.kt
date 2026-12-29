package com.jhonatan.tvos.ui.deck

import android.text.format.DateFormat
import android.view.KeyEvent as NativeKeyEvent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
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
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.Sky
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.data.darken
import com.jhonatan.tvos.ui.components.AppFace
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.displayName
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.delay
import java.util.Date

/** Margen lateral de todas las pantallas (deja libre el borde que algunas TV recortan). */
val SidePadding = 48.dp
private val PanelRadius = 26.dp
private const val MENU_APPS = 4

/** Secciones, en el orden del menú lateral. */
enum class Section(@StringRes val label: Int, @DrawableRes val icon: Int) {
    SEARCH(R.string.section_search, R.drawable.ic_search),
    HOME(R.string.section_home, R.drawable.ic_home),
    APPS(R.string.section_apps, R.drawable.ic_apps),
    SCENES(R.string.section_scenes, R.drawable.ic_bolt),
    CONTROL(R.string.section_control, R.drawable.ic_control),
    SETTINGS(R.string.section_settings, R.drawable.ic_settings),
}

@StringRes
fun SceneId.label() = when (this) {
    SceneId.DAY -> R.string.scene_day
    SceneId.AFTERNOON -> R.string.scene_afternoon
    SceneId.NIGHT -> R.string.scene_night
}

/** Imagen de fondo del momento y el color de su app, para cuando no hay imagen o no llena la pantalla. */
data class Art(val image: ImageBitmap?, val tint: Color) {
    /** Ancha y con detalle suficiente para ocupar toda la pantalla sin recortar lo importante. */
    val wide: Boolean get() = image != null && image.width >= 480 && image.width >= image.height * 1.3f
}

/** Fondo a pantalla completa. Una imagen vertical o pequeña se ve entera sobre el color de la app. */
@Composable
fun Backdrop(art: Art, modifier: Modifier = Modifier) {
    val image = art.image
    Box(modifier.fillMaxSize().background(Brush.linearGradient(listOf(darken(art.tint, 0.72f), darken(art.tint, 0.4f))))) {
        if (image == null) return@Box
        if (art.wide) Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else {
            val ratio = image.width.toFloat() / image.height
            val size = if (ratio < 1) Modifier.height(330.dp) else Modifier.width(300.dp)
            Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.align(Alignment.TopEnd).padding(top = 34.dp, end = 224.dp).then(size).aspectRatio(ratio).clip(RoundedCornerShape(16.dp)))
        }
    }
}

/**
 * Marco de las secciones: el contenido y el menú lateral, que se abre con ◀ desde el borde
 * o llevando el puntero al borde izquierdo.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DeckFrame(
    section: Section,
    menuOpen: Boolean,
    /** Hay algo encima (el menú o Control): al cerrarse, el foco vuelve a donde estaba. */
    covered: Boolean,
    profile: Profile?,
    apps: List<TvApp>,
    onMenu: (Boolean) -> Unit,
    onProfile: () -> Unit,
    onSection: (Section) -> Unit,
    onLaunch: (TvApp) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val focus = LocalFocusManager.current
    val inside = remember { FocusRequester() }
    var wasCovered by remember { mutableStateOf(false) }
    LaunchedEffect(covered) {
        if (covered) runCatching { inside.saveFocusedChild() }
        else if (wasCovered) runCatching { inside.restoreFocusedChild() }
        wasCovered = covered
    }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .onKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_LEFT || n.action != NativeKeyEvent.ACTION_DOWN) return@onKeyEvent false
                    // Al mantener ◀ se llega al borde pero no se abre el menú sin querer.
                    if (!focus.moveFocus(FocusDirection.Left) && n.repeatCount == 0) onMenu(true)
                    true
                }
                .focusRequester(inside)
                .focusGroup(),
            content = content,
        )
        if (menuOpen) SideMenu(section, profile, apps, onMenu, onProfile, onSection, onLaunch)
        else Box(
            Modifier.width(14.dp).fillMaxHeight().pointerInput(Unit) {
                awaitPointerEventScope { while (true) if (awaitPointerEvent().type == PointerEventType.Enter) onMenu(true) }
            },
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SideMenu(
    section: Section,
    profile: Profile?,
    apps: List<TvApp>,
    onMenu: (Boolean) -> Unit,
    onProfile: () -> Unit,
    onSection: (Section) -> Unit,
    onLaunch: (TvApp) -> Unit,
) {
    val t = LocalTv.current
    val fallback = stringResource(R.string.profile_default)
    val current = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { current.requestFocus() }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.horizontalGradient(0f to Color(0xB3000000), 0.6f to Color.Transparent))
            .pointerInput(Unit) { detectTapGestures { onMenu(false) } },
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .width(250.dp)
                .fillMaxHeight()
                .background(t.card, RoundedCornerShape(PanelRadius))
                .border(1.dp, t.line, RoundedCornerShape(PanelRadius))
                .onPreviewKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_RIGHT) return@onPreviewKeyEvent false
                    if (n.action == NativeKeyEvent.ACTION_DOWN) onMenu(false)
                    true
                }
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            MenuRow(stringResource(R.string.cc_switch_profile), 44.dp, onProfile) { fg ->
                if (profile != null) ProfileAvatar(profile, 32.dp, fallback)
                TvText(profile?.displayName(fallback) ?: fallback, 16.sp, weight = FontWeight.Bold, color = fg, modifier = Modifier.weight(1f))
                TvText(clock(), 14.sp, color = fg.copy(alpha = 0.75f))
            }
            Box(Modifier.height(8.dp))
            Section.entries.forEach { s ->
                val name = stringResource(s.label)
                MenuRow(name, 40.dp, { onSection(s) }, if (s == section) Modifier.focusRequester(current) else Modifier, s == section) { fg ->
                    Glyph(s.icon, 21.dp, fg)
                    TvText(name, 15.5.sp, weight = FontWeight.SemiBold, color = fg)
                }
            }
            if (apps.isNotEmpty()) TvText(
                stringResource(R.string.menu_apps), 13.sp, weight = FontWeight.SemiBold, color = t.fgMuted,
                modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
            )
            apps.take(MENU_APPS).forEach { app ->
                MenuRow(app.label, 36.dp, { onLaunch(app) }) { fg ->
                    AppFace(app, Modifier.size(36.dp, 20.dp).clip(RoundedCornerShape(5.dp)))
                    TvText(app.label, 15.sp, weight = FontWeight.Medium, color = fg)
                }
            }
        }
    }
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
            .background(if (focused) t.fg else if (current) t.tile else Color.Transparent, RoundedCornerShape(13.dp))
            .semantics { contentDescription = description }
            .remoteClickable(onClick = onClick, onFocus = {
                focused = it
                if (it) onFocused()
            })
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content(if (focused) t.card else t.fg) }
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

/** Clima, hora y perfil, arriba a la derecha. OK cambia de perfil. */
@Composable
fun BoxScope.StatusPill(weather: WeatherNow?, profile: Profile?, onProfile: () -> Unit) {
    val t = LocalTv.current
    val fallback = stringResource(R.string.profile_default)
    Pressable(onProfile, stringResource(R.string.cc_switch_profile), 20.dp, Modifier.align(Alignment.TopEnd).padding(top = 26.dp, end = 40.dp)) {
        Row(
            Modifier.height(40.dp).background(t.card.copy(alpha = 0.76f), RoundedCornerShape(20.dp)).padding(start = 16.dp, end = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (weather != null) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(weather.icon(), 18.dp, t.fg)
                TvText("${weather.tempC}°", 15.sp, weight = FontWeight.SemiBold)
            }
            TvText(clock(), 15.sp, weight = FontWeight.SemiBold)
            if (profile != null) ProfileAvatar(profile, 30.dp, fallback)
        }
    }
}

@DrawableRes
private fun WeatherNow.icon(): Int = when (Weather.sky(code)) {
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

/** Zona que se puede elegir y que solo se marca al recibir el foco. */
@Composable
fun Pressable(onClick: () -> Unit, description: String, radius: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .focusRing(focused, radius, gap = 0.dp)
            .semantics { contentDescription = description }
            .remoteClickable(onClick = onClick, onFocus = { focused = it }),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Panel translúcido. Sin desenfoque: en una TV con poca memoria costaría fluidez. */
@Composable
fun Panel(modifier: Modifier = Modifier, alpha: Float = 0.92f, content: @Composable BoxScope.() -> Unit) {
    val t = LocalTv.current
    val shape = RoundedCornerShape(PanelRadius)
    Box(modifier.background(t.card.copy(alpha = alpha), shape).border(1.dp, t.line, shape), content = content)
}

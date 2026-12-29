package com.jhonatan.tvos.ui.settings

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.City
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.system.SystemSettings
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.components.TvTextField
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.SectionTitle
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.deck.icon
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import java.util.Locale
import kotlinx.coroutines.launch

/** Adónde lleva cada opción que abre otra pantalla. */
class SettingsActions(
    val onLinkPhone: () -> Unit = {},
    val onForgetPhone: (String) -> Unit = {},
    val onWeatherChanged: () -> Unit = {},
)

/** Mover una app [delta] sitios entre las que se ordenan aquí, ocultarla o volver a mostrarla. */
class AppActions(val onMove: (String, delta: Int) -> Unit, val onHide: (String) -> Unit, val onRestore: (String) -> Unit)

/** Un móvil vinculado y quién lo usa. [profile] null = todavía no ha abierto la app nueva. */
class PhoneRow(val id: String, val name: String, val profile: Profile?, val active: Boolean)

/** Ajustes en una sola pantalla: apps arriba y, debajo, clima, móviles y esta TV. */
@Composable
fun SettingsScreen(
    settings: UserSettings,
    /** Las que se ordenan aquí: sin las favoritas, que se eligen en el móvil. */
    apps: List<TvApp>,
    hidden: List<TvApp>,
    /** Las favoritas las manda el móvil. */
    favoritesOnPhone: Boolean,
    /** App que se llega moviendo desde el Inicio. */
    grab: String?,
    weather: WeatherNow?,
    phones: List<PhoneRow>,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
    appActions: AppActions,
    actions: SettingsActions,
) {
    val t = LocalTv.current
    val first = remember { FocusRequester() }
    // De lo primero de cada tarjeta se sube a las apps, no a la tarjeta de al lado.
    val appsRow = remember { FocusRequester() }
    val top = Modifier.focusProperties { up = appsRow }
    var hint by remember { mutableStateOf<String?>(null) }
    val taken = remember { grab?.takeIf { g -> apps.any { it.packageName == g } } }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (taken == null) runCatching { first.requestFocus() }
    }
    Box(Modifier.fillMaxSize()) {
        SectionTitle(stringResource(R.string.section_settings))
        Column(
            Modifier.padding(top = 82.dp, bottom = 32.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                val sizes = Density.entries
                Choice(
                    stringResource(R.string.set_per_row), sizes.map { "${it.columns}" }, settings.density.ordinal,
                    { i -> onChange { it.copy(density = sizes[i]) } }, Modifier.focusRequester(first),
                )
                Line()
                CardTitle(if (favoritesOnPhone) R.string.set_order_rest else R.string.set_order)
                AppsRow(apps, hidden, taken, appActions, Modifier.focusRequester(appsRow)) { hint = it }
            }
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Card(Modifier.weight(1f).fillMaxHeight()) { WeatherCard(weather, top, actions.onWeatherChanged) }
                Card(Modifier.weight(1f).fillMaxHeight()) { Phones(phones, top, actions) }
                Card(Modifier.weight(1f).fillMaxHeight()) { ThisTv(settings, top, onChange) }
            }
        }
        TvText(
            hint ?: stringResource(R.string.set_hint), 13.sp, color = t.fgMuted,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = SidePadding, bottom = 9.dp),
        )
    }
}

/** Todas en una fila: OK toma una y ◀ ▶ la mueven; mantener OK la oculta. Las ocultas van al final. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun AppsRow(apps: List<TvApp>, hidden: List<TvApp>, taken: String?, actions: AppActions, modifier: Modifier, onHint: (String?) -> Unit) {
    var grabbed by remember { mutableStateOf(taken) }
    var focused by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf(taken) }
    val all = remember(apps, hidden) { apps.map { it to false } + hidden.map { it to true } }
    val list = rememberLazyListState((apps.indexOfFirst { it.packageName == taken } - 2).coerceAtLeast(0))
    val stops = remember { HashMap<String, FocusRequester>() }
    fun stop(pkg: String) = stops.getOrPut(pkg) { FocusRequester() }
    LaunchedEffect(Unit) {
        if (taken == null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { stop(taken).requestFocus() }
    }
    // La que se mueve no sale de la vista.
    LaunchedEffect(all, grabbed) {
        val at = all.indexOfFirst { it.first.packageName == grabbed }
        if (at < 0) return@LaunchedEffect
        // La fila se recoloca antes de medir.
        withFrameNanos { }
        val seen = list.layoutInfo.visibleItemsInfo
        val width = list.layoutInfo.viewportEndOffset
        val item = seen.firstOrNull { it.index == at }
        if (item == null || item.offset < 0 || item.offset + item.size > width - list.layoutInfo.afterContentPadding) list.animateScrollToItem((at - 3).coerceAtLeast(0))
    }
    BackHandler(enabled = grabbed != null) { grabbed = null }
    /** El foco pasa a la vecina antes de que la app cambie de sitio: si no, se iría con ella o se perdería. */
    fun leave(i: Int) {
        val next = all.getOrNull(i + 1) ?: all.getOrNull(i - 1) ?: return
        runCatching { stop(next.first.packageName).requestFocus() }
    }
    val name = all.firstOrNull { it.first.packageName == (grabbed ?: focused) }
    val hint = when {
        name == null -> null
        grabbed != null -> stringResource(R.string.set_hint_moving, name.first.label)
        name.second -> stringResource(R.string.set_hint_hidden)
        else -> stringResource(R.string.set_hint_apps)
    }
    LaunchedEffect(hint) { onHint(hint) }
    val margin = with(LocalDensity.current) { 40.dp.toPx() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(margin) { Margin(margin) }) {
        LazyRow(
            modifier.fillMaxWidth().onFocusChanged {
                // Al aparecer también avisa "sin foco": entonces aún no se suelta la que viene del Inicio.
                if (!it.hasFocus && focused != null) {
                    focused = null
                    grabbed = null
                }
            }.focusProperties {
                // Se entra por la última que se eligió o por la primera que se ve, no por la que quede enfrente.
                enter = {
                    val seen = list.layoutInfo.visibleItemsInfo.filter { it.offset >= 0 }
                    (seen.firstOrNull { it.key == last } ?: seen.firstOrNull())?.let { stop(it.key as String) } ?: FocusRequester.Default
                }
            }.focusGroup(),
            state = list,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(all, key = { _, it -> it.first.packageName }) { i, (app, off) ->
                val pkg = app.packageName
                Box {
                    AppTile(
                        app, 106.dp, name = TileName.NEVER, grabbed = grabbed == pkg,
                        modifier = Modifier.focusProperties { if (i == all.lastIndex) right = FocusRequester.Cancel }.focusRequester(stop(pkg)).graphicsLayer { alpha = if (off && focused != pkg) 0.45f else 1f },
                        onFocused = {
                            focused = pkg
                            last = pkg
                        },
                        onClick = {
                            if (off) {
                                leave(i)
                                actions.onRestore(pkg)
                            } else grabbed = if (grabbed == pkg) null else pkg
                        },
                        onLongClick = if (off) null else {
                            {
                                grabbed = null
                                leave(i)
                                actions.onHide(pkg)
                            }
                        },
                        onKey = { event ->
                            val n = event.nativeKeyEvent
                            val delta = when (n.keyCode) {
                                NativeKeyEvent.KEYCODE_DPAD_LEFT -> -1
                                NativeKeyEvent.KEYCODE_DPAD_RIGHT -> 1
                                NativeKeyEvent.KEYCODE_DPAD_UP, NativeKeyEvent.KEYCODE_DPAD_DOWN -> 0
                                else -> return@AppTile false
                            }
                            if (grabbed != pkg) return@AppTile false
                            if (n.action == NativeKeyEvent.ACTION_DOWN && delta != 0 && i + delta in apps.indices) actions.onMove(pkg, delta)
                            true
                        },
                    )
                    if (off) Glyph(R.drawable.ic_eye_off, 15.dp, Color.White, Modifier.align(Alignment.TopEnd).zIndex(2f).padding(5.dp))
                }
            }
        }
    }
}

/** Temperatura y ciudad (la misma para todos los perfiles). La ciudad se cambia en su propia fila. */
@Composable
private fun WeatherCard(weather: WeatherNow?, top: Modifier, onWeatherChanged: () -> Unit) {
    val t = LocalTv.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val row = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    val answer = remember { FocusRequester() }
    var manual by remember { mutableStateOf(Weather.manualCity(context)) }
    var editing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<City?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    var back by remember { mutableStateOf(false) }

    fun search() {
        if (query.isBlank()) return
        status = R.string.weather_searching
        result = null
        scope.launch {
            result = Weather.search(query, Locale.getDefault().language)
            status = if (result == null) R.string.weather_not_found else null
        }
    }
    fun close() {
        editing = false
        back = true
    }
    BackHandler(enabled = editing) { close() }
    LaunchedEffect(editing, result) {
        withFrameNanos { }
        if (editing) runCatching { (if (result == null) field else answer).requestFocus() }
        else if (back) runCatching { row.requestFocus() }
    }
    CardTitle(R.string.weather)
    val auto = Weather.autoCity(context)
    if (!editing) {
        Row(Modifier.row(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (weather != null) {
                Glyph(weather.icon(), 32.dp, t.fg)
                TvText("${weather.tempC}°", 28.sp, weight = FontWeight.ExtraBold)
            } else TvText("—", 28.sp, color = t.fgMuted)
        }
        Line()
        Open(stringResource(R.string.weather_city_hint), stringResource(if (manual == null) R.string.set_city_found else R.string.set_city_chosen), manual ?: auto, top.focusRequester(row)) {
            query = ""
            result = null
            status = null
            editing = true
        }
    } else {
        TvTextField(query, { query = it; result = null; status = null }, stringResource(R.string.weather_city_new), top.padding(horizontal = 6.dp).focusRequester(field), width = 256.dp, onDone = ::search)
        val found = result
        if (found != null) Open(found.label, null, stringResource(R.string.set_use), Modifier.focusRequester(answer)) {
            Weather.setManual(context, found)
            manual = found.name
            onWeatherChanged()
            close()
        } else TvText(stringResource(status ?: R.string.weather_type), 13.sp, color = t.fgMuted, maxLines = 2, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        Line()
        Open(stringResource(R.string.set_city_auto), null, auto) {
            if (manual != null) {
                Weather.clearManual(context)
                manual = null
                onWeatherChanged()
            }
            close()
        }
    }
}

/** Quién puede usar la TV. OK sobre un móvil pregunta si se desvincula y otro OK lo confirma. */
@Composable
private fun Phones(phones: List<PhoneRow>, top: Modifier, actions: SettingsActions) {
    val t = LocalTv.current
    var asking by remember { mutableStateOf<String?>(null) }
    val link = remember { FocusRequester() }
    BackHandler(enabled = asking != null) { asking = null }
    CardTitle(R.string.set_phones)
    phones.forEachIndexed { i, p ->
        key(p.id) {
            val who = p.profile
            val title = who?.name?.ifBlank { null } ?: p.name
            val ask = asking == p.id
            Open(
                if (ask) stringResource(R.string.set_unlink_ask, title) else title,
                if (ask) stringResource(R.string.set_unlink_note) else p.name.takeIf { it != title }, "",
                (if (i == 0) top else Modifier).onFocusChanged { if (!it.isFocused && asking == p.id) asking = null },
                lead = { if (who != null) ProfileAvatar(who, 34.dp, p.name) else Glyph(R.drawable.ic_phone, 24.dp, t.fgMuted) },
                end = if (!p.active || ask) null else {
                    { Box(Modifier.background(t.accent, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp)) { TvText(stringResource(R.string.set_using), 12.5.sp, weight = FontWeight.Bold, color = t.onAccent) } }
                },
            ) {
                if (ask) {
                    // El foco pasa a la fila de abajo antes de quitar esta.
                    runCatching { link.requestFocus() }
                    actions.onForgetPhone(p.id)
                } else asking = p.id
            }
        }
        Line()
    }
    Open(stringResource(if (phones.isEmpty()) R.string.set_link_one else R.string.set_link_another), null, "", (if (phones.isEmpty()) top else Modifier).focusRequester(link), onClick = actions.onLinkPhone)
}

@Composable
private fun ThisTv(settings: UserSettings, top: Modifier, onChange: ((UserSettings) -> UserSettings) -> Unit) {
    val context = LocalContext.current
    CardTitle(R.string.set_this_tv)
    // Un interruptor: OK lo cambia y ◀ ▶ pasan a la tarjeta de al lado.
    Open(
        stringResource(R.string.high_contrast), null, "", top,
        end = { Switch(settings.highContrast) },
    ) { onChange { it.copy(highContrast = !it.highContrast) } }
    Line()
    Open(stringResource(R.string.set_all), null, "") { SystemSettings.openSettings(context) }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?" }
    TvText("${stringResource(R.string.app_name)} $version", 12.sp, color = LocalTv.current.fgMuted, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
}

@Composable
private fun Card(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Panel(modifier) { Column(Modifier.fillMaxWidth().padding(10.dp), content = content) }

@Composable
private fun CardTitle(@StringRes text: Int) =
    TvText(stringResource(text), 13.5.sp, weight = FontWeight.SemiBold, color = LocalTv.current.fgMuted, modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp))

@Composable
private fun Line() = Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(LocalTv.current.line))

@Composable
private fun RowScope.Titles(title: String, note: String?) = Column(Modifier.weight(1f)) {
    TvText(title, 16.sp, weight = FontWeight.SemiBold)
    if (!note.isNullOrBlank()) TvText(note, 12.5.sp, color = LocalTv.current.fgMuted, maxLines = 2)
}

private fun Modifier.row() = fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 6.dp)

/** Fila que abre algo o hace una acción. */
@Composable
private fun Open(title: String, note: String?, value: String, modifier: Modifier = Modifier, lead: @Composable () -> Unit = {}, end: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .focusRing(focused, 14.dp, gap = 0.dp)
            .background(if (focused) t.fg.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics { contentDescription = title }
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .row(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Titles(title, note)
        if (end != null) end() else {
            if (value.isNotEmpty()) TvText(value, 14.sp, color = t.fgMuted)
            Glyph(R.drawable.ic_chevron, 17.dp, t.fgMuted)
        }
    }
}

/**
 * Fila con un valor entre varios: ◀ ▶ lo cambian y OK pasa al siguiente.
 * [control] dibuja los valores; con el puntero se pulsa el que se quiere.
 */
@Composable
private fun Value(title: String, note: String?, names: List<String>, index: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier, control: @Composable (pick: (Int) -> Unit) -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val pick by rememberUpdatedState(onPick)
    Row(
        modifier
            .onPreviewKeyEvent { event ->
                val n = event.nativeKeyEvent
                val delta = when (n.keyCode) {
                    NativeKeyEvent.KEYCODE_DPAD_LEFT -> -1
                    NativeKeyEvent.KEYCODE_DPAD_RIGHT -> 1
                    else -> return@onPreviewKeyEvent false
                }
                val next = (index + delta).coerceIn(0, names.lastIndex)
                // Al mantener la flecha no se recorren los valores sin querer.
                if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0 && next != index) onPick(next)
                true
            }
            .focusRing(focused, 14.dp, gap = 0.dp)
            .background(if (focused) t.fg.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics { contentDescription = "$title ${names.getOrElse(index) { "" }}" }
            .remoteClickable(onClick = { onPick((index + 1) % names.size) }, onFocus = { focused = it })
            .row(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Titles(title, note)
        Glyph(R.drawable.ic_chevron, 17.dp, if (focused && index > 0) t.fg else Color.Transparent, Modifier.graphicsLayer { rotationZ = 180f })
        control { pick(it) }
        Glyph(R.drawable.ic_chevron, 17.dp, if (focused && index < names.lastIndex) t.fg else Color.Transparent)
    }
}

/** Valores escritos uno al lado del otro, con el elegido relleno. */
@Composable
private fun Choice(title: String, options: List<String>, index: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) =
    Value(title, null, options, index, onPick, modifier) { pick ->
        val t = LocalTv.current
        Row(Modifier.background(t.fg.copy(alpha = 0.1f), RoundedCornerShape(18.dp)).padding(3.dp)) {
            options.forEachIndexed { i, name ->
                Box(
                    Modifier.tap { pick(i) }.background(if (i == index) t.fg else Color.Transparent, RoundedCornerShape(15.dp)).padding(horizontal = 13.dp, vertical = 6.dp),
                ) { TvText(name, 13.5.sp, weight = FontWeight.SemiBold, color = if (i == index) t.card else t.fg) }
            }
        }
    }

@Composable
private fun Switch(on: Boolean) {
    val t = LocalTv.current
    Box(
        Modifier.size(46.dp, 27.dp).background(if (on) t.accent else t.fg.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(21.dp).background(Color.White, CircleShape)) }
}

/** Pulsación con el puntero sobre una parte de la fila. */
@Composable
private fun Modifier.tap(onTap: () -> Unit): Modifier {
    val run by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures { run() } }
}

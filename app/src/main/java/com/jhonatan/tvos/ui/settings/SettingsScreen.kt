package com.jhonatan.tvos.ui.settings

import android.text.format.DateUtils
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.City
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.system.Memory
import com.jhonatan.tvos.system.Network
import com.jhonatan.tvos.system.NetworkKind
import com.jhonatan.tvos.system.Power
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.system.SystemSettings
import com.jhonatan.tvos.ui.components.AppFace
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.TvButton
import com.jhonatan.tvos.ui.components.TvTextField
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.grow
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.SectionTitle
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Group(@StringRes val label: Int, @DrawableRes val icon: Int, val from: Color, val to: Color) {
    APPS(R.string.set_apps, R.drawable.ic_apps, Color(0xFFFF8A65), Color(0xFFE0482F)),
    WEATHER(R.string.weather, R.drawable.ic_cloud, Color(0xFF5FD0E8), Color(0xFF1B8FB5)),
    PHONES(R.string.set_phones, R.drawable.ic_phone, Color(0xFF5DDC86), Color(0xFF1F9D4D)),
    TV(R.string.set_this_tv, R.drawable.ic_tv, Color(0xFFA3A9B6), Color(0xFF5F6573)),
}

/** Adónde lleva cada opción que abre otra pantalla. */
class SettingsActions(
    val onReorder: () -> Unit = {},
    val onLinkPhone: () -> Unit = {},
    val onForgetPhone: (String) -> Unit = {},
    val onWeatherChanged: () -> Unit = {},
)

/** Un móvil vinculado y quién lo usa. [profile] null = todavía no ha abierto la app nueva. */
class PhoneRow(val id: String, val name: String, val profile: Profile?, val theme: String, val active: Boolean, val usedAt: Long)

/** Paradas del foco: ▲ ▼ recorren todas las filas, primero la tarjeta izquierda y luego la derecha. */
private class Stops {
    val group = FocusRequester()
    val first = FocusRequester()
    val leftEnd = FocusRequester()
    val rightStart = FocusRequester()
    /** Hay filas que elegir en la tarjeta derecha. */
    var hasRight = false
}

/** Ajustes: grupos en una barra y debajo sus opciones. ◀ ▶ cambian el valor en la misma fila, al instante. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    favorites: List<TvApp>,
    hidden: Int,
    phones: List<PhoneRow>,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
    actions: SettingsActions,
) {
    val t = LocalTv.current
    var group by rememberSaveable { mutableStateOf(Group.APPS) }
    var inRows by remember { mutableStateOf(false) }
    val stops = remember { Stops() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { stops.group.requestFocus() }
    }
    BackHandler(enabled = inRows) { runCatching { stops.group.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        SectionTitle(stringResource(R.string.section_settings))
        Row(
            Modifier
                .padding(start = 28.dp, end = 28.dp, top = 88.dp)
                .fillMaxWidth()
                .background(Color.White.copy(alpha = if (t.isDark) 0.16f else 0.8f), RoundedCornerShape(28.dp))
                .border(1.dp, t.line.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .focusGroup()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Group.entries.forEach { g ->
                GroupTile(
                    g, g == group,
                    Modifier.weight(1f)
                        .focusProperties { down = stops.first }
                        .then(if (g == group) Modifier.focusRequester(stops.group) else Modifier),
                ) { group = g }
            }
        }
        Column(
            Modifier
                .padding(top = 222.dp, bottom = 34.dp)
                .fillMaxSize()
                .onFocusChanged { inRows = it.hasFocus }
                .focusGroup()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
        ) {
            key(group) {
                when (group) {
                    Group.APPS -> Apps(settings, favorites, hidden, stops, onChange, actions.onReorder)
                    Group.WEATHER -> City(stops, actions.onWeatherChanged)
                    Group.PHONES -> Phones(phones, stops, actions)
                    Group.TV -> ThisTv(stops)
                }
            }
        }
        TvText(
            stringResource(if (inRows) R.string.set_hint_rows else R.string.set_hint_groups), 13.sp, color = t.fgMuted,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = SidePadding, bottom = 10.dp),
        )
    }
}

@Composable
private fun GroupTile(group: Group, current: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    val t = LocalTv.current
    val name = stringResource(group.label)
    var focused by remember { mutableStateOf(false) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .grow(focused, 1.08f)
                .focusRing(focused, 14.dp, gap = 0.dp)
                .background(Brush.verticalGradient(listOf(group.from, group.to)), RoundedCornerShape(14.dp))
                .semantics { contentDescription = name }
                .remoteClickable(onClick = onSelect, onFocus = {
                    focused = it
                    if (it) onSelect()
                }),
            contentAlignment = Alignment.Center,
        ) { Glyph(group.icon, 30.dp, Color.White) }
        TvText(name, 13.5.sp, weight = if (current) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (current) t.fg else t.fgMuted, modifier = Modifier.padding(top = 10.dp, bottom = 3.dp))
        Box(Modifier.width(36.dp).height(3.dp).background(if (current) t.fg else Color.Transparent, RoundedCornerShape(2.dp)))
    }
}

@Composable
private fun Apps(settings: UserSettings, favorites: List<TvApp>, hidden: Int, stops: Stops, onChange: ((UserSettings) -> UserSettings) -> Unit, onReorder: () -> Unit) = Card(Modifier.fillMaxWidth()) {
    CardTitle(R.string.set_favorites, settings.density.columns)
    Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        repeat(settings.density.columns) { i ->
            Box(Modifier.weight(1f).aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp))) { favorites.getOrNull(i)?.let { AppFace(it) } }
        }
    }
    Line()
    val sizes = listOf(Density.LARGE to "5", Density.MEDIUM to "6", Density.COMPACT to "7")
    Choice(
        stringResource(R.string.set_per_row), sizes.map { it.second }, sizes.indexOfFirst { it.first == settings.density },
        { i -> onChange { it.copy(density = sizes[i].first) } }, Modifier.start(stops),
    )
    Line()
    Open(stringResource(R.string.reorder_apps), null, if (hidden > 0) pluralStringResource(R.plurals.set_hidden, hidden, hidden) else stringResource(R.string.set_open), onClick = onReorder)
    Line()
    Value(
        stringResource(R.string.high_contrast), null, listOf(stringResource(R.string.cc_sleep_off), stringResource(R.string.set_yes)), if (settings.highContrast) 1 else 0,
        { i -> onChange { it.copy(highContrast = i == 1) } },
    ) { pick -> Switch(settings.highContrast) { pick(if (settings.highContrast) 0 else 1) } }
}

/** Ciudad del clima: automática por IP o elegida a mano (para todos los perfiles). */
@Composable
private fun City(stops: Stops, onWeatherChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = remember { FocusRequester() }
    var manual by remember { mutableStateOf(Weather.manualCity(context)) }
    var editing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<City?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }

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
        // El foco pasa a la fila antes de quitar la tarjeta: si no, se perdería.
        runCatching { pick.requestFocus() }
        editing = false
    }
    BackHandler(enabled = editing) { close() }
    val used = stringResource(R.string.set_city_on)
    Cards(
        stops,
        left = {
            CardTitle(R.string.weather_where)
            val auto = Weather.autoCity(context)
            Open(stringResource(R.string.set_city_auto), if (manual == null && auto.isNotBlank()) auto else stringResource(R.string.set_city_auto_note), if (manual == null) used else "", Modifier.start(stops)) {
                if (manual != null) {
                    Weather.clearManual(context)
                    manual = null
                    onWeatherChanged()
                }
            }
            Line()
            Open(stringResource(R.string.set_city_pick), manual, if (manual != null) used else stringResource(R.string.set_change), Modifier.leftEnd(stops).focusRequester(pick)) {
                query = ""
                result = null
                status = null
                editing = true
            }
        },
        right = if (!editing) null else {
            {
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    runCatching { stops.rightStart.requestFocus() }
                }
                CardTitle(R.string.set_city_pick)
                Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvTextField(query, { query = it }, stringResource(R.string.weather_city_hint), Modifier.rightStart(stops), width = 380.dp, onDone = ::search)
                    val found = result
                    TvText(found?.label ?: status?.let { stringResource(it) }.orEmpty(), 15.sp, color = LocalTv.current.fgMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (found == null) TvButton(stringResource(R.string.weather_search), ::search)
                        else TvButton(stringResource(R.string.weather_save), {
                            Weather.setManual(context, found)
                            manual = found.name
                            onWeatherChanged()
                            close()
                        })
                        TvButton(stringResource(R.string.weather_cancel), ::close)
                    }
                }
            }
        },
    )
}

@Composable
private fun Phones(phones: List<PhoneRow>, stops: Stops, actions: SettingsActions) {
    /** Se está eligiendo cuál desvincular. */
    var removing by remember { mutableStateOf(false) }
    fun close() {
        // El foco pasa a la derecha antes de que las filas dejen de poder elegirse: si no, se perdería.
        runCatching { stops.first.requestFocus() }
        removing = false
    }
    BackHandler(enabled = removing) { close() }
    Cards(
        stops,
        left = {
            CardTitle(if (removing) R.string.set_unlink_which else R.string.set_who)
            if (phones.isEmpty()) Info(stringResource(R.string.set_no_phones), null)
            phones.forEachIndexed { i, p ->
                if (i > 0) Line()
                val who = p.profile
                val title = who?.name?.ifBlank { null } ?: p.name
                val note = listOfNotNull(p.name.takeIf { it != title }, p.theme.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.set_theme_is, it) }).joinToString(" · ")
                val face: @Composable () -> Unit = { if (who != null) ProfileAvatar(who, 40.dp, p.name) else Glyph(R.drawable.ic_phone, 26.dp, LocalTv.current.fgMuted) }
                if (removing) {
                    if (i == 0) LaunchedEffect(Unit) {
                        withFrameNanos { }
                        runCatching { stops.rightStart.requestFocus() }
                    }
                    Open(title, note, stringResource(R.string.set_unlink), if (i == 0) Modifier.focusProperties { up = stops.group }.focusRequester(stops.rightStart) else Modifier, lead = face) {
                        close()
                        actions.onForgetPhone(p.id)
                    }
                } else Info(title, note, lead = face) {
                    val t = LocalTv.current
                    if (p.active) Box(Modifier.background(t.accent, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                        TvText(stringResource(R.string.set_using), 13.sp, weight = FontWeight.Bold, color = t.onAccent)
                    } else if (p.usedAt > 0) TvText(
                        DateUtils.getRelativeTimeSpanString(p.usedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(), 13.5.sp, color = t.fgMuted,
                    )
                }
            }
        },
        right = {
            CardTitle(R.string.set_phones)
            Open(stringResource(if (phones.isEmpty()) R.string.set_link_one else R.string.set_link_another), stringResource(R.string.set_link_note), "", Modifier.start(stops), onClick = actions.onLinkPhone)
            if (phones.isNotEmpty()) {
                Line()
                Open(stringResource(R.string.set_unlink_phone), stringResource(R.string.set_unlink_note), "") { removing = true }
            }
        },
        rightFocusable = false,
    )
    TvText(stringResource(R.string.set_follow), 13.sp, color = LocalTv.current.fgMuted, maxLines = 2, modifier = Modifier.padding(start = 20.dp, top = 14.dp))
}

@Composable
private fun ThisTv(stops: Stops) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val open = stringResource(R.string.set_open)
    var freeing by remember { mutableStateOf(false) }
    var freed by remember { mutableStateOf<Int?>(null) }
    var free by remember { mutableIntStateOf(Memory.availableMb(context)) }
    val total = remember { Memory.totalMb(context) }
    var sleep by remember { mutableIntStateOf(SleepTimer.remainingMinutes(context)) }
    var powerMissing by remember { mutableStateOf(false) }
    Cards(
        stops,
        left = {
            CardTitle(R.string.set_connection)
            val network = remember { Network.kind(context) }
            Open(
                stringResource(if (network == NetworkKind.ETHERNET) R.string.cc_ethernet else R.string.cc_wifi),
                stringResource(if (network == NetworkKind.NONE) R.string.cc_no_network else R.string.cc_connected), open, Modifier.start(stops),
            ) { SystemSettings.openWifi(context) }
            Line()
            Open(stringResource(R.string.cc_picture), stringResource(R.string.set_picture_note), open) { SystemSettings.openPicture(context) }
            Line()
            Open(stringResource(R.string.set_all), null, open, Modifier.leftEnd(stops)) { SystemSettings.openSettings(context) }
        },
        right = {
            CardTitle(R.string.app_name)
            val gained = freed
            Open(
                stringResource(R.string.set_memory),
                if (gained != null) stringResource(R.string.cc_free_of_freed, free, total, gained) else stringResource(R.string.cc_free_of, free, total),
                stringResource(if (freeing) R.string.cc_freeing else R.string.set_memory_free), Modifier.rightStart(stops),
            ) {
                if (!freeing) {
                    freeing = true
                    scope.launch {
                        freed = Memory.freeBackgroundApps(context)
                        free = Memory.availableMb(context)
                        freeing = false
                    }
                }
            }
            Line()
            Open(
                stringResource(R.string.cc_sleep), if (powerMissing) stringResource(R.string.cc_power_unavailable) else null,
                if (sleep > 0) stringResource(R.string.cc_sleep_min, sleep) else stringResource(R.string.cc_sleep_off),
            ) {
                // Cicla: no → 15 → 30 → 60 → 90 → no
                val next = SleepTimer.OPTIONS_MIN.firstOrNull { it > sleep } ?: 0
                if (next > 0 && !Power.isAvailable(context)) powerMissing = true
                else {
                    SleepTimer.set(context, next)
                    sleep = next
                }
            }
            Line()
            val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?" }
            Info(stringResource(R.string.set_version), version)
        },
    )
}

private fun Modifier.start(s: Stops) = focusProperties { up = s.group }.focusRequester(s.first)
private fun Modifier.leftEnd(s: Stops) = focusProperties { if (s.hasRight) down = s.rightStart }.focusRequester(s.leftEnd)
private fun Modifier.rightStart(s: Stops) = focusProperties { up = s.leftEnd }.focusRequester(s.rightStart)

/** Una o dos tarjetas a media pantalla. */
@Composable
private fun Cards(stops: Stops, left: @Composable ColumnScope.() -> Unit, right: (@Composable ColumnScope.() -> Unit)?, rightFocusable: Boolean = true) {
    stops.hasRight = right != null && rightFocusable
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Card(Modifier.weight(1f), left)
        if (right != null) Card(Modifier.weight(1f), right) else Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Card(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Panel(modifier) { Column(Modifier.fillMaxWidth().padding(10.dp), content = content) }

@Composable
private fun CardTitle(@StringRes text: Int, vararg args: Any) =
    TvText(stringResource(text, *args), 13.5.sp, weight = FontWeight.SemiBold, color = LocalTv.current.fgMuted, modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp))

@Composable
private fun Line() = Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(LocalTv.current.line))

@Composable
private fun RowScope.Titles(title: String, note: String?) = Column(Modifier.weight(1f)) {
    TvText(title, 16.sp, weight = FontWeight.SemiBold)
    if (!note.isNullOrBlank()) TvText(note, 12.5.sp, color = LocalTv.current.fgMuted, maxLines = 2)
}

private fun Modifier.row() = fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 6.dp)

/** Dato que no se puede elegir. */
@Composable
private fun Info(title: String, note: String?, lead: @Composable () -> Unit = {}, end: @Composable () -> Unit = {}) =
    Row(Modifier.row(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        lead()
        Titles(title, note)
        end()
    }

/** Fila que abre algo o hace una acción. */
@Composable
private fun Open(title: String, note: String?, value: String, modifier: Modifier = Modifier, lead: @Composable () -> Unit = {}, onClick: () -> Unit) {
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
        TvText(value, 14.5.sp, color = t.fgMuted)
        Glyph(R.drawable.ic_chevron, 17.dp, t.fgMuted)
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
private fun Switch(on: Boolean, onTap: () -> Unit) {
    val t = LocalTv.current
    Box(
        Modifier.size(46.dp, 27.dp).tap(onTap).background(if (on) t.accent else t.fg.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(21.dp).background(Color.White, CircleShape)) }
}

/** Pulsación con el puntero sobre una parte de la fila. */
@Composable
private fun Modifier.tap(onTap: () -> Unit): Modifier {
    val run by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures { run() } }
}

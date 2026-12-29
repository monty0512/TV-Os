package com.jhonatan.tvos.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.City
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.ThemeMode
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.system.SystemSettings
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.TvButton
import com.jhonatan.tvos.ui.components.TvTextField
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.MenuRow
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.SectionTitle
import com.jhonatan.tvos.ui.theme.Accents
import com.jhonatan.tvos.ui.theme.LocalReducedEffects
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Group(@StringRes val label: Int, @DrawableRes val icon: Int) {
    LOOK(R.string.set_look, R.drawable.ic_palette),
    APPS(R.string.set_apps, R.drawable.ic_apps),
    PHOTOS(R.string.set_photos, R.drawable.ic_photo),
    WEATHER(R.string.weather, R.drawable.ic_cloud),
    PHONES(R.string.set_phones, R.drawable.ic_phone),
    TV(R.string.cc_settings, R.drawable.ic_settings),
}

/** Ajustes: grupos a la izquierda y sus opciones a la derecha. Los cambios se aplican al instante. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    phones: Int,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
    onReorder: () -> Unit,
    onPhoneWallpaper: () -> Unit,
    onPhoneAvatar: () -> Unit,
    onLinkPhone: () -> Unit,
    onWeatherChanged: () -> Unit,
) {
    val context = LocalContext.current
    var group by rememberSaveable { mutableStateOf(Group.LOOK) }
    val current = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { current.requestFocus() }
    }
    Box(Modifier.fillMaxSize()) {
        SectionTitle(stringResource(R.string.section_settings))
        Column(Modifier.padding(start = 36.dp, top = 104.dp).width(236.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Group.entries.forEach { g ->
                val name = stringResource(g.label)
                MenuRow(name, 48.dp, { group = g }, if (g == group) Modifier.focusRequester(current) else Modifier, g == group, onFocused = { group = g }) { fg ->
                    Glyph(g.icon, 21.dp, fg)
                    TvText(name, 16.sp, weight = FontWeight.SemiBold, color = fg)
                }
            }
        }
        Panel(
            Modifier.offset(296.dp, 104.dp).width(616.dp).height(396.dp)
                // Al salir por la izquierda se vuelve al grupo abierto, no al que quede a la misma altura.
                .focusProperties { exit = { if (it == FocusDirection.Left) current else FocusRequester.Default } }
                .focusGroup(),
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                when (group) {
                    Group.LOOK -> Look(settings, onChange)
                    Group.APPS -> {
                        Note(stringResource(R.string.set_apps_note))
                        Section(stringResource(R.string.set_order)) { TvButton(stringResource(R.string.reorder_apps), onClick = onReorder) }
                    }
                    Group.PHOTOS -> {
                        Section(stringResource(R.string.set_background)) { TvButton(stringResource(R.string.wp_open), onClick = onPhoneWallpaper) }
                        Section(stringResource(R.string.set_avatar)) { TvButton(stringResource(R.string.av_open), onClick = onPhoneAvatar) }
                    }
                    Group.WEATHER -> WeatherSection(onWeatherChanged)
                    Group.PHONES -> {
                        Note(if (phones > 0) stringResource(R.string.link_count, phones) else stringResource(R.string.set_no_phones))
                        Row { TvButton(stringResource(R.string.link_open), onClick = onLinkPhone) }
                    }
                    Group.TV -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvButton(stringResource(R.string.set_open), onClick = { SystemSettings.openSettings(context) })
                            TvButton(stringResource(R.string.cc_wifi), onClick = { SystemSettings.openWifi(context) })
                            TvButton(stringResource(R.string.cc_picture), onClick = { SystemSettings.openPicture(context) })
                        }
                        val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?" }
                        Note("TV-Os $version · " + stringResource(if (LocalReducedEffects.current) R.string.perf_reduced else R.string.perf_full))
                    }
                }
            }
        }
    }
}

@Composable
private fun Look(settings: UserSettings, onChange: ((UserSettings) -> UserSettings) -> Unit) {
    val t = LocalTv.current
    Section(stringResource(R.string.theme)) {
        listOf(ThemeMode.DARK to R.string.theme_dark, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.AUTO to R.string.theme_auto).forEach { (mode, label) ->
            TvButton(stringResource(label), onClick = { onChange { it.copy(theme = mode) } }, selected = settings.theme == mode)
        }
    }
    Section(stringResource(R.string.accent)) {
        val names = listOf(R.string.accent_blue, R.string.accent_orange, R.string.accent_green, R.string.accent_purple)
        Accents.forEachIndexed { i, color ->
            val name = stringResource(names[i])
            var focused by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .size(46.dp)
                    .then(if (focused) Modifier.border(4.dp, t.fg, CircleShape) else if (settings.accent == i) Modifier.border(2.dp, t.fgMuted, CircleShape) else Modifier)
                    .padding(6.dp)
                    .background(color, CircleShape)
                    .semantics { contentDescription = name }
                    .remoteClickable(onClick = { onChange { it.copy(accent = i) } }, onFocus = { focused = it }),
                contentAlignment = Alignment.Center,
            ) { if (settings.accent == i) Glyph(R.drawable.ic_check, 20.dp, t.onAccent) }
        }
    }
    Section(stringResource(R.string.size)) {
        listOf(Density.LARGE to 5, Density.MEDIUM to 6, Density.COMPACT to 7).forEach { (density, n) ->
            TvButton(stringResource(R.string.size_row, n), onClick = { onChange { it.copy(density = density) } }, selected = settings.density == density)
        }
    }
    Section(stringResource(R.string.set_reading)) {
        TvButton(stringResource(R.string.large_text), onClick = { onChange { it.copy(largeText = !it.largeText) } }, selected = settings.largeText)
        TvButton(stringResource(R.string.high_contrast), onClick = { onChange { it.copy(highContrast = !it.highContrast) } }, selected = settings.highContrast)
    }
}

@Composable
private fun Note(text: String) = TvText(text, 15.sp, color = LocalTv.current.fgMuted, maxLines = 4)

/** Ciudad del clima: automática por IP o elegida a mano (para todos los perfiles). */
@Composable
private fun WeatherSection(onWeatherChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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

    Section(stringResource(R.string.weather_where)) {
        if (!editing) {
            val auto = stringResource(R.string.weather_auto)
            val autoCity = Weather.autoCity(context)
            TvButton(
                text = if (manual == null && autoCity.isNotBlank()) "$auto · $autoCity" else auto,
                selected = manual == null,
                onClick = {
                    if (manual != null) {
                        Weather.clearManual(context)
                        manual = null
                        onWeatherChanged()
                    }
                },
            )
            manual?.let { TvButton(text = it, selected = true, onClick = {}) }
            TvButton(text = stringResource(R.string.weather_change), onClick = {
                query = ""
                result = null
                status = null
                editing = true
            })
        } else {
            TvTextField(query, { query = it }, stringResource(R.string.weather_city_hint), width = 260.dp, onDone = ::search)
            TvButton(text = stringResource(R.string.weather_search), onClick = ::search)
            result?.let { city ->
                TvText(city.label, 16.sp, maxLines = 1)
                TvButton(text = stringResource(R.string.weather_save), onClick = {
                    Weather.setManual(context, city)
                    manual = city.name
                    editing = false
                    onWeatherChanged()
                })
            }
            status?.let { TvText(stringResource(it), 15.sp, color = LocalTv.current.fgMuted) }
            TvButton(text = stringResource(R.string.weather_cancel), onClick = { editing = false })
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvText(title, 14.sp, weight = FontWeight.SemiBold, color = LocalTv.current.fgMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

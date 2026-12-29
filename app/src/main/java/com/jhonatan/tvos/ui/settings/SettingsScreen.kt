package com.jhonatan.tvos.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.City
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.system.SystemSettings
import com.jhonatan.tvos.data.themeAt
import com.jhonatan.tvos.ui.components.Card
import com.jhonatan.tvos.ui.components.CardTitle
import com.jhonatan.tvos.ui.components.Choice
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Line
import com.jhonatan.tvos.ui.components.NewPerson
import com.jhonatan.tvos.ui.components.Open
import com.jhonatan.tvos.ui.components.PersonFace
import com.jhonatan.tvos.ui.components.Switch
import com.jhonatan.tvos.ui.components.displayName
import com.jhonatan.tvos.ui.components.row
import com.jhonatan.tvos.ui.themes.themeName
import androidx.compose.foundation.horizontalScroll
import com.jhonatan.tvos.ui.components.TvTextField
import com.jhonatan.tvos.ui.deck.SectionTitle
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.deck.icon
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import java.util.Locale
import kotlinx.coroutines.launch

/** Adónde lleva cada opción que abre otra pantalla. */
class SettingsActions(
    /** Las ocultas, al final de todas las apps. */
    val onHidden: () -> Unit = {},
    val onEditPerson: (Profile) -> Unit = {},
    val onNewPerson: () -> Unit = {},
    val onThemes: () -> Unit = {},
    val onWeatherChanged: () -> Unit = {},
)

/** Ajustes en una sola pantalla: el Inicio, las personas, el clima y esta TV. */
@Composable
fun SettingsScreen(settings: UserSettings, hiddenCount: Int, people: List<Profile>, active: Profile?, hour: Int, weather: WeatherNow?, onChange: ((UserSettings) -> UserSettings) -> Unit, actions: SettingsActions) {
    val t = LocalTv.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    Box(Modifier.fillMaxSize()) {
        SectionTitle(stringResource(R.string.section_settings))
        Column(
            Modifier.padding(top = 82.dp, bottom = 32.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Card(Modifier.weight(1f).fillMaxHeight()) {
                    val sizes = Density.entries
                    CardTitle(R.string.section_home)
                    Choice(stringResource(R.string.set_bar), sizes.map { "${it.columns}" }, settings.density.ordinal, { i -> onChange { it.copy(density = sizes[i]) } }, Modifier.focusRequester(first))
                    Line()
                    Open(stringResource(R.string.set_hidden), null, if (hiddenCount == 0) stringResource(R.string.set_hidden_none) else "$hiddenCount", onClick = actions.onHidden)
                    TvText(stringResource(R.string.set_organize), 12.5.sp, color = t.fgMuted, maxLines = 2, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                }
                Card(Modifier.weight(1f).fillMaxHeight()) { People(people, active, hour, actions) }
            }
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Card(Modifier.weight(1f).fillMaxHeight()) { WeatherCard(weather, Modifier, actions.onWeatherChanged) }
                Card(Modifier.weight(1f).fillMaxHeight()) { ThisTv(settings, Modifier, onChange) }
            }
        }
        TvText(stringResource(R.string.set_hint), 13.sp, color = t.fgMuted, modifier = Modifier.align(Alignment.BottomStart).padding(start = SidePadding, bottom = 9.dp))
    }
}

/** Quién usa la TV: OK edita a la persona; la del aro es la que la está usando. */
@Composable
private fun People(people: List<Profile>, active: Profile?, hour: Int, actions: SettingsActions) {
    val t = LocalTv.current
    val fallback = stringResource(R.string.profile_default)
    CardTitle(R.string.set_people)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        people.forEach { p -> key(p.id) { PersonFace(p, 46.dp, p.id == active?.id, p.displayName(fallback), onClick = { actions.onEditPerson(p) }) } }
        NewPerson(46.dp, onClick = actions.onNewPerson)
    }
    Line()
    val name = active?.settings?.themeAt(hour)?.let { themeName(it) } ?: active?.look?.at(hour)?.name.orEmpty()
    Open(if (active == null || active.name.isBlank()) stringResource(R.string.person_theme) else stringResource(R.string.set_theme_of, active.name), null, name, onClick = actions.onThemes)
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
        TvTextField(query, { query = it; result = null; status = null }, stringResource(R.string.weather_city_new), top.padding(horizontal = 6.dp).focusRequester(field), width = 380.dp, onDone = ::search)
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


package com.jhonatan.tvos.ui.controlcenter

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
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
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.system.Memory
import com.jhonatan.tvos.system.Power
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.system.SystemSettings
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.NewPerson
import com.jhonatan.tvos.ui.components.PersonFace
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.components.TvSlider
import com.jhonatan.tvos.ui.components.displayName
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.rememberVolume
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.Section
import com.jhonatan.tvos.ui.deck.clock
import com.jhonatan.tvos.ui.deck.label
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Lo que enseña el panel. [section] = en TV-Os, la abierta; null = encima de otra app, que se llama [over]. */
class PanelInfo(
    val people: List<Profile>,
    val active: Profile?,
    val apps: List<TvApp>,
    val inputs: List<TvInput>,
    val section: Section?,
    val over: String? = null,
)

class PanelActions(
    /** OK sobre otra persona: pasa a usar la TV. */
    val onPerson: (Profile) -> Unit,
    val onEditPerson: (Profile) -> Unit,
    val onNewPerson: () -> Unit,
    /** null = quitar la escena. */
    val onScene: (SceneId?) -> Unit,
    val onAdjustScene: (SceneId) -> Unit,
    val onSection: (Section) -> Unit,
    val onApp: (TvApp) -> Unit,
    val onAllApps: () -> Unit,
    val onInput: (TvInput) -> Unit,
    val onClose: () -> Unit,
)

private enum class Foot { NONE, MEMORY, INPUTS }

/** Sin Inicio: a él se va con ≡. */
private val Shortcuts = listOf(Section.SEARCH, Section.THEMES, Section.SETTINGS)

/**
 * El panel de la derecha: el mismo en TV-Os y encima de cualquier app, con todo en el mismo sitio.
 * Se abre desde el perfil o manteniendo ≡. El foco queda atrapado dentro; Atrás, ≡ o ◀ lo cierran.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ControlCenter(info: PanelInfo, on: PanelActions) {
    val t = LocalTv.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val fallback = stringResource(R.string.profile_default)
    val volumeRow = remember { FocusRequester() }
    val timer = remember { FocusRequester() }
    val firstInput = remember { FocusRequester() }
    var freeing by remember { mutableStateOf(false) }
    var freedMb by remember { mutableIntStateOf(0) }
    val totalMb = remember { Memory.totalMb(context) }
    var usedMb by remember { mutableIntStateOf(totalMb - Memory.availableMb(context)) }
    var sleepMin by remember { mutableIntStateOf(SleepTimer.remainingMinutes(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            sleepMin = SleepTimer.remainingMinutes(context)
            if (!freeing) usedMb = totalMb - Memory.availableMb(context)
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { volumeRow.requestFocus() }
    }
    var foot by remember { mutableStateOf(Foot.NONE) }
    LaunchedEffect(foot) {
        if (foot != Foot.INPUTS) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstInput.requestFocus() }
    }
    var choosing by remember { mutableStateOf(false) }
    var back by remember { mutableStateOf(false) }
    fun chosen() {
        choosing = false
        back = true
    }
    // Con la ventana ya cerrada, el foco vuelve a su botón.
    LaunchedEffect(back) {
        if (!back) return@LaunchedEffect
        withFrameNanos { }
        runCatching { timer.requestFocus() }
        back = false
    }
    var powerMissing by remember { mutableStateOf(false) }
    var pointed by remember { mutableStateOf<Any?>(null) }
    val point = { what: Any, has: Boolean -> if (has) pointed = what else if (pointed == what) pointed = null }
    val max = remember { Volume.level(context).second }
    val volume = rememberVolume()
    var muted by remember(volume) { mutableStateOf(Volume.isMuted(context)) }

    BackHandler(onBack = on.onClose)
    Box(
        Modifier.fillMaxSize().background(Brush.horizontalGradient((if (info.section == null) 0.45f else 0.35f) to Color(if (info.section == null) 0x00000000 else 0x59000000), 1f to Color(0xB3000000)))
            .pointerInput(Unit) { detectTapGestures { on.onClose() } },
    ) {
        Panel(
            Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 20.dp, bottom = 14.dp).width(352.dp)
                .onKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_LEFT || n.action != NativeKeyEvent.ACTION_DOWN) return@onKeyEvent false
                    // Al mantener ◀ se llega al borde pero no se cierra sin querer.
                    if (!focus.moveFocus(FocusDirection.Left) && n.repeatCount == 0) on.onClose()
                    true
                }
                .focusProperties { exit = { if (choosing) FocusRequester.Default else FocusRequester.Cancel } }.focusGroup()
                .pointerInput(Unit) { detectTapGestures { } },
            alpha = 0.98f,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 3.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        info.people.forEach { p ->
                            key(p.id) {
                                val name = p.displayName(fallback)
                                val current = p.id == info.active?.id
                                Face(name, current) { m -> PersonFace(p, 44.dp, current, name, m, { point(p, it) }, { on.onEditPerson(p) }) { if (current) on.onEditPerson(p) else on.onPerson(p) } }
                            }
                        }
                        Face(stringResource(R.string.person_add), false) { m -> NewPerson(44.dp, m, onClick = on.onNewPerson) }
                    }
                    Round(R.drawable.ic_power, stringResource(R.string.cc_power_off), Modifier) { if (!Power.turnOff(context)) powerMissing = true }
                }
                Hint(pointed, info, fallback)
                if (powerMissing) TvText(stringResource(R.string.cc_power_unavailable), 13.sp, color = Color(0xFFFF9F0A), maxLines = 4, modifier = Modifier.padding(top = 6.dp))
                TvSlider(
                    stringResource(R.string.cc_volume), volume, 0, max, 1,
                    Modifier.padding(top = 9.dp).fillMaxWidth().height(38.dp).background(t.tile, RoundedCornerShape(14.dp)).focusRequester(volumeRow),
                    onChange = { Volume.setPercent(context, (it * 100 + max / 2) / max) },
                    // OK en el volumen: silencia.
                    onClick = {
                        Volume.toggleMute(context)
                        muted = Volume.isMuted(context)
                    },
                ) { Glyph(if (muted) R.drawable.ic_mute else R.drawable.ic_volume, 20.dp, t.fg) }
                val scene = info.active?.settings?.activeScene
                Line(10.dp) {
                    SceneId.entries.forEach { id ->
                        val (icon, from, to) = when (id) {
                            SceneId.DAY -> Triple(R.drawable.ic_sun, 0xFFFFB347, 0xFFF07E3E)
                            SceneId.AFTERNOON -> Triple(R.drawable.ic_sunset, 0xFFFF7B88, 0xFFC93F74)
                            SceneId.NIGHT -> Triple(R.drawable.ic_moon, 0xFF6C74FF, 0xFF3F3FB0)
                        }
                        // Siempre con su línea de valor: al ponerla no se mueve lo de abajo.
                        Quick(icon, stringResource(id.label()), if (scene == id) stringResource(R.string.scene_on) else " ", color(from, to), onFocus = { point(id, it) }, onLongClick = { on.onAdjustScene(id) }) {
                            on.onScene(if (scene == id) null else id)
                        }
                    }
                }
                Line(6.dp) {
                    Shortcuts.forEach { s ->
                        val here = s == info.section
                        Quick(s.icon, stringResource(s.label), null, SolidColor(if (here) t.accent else t.tile), tint = if (here) t.onAccent else t.fg) { on.onSection(s) }
                    }
                }
                (info.apps + null).chunked(4).forEachIndexed { i, line ->
                    Row(Modifier.padding(top = if (i == 0) 9.dp else 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        line.forEach { app -> Box(Modifier.weight(1f)) { if (app != null) AppTile(app, null, { on.onApp(app) }, name = TileName.NEVER) else AllTile(on.onAllApps) } }
                        repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Line(10.dp) {
                    Quick(R.drawable.ic_clock, stringResource(R.string.cc_sleep), if (sleepMin > 0) duration(sleepMin) else stringResource(R.string.cc_sleep_off), color(0xFF8F7BFF, 0xFF5B45D6), Modifier.focusRequester(timer)) {
                        // Sin el servicio de accesibilidad no se podría apagar.
                        sleepMin = SleepTimer.remainingMinutes(context)
                        if (Power.isAvailable(context) || sleepMin > 0) choosing = true else powerMissing = true
                    }
                    Quick(R.drawable.ic_memory, stringResource(R.string.cc_memory), if (freeing) stringResource(R.string.cc_freeing) else stringResource(R.string.cc_used, gigas(usedMb)), color(0xFFFF8A65, 0xFFE0482F)) {
                        if (!freeing) {
                            freeing = true
                            scope.launch {
                                freedMb = Memory.freeBackgroundApps(context)
                                usedMb = totalMb - Memory.availableMb(context)
                                freeing = false
                                foot = Foot.MEMORY
                            }
                        }
                    }
                    Quick(R.drawable.ic_photo, stringResource(R.string.cc_picture), stringResource(R.string.cc_adjust), color(0xFF5DDC86, 0xFF1F9D4D)) {
                        on.onClose()
                        SystemSettings.openPicture(context)
                    }
                    if (info.inputs.isNotEmpty()) Quick(R.drawable.ic_tv, "HDMI", stringResource(R.string.over_inputs, info.inputs.size), color(0xFF5FD0E8, 0xFF1B8FB5)) {
                        foot = if (foot == Foot.INPUTS) Foot.NONE else Foot.INPUTS
                    }
                }
                when (foot) {
                    Foot.NONE -> Unit
                    Foot.MEMORY -> Freed(freedMb, usedMb, totalMb)
                    Foot.INPUTS -> info.inputs.chunked(4).forEachIndexed { i, line ->
                        Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            line.forEachIndexed { j, input -> Chip(input.label, (if (i + j == 0) Modifier.focusRequester(firstInput) else Modifier).weight(1f)) { on.onInput(input) } }
                        }
                    }
                }
            }
        }
    }
    if (choosing) {
        TimerDialog(
            sleepMin,
            onSet = {
                SleepTimer.set(context, it)
                sleepMin = SleepTimer.remainingMinutes(context)
                chosen()
            },
            onClose = ::chosen,
        )
        BackHandler(onBack = ::chosen)
    }
}

private fun color(from: Long, to: Long): Brush = Brush.verticalGradient(listOf(Color(from), Color(to)))

@Composable
private fun Line(top: Dp, content: @Composable RowScope.() -> Unit) = Row(Modifier.padding(top = top), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** MB como GB con un decimal, a la manera del idioma de la TV. */
private fun gigas(mb: Int) = String.format(Locale.getDefault(), "%.1f", mb / 1024f)

/** Resultado de limpiar: cuánto se liberó y cuánta sigue en uso de toda la que tiene la TV. */
@Composable
private fun Freed(freed: Int, used: Int, total: Int) {
    val t = LocalTv.current
    Column(Modifier.padding(top = 8.dp)) {
        Row {
            TvText(if (freed > 0) stringResource(R.string.cc_freed, freed) else stringResource(R.string.cc_freed_none), 12.sp, weight = FontWeight.SemiBold, color = if (t.isDark) Color(0xFF7BE0A3) else Color(0xFF1B7A43), modifier = Modifier.weight(1f))
            TvText(stringResource(R.string.cc_still_used, gigas(used), gigas(total)), 12.sp, weight = FontWeight.SemiBold)
        }
        Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(6.dp).background(t.tile, CircleShape)) {
            Box(Modifier.fillMaxWidth((used.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)).height(6.dp).background(Color(0xFFFF8A65), CircleShape))
        }
    }
}

@Composable
private fun AllTile(onClick: () -> Unit) {
    val t = LocalTv.current
    val name = stringResource(R.string.panel_all_apps)
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9).focusRing(focused, 12.dp, gap = 0.dp).background(t.tile, shape).border(1.dp, t.line, shape)
            .semantics { contentDescription = name }.remoteClickable(onClick = onClick, onFocus = { focused = it }),
        contentAlignment = Alignment.Center,
    ) { TvText(stringResource(R.string.panel_all), 12.5.sp, weight = FontWeight.SemiBold) }
}

/**
 * Qué hace OK sobre la persona o la escena señalada; sin ninguna, encima de qué app está.
 * Va aparte: dentro del panel, al cambiar rehacía las filas de abajo y se perdía el foco. Siempre ocupa su línea.
 */
@Composable
private fun Hint(pointed: Any?, info: PanelInfo, fallback: String) {
    val time = clock()
    val text = when {
        pointed is Profile && pointed.id == info.active?.id -> stringResource(R.string.person_hint_edit)
        pointed is Profile -> stringResource(R.string.person_hint_switch, pointed.displayName(fallback))
        pointed is SceneId -> stringResource(R.string.scene_hint)
        info.section == null -> if (info.over != null) stringResource(R.string.over_app, info.over, time) else time
        else -> " "
    }
    TvText(text, 11.5.sp, color = LocalTv.current.fgMuted, modifier = Modifier.padding(start = 4.dp))
}

/** Cara con su nombre debajo. */
@Composable
private fun Face(name: String, active: Boolean, face: @Composable (Modifier) -> Unit) = Column(Modifier.width(62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    face(Modifier)
    TvText(name, 12.sp, weight = FontWeight.SemiBold, color = if (active) LocalTv.current.fg else LocalTv.current.fgMuted, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Chip(text: String, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(30.dp).background(if (focused) t.fg else t.tile, RoundedCornerShape(11.dp)).semantics { contentDescription = text }
            .remoteClickable(onClick = onClick, onFocus = { focused = it }).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) { TvText(text, 13.sp, weight = FontWeight.SemiBold, color = if (focused) t.card else t.fg) }
}

@Composable
private fun Round(@DrawableRes icon: Int, text: String, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val red = if (t.isDark) Color(0xFFFF8D86) else Color(0xFFC62828)
    Box(
        modifier.size(38.dp).focusRing(focused, 19.dp, gap = 0.dp).background(Color(0xFFFF453A).copy(alpha = if (focused) 0.9f else 0.18f), CircleShape)
            .semantics { contentDescription = text }.remoteClickable(onClick = onClick, onFocus = { focused = it }),
        contentAlignment = Alignment.Center,
    ) { Glyph(icon, 20.dp, if (focused) Color.White else red) }
}

/** Botón de color con su nombre y, debajo, su valor (null = sin él). */
@Composable
private fun RowScope.Quick(
    @DrawableRes icon: Int, title: String, value: String?, fill: Brush, modifier: Modifier = Modifier, tint: Color = Color.White,
    onFocus: (Boolean) -> Unit = {}, onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.fillMaxWidth().height(40.dp).focusRing(focused, 13.dp, gap = 0.dp).background(fill, RoundedCornerShape(13.dp))
                .semantics { contentDescription = title }.remoteClickable(onClick = onClick, onLongClick = onLongClick, onFocus = {
                    focused = it
                    onFocus(it)
                }),
            contentAlignment = Alignment.Center,
        ) { Glyph(icon, 21.dp, tint) }
        TvText(title, 11.5.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
        if (value != null) TvText(value, 10.5.sp, color = LocalTv.current.fgMuted)
    }
}

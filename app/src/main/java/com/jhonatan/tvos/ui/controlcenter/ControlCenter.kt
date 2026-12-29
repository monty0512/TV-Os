package com.jhonatan.tvos.ui.controlcenter

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.system.Inputs
import com.jhonatan.tvos.system.Memory
import com.jhonatan.tvos.system.Network
import com.jhonatan.tvos.system.NetworkKind
import com.jhonatan.tvos.system.Power
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.system.SystemSettings
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.TvSlider
import com.jhonatan.tvos.ui.components.displayName
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.rememberVolume
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.MenuRow
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.Section
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Panel de la derecha: secciones y ajustes rápidos sobre la pantalla actual.
 * Se abre desde el perfil, con el botón ≡ del mando o desde cualquier app.
 * El foco queda atrapado dentro del panel; Atrás, ≡ o ◀ lo cierran.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ControlCenter(
    profile: Profile?,
    /** El móvil de esa persona tiene la app abierta. */
    near: Boolean,
    section: Section,
    onSection: (Section) -> Unit,
    onClose: () -> Unit,
) {
    val t = LocalTv.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val fallback = stringResource(R.string.profile_default)
    val current = remember { FocusRequester() }
    val volumeRow = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { current.requestFocus() }
    }
    var freeing by remember { mutableStateOf(false) }
    var freedMb by remember { mutableStateOf<Int?>(null) }
    var freeMb by remember { mutableIntStateOf(Memory.availableMb(context)) }
    var sleepMin by remember { mutableIntStateOf(SleepTimer.remainingMinutes(context)) }
    // También cambia desde el móvil y con el paso del tiempo.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            sleepMin = SleepTimer.remainingMinutes(context)
        }
    }
    val timer = remember { FocusRequester() }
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
    val inputs = remember { Inputs.list(context) }
    val network = remember { Network.kind(context) }
    val max = remember { Volume.level(context).second }
    val volume = rememberVolume()
    var muted by remember(volume) { mutableStateOf(Volume.isMuted(context)) }

    Box(
        Modifier.fillMaxSize().background(Brush.horizontalGradient(0.35f to Color(0x59000000), 1f to Color(0xB3000000))).pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        Panel(
            Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 20.dp, bottom = 14.dp).width(352.dp)
                .onKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_LEFT || n.action != NativeKeyEvent.ACTION_DOWN) return@onKeyEvent false
                    // Al mantener ◀ se llega al borde pero no se cierra sin querer.
                    if (!focus.moveFocus(FocusDirection.Left) && n.repeatCount == 0) onClose()
                    true
                }
                .focusProperties { exit = { if (choosing) FocusRequester.Default else FocusRequester.Cancel } }.focusGroup()
                .pointerInput(Unit) { detectTapGestures { } },
            alpha = 0.98f,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.height(46.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (profile != null) ProfileAvatar(profile, 36.dp, fallback)
                    Column(Modifier.weight(1f)) {
                        TvText(profile?.displayName(fallback) ?: fallback, 16.sp, weight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (near) Box(Modifier.size(7.dp).background(Color(0xFF3ECF8E), CircleShape))
                            TvText(stringResource(if (near) R.string.phone_near else R.string.phone_away), 12.sp, color = t.fgMuted)
                        }
                    }
                    Round(R.drawable.ic_power, stringResource(R.string.cc_power_off), Modifier.focusProperties { down = volumeRow }) {
                        if (!Power.turnOff(context)) powerMissing = true
                    }
                }
                if (powerMissing) TvText(stringResource(R.string.cc_power_unavailable), 13.sp, color = Color(0xFFFF9F0A), maxLines = 4, modifier = Modifier.padding(top = 6.dp))
                TvSlider(
                    stringResource(R.string.cc_volume), volume, 0, max, 1,
                    Modifier.padding(vertical = 8.dp).fillMaxWidth().height(44.dp).background(t.tile, RoundedCornerShape(14.dp)).focusRequester(volumeRow),
                    onChange = { Volume.setPercent(context, (it * 100 + max / 2) / max) },
                    // OK en el volumen: silencia.
                    onClick = {
                        Volume.toggleMute(context)
                        muted = Volume.isMuted(context)
                    },
                ) { Glyph(if (muted) R.drawable.ic_mute else R.drawable.ic_volume, 20.dp, t.fg) }
                Section.entries.forEach { s ->
                    val name = stringResource(s.label)
                    MenuRow(name, 40.dp, { onSection(s) }, if (s == section) Modifier.focusRequester(current) else Modifier, s == section) { fg ->
                        Glyph(s.icon, 21.dp, fg)
                        TvText(name, 15.5.sp, weight = FontWeight.SemiBold, color = fg)
                    }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Quick(R.drawable.ic_clock, stringResource(R.string.cc_sleep), if (sleepMin > 0) duration(sleepMin) else stringResource(R.string.cc_sleep_off), 0xFF8F7BFF, 0xFF5B45D6, Modifier.focusRequester(timer)) {
                        // Sin el servicio de accesibilidad no se podría apagar.
                        if (Power.isAvailable(context) || sleepMin > 0) choosing = true else powerMissing = true
                    }
                    Quick(
                        R.drawable.ic_memory, stringResource(R.string.cc_memory),
                        when {
                            freeing -> stringResource(R.string.cc_freeing)
                            freedMb != null -> stringResource(R.string.cc_freed, freedMb ?: 0)
                            else -> stringResource(R.string.cc_free, freeMb)
                        },
                        0xFFFF8A65, 0xFFE0482F,
                    ) {
                        if (!freeing) {
                            freeing = true
                            scope.launch {
                                freedMb = Memory.freeBackgroundApps(context)
                                freeMb = Memory.availableMb(context)
                                freeing = false
                            }
                        }
                    }
                    Quick(
                        R.drawable.ic_wifi, stringResource(R.string.cc_network),
                        stringResource(when (network) { NetworkKind.NONE -> R.string.cc_no_network; NetworkKind.ETHERNET -> R.string.cc_ethernet; else -> R.string.cc_wifi }), 0xFF5FD0E8, 0xFF1B8FB5,
                    ) {
                        SystemSettings.openWifi(context)
                        onClose()
                    }
                    Quick(R.drawable.ic_photo, stringResource(R.string.cc_picture), stringResource(R.string.cc_adjust), 0xFF5DDC86, 0xFF1F9D4D) {
                        SystemSettings.openPicture(context)
                        onClose()
                    }
                }
                inputs.chunked(4).forEachIndexed { i, line ->
                    Row(Modifier.padding(top = if (i == 0) 12.dp else 7.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        line.forEach { input ->
                            Chip(input.label, Modifier.weight(1f)) {
                                Inputs.open(context, input)
                                onClose()
                            }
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

@Composable
private fun Chip(text: String, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(36.dp).background(if (focused) t.fg else t.tile, RoundedCornerShape(11.dp)).semantics { contentDescription = text }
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

/** Ajuste rápido: botón de color con su nombre y su valor debajo. */
@Composable
private fun RowScope.Quick(@DrawableRes icon: Int, title: String, value: String, from: Long, to: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.fillMaxWidth().height(46.dp).focusRing(focused, 13.dp, gap = 0.dp).background(Brush.verticalGradient(listOf(Color(from), Color(to))), RoundedCornerShape(13.dp))
                .semantics { contentDescription = title }.remoteClickable(onClick = onClick, onFocus = { focused = it }),
            contentAlignment = Alignment.Center,
        ) { Glyph(icon, 22.dp, Color.White) }
        TvText(title, 11.5.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp))
        TvText(value, 11.sp, color = LocalTv.current.fgMuted)
    }
}

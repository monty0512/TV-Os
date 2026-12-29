package com.jhonatan.tvos.ui.controlcenter

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.launch

/**
 * Control: panel lateral sobre la pantalla actual, con volumen, entradas y ajustes rápidos.
 * Se abre desde el menú, con el botón ≡ del mando o desde cualquier app.
 * El foco queda atrapado dentro del panel; Atrás o ≡ lo cierran.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ControlCenter(profile: Profile?, onSwitchProfile: () -> Unit, onClose: () -> Unit) {
    val t = LocalTv.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fallback = stringResource(R.string.profile_default)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    var freeing by remember { mutableStateOf(false) }
    var freedMb by remember { mutableStateOf<Int?>(null) }
    var freeMb by remember { mutableIntStateOf(Memory.availableMb(context)) }
    val totalMb = remember { Memory.totalMb(context) }
    var sleepMin by remember { mutableIntStateOf(SleepTimer.remainingMinutes(context)) }
    var powerMissing by remember { mutableStateOf(false) }
    val inputs = remember { Inputs.list(context) }
    val network = remember { Network.kind(context) }
    val max = remember { Volume.level(context).second }
    val volume = rememberVolume()
    var muted by remember(volume) { mutableStateOf(Volume.isMuted(context)) }

    Box(Modifier.fillMaxSize().background(Color(0x73000000)).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Panel(
            Modifier.align(Alignment.TopEnd).padding(20.dp).width(400.dp).focusProperties { exit = { FocusRequester.Cancel } }.focusGroup()
                .pointerInput(Unit) { detectTapGestures { } },
            alpha = 0.97f,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp)) {
                MenuRow(stringResource(R.string.cc_switch_profile), 46.dp, onSwitchProfile) { fg ->
                    if (profile != null) ProfileAvatar(profile, 34.dp, fallback)
                    TvText(profile?.displayName(fallback) ?: fallback, 17.sp, weight = FontWeight.Bold, color = fg, modifier = Modifier.weight(1f))
                    TvText(stringResource(R.string.cc_switch_profile), 14.sp, color = fg.copy(alpha = 0.75f))
                }
                TvSlider(
                    stringResource(R.string.cc_volume), volume, 0, max, 1,
                    Modifier.padding(top = 10.dp).fillMaxWidth().height(54.dp).background(t.tile, RoundedCornerShape(14.dp)).focusRequester(first),
                    onChange = { Volume.setPercent(context, (it * 100 + max / 2) / max) },
                    // OK en el volumen: silencia.
                    onClick = {
                        Volume.toggleMute(context)
                        muted = Volume.isMuted(context)
                    },
                ) { Glyph(if (muted) R.drawable.ic_mute else R.drawable.ic_volume, 21.dp, t.fg) }
                if (inputs.isNotEmpty()) {
                    TvText(stringResource(R.string.cc_inputs), 13.sp, weight = FontWeight.SemiBold, color = t.fgMuted, modifier = Modifier.padding(start = 2.dp, top = 14.dp, bottom = 8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        inputs.chunked(3).forEach { line ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                line.forEach { input ->
                                    Wide(R.drawable.ic_tv, input.label, Modifier.weight(1f)) {
                                        Inputs.open(context, input)
                                        onClose()
                                    }
                                }
                                repeat(3 - line.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(R.drawable.ic_clock, stringResource(R.string.cc_sleep), if (sleepMin > 0) stringResource(R.string.cc_sleep_min, sleepMin) else stringResource(R.string.cc_sleep_off), Modifier.weight(1f)) {
                        // Cicla: no → 15 → 30 → 60 → 90 → no
                        val next = SleepTimer.OPTIONS_MIN.firstOrNull { it > sleepMin } ?: 0
                        if (next > 0 && !Power.isAvailable(context)) powerMissing = true else {
                            SleepTimer.set(context, next)
                            sleepMin = next
                        }
                    }
                    Tile(
                        R.drawable.ic_memory, stringResource(R.string.cc_free_memory),
                        when {
                            freeing -> stringResource(R.string.cc_freeing)
                            freedMb != null -> stringResource(R.string.cc_free_of_freed, freeMb, totalMb, freedMb ?: 0)
                            else -> stringResource(R.string.cc_free_of, freeMb, totalMb)
                        },
                        Modifier.weight(1f),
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
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(
                        R.drawable.ic_wifi, stringResource(if (network == NetworkKind.ETHERNET) R.string.cc_ethernet else R.string.cc_wifi),
                        stringResource(if (network == NetworkKind.NONE) R.string.cc_no_network else R.string.cc_connected), Modifier.weight(1f),
                    ) {
                        SystemSettings.openWifi(context)
                        onClose()
                    }
                    Tile(R.drawable.ic_photo, stringResource(R.string.cc_picture), stringResource(R.string.cc_settings), Modifier.weight(1f)) {
                        SystemSettings.openPicture(context)
                        onClose()
                    }
                }
                if (powerMissing) TvText(stringResource(R.string.cc_power_unavailable), 13.sp, color = Color(0xFFFF9F0A), maxLines = 3, modifier = Modifier.padding(top = 10.dp))
                Wide(R.drawable.ic_power, stringResource(R.string.cc_power_off), Modifier.padding(top = 14.dp).fillMaxWidth(), if (t.isDark) Color(0xFFFF8D86) else Color(0xFFC62828)) {
                    if (!Power.turnOff(context)) powerMissing = true
                }
            }
        }
    }
}

/** Botón que se rellena al recibir el foco. */
@Composable
private fun Wide(@DrawableRes icon: Int, text: String, modifier: Modifier, color: Color = LocalTv.current.fg, height: Dp = 42.dp, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) t.card else color
    Row(
        modifier
            .height(height)
            .background(if (focused) t.fg else t.tile, RoundedCornerShape(13.dp))
            .semantics { contentDescription = text }
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, 18.dp, fg)
        TvText(text, 15.sp, weight = FontWeight.SemiBold, color = fg)
    }
}

@Composable
private fun Tile(@DrawableRes icon: Int, title: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier
            .height(78.dp)
            .focusRing(focused, 14.dp, gap = 0.dp)
            .background(t.tile, RoundedCornerShape(14.dp))
            .semantics { contentDescription = title }
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(icon, 19.dp, t.fg)
            TvText(title, 14.5.sp, weight = FontWeight.SemiBold)
        }
        TvText(value, 13.sp, color = t.fgMuted)
    }
}

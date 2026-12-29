package com.jhonatan.tvos.ui.controlcenter

import android.content.Intent
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.jhonatan.tvos.MainActivity
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.AppRepository
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.ProfileStore
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.colorsAt
import com.jhonatan.tvos.system.Inputs
import com.jhonatan.tvos.system.Power
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.system.SystemSettings
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.components.TvSlider
import com.jhonatan.tvos.ui.components.displayName
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.rememberVolume
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.clock
import com.jhonatan.tvos.ui.deck.label
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import com.jhonatan.tvos.ui.theme.tvColors
import kotlinx.coroutines.launch
import java.util.Calendar

/** Favoritas que caben, dejando sitio al Inicio. */
private const val MAX_APPS = 7

/** El panel encima de otra app: lee lo suyo al abrirse, sin depender de que TV-Os esté en pantalla. */
@Composable
fun QuickPanel(front: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { ProfileStore(context.applicationContext) }
    val repo = remember { AppRepository(context.applicationContext) }
    val state by store.state.collectAsState(initial = null)
    var apps by remember { mutableStateOf<List<TvApp>>(emptyList()) }
    val s = state ?: return
    val settings = s.active?.settings ?: UserSettings()
    LaunchedEffect(settings.favorites, settings.order, settings.hidden) {
        apps = repo.loadSome((settings.favorites?.ifEmpty { null } ?: settings.order).filter { it !in settings.hidden }, minOf(MAX_APPS, settings.density.columns))
    }
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val over = remember(front) { front?.let(repo::label) }
    CompositionLocalProvider(LocalTv provides tvColors(settings, hour, s.active?.colorsAt(hour))) {
        QuickPanelContent(
            s.active, over, apps, remember { Inputs.list(context) },
            onScene = { id ->
                scope.launch { store.updateActive { it.copy(activeScene = id) } }
                val volume = id?.let { settings.scene(it).volume } ?: -1
                if (volume >= 0) Volume.setPercent(context, volume)
            },
            onApp = { app ->
                onClose()
                if (app.packageName != front) repo.launchIntent(app.packageName)?.let { runCatching { context.startActivity(it) } }
            },
            onHome = {
                onClose()
                runCatching { context.startActivity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            onInput = {
                onClose()
                Inputs.open(context, it)
            },
            onClose = onClose,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun QuickPanelContent(
    active: Profile?,
    /** Nombre de la app de debajo; null si no se sabe. */
    over: String?,
    apps: List<TvApp>,
    inputs: List<TvInput>,
    onScene: (SceneId?) -> Unit,
    onApp: (TvApp) -> Unit,
    onHome: () -> Unit,
    onInput: (TvInput) -> Unit,
    onClose: () -> Unit,
) {
    val t = LocalTv.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val fallback = stringResource(R.string.profile_default)
    val volumeRow = remember { FocusRequester() }
    val timer = remember { FocusRequester() }
    val firstInput = remember { FocusRequester() }
    var sleepMin by remember { mutableIntStateOf(SleepTimer.remainingMinutes(context)) }
    var choosing by remember { mutableStateOf(false) }
    var back by remember { mutableStateOf(false) }
    var showInputs by remember { mutableStateOf(false) }
    var missing by remember { mutableStateOf(false) }
    val max = remember { Volume.level(context).second }
    val volume = rememberVolume()
    var muted by remember(volume) { mutableStateOf(Volume.isMuted(context)) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { volumeRow.requestFocus() }
    }
    LaunchedEffect(back, showInputs) {
        withFrameNanos { }
        if (back) runCatching { timer.requestFocus() } else if (showInputs) runCatching { firstInput.requestFocus() }
        back = false
    }
    fun chosen() {
        choosing = false
        back = true
    }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0.45f to Color.Transparent, 1f to Color(0xB3000000))).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Panel(
            Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 20.dp, bottom = 14.dp).width(352.dp)
                .onKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_LEFT || n.action != NativeKeyEvent.ACTION_DOWN) return@onKeyEvent false
                    if (!focus.moveFocus(FocusDirection.Left) && n.repeatCount == 0) onClose()
                    true
                }
                .focusProperties { exit = { if (choosing) FocusRequester.Default else FocusRequester.Cancel } }.focusGroup()
                .pointerInput(Unit) { detectTapGestures { } },
            alpha = 0.98f,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (active != null) ProfileAvatar(active, 36.dp, fallback)
                    Column(Modifier.weight(1f)) {
                        TvText(active?.displayName(fallback) ?: fallback, 16.sp, weight = FontWeight.Bold)
                        TvText(if (over != null) stringResource(R.string.over_app, over, clock()) else clock(), 12.sp, color = t.fgMuted)
                    }
                    Round(R.drawable.ic_power, stringResource(R.string.cc_power_off), Modifier.focusProperties { down = volumeRow }) { if (!Power.turnOff(context)) missing = true }
                }
                if (missing) TvText(stringResource(R.string.cc_power_unavailable), 13.sp, color = Color(0xFFFF9F0A), maxLines = 4, modifier = Modifier.padding(top = 6.dp))
                TvSlider(
                    stringResource(R.string.cc_volume), volume, 0, max, 1,
                    Modifier.padding(top = 10.dp).fillMaxWidth().height(42.dp).background(t.tile, RoundedCornerShape(14.dp)).focusRequester(volumeRow),
                    onChange = { Volume.setPercent(context, (it * 100 + max / 2) / max) },
                    onClick = {
                        Volume.toggleMute(context)
                        muted = Volume.isMuted(context)
                    },
                ) { Glyph(if (muted) R.drawable.ic_mute else R.drawable.ic_volume, 20.dp, t.fg) }
                Label(R.string.section_scenes)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val on = active?.settings?.activeScene
                    Quick(R.drawable.ic_sun, stringResource(SceneId.DAY.label()), if (on == SceneId.DAY) stringResource(R.string.scene_on) else "", 0xFFFFB347, 0xFFF07E3E) { onScene(if (on == SceneId.DAY) null else SceneId.DAY) }
                    Quick(R.drawable.ic_sunset, stringResource(SceneId.AFTERNOON.label()), if (on == SceneId.AFTERNOON) stringResource(R.string.scene_on) else "", 0xFFFF7B88, 0xFFC93F74) { onScene(if (on == SceneId.AFTERNOON) null else SceneId.AFTERNOON) }
                    Quick(R.drawable.ic_moon, stringResource(SceneId.NIGHT.label()), if (on == SceneId.NIGHT) stringResource(R.string.scene_on) else "", 0xFF6C74FF, 0xFF3F3FB0) { onScene(if (on == SceneId.NIGHT) null else SceneId.NIGHT) }
                }
                Label(R.string.over_switch)
                (apps + null).chunked(4).forEach { line ->
                    Row(Modifier.padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        line.forEach { app -> Box(Modifier.weight(1f)) { if (app != null) AppTile(app, null, { onApp(app) }, name = TileName.NEVER) else HomeTile(onHome) } }
                        repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Quick(R.drawable.ic_clock, stringResource(R.string.cc_sleep), if (sleepMin > 0) duration(sleepMin) else stringResource(R.string.cc_sleep_off), 0xFF8F7BFF, 0xFF5B45D6, Modifier.focusRequester(timer)) {
                        if (Power.isAvailable(context) || sleepMin > 0) choosing = true else missing = true
                    }
                    Quick(R.drawable.ic_photo, stringResource(R.string.cc_picture), stringResource(R.string.cc_adjust), 0xFF5DDC86, 0xFF1F9D4D) {
                        onClose()
                        SystemSettings.openPicture(context)
                    }
                    if (inputs.isNotEmpty()) Quick(R.drawable.ic_tv, "HDMI", stringResource(R.string.over_inputs, inputs.size), 0xFF5FD0E8, 0xFF1B8FB5) { showInputs = !showInputs }
                }
                if (showInputs) inputs.chunked(4).forEachIndexed { i, line ->
                    Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        line.forEachIndexed { j, input -> Chip(input.label, (if (i + j == 0) Modifier.focusRequester(firstInput) else Modifier).weight(1f)) { onInput(input) } }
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
private fun Label(text: Int) = TvText(stringResource(text), 13.sp, weight = FontWeight.SemiBold, color = LocalTv.current.fgMuted, modifier = Modifier.padding(start = 2.dp, top = 12.dp, bottom = 8.dp))

@Composable
private fun HomeTile(onClick: () -> Unit) {
    val t = LocalTv.current
    val name = stringResource(R.string.section_home)
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9).focusRing(focused, 12.dp, gap = 0.dp).background(t.tile, shape).border(1.dp, t.line, shape)
            .semantics { contentDescription = name }.remoteClickable(onClick = onClick, onFocus = { focused = it }),
        contentAlignment = Alignment.Center,
    ) { Glyph(R.drawable.ic_home, 20.dp, t.fg) }
}

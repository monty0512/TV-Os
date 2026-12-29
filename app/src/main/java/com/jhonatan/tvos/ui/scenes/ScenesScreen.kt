package com.jhonatan.tvos.ui.scenes

import android.view.KeyEvent as NativeKeyEvent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Scene
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.system.Power
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.CardTitle
import com.jhonatan.tvos.ui.deck.DeckCard
import com.jhonatan.tvos.ui.deck.DeckGap
import com.jhonatan.tvos.ui.deck.label
import com.jhonatan.tvos.ui.home.rememberVolume
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

/** Escenas del perfil: a la izquierda se eligen; a la derecha se ajusta la que está puesta. */
@Composable
fun ScenesScreen(
    settings: UserSettings,
    hour: Int,
    inputs: List<TvInput>,
    /** null = quitar la escena. */
    onScene: (SceneId?) -> Unit,
    onAdjust: (SceneId, Scene) -> Unit,
    onOpenInput: (TvInput) -> Unit,
) {
    val context = LocalContext.current
    val active = settings.activeScene
    // Sin escena puesta se enseñan los ajustes de la que tocaría a esta hora; al moverlos, se pone.
    val shown = active ?: when (hour) { in 6..11 -> SceneId.DAY; in 12..18 -> SceneId.AFTERNOON; else -> SceneId.NIGHT }
    val scene = settings.scene(shown)
    val first = remember { FocusRequester() }
    val firstSlider = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(DeckGap)) {
        DeckCard(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                CardTitle(R.drawable.ic_bolt, stringResource(R.string.section_scenes))
                SceneId.entries.forEach { id ->
                    SceneTile(id, id == active, (if (id == shown) Modifier.focusRequester(first) else Modifier).focusProperties { right = firstSlider }) { onScene(if (id == active) null else id) }
                }
            }
        }
        DeckCard(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp)) {
                CardTitle(R.drawable.ic_control, stringResource(R.string.scene_settings, stringResource(shown.label())))
                val max = remember { Volume.level(context).second }
                val level = rememberVolume()
                Slider(stringResource(R.string.scene_brightness), stringResource(R.string.scene_brightness_note), scene.brightness, Scene.MIN_BRIGHTNESS, 100, 5, Modifier.focusRequester(firstSlider)) {
                    onAdjust(shown, scene.copy(brightness = it))
                }
                Divider()
                Slider(stringResource(R.string.scene_warmth), stringResource(R.string.scene_warmth_note), scene.warmth, 0, 100, 5) {
                    onAdjust(shown, scene.copy(warmth = it))
                }
                Divider()
                Slider(stringResource(R.string.cc_volume), stringResource(R.string.scene_volume_note), level, 0, max, 1) {
                    onAdjust(shown, scene.copy(volume = (it * 100 + max / 2) / max))
                }
                QuickButtons(inputs.firstOrNull(), noService = active != null && !Power.isAvailable(context), onOpenInput)
            }
        }
    }
}

@Composable
private fun ColumnScope.SceneTile(id: SceneId, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalTv.current
    val name = stringResource(id.label())
    var focused by remember { mutableStateOf(false) }
    val fg = if (active) Color.White else t.fg
    Row(
        modifier
            .fillMaxWidth()
            .weight(1f)
            .focusRing(focused, 18.dp)
            .background(if (active) Brush.verticalGradient(listOf(Color(0xFF5CC4FF), Color(0xFF1480FF))) else SolidColor(t.tile), RoundedCornerShape(18.dp))
            .semantics { contentDescription = name }
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).background(fg.copy(alpha = if (active) 0.22f else 0.11f), CircleShape), contentAlignment = Alignment.Center) {
            Glyph(
                when (id) {
                    SceneId.DAY -> R.drawable.ic_sun
                    SceneId.AFTERNOON -> R.drawable.ic_sunset
                    SceneId.NIGHT -> R.drawable.ic_moon
                },
                27.dp, fg,
            )
        }
        TvText(name, 19.sp, weight = FontWeight.SemiBold, color = fg, modifier = Modifier.weight(1f))
        if (active) TvText(stringResource(if (focused) R.string.scene_remove else R.string.scene_on), 14.sp, color = fg)
    }
}

/** ◀ ▶ cambian el valor; ▲ ▼ pasan a otra barra. */
@Composable
private fun ColumnScope.Slider(title: String, note: String, value: Int, min: Int, max: Int, step: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    Row(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(vertical = 5.dp)
            .focusRing(focused, 12.dp)
            .semantics { contentDescription = "$title $value" }
            .onPreviewKeyEvent { event ->
                val n = event.nativeKeyEvent
                val delta = when (n.keyCode) {
                    NativeKeyEvent.KEYCODE_DPAD_LEFT -> -step
                    NativeKeyEvent.KEYCODE_DPAD_RIGHT -> step
                    else -> return@onPreviewKeyEvent false
                }
                val next = (value + delta).coerceIn(min, max)
                if (n.action == NativeKeyEvent.ACTION_DOWN && next != value) onChange(next)
                true
            }
            .then(modifier)
            .remoteClickable(onClick = {}, onFocus = { focused = it })
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(118.dp)) {
            TvText(title, 16.sp, weight = FontWeight.SemiBold)
            TvText(note, 13.sp, color = t.fgMuted)
        }
        Canvas(
            Modifier.weight(1f).height(22.dp).pointerInput(min, max, step) {
                // Con el puntero se pulsa directamente el valor.
                detectTapGestures { at ->
                    val radius = 11.dp.toPx()
                    val part = ((at.x - radius) / (size.width - radius * 2)).coerceIn(0f, 1f)
                    change((min + (part * (max - min) / step).roundToInt() * step).coerceIn(min, max))
                }
            },
        ) {
            val bar = 8.dp.toPx()
            val radius = 11.dp.toPx()
            val at = radius + (size.width - radius * 2) * (value - min) / (max - min).coerceAtLeast(1)
            val top = (size.height - bar) / 2
            drawRoundRect(t.line, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
            drawRoundRect(t.accent, Offset(0f, top), Size(at, bar), CornerRadius(bar / 2))
            drawCircle(t.card, radius, Offset(at, size.height / 2))
            drawCircle(t.accent, radius - 3.dp.toPx(), Offset(at, size.height / 2))
        }
        Box(Modifier.width(36.dp), contentAlignment = Alignment.CenterEnd) { TvText("$value", 17.sp, weight = FontWeight.Bold) }
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalTv.current.line))

@Composable
private fun QuickButtons(input: TvInput?, noService: Boolean, onOpenInput: (TvInput) -> Unit) {
    val context = LocalContext.current
    var muted by remember { mutableStateOf(Volume.isMuted(context)) }
    var sleep by remember { mutableIntStateOf(SleepTimer.remainingMinutes(context)) }
    var missing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Sin el servicio de accesibilidad no se puede apagar ni cambiar la imagen.
        if (missing || noService) TvText(stringResource(R.string.service_missing), 13.sp, color = Color(0xFFF5A524), maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (input != null) Quick(R.drawable.ic_tv, input.label, Modifier.weight(1f)) { onOpenInput(input) }
            Quick(if (muted) R.drawable.ic_mute else R.drawable.ic_volume, stringResource(if (muted) R.string.unmute else R.string.mute), Modifier.weight(1f)) {
                Volume.toggleMute(context)
                muted = Volume.isMuted(context)
            }
            Quick(R.drawable.ic_clock, if (sleep > 0) stringResource(R.string.cc_sleep_min, sleep) else stringResource(R.string.sleep), Modifier.weight(1f)) {
                val next = SleepTimer.OPTIONS_MIN.firstOrNull { it > sleep } ?: 0
                if (next > 0 && !Power.isAvailable(context)) missing = true else {
                    SleepTimer.set(context, next)
                    sleep = next
                }
            }
            Quick(R.drawable.ic_power, stringResource(R.string.power_off), Modifier.weight(1f)) { if (!Power.turnOff(context)) missing = true }
        }
    }
}

@Composable
private fun Quick(@DrawableRes icon: Int, text: String, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier
            .height(64.dp)
            .focusRing(focused, 16.dp)
            .background(t.tile, RoundedCornerShape(16.dp))
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Glyph(icon, 20.dp, t.fg)
        TvText(text, 13.5.sp, weight = FontWeight.Medium)
    }
}

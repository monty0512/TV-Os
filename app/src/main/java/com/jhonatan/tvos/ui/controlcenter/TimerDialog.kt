package com.jhonatan.tvos.ui.controlcenter

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

/** "1 h 15 min", sin la parte que sea cero. */
@Composable
fun duration(minutes: Int): String = when {
    minutes < 60 -> stringResource(R.string.cc_sleep_min, minutes)
    minutes % 60 == 0 -> stringResource(R.string.timer_h, minutes / 60)
    else -> stringResource(R.string.timer_h_min, minutes / 60, minutes % 60)
}

/**
 * Temporizador de apagado: una rueda de horas y otra de minutos. ▲ ▼ la giran, ◀ ▶ cambian de rueda y OK confirma.
 * [remaining] son los minutos que faltan del que está en marcha (0 = ninguno). [onSet] con 0 lo cancela.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TimerDialog(remaining: Int, onSet: (Int) -> Unit, onClose: () -> Unit) {
    val t = LocalTv.current
    // Lo que falta sigue corriendo arriba; las ruedas se quedan donde las deja la persona.
    val start = remember { if (remaining > 0) remaining else DEFAULT_MIN }
    var hours by remember { mutableIntStateOf(start / 60) }
    var minutes by remember { mutableIntStateOf(start % 60) }
    val running = remaining > 0
    val first = remember { FocusRequester() }
    val accept = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    // Con 0 h 0 min no hay nada que iniciar.
    val confirm = { if (hours + minutes > 0) onSet(hours * 60 + minutes) }
    Box(Modifier.fillMaxSize().background(Color(0xA6000000)).pointerInput(Unit) { detectTapGestures { onClose() } }, contentAlignment = Alignment.Center) {
        Panel(Modifier.width(560.dp).focusProperties { exit = { FocusRequester.Cancel } }.focusGroup().pointerInput(Unit) { detectTapGestures { } }, alpha = 1f) {
            Column(Modifier.padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TvText(stringResource(if (running) R.string.timer_running else R.string.cc_sleep), 18.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    TvText(if (running) stringResource(R.string.timer_left, duration(remaining)) else stringResource(R.string.timer_note), 14.sp, color = t.fgMuted)
                }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(320.dp).height(236.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().height(52.dp).background(t.fg.copy(alpha = 0.08f), RoundedCornerShape(16.dp)))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Wheel(hours, SleepTimer.MAX_MIN / 60, pluralStringResource(R.plurals.timer_hours, hours), Modifier.focusRequester(first), { hours = it }, confirm)
                            Wheel(minutes, 59, pluralStringResource(R.plurals.timer_minutes, minutes), Modifier.focusProperties { right = accept }, { minutes = it }, confirm)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Action(stringResource(if (running) R.string.timer_change else R.string.timer_start), t.accent, t.onAccent, Modifier.focusRequester(accept), confirm)
                        if (running) Action(stringResource(R.string.timer_cancel), Color(0xFFFF453A).copy(alpha = 0.18f), if (t.isDark) Color(0xFFFF8D86) else Color(0xFFC62828), Modifier) { onSet(0) }
                    }
                }
                TvText(stringResource(if (running) R.string.timer_hint_change else R.string.timer_hint_start), 13.sp, color = t.fgMuted, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private const val DEFAULT_MIN = 30

/** De 0 a [max] dando la vuelta. Se ve lo que viene por arriba y por abajo; con el puntero se pulsa o se usa la rueda. */
@Composable
private fun Wheel(value: Int, max: Int, unit: String, modifier: Modifier, onChange: (Int) -> Unit, onOk: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    fun at(step: Int) = Math.floorMod(value + step, max + 1)
    val turn by rememberUpdatedState<(Int) -> Unit> { onChange(at(it)) }
    Box(
        Modifier.width(156.dp).height(236.dp).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val by = if (e.type == PointerEventType.Scroll) e.changes.first().scrollDelta.y else 0f
                    if (by != 0f) turn(if (by > 0) 1 else -1)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier
                .fillMaxWidth()
                .height(52.dp)
                .onPreviewKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    val step = when (n.keyCode) {
                        NativeKeyEvent.KEYCODE_DPAD_UP -> -1
                        NativeKeyEvent.KEYCODE_DPAD_DOWN -> 1
                        else -> return@onPreviewKeyEvent false
                    }
                    // Al mantener la flecha gira seguido.
                    if (n.action == NativeKeyEvent.ACTION_DOWN) turn(step)
                    true
                }
                .focusRing(focused, 16.dp, gap = 0.dp)
                .semantics { contentDescription = "$value $unit" }
                .remoteClickable(onClick = onOk, onFocus = { focused = it }),
        )
        for (step in -2..2) {
            val far = kotlin.math.abs(step)
            Box(
                Modifier.align(Alignment.CenterStart).offset(y = (step * (42 - far * 2)).dp).width(64.dp).height(38.dp).graphicsLayer { alpha = floatArrayOf(1f, 0.5f, 0.24f)[far] }
                    .then(if (step == 0) Modifier else Modifier.pointerInput(step) { detectTapGestures { turn(step) } }),
                contentAlignment = Alignment.CenterEnd,
            ) { TvText("${at(step)}", intArrayOf(32, 25, 19)[far].sp, weight = if (step == 0) FontWeight.Bold else FontWeight.Medium) }
        }
        Row(Modifier.align(Alignment.CenterStart)) {
            Spacer(Modifier.width(72.dp))
            TvText(unit, 17.sp, weight = FontWeight.Bold)
        }
        if (focused) {
            Glyph(R.drawable.ic_chevron, 16.dp, t.fg, Modifier.align(Alignment.TopCenter).graphicsLayer { rotationZ = -90f })
            Glyph(R.drawable.ic_chevron, 16.dp, t.fg, Modifier.align(Alignment.BottomCenter).graphicsLayer { rotationZ = 90f })
        }
    }
}

@Composable
private fun Action(text: String, color: Color, textColor: Color, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.fillMaxWidth().height(46.dp).focusRing(focused, 14.dp).background(color, RoundedCornerShape(14.dp)).semantics { contentDescription = text }
            .remoteClickable(onClick = onClick, onFocus = { focused = it }),
        contentAlignment = Alignment.Center,
    ) { TvText(text, 15.sp, weight = FontWeight.Bold, color = textColor) }
}

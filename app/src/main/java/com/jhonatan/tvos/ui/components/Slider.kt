package com.jhonatan.tvos.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlin.math.roundToInt

/** ◀ ▶ cambian el valor; ▲ ▼ pasan a otro elemento. Con el puntero se pulsa directamente el valor. */
@Composable
fun TvSlider(title: String, value: Int, min: Int, max: Int, step: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit, onClick: () -> Unit = {}, shown: String = "$value", shownWidth: Dp = 36.dp, track: Brush? = null, label: @Composable RowScope.() -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    val here = remember { BooleanArray(1) }
    Row(
        Modifier
            .semantics { contentDescription = "$title $value" }
            .onPreviewKeyEvent { event ->
                val n = event.nativeKeyEvent
                val delta = when (n.keyCode) {
                    NativeKeyEvent.KEYCODE_DPAD_LEFT -> -step
                    NativeKeyEvent.KEYCODE_DPAD_RIGHT -> step
                    else -> return@onPreviewKeyEvent false
                }
                // Las repeticiones de una flecha que se pulsó en otro sitio (▶ abre el panel) no cambian el valor.
                if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) here[0] = true
                if (!here[0]) return@onPreviewKeyEvent true
                val next = (value + delta).coerceIn(min, max)
                if (n.action == NativeKeyEvent.ACTION_DOWN && next != value) onChange(next)
                true
            }
            .then(modifier)
            .focusRing(focused, 14.dp, gap = 0.dp)
            .remoteClickable(onClick = onClick, onFocus = {
                focused = it
                here[0] = false
            })
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        label()
        Canvas(
            Modifier.weight(1f).height(26.dp).pointerInput(min, max, step) {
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
            if (track != null) drawRoundRect(track, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
            else {
                drawRoundRect(t.fg.copy(alpha = 0.17f), Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
                drawRoundRect(t.accent, Offset(0f, top), Size(at, bar), CornerRadius(bar / 2))
            }
            drawCircle(if (track != null) Color.White else t.accent, radius, Offset(at, size.height / 2))
        }
        if (shown.isNotEmpty()) Box(Modifier.width(shownWidth), contentAlignment = Alignment.CenterEnd) { TvText(shown, if (shownWidth > 36.dp) 14.sp else 17.sp, weight = FontWeight.Bold) }
    }
}

/** Volumen actual; cambia también cuando se ajusta con el mando o el móvil. */
@Composable
fun rememberVolume(): Int {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(Volume.level(context).first) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                level = Volume.level(c).first
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return level
}

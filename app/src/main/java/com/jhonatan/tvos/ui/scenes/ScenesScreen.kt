package com.jhonatan.tvos.ui.scenes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.TvSlider
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.rememberVolume
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.SectionTitle
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.deck.label
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

/** Escenas del perfil: a la izquierda se eligen; a la derecha se ajusta la que está puesta. */
@Composable
fun ScenesScreen(
    settings: UserSettings,
    hour: Int,
    /** null = quitar la escena. */
    onScene: (SceneId?) -> Unit,
    onAdjust: (SceneId, Scene) -> Unit,
) {
    val t = LocalTv.current
    val context = LocalContext.current
    val active = settings.activeScene
    // Sin escena puesta se enseñan los ajustes de la que tocaría a esta hora; al moverlos, se pone.
    val shown = active ?: when (hour) { in 6..11 -> SceneId.DAY; in 12..18 -> SceneId.AFTERNOON; else -> SceneId.NIGHT }
    val scene = settings.scene(shown)
    val card = remember { FocusRequester() }
    val firstSlider = remember { FocusRequester() }
    var adjusting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { card.requestFocus() }
    }
    // En las barras ◀ ▶ cambian el valor: se vuelve a las escenas con OK o Atrás.
    val leave: () -> Unit = { runCatching { card.requestFocus() } }
    BackHandler(enabled = adjusting, onBack = leave)

    Box(Modifier.fillMaxSize()) {
        SectionTitle(stringResource(R.string.section_scenes))
        Column(Modifier.padding(start = SidePadding, top = 112.dp).width(400.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SceneId.entries.forEach { id ->
                SceneCard(id, id == active, (if (id == shown) Modifier.focusRequester(card) else Modifier).focusProperties { right = firstSlider }) {
                    onScene(if (id == active) null else id)
                }
            }
        }
        Panel(Modifier.offset(478.dp, 112.dp).width(434.dp).height(312.dp).onFocusChanged { adjusting = it.hasFocus }.focusGroup()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 18.dp)) {
                TvText(stringResource(R.string.scene_settings, stringResource(shown.label())), 16.sp, weight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, bottom = 6.dp))
                val max = remember { Volume.level(context).second }
                val level = rememberVolume()
                Bar(stringResource(R.string.scene_brightness), stringResource(R.string.scene_brightness_note), scene.brightness, Scene.MIN_BRIGHTNESS, 100, 5, leave, Modifier.focusRequester(firstSlider)) {
                    onAdjust(shown, scene.copy(brightness = it))
                }
                Bar(stringResource(R.string.scene_warmth), stringResource(R.string.scene_warmth_note), scene.warmth, 0, 100, 5, leave) {
                    onAdjust(shown, scene.copy(warmth = it))
                }
                Bar(stringResource(R.string.cc_volume), stringResource(R.string.scene_volume_note), level, 0, max, 1, leave) {
                    onAdjust(shown, scene.copy(volume = (it * 100 + max / 2) / max))
                }
                TvText(stringResource(R.string.scene_lights), 13.sp, color = t.fgMuted, modifier = Modifier.padding(start = 14.dp, top = 8.dp))
            }
        }
        // Sin el servicio de accesibilidad no se puede cambiar la imagen.
        val missing = active != null && !Power.isAvailable(context)
        TvText(
            stringResource(if (missing) R.string.service_missing else if (adjusting) R.string.scene_leave else R.string.scene_own), 14.sp,
            color = if (missing) Color(0xFFF5A524) else t.fgMuted, maxLines = 2, modifier = Modifier.padding(start = SidePadding, end = SidePadding, top = 450.dp),
        )
    }
}

@Composable
private fun SceneCard(id: SceneId, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(id.label())
    var focused by remember { mutableStateOf(false) }
    val (icon, from, to) = when (id) {
        SceneId.DAY -> Triple(R.drawable.ic_sun, Color(0xFF1F6FB8), Color(0xFF3E9BD6))
        SceneId.AFTERNOON -> Triple(R.drawable.ic_sunset, Color(0xFFB84A2C), Color(0xFFD07F35))
        SceneId.NIGHT -> Triple(R.drawable.ic_moon, Color(0xFF2A2A6B), Color(0xFF5A3F9E))
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(92.dp)
            .focusRing(focused, 22.dp, gap = 0.dp)
            .background(Brush.horizontalGradient(listOf(from, to)), RoundedCornerShape(22.dp))
            .semantics { contentDescription = name }
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp).background(Color.White.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) { Glyph(icon, 28.dp, Color.White) }
        TvText(name, 21.sp, weight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
        if (active) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(R.drawable.ic_check, 18.dp, Color.White)
            TvText(stringResource(if (focused) R.string.scene_remove else R.string.scene_on), 14.sp, weight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

@Composable
private fun ColumnScope.Bar(title: String, note: String, value: Int, min: Int, max: Int, step: Int, onLeave: () -> Unit, modifier: Modifier = Modifier, onChange: (Int) -> Unit) =
    TvSlider(title, value, min, max, step, modifier.fillMaxWidth().weight(1f), onChange, onLeave) {
        Column(Modifier.width(120.dp)) {
            TvText(title, 17.sp, weight = FontWeight.SemiBold)
            TvText(note, 13.sp, color = LocalTv.current.fgMuted)
        }
    }

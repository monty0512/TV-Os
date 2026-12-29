package com.jhonatan.tvos.ui.themes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.DefaultTheme
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.Theme
import com.jhonatan.tvos.data.ThemeColors
import com.jhonatan.tvos.data.ThemeKind
import com.jhonatan.tvos.data.ThemeWay
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.hsl
import com.jhonatan.tvos.data.toHsl
import com.jhonatan.tvos.ui.components.Action
import com.jhonatan.tvos.ui.components.ActionKind
import com.jhonatan.tvos.ui.components.AppFace
import com.jhonatan.tvos.ui.components.Choice
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Modal
import com.jhonatan.tvos.ui.components.NameRow
import com.jhonatan.tvos.ui.components.Open
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.Switch
import com.jhonatan.tvos.ui.components.TvSlider
import com.jhonatan.tvos.ui.components.Value
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.SectionTitle
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.deck.ThemeBackdrop
import com.jhonatan.tvos.ui.deck.clock
import com.jhonatan.tvos.ui.people.PhotoDialog
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import com.jhonatan.tvos.ui.theme.tvColors

/** Un color del tema que se está cambiando. */
private class Slot(val name: Int, val get: (Theme) -> Int, val set: (Theme, Int) -> Theme)

private fun List<Int>.with(i: Int, c: Int) = mapIndexed { j, old -> if (j == i) c else old }
private val SolidSlots = listOf(R.string.color_back, R.string.color_cards, R.string.color_text).mapIndexed { i, n -> Slot(n, { it.solid[i] }) { t, c -> t.copy(solid = t.solid.with(i, c)) } }
private val MixSlots = listOf(R.string.color_1, R.string.color_2, R.string.color_3).mapIndexed { i, n -> Slot(n, { it.mix[i] }) { t, c -> t.copy(mix = t.mix.with(i, c)) } }
private val AccentSlot = Slot(R.string.color_accent, { it.accent }) { t, c -> t.copy(accent = c) }

/** Crear o cambiar un tema: a la izquierda se ajusta y a la derecha se ve. [onRemove] null = todavía no está guardado. */
@Composable
fun ThemeEditor(start: Theme, profile: Profile?, apps: List<TvApp>, onSave: (Theme) -> Unit, onClose: () -> Unit, onRemove: (() -> Unit)?) {
    val context = LocalContext.current
    var theme by remember { mutableStateOf(start) }
    var picking by remember { mutableStateOf<Slot?>(null) }
    var photo by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val save = remember { FocusRequester() }
    val list = remember { FocusRequester() }
    // Colores fijos: lo que se edita solo cambia la muestra, y esto se lee siempre.
    CompositionLocalProvider(LocalTv provides remember { tvColors(UserSettings(), 12, DefaultTheme.colors()) }) {
        val t = LocalTv.current
        Modal(first, onClose, scrim = t.card, covered = picking != null || photo) {
            SectionTitle(stringResource(if (onRemove == null) R.string.themes_create else R.string.editor_edit))
            Column(
                Modifier.align(Alignment.TopStart).padding(start = 34.dp, top = 80.dp, bottom = 34.dp).width(392.dp).verticalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                NameRow(stringResource(R.string.person_name), theme.name, { theme = theme.copy(name = it) }, Modifier.focusRequester(first))
                Choice(stringResource(R.string.editor_back), listOf(R.string.editor_solid, R.string.editor_gradient, R.string.editor_photo).map { stringResource(it) }, theme.kind.ordinal, { theme = theme.copy(kind = ThemeKind.entries[it]) })
                when (theme.kind) {
                    ThemeKind.SOLID -> Swatches(R.string.editor_colors, SolidSlots, theme, save) { picking = it }
                    ThemeKind.GRADIENT -> Swatches(R.string.editor_colors, MixSlots, theme, save) { picking = it }
                    ThemeKind.PHOTO -> {
                        Open(stringResource(R.string.editor_image), null, stringResource(if (theme.photo == null) R.string.photo_choose else R.string.photo_change)) { photo = true }
                        Open(stringResource(R.string.editor_only_colors), null, "", end = { Switch(theme.onlyTones) }) { theme = theme.copy(onlyTones = !theme.onlyTones) }
                        if (!theme.onlyTones) {
                            Slide(R.string.editor_blur, theme.blur, 0, 100, 5, "${theme.blur}") { theme = theme.copy(blur = it) }
                            Slide(R.string.editor_dim, theme.dark, 0, 90, 5, "${theme.dark}") { theme = theme.copy(dark = it) }
                        }
                    }
                }
                if (theme.kind == ThemeKind.GRADIENT || theme.kind == ThemeKind.PHOTO && theme.onlyTones) {
                    val ways = listOf(R.string.way_diagonal, R.string.way_across, R.string.way_down, R.string.way_centre).map { stringResource(it) }
                    Value(stringResource(R.string.editor_way), null, ways, theme.way.ordinal, { theme = theme.copy(way = ThemeWay.entries[it]) }) { TvText(ways[theme.way.ordinal], 14.sp, weight = FontWeight.SemiBold) }
                }
                Swatches(R.string.color_accent, listOf(AccentSlot), theme, save) { picking = it }
                if (theme.kind != ThemeKind.SOLID) Slide(R.string.editor_cards, theme.glass, -80, 80, 4, stringResource(if (theme.glass < 0) R.string.editor_cards_light else R.string.editor_cards_dark)) { theme = theme.copy(glass = it) }
                Slide(R.string.editor_corners, theme.corners, 0, 28, 2, "${theme.corners}") { theme = theme.copy(corners = it) }
                Slide(R.string.editor_size, theme.size, 80, 130, 5, "${theme.size} %", Modifier.focusProperties { down = save }.focusRequester(list)) { theme = theme.copy(size = it) }
            }
            Column(Modifier.align(Alignment.TopEnd).padding(end = 40.dp, top = 92.dp).width(470.dp), horizontalAlignment = Alignment.End) {
                Sample(theme, profile, apps)
                Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val above = Modifier.focusProperties { up = list }
                    if (onRemove != null) Action(stringResource(R.string.remove), ActionKind.DANGER, above, onClick = onRemove)
                    Action(stringResource(R.string.editor_discard), ActionKind.PLAIN, above, onClick = onClose)
                    val mine = stringResource(R.string.editor_mine)
                    Action(stringResource(R.string.editor_save), ActionKind.MAIN, above.focusRequester(save), enabled = theme.kind != ThemeKind.PHOTO || theme.photo != null) { onSave(theme.copy(name = theme.name.trim().ifBlank { mine })) }
                }
                Spacer(Modifier.height(12.dp))
                if (!theme.readable()) TvText(stringResource(R.string.color_hard), 13.sp, color = Color(0xFFF5A524), maxLines = 2)
            }
            TvText(stringResource(R.string.editor_hint), 13.sp, color = t.fgMuted, modifier = Modifier.align(Alignment.BottomStart).padding(start = SidePadding, bottom = 9.dp))
        }
        picking?.let { slot ->
            val before = remember(slot) { theme }
            ColorPicker(
                stringResource(slot.name), slot.get(before), theme.readable(), { theme = slot.set(theme, it) }, { picking = null },
                onClose = {
                    theme = before
                    picking = null
                },
            )
        }
        if (photo) PhotoDialog(
            take = { bytes ->
                val saved = Backgrounds.saveThemePhoto(context, bytes)
                if (saved != null) theme = theme.copy(photo = saved.first, tones = saved.second, accent = saved.third)
                saved != null
            },
            onDone = { photo = false }, onClose = { photo = false },
        )
    }
}

@Composable
private fun Slide(title: Int, value: Int, min: Int, max: Int, step: Int, shown: String, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val name = stringResource(title)
    TvSlider(name, value, min, max, step, modifier.fillMaxWidth().height(46.dp), onChange, shown = shown, shownWidth = 60.dp) { TvText(name, 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.width(150.dp)) }
}

/** Colores en fila: cada uno se enfoca por separado y OK lo abre. */
@Composable
private fun Swatches(title: Int, slots: List<Slot>, theme: Theme, end: FocusRequester, onOpen: (Slot) -> Unit) {
    val t = LocalTv.current
    Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TvText(stringResource(title), 16.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        slots.forEachIndexed { i, slot ->
            key(slot) {
                val name = stringResource(slot.name)
                var focused by remember { mutableStateOf(false) }
                Box(
                    (if (i == slots.lastIndex) Modifier.focusProperties { right = end } else Modifier).size(38.dp, 30.dp).focusRing(focused, 9.dp, gap = 1.dp)
                        .background(Color(slot.get(theme)), RoundedCornerShape(9.dp)).border(1.dp, t.fg.copy(alpha = 0.3f), RoundedCornerShape(9.dp))
                        .semantics { contentDescription = name }.remoteClickable(onClick = { onOpen(slot) }, onFocus = { focused = it }),
                )
            }
        }
    }
}

/** Cómo queda la TV con el tema: con las apps de verdad y sin inventar contenido. */
@Composable
private fun Sample(theme: Theme, profile: Profile?, apps: List<TvApp>) {
    val context = LocalContext.current
    val c: ThemeColors = remember(theme) { theme.colors() }
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(c.photo, c.blur) { photo = c.photo?.let { Images.load(context, "file://${Backgrounds.themePhoto(context, it).absolutePath}", 640, 360, c.blur) } }
    CompositionLocalProvider(LocalTv provides remember(c) { tvColors(UserSettings(), 12, c) }) {
        val t = LocalTv.current
        Box(Modifier.width(470.dp).height(264.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))) {
            ThemeBackdrop(c, photo)
            apps.firstOrNull()?.let {
                Column(Modifier.padding(start = 22.dp, top = 20.dp)) {
                    TvText(it.label, 11.sp, weight = FontWeight.SemiBold)
                    TvText(stringResource(R.string.hero_open_app, it.label), 22.sp, weight = FontWeight.ExtraBold, modifier = Modifier.width(270.dp))
                }
            }
            Row(
                Modifier.align(Alignment.TopEnd).padding(14.dp).height(26.dp).background(t.card.copy(alpha = 0.8f), RoundedCornerShape(13.dp)).padding(start = 10.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                TvText(clock(), 10.sp, weight = FontWeight.SemiBold)
                if (profile != null) ProfileAvatar(profile, 18.dp, stringResource(R.string.profile_default))
            }
            Panel(Modifier.offset(22.dp, 92.dp).width(190.dp)) {
                Column(Modifier.padding(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(R.drawable.ic_volume, 14.dp, t.fg)
                        Box(Modifier.weight(1f).height(5.dp).background(t.fg.copy(alpha = 0.2f), RoundedCornerShape(3.dp))) { Box(Modifier.fillMaxWidth(0.45f).height(5.dp).background(t.accent, RoundedCornerShape(3.dp))) }
                        TvText("20", 11.sp, weight = FontWeight.Bold)
                    }
                    Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(24.dp).background(t.accent, RoundedCornerShape(8.dp)).padding(horizontal = 9.dp), contentAlignment = Alignment.CenterStart) {
                        TvText(stringResource(R.string.section_home), 11.sp, weight = FontWeight.SemiBold, color = t.onAccent)
                    }
                    TvText(stringResource(R.string.section_settings), 11.sp, color = t.fgMuted, modifier = Modifier.padding(start = 9.dp, top = 6.dp))
                }
            }
            Panel(Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().height(58.dp), alpha = 0.76f) {
                Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(6) { i -> Box(Modifier.weight(1f).height(38.dp).focusRing(i == 0, 8.dp, gap = 0.dp).clip(RoundedCornerShape(8.dp))) { apps.getOrNull(i)?.let { AppFace(it) } } }
                }
            }
        }
    }
}

private val Hues = listOf(0, 28, 48, 130, 170, 200, 225, 265, 300, 335)
private val Lights = listOf(30, 45, 60, 75)
/** Los colores de la paleta, por filas; al final de cada una, un gris. */
private val Palette = Lights.mapIndexed { row, l -> Hues.map { hsl(it.toFloat(), 0.72f, l / 100f) } + hsl(0f, 0f, floatArrayOf(0f, 0.33f, 0.66f, 1f)[row]) }

/** Se ve al señalarlo. OK lo usa y Atrás ([onClose]) deja el de antes. */
@Composable
private fun ColorPicker(title: String, start: Int, readable: Boolean, onColor: (Int) -> Unit, onUse: () -> Unit, onClose: () -> Unit) {
    val t = LocalTv.current
    val first = remember { FocusRequester() }
    val from = remember { toHsl(start) }
    var hue by remember { mutableFloatStateOf(from[0]) }
    var sat by remember { mutableFloatStateOf(from[1]) }
    var light by remember { mutableFloatStateOf(from[2]) }
    var moved by remember { mutableStateOf(false) }
    fun show(h: Float = hue, s: Float = sat, l: Float = light) {
        hue = h
        sat = s
        light = l
        onColor(hsl(h, s, l))
    }
    // Se empieza en el más parecido, sin cambiar nada hasta que se mueva.
    val near = remember {
        val row = Lights.indices.minBy { kotlin.math.abs(Lights[it] / 100f - from[2]) }
        val column = if (from[1] < 0.12f) Hues.size else Hues.indices.minBy { val d = kotlin.math.abs(Hues[it] - from[0]); minOf(d, 360 - d) }
        row to column
    }
    Modal(first, onClose, scrim = Color.Transparent) {
        Panel(Modifier.align(Alignment.TopStart).offset(30.dp, 80.dp).width(476.dp), alpha = 1f) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvText(title, 16.sp, weight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TvText("#%06X".format(hsl(hue, sat, light) and 0xFFFFFF), 13.sp, weight = FontWeight.SemiBold, color = t.fgMuted)
                }
                Palette.forEachIndexed { r, row ->
                    Row(Modifier.padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        row.forEachIndexed { c, color ->
                            var focused by remember { mutableStateOf(false) }
                            val name = "#%06X".format(color and 0xFFFFFF)
                            Box(
                                (if (r to c == near) Modifier.focusRequester(first) else Modifier).size(31.dp, 30.dp).focusRing(focused, 9.dp, gap = 1.dp).background(Color(color), RoundedCornerShape(9.dp))
                                    .border(1.dp, t.fg.copy(alpha = 0.16f), RoundedCornerShape(9.dp)).semantics { contentDescription = name }
                                    .remoteClickable(
                                        onClick = {
                                            if (moved || r to c != near) toHsl(color).let { show(it[0], it[1], it[2]) }
                                            onUse()
                                        },
                                        onFocus = {
                                            focused = it
                                            if (it && moved) toHsl(color).let { x -> show(x[0], x[1], x[2]) }
                                            if (it) moved = true
                                        },
                                    ),
                            )
                        }
                    }
                }
                Track(R.string.color_hue, hue.toInt(), 359, 6, Brush.horizontalGradient((0..6).map { Color(hsl(it * 60f, 1f, 0.5f)) }), onUse) { show(h = it.toFloat(), s = if (sat < 0.05f) 0.72f else sat, l = light.coerceIn(0.1f, 0.9f)) }
                Track(R.string.color_light, (light * 100).toInt(), 100, 3, Brush.horizontalGradient(listOf(Color.Black, Color(hsl(hue, sat, 0.5f)), Color.White)), onUse) { show(l = it / 100f) }
                Row(Modifier.padding(start = 14.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val color = if (readable) Color(0xFF5DDC86) else Color(0xFFF5A524)
                    if (readable) Glyph(R.drawable.ic_check, 16.dp, color)
                    TvText(stringResource(if (readable) R.string.color_ok else R.string.color_hard), 13.5.sp, weight = FontWeight.SemiBold, color = color)
                }
                TvText(stringResource(R.string.color_hint), 13.sp, color = t.fgMuted, modifier = Modifier.padding(start = 14.dp, top = 6.dp))
            }
        }
    }
}

@Composable
private fun Track(title: Int, value: Int, max: Int, step: Int, brush: Brush, onOk: () -> Unit, onChange: (Int) -> Unit) {
    val name = stringResource(title)
    TvSlider(name, value, 0, max, step, Modifier.fillMaxWidth().height(40.dp), onChange, onOk, shown = "", track = brush) { TvText(name, 15.sp, weight = FontWeight.SemiBold, modifier = Modifier.width(66.dp)) }
}

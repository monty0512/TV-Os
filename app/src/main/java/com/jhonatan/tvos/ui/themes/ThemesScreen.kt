package com.jhonatan.tvos.ui.themes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.BuiltInThemes
import com.jhonatan.tvos.data.DefaultTheme
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.Theme
import com.jhonatan.tvos.data.ThemePick
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.Segment
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.grow
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import com.jhonatan.tvos.ui.theme.brush
import kotlinx.coroutines.delay

@Composable
fun themeName(theme: Theme): String = if (theme.label != 0) stringResource(theme.label) else theme.name

/** Lo que se hace en la galería. */
class ThemeActions(
    /** El tema señalado, para verlo en toda la pantalla; null = ninguno. */
    val onPreview: (Theme?) -> Unit,
    val onPick: (Theme) -> Unit,
    /** Uno propio se cambia; de los que vienen se hace una copia. */
    val onEdit: (Theme) -> Unit,
    val onCreate: () -> Unit,
    val onSurprise: () -> Unit,
    val onAuto: (Boolean) -> Unit = {},
    /** Con uno de día y otro de noche, cuál se está eligiendo. */
    val onNight: (Boolean) -> Unit = {},
)

private class Entry(val id: String, val theme: Theme?, @DrawableRes val icon: Int = 0, val text: Int = 0, val onClick: () -> Unit)

/**
 * Los temas de una persona. Con [who] es el paso de elegir desde su ventana: una cuadrícula y vuelve al elegir;
 * sin él, la sección Temas, por grupos y con la opción de uno de día y otro de noche.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BoxScope.ThemesScreen(who: Profile?, own: List<Theme>, pick: ThemePick?, night: Boolean, actions: ThemeActions, start: FocusRequester = remember { FocusRequester() }) {
    val t = LocalTv.current
    val picked = pick ?: ThemePick()
    val chosen = remember { if (!picked.auto) picked.one else if (night) picked.night else picked.day }
    fun entries(list: List<Theme>) = list.map { theme -> Entry(theme.id, theme) { actions.onPick(theme) } }
    val mine = listOf(
        Entry("crear", null, R.drawable.ic_plus, R.string.themes_create) { actions.onCreate() },
        Entry("sorpresa", null, R.drawable.ic_sparkles, R.string.themes_surprise) { actions.onSurprise() },
    ) + entries(own)
    val groups = listOf(R.string.themes_own to mine) + BuiltInThemes.map { it.key.label to entries(it.value) }
    val known = remember { groups.any { g -> g.second.any { it.id == chosen } } }
    val target = if (known) chosen else DefaultTheme.id
    var focused by remember { mutableStateOf<Theme?>(null) }
    // La pantalla toma el tema cuando el foco para: cambiarla en cada paso frenaría el movimiento.
    LaunchedEffect(focused) {
        delay(180)
        actions.onPreview(focused)
    }
    DisposableEffect(Unit) { onDispose { actions.onPreview(null) } }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { start.requestFocus() }
    }

    @Composable
    fun card(e: Entry, width: Dp?) {
        val mark = when {
            pick == null || e.theme == null -> 0
            !pick.auto -> if (pick.one == e.id) R.drawable.ic_check else 0
            pick.day == e.id -> R.drawable.ic_sun
            pick.night == e.id -> R.drawable.ic_moon
            else -> 0
        }
        val modifier = if (e.id == target) Modifier.focusRequester(start) else Modifier
        if (e.theme != null) ThemeCard(e.theme, width, mark, modifier, e.onClick, { actions.onEdit(e.theme) }) { focused = e.theme }
        else NewCard(e.icon, stringResource(e.text), width, modifier, e.onClick) { focused = null }
    }

    val margin = with(LocalDensity.current) { 40.dp.toPx() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(margin) { Margin(margin) }) {
        if (who != null) {
            Row(Modifier.padding(start = SidePadding, top = 30.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(who, 54.dp, stringResource(R.string.profile_default))
                Column {
                    TvText(if (who.name.isBlank()) stringResource(R.string.themes_choose) else stringResource(R.string.themes_choose_for, who.name), 27.sp, weight = FontWeight.ExtraBold)
                    TvText(stringResource(R.string.themes_choose_note), 14.sp, color = t.fgMuted)
                }
            }
            val all = groups.flatMap { it.second }
            LazyVerticalGrid(
                GridCells.Fixed(6), Modifier.padding(top = 98.dp, bottom = 34.dp).fillMaxSize(),
                state = rememberLazyGridState((all.indexOfFirst { it.id == target } - 6).coerceAtLeast(0) / 6 * 6),
                contentPadding = PaddingValues(horizontal = SidePadding, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            ) { items(all, key = { it.id }) { card(it, null) } }
        } else {
            Row(Modifier.padding(start = SidePadding, top = 31.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TvText(stringResource(R.string.section_themes), 30.sp, weight = FontWeight.ExtraBold)
                Segment(stringResource(R.string.section_themes), listOf(stringResource(R.string.themes_one), stringResource(R.string.themes_two)), if (picked.auto) 1 else 0, { actions.onAuto(it == 1) })
                if (picked.auto) Segment(stringResource(R.string.themes_when), listOf(stringResource(R.string.scene_day), stringResource(R.string.scene_night)), if (night) 1 else 0, { actions.onNight(it == 1) })
            }
            LazyColumn(
                Modifier.padding(top = 82.dp, bottom = 34.dp).fillMaxSize(),
                state = rememberLazyListState((groups.indexOfFirst { g -> g.second.any { it.id == target } } - 1).coerceAtLeast(0)),
                contentPadding = PaddingValues(bottom = 20.dp),
            ) {
                items(groups, key = { it.first }) { (title, list) ->
                    TvText(stringResource(title), 13.5.sp, weight = FontWeight.SemiBold, color = t.fgMuted, modifier = Modifier.padding(start = SidePadding))
                    LazyRow(
                        state = rememberLazyListState((list.indexOfFirst { it.id == target } - 3).coerceAtLeast(0)),
                        contentPadding = PaddingValues(horizontal = SidePadding, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) { items(list, key = { it.id }) { card(it, 128.dp) } }
                }
            }
        }
    }
    TvText(stringResource(if (who != null) R.string.themes_hint_choose else R.string.themes_hint), 13.sp, color = t.fgMuted, modifier = Modifier.align(Alignment.BottomStart).padding(start = SidePadding, bottom = 9.dp))
}

/** Miniatura: el fondo, una tarjeta y el color principal. */
@Composable
private fun ThemeCard(theme: Theme, width: Dp?, @DrawableRes mark: Int, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit, onFocused: () -> Unit) {
    val context = LocalContext.current
    val name = themeName(theme)
    val c = remember(theme) { theme.colors() }
    var focused by remember { mutableStateOf(false) }
    var photo by remember(c.photo) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(c.photo) { photo = c.photo?.let { Images.load(context, "file://${Backgrounds.themePhoto(context, it).absolutePath}", 256, 144) } }
    val shape = RoundedCornerShape(14.dp)
    Column(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.fillMaxWidth().height(72.dp).grow(focused, 1.07f).focusRing(focused, 14.dp, gap = 0.dp).clip(shape).background(remember(c) { c.brush() }).border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                .semantics { contentDescription = name }.remoteClickable(onClick = onClick, onLongClick = onLong, onFocus = {
                    focused = it
                    if (it) onFocused()
                }),
        ) {
            photo?.let {
                Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = c.dim / 100f)))
            }
            val fg = Color(c.text)
            Box(Modifier.padding(9.dp).width(56.dp).height(6.dp).background(fg.copy(alpha = 0.85f), RoundedCornerShape(3.dp)))
            Row(
                Modifier.align(Alignment.BottomStart).padding(8.dp).fillMaxWidth().height(26.dp).background(Color(c.card), RoundedCornerShape(9.dp)).padding(horizontal = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
            ) { repeat(3) { Box(Modifier.width(22.dp).height(13.dp).background(if (it == 0) Color(c.accent) else fg.copy(alpha = 0.18f), RoundedCornerShape(4.dp))) } }
            if (mark != 0) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).background(Color(c.accent), CircleShape), contentAlignment = Alignment.Center) { Glyph(mark, 13.dp, Color(c.onAccent)) }
        }
        TvText(name, 12.5.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun NewCard(@DrawableRes icon: Int, text: String, width: Dp?, modifier: Modifier, onClick: () -> Unit, onFocused: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.fillMaxWidth().height(72.dp).grow(focused, 1.07f).focusRing(focused, 14.dp, gap = 0.dp).background(t.fg.copy(alpha = if (focused) 0.16f else 0.08f), shape).border(1.dp, t.fg.copy(alpha = 0.25f), shape)
                .semantics { contentDescription = text }.remoteClickable(onClick = onClick, onFocus = {
                    focused = it
                    if (it) onFocused()
                }),
            contentAlignment = Alignment.Center,
        ) { Glyph(icon, 26.dp, t.fg) }
        TvText(text, 12.5.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    }
}

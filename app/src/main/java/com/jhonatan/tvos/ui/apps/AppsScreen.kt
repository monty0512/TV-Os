package com.jhonatan.tvos.ui.apps

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.InputTile
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.MoveArrows
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.components.moveKeys
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.home.WatchCard
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

/** Las tres secciones de apps, con la que se mueve ya en su sitio nuevo. */
class Drawer(val favorites: List<TvApp>, val rest: List<TvApp>, val hidden: List<TvApp>, val columns: Int)

/** Tomar una app ([taken] = la que se mueve), llevarla con las flechas y soltarla. */
class MoveActions(val taken: String?, val onTake: (TvApp) -> Unit, val onStep: (Int, Int) -> Unit, val onDrop: () -> Unit)

/**
 * Debajo del Inicio: "Continuar viendo" y todas las apps. Aquí se organizan manteniendo OK sobre una:
 * la primera fila es la barra del Inicio y la última, las ocultas.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(
    apps: Drawer,
    watching: List<ShelfItem>,
    inputs: List<TvInput>,
    move: MoveActions,
    /** Se llega desde Ajustes a ver las ocultas. */
    atHidden: Boolean,
    onLaunch: (TvApp) -> Unit,
    onOpenProgram: (ShelfItem) -> Unit,
    onOpenInput: (TvInput) -> Unit,
    /** ▲ desde lo primero: vuelve al Inicio. */
    onUp: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val hiddenFirst = remember { FocusRequester() }
    val known = remember(apps) { (apps.favorites + apps.rest + apps.hidden).associateBy { it.packageName } }
    val showHidden = apps.hidden.isNotEmpty() || move.taken != null
    val grid = rememberLazyGridState(if (atHidden && apps.hidden.isNotEmpty()) known.size else 0)
    LaunchedEffect(known.isNotEmpty()) {
        withFrameNanos { }
        runCatching { (if (atHidden && apps.hidden.isNotEmpty()) hiddenFirst else first).requestFocus() }
    }
    if (known.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TvText(stringResource(R.string.loading_apps), 16.sp) }
        return
    }
    val margin = with(LocalDensity.current) { 44.dp.toPx() }
    // La que se mueve no sale de la vista; al subir a las favoritas se ve también su título.
    LaunchedEffect(apps, move.taken) {
        val taken = move.taken ?: return@LaunchedEffect
        withFrameNanos { }
        val info = grid.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == taken }
        if (item == null) {
            val rest = (if (watching.isNotEmpty()) 1 else 0) + 1 + apps.columns
            val r = apps.rest.indexOfFirst { it.packageName == taken }
            val h = apps.hidden.indexOfFirst { it.packageName == taken }
            grid.scrollToItem(if (h >= 0) rest + 1 + apps.rest.size + inputs.size + 1 + h else if (r >= 0) rest + 1 + r else 0)
            return@LaunchedEffect
        }
        val top = item.offset.y - margin
        val bottom = item.offset.y + item.size.height + margin - info.viewportEndOffset
        if (top < 0) grid.animateScrollBy(top) else if (bottom > 0) grid.animateScrollBy(bottom)
    }
    val leave = { event: KeyEvent ->
        val n = event.nativeKeyEvent
        if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_UP) false
        else {
            if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) onUp()
            true
        }
    }
    val spec = remember(margin) { Margin(margin) }

    fun LazyGridScope.title(key: String, text: Int, note: Int?) = item(key = key, span = { GridItemSpan(maxLineSpan) }) {
        Row(Modifier.padding(top = if (key == "favoritas") 0.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TvText(stringResource(text), 18.sp, weight = FontWeight.Bold)
            if (note != null) TvText(stringResource(note), 13.sp, color = LocalTv.current.fgMuted)
        }
    }

    fun LazyGridScope.section(list: List<TvApp>, dim: Boolean = false, modifier: (Int) -> Modifier = { Modifier }) = itemsIndexed(list, key = { _, it -> it.packageName }) { i, app ->
        val taken = app.packageName == move.taken
        Box {
            AppTile(
                app, null, onClick = { if (move.taken != null) move.onDrop() else onLaunch(app) }, onLongClick = { move.onTake(app) }, name = TileName.NEVER, grabbed = taken,
                modifier = modifier(i).graphicsLayer { alpha = if (dim && !taken) 0.5f else 1f },
            )
            if (taken) MoveArrows(vertical = true)
        }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(apps.columns),
                modifier = Modifier.fillMaxSize().moveKeys(move.taken != null, move.onStep, move.onDrop),
                state = grid,
                contentPadding = PaddingValues(start = SidePadding, end = SidePadding, top = 38.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (watching.isNotEmpty()) item(key = "viendo", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        TvText(stringResource(R.string.watch_row), 18.sp, weight = FontWeight.Bold)
                        LazyRow(
                            // A todo el ancho de la pantalla: las miniaturas salen por los bordes.
                            Modifier.layout { m, c ->
                                val side = SidePadding.roundToPx()
                                val p = m.measure(c.copy(minWidth = c.maxWidth + side * 2, maxWidth = c.maxWidth + side * 2))
                                layout(c.maxWidth, p.height) { p.place(-side, 0) }
                            }.onPreviewKeyEvent(leave),
                            contentPadding = PaddingValues(horizontal = SidePadding, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            itemsIndexed(watching, key = { _, it -> it.id }) { i, item ->
                                WatchCard(item, known[item.packageName], { onOpenProgram(item) }, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier)
                            }
                        }
                    }
                }
                title("favoritas", R.string.apps_favorites, R.string.apps_favorites_note)
                // Sin nada por encima, la primera fila sube al Inicio.
                section(apps.favorites) { i -> if (watching.isNotEmpty()) Modifier else Modifier.onPreviewKeyEvent(leave).then(if (i == 0) Modifier.focusRequester(first) else Modifier) }
                items(apps.columns - apps.favorites.size, key = { "hueco$it" }) { Slot(null) }
                if (apps.rest.isNotEmpty() || inputs.isNotEmpty()) title("resto", R.string.apps_rest, null)
                section(apps.rest)
                itemsIndexed(inputs, key = { _, it -> it.id }) { _, input -> InputTile(input.label, null, onClick = { onOpenInput(input) }, name = TileName.NEVER) }
                if (showHidden) {
                    title("ocultas", R.string.apps_hidden, R.string.apps_hidden_note)
                    section(apps.hidden, dim = true) { i -> if (i == 0) Modifier.focusRequester(hiddenFirst) else Modifier }
                    if (move.taken != null && apps.hidden.none { it.packageName == move.taken }) item(key = "soltar") { Slot(stringResource(R.string.apps_drop)) }
                }
            }
        }
        if (move.taken != null) TvText(
            stringResource(R.string.moving_hint), 13.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).background(LocalTv.current.bg.copy(alpha = 0.92f), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/** Sitio libre. */
@Composable
private fun Slot(text: String?) {
    val line = LocalTv.current.fg.copy(alpha = 0.3f)
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9).drawBehind {
            drawRoundRect(line, cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))))
        }.padding(8.dp),
        contentAlignment = Alignment.Center,
    ) { if (text != null) TvText(text, 12.sp, weight = FontWeight.SemiBold, color = LocalTv.current.fgMuted, maxLines = 2) }
}

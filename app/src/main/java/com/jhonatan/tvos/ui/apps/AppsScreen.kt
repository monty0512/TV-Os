package com.jhonatan.tvos.ui.apps

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.InputTile
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.home.WatchCard
import com.jhonatan.tvos.ui.theme.TvText

/** Debajo del Inicio: "Continuar viendo" y, en la misma página, las apps que no están en la barra y las entradas. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(
    apps: List<TvApp>,
    watching: List<ShelfItem>,
    inputs: List<TvInput>,
    density: Density,
    onLaunch: (TvApp) -> Unit,
    onOpenProgram: (ShelfItem) -> Unit,
    onOpenInput: (TvInput) -> Unit,
    onEdit: (TvApp) -> Unit,
    /** ▲ desde lo primero: vuelve al Inicio. */
    onUp: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val rest = apps.drop(density.columns)
    LaunchedEffect(apps.isNotEmpty()) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    if (apps.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TvText(stringResource(R.string.loading_apps), 16.sp) }
        return
    }
    val leave = { event: KeyEvent ->
        val n = event.nativeKeyEvent
        if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_UP) false
        else {
            if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) onUp()
            true
        }
    }
    val margin = with(LocalDensity.current) { 44.dp.toPx() }
    val spec = remember(margin) { Margin(margin) }
    // Arriba, lo que haya en la primera fila enfocable sube al Inicio.
    fun Modifier.place(i: Int): Modifier = if (watching.isNotEmpty()) this else
        then(if (i < density.columns) Modifier.onPreviewKeyEvent(leave) else Modifier).then(if (i == 0) Modifier.focusRequester(first) else Modifier)
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(density.columns),
            modifier = Modifier.fillMaxSize(),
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
                            WatchCard(item, apps.firstOrNull { it.packageName == item.packageName }, { onOpenProgram(item) }, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier)
                        }
                    }
                }
            }
            if (rest.isNotEmpty() || inputs.isNotEmpty()) item(key = "titulo", span = { GridItemSpan(maxLineSpan) }) {
                TvText(stringResource(R.string.section_apps), 18.sp, weight = FontWeight.Bold)
            }
            itemsIndexed(rest, key = { _, it -> it.packageName }) { i, app ->
                AppTile(app, null, onClick = { onLaunch(app) }, onLongClick = { onEdit(app) }, name = TileName.NEVER, modifier = Modifier.place(i))
            }
            itemsIndexed(inputs, key = { _, it -> it.id }) { i, input ->
                InputTile(input.label, null, onClick = { onOpenInput(input) }, name = TileName.NEVER, modifier = Modifier.place(rest.size + i))
            }
        }
    }
}

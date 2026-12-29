package com.jhonatan.tvos.ui.apps

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.InputTile
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.home.FAVORITES
import com.jhonatan.tvos.ui.home.FavoritesRow
import com.jhonatan.tvos.ui.home.columns
import com.jhonatan.tvos.ui.theme.TvText

/** Todas las apps: las favoritas en su barra, el resto debajo y al final las entradas. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(
    apps: List<TvApp>,
    inputs: List<TvInput>,
    density: Density,
    onLaunch: (TvApp) -> Unit,
    onOpenInput: (TvInput) -> Unit,
    onEdit: (TvApp) -> Unit,
    /** ▲ desde las favoritas: vuelve al Inicio. */
    onUp: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val rest = apps.drop(FAVORITES)
    val alone = rest.isEmpty() && inputs.isEmpty()
    LaunchedEffect(apps.isNotEmpty()) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    if (apps.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TvText(stringResource(R.string.loading_apps), 16.sp) }
        return
    }
    val margin = with(LocalDensity.current) { 44.dp.toPx() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(margin) { Margin(margin) }) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns(density)),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SidePadding, end = SidePadding, top = 26.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(if (density == Density.COMPACT) 34.dp else 38.dp),
        ) {
            item(key = "favoritas", span = { GridItemSpan(maxLineSpan) }) {
                Box(contentAlignment = Alignment.Center) {
                    // Sobresale 20 dp por lado para que sus apps queden alineadas con las de abajo.
                    Panel(Modifier.requiredWidth(960.dp - 56.dp).height(108.dp), alpha = 0.7f) {
                        FavoritesRow(apps, if (alone) first else null, onLaunch, onEdit, Modifier.onPreviewKeyEvent { event ->
                            val n = event.nativeKeyEvent
                            if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_UP) return@onPreviewKeyEvent false
                            if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) onUp()
                            true
                        })
                    }
                }
            }
            itemsIndexed(rest, key = { _, it -> it.packageName }) { i, app ->
                AppTile(
                    app, null, onClick = { onLaunch(app) }, onLongClick = { onEdit(app) }, name = TileName.FOCUSED,
                    modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                )
            }
            itemsIndexed(inputs, key = { _, it -> it.id }) { i, input ->
                InputTile(input.label, null, onClick = { onOpenInput(input) }, name = TileName.NEVER, modifier = if (i == 0 && rest.isEmpty()) Modifier.focusRequester(first) else Modifier)
            }
        }
    }
}

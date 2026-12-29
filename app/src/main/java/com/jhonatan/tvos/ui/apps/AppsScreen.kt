package com.jhonatan.tvos.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.InputTile
import com.jhonatan.tvos.ui.components.TvTextField
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.DeckCard
import com.jhonatan.tvos.ui.home.FAVORITES
import com.jhonatan.tvos.ui.home.tileSize
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import java.text.Normalizer

private enum class Filter(val label: Int) {
    ALL(R.string.filter_all), FAVORITES(R.string.group_favorites), VIDEO(R.string.group_video), INPUTS(R.string.group_inputs)
}

/** Sin mayúsculas ni tildes, para buscar. */
internal fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Todas las apps, con el buscador y los filtros de Phone Deck. */
@Composable
fun AppsScreen(
    apps: List<TvApp>,
    videoApps: List<TvApp>,
    inputs: List<TvInput>,
    density: Density,
    /** Se incrementa al pulsar la lupa: lleva el foco al buscador. */
    searchEvents: Int,
    onLaunch: (TvApp) -> Unit,
    onOpenInput: (TvInput) -> Unit,
    onEdit: (TvApp) -> Unit,
) {
    val t = LocalTv.current
    val size = tileSize(density)
    var query by remember { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    val search = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    LaunchedEffect(searchEvents, apps.isNotEmpty()) {
        withFrameNanos { }
        runCatching { (if (searchEvents > 0) search else first).requestFocus() }
    }
    val wanted = plain(query.trim())
    val base: List<Any> = when (filter) {
        Filter.ALL -> apps
        Filter.FAVORITES -> apps.take(FAVORITES)
        Filter.VIDEO -> videoApps
        Filter.INPUTS -> inputs
    }
    // Al escribir se busca en todas las apps, sea cual sea el filtro.
    val shown = if (wanted.isEmpty()) base else apps.filter { wanted in plain(it.label) }
    LaunchedEffect(filter, wanted) { grid.scrollToItem(0) }

    DeckCard(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                TvTextField(
                    query, { query = it }, stringResource(R.string.apps_search),
                    modifier = Modifier.weight(1f).focusRequester(search), pill = true,
                    leading = { Glyph(R.drawable.ic_search, 19.dp, t.fgMuted) },
                )
                Filter.entries.filter { (it != Filter.VIDEO || videoApps.isNotEmpty()) && (it != Filter.INPUTS || inputs.isNotEmpty()) }.forEach {
                    Pill(stringResource(it.label), it == filter) {
                        query = ""
                        filter = it
                    }
                }
            }
            if (shown.isEmpty()) {
                val text = if (wanted.isNotEmpty()) stringResource(R.string.apps_none, query.trim()) else stringResource(R.string.loading_apps)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { TvText(text, 16.sp, color = t.fgMuted) }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(size.columns),
                    state = grid,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    itemsIndexed(shown, key = { _, it -> if (it is TvApp) it.packageName else (it as TvInput).id }) { i, it ->
                        Box(contentAlignment = Alignment.TopCenter) {
                            val focus = if (i == 0) Modifier.focusRequester(first) else Modifier
                            if (it is TvApp) AppTile(it, size.icon, onClick = { onLaunch(it) }, onLongClick = { onEdit(it) }, modifier = focus)
                            else if (it is TvInput) InputTile(it.label, size.icon, onClick = { onOpenInput(it) }, modifier = focus)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .height(40.dp)
            .focusRing(focused, 20.dp)
            .background(if (selected) t.accent.copy(alpha = 0.26f) else t.tile, RoundedCornerShape(20.dp))
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { TvText(text, 15.sp, weight = FontWeight.Medium, color = if (selected) t.accent else t.fg) }
}

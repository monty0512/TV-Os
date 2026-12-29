package com.jhonatan.tvos.ui.apps

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.TvTextField
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.home.WatchCard
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import java.text.Normalizer

/** Sin mayúsculas ni tildes, para buscar. */
internal fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Busca en las apps instaladas y en lo que quedó a medias. No busca dentro de las apps: no lo permiten. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    apps: List<TvApp>,
    items: List<ShelfItem>,
    watching: Boolean,
    onLaunch: (TvApp) -> Unit,
    onOpenProgram: (ShelfItem) -> Unit,
    onMenu: () -> Unit,
) {
    val t = LocalTv.current
    var query by rememberSaveable { mutableStateOf("") }
    val wanted = plain(query.trim())
    val foundApps = remember(wanted, apps) { apps.filter { wanted in plain(it.label) } }
    val foundItems = remember(wanted, items) { items.filter { wanted in plain(it.title) } }
    val field = remember { FocusRequester() }
    val firstResult = remember { FocusRequester() }
    val hasResults = foundApps.isNotEmpty() || foundItems.isNotEmpty()
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { field.requestFocus() }
    }
    val margin = with(LocalDensity.current) { SidePadding.toPx() }
    Box(Modifier.fillMaxSize()) {
        TvTextField(
            query, { query = it }, stringResource(R.string.search_hint), pill = true,
            modifier = Modifier.padding(start = SidePadding, top = 26.dp).width(560.dp).focusProperties { if (hasResults) down = firstResult }.focusRequester(field),
            leading = { Glyph(R.drawable.ic_search, 23.dp, Color(0xFF111111)) },
            onLeft = onMenu,
        )
        CompositionLocalProvider(LocalBringIntoViewSpec provides remember(margin) { Margin(margin) }) {
            if (foundApps.isNotEmpty()) {
                TvText(stringResource(R.string.search_apps), 16.sp, weight = FontWeight.Bold, modifier = Modifier.padding(start = SidePadding, top = 104.dp))
                LazyRow(
                    Modifier.padding(top = 124.dp),
                    contentPadding = PaddingValues(horizontal = SidePadding, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    itemsIndexed(foundApps, key = { _, it -> it.packageName }) { i, app ->
                        AppTile(app, 150.dp, onClick = { onLaunch(app) }, modifier = if (i == 0) Modifier.focusRequester(firstResult) else Modifier)
                    }
                }
            }
            if (foundItems.isNotEmpty()) {
                val top = if (foundApps.isEmpty()) 104.dp else 282.dp
                TvText(stringResource(if (watching) R.string.search_watching else R.string.suggest_row), 16.sp, weight = FontWeight.Bold, modifier = Modifier.padding(start = SidePadding, top = top))
                LazyRow(
                    Modifier.padding(top = top + 20.dp),
                    contentPadding = PaddingValues(horizontal = SidePadding, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    itemsIndexed(foundItems, key = { _, it -> it.id }) { i, item ->
                        WatchCard(
                            item, apps.firstOrNull { it.packageName == item.packageName }, onClick = { onOpenProgram(item) },
                            modifier = if (i == 0 && foundApps.isEmpty()) Modifier.focusRequester(firstResult) else Modifier,
                        )
                    }
                }
            }
        }
        if (foundApps.isEmpty() && foundItems.isEmpty() && wanted.isNotEmpty()) TvText(
            stringResource(R.string.search_none, query.trim()), 17.sp, modifier = Modifier.padding(start = SidePadding, top = 110.dp),
        )
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = SidePadding, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(R.drawable.ic_phone, 18.dp, t.fgMuted)
            TvText(stringResource(R.string.search_phone), 14.sp, color = t.fgMuted)
        }
    }
}

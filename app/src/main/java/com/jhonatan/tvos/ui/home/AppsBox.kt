package com.jhonatan.tvos.ui.home

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.Zone
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.MoveArrows
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.moveKeys
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

/** Las apps, con la que se mueve ya en su sitio nuevo. Las ocultas solo salen en Ajustes. */
class Drawer(val favorites: List<TvApp>, val rest: List<TvApp>, val hidden: List<TvApp>, val columns: Int)

/** Tomar una app ([taken] = la que se mueve), llevarla con las flechas y soltarla. */
class MoveActions(
    val taken: String?,
    /** Está en una de las dos zonas de abajo, y en cuál. */
    val zone: Zone?,
    /** La que se mueve se puede desinstalar: no viene con la TV. */
    val removable: Boolean,
    val onTake: (TvApp) -> Unit, 
    val onStep: (Int, Int) -> Unit,
    val onDrop: () -> Unit,
)

/** Los sitios donde se suelta una app para ocultarla o desinstalarla. */
internal const val HIDE = 10_000
internal const val UNINSTALL = 10_001

/** Con qué se da el foco a cada sitio: 0… la barra, desde [Drawer.columns] las demás, [HIDE] y [UNINSTALL]. */
internal class Cells {
    private val all = HashMap<Int, FocusRequester>()
    /** El último con foco. */
    var at = 0
    operator fun get(i: Int) = all.getOrPut(i) { FocusRequester() }
    fun focus(i: Int) = runCatching { get(i).requestFocus() }
}

/**
 * La única caja de aplicaciones. Cerrada es la barra de favoritas; con ▼ crece hacia arriba y enseña las demás,
 * sin repetir ninguna. Al mover una app aparece debajo dónde soltarla para ocultarla o desinstalarla.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppsBox(
    apps: Drawer,
    open: Boolean,
    cells: Cells,
    move: MoveActions,
    loading: Boolean,
    onOpen: (Boolean) -> Unit,
    onFocused: (TvApp) -> Unit,
    onLaunch: (TvApp) -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier,
) {
    val columns = apps.columns
    val taken = move.taken
    val shown = open || taken != null
    val moving by rememberUpdatedState(move)
    val focused by rememberUpdatedState(onFocused)
    val launch by rememberUpdatedState(onLaunch)

    val keys = { event: KeyEvent ->
        val n = event.nativeKeyEvent
        val i = cells.at
        val bar = apps.favorites.size
        val end = columns + apps.rest.size - 1
        val once = n.repeatCount == 0
        val inBar = i < columns
        if (n.action != NativeKeyEvent.ACTION_DOWN) false
        else when (n.keyCode) {
            NativeKeyEvent.KEYCODE_DPAD_DOWN -> {
                if (inBar && !open) { if (once && apps.rest.isNotEmpty()) onOpen(true) }
                else if (i / columns < end / columns) cells.focus(minOf(i + columns, end))
                true
            }
            NativeKeyEvent.KEYCODE_DPAD_UP -> when {
                inBar -> false
                i >= columns * 2 -> cells.focus(i - columns).let { true }
                else -> {
                    if (once) {
                        cells.focus(minOf(i % columns, bar - 1))
                        onOpen(false)
                    }
                    true
                }
            }
            NativeKeyEvent.KEYCODE_DPAD_LEFT -> {
                if (i % columns > 0) cells.focus(i - 1)
                true
            }
            NativeKeyEvent.KEYCODE_DPAD_RIGHT -> {
                // ▶ al final de la fila abre el panel: queda justo encima.
                if (i % columns < columns - 1 && i != (if (inBar) bar - 1 else end)) cells.focus(i + 1) else if (once) onMenu()
                true
            }
            else -> false
        }
    }

    @Composable
    fun Line(list: List<TvApp>, from: Int) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(columns) { c ->
            // Con cinco por fila, algo más pequeñas: al crecer no tocan el borde de la caja.
            Box(Modifier.weight(1f).padding(horizontal = if (columns < 6) 8.dp else 0.dp)) {
                // Cada sitio con su clave: al cerrar lo que haya encima, el foco vuelve al que era.
                list.getOrNull(c)?.let { app ->
                    key(c) {
                        val i = from + c
                        val grabbed = app.packageName == taken
                        AppTile(
                            app, null, onClick = { if (moving.taken != null) moving.onDrop() else launch(app) }, onLongClick = { moving.onTake(app) }, name = TileName.NEVER, grabbed = grabbed,
                            onFocused = {
                                cells.at = i
                                focused(app)
                            },
                            modifier = Modifier.focusRequester(cells[i]),
                        )
                        if (grabbed) MoveArrows()
                    }
                }
            }
        }
    }

    Column(modifier.moveKeys(taken != null, move.onStep, move.onDrop).onPreviewKeyEvent(keys), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel(Modifier.fillMaxWidth(), alpha = if (shown) 0.86f else 0.76f) {
            Column {
                Box(
                    if (shown) Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp) else Modifier.height(108.dp).padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) { Line(apps.favorites, 0) }
                if (shown && apps.rest.isNotEmpty()) {
                    val margin = with(LocalDensity.current) { 16.dp.toPx() }
                    Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(LocalTv.current.line))
                    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(margin) { Margin(margin) }) {
                        Column(
                            Modifier.heightIn(max = if (taken != null) 176.dp else 212.dp).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) { repeat((apps.rest.size + columns - 1) / columns) { r -> Line(apps.rest.drop(r * columns).take(columns), columns * (r + 1)) } }
                    }
                }
            }
            if (loading && apps.favorites.isEmpty()) TvText(stringResource(R.string.loading_apps), 15.sp, modifier = Modifier.align(Alignment.Center))
        }
        if (taken != null) {
            // Con una elegida, los textos se acortan: la otra solo dice qué hace.
            val name = apps.hidden.firstOrNull { it.packageName == taken }?.label
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DropZone(
                    R.drawable.ic_eye_off, name != null && move.zone == Zone.HIDDEN, true, Modifier.weight(1f).focusRequester(cells[HIDE]), move.onDrop,
                    when {
                        name == null -> stringResource(R.string.box_hide)
                        move.zone == Zone.HIDDEN -> stringResource(R.string.box_hide_it, name)
                        else -> stringResource(R.string.box_hide_short)
                    },
                )
                DropZone(
                    R.drawable.ic_trash, name != null && move.zone == Zone.UNINSTALL, move.removable, Modifier.weight(1f).focusRequester(cells[UNINSTALL]), move.onDrop,
                    when {
                        !move.removable -> stringResource(R.string.box_factory)
                        name == null -> stringResource(R.string.box_uninstall)
                        move.zone == Zone.UNINSTALL -> stringResource(R.string.box_uninstall_it, name)
                        else -> stringResource(R.string.box_uninstall_short)
                    },
                )
            }
        }
    }
}

/** Solo están mientras se mueve una app. */
@Composable
private fun DropZone(icon: Int, chosen: Boolean, enabled: Boolean, modifier: Modifier, onDrop: () -> Unit, text: String) {
    val t = LocalTv.current
    val line = t.fg.copy(alpha = if (enabled) 0.45f else 0.25f)
    val color = t.fg.copy(alpha = if (enabled) 1f else 0.5f)
    Row(
        modifier.height(50.dp)
            .focusRing(chosen, 18.dp, gap = 0.dp)
            .background(t.card.copy(alpha = if (chosen) 0.95f else 0.6f), RoundedCornerShape(18.dp))
            .drawBehind {
                if (!chosen) drawRoundRect(line, cornerRadius = CornerRadius(18.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))))
            }
            .semantics { contentDescription = text }
            .remoteClickable(onClick = { if (chosen) onDrop() }),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon, 18.dp, color)
        TvText(text, 14.sp, weight = FontWeight.SemiBold, color = color)
    }
}

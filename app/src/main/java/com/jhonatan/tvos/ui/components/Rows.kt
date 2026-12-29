package com.jhonatan.tvos.ui.components

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

/**
 * Lo que se abre encima de la pantalla: el foco no sale de aquí y Atrás (o pulsar fuera) lo cierra.
 * [covered] = hay otra ventana encima de esta; al cerrarse, el foco vuelve a donde estaba.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Modal(first: FocusRequester, onClose: () -> Unit, scrim: Color = Color(0xA6000000), covered: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val last = remember { LastFocus() }
    var wasCovered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    LaunchedEffect(covered) {
        if (!covered && wasCovered) {
            withFrameNanos { }
            runCatching { (last.at ?: first).requestFocus() }
        }
        wasCovered = covered
    }
    val close by rememberUpdatedState(onClose)
    Box(Modifier.fillMaxSize().background(scrim).pointerInput(Unit) { detectTapGestures { close() } }) {
        Box(
            Modifier.fillMaxSize().focusProperties { exit = { if (covered) FocusRequester.Default else FocusRequester.Cancel } }.focusGroup(),
            contentAlignment = Alignment.Center,
        ) { CompositionLocalProvider(LocalLastFocus provides last) { content() } }
    }
    BackHandler(enabled = !covered, onBack = onClose)
}

/** Ventana centrada. */
@Composable
fun BoxScope.Dialog(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Panel(modifier.align(Alignment.Center).pointerInput(Unit) { detectTapGestures { } }, alpha = 1f) { Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 20.dp), content = content) }

enum class ActionKind { PLAIN, MAIN, DANGER }

/** Botón de una ventana. Apagado no hace nada, pero se puede llegar a él. */
@Composable
fun Action(text: String, kind: ActionKind, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val (color, textColor) = when (kind) {
        ActionKind.PLAIN -> t.tile to t.fg
        ActionKind.MAIN -> t.accent to t.onAccent
        ActionKind.DANGER -> Color(0xFFFF453A).copy(alpha = 0.18f) to if (t.isDark) Color(0xFFFF8D86) else Color(0xFFC62828)
    }
    Box(
        modifier.height(44.dp).graphicsLayer { alpha = if (enabled) 1f else 0.5f }.focusRing(focused, 14.dp).background(color, RoundedCornerShape(14.dp))
            .semantics { contentDescription = text }.remoteClickable(onClick = { if (enabled) onClick() }, onFocus = { focused = it }).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { TvText(text, 15.sp, weight = FontWeight.Bold, color = textColor) }
}

/** Nombre que se escribe en su misma fila: OK abre el teclado. */
@Composable
fun NameRow(title: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTv.current
    val hint = stringResource(R.string.name_write)
    val row = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    var back by remember { mutableStateOf(false) }
    var had by remember { mutableStateOf(false) }
    fun close() {
        editing = false
        back = true
    }
    LaunchedEffect(editing) {
        withFrameNanos { }
        if (editing) runCatching { field.requestFocus() } else if (back) runCatching { row.requestFocus() }
        back = false
    }
    BackHandler(enabled = editing, onBack = ::close)
    if (editing) Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) {
        TvTextField(
            value, onChange, title,
            Modifier.fillMaxWidth().focusRequester(field).onFocusChanged {
                // Si se sale con las flechas, vuelve a ser una fila.
                if (had && !it.isFocused && editing) editing = false
                had = it.isFocused
            },
            width = Dp.Unspecified, onDone = ::close,
        )
    } else Open(title, null, "", modifier.focusRequester(row), end = {
        TvText(value.ifBlank { hint }, 14.sp, color = t.fgMuted)
        Glyph(R.drawable.ic_keyboard, 18.dp, t.fgMuted)
    }) { editing = true }
}

/** Valores uno al lado del otro que se cambian con ◀ ▶, sin fila alrededor. */
@Composable
fun Segment(title: String, options: List<String>, index: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.arrows(index, options.lastIndex, onPick).focusRing(focused, 18.dp, gap = 0.dp).background(t.fg.copy(alpha = 0.13f), RoundedCornerShape(18.dp))
            .semantics { contentDescription = "$title ${options.getOrElse(index) { "" }}" }
            .remoteClickable(onClick = { onPick((index + 1) % options.size) }, onFocus = { focused = it }).padding(3.dp),
    ) { Options(options, index, onPick) }
}

@Composable
private fun Options(options: List<String>, index: Int, onPick: (Int) -> Unit) {
    val t = LocalTv.current
    options.forEachIndexed { i, name ->
        Box(
            Modifier.tap { onPick(i) }.background(if (i == index) t.fg else Color.Transparent, RoundedCornerShape(15.dp)).padding(horizontal = 13.dp, vertical = 6.dp),
        ) { TvText(name, 13.5.sp, weight = FontWeight.SemiBold, color = if (i == index) t.card else t.fg) }
    }
}

/** ◀ ▶ pasan de un valor a otro; al mantenerlas no se recorren sin querer. */
fun Modifier.arrows(index: Int, last: Int, onPick: (Int) -> Unit) = onPreviewKeyEvent { event ->
    val n = event.nativeKeyEvent
    val delta = when (n.keyCode) {
        NativeKeyEvent.KEYCODE_DPAD_LEFT -> -1
        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> 1
        else -> return@onPreviewKeyEvent false
    }
    val next = (index + delta).coerceIn(0, last)
    if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0 && next != index) onPick(next)
    true
}

@Composable
fun Card(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Panel(modifier) { Column(Modifier.fillMaxWidth().padding(10.dp), content = content) }

@Composable
fun CardTitle(@StringRes text: Int) =
    TvText(stringResource(text), 13.5.sp, weight = FontWeight.SemiBold, color = LocalTv.current.fgMuted, modifier = Modifier.padding(start = 14.dp, top = 4.dp, bottom = 6.dp))

@Composable
fun Line() = Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(LocalTv.current.line))

@Composable
fun RowScope.Titles(title: String, note: String?) = Column(Modifier.weight(1f)) {
    TvText(title, 16.sp, weight = FontWeight.SemiBold)
    if (!note.isNullOrBlank()) TvText(note, 12.5.sp, color = LocalTv.current.fgMuted, maxLines = 2)
}

fun Modifier.row() = fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 6.dp)

/** Fila que abre algo o hace una acción. */
@Composable
fun Open(title: String, note: String?, value: String, modifier: Modifier = Modifier, lead: @Composable () -> Unit = {}, end: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .focusRing(focused, 14.dp, gap = 0.dp)
            .background(if (focused) t.fg.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics { contentDescription = title }
            .remoteClickable(onClick = onClick, onFocus = { focused = it })
            .row(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Titles(title, note)
        if (end != null) end() else {
            if (value.isNotEmpty()) TvText(value, 14.sp, color = t.fgMuted)
            Glyph(R.drawable.ic_chevron, 17.dp, t.fgMuted)
        }
    }
}

/**
 * Fila con un valor entre varios: ◀ ▶ lo cambian y OK pasa al siguiente.
 * [control] dibuja los valores; con el puntero se pulsa el que se quiere.
 */
@Composable
fun Value(title: String, note: String?, names: List<String>, index: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier, control: @Composable (pick: (Int) -> Unit) -> Unit) {
    val t = LocalTv.current
    var focused by remember { mutableStateOf(false) }
    val pick by rememberUpdatedState(onPick)
    Row(
        modifier
            .arrows(index, names.lastIndex, onPick)
            .focusRing(focused, 14.dp, gap = 0.dp)
            .background(if (focused) t.fg.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(14.dp))
            .semantics { contentDescription = "$title ${names.getOrElse(index) { "" }}" }
            .remoteClickable(onClick = { onPick((index + 1) % names.size) }, onFocus = { focused = it })
            .row(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Titles(title, note)
        Glyph(R.drawable.ic_chevron, 17.dp, if (focused && index > 0) t.fg else Color.Transparent, Modifier.graphicsLayer { rotationZ = 180f })
        control { pick(it) }
        Glyph(R.drawable.ic_chevron, 17.dp, if (focused && index < names.lastIndex) t.fg else Color.Transparent)
    }
}

/** Valores escritos uno al lado del otro, con el elegido relleno. */
@Composable
fun Choice(title: String, options: List<String>, index: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) =
    Value(title, null, options, index, onPick, modifier) { pick ->
        Row(Modifier.background(LocalTv.current.fg.copy(alpha = 0.1f), RoundedCornerShape(18.dp)).padding(3.dp)) { Options(options, index, pick) }
    }

@Composable
fun Switch(on: Boolean) {
    val t = LocalTv.current
    Box(
        Modifier.size(46.dp, 27.dp).background(if (on) t.accent else t.fg.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(21.dp).background(Color.White, CircleShape)) }
}

/** Pulsación con el puntero sobre una parte de la fila. */
@Composable
fun Modifier.tap(onTap: () -> Unit): Modifier {
    val run by rememberUpdatedState(onTap)
    return pointerInput(Unit) { detectTapGestures { run() } }
}

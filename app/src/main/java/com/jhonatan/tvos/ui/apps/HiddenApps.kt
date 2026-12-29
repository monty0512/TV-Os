package com.jhonatan.tvos.ui.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Dialog
import com.jhonatan.tvos.ui.components.Modal
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

private const val PER_ROW = 4

/** Las apps ocultas, desde Ajustes. OK devuelve una a la caja; con la última se cierra sola. */
@Composable
fun HiddenApps(apps: List<TvApp>, onReturn: (TvApp) -> Unit, onClose: () -> Unit) {
    val t = LocalTv.current
    val cells = remember { HashMap<Int, FocusRequester>() }
    var at by remember { mutableIntStateOf(0) }
    LaunchedEffect(apps.size) {
        if (apps.isEmpty()) onClose() else runCatching { cells[at.coerceAtMost(apps.lastIndex)]?.requestFocus() }
    }
    Modal(cells.getOrPut(0) { FocusRequester() }, onClose) {
        Dialog(Modifier.width(600.dp)) {
            TvText(stringResource(R.string.set_hidden), 20.sp, weight = FontWeight.Bold)
            TvText(stringResource(R.string.hidden_note), 13.5.sp, color = t.fgMuted, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                apps.chunked(PER_ROW).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEachIndexed { c, app ->
                            val i = r * PER_ROW + c
                            key(i) { AppTile(app, 125.dp, onClick = { onReturn(app) }, onFocused = { at = i }, modifier = Modifier.focusRequester(cells.getOrPut(i) { FocusRequester() })) }
                        }
                    }
                }
            }
        }
    }
}

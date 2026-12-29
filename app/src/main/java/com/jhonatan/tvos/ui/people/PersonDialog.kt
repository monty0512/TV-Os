package com.jhonatan.tvos.ui.people

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.colorsAt
import com.jhonatan.tvos.data.themeAt
import com.jhonatan.tvos.ui.components.Action
import com.jhonatan.tvos.ui.components.ActionKind
import com.jhonatan.tvos.ui.components.Dialog
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Line
import com.jhonatan.tvos.ui.components.Modal
import com.jhonatan.tvos.ui.components.NameRow
import com.jhonatan.tvos.ui.components.Open
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import com.jhonatan.tvos.ui.themes.themeName
import com.jhonatan.tvos.ui.theme.brush

/** Lo que se puede hacer en la ventana de una persona. */
class PersonActions(
    val onName: (String) -> Unit,
    /** Guarda la foto, fuera del hilo principal; false si no era una imagen. */
    val onPhoto: (ByteArray) -> Boolean,
    val onNoPhoto: () -> Unit,
    val onTheme: () -> Unit,
    /** Crear o Listo. */
    val onDone: () -> Unit,
    val onClose: () -> Unit,
    /** null = no se puede eliminar: es la única. */
    val onRemove: (() -> Unit)?,
)

/** Nombre, foto y tema en una sola ventana. La misma sirve para crear, para editar y para la primera vez. */
@Composable
fun PersonDialog(person: Profile, isNew: Boolean, first: Boolean, hour: Int, covered: Boolean, actions: PersonActions) {
    val t = LocalTv.current
    val name = remember { FocusRequester() }
    var photo by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    Modal(name, actions.onClose, covered = covered || photo) {
        Dialog(Modifier.width(600.dp)) {
            TvText(stringResource(if (first) R.string.person_first else if (isNew) R.string.person_new else R.string.person_edit), 20.sp, weight = FontWeight.ExtraBold)
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(Modifier.padding(top = 14.dp)) {
                    if (person.name.isBlank() && person.avatarVersion == 0L) Box(Modifier.size(112.dp).background(t.tile, CircleShape), contentAlignment = Alignment.Center) { Glyph(R.drawable.ic_user, 52.dp, t.fg) }
                    else ProfileAvatar(person, 112.dp, stringResource(R.string.profile_default))
                }
                Column(Modifier.weight(1f)) {
                    NameRow(stringResource(R.string.person_name), person.name, actions.onName, Modifier.focusRequester(name))
                    Line()
                    Open(stringResource(R.string.person_photo), null, stringResource(if (person.avatarVersion > 0) R.string.photo_change else if (isNew) R.string.photo_optional else R.string.photo_none)) { photo = true }
                    Line()
                    val colors = person.colorsAt(hour)
                    Open(stringResource(R.string.person_theme), null, "", end = {
                        if (colors != null) Box(Modifier.size(40.dp, 24.dp).background(remember(colors) { colors.brush() }, RoundedCornerShape(8.dp)))
                        TvText(person.settings.themeAt(hour)?.let { themeName(it) } ?: colors?.name.orEmpty().ifBlank { stringResource(R.string.theme_midnight) }, 14.sp, color = t.fgMuted)
                        Glyph(R.drawable.ic_chevron, 17.dp, t.fgMuted)
                    }, onClick = actions.onTheme)
                }
            }
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    isNew -> Action(stringResource(if (first) R.string.person_later else R.string.cancel), ActionKind.PLAIN, onClick = actions.onClose)
                    actions.onRemove != null -> Action(
                        if (asking) stringResource(R.string.person_remove_ask, person.name) else stringResource(R.string.remove), ActionKind.DANGER,
                        Modifier.onFocusChanged { if (!it.isFocused) asking = false },
                    ) { if (asking) actions.onRemove.invoke() else asking = true }
                }
                TvText(if (asking) stringResource(R.string.person_remove_note) else "", 12.5.sp, color = t.fgMuted, maxLines = 2, modifier = Modifier.padding(horizontal = 14.dp).weight(1f))
                Action(stringResource(if (isNew) R.string.person_create else R.string.done), ActionKind.MAIN, enabled = person.name.isNotBlank() || !isNew, onClick = actions.onDone)
            }
        }
        if (isNew && person.name.isBlank()) TvText(stringResource(R.string.person_create_note), 13.sp, color = Color(0xFFAAB0BE), modifier = Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 16.dp))
    }
    if (photo) PhotoDialog(
        actions.onPhoto, onDone = { photo = false }, onClose = { photo = false },
        onRemove = if (person.avatarVersion == 0L) null else {
            {
                actions.onNoPhoto()
                photo = false
            }
        },
    )
}

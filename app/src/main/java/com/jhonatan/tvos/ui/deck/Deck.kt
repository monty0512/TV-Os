package com.jhonatan.tvos.ui.deck

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.components.displayName
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText

/** Margen lateral de todas las pantallas (deja libre el borde que algunas TV recortan). */
val SidePadding = 40.dp
val DeckGap = 14.dp
private val CardRadius = 22.dp

/** Secciones de abajo, en el orden en que rodean a la activa. */
enum class Section(@StringRes val label: Int, @DrawableRes val icon: Int) {
    CONTROL(R.string.section_control, R.drawable.ic_control),
    HOME(R.string.section_home, R.drawable.ic_home),
    APPS(R.string.section_apps, R.drawable.ic_apps),
    SCENES(R.string.section_scenes, R.drawable.ic_bolt),
    SETTINGS(R.string.section_settings, R.drawable.ic_settings),
}

@StringRes
fun SceneId.label() = when (this) {
    SceneId.DAY -> R.string.scene_day
    SceneId.AFTERNOON -> R.string.scene_afternoon
    SceneId.NIGHT -> R.string.scene_night
}

/** Marco común, como el de Phone Deck: barra superior, contenido y secciones abajo. */
@Composable
fun DeckFrame(
    section: Section,
    profile: Profile?,
    phoneLinked: Boolean,
    background: ImageBitmap?,
    onProfile: () -> Unit,
    onSection: (Section) -> Unit,
    onSearch: () -> Unit,
    onLinkPhone: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = LocalTv.current
    Box(Modifier.fillMaxSize().background(t.bg)) {
        if (background != null) {
            Image(background, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(t.bg.copy(alpha = 0.62f)))
        }
        Column(
            Modifier.fillMaxSize().padding(start = SidePadding, end = SidePadding, top = 18.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TopBar(section, profile, phoneLinked, onProfile, onSearch, onLinkPhone)
            Box(Modifier.fillMaxWidth().weight(1f), content = content)
            Dock(section, onSection)
        }
    }
}

@Composable
private fun TopBar(section: Section, profile: Profile?, phoneLinked: Boolean, onProfile: () -> Unit, onSearch: () -> Unit, onLinkPhone: () -> Unit) {
    val t = LocalTv.current
    val fallback = stringResource(R.string.profile_default)
    Box(Modifier.fillMaxWidth().height(36.dp)) {
        Pressable(onProfile, stringResource(R.string.who_watching), 10.dp, Modifier.align(Alignment.CenterStart)) {
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                if (profile != null) ProfileAvatar(profile, 32.dp, fallback, shape = RoundedCornerShape(9.dp))
                TvText(profile?.displayName(fallback) ?: fallback, 16.sp, weight = FontWeight.Medium)
                profile?.settings?.activeScene?.let { TvText("· " + stringResource(it.label()), 16.sp, color = t.fgMuted) }
                Box(Modifier)
            }
        }
        TvText(stringResource(section.label), 19.sp, weight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
        Row(
            Modifier.align(Alignment.CenterEnd),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pressable(onLinkPhone, stringResource(R.string.link_open), 8.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(if (phoneLinked) Color(0xFF3ECF8E) else t.fgMuted, CircleShape))
                    TvText(stringResource(if (phoneLinked) R.string.phone_linked else R.string.link_open), 15.sp, color = t.fgMuted)
                }
            }
            Pressable(onSearch, stringResource(R.string.apps_search), 8.dp) { Glyph(R.drawable.ic_search, 20.dp, t.fgMuted) }
        }
    }
}

/** Secciones: la activa al centro en su cápsula. Al recibir el foco, las demás enseñan su nombre. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Dock(active: Section, onSection: (Section) -> Unit) {
    val all = Section.entries
    val i = all.indexOf(active)
    val around = { offset: Int -> all[(i + offset + all.size) % all.size] }
    val center = remember { FocusRequester() }
    Row(
        // Al bajar desde el contenido, el foco llega siempre a la sección activa. El puntero va directo a la que señala.
        Modifier.fillMaxWidth().height(40.dp).focusProperties { enter = { if (it == FocusDirection.Down) center else FocusRequester.Default } }.focusGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            DockItem(around(-2), false, onSection)
            DockItem(around(-1), false, onSection)
        }
        Box(Modifier.padding(horizontal = 18.dp)) { DockItem(active, true, onSection, Modifier.focusRequester(center)) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            DockItem(around(1), false, onSection)
            DockItem(around(2), false, onSection)
        }
    }
}

@Composable
private fun DockItem(section: Section, active: Boolean, onSection: (Section) -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTv.current
    val name = stringResource(section.label)
    var focused by remember { mutableStateOf(false) }
    val color = if (active) t.accent else if (focused) t.fg else t.fgMuted
    Row(
        modifier
            .height(40.dp)
            .focusRing(focused, 20.dp)
            .background(if (active) t.accent.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(20.dp))
            .semantics { contentDescription = name }
            .remoteClickable(onClick = { onSection(section) }, onFocus = { focused = it })
            .padding(horizontal = if (active) 20.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(section.icon, 22.dp, color)
        if (active || focused) TvText(name, 16.sp, weight = FontWeight.SemiBold, color = color)
    }
}

/** Zona que se puede elegir y que solo se marca al recibir el foco. */
@Composable
fun Pressable(onClick: () -> Unit, description: String, radius: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .focusRing(focused, radius)
            .semantics { contentDescription = description }
            .remoteClickable(onClick = onClick, onFocus = { focused = it }),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Tarjeta de Phone Deck. */
@Composable
fun DeckCard(modifier: Modifier = Modifier, focused: Boolean = false, clip: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val t = LocalTv.current
    val shape = RoundedCornerShape(CardRadius)
    Box(
        modifier
            .focusRing(focused, CardRadius)
            .then(if (clip) Modifier.clip(shape) else Modifier)
            .background(t.card.copy(alpha = 0.94f), shape)
            .border(1.dp, t.line, shape),
        content = content,
    )
}

/** Título pequeño de una tarjeta, con su icono. */
@Composable
fun CardTitle(@DrawableRes icon: Int, text: String) {
    val t = LocalTv.current
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(icon, 19.dp, t.fgMuted)
        TvText(text, 15.sp, color = t.fgMuted)
    }
}

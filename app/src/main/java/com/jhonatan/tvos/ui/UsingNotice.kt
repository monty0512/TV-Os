package com.jhonatan.tvos.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.ui.components.ProfileAvatar
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.delay

private const val NOTICE_MS = 3_000L

/** "Pepi está usando el TV", al tomarla otra persona desde su móvil. No toca el foco y se va sola. */
@Composable
fun BoxScope.UsingNotice(active: Profile?) {
    val t = LocalTv.current
    var last by remember { mutableStateOf(active?.id) }
    var shown by remember { mutableStateOf<Profile?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(active?.id) {
        if (active == null || active.id == last) return@LaunchedEffect
        last = active.id
        if (active.name.isBlank()) return@LaunchedEffect
        shown = active
        visible = true
        delay(NOTICE_MS)
        visible = false
    }
    AnimatedVisibility(visible, Modifier.align(Alignment.TopCenter).padding(top = 24.dp), enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
        val p = shown ?: return@AnimatedVisibility
        val shape = RoundedCornerShape(23.dp)
        Row(
            Modifier.height(46.dp).background(t.card, shape).border(1.dp, t.line, shape).padding(start = 7.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(p, 33.dp, "")
            TvText(stringResource(R.string.using_tv, p.name), 15.5.sp, weight = FontWeight.SemiBold)
        }
    }
}

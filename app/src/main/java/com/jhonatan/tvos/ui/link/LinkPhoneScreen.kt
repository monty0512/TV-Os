package com.jhonatan.tvos.ui.link

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.link.LinkAccess
import com.jhonatan.tvos.link.TvDeckLink
import com.jhonatan.tvos.system.Qr
import com.jhonatan.tvos.ui.components.TvButton
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Vincular la app TV Deck del móvil: QR y código de 6 cifras. El código solo sirve con esta pantalla abierta. */
@Composable
fun LinkPhoneScreen(onBack: () -> Unit) {
    val t = LocalTv.current
    val context = LocalContext.current
    val offer by TvDeckLink.offer.collectAsState()
    val linked by TvDeckLink.justLinked.collectAsState()
    val phones by TvDeckLink.phones.collectAsState()

    DisposableEffect(Unit) {
        TvDeckLink.openPairing(context)
        onDispose { TvDeckLink.closePairing(context) }
    }
    // Un código nuevo poco antes de que venza el que se ve.
    LaunchedEffect(offer?.code, linked) {
        if (linked == null && offer != null) {
            delay(LinkAccess.CODE_MS - 5_000)
            TvDeckLink.renewCode(context)
        }
    }
    LaunchedEffect(linked) {
        if (linked != null) {
            delay(2_500)
            onBack()
        }
    }
    var qr by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(offer?.qr) {
        qr = offer?.qr?.let { withContext(Dispatchers.Default) { Qr.bitmap(it, 480) } }
    }
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { backFocus.requestFocus() }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.offset(110.dp, 138.dp).size(250.dp).background(Color.White, RoundedCornerShape(18.dp)).padding(12.dp),
            contentAlignment = Alignment.Center,
        ) { qr?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
        Column(Modifier.padding(start = 420.dp, top = 118.dp).width(480.dp)) {
            TvText(stringResource(R.string.link_title), 30.sp, weight = FontWeight.ExtraBold)
            TvText(stringResource(R.string.link_steps), 17.sp, maxLines = 4, modifier = Modifier.padding(top = 12.dp))
            offer?.let {
                TvText("${it.code.take(3)} ${it.code.drop(3)}", 50.sp, weight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
                TvText(stringResource(R.string.link_address, it.address), 14.sp, color = t.fgMuted, modifier = Modifier.padding(top = 4.dp))
            }
            val phone = linked
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).background(if (phone != null) Color(0xFF30D158) else Color(0xFFFFB340), CircleShape))
                TvText(
                    when {
                        phone != null -> stringResource(R.string.link_done, phone.name)
                        offer == null -> stringResource(R.string.link_preparing)
                        else -> stringResource(R.string.link_waiting)
                    },
                    15.sp, weight = if (phone != null) FontWeight.SemiBold else FontWeight.Normal, color = if (phone != null) t.fg else t.fgMuted,
                )
            }
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(stringResource(R.string.back), onClick = onBack, modifier = Modifier.focusRequester(backFocus))
                if (phones.isNotEmpty()) TvButton(stringResource(R.string.link_forget_all), onClick = { TvDeckLink.forgetAll(context) })
            }
        }
    }
}

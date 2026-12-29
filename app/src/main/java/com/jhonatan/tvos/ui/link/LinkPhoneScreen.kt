package com.jhonatan.tvos.ui.link

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.jhonatan.tvos.ui.deck.SidePadding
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

    Row(
        Modifier.fillMaxSize().background(t.bg).padding(horizontal = SidePadding * 1.5f, vertical = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TvText(stringResource(R.string.link_title), 34.sp, weight = FontWeight.Bold, maxLines = 2)
            TvText(stringResource(R.string.link_steps), 17.sp, color = t.fgMuted, maxLines = 4)
            offer?.let {
                TvText("${it.code.take(3)} ${it.code.drop(3)}", 40.sp, weight = FontWeight.Bold)
                TvText(stringResource(R.string.link_address, it.address), 15.sp, color = t.fgMuted)
            }
            if (phones.isNotEmpty()) TvText(stringResource(R.string.link_count, phones.size), 15.sp, color = t.fgMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(stringResource(R.string.back), onClick = onBack, modifier = Modifier.focusRequester(backFocus))
                if (phones.isNotEmpty()) TvButton(stringResource(R.string.link_forget_all), onClick = { TvDeckLink.forgetAll(context) })
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier.size(260.dp).background(Color.White, RoundedCornerShape(20.dp)).padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                qr?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
            }
            val phone = linked
            TvText(
                text = when {
                    phone != null -> stringResource(R.string.link_done, phone.name)
                    offer == null -> stringResource(R.string.link_preparing)
                    else -> stringResource(R.string.link_waiting)
                },
                size = 16.sp,
                weight = if (phone != null) FontWeight.SemiBold else FontWeight.Normal,
                color = if (phone != null) Color(0xFF30D158) else t.fgMuted,
            )
        }
    }
}

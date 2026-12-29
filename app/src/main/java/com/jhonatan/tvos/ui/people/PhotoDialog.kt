package com.jhonatan.tvos.ui.people

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.system.PhotoServer
import com.jhonatan.tvos.system.Qr
import com.jhonatan.tvos.system.UsbPhotos
import com.jhonatan.tvos.ui.components.Action
import com.jhonatan.tvos.ui.components.ActionKind
import com.jhonatan.tvos.ui.components.Dialog
import com.jhonatan.tvos.ui.components.Modal
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Elegir una foto: con el celular (un código QR abre una página, sin instalar nada) o desde una USB.
 * [take] la guarda fuera del hilo principal y dice si servía; después se llama a [onDone].
 */
@Composable
fun PhotoDialog(take: (ByteArray) -> Boolean, onDone: () -> Unit, onClose: () -> Unit, onRemove: (() -> Unit)? = null) {
    val t = LocalTv.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val firstPhoto = remember { FocusRequester() }
    var url by remember { mutableStateOf<String?>(null) }
    var usb by remember { mutableStateOf<List<File>?>(null) }
    var note by remember { mutableStateOf<Int?>(null) }
    val keep by rememberUpdatedState(take)
    val done by rememberUpdatedState(onDone)
    DisposableEffect(Unit) {
        val server = PhotoServer(context) { bytes -> keep(bytes).also { ok -> if (ok) scope.launch { done() } } }
        url = server.start()
        onDispose { server.stop() }
    }
    fun search() {
        note = R.string.weather_searching
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { UsbPhotos.list(context) }.getOrDefault(emptyList()) }
            usb = found.ifEmpty { null }
            note = if (found.isEmpty()) R.string.photo_usb_none else null
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) search() else note = R.string.photo_usb_denied }
    LaunchedEffect(usb) {
        if (usb == null) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstPhoto.requestFocus() }
    }
    Modal(first, onClose) {
        Dialog(Modifier.width(680.dp)) {
            TvText(stringResource(R.string.photo_title), 20.sp, weight = FontWeight.ExtraBold)
            Spacer(Modifier.height(16.dp))
            val photos = usb
            if (photos != null) LazyVerticalGrid(
                GridCells.Fixed(5), Modifier.fillMaxWidth().height(250.dp), contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(photos, key = { _, it -> it.path }) { i, file ->
                    Thumb(file, if (i == 0) Modifier.focusRequester(firstPhoto) else Modifier) {
                        note = R.string.photo_reading
                        scope.launch {
                            if (withContext(Dispatchers.IO) { runCatching { take(file.readBytes()) }.getOrDefault(false) }) onDone() else note = R.string.photo_bad
                        }
                    }
                }
            } else Row(Modifier.height(212.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                val address = url
                Box(Modifier.size(208.dp).background(if (address == null) t.tile else Color.White, RoundedCornerShape(18.dp)).padding(10.dp), contentAlignment = Alignment.Center) {
                    if (address != null) {
                        val code = remember(address) { Qr.bitmap(address, 480) }
                        Image(code, stringResource(R.string.photo_title), Modifier.fillMaxSize())
                    } else TvText(stringResource(R.string.photo_no_network), 14.sp, color = t.fgMuted, maxLines = 5)
                }
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    listOf(R.string.photo_step_1, R.string.photo_step_2, R.string.photo_step_3).forEachIndexed { i, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(24.dp).background(t.tile, CircleShape), contentAlignment = Alignment.Center) { TvText("${i + 1}", 13.sp, weight = FontWeight.Bold) }
                            TvText(stringResource(step), 16.sp, maxLines = 2)
                        }
                    }
                    TvText(stringResource(R.string.photo_note), 13.sp, color = t.fgMuted, maxLines = 3)
                }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TvText(note?.let { stringResource(it) }.orEmpty(), 13.5.sp, color = t.fgMuted, maxLines = 2, modifier = Modifier.weight(1f))
                if (onRemove != null) Action(stringResource(R.string.photo_remove), ActionKind.DANGER, onClick = onRemove)
                if (photos == null) Action(stringResource(R.string.photo_usb), ActionKind.PLAIN) { if (UsbPhotos.allowed(context)) search() else ask.launch(UsbPhotos.permission) }
                Action(stringResource(R.string.cancel), ActionKind.PLAIN, Modifier.focusRequester(first), onClick = onClose)
            }
        }
    }
}

@Composable
private fun Thumb(file: File, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file) { picture = Images.load(context, Uri.fromFile(file).toString(), 160, 160) }
    Box(
        modifier.fillMaxWidth().aspectRatio(1f).focusRing(focused, 14.dp, gap = 0.dp).clip(RoundedCornerShape(14.dp)).background(LocalTv.current.tile)
            .semantics { contentDescription = file.name }.remoteClickable(onClick = onClick, onFocus = { focused = it }),
    ) { picture?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) } }
}

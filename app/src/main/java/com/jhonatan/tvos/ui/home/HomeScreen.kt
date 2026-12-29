package com.jhonatan.tvos.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.data.darken
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.InputTile
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.greeting
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.DeckCard
import com.jhonatan.tvos.ui.deck.DeckGap
import com.jhonatan.tvos.ui.deck.WeatherCard
import com.jhonatan.tvos.ui.deck.cityMinute
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Date

private const val ROTATE_MS = 7_000L
// Tamaño de decodificación (px): la tarjeta grande mide unos 870 × 810 a 1080p.
private const val HERO_W = 1280
private const val HERO_H = 720

/** Apps en el grupo del Inicio: dos filas de cuatro. */
const val FAVORITES = 8

data class TileSize(val columns: Int, val icon: Dp)

/** Columnas de Apps y de la edición según Ajustes (5/6/7). */
fun tileSize(density: Density) = when (density) {
    Density.LARGE -> TileSize(5, 84.dp)
    Density.MEDIUM -> TileSize(6, 74.dp)
    Density.COMPACT -> TileSize(7, 66.dp)
}

/** Lo que ofrece la tarjeta grande: lo que estaba a medias o, si no hay nada, lo que proponen las favoritas. */
data class Hero(val items: List<ShelfItem>, val watching: Boolean)

/** Inicio con la disposición de Phone Deck: tarjeta grande, hora, clima y grupo de apps. */
@Composable
fun HomeScreen(
    apps: List<TvApp>,
    videoApps: List<TvApp>,
    inputs: List<TvInput>,
    hero: Hero,
    loading: Boolean,
    homeEvents: Int,
    profileName: String,
    weather: WeatherNow?,
    onLaunch: (TvApp) -> Unit,
    onOpenProgram: (ShelfItem) -> Unit,
    onOpenInput: (TvInput) -> Unit,
    onEdit: (TvApp) -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    // Al pulsar Inicio (o al cargar): foco en la primera app del grupo.
    LaunchedEffect(homeEvents, apps.isNotEmpty()) {
        if (apps.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstFocus.requestFocus() }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(DeckGap)) {
        HeroCard(hero, apps, profileName, onOpenProgram, Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(DeckGap)) {
            Row(Modifier.fillMaxWidth().height(146.dp), horizontalArrangement = Arrangement.spacedBy(DeckGap)) {
                ClockCard(now, Modifier.weight(1f).fillMaxHeight())
                if (weather != null) {
                    val minute = remember(now) { Calendar.getInstance().run { get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE) } }
                    WeatherCard(weather, cityMinute(weather, now, minute), Modifier.weight(1f).fillMaxHeight())
                }
            }
            GroupCard(apps, videoApps, inputs, loading, firstFocus, onLaunch, onOpenInput, onEdit, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

@Composable
private fun HeroCard(hero: Hero, apps: List<TvApp>, profileName: String, onOpen: (ShelfItem) -> Unit, modifier: Modifier) {
    val t = LocalTv.current
    val context = LocalContext.current
    val items = hero.items
    var index by remember(items) { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }
    // Rota sola mientras no está elegida.
    LaunchedEffect(items, focused) {
        while (items.size > 1 && !focused) {
            delay(ROTATE_MS)
            index = (index + 1) % items.size
        }
    }
    val item = items.getOrNull(index)
    val app = item?.let { i -> apps.firstOrNull { it.packageName == i.packageName } }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item?.imageUri) { picture = item?.imageUri?.let { Images.load(context, it, HERO_W, HERO_H) } }

    DeckCard(
        modifier.then(
            if (item == null) Modifier else Modifier
                .onPreviewKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    // ◀ pasa a la siguiente pendiente; ▶ sale hacia las apps.
                    if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_LEFT || items.size < 2) return@onPreviewKeyEvent false
                    if (n.action == NativeKeyEvent.ACTION_DOWN) index = (index + 1) % items.size
                    true
                }
                .remoteClickable(onClick = { onOpen(item) }, onFocus = { focused = it }),
        ),
        focused = focused,
        clip = false,
    ) {
        val shape = RoundedCornerShape(22.dp)
        val tint = app?.color ?: t.accent
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(darken(tint, 0.45f), Color(0xFF0B0C12))), shape))
        picture?.takeIf { item != null }?.let {
            Image(it, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize().clip(shape))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.28f to Color.Transparent, 0.62f to Color(0xD90B0C12), 1f to Color(0xFF0B0C12)), shape))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp)) {
            if (item == null) {
                TvText(greeting(profileName), 27.sp, weight = FontWeight.Bold, color = Color.White, maxLines = 2)
                Spacer(Modifier.height(6.dp))
                TvText(stringResource(R.string.hero_empty), 15.sp, color = Muted, maxLines = 3)
                return@Column
            }
            TvText(stringResource(if (hero.watching) R.string.hero_watching else R.string.hero_suggested), 13.sp, weight = FontWeight.Bold, color = t.accent)
            Spacer(Modifier.height(5.dp))
            TvText(item.title, 27.sp, weight = FontWeight.Bold, color = Color.White, maxLines = 2)
            Spacer(Modifier.height(3.dp))
            val hint = when {
                focused && items.size > 1 -> R.string.hero_hint_more
                hero.watching -> R.string.hero_hint_continue
                else -> R.string.hero_hint_open
            }
            TvText(listOfNotNull(app?.label, if (focused) null else item.subtitle, stringResource(hint)).joinToString(" · "), 15.sp, color = Muted)
            Spacer(Modifier.height(14.dp))
            val progress = item.progress
            if (progress != null) {
                Box(Modifier.fillMaxWidth().height(5.dp).background(Color(0x33FFFFFF), RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxWidth(progress).height(5.dp).background(t.accent, RoundedCornerShape(3.dp)))
                }
                Spacer(Modifier.height(13.dp))
            }
            Row(Modifier.fillMaxWidth()) {
                if (progress != null) Stat("${(progress * 100).toInt()}%", stringResource(R.string.hero_seen), Color(0xFF3ECF8E), Modifier.weight(1f))
                item.minutesLeft?.let { Stat("$it min", stringResource(R.string.hero_left), Color.White, Modifier.weight(1f)) }
                Stat(
                    stringResource(R.string.hero_of, index + 1, items.size),
                    stringResource(if (hero.watching) R.string.hero_pending else R.string.hero_ideas), Color.White, Modifier.weight(1f),
                )
            }
        }
    }
}

private val Muted = Color(0xFFC9CDD8)

@Composable
private fun Stat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        TvText(value, 23.sp, weight = FontWeight.Bold, color = color)
        TvText(label, 13.sp, color = Muted)
    }
}

@Composable
private fun ClockCard(now: Long, modifier: Modifier) {
    val t = LocalTv.current
    val context = LocalContext.current
    val volume = rememberVolume()
    DeckCard(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 13.dp), verticalArrangement = Arrangement.SpaceBetween) {
            val date = remember(now) { Date(now) }
            TvText(DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", date).toString(), 33.sp, weight = FontWeight.Bold)
            Column {
                TvText(DateFormat.format("EEEE d", date).toString().replaceFirstChar { it.uppercase() }, 17.sp, weight = FontWeight.SemiBold)
                TvText(stringResource(R.string.volume_value, volume), 14.sp, color = t.fgMuted)
            }
        }
    }
}

/** Volumen actual; cambia también cuando se ajusta con el mando o el móvil. */
@Composable
fun rememberVolume(): Int {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(Volume.level(context).first) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                level = Volume.level(c).first
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return level
}

private enum class Group(val label: Int) { VIDEO(R.string.group_video), FAVORITES(R.string.group_favorites), INPUTS(R.string.group_inputs) }

/** Grupo de botones con pestañas: ◀ ▶ sobre los nombres cambian de grupo. */
@Composable
private fun GroupCard(
    apps: List<TvApp>,
    videoApps: List<TvApp>,
    inputs: List<TvInput>,
    loading: Boolean,
    firstFocus: FocusRequester,
    onLaunch: (TvApp) -> Unit,
    onOpenInput: (TvInput) -> Unit,
    onEdit: (TvApp) -> Unit,
    modifier: Modifier,
) {
    val t = LocalTv.current
    val groups = Group.entries.filter { it == Group.FAVORITES || (it == Group.VIDEO && videoApps.isNotEmpty()) || (it == Group.INPUTS && inputs.isNotEmpty()) }
    var chosen by rememberSaveable { mutableStateOf(Group.FAVORITES) }
    val group = if (chosen in groups) chosen else Group.FAVORITES
    val at = groups.indexOf(group)
    var tabsFocused by remember { mutableStateOf(false) }

    DeckCard(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 9.dp, bottom = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .focusRing(tabsFocused, 12.dp)
                    .focusProperties { down = firstFocus }
                    .onPreviewKeyEvent { event ->
                        val n = event.nativeKeyEvent
                        val next = when (n.keyCode) {
                            NativeKeyEvent.KEYCODE_DPAD_LEFT -> at - 1
                            NativeKeyEvent.KEYCODE_DPAD_RIGHT -> at + 1
                            else -> return@onPreviewKeyEvent false
                        }
                        // En los extremos la flecha sale del grupo.
                        if (next !in groups.indices) return@onPreviewKeyEvent false
                        if (n.action == NativeKeyEvent.ACTION_DOWN) chosen = groups[next]
                        true
                    }
                    .then(if (groups.size > 1) Modifier.remoteClickable(onClick = { chosen = groups[(at + 1) % groups.size] }, onFocus = { tabsFocused = it }) else Modifier)
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(at - 1, at, at + 1).forEach { i ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        groups.getOrNull(i)?.let {
                            TvText(stringResource(it.label), if (i == at) 18.sp else 14.sp, weight = FontWeight.SemiBold, color = if (i == at) t.fg else t.fgMuted.copy(alpha = 0.75f))
                        }
                    }
                }
            }
            if (loading && apps.isEmpty()) TvText(stringResource(R.string.loading_apps), 15.sp, color = t.fgMuted)
            val icon = if (t.textScale > 1f) 52.dp else 58.dp
            val shown: List<Any> = when (group) {
                Group.FAVORITES -> apps.take(FAVORITES)
                Group.VIDEO -> videoApps.take(FAVORITES)
                Group.INPUTS -> inputs.take(FAVORITES)
            }
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..1).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        (0..3).forEach { col ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                                val focus = if (row + col == 0) Modifier.focusRequester(firstFocus) else Modifier
                                when (val it = shown.getOrNull(row * 4 + col)) {
                                    is TvApp -> AppTile(it, icon, onClick = { onLaunch(it) }, onLongClick = { onEdit(it) }, modifier = focus)
                                    is TvInput -> InputTile(it.label, icon, onClick = { onOpenInput(it) }, modifier = focus)
                                    else -> Spacer(Modifier.height(icon))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

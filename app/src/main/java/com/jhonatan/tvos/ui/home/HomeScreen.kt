package com.jhonatan.tvos.ui.home

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.ui.components.AppFace
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.Margin
import com.jhonatan.tvos.ui.components.TileName
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.greeting
import com.jhonatan.tvos.ui.components.grow
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.Panel
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.deck.StatusPill
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import com.jhonatan.tvos.ui.theme.onPicture
import kotlinx.coroutines.delay

private const val ROTATE_MS = 10_000L

/** Apps favoritas: las primeras del orden del perfil. */
const val FAVORITES = 6

/** Columnas de Apps y de la edición según Ajustes. */
fun columns(density: Density) = when (density) {
    Density.LARGE -> 5
    Density.MEDIUM -> 6
    Density.COMPACT -> 7
}

/** Lo que enseña el Inicio: lo que estaba a medias o, si no hay nada, lo que proponen las favoritas. */
data class Hero(val items: List<ShelfItem>, val watching: Boolean)

/**
 * Inicio a pantalla completa. La imagen de fondo la pinta la raíz: aquí se avisa con [onArt] de cuál toca.
 * Tiene dos pasos: las favoritas abajo y, con ▼, la fila "Continuar viendo". Otro ▼ lleva a todas las apps.
 */
@Composable
fun HomeScreen(
    apps: List<TvApp>,
    hero: Hero,
    /** La imagen llena la pantalla (si no, el título deja sitio a la carátula). */
    wideArt: Boolean,
    loading: Boolean,
    homeEvents: Int,
    /** true = fila "Continuar viendo". */
    row: Boolean,
    onRow: (Boolean) -> Unit,
    profile: Profile?,
    weather: WeatherNow?,
    onArt: (ShelfItem?) -> Unit,
    onLaunch: (TvApp) -> Unit,
    onOpenProgram: (ShelfItem) -> Unit,
    onEdit: (TvApp) -> Unit,
    onAllApps: () -> Unit,
    onProfile: () -> Unit,
) {
    val items = hero.items
    var index by rememberSaveable { mutableIntStateOf(0) }
    val at = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val item = items.getOrNull(at)
    val showRow = row && items.isNotEmpty()
    LaunchedEffect(item) { onArt(item) }
    val step by rememberUpdatedState<(Boolean) -> Unit> { down ->
        if (down) { if (!showRow && items.isNotEmpty()) onRow(true) else onAllApps() } else if (showRow) onRow(false)
    }

    // Va siempre sobre una imagen oscurecida: colores claros aunque el tema sea claro.
    CompositionLocalProvider(LocalTv provides LocalTv.current.onPicture()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(0f to Color(0xB3000000), 0.62f to Color.Transparent))
                .background(if (showRow) Brush.verticalGradient(0.3f to Color.Transparent, 0.78f to Color(0xE60B0D12)) else Brush.verticalGradient(0.52f to Color.Transparent, 1f to Color(0xD90B0D12)))
                .pointerInput(Unit) {
                    // Rueda del puntero: cambia de paso.
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            val by = if (e.type == PointerEventType.Scroll) e.changes.first().scrollDelta.y else 0f
                            if (by != 0f) step(by > 0)
                        }
                    }
                },
        ) {
            if (showRow) WatchRow(items, at, hero.watching, apps, onIndex = { index = it }, onOpenProgram, onStep = { step(it) }, wideArt)
            else Favorites(apps, hero, at, wideArt, loading, homeEvents, profile, onIndex = { index = it }, onLaunch, onOpenProgram, onEdit, onDown = { step(true) })
            StatusPill(weather, profile, onProfile)
        }
    }
}

@Composable
private fun detail(item: ShelfItem): String? =
    item.minutesLeft?.let { stringResource(R.string.minutes_left, if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min") } ?: item.subtitle

/** Título de lo que se ve en la imagen. */
@Composable
private fun Heading(item: ShelfItem, app: TvApp?, watching: Boolean, wideArt: Boolean, modifier: Modifier = Modifier, extra: @Composable () -> Unit) {
    Column(modifier.widthIn(max = if (wideArt) 560.dp else 420.dp)) {
        val where = app?.label
        TvText(
            when {
                where == null -> stringResource(if (watching) R.string.hero_watching else R.string.hero_suggested)
                else -> stringResource(if (watching) R.string.hero_watching_in else R.string.hero_suggested_in, where)
            },
            14.sp, weight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        TvText(item.title, 40.sp, weight = FontWeight.ExtraBold, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        extra()
    }
}

@Composable
private fun BoxScope.Favorites(
    apps: List<TvApp>, hero: Hero, at: Int, wideArt: Boolean, loading: Boolean, homeEvents: Int, profile: Profile?,
    onIndex: (Int) -> Unit, onLaunch: (TvApp) -> Unit, onOpen: (ShelfItem) -> Unit, onEdit: (TvApp) -> Unit, onDown: () -> Unit,
) {
    val items = hero.items
    val item = items.getOrNull(at)
    val firstFocus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    // Al pulsar Inicio (o al cargar): foco en la primera favorita.
    LaunchedEffect(homeEvents, apps.isNotEmpty()) {
        if (apps.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstFocus.requestFocus() }
    }
    // La imagen cambia sola mientras no está elegida.
    LaunchedEffect(items, at, focused) {
        if (items.size < 2 || focused) return@LaunchedEffect
        delay(ROTATE_MS)
        onIndex((at + 1) % items.size)
    }
    if (item != null) {
        Heading(
            item, apps.firstOrNull { it.packageName == item.packageName }, hero.watching, wideArt,
            Modifier
                .padding(start = SidePadding, top = 42.dp)
                .semantics { contentDescription = item.title }
                .onPreviewKeyEvent { event ->
                    val n = event.nativeKeyEvent
                    val next = when (n.keyCode) {
                        NativeKeyEvent.KEYCODE_DPAD_LEFT -> at - 1
                        NativeKeyEvent.KEYCODE_DPAD_RIGHT -> at + 1
                        else -> return@onPreviewKeyEvent false
                    }
                    // En los extremos la flecha sale: al menú o al perfil.
                    if (next !in items.indices) return@onPreviewKeyEvent false
                    if (n.action == NativeKeyEvent.ACTION_DOWN) onIndex(next)
                    true
                }
                .remoteClickable(onClick = { onOpen(item) }, onFocus = { focused = it }),
        ) {
            if (focused) Row(
                Modifier.height(40.dp).background(Color.White, RoundedCornerShape(20.dp)).padding(start = 14.dp, end = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(R.drawable.ic_play, 18.dp, Color(0xFF111111))
                TvText(stringResource(if (hero.watching) R.string.hero_continue else R.string.hero_open), 15.sp, weight = FontWeight.Bold, color = Color(0xFF111111))
            } else detail(item)?.let { TvText(it, 16.sp, weight = FontWeight.Medium, maxLines = 2) }
        }
        if (items.size > 1) Row(Modifier.align(Alignment.TopCenter).padding(top = 372.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items.indices.forEach {
                Box(Modifier.width(if (it == at) 20.dp else 6.dp).height(6.dp).background(Color.White.copy(alpha = if (it == at) 1f else 0.5f), RoundedCornerShape(3.dp)))
            }
        }
    } else Column(Modifier.padding(start = SidePadding, top = 42.dp).widthIn(max = 560.dp)) {
        TvText(greeting(profile?.name.orEmpty()), 40.sp, weight = FontWeight.ExtraBold, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        TvText(stringResource(R.string.hero_empty), 16.sp, maxLines = 3)
    }
    Panel(Modifier.align(Alignment.TopCenter).padding(start = 28.dp, end = 28.dp, top = 392.dp).fillMaxWidth().height(108.dp), alpha = 0.76f) {
        FavoritesRow(apps, firstFocus, onLaunch, onEdit, Modifier.onPreviewKeyEvent { event ->
            val n = event.nativeKeyEvent
            if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_DOWN) return@onPreviewKeyEvent false
            if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) onDown()
            true
        })
        if (loading && apps.isEmpty()) TvText(stringResource(R.string.loading_apps), 15.sp, modifier = Modifier.align(Alignment.Center))
    }
    TvText(
        stringResource(if (items.isEmpty()) R.string.section_apps else if (hero.watching) R.string.watch_row else R.string.suggest_row),
        16.sp, weight = FontWeight.Bold,
        modifier = Modifier.padding(start = SidePadding, top = 512.dp).pointerInput(Unit) {
            awaitPointerEventScope { while (true) if (awaitPointerEvent().type == PointerEventType.Release) onDown() }
        },
    )
}

/** Las seis favoritas en su barra. */
@Composable
fun BoxScope.FavoritesRow(apps: List<TvApp>, first: FocusRequester?, onLaunch: (TvApp) -> Unit, onEdit: (TvApp) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        (0 until FAVORITES).forEach { i ->
            Box(Modifier.weight(1f)) {
                apps.getOrNull(i)?.let { app ->
                    AppTile(
                        app, null, onClick = { onLaunch(app) }, onLongClick = { onEdit(app) }, name = TileName.NEVER,
                        modifier = if (i == 0 && first != null) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.WatchRow(
    items: List<ShelfItem>, at: Int, watching: Boolean, apps: List<TvApp>,
    onIndex: (Int) -> Unit, onOpen: (ShelfItem) -> Unit, onStep: (Boolean) -> Unit, wideArt: Boolean,
) {
    val list = rememberLazyListState(at)
    val focus = remember { FocusRequester() }
    val start = remember { at }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    val item = items[at]
    Heading(item, apps.firstOrNull { it.packageName == item.packageName }, watching, wideArt, Modifier.padding(start = SidePadding, top = 42.dp)) {
        detail(item)?.let { TvText(it, 16.sp, weight = FontWeight.Medium, maxLines = 2) }
    }
    TvText(stringResource(if (watching) R.string.watch_row else R.string.suggest_row), 16.sp, weight = FontWeight.Bold, modifier = Modifier.padding(start = SidePadding, top = 282.dp))
    val margin = with(LocalDensity.current) { SidePadding.toPx() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(margin) { Margin(margin) }) { LazyRow(
        Modifier.padding(top = 304.dp).onPreviewKeyEvent { event ->
            val n = event.nativeKeyEvent
            // ▲ llega al perfil por el paso anterior; ▼ sigue hacia todas las apps.
            if (n.keyCode != NativeKeyEvent.KEYCODE_DPAD_UP && n.keyCode != NativeKeyEvent.KEYCODE_DPAD_DOWN) return@onPreviewKeyEvent false
            if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) onStep(n.keyCode == NativeKeyEvent.KEYCODE_DPAD_DOWN)
            true
        },
        state = list,
        contentPadding = PaddingValues(horizontal = SidePadding, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        itemsIndexed(items, key = { _, it -> it.id }) { i, it ->
            val app = apps.firstOrNull { a -> a.packageName == it.packageName }
            WatchCard(it, app, onClick = { onOpen(it) }, onFocused = { onIndex(i) }, modifier = if (i == start) Modifier.focusRequester(focus) else Modifier)
        }
    } }
    // Asoman las demás apps.
    val rest = apps.drop(FAVORITES).take(6).ifEmpty { apps.take(6) }
    Row(
        Modifier.offset(y = 508.dp).height(32.dp).fillMaxWidth().padding(horizontal = SidePadding).pointerInput(Unit) {
            awaitPointerEventScope { while (true) if (awaitPointerEvent().type == PointerEventType.Release) onStep(true) }
        },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        (0 until 6).forEach { i ->
            Box(Modifier.weight(1f).wrapContentHeight(Alignment.Top, unbounded = true)) {
                rest.getOrNull(i)?.let { AppFace(it, Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp))) }
            }
        }
    }
}

/** Miniatura con su avance. También la usa el buscador. */
@Composable
fun WatchCard(item: ShelfItem, app: TvApp?, onClick: () -> Unit, onFocused: () -> Unit = {}, modifier: Modifier = Modifier) {
    val t = LocalTv.current
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.imageUri) { picture = item.imageUri?.let { Images.load(context, it, 320, 180) } }
    Column(Modifier.width(196.dp)) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9)
                .grow(focused, 1.07f)
                .focusRing(focused, 12.dp, gap = 0.dp)
                .clip(shape)
                .background(app?.color ?: t.tile)
                .semantics { contentDescription = item.title }
                .remoteClickable(onClick = onClick, onFocus = {
                    focused = it
                    if (it) onFocused()
                }),
        ) {
            val image = picture
            if (image != null) Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else if (app != null) AppFace(app)
            item.progress?.let { done ->
                Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 9.dp).fillMaxWidth().height(5.dp).background(Color(0x8C000000), RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxWidth(done).height(5.dp).background(t.accent, RoundedCornerShape(3.dp)))
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        TvText(item.title, 14.sp, weight = FontWeight.SemiBold)
        TvText(listOfNotNull(app?.label, item.minutesLeft?.let { detail(item)?.replaceFirstChar(Char::lowercase) }).joinToString(" · "), 12.5.sp, color = t.fgMuted)
    }
}

package com.jhonatan.tvos.ui.home

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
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
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.data.Zone
import com.jhonatan.tvos.ui.components.AppFace
import com.jhonatan.tvos.ui.components.Glyph
import com.jhonatan.tvos.ui.components.focusRing
import com.jhonatan.tvos.ui.components.greeting
import com.jhonatan.tvos.ui.components.grow
import com.jhonatan.tvos.ui.components.remoteClickable
import com.jhonatan.tvos.ui.deck.SidePadding
import com.jhonatan.tvos.ui.deck.StatusPill
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.TvText
import com.jhonatan.tvos.ui.theme.onPicture
import kotlinx.coroutines.delay

private const val ROTATE_MS = 10_000L

/** Lo que enseña el Inicio de una app: lo que estaba a medias en ella o, si no hay nada, lo que recomienda. */
data class Hero(val items: List<ShelfItem>, val watching: Boolean)

/**
 * Inicio a pantalla completa: la barra de favoritas y, detrás, lo de la app elegida en ella.
 * La imagen de fondo la pinta la raíz: aquí se avisa con [onArt] de cuál toca. ▼ abre la caja con las demás apps.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(
    apps: Drawer,
    move: MoveActions,
    /** La caja está abierta: se ven también las demás apps. */
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    /** App elegida en la caja; null = la primera. */
    selected: String?,
    onSelect: (String) -> Unit,
    hero: (TvApp) -> Hero,
    /** Ya se leyó lo que publican las apps: si de una no hay nada, es que no lo comparte. */
    known: Boolean,
    /** La imagen llena la pantalla (si no, el título deja sitio a la carátula). */
    wideArt: Boolean,
    loading: Boolean,
    homeEvents: Int,
    profile: Profile?,
    weather: WeatherNow?,
    /** Perfil arriba a la derecha: ▲ llega a él. */
    pill: FocusRequester,
    onMenu: () -> Unit,
    onArt: (TvApp?, ShelfItem?) -> Unit,
    onLaunch: (TvApp) -> Unit,
    onOpenProgram: (ShelfItem) -> Unit,
) {
    val bar = apps.favorites
    val moving = move.taken
    // Sitio de la elegida: 0… la barra, desde [columns] las demás. Con la caja cerrada solo hay barra.
    val wanted = moving ?: selected
    val columns = apps.columns
    val spot = apps.rest.indexOfFirst { it.packageName == wanted }.let { r -> if (r >= 0) columns + r else bar.indexOfFirst { it.packageName == wanted }.coerceAtLeast(0) }
    val hiding = moving != null && apps.hidden.any { it.packageName == moving }
    val shut = !open && moving == null
    val place = if (hiding) (if (move.zone == Zone.UNINSTALL) UNINSTALL else HIDE) else if (shut && spot >= columns) minOf(spot % columns, bar.lastIndex).coerceAtLeast(0) else spot
    val app = if (hiding) apps.hidden.first { it.packageName == moving } else if (place < columns) bar.getOrNull(place) else apps.rest.getOrNull(place - columns)
    val shown = remember(app, hero) { app?.let(hero) ?: Hero(emptyList(), false) }
    val items = shown.items
    var index by remember(app?.packageName) { mutableIntStateOf(0) }
    val at = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val item = items.getOrNull(at)
    var reading by remember { mutableStateOf(false) }
    val cells = remember { Cells() }
    val down by rememberUpdatedState(onOpen)
    LaunchedEffect(app, item) { onArt(app, item) }
    // Al pulsar Inicio (o al cargar, volver, abrir o cerrar la caja): foco en la app elegida.
    LaunchedEffect(homeEvents, bar.isNotEmpty(), open) {
        if (bar.isEmpty()) return@LaunchedEffect
        // Al abrirla, a la de debajo de la que se estaba mirando.
        val to = if (open && place < columns && apps.rest.isNotEmpty()) columns + minOf(place, apps.rest.lastIndex) else place
        withFrameNanos { }
        cells.focus(to)
    }
    // El foco va con la que se mueve.
    var wasMoving by remember { mutableStateOf(false) }
    LaunchedEffect(place, moving) {
        if (moving != null || wasMoving) cells.focus(place)
        wasMoving = moving != null
    }
    // Si la elegida ya no está (se desinstaló), la que quedó en su sitio.
    val gone = moving == null && selected != null && bar.isNotEmpty() && (bar + apps.rest).none { it.packageName == selected }
    LaunchedEffect(gone) {
        if (!gone) return@LaunchedEffect
        val to = if (open && cells.at >= columns && apps.rest.isNotEmpty()) minOf(cells.at, columns + apps.rest.lastIndex) else minOf(cells.at, bar.lastIndex)
        onSelect((if (to >= columns) apps.rest[to - columns] else bar[to]).packageName)
        withFrameNanos { }
        cells.focus(to)
    }
    BackHandler(enabled = open && moving == null) {
        cells.focus(minOf(spot % columns, bar.lastIndex))
        onOpen(false)
    }
    // Lo de la app va pasando solo mientras el título no está elegido.
    LaunchedEffect(items, at, reading) {
        if (items.size < 2 || reading) return@LaunchedEffect
        delay(ROTATE_MS)
        index = (at + 1) % items.size
    }

    // Va siempre sobre una imagen oscurecida: colores claros aunque el tema sea claro.
    CompositionLocalProvider(LocalTv provides LocalTv.current.onPicture()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(0f to Color(0xB3000000), 0.62f to Color.Transparent))
                .background(Brush.verticalGradient(0.52f to Color.Transparent, 1f to Color(0xD90B0D12)))
                .pointerInput(Unit) {
                    // Rueda del puntero: abre la caja y la cierra.
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.type == PointerEventType.Scroll && e.changes.none { it.isConsumed }) down(e.changes.first().scrollDelta.y > 0)
                        }
                    }
                },
        ) {
            // Abierta, la caja llega más arriba.
            val lines = if (open) 1 else 2
            when {
                moving != null && app != null -> Column(Modifier.padding(start = SidePadding, top = 42.dp).widthIn(max = 560.dp)) {
                    TvText(stringResource(R.string.moving_title), 14.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    TvText(app.label, 40.sp, weight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    TvText(stringResource(if (hiding && move.zone == Zone.UNINSTALL) R.string.moving_hint_uninstall else R.string.moving_hint), 16.sp, weight = FontWeight.Medium)
                }
                app == null -> Column(Modifier.padding(start = SidePadding, top = 42.dp).widthIn(max = 560.dp)) {
                    TvText(greeting(profile?.name.orEmpty()), 40.sp, weight = FontWeight.ExtraBold, maxLines = 2)
                }
                item == null -> Column(Modifier.padding(start = SidePadding, top = 42.dp).widthIn(max = 560.dp)) {
                    TvText(app.label, 14.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    TvText(stringResource(R.string.hero_open_app, app.label), 40.sp, weight = FontWeight.ExtraBold, maxLines = lines)
                    Spacer(Modifier.height(8.dp))
                    if (known) TvText(stringResource(R.string.hero_nothing), 16.sp, weight = FontWeight.Medium, maxLines = 2)
                }
                else -> Column(
                    Modifier
                        .padding(start = SidePadding, top = 42.dp)
                        .widthIn(max = if (wideArt) 560.dp else 372.dp)
                        .semantics { contentDescription = item.title }
                        .onPreviewKeyEvent { event ->
                            val n = event.nativeKeyEvent
                            val next = when (n.keyCode) {
                                NativeKeyEvent.KEYCODE_DPAD_LEFT -> at - 1
                                NativeKeyEvent.KEYCODE_DPAD_RIGHT -> at + 1
                                else -> return@onPreviewKeyEvent false
                            }
                            // En los extremos la flecha sale: ▶ llega al perfil.
                            if (next !in items.indices) return@onPreviewKeyEvent false
                            if (n.action == NativeKeyEvent.ACTION_DOWN) index = next
                            true
                        }
                        .focusProperties {
                            up = pill
                            right = pill
                            this.down = cells[place]
                        }
                        .remoteClickable(onClick = { onOpenProgram(item) }, onFocus = { reading = it }),
                ) {
                    TvText(stringResource(if (shown.watching) R.string.hero_watching_in else R.string.hero_suggested_in, app.label), 14.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    TvText(item.title, 40.sp, weight = FontWeight.ExtraBold, maxLines = lines)
                    Spacer(Modifier.height(8.dp))
                    if (reading) Row(
                        Modifier.height(40.dp).background(Color.White, RoundedCornerShape(20.dp)).padding(start = 14.dp, end = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph(R.drawable.ic_play, 18.dp, Color(0xFF111111))
                        TvText(stringResource(if (shown.watching) R.string.hero_continue else R.string.hero_open), 15.sp, weight = FontWeight.Bold, color = Color(0xFF111111))
                    } else detail(item)?.let { TvText(it, 16.sp, weight = FontWeight.Medium, maxLines = 2) }
                }
            }
            if (items.size > 1 && shut) Row(Modifier.align(Alignment.TopCenter).padding(top = 386.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items.indices.forEach {
                    Box(Modifier.width(if (it == at) 20.dp else 6.dp).height(6.dp).background(Color.White.copy(alpha = if (it == at) 1f else 0.5f), RoundedCornerShape(3.dp)))
                }
            }
            AppsBox(
                apps, open, cells, move, loading, onOpen,
                // Mientras se mueve una, los sitios cambian de app: la elegida sigue siendo ella.
                onFocused = { if (moving == null) onSelect(it.packageName) },
                onLaunch = onLaunch, onMenu = onMenu,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 28.dp, end = 28.dp, bottom = 26.dp),
            )
            StatusPill(weather, profile, Modifier.focusProperties { if (bar.isNotEmpty()) this.down = cells[place] }.focusRequester(pill), onMenu)
        }
    }
}

@Composable
private fun detail(item: ShelfItem): String? =
    item.minutesLeft?.let { stringResource(R.string.minutes_left, if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min") } ?: item.subtitle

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

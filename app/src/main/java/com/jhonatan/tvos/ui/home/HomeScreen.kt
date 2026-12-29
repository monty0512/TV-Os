package com.jhonatan.tvos.ui.home

import android.view.KeyEvent as NativeKeyEvent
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
import androidx.compose.runtime.key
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
import com.jhonatan.tvos.ui.components.AppFace
import com.jhonatan.tvos.ui.components.AppTile
import com.jhonatan.tvos.ui.components.MoveArrows
import com.jhonatan.tvos.ui.components.moveKeys
import com.jhonatan.tvos.ui.components.Glyph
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

/** Lo que enseña el Inicio de una app: lo que estaba a medias en ella o, si no hay nada, lo que recomienda. */
data class Hero(val items: List<ShelfItem>, val watching: Boolean)

/**
 * Inicio a pantalla completa: la barra de favoritas y, detrás, lo de la app elegida en ella.
 * La imagen de fondo la pinta la raíz: aquí se avisa con [onArt] de cuál toca. ▼ lleva a Continuar viendo y las demás apps.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(
    /** Las favoritas, con la que se mueve ya en su sitio nuevo. */
    bar: List<TvApp>,
    /** Cuántas caben en la barra. */
    columns: Int,
    /** App que se está moviendo; null = ninguna. */
    moving: String?,
    /** App elegida en la barra; null = la primera. */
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
    onTake: (TvApp) -> Unit,
    onStep: (Int) -> Unit,
    onDrop: () -> Unit,
    onDown: () -> Unit,
) {
    val place = bar.indexOfFirst { it.packageName == (moving ?: selected) }.coerceAtLeast(0)
    val app = bar.getOrNull(place)
    val shown = remember(app, hero) { app?.let(hero) ?: Hero(emptyList(), false) }
    val items = shown.items
    var index by remember(app?.packageName) { mutableIntStateOf(0) }
    val at = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val item = items.getOrNull(at)
    var reading by remember { mutableStateOf(false) }
    val tiles = remember(columns) { List(columns) { FocusRequester() } }
    val down by rememberUpdatedState(onDown)
    LaunchedEffect(app, item) { onArt(app, item) }
    // Al pulsar Inicio (o al cargar o volver): foco en la app elegida.
    LaunchedEffect(homeEvents, bar.isNotEmpty()) {
        if (bar.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        runCatching { tiles[place].requestFocus() }
    }
    // El foco va con la que se mueve.
    var wasMoving by remember { mutableStateOf(false) }
    LaunchedEffect(place, moving) {
        if (moving != null || wasMoving) runCatching { tiles[place].requestFocus() }
        wasMoving = moving != null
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
                    // Rueda del puntero: baja a la página siguiente.
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.type == PointerEventType.Scroll && e.changes.first().scrollDelta.y > 0) down()
                        }
                    }
                },
        ) {
            when {
                moving != null && app != null -> Column(Modifier.padding(start = SidePadding, top = 296.dp)) {
                    TvText(stringResource(R.string.moving_title, app.label), 20.sp, weight = FontWeight.Bold)
                    TvText(stringResource(R.string.moving_hint_bar), 14.sp, weight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                }
                app == null -> Column(Modifier.padding(start = SidePadding, top = 42.dp).widthIn(max = 560.dp)) {
                    TvText(greeting(profile?.name.orEmpty()), 40.sp, weight = FontWeight.ExtraBold, maxLines = 2)
                }
                item == null -> Column(Modifier.padding(start = SidePadding, top = 42.dp).widthIn(max = 560.dp)) {
                    TvText(app.label, 14.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    TvText(stringResource(R.string.hero_open_app, app.label), 40.sp, weight = FontWeight.ExtraBold, maxLines = 2)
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
                            this.down = tiles[place]
                        }
                        .remoteClickable(onClick = { onOpenProgram(item) }, onFocus = { reading = it }),
                ) {
                    TvText(stringResource(if (shown.watching) R.string.hero_watching_in else R.string.hero_suggested_in, app.label), 14.sp, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    TvText(item.title, 40.sp, weight = FontWeight.ExtraBold, maxLines = 2)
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
            if (items.size > 1 && moving == null) Row(Modifier.align(Alignment.TopCenter).padding(top = 386.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items.indices.forEach {
                    Box(Modifier.width(if (it == at) 20.dp else 6.dp).height(6.dp).background(Color.White.copy(alpha = if (it == at) 1f else 0.5f), RoundedCornerShape(3.dp)))
                }
            }
            Panel(Modifier.align(Alignment.TopCenter).padding(start = 28.dp, end = 28.dp, top = 406.dp).fillMaxWidth().height(108.dp), alpha = 0.76f) {
                Row(
                    Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 20.dp).moveKeys(moving != null, { dx, _ -> onStep(dx) }, onDrop).onPreviewKeyEvent { event ->
                        val n = event.nativeKeyEvent
                        // ▶ en la última app abre el panel: queda justo encima.
                        val go = when {
                            n.keyCode == NativeKeyEvent.KEYCODE_DPAD_DOWN -> onDown
                            n.keyCode == NativeKeyEvent.KEYCODE_DPAD_RIGHT && place == bar.lastIndex -> onMenu
                            else -> return@onPreviewKeyEvent false
                        }
                        if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) go()
                        true
                    },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    repeat(columns) { i ->
                        // Con cinco por fila, algo más pequeñas: al crecer no tocan el borde de la barra.
                        Box(Modifier.weight(1f).padding(horizontal = if (columns < 6) 8.dp else 0.dp)) {
                            // Cada sitio con su clave: al cerrar lo que haya encima, el foco vuelve al que era.
                            bar.getOrNull(i)?.let { a ->
                                key(i) {
                                    val grabbed = a.packageName == moving
                                    AppTile(
                                        a, null, onClick = { if (moving != null) onDrop() else onLaunch(a) }, onLongClick = { onTake(a) }, name = TileName.NEVER, grabbed = grabbed,
                                        onFocused = { onSelect(a.packageName) }, modifier = Modifier.focusRequester(tiles[i]),
                                    )
                                    if (grabbed) MoveArrows(vertical = false)
                                }
                            }
                        }
                    }
                }
                if (loading && bar.isEmpty()) TvText(stringResource(R.string.loading_apps), 15.sp, modifier = Modifier.align(Alignment.Center))
            }
            StatusPill(weather, profile, Modifier.focusProperties { if (bar.isNotEmpty()) this.down = tiles[place] }.focusRequester(pill), onMenu)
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

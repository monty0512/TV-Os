package com.jhonatan.tvos.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.jhonatan.tvos.data.AppRepository
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.PhotoKind
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.TvContentRepository
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.data.ProfileStore
import com.jhonatan.tvos.data.ProfilesState
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.perf.Perf
import com.jhonatan.tvos.ui.controlcenter.ControlCenter
import com.jhonatan.tvos.data.Scene
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.link.TvDeckLink
import com.jhonatan.tvos.link.TvLinkHost
import com.jhonatan.tvos.system.Inputs
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.apps.AppsScreen
import com.jhonatan.tvos.ui.apps.SearchScreen
import com.jhonatan.tvos.ui.deck.Art
import com.jhonatan.tvos.ui.deck.Backdrop
import com.jhonatan.tvos.ui.deck.DeckFrame
import com.jhonatan.tvos.ui.deck.Section
import com.jhonatan.tvos.ui.deck.StatusPill
import com.jhonatan.tvos.ui.deck.ThemeBackdrop
import com.jhonatan.tvos.ui.home.Hero
import com.jhonatan.tvos.ui.home.HomeScreen
import com.jhonatan.tvos.ui.scenes.ScenesScreen
import com.jhonatan.tvos.ui.link.LinkPhoneScreen
import com.jhonatan.tvos.ui.settings.AppActions
import com.jhonatan.tvos.ui.settings.PhoneRow
import com.jhonatan.tvos.ui.settings.SettingsActions
import com.jhonatan.tvos.ui.settings.SettingsScreen
import com.jhonatan.tvos.ui.theme.LocalReducedEffects
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.tvColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

private enum class Screen { FIRST, HOME, APPS, SCENES, SEARCH, APPEARANCE, LINK_PHONE }

private const val LOG_TAG = "TvOs"
private const val MAX_ROW_ITEMS = 10
private const val MAX_HERO_ITEMS = 6
private val NoArt = Art(null, Color(0xFF39415A))

@Composable
fun TvOsRoot(
    homeEvents: Int,
    controlCenterEvents: Int,
    controlCenterToggles: Int,
    foreground: Boolean,
    trimEvents: Int,
    /** Sección que pide el móvil ("apps", "escenas") y el número de petición. */
    sectionRequest: Pair<Int, String>? = null,
) {
    val context = LocalContext.current
    val store = remember { ProfileStore(context.applicationContext) }
    val repo = remember { AppRepository(context.applicationContext) }
    val content = remember { TvContentRepository(context.applicationContext) }
    val reduced = remember { Perf.reducedEffects(context) }
    val scope = rememberCoroutineScope()

    val stateOrNull by store.state.collectAsState(initial = null)
    var allApps by remember { mutableStateOf<List<TvApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
    var controlCenterOpen by rememberSaveable { mutableStateOf(false) }
    /** App que se lleva a Ajustes para moverla. */
    var grab by rememberSaveable { mutableStateOf<String?>(null) }
    /** App elegida en la barra del Inicio. */
    var homeApp by rememberSaveable { mutableStateOf<String?>(null) }
    var contentRead by remember { mutableStateOf(false) }
    var hour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var shelfContent by remember { mutableStateOf<Map<String, List<ShelfItem>>>(emptyMap()) }
    var watchNext by remember { mutableStateOf<List<ShelfItem>>(emptyList()) }
    var weather by remember { mutableStateOf<WeatherNow?>(null) }
    var weatherKey by remember { mutableIntStateOf(0) }
    var artItem by remember { mutableStateOf<ShelfItem?>(null) }
    var artApp by remember { mutableStateOf<String?>(null) }
    var art by remember { mutableStateOf(NoArt) }
    var artKey by remember { mutableIntStateOf(0) }
    var inputs by remember { mutableStateOf<List<TvInput>>(emptyList()) }
    val phones by TvDeckLink.phones.collectAsState()
    val themePhotos by TvLinkHost.photos.collectAsState()
    var themePhoto by remember { mutableStateOf<ImageBitmap?>(null) }
    var profileBackground by remember { mutableStateOf<ImageBitmap?>(null) }

    // Recarga la lista cuando se instala, actualiza o desinstala una app.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                reloadKey++
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    val isForeground by rememberUpdatedState(foreground)
    LaunchedEffect(reloadKey) {
        val loaded = repo.loadApps()
        allApps = if (isForeground || !reduced) loaded else loaded.withoutIcons()
        loading = false
    }
    // Equipo low-RAM: las imágenes se sueltan solo cuando Android pide memoria con TV-Os en
    // segundo plano (no en cada cambio de app: recargarlos al volver retrasaba abrir la siguiente).
    // Se recargan al volver al Inicio; mientras tanto se ve el color de cada app.
    LaunchedEffect(trimEvents) {
        if (trimEvents > 0) Images.clear()
        if (trimEvents > 0 && reduced && !isForeground) {
            allApps = allApps.withoutIcons()
            art = art.copy(image = null, soft = null)
            profileBackground = null
            themePhoto = null
        }
    }
    // Contenido de las apps (Top Shelf y "Continuar viendo"): se relee cada vez que se vuelve al Inicio.
    LaunchedEffect(foreground, reloadKey) {
        if (!foreground) return@LaunchedEffect
        shelfContent = content.previewByPackage()
        watchNext = content.watchNext()
        contentRead = content.hasPermission()
        inputs = Inputs.list(context)
    }
    // Clima: cada 30 minutos mientras TV-Os está en pantalla, y al cambiar la ciudad.
    LaunchedEffect(foreground, weatherKey) {
        while (foreground) {
            Weather.fetch(context)?.let { weather = it }
            delay(30 * 60_000L)
        }
    }
    LaunchedEffect(foreground) {
        if (foreground && allApps.any { it.banner == null }) {
            reloadKey++
            artKey++
        }
    }
    // Hora para el tema automático.
    LaunchedEffect(Unit) {
        while (true) {
            delay(5 * 60_000L)
            hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        }
    }

    val state = stateOrNull
    if (state == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0F1115)))
        return
    }

    // Primera pantalla al arrancar.
    LaunchedEffect(Unit) {
        if (screen == null) screen = initialScreen(state)
    }
    // Botón Inicio del mando: vuelve al Inicio (salvo en el primer arranque).
    LaunchedEffect(homeEvents) {
        if (homeEvents > 0 && state.onboarded) {
            controlCenterOpen = false
            homeApp = null
            screen = Screen.HOME
        }
    }
    LaunchedEffect(sectionRequest) {
        if (sectionRequest != null && state.onboarded) {
            controlCenterOpen = false
            screen = if (sectionRequest.second == "escenas") Screen.SCENES else Screen.APPS
        }
    }
    // Pulsación larga de Inicio (si la TV la envía como ALL_APPS): Centro de control.
    LaunchedEffect(controlCenterEvents) {
        if (controlCenterEvents > 0 && state.onboarded) controlCenterOpen = true
    }
    // ≡ con TV-Os ya en pantalla: abre o cierra.
    LaunchedEffect(controlCenterToggles) {
        if (controlCenterToggles > 0 && state.onboarded) controlCenterOpen = !controlCenterOpen
    }

    // Si se vincula desde otra pantalla o el móvil manda abrir algo, la primera vez ya terminó.
    LaunchedEffect(state.onboarded) { if (state.onboarded && screen == Screen.FIRST) screen = Screen.HOME }
    var near by remember { mutableStateOf(false) }
    LaunchedEffect(controlCenterOpen, phones, state.activeId) {
        while (controlCenterOpen) {
            near = phones.any { it.profileId == state.active?.id && TvDeckLink.isNear(it.id) }
            delay(3_000)
        }
    }
    val current = screen ?: initialScreen(state)
    val settings = state.active?.settings ?: UserSettings()
    val orderIndex = remember(settings.order) { settings.order.withIndex().associate { it.value to it.index } }
    val visible = remember(allApps, settings.order, settings.hidden) {
        allApps
            .filter { it.packageName !in settings.hidden }
            .sortedBy { orderIndex[it.packageName] ?: Int.MAX_VALUE } // estable: el resto queda alfabético
    }
    val hiddenApps = remember(allApps, settings.hidden) { allApps.filter { it.packageName in settings.hidden } }
    val watching = remember(watchNext, settings.hidden) {
        watchNext.filter { it.packageName !in settings.hidden }.distinctBy { it.packageName to it.title }
    }
    // Inicio: lo que quedó a medias en la app elegida; si no hay nada, lo que ella recomienda.
    val hero = remember(watching, shelfContent) {
        { app: TvApp ->
            val pending = watching.filter { it.packageName == app.packageName }.take(MAX_HERO_ITEMS)
            if (pending.isNotEmpty()) Hero(pending, watching = true) else Hero(shelfContent[app.packageName].orEmpty().take(MAX_HERO_ITEMS), watching = false)
        }
    }
    // Las favoritas se eligen en el móvil. Sin ninguno vinculado, aquí se ordenan todas.
    val favoritesOnPhone = state.active?.let { p -> p.favoritesAt > 0 && phones.any { it.profileId == p.id } } == true
    val fixed = if (favoritesOnPhone) state.active?.favoriteApps.orEmpty() else emptyList()

    // Lo que eligió la persona en su móvil. Mientras no llegue, el fondo que ya tenía en la TV.
    val look = state.active?.look
    val theme = look?.at(hour)
    fun update(transform: (UserSettings) -> UserSettings) {
        scope.launch { store.updateActive(transform) }
    }

    LaunchedEffect(theme?.photo, theme?.blur, themePhotos, artKey) {
        val file = theme?.photo?.let { Backgrounds.themePhoto(context, it) }
        themePhoto = if (file != null && file.exists()) Images.load(context, "file://${file.absolutePath}", 1280, 720, theme.blur) else null
    }
    // Fondo que ya tenía el perfil en versiones anteriores.
    val backgroundUri = state.active?.takeIf { it.look == null }?.let { Backgrounds.uri(context, PhotoKind.BACKGROUND, it) }
    LaunchedEffect(backgroundUri, artKey) {
        profileBackground = backgroundUri?.let { Images.load(context, it, 1280, 720) }
    }

    // Imagen de lo que se está mirando. Se espera a que el foco pare: decodificar cada una al pasar frena el movimiento.
    val tint = allApps.firstOrNull { it.packageName == artApp }?.color ?: visible.firstOrNull()?.color ?: NoArt.tint
    LaunchedEffect(artItem, tint, artKey) {
        val uri = artItem?.imageUri
        if (uri != null && art.image != null) delay(250)
        val next = Art(uri?.let { Images.load(context, it, 1280, 720) }, tint)
        art = if (next.image == null || next.wide) next else next.copy(soft = Images.soft(next.image))
    }

    val section = when (current) {
        Screen.HOME, Screen.APPS -> Section.HOME
        Screen.SCENES -> Section.SCENES
        Screen.SEARCH -> Section.SEARCH
        Screen.APPEARANCE -> Section.SETTINGS
        else -> null
    }
    val canOpenControlCenter = section != null

    fun launchApp(app: TvApp) {
        Log.i(LOG_TAG, "launch ${app.packageName}")
        repo.launchIntent(app.packageName)?.let { runCatching { context.startActivity(it) } }
    }

    fun openProgram(item: ShelfItem) {
        Log.i(LOG_TAG, "open program ${item.packageName} '${item.title}'")
        val intent = TvContentRepository.openIntent(item) ?: repo.launchIntent(item.packageName)
        intent?.let { runCatching { context.startActivity(it) } }
    }

    /** Mantener OK en una app: Ajustes, con ella lista para moverla. */
    fun edit(app: TvApp) {
        grab = app.packageName
        screen = Screen.APPEARANCE
    }

    /** Pone una escena (o la quita con null). La imagen la cambia el servicio de accesibilidad al ver el ajuste. */
    fun applyScene(id: SceneId?, scene: Scene?) {
        update { s -> s.copy(activeScene = id, scenes = if (id != null && scene != null) s.scenes + (id to scene) else s.scenes) }
        val volume = id?.let { scene ?: settings.scene(it) }?.volume ?: -1
        if (volume >= 0) Volume.setPercent(context, volume)
    }

    BackHandler(enabled = current == Screen.HOME || current == Screen.FIRST) { /* Un launcher no se cierra con Atrás. */ }
    BackHandler(enabled = current == Screen.APPEARANCE || current == Screen.APPS || current == Screen.SCENES || current == Screen.SEARCH) { screen = Screen.HOME }
    BackHandler(enabled = current == Screen.LINK_PHONE) { screen = Screen.APPEARANCE }

    CompositionLocalProvider(
        LocalTv provides tvColors(settings, hour, theme),
        LocalReducedEffects provides reduced,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    // Botón ≡ del mando: abre o cierra el Centro de control.
                    val n = event.nativeKeyEvent
                    // Diagnóstico: qué teclas del mando llegan a TV-Os (tools/adb-kit/logs.*).
                    if (n.action == NativeKeyEvent.ACTION_DOWN && n.repeatCount == 0) {
                        Log.d(LOG_TAG, "key ${NativeKeyEvent.keyCodeToString(n.keyCode)} (${n.keyCode})")
                    }
                    val isMenuKey = n.keyCode == NativeKeyEvent.KEYCODE_MENU || n.keyCode == NativeKeyEvent.KEYCODE_SETTINGS
                    if (!isMenuKey || !canOpenControlCenter) return@onPreviewKeyEvent false
                    if (n.action == NativeKeyEvent.ACTION_UP) controlCenterOpen = !controlCenterOpen
                    true
                },
        ) {
            // Fondo: en el Inicio, lo de la app elegida (o su color); en lo demás, el del tema del móvil.
            Box(Modifier.fillMaxSize()) {
                if (theme != null && current != Screen.HOME) ThemeBackdrop(theme, themePhoto)
                else {
                    val photo = profileBackground?.takeIf { current != Screen.HOME }?.let { Art(it, tint) }
                    val behind = photo ?: art
                    if (reduced) Backdrop(behind) else Crossfade(behind, animationSpec = tween(350), label = "fondo") { Backdrop(it) }
                    val scrim = when (current) {
                        Screen.HOME -> 0f
                        Screen.SCENES -> 0.63f
                        Screen.APPS -> 0.85f
                        else -> 0.8f
                    }
                    val bg = LocalTv.current.bg
                    if (scrim > 0f) Box(Modifier.fillMaxSize().background(bg.copy(alpha = scrim)))
                }
            }
            when (current) {
                // Vinculado o "Usar sin celular": en ambos casos se sigue al Inicio.
                Screen.FIRST -> LinkPhoneScreen(first = true) {
                    scope.launch {
                        store.completeOnboarding()
                        screen = Screen.HOME
                    }
                }

                Screen.HOME, Screen.APPS, Screen.SCENES, Screen.SEARCH, Screen.APPEARANCE -> DeckFrame(covered = controlCenterOpen) { pill ->
                    when (current) {
                        Screen.APPS -> AppsScreen(
                            apps = visible,
                            watching = watching.take(MAX_ROW_ITEMS),
                            inputs = inputs,
                            density = settings.density,
                            onLaunch = ::launchApp,
                            onOpenProgram = ::openProgram,
                            onOpenInput = { Inputs.open(context, it) },
                            onEdit = ::edit,
                            onUp = { screen = Screen.HOME },
                        )

                        Screen.SEARCH -> SearchScreen(visible, watching.take(MAX_ROW_ITEMS), pill, ::launchApp, ::openProgram)

                        Screen.SCENES -> ScenesScreen(settings, hour, onScene = { applyScene(it, null) }, onAdjust = ::applyScene)

                        Screen.APPEARANCE -> SettingsScreen(
                            settings = settings,
                            apps = visible.filter { it.packageName !in fixed },
                            hidden = hiddenApps,
                            favoritesOnPhone = favoritesOnPhone,
                            grab = grab,
                            weather = weather,
                            phones = phones.sortedByDescending { it.usedAt }.map { p ->
                                val mine = state.profiles.firstOrNull { it.id == p.profileId }
                                PhoneRow(p.id, p.name, mine, mine != null && mine.id == state.active?.id)
                            },
                            onChange = ::update,
                            appActions = AppActions(
                                onMove = { pkg, delta ->
                                    // La app se saca de su sitio y se inserta en el destino; las del móvil van siempre delante.
                                    val list = visible.map { it.packageName }.filter { it !in fixed }.toMutableList()
                                    val from = list.indexOf(pkg)
                                    val to = from + delta
                                    if (from >= 0 && to in list.indices) {
                                        list.removeAt(from)
                                        list.add(to, pkg)
                                        update { it.copy(order = fixed + list) }
                                    }
                                },
                                onHide = { pkg -> update { it.copy(hidden = it.hidden + pkg, order = it.order - pkg) } },
                                onRestore = { pkg -> update { it.copy(hidden = it.hidden - pkg) } },
                            ),
                            actions = SettingsActions(
                                onLinkPhone = {
                                    grab = null
                                    screen = Screen.LINK_PHONE
                                },
                                onForgetPhone = { TvDeckLink.forget(context, it) },
                                onWeatherChanged = { weatherKey++ },
                            ),
                        )

                        else -> HomeScreen(
                            apps = visible,
                            columns = settings.density.columns,
                            selected = homeApp,
                            onSelect = { homeApp = it },
                            hero = hero,
                            known = contentRead,
                            wideArt = art.image == null || art.wide,
                            loading = loading,
                            homeEvents = homeEvents,
                            profile = state.active,
                            weather = weather,
                            pill = pill,
                            onMenu = { controlCenterOpen = true },
                            onArt = { app, item ->
                                artApp = app?.packageName
                                artItem = item
                            },
                            onLaunch = ::launchApp,
                            onOpenProgram = ::openProgram,
                            onEdit = ::edit,
                            onDown = { if (watching.isNotEmpty() || inputs.isNotEmpty() || visible.size > settings.density.columns) screen = Screen.APPS },
                        )
                    }
                    if (current != Screen.HOME && current != Screen.APPS) StatusPill(weather, state.active, Modifier.focusRequester(pill)) { controlCenterOpen = true }
                }

                Screen.LINK_PHONE -> LinkPhoneScreen(first = false, onBack = { screen = Screen.APPEARANCE })
            }

            // Después del contenido y antes del panel: lo que está encima se cierra primero.
            BackHandler(enabled = controlCenterOpen) { controlCenterOpen = false }
            if (controlCenterOpen) {
                ControlCenter(
                    profile = state.active,
                    near = near,
                    section = section ?: Section.HOME,
                    onSection = {
                        controlCenterOpen = false
                        grab = null
                        screen = when (it) {
                            Section.HOME -> Screen.HOME
                            Section.SEARCH -> Screen.SEARCH
                            Section.SCENES -> Screen.SCENES
                            Section.SETTINGS -> Screen.APPEARANCE
                        }
                    },
                    onClose = { controlCenterOpen = false },
                )
            }

            UsingNotice(state.active)
        }
    }
}

private fun initialScreen(s: ProfilesState): Screen = when {
    !s.onboarded || s.profiles.isEmpty() -> Screen.FIRST
    else -> Screen.HOME
}

private fun List<TvApp>.withoutIcons() = map { it.copy(banner = null) }

package com.jhonatan.tvos.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.focus.FocusRequester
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
import com.jhonatan.tvos.ui.controlcenter.PanelActions
import com.jhonatan.tvos.ui.controlcenter.PanelInfo
import com.jhonatan.tvos.MainActivity
import com.jhonatan.tvos.data.Scene
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.system.Inputs
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.apps.AppsScreen
import com.jhonatan.tvos.ui.apps.SearchScreen
import com.jhonatan.tvos.ui.deck.Art
import com.jhonatan.tvos.ui.deck.Motion
import com.jhonatan.tvos.ui.deck.MovingBackdrop
import com.jhonatan.tvos.ui.deck.DeckFrame
import com.jhonatan.tvos.ui.deck.Section
import com.jhonatan.tvos.ui.deck.StatusPill
import com.jhonatan.tvos.ui.deck.ThemeBackdrop
import com.jhonatan.tvos.ui.home.Hero
import com.jhonatan.tvos.ui.home.HomeScreen
import com.jhonatan.tvos.ui.scenes.ScenesScreen
import com.jhonatan.tvos.ui.settings.SettingsActions
import com.jhonatan.tvos.ui.settings.SettingsScreen
import com.jhonatan.tvos.ui.theme.LocalReducedEffects
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.tvColors
import com.jhonatan.tvos.R
import com.jhonatan.tvos.data.DefaultTheme
import com.jhonatan.tvos.data.Moving
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.Theme
import com.jhonatan.tvos.data.ThemeColors
import com.jhonatan.tvos.data.ThemeKind
import com.jhonatan.tvos.data.ThemePick
import com.jhonatan.tvos.data.colorsAt
import com.jhonatan.tvos.data.layout
import com.jhonatan.tvos.data.themeAt
import com.jhonatan.tvos.data.with
import com.jhonatan.tvos.data.without
import com.jhonatan.tvos.ui.apps.Drawer
import com.jhonatan.tvos.ui.apps.MoveActions
import com.jhonatan.tvos.ui.components.Modal
import com.jhonatan.tvos.ui.people.PersonActions
import com.jhonatan.tvos.ui.people.PersonDialog
import com.jhonatan.tvos.ui.themes.ThemeActions
import com.jhonatan.tvos.ui.themes.ThemeEditor
import com.jhonatan.tvos.ui.themes.ThemesScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

private enum class Screen { FIRST, HOME, APPS, SCENES, SEARCH, THEMES, SETTINGS }

private const val LOG_TAG = "TvOs"
private const val MAX_ROW_ITEMS = 10
private const val MAX_HERO_ITEMS = 6
private const val PANEL_APPS = 7
private val NoArt = Art(null, Color(0xFF39415A))

@Composable
fun TvOsRoot(
    homeEvents: Int,
    controlCenterEvents: Int,
    controlCenterToggles: Int,
    foreground: Boolean,
    trimEvents: Int,
    /** Adónde ir desde el panel encima de otra app (ver [MainActivity.goIntent]). */
    go: Pair<Int, String> = 0 to "",
) {
    val context = LocalContext.current
    val store = remember { ProfileStore(context.applicationContext) }
    val repo = remember { AppRepository(context.applicationContext) }
    val content = remember { TvContentRepository(context.applicationContext) }
    val motion = remember { Motion() }
    val reduced = remember { Perf.reducedEffects(context) }
    val scope = rememberCoroutineScope()

    val stateOrNull by store.state.collectAsState(initial = null)
    var allApps by remember { mutableStateOf<List<TvApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
    var controlCenterOpen by rememberSaveable { mutableStateOf(false) }
    /** App tomada con OK, que se lleva con las flechas. */
    var moving by remember { mutableStateOf<Moving?>(null) }
    /** Se entra a las apps por las ocultas, desde Ajustes. */
    var atHidden by remember { mutableStateOf(false) }
    /** Persona nueva, todavía sin guardar, o la que se está editando. */
    var draft by remember { mutableStateOf<Profile?>(null) }
    var editId by remember { mutableStateOf<String?>(null) }
    /** Desde la ventana de esa persona se está eligiendo su tema. */
    var gallery by remember { mutableStateOf(false) }
    /** Tema que se está haciendo o cambiando. */
    var editing by remember { mutableStateOf<Theme?>(null) }
    /** El señalado en la galería. */
    var preview by remember { mutableStateOf<Theme?>(null) }
    /** Con dos temas, cuál se está eligiendo. */
    var night by remember { mutableStateOf(false) }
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
    /** false desde que Android pide memoria hasta volver: las fotos de fondo se sueltan. */
    var photosAlive by remember { mutableStateOf(true) }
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
            photosAlive = false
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
        if (foreground) photosAlive = true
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
    fun closeAll() {
        controlCenterOpen = false
        moving = null
        editing = null
        gallery = false
        editId = null
        draft = null
    }
    // Botón Inicio del mando: vuelve al Inicio (salvo en el primer arranque).
    LaunchedEffect(homeEvents) {
        if (homeEvents > 0 && state.onboarded) {
            closeAll()
            homeApp = null
            screen = Screen.HOME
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

    // Las fotos de temas que ya no existen se borran al arrancar, cuando no se está haciendo ninguno.
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Backgrounds.keepThemePhotos(context, state.themePhotos) } }
    val current = screen ?: initialScreen(state)
    val settings = state.active?.settings ?: UserSettings()
    val byName = remember(allApps) { allApps.associateBy { it.packageName } }
    val saved = remember(allApps, settings.order, settings.hidden, settings.favorites, settings.density) { settings.layout(allApps.map { it.packageName }) }
    val drawer = remember(byName, saved, moving) {
        val l = moving?.layout ?: saved
        fun of(list: List<String>) = list.mapNotNull(byName::get)
        Drawer(of(l.favorites), of(l.rest), of(l.hidden), settings.density.columns)
    }
    val visible = drawer.favorites + drawer.rest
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
    val overlay = draft != null || editId != null || editing != null
    val shownTheme = preview?.takeIf { !overlay }?.colors() ?: state.active?.colorsAt(hour)
    val theme = remember(shownTheme) { shownTheme }
    val themePhoto = rememberThemePhoto(theme, photosAlive)
    fun update(transform: (UserSettings) -> UserSettings) {
        scope.launch { store.updateActive(transform) }
    }

    /** La persona de la ventana abierta; sin ventana, la que usa la TV. */
    val person = draft ?: state.profiles.firstOrNull { it.id == editId }
    fun changePerson(transform: (Profile) -> Profile) {
        val new = draft
        val id = editId ?: state.active?.id ?: return
        if (new != null) draft = transform(new) else scope.launch { store.change(id, transform) }
    }

    fun newPerson() {
        controlCenterOpen = false
        draft = Profile(UUID.randomUUID().toString(), "", 0, UserSettings(pick = ThemePick()))
    }

    fun editPerson(p: Profile) {
        controlCenterOpen = false
        editId = p.id
    }

    fun drop() {
        val layout = moving?.layout ?: return
        // El sitio nuevo se ve ya; la app se suelta cuando quedó guardado.
        scope.launch {
            store.updateActive { it.with(layout) }
            moving = null
        }
    }

    fun take(app: TvApp) {
        moving = Moving.take(app.packageName, saved, settings.density.columns)
    }

    fun themeActions(forPerson: Boolean) = ThemeActions(
        onPreview = { preview = it },
        onPick = { theme ->
            changePerson { p ->
                val pick = p.settings.pick ?: ThemePick()
                p.copy(settings = p.settings.copy(pick = if (forPerson) pick.copy(auto = false, one = theme.id) else pick.with(theme.id, night)))
            }
            if (forPerson) gallery = false
        },
        onEdit = { editing = if (it.label == 0) it else it.own(context.getString(R.string.themes_copy, context.getString(it.label)).take(20)) },
        onCreate = { editing = Theme("", kind = ThemeKind.GRADIENT, accent = 0xFFFFC56B.toInt(), glass = 36, corners = 20).own("") },
        onSurprise = { editing = Theme.surprise().own("") },
        onAuto = { auto -> changePerson { p -> (p.settings.pick ?: ThemePick()).let { p.copy(settings = p.settings.copy(pick = if (auto == it.auto) it else if (auto) it.copy(auto = true, night = it.one) else it.copy(auto = false, one = it.at(hour)))) } } },
        onNight = { night = it },
    )

    // Fondo que ya tenía el perfil en versiones anteriores.
    val backgroundUri = state.active?.takeIf { it.look == null && it.settings.pick == null }?.let { Backgrounds.uri(context, PhotoKind.BACKGROUND, it) }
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
        Screen.THEMES -> Section.THEMES
        Screen.SETTINGS -> Section.SETTINGS
        else -> null
    }
    val canOpenControlCenter = section != null && !overlay && moving == null

    fun launchApp(app: TvApp) {
        Log.i(LOG_TAG, "launch ${app.packageName}")
        repo.launchIntent(app.packageName)?.let { runCatching { context.startActivity(it) } }
    }

    fun openProgram(item: ShelfItem) {
        Log.i(LOG_TAG, "open program ${item.packageName} '${item.title}'")
        val intent = TvContentRepository.openIntent(item) ?: repo.launchIntent(item.packageName)
        intent?.let { runCatching { context.startActivity(it) } }
    }

    /** Pone una escena (o la quita con null). La imagen la cambia el servicio de accesibilidad al ver el ajuste. */
    fun applyScene(id: SceneId?, scene: Scene?) {
        update { s -> s.copy(activeScene = id, scenes = if (id != null && scene != null) s.scenes + (id to scene) else s.scenes) }
        val volume = id?.let { scene ?: settings.scene(it) }?.volume ?: -1
        if (volume >= 0) Volume.setPercent(context, volume)
    }

    fun openSection(s: Section) {
        controlCenterOpen = false
        screen = when (s) {
            Section.HOME -> Screen.HOME
            Section.SEARCH -> Screen.SEARCH
            Section.SCENES -> Screen.SCENES
            Section.THEMES -> Screen.THEMES
            Section.SETTINGS -> Screen.SETTINGS
        }
    }

    fun openAllApps() {
        controlCenterOpen = false
        atHidden = false
        screen = Screen.APPS
    }

    /** Se pone, para ver el efecto al ajustarla. */
    fun adjustScene(id: SceneId) {
        applyScene(id, null)
        openSection(Section.SCENES)
    }

    LaunchedEffect(go) {
        val where = go.second
        if (where.isEmpty() || !state.onboarded) return@LaunchedEffect
        closeAll()
        val scene = SceneId.entries.firstOrNull { where == MainActivity.GO_SCENE + it.name }
        val section = Section.entries.firstOrNull { it.name == where }
        when {
            section != null -> openSection(section)
            scene != null -> adjustScene(scene)
            where == MainActivity.GO_APPS -> openAllApps()
            where == MainActivity.GO_PERSON -> newPerson()
            where.startsWith(MainActivity.GO_PERSON) -> state.profiles.firstOrNull { MainActivity.GO_PERSON + it.id == where }?.let(::editPerson)
        }
    }

    BackHandler(enabled = current == Screen.HOME || current == Screen.FIRST) { /* Un launcher no se cierra con Atrás. */ }
    BackHandler(enabled = current == Screen.THEMES || current == Screen.SETTINGS || current == Screen.APPS || current == Screen.SCENES || current == Screen.SEARCH) { screen = Screen.HOME }
    // Con una app tomada, Atrás la deja donde estaba.
    BackHandler(enabled = moving != null) { moving = null }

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
            // Fondo: en el Inicio, lo de la app elegida (o su color); en lo demás, el del tema.
            Box(Modifier.fillMaxSize()) {
                if (theme != null && current != Screen.HOME) ThemeBackdrop(theme, themePhoto)
                else {
                    val photo = profileBackground?.takeIf { current != Screen.HOME }?.let { Art(it, tint) }
                    val behind = photo ?: art
                    MovingBackdrop(behind, run = current == Screen.HOME && !controlCenterOpen && !overlay && moving == null, motion)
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
                Screen.FIRST -> Unit // Solo la ventana de la primera persona, más abajo.

                else -> DeckFrame(covered = controlCenterOpen || overlay) { pill ->
                    when (current) {
                        Screen.APPS -> AppsScreen(
                            apps = drawer,
                            watching = watching.take(MAX_ROW_ITEMS),
                            inputs = inputs,
                            move = MoveActions(moving?.app, ::take, { dx, dy -> moving = moving?.step(dx, dy) }, ::drop),
                            atHidden = atHidden,
                            onLaunch = ::launchApp,
                            onOpenProgram = ::openProgram,
                            onOpenInput = { Inputs.open(context, it) },
                            onUp = { screen = Screen.HOME },
                        )

                        Screen.SEARCH -> SearchScreen(visible, watching.take(MAX_ROW_ITEMS), pill, ::launchApp, ::openProgram)

                        Screen.SCENES -> ScenesScreen(settings, hour, onScene = { applyScene(it, null) }, onAdjust = ::applyScene)

                        Screen.THEMES -> ThemesScreen(null, settings.ownThemes, settings.pick, night, themeActions(false))

                        Screen.SETTINGS -> SettingsScreen(
                            settings, drawer.hidden.size, state.profiles, state.active, hour, weather, ::update,
                            SettingsActions(
                                onHidden = {
                                    atHidden = true
                                    screen = Screen.APPS
                                },
                                onEditPerson = ::editPerson,
                                onNewPerson = ::newPerson,
                                onThemes = { screen = Screen.THEMES },
                                onWeatherChanged = { weatherKey++ },
                            ),
                        )

                        else -> HomeScreen(
                            bar = drawer.favorites,
                            columns = settings.density.columns,
                            moving = moving?.app,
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
                            onTake = ::take,
                            onStep = { moving = moving?.step(it, 0) },
                            onDrop = ::drop,
                            onDown = {
                                atHidden = false
                                screen = Screen.APPS
                            },
                        )
                    }
                    if (current != Screen.HOME && current != Screen.APPS) StatusPill(weather, state.active, Modifier.focusRequester(pill)) { controlCenterOpen = true }
                }
            }

            // Después del contenido y antes del panel: lo que está encima se cierra primero.
            if (controlCenterOpen) {
                ControlCenter(
                    PanelInfo(state.profiles, state.active, drawer.favorites.take(PANEL_APPS), inputs, section ?: Section.HOME),
                    PanelActions(
                        onPerson = { scope.launch { store.setActive(it.id) } },
                        onEditPerson = ::editPerson,
                        onNewPerson = ::newPerson,
                        onScene = { applyScene(it, null) },
                        onAdjustScene = ::adjustScene,
                        onSection = ::openSection,
                        onApp = {
                            controlCenterOpen = false
                            launchApp(it)
                        },
                        onAllApps = ::openAllApps,
                        onInput = {
                            controlCenterOpen = false
                            Inputs.open(context, it)
                        },
                        onClose = { controlCenterOpen = false },
                    ),
                )
            }

            // Primera vez, persona nueva o editar una: la misma ventana.
            LaunchedEffect(current) { if (current == Screen.FIRST && draft == null) newPerson() }
            person?.let { who ->
                val first = current == Screen.FIRST
                fun leave() {
                    draft = null
                    editId = null
                }
                PersonDialog(
                    who, isNew = draft != null, first = first, hour = hour, covered = gallery || editing != null,
                    actions = PersonActions(
                        onName = { name -> changePerson { it.copy(name = name) } },
                        onPhoto = { bytes ->
                            Backgrounds.save(context, PhotoKind.AVATAR, who.id, bytes).also { ok -> if (ok) scope.launch { changePerson { it.copy(avatarVersion = System.currentTimeMillis()) } } }
                        },
                        onNoPhoto = {
                            Backgrounds.delete(context, PhotoKind.AVATAR, who.id)
                            changePerson { it.copy(avatarVersion = 0) }
                        },
                        onTheme = { gallery = true },
                        onDone = {
                            val new = draft
                            if (new == null) leave() else scope.launch {
                                store.add(new.copy(name = new.name.trim()))
                                screen = Screen.HOME
                                leave()
                            }
                        },
                        onClose = {
                            if (draft != null) Backgrounds.delete(context, PhotoKind.AVATAR, who.id)
                            if (!first) leave() else scope.launch {
                                store.completeOnboarding()
                                screen = Screen.HOME
                                leave()
                            }
                        },
                        onRemove = if (draft != null || state.profiles.size < 2) null else {
                            {
                                scope.launch {
                                    store.remove(who.id)
                                    PhotoKind.entries.forEach { Backgrounds.delete(context, it, who.id) }
                                    leave()
                                }
                            }
                        },
                    ),
                )
                if (gallery) {
                    val colors = (preview ?: who.settings.themeAt(hour) ?: DefaultTheme).let { th -> remember(th) { th.colors() } }
                    val photo = rememberThemePhoto(colors, photosAlive)
                    val anchor = remember { FocusRequester() }
                    CompositionLocalProvider(LocalTv provides tvColors(settings, hour, colors)) {
                        Modal(anchor, { gallery = false }, covered = editing != null) {
                            ThemeBackdrop(colors, photo)
                            ThemesScreen(who, who.settings.ownThemes, who.settings.pick, night, themeActions(true), anchor)
                        }
                    }
                }
            }
            editing?.let { start ->
                val whose = person ?: state.active
                ThemeEditor(
                    start, whose, drawer.favorites,
                    onSave = { theme ->
                        changePerson { p ->
                            val own = p.settings.ownThemes.let { l -> if (l.any { it.id == theme.id }) l.map { if (it.id == theme.id) theme else it } else l + theme }
                            val pick = p.settings.pick ?: ThemePick()
                            p.copy(settings = p.settings.copy(ownThemes = own, pick = if (gallery) pick.copy(auto = false, one = theme.id) else pick.with(theme.id, night)))
                        }
                        editing = null
                        gallery = false
                    },
                    onClose = { editing = null },
                    onRemove = if (whose?.settings?.ownThemes.orEmpty().none { it.id == start.id }) null else {
                        {
                            changePerson { p -> p.copy(settings = p.settings.without(start.id)) }
                            editing = null
                        }
                    },
                )
            }
        }
    }
}

private fun initialScreen(s: ProfilesState): Screen = when {
    !s.onboarded || s.profiles.isEmpty() -> Screen.FIRST
    else -> Screen.HOME
}

/** La foto de un tema, ya desenfocada; null si no tiene o mientras se carga. */
@Composable
private fun rememberThemePhoto(theme: ThemeColors?, alive: Boolean): ImageBitmap? {
    val context = LocalContext.current
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(theme?.photo, theme?.blur, alive) {
        val file = theme?.photo?.takeIf { alive }?.let { Backgrounds.themePhoto(context, it) }
        photo = if (file != null && file.exists()) Images.load(context, "file://${file.absolutePath}", 1280, 720, theme.blur) else null
    }
    return photo
}

private fun List<TvApp>.withoutIcons() = map { it.copy(banner = null) }

package com.jhonatan.tvos.ui

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.ThemeColors
import com.jhonatan.tvos.data.Profile
import com.jhonatan.tvos.data.Scene
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.ThemeMode
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.system.TvInput
import com.jhonatan.tvos.ui.apps.HiddenApps
import com.jhonatan.tvos.ui.apps.SearchScreen
import com.jhonatan.tvos.ui.controlcenter.ControlCenter
import com.jhonatan.tvos.ui.deck.Art
import com.jhonatan.tvos.ui.deck.Backdrop
import com.jhonatan.tvos.ui.deck.Motion
import com.jhonatan.tvos.ui.deck.MovingBackdrop
import com.jhonatan.tvos.ui.deck.StatusPill
import com.jhonatan.tvos.ui.deck.ThemeBackdrop
import com.jhonatan.tvos.ui.deck.DeckFrame
import com.jhonatan.tvos.ui.deck.Section
import com.jhonatan.tvos.ui.home.Hero
import com.jhonatan.tvos.ui.home.HomeScreen
import com.jhonatan.tvos.ui.scenes.ScenesScreen
import com.jhonatan.tvos.ui.settings.SettingsActions
import com.jhonatan.tvos.ui.settings.SettingsScreen
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.tvColors
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.ui.controlcenter.TimerDialog
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.AppLayout
import com.jhonatan.tvos.data.DefaultTheme
import com.jhonatan.tvos.data.Moving
import com.jhonatan.tvos.data.Theme
import com.jhonatan.tvos.data.ThemePick
import com.jhonatan.tvos.data.BuiltInThemes
import com.jhonatan.tvos.data.ThemeGroup
import com.jhonatan.tvos.data.ThemeKind
import com.jhonatan.tvos.data.layout
import com.jhonatan.tvos.data.with
import com.jhonatan.tvos.data.unhide
import com.jhonatan.tvos.data.Zone
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import com.jhonatan.tvos.ui.home.Drawer
import com.jhonatan.tvos.ui.home.MoveActions
import com.jhonatan.tvos.ui.controlcenter.PanelActions
import com.jhonatan.tvos.ui.controlcenter.PanelInfo
import com.jhonatan.tvos.ui.people.PersonActions
import com.jhonatan.tvos.ui.people.PersonDialog
import com.jhonatan.tvos.ui.people.PhotoDialog
import com.jhonatan.tvos.ui.themes.ThemeActions
import com.jhonatan.tvos.ui.themes.ThemeEditor
import com.jhonatan.tvos.ui.themes.ThemesScreen
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.focus.focusRequester
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize

/** Las pantallas a 960 × 540 dp, como en una TV, manejadas con las flechas del mando. Deja capturas en build/capturas. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "es-rCO-w960dp-h540dp-land-television-xhdpi-keyshidden-dpad", application = android.app.Application::class)
class DeckTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val names = listOf("YouTube", "Netflix", "Disney+", "Prime Video", "Max", "Spotify", "Pluto TV", "Twitch", "TikTok", "Plex", "Kodi", "Viki", "VLC", "Play Store", "Películas y TV", "Archivos", "Uno", "Dos", "Tres", "Cuatro", "Cinco", "Seis")
    private val hues = listOf(0xFFFF0033, 0xFF141414, 0xFF0B2A6B, 0xFF1399FF, 0xFF0A2BD6, 0xFF1ED760, 0xFF111111, 0xFF9146FF)
    private val apps = names.mapIndexed { i, n -> TvApp("app.$i", n, banner(hues[i % hues.size].toInt()), Color(hues[i % hues.size])) }
    private val inputs = listOf(TvInput("h1", "HDMI 1"), TvInput("h2", "HDMI 2"))
    private val items = listOf(
        ShelfItem(1, "app.4", "Película de ejemplo", null, null, null, 0.7f, 38),
        ShelfItem(2, "app.1", "Serie de ejemplo con un título bastante más largo", "Temporada 1", null, null, 0.2f, 70),
        ShelfItem(3, "app.2", "Otra serie", "Temporada 1", null, null, null, null),
    )
    private val calls = ArrayList<String>()
    private var settings by mutableStateOf(UserSettings())
    private var section by mutableStateOf(Section.HOME)
    private var below by mutableStateOf(false)
    private var moving by mutableStateOf<Moving?>(null)
    private var preview by mutableStateOf<Theme?>(null)
    private var installed = emptyList<TvApp>()
    private val saved get() = settings.layout(installed.map { it.packageName })
    private fun labels(l: List<String>) = l.map { p -> installed.first { it.packageName == p }.label }
    private var chosen by mutableStateOf<String?>(null)
    private var menu by mutableStateOf(false)
    private var look: ThemeColors? = null
    private val people = listOf(Profile("p", "Jhonatan", 0), Profile("q", "Pepi", 4, UserSettings(pick = ThemePick(one = "cherry"))))
    private var art by mutableStateOf(Art(null, Color(0xFF0A2BD6)))

    private fun banner(color: Int) = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.asImageBitmap()

    /** Imagen de prueba con forma de paisaje o de carátula. */
    private fun picture(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        val c = android.graphics.Canvas(it)
        c.drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFFF7B267.toInt(), 0xFF5A3560.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        c.drawCircle(w * 0.65f, h * 0.4f, h * 0.16f, android.graphics.Paint().apply { color = 0xFFFFE3A6.toInt() })
    }.asImageBitmap()

    /** Lo de cada app: a medias, recomendado o nada. */
    private fun hero(app: TvApp): Hero {
        val mine = items.filter { it.packageName == app.packageName }
        return if (app.label == "Netflix") Hero(mine + items[0].copy(id = 9, packageName = "app.1"), true) else Hero(mine, app.label != "Disney+")
    }

    private fun show(start: Section, set: UserSettings = UserSettings(), watching: List<ShelfItem> = items, inside: List<TvApp> = apps) {
        settings = set.copy(order = set.order.ifEmpty { inside.map { it.packageName } })
        section = start
        installed = inside
        val weather = WeatherNow(19, 2, "Bogotá", 9, 20, sunset = 0, sunrise = 23 * 60)
        rule.setContent {
            val theme = preview?.colors() ?: look
            val profile = people[0].copy(settings = settings)
            val l = moving?.layout ?: saved
            fun of(x: List<String>) = x.map { p -> installed.first { it.packageName == p } }
            val drawer = Drawer(of(l.favorites), of(l.rest), of(l.hidden), settings.density.columns)
            val visible = drawer.favorites + drawer.rest
            fun take(app: TvApp) { moving = Moving.take(app.packageName, saved, settings.density.columns, app.label != "Play Store") }
            fun drop() { val m = moving!!; if (m.zone == Zone.UNINSTALL) { calls += "desinstalar ${m.app}"; chosen = m.app; moving = null; return }; settings = settings.with(m.layout); chosen = m.after; below = m.zone != Zone.FAVORITES; moving = null }
            CompositionLocalProvider(LocalTv provides tvColors(settings, 12, theme)) {
                val home = section == Section.HOME
                if (theme != null && !home) ThemeBackdrop(theme, null) else Backdrop(art)
                if (theme == null && !home) Box(Modifier.fillMaxSize().background(LocalTv.current.bg.copy(alpha = 0.8f)))
                DeckFrame(covered = menu) { pill ->
                    when (section) {
                        Section.SEARCH -> SearchScreen(visible, watching, pill, { calls += it.label }, { calls += it.title })
                        Section.SCENES -> ScenesScreen(
                            settings, 15,
                            { settings = settings.copy(activeScene = it) },
                            { id, s -> settings = settings.copy(activeScene = id, scenes = settings.scenes + (id to s)) },
                        )
                        Section.THEMES -> ThemesScreen(null, settings.ownThemes, settings.pick, false, ThemeActions(
                            { preview = it }, { settings = settings.copy(pick = (settings.pick ?: ThemePick()).with(it.id, false)); calls += it.id }, { calls += "editar ${it.id}" }, { calls += "crear" }, { calls += "sorpresa" },
                            { settings = settings.copy(pick = (settings.pick ?: ThemePick()).copy(auto = it)) },
                        ))
                        Section.SETTINGS -> SettingsScreen(
                            settings, l.hidden.size, people, profile, 12, weather, { settings = it(settings) },
                            SettingsActions({ calls += "ocultas" }, { calls += "editar ${it.name}" }, { calls += "nueva" }, { calls += "temas" }),
                        )
                        Section.HOME -> HomeScreen(
                            drawer, MoveActions(moving?.app, moving?.zone, moving?.removable ?: true, ::take, { x, y -> moving = moving?.step(x, y) }, ::drop), below, { below = it },
                            chosen, { chosen = it }, ::hero, true, art.image == null || art.wide, false, 0, profile, weather, pill, { menu = true }, { _, _ -> },
                            { calls += it.label }, { calls += it.title },
                        )
                    }
                    if (section != Section.HOME) StatusPill(weather, profile, Modifier.focusRequester(pill)) { menu = true }
                }
                androidx.activity.compose.BackHandler(moving != null) { moving = null }
                if (menu) ControlCenter(PanelInfo(listOf(profile, people[1]), profile, drawer.favorites.take(7), inputs, section), panel({ settings = settings.copy(activeScene = it) }, { menu = false }))
            }
        }
        rule.waitForIdle()
    }

    private fun panel(onScene: (SceneId?) -> Unit, onClose: () -> Unit) = PanelActions(
        { calls += "usar ${it.name}" }, { calls += "editar ${it.name}" }, { calls += "nueva" }, onScene, { calls += "ajustar ${it.name}" },
        { section = it; below = false; onClose(); calls += it.name }, { calls += it.label }, { calls += "todas" }, { calls += it.label }, onClose,
    )

    private fun volume() = rule.onNode(hasContentDescription("Volumen", substring = true) and isFocused()).assertExists()

    private fun press(vararg keys: Int) = keys.forEach { k ->
        rule.onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key(k.toLong() shl 32)) }
        rule.waitForIdle()
    }

    private fun focused(name: String) = rule.onNode(hasContentDescription(name) and isFocused()).assertExists("$name no tiene el foco, lo tiene ${rule.onAllNodes(isFocused()).fetchSemanticsNodes().map { it.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() } }}")

    private fun shot(name: String) {
        val file = File("build/capturas/$name.png").apply { parentFile!!.mkdirs() }
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun inicioSigueALaAppElegida() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        focused("YouTube")
        rule.onNodeWithText("Abrir YouTube").assertExists()
        rule.onNodeWithText("Esta app no comparte recomendaciones con el TV").assertExists()
        press(OK, RIGHT, OK)
        assertEquals(listOf("YouTube", "Netflix"), calls)
        rule.onNodeWithText("Estabas viendo en Netflix").assertExists()
        shot("1-inicio")
        press(UP)
        focused(items[1].title)
        shot("1-inicio-titulo")
        press(RIGHT, OK)
        assertEquals("▶ pasa a lo siguiente de la misma app", items[0].title, calls.last())
        press(DOWN)
        focused("Netflix")
        press(RIGHT)
        rule.onNodeWithText("Para ver en Disney+").assertExists()
    }

    @Test fun imagenPequena() {
        val small = picture(320, 180)
        art = Art(small, Color(0xFF6B2A3A), runBlocking { Images.soft(small) })
        chosen = "app.1"
        show(Section.HOME)
        focused("Netflix")
        shot("5-imagen-pequena")
        val tall = picture(300, 450)
        rule.runOnIdle { art = Art(tall, Color(0xFF6B2A3A), runBlocking { Images.soft(tall) }) }
        rule.waitForIdle()
        shot("5-imagen-vertical")
    }

    @Test fun unaSolaCaja() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME, UserSettings(density = Density.COMPACT, hidden = setOf("app.9")), inside = apps.take(20))
        press(RIGHT, RIGHT, DOWN)
        focused("Kodi")
        shot("2-caja-abierta")
        installed.forEach { rule.onAllNodesWithContentDescription(it.label).assertCountEquals(if (it.label == "Plex") 0 else 1) }
        rule.onNodeWithText("HDMI 1").assertDoesNotExist()
        rule.onNodeWithText("Continuar viendo").assertDoesNotExist()
        rule.onNodeWithText("Abrir Kodi").assertExists()
        press(OK)
        assertEquals("Kodi", calls.last())
        press(DOWN)
        focused("Dos")
        press(DOWN, UP, UP)
        assertFalse("▲ desde la primera fila la cierra", below)
        focused("Disney+")
        press(DOWN)
        back()
        assertFalse("Atrás también", below)
        focused("Disney+")
        press(DOWN)
        repeat(5) { press(RIGHT) }
        assertTrue("▶ al final de la fila abre el panel", menu)
    }

    @Test fun cajaConMuchasApps() {
        val many = (apps + apps.map { it.copy(packageName = "b" + it.packageName, label = it.label + " 2") }).take(38)
        show(Section.HOME, UserSettings(density = Density.LARGE), inside = many)
        repeat(9) { press(DOWN) }
        shot("2-caja-muchas")
        repeat(9) { if (below) press(UP) }
        assertFalse(below)
        focused("YouTube")
    }

    @Test fun ocultas() {
        val hidden = mutableStateOf(apps.take(5))
        var closed = false
        rule.setContent { CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12, null)) { if (!closed) HiddenApps(hidden.value, { a -> hidden.value -= a }, { closed = true }) } }
        rule.waitForIdle()
        focused("YouTube")
        shot("9-ocultas")
        press(RIGHT, OK)
        focused("Disney+")
        press(OK, OK, OK)
        focused("YouTube")
        press(OK)
        assertTrue("con la última se cierra", closed)
    }

    @Test fun panel() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        press(LEFT)
        assertFalse("◀ ya no abre nada", menu)
        press(UP)
        focused("Abrir el menú")
        shot("4-perfil")
        press(OK)
        volume()
        shot("4-panel")
        press(UP, RIGHT)
        focused("Apagar TV")
        press(LEFT)
        focused("Nueva persona")
        press(LEFT)
        focused("Pepi")
        rule.onNodeWithText("OK cambia a Pepi · Mantén OK para editar").assertExists()
        shot("4-panel-pepi")
        press(OK)
        assertEquals("usar Pepi", calls.last())
        hold()
        assertEquals("editar Pepi", calls.last())
        press(DOWN)
        rule.onNode(hasContentDescription("Volumen", substring = true) and isFocused()).assertExists()
        press(DOWN, LEFT, OK)
        focused("Día")
        assertEquals("OK la pone", SceneId.DAY, settings.activeScene)
        hold()
        assertEquals("ajustar DAY", calls.last())
        rule.onNodeWithText("OK la pone o la quita · Mantén OK para ajustarla").assertExists()
        press(DOWN)
        focused("Buscar")
        rule.onNodeWithContentDescription("Inicio").assertDoesNotExist()
        press(DOWN, DOWN, DOWN)
        focused("Temporizador")
        press(RIGHT)
        focused("Memoria")
        press(OK)
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Siguen en uso", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        focused("Memoria")
        shot("4-panel-memoria")
        press(RIGHT, RIGHT, OK)
        focused("HDMI 1")
        shot("4-panel-hdmi")
        press(UP)
        if (rule.onAllNodes(hasContentDescription("Temporizador") and isFocused()).fetchSemanticsNodes().isEmpty()) press(LEFT)
        focused("Temporizador")
        assertTrue(menu)
        press(LEFT)
        assertFalse("◀ en el borde lo cierra", menu)
        focused("Abrir el menú")
        press(DOWN)
        focused("YouTube")
        press(UP, OK, DOWN, LEFT, DOWN, RIGHT, RIGHT, RIGHT, OK)
        assertEquals(Section.SETTINGS, section)
    }

    @Test fun temporizador() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        val context = rule.activity
        rule.runOnIdle { SleepTimer.set(context, 75) }
        assertEquals(75, SleepTimer.remainingMinutes(context))
        rule.runOnIdle { menu = true }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Temporizador").performClick()
        rule.waitForIdle()
        focused("1 hora")
        shot("4-temporizador-en-marcha")
        press(DOWN, RIGHT, UP)
        focused("14 minutos")
        press(OK)
        assertEquals(134, SleepTimer.remainingMinutes(context))
        focused("Temporizador")
        press(OK, UP, UP, UP, RIGHT, RIGHT)
        focused("Cambiar")
        press(DOWN)
        focused("Cancelar")
        press(OK)
        assertEquals(0, SleepTimer.remainingMinutes(context))
        assertTrue("sigue el panel", menu)
        rule.runOnIdle { SleepTimer.set(context, 20) }
        rule.waitForIdle()
        focused("Temporizador")
        press(OK)
        rule.runOnIdle { context.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertTrue("Atrás cierra solo la ventana", menu)
        assertEquals(20, SleepTimer.remainingMinutes(context))
        focused("Temporizador")
    }

    @Test fun ruedasDelTemporizador() {
        val set = ArrayList<Int>()
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12)) {
                Backdrop(Art(picture(1280, 720), Color.Gray))
                TimerDialog(0, { set += it }, {})
            }
        }
        rule.waitForIdle()
        focused("0 horas")
        press(RIGHT)
        focused("30 minutos")
        shot("4-temporizador")
        press(OK)
        repeat(30) { press(UP) }
        focused("0 minutos")
        press(OK)
        assertEquals("con todo en cero no inicia nada", listOf(30), set)
        press(UP, LEFT, UP)
        focused("11 horas")
        press(OK)
        assertEquals("da la vuelta y llega al máximo", 719, set.last())
    }

    @Test fun buscar() {
        show(Section.SEARCH)
        rule.onNode(hasSetTextAction()).performTextInput("pl")
        rule.waitForIdle()
        shot("6-buscar")
        press(DOWN)
        focused("Pluto TV")
        press(OK)
        assertEquals("Pluto TV", calls.last())
        press(UP, UP, OK)
        assertTrue("▲ desde el campo llega al perfil", menu)
    }

    @Test fun escenas() {
        show(Section.SCENES)
        focused("Tarde")
        press(OK)
        assertEquals(SceneId.AFTERNOON, settings.activeScene)
        shot("7-escenas")
        press(RIGHT, LEFT, LEFT)
        assertEquals(70, settings.scene(SceneId.AFTERNOON).brightness)
        shot("7-escenas-barra")
        press(OK)
        focused("Tarde")
        press(UP, UP, OK)
        assertTrue(menu)
    }

    @Test fun sieteAppsPorFila() {
        show(Section.HOME, UserSettings(density = Density.COMPACT))
        repeat(6) { press(RIGHT) }
        focused("Pluto TV")
        shot("2-inicio-7-apps")
        press(RIGHT)
        assertTrue("▶ en la última abre el panel", menu)
        volume()
        rule.runOnIdle { menu = false }
        rule.waitForIdle()
        focused("Pluto TV")
    }

    @Test fun cincoAppsPorFila() {
        show(Section.HOME, UserSettings(density = Density.LARGE))
        repeat(4) { press(RIGHT) }
        focused("Max")
        shot("2-inicio-5-apps")
    }

    private fun hold() {
        rule.onRoot().performKeyInput { keyDown(androidx.compose.ui.input.key.Key(OK.toLong() shl 32)); advanceEventTime(1_500) }
        rule.waitForIdle()
        rule.onRoot().performKeyInput { keyUp(androidx.compose.ui.input.key.Key(OK.toLong() shl 32)) }
        rule.waitForIdle()
    }

    @Test fun ajustes() {
        look = laguna
        show(Section.SETTINGS)
        rule.onNode(hasContentDescription("Favoritas en la barra 6") and isFocused()).assertExists()
        shot("9-ajustes")
        press(RIGHT)
        assertEquals("◀ ▶ cambian el valor en la misma fila", Density.COMPACT, settings.density)
        press(DOWN)
        focused("Apps ocultas")
        press(OK)
        assertEquals("ocultas", calls.last())
        rule.onNodeWithContentDescription("Pepi").performClick()
        assertEquals("editar Pepi", calls.last())
        rule.onNodeWithContentDescription("Tema de Jhonatan").performClick()
        assertEquals("temas", calls.last())
        rule.onNodeWithContentDescription("Alto contraste").performClick()
        rule.waitForIdle()
        assertTrue(settings.highContrast)
        rule.onNodeWithContentDescription("Ciudad").performClick()
        rule.waitForIdle()
        rule.onNode(hasSetTextAction() and isFocused()).assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Cartag")
        rule.waitForIdle()
        shot("9-ajustes-ciudad")
        back()
        focused("Ciudad")
    }

    @Test fun moverEnLaBarra() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        press(RIGHT)
        hold()
        assertEquals("app.1", moving?.app)
        press(RIGHT, RIGHT)
        focused("Netflix")
        shot("11-mover-barra")
        assertTrue("no abre la app", calls.isEmpty())
        press(OK)
        assertNull(moving)
        focused("Netflix")
        assertEquals(listOf("YouTube", "Disney+", "Prime Video", "Netflix", "Max", "Spotify"), labels(saved.favorites))
        press(OK)
        assertEquals("Netflix", calls.last())
        hold()
        press(LEFT)
        back()
        assertEquals("Atrás la deja donde estaba", "Netflix", labels(saved.favorites)[3])
        focused("Netflix")
        press(LEFT, LEFT, LEFT)
        focused("YouTube")
    }

    @Test fun organizarEnLaCaja() {
        show(Section.HOME, UserSettings(density = Density.COMPACT))
        press(DOWN)
        focused("Twitch")
        hold()
        focused("Twitch")
        shot("11-caja-tomada")
        press(UP, RIGHT)
        focused("Twitch")
        shot("11-caja-favorita")
        press(OK)
        assertEquals(listOf("YouTube", "Twitch", "Netflix", "Disney+", "Prime Video", "Max", "Spotify"), labels(saved.favorites))
        assertEquals("la última baja con las demás", "Pluto TV", labels(saved.rest).first())
        focused("Twitch")
        // Sacarla de la barra deja un sitio libre.
        hold()
        press(DOWN, OK)
        assertEquals(6, saved.favorites.size)
        assertEquals("Twitch", labels(saved.rest)[1])
        assertTrue(below)
        focused("Twitch")
        // Debajo de todo: oculta. ▲ la vuelve a subir.
        hold()
        repeat(4) { press(DOWN) }
        focused("OK para ocultar Twitch")
        shot("11-caja-ocultar")
        press(UP)
        focused("Twitch")
        press(DOWN, OK)
        assertEquals(listOf("Twitch"), labels(saved.hidden))
        assertTrue("la caja sigue abierta", below)
        rule.onNodeWithContentDescription("Twitch").assertDoesNotExist()
        assertTrue("algo tiene el foco", rule.onAllNodes(isFocused()).fetchSemanticsNodes().isNotEmpty())
        press(LEFT, UP)
        // Desde Ajustes vuelve al final.
        rule.runOnIdle { settings = settings.unhide("app.7", installed.map { it.packageName }) }
        assertEquals("Twitch", labels(saved.rest).last())
        assertTrue(saved.hidden.isEmpty())
        assertTrue("nada se abrió", calls.isEmpty())
    }

    @Test fun desinstalar() {
        show(Section.HOME, UserSettings(density = Density.COMPACT))
        press(DOWN, RIGHT)
        focused("TikTok")
        hold()
        shot("12-desinstalar-tomada")
        repeat(4) { press(DOWN) }
        focused("OK para ocultar TikTok")
        press(RIGHT, RIGHT)
        focused("OK para desinstalar TikTok")
        shot("12-desinstalar")
        press(LEFT)
        focused("OK para ocultar TikTok")
        press(RIGHT, UP)
        focused("TikTok")
        back()
        focused("TikTok")
        assertTrue(calls.isEmpty())
        hold()
        repeat(4) { press(DOWN) }
        val before = settings
        press(RIGHT, OK)
        assertEquals("desinstalar app.8", calls.single())
        assertEquals("hasta confirmar no cambia nada", before, settings)
        focused("TikTok")
        // Android la borró.
        rule.runOnIdle { installed = installed.filter { it.packageName != "app.8" }; settings = settings.copy(order = settings.order - "app.8") }
        rule.waitForIdle()
        focused("Plex")
        rule.onNodeWithText("Abrir Plex").assertExists()
        // Las que vienen con la TV, no.
        repeat(4) { press(RIGHT) }
        focused("Play Store")
        hold()
        repeat(4) { press(DOWN) }
        press(RIGHT)
        focused("OK para ocultar Play Store")
        shot("12-desinstalar-fabrica")
        rule.onNodeWithContentDescription("Viene con el TV: no se puede desinstalar").assertExists()
        back()
        assertEquals(1, calls.size)
    }

    @Test fun reglasAlOrganizar() {
        val l = AppLayout(listOf("a", "b", "c"), listOf("d", "e", "f", "g"), emptyList())
        val m = Moving.take("e", l, 3)!!
        assertEquals("pasar por la barra no la cambia", l, m.step(0, -1).step(0, 1).layout)
        assertEquals(listOf("a", "e", "b"), m.step(0, -1).layout.favorites)
        assertEquals(listOf("c", "d", "f", "g"), m.step(0, -1).layout.rest)
        assertEquals(listOf("e"), m.step(0, 1).step(0, 1).layout.hidden)
        val s = UserSettings(density = Density.LARGE, favorites = listOf("1", "2", "3", "4", "5", "6", "7"), order = listOf("x", "no-instalada"), hidden = setOf("h", "oculta-no-instalada"))
        val all = listOf("1", "2", "3", "4", "5", "6", "7", "h", "x", "z")
        assertEquals(AppLayout(listOf("1", "2", "3", "4", "5"), listOf("x", "6", "7", "z"), listOf("h")), s.layout(all))
        val moved = s.with(Moving.take("2", s.layout(all), 5)!!.step(1, 0).layout)
        assertEquals("las que no caben esperan", listOf("1", "3", "2", "4", "5", "6", "7"), moved.copy(density = Density.COMPACT).layout(all).favorites)
        assertTrue("no-instalada" in moved.order && "oculta-no-instalada" in moved.hidden)
        val fewer = s.with(Moving.take("2", s.layout(all), 5)!!.step(0, 1).layout)
        assertEquals("al sacar una queda el sitio libre", listOf("1", "3", "4", "5"), fewer.layout(all).favorites)
        assertEquals(moved, UserSettings.fromJson(moved.toJson()))
    }

    @Test fun temas() {
        show(Section.THEMES, UserSettings(pick = ThemePick()))
        focused("Medianoche")
        shot("12-temas")
        press(UP)
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        assertEquals("aurora", preview?.id)
        press(RIGHT, RIGHT)
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        shot("12-temas-laguna")
        press(OK)
        assertEquals("lagoon", settings.pick?.one)
        hold()
        assertEquals("editar lagoon", calls.last())
        press(UP)
        press(UP)
        press(RIGHT)
        assertTrue(settings.pick!!.auto)
        shot("12-temas-dos")
        press(DOWN)
        press(OK)
        assertTrue(calls.last() in listOf("crear", "sorpresa"))
        repeat(6) { press(DOWN) }
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        shot("12-temas-claros")
    }

    @Test fun editorDeTemas() {
        var saved: Theme? = null
        var closed = false
        val start = BuiltInThemes.getValue(ThemeGroup.GRADIENT)[4].own("Mi galaxia")
        rule.setContent { ThemeEditor(start, people[0], apps, { saved = it }, { closed = true }, null) }
        rule.waitForIdle()
        focused("Nombre")
        shot("13-editor")
        press(DOWN)
        rule.onNode(hasContentDescription("Fondo Difuminado") and isFocused()).assertExists()
        press(DOWN)
        val at = rule.onAllNodes(isFocused()).fetchSemanticsNodes().single().config[SemanticsProperties.ContentDescription].single()
        assertTrue(at, at.endsWith("color"))
        press(OK)
        shot("13-color")
        press(LEFT, UP)
        shot("13-color-otro")
        back()
        focused(at)
        press(OK, LEFT, OK)
        focused(at)
        repeat(12) { press(DOWN) }
        focused("Guardar y poner")
        press(OK)
        assertEquals("Mi galaxia", saved!!.name)
        assertTrue("cambió el color", saved!!.mix != start.mix)
        assertEquals(saved, Theme.fromJson(saved!!.toJson()))
        press(LEFT, OK)
        assertTrue(closed)
    }

    @Test fun editorSolidoYFoto() {
        rule.setContent { ThemeEditor(DefaultTheme.own("Oscuro"), people[0], apps, {}, {}, {}) }
        rule.waitForIdle()
        shot("13-editor-solido")
        press(DOWN, RIGHT, RIGHT)
        shot("13-editor-foto")
        press(DOWN)
        focused("Imagen de fondo")
        press(OK)
        focused("Cancelar")
        back()
        focused("Imagen de fondo")
    }

    @Test fun nuevaPersona() {
        var p by mutableStateOf(Profile("n", "", 0, UserSettings(pick = ThemePick(one = "cherry"))))
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12)) {
                Backdrop(Art(picture(1280, 720), Color.Gray))
                PersonDialog(p, isNew = true, first = false, hour = 12, covered = false, actions = PersonActions({ p = p.copy(name = it) }, { true }, {}, { calls += "tema" }, { calls += "crear" }, { calls += "cerrar" }, null))
            }
        }
        rule.waitForIdle()
        focused("Nombre")
        shot("14-nueva")
        press(DOWN, DOWN, DOWN, RIGHT, RIGHT)
        focused("Crear")
        press(OK)
        assertTrue("sin nombre no crea", calls.isEmpty())
        press(UP)
        press(UP, UP, UP)
        focused("Nombre")
        press(OK)
        rule.onNode(hasSetTextAction() and isFocused()).assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Ana")
        rule.waitForIdle()
        shot("14-nueva-escribir")
        press(DOWN)
        focused("Foto")
        press(DOWN, OK)
        assertEquals("tema", calls.last())
        press(DOWN, RIGHT, RIGHT, OK)
        assertEquals("crear", calls.last())
        shot("14-nueva-lista")
    }

    @Test fun editarPersona() {
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12)) {
                Backdrop(Art(null, Color(0xFF0A2BD6)))
                PersonDialog(people[1], isNew = false, first = false, hour = 12, covered = false, actions = PersonActions({}, { true }, {}, {}, { calls += "listo" }, { calls += "cerrar" }, { calls += "eliminar" }))
            }
        }
        rule.waitForIdle()
        shot("14-editar")
        press(DOWN, DOWN, DOWN, LEFT, LEFT)
        focused("Eliminar")
        press(OK)
        focused("¿Eliminar a Pepi?")
        assertTrue(calls.isEmpty())
        shot("14-eliminar")
        press(OK)
        assertEquals("eliminar", calls.last())
        press(RIGHT, OK)
        assertEquals("listo", calls.last())
    }

    @Test fun elegirTemaDeUnaPersona() {
        rule.setContent {
            val c = (preview ?: DefaultTheme).colors()
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12, c)) {
                Box(Modifier.fillMaxSize()) {
                    ThemeBackdrop(c, null)
                    ThemesScreen(people[1], emptyList(), people[1].settings.pick, false, ThemeActions({ preview = it }, { calls += it.id }, {}, {}, {}))
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        focused("Cerezo")
        shot("14-tema")
        press(RIGHT, OK)
        assertEquals("dawn", calls.last())
    }

    @Test fun panelEncimaDeUnaApp() {
        var closed = false
        var scene by mutableStateOf<SceneId?>(SceneId.NIGHT)
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12)) {
                Backdrop(Art(picture(1280, 720), Color.Gray))
                ControlCenter(PanelInfo(people.map { if (it.id == "p") it.copy(settings = UserSettings(activeScene = scene)) else it }, people[0].copy(settings = UserSettings(activeScene = scene)), apps.take(7), inputs, null, "Netflix"), panel({ scene = it }, { closed = true }))
            }
        }
        rule.waitForIdle()
        rule.onNode(hasContentDescription("Volumen", substring = true) and isFocused()).assertExists()
        shot("15-encima")
        rule.onNode(hasText("Sobre Netflix", substring = true)).assertExists()
        press(DOWN, RIGHT, OK)
        focused("Noche")
        assertNull("OK sobre la puesta la quita", scene)
        press(DOWN, DOWN, OK)
        assertTrue(calls.last() in names)
        press(DOWN)
        repeat(3) { press(RIGHT) }
        focused("Todas las apps")
        press(OK)
        assertEquals("todas", calls.last())
        press(DOWN)
        focused("HDMI")
        press(OK)
        focused("HDMI 1")
        shot("15-encima-hdmi")
        press(RIGHT, OK)
        assertEquals("HDMI 2", calls.last())
        rule.onNodeWithContentDescription("Temporizador").performClick()
        rule.waitForIdle()
        assertFalse(closed)
        back()
        assertTrue(closed)
    }

    @Test fun foto() {
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12)) {
                Backdrop(Art(null, Color(0xFF0A2BD6)))
                PhotoDialog({ true }, {}, { calls += "cerrar" }, {})
            }
        }
        rule.waitForIdle()
        focused("Cancelar")
        shot("16-foto")
        press(OK)
        assertEquals("cerrar", calls.last())
    }

    @Test fun sugeridosConMovimiento() {
        var shown by mutableStateOf(Art(picture(1280, 720), Color.Gray))
        var run by mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent { Box(Modifier.fillMaxSize()) { MovingBackdrop(shown, run) } }
        fun pixels() = rule.activity.window.decorView.let { v ->
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            rule.runOnIdle { v.draw(android.graphics.Canvas(b)) }
            IntArray(b.width) { x -> b.getPixel(x, b.height / 2) }.toList()
        }
        rule.mainClock.advanceTimeBy(100)
        val start = pixels()
        rule.mainClock.advanceTimeBy(6_000)
        val later = pixels()
        assertTrue("la imagen se acerca", start != later)
        shot("17-acercada")
        run = false
        rule.mainClock.advanceTimeBy(100)
        val still = pixels()
        rule.mainClock.advanceTimeBy(2_000)
        assertEquals("con el panel abierto se queda quieta", still, pixels())
        run = true
        shown = Art(picture(1000, 560), Color.Gray)
        rule.mainClock.advanceTimeBy(300)
        shot("17-fundido")
        rule.mainClock.advanceTimeBy(1_000)
        // Termina y deja de gastar cuadros.
        rule.mainClock.advanceTimeBy(12_000)
        val end = pixels()
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(end, pixels())
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    @Test fun elMovimientoSeApagaSiLaTvNoPuede() {
        val fast = Motion()
        repeat(400) { fast.frame(16.7f) }
        assertTrue(fast.allowed)
        val slow = Motion()
        repeat(200) { slow.frame(60f) }
        assertFalse(slow.allowed)
    }

    @Test fun temasQueSeLeen() {
        BuiltInThemes.values.flatten().forEach { assertTrue(it.id, it.readable()) }
        assertEquals(19, BuiltInThemes.values.sumOf { it.size })
        assertEquals("ids sin repetir", 19, BuiltInThemes.values.flatten().map { it.id }.toSet().size)
        repeat(300) { assertTrue(Theme.surprise(kotlin.random.Random(it)).readable()) }
        assertEquals("el texto oscuro en los claros", true, BuiltInThemes.getValue(ThemeGroup.GRADIENT).last().colors().light)
        assertNull("un tema roto no tumba el perfil", Theme.fromJson(JSONObject("""{"id":"x"}""")))
        assertEquals(ThemeKind.PHOTO, Theme.fromJson(DefaultTheme.copy(kind = ThemeKind.PHOTO, photo = "a".repeat(64)).toJson())!!.kind)
    }

    private fun back() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private val laguna = theme(false, "#06263f", "#0b5a78", "#0f6e68", card = "#570c0a18", text = "#f6f7ff", muted = "#c3d3dc", accent = "#6fe3f2")

    private fun theme(light: Boolean, vararg colors: String, card: String, text: String, muted: String, accent: String) = ThemeColors.parse(
        JSONObject("""{"nombre":"Prueba","claro":$light,"fondo":{"tipo":"difuminado","colores":${org.json.JSONArray(colors.toList())},"direccion":"diagonal"},"tarjeta":"$card","texto":"$text","tenue":"$muted","linea":"#2effffff","acento":"$accent","sobreAcento":"${if (light) "#ffffff" else "#10131a"}","esquinas":24,"tamano":100}"""),
    )

    private fun tour(prefix: String) {
        shot("$prefix-inicio")
        rule.runOnIdle { below = true }
        rule.waitForIdle()
        shot("$prefix-abajo")
        listOf(Section.SCENES, Section.SEARCH, Section.THEMES, Section.SETTINGS).forEach {
            rule.runOnIdle { section = it }
            rule.waitForIdle()
            shot("$prefix-${it.name.lowercase()}")
        }
        rule.runOnIdle { menu = true }
        rule.waitForIdle()
        shot("$prefix-panel")
    }

    @Test fun temaDifuminado() {
        look = laguna
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        tour("t")
    }

    @Test fun temaClaro() {
        look = theme(true, "#f3ede1", card = "#fffaf1", text = "#2b2418", muted = "#74654f", accent = "#9a4708")
        show(Section.HOME)
        tour("u")
    }

    @Test fun textoGrandeYClaro() {
        show(Section.HOME, UserSettings(theme = ThemeMode.LIGHT, largeText = true, highContrast = true))
        tour("c")
    }

    @Test fun escenaGuardadaYFiltro() {
        val s = UserSettings(activeScene = SceneId.NIGHT, scenes = UserSettings().scenes + (SceneId.NIGHT to Scene(30, 80, 25)))
        assertEquals(s, UserSettings.fromJson(s.toJson()))
        assertNull("ajustes de la versión instalada", UserSettings.fromJson(JSONObject("""{"theme":"DARK"}""")).activeScene)
        assertEquals(0, Scene(100, 0).filter())
        assertTrue("siempre se ve algo", (Scene(0, 100).filter() ushr 24) < 210)
        assertEquals(0, Scene(50, 0).filter() and 0xFFFFFF)
    }

    @Test fun clima() {
        val w = Weather.parse(
            JSONObject("""{"utc_offset_seconds":-18000,"current":{"temperature_2m":18.6,"weather_code":2},"daily":{"temperature_2m_min":[8.7],"temperature_2m_max":[20.2],"sunrise":["2026-12-29T06:03"],"sunset":["2026-12-29T17:54"]}}"""), "Bogotá",
        )
        assertEquals(WeatherNow(19, 2, "Bogotá", 9, 20, 363, 1074, -18000), w)
        assertEquals(6 * 60, Weather.parse(JSONObject("""{"current":{"temperature_2m":1,"weather_code":0}}"""), "").sunrise)
    }

    private companion object {
        const val OK = KeyEvent.KEYCODE_DPAD_CENTER
        const val UP = KeyEvent.KEYCODE_DPAD_UP
        const val DOWN = KeyEvent.KEYCODE_DPAD_DOWN
        const val LEFT = KeyEvent.KEYCODE_DPAD_LEFT
        const val RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT
    }
}

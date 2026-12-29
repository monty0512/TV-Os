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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.PhoneTheme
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
import com.jhonatan.tvos.ui.apps.AppsScreen
import com.jhonatan.tvos.ui.apps.SearchScreen
import com.jhonatan.tvos.ui.controlcenter.ControlCenter
import com.jhonatan.tvos.ui.deck.Art
import com.jhonatan.tvos.ui.deck.Backdrop
import com.jhonatan.tvos.ui.deck.StatusPill
import com.jhonatan.tvos.ui.deck.ThemeBackdrop
import com.jhonatan.tvos.ui.link.LinkPhoneScreen
import com.jhonatan.tvos.ui.deck.DeckFrame
import com.jhonatan.tvos.ui.deck.Section
import com.jhonatan.tvos.ui.home.Hero
import com.jhonatan.tvos.ui.home.HomeScreen
import com.jhonatan.tvos.ui.scenes.ScenesScreen
import com.jhonatan.tvos.ui.settings.PhoneRow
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
import com.jhonatan.tvos.ui.settings.AppActions
import com.jhonatan.tvos.data.Images
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsProperties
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
    private var hidden by mutableStateOf(emptyList<TvApp>())
    private var order by mutableStateOf(emptyList<TvApp>())
    private var chosen by mutableStateOf<String?>(null)
    private var grab: String? = null
    private var menu by mutableStateOf(false)
    private var look: PhoneTheme? = null
    private val phones = listOf(PhoneRow("a", "Mi 9T", Profile("p", "Jhonatan", 0), true), PhoneRow("b", "Redmi", Profile("q", "Pepi", 4), false))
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
        settings = set
        section = start
        order = inside
        val profile = Profile("p", "Jhonatan", 0, settings)
        val weather = WeatherNow(19, 2, "Bogotá", 9, 20, sunset = 0, sunrise = 23 * 60)
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(settings, 12, look)) {
                val theme = look
                val home = section == Section.HOME && !below
                if (theme != null && !home) ThemeBackdrop(theme, null) else Backdrop(art)
                if (theme == null && !home) Box(Modifier.fillMaxSize().background(LocalTv.current.bg.copy(alpha = 0.8f)))
                DeckFrame(covered = menu) { pill ->
                    when (section) {
                        Section.SEARCH -> SearchScreen(order, watching, pill, { calls += it.label }, { calls += it.title })
                        Section.SCENES -> ScenesScreen(
                            settings, 15,
                            { settings = settings.copy(activeScene = it) },
                            { id, s -> settings = settings.copy(activeScene = id, scenes = settings.scenes + (id to s)) },
                        )
                        Section.SETTINGS -> SettingsScreen(
                            settings, order.drop(6), hidden, true, grab, weather, phones, { settings = it(settings) },
                            AppActions(
                                { p, d -> order = order.toMutableList().apply { val i = indexOfFirst { it.packageName == p }; add(i + d, removeAt(i)) } },
                                { p -> hidden = hidden + order.first { it.packageName == p }; order = order.filter { it.packageName != p } },
                                { p -> order = order + hidden.first { it.packageName == p }; hidden = hidden.filter { it.packageName != p } },
                            ),
                            SettingsActions({ calls += "vincular" }, { calls += "olvidar $it" }),
                        )
                        Section.HOME -> if (below) AppsScreen(order, watching, inputs, settings.density, { calls += it.label }, { calls += it.title }, { calls += it.label }, { calls += "editar ${it.label}" }, { below = false })
                        else HomeScreen(
                            order, settings.density.columns, chosen, { chosen = it }, ::hero, true, art.image == null || art.wide, false, 0, profile, weather, pill, { menu = true }, { _, _ -> },
                            { calls += it.label }, { calls += it.title }, { calls += "editar ${it.label}" }, { below = true },
                        )
                    }
                    if (section != Section.HOME) StatusPill(weather, profile, Modifier.focusRequester(pill)) { menu = true }
                }
                if (menu) ControlCenter(profile, true, section, { section = it; below = false; menu = false; calls += it.name }, { menu = false })
            }
        }
        rule.waitForIdle()
    }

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

    @Test fun abajoContinuarViendoYApps() {
        show(Section.HOME)
        press(RIGHT, RIGHT, DOWN)
        focused(items[0].title)
        shot("2-abajo")
        press(RIGHT, OK)
        assertEquals(items[1].title, calls.last())
        press(DOWN)
        assertTrue("otro ▼ llega a las apps", rule.onAllNodes(isFocused()).fetchSemanticsNodes().single().config[SemanticsProperties.ContentDescription].single() in names.drop(6))
        repeat(6) { press(DOWN) }
        shot("3-apps-final")
        repeat(8) { if (below) press(UP) }
        assertFalse(below)
        focused("Disney+")
    }

    @Test fun abajoSinNadaPendiente() {
        show(Section.HOME, watching = emptyList())
        press(DOWN)
        focused("Pluto TV")
        press(DOWN, UP, UP)
        assertFalse(below)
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
        focused("Inicio")
        shot("4-panel")
        press(UP)
        rule.onNode(hasContentDescription("Volumen", substring = true) and isFocused()).assertExists()
        press(UP)
        focused("Apagar TV")
        press(DOWN, DOWN, DOWN, DOWN, DOWN, DOWN)
        press(RIGHT, RIGHT, RIGHT)
        focused("Imagen")
        press(LEFT, LEFT, LEFT)
        focused("Temporizador")
        assertTrue(menu)
        press(LEFT)
        assertFalse("◀ en el borde lo cierra", menu)
        focused("Abrir el menú")
        press(DOWN)
        focused("YouTube")
        press(UP, OK, DOWN, DOWN, DOWN, OK)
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
        focused("Pluto TV")
    }

    @Test fun cincoAppsPorFila() {
        show(Section.HOME, UserSettings(density = Density.LARGE))
        repeat(6) { press(RIGHT) }
        focused("Max")
        shot("2-inicio-5-apps")
    }

    @Test fun ajustes() {
        show(Section.SETTINGS)
        rule.onNode(hasContentDescription("Apps por fila 6") and isFocused()).assertExists()
        shot("9-ajustes")
        press(RIGHT)
        assertEquals("◀ ▶ cambian el valor en la misma fila", Density.COMPACT, settings.density)
        press(DOWN)
        focused("Pluto TV")
        press(OK, RIGHT, RIGHT)
        focused("Pluto TV")
        assertEquals(listOf("Twitch", "TikTok", "Pluto TV"), order.drop(6).take(3).map { it.label })
        assertEquals("las favoritas no se tocan", names.take(6), order.take(6).map { it.label })
        shot("9-ajustes-mover")
        press(LEFT, LEFT, LEFT)
        assertEquals("Pluto TV", order[6].label)
        press(DOWN)
        focused("Pluto TV")
        press(OK, DOWN)
        focused("Ciudad")
        press(UP)
        focused("Pluto TV")
        repeat(20) { press(RIGHT) }
        focused("Seis")
        press(OK, LEFT, OK)
        assertEquals("Seis", order[order.lastIndex - 1].label)
        shot("9-ajustes-final")
    }

    @Test fun ocultarYMostrar() {
        show(Section.SETTINGS)
        press(DOWN)
        rule.onRoot().performKeyInput { keyDown(androidx.compose.ui.input.key.Key(OK.toLong() shl 32)); advanceEventTime(3_000) }
        rule.waitForIdle()
        rule.onRoot().performKeyInput { keyUp(androidx.compose.ui.input.key.Key(OK.toLong() shl 32)) }
        rule.waitForIdle()
        assertEquals("mantener OK oculta una, no también la siguiente", listOf("Pluto TV"), hidden.map { it.label })
        focused("Twitch")
        repeat(20) { press(RIGHT) }
        focused("Pluto TV")
        shot("9-ajustes-ocultas")
        press(OK)
        assertTrue(hidden.isEmpty())
    }

    @Test fun moverDesdeElInicio() {
        grab = "app.12"
        show(Section.SETTINGS)
        focused("VLC")
        press(LEFT)
        assertEquals("VLC", order[11].label)
        back()
        press(LEFT)
        assertEquals("ya no se mueve", "VLC", order[11].label)
    }

    @Test fun ajustesDeAbajo() {
        look = laguna
        show(Section.SETTINGS)
        press(DOWN, DOWN)
        focused("Ciudad")
        press(OK)
        rule.onNode(hasSetTextAction() and isFocused()).assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Cartag")
        rule.waitForIdle()
        shot("9-ajustes-ciudad")
        back()
        focused("Ciudad")
        press(RIGHT)
        press(UP, DOWN, RIGHT)
        shot("9-ajustes-tema")
        rule.onNodeWithContentDescription("Pepi").performClick()
        rule.waitForIdle()
        shot("9-ajustes-desvincular")
        rule.onNodeWithContentDescription("¿Desvincular a Pepi?").performClick()
        rule.waitForIdle()
        assertEquals("olvidar b", calls.last())
        focused("Vincular otro")
        press(OK)
        assertEquals("vincular", calls.last())
        press(RIGHT)
        rule.onNodeWithContentDescription("Alto contraste").performClick()
        rule.waitForIdle()
        assertTrue(settings.highContrast)
    }

    private fun back() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private val laguna = theme(false, "#06263f", "#0b5a78", "#0f6e68", card = "#570c0a18", text = "#f6f7ff", muted = "#c3d3dc", accent = "#6fe3f2")

    private fun theme(light: Boolean, vararg colors: String, card: String, text: String, muted: String, accent: String) = PhoneTheme.parse(
        JSONObject("""{"nombre":"Prueba","claro":$light,"fondo":{"tipo":"difuminado","colores":${org.json.JSONArray(colors.toList())},"direccion":"diagonal"},"tarjeta":"$card","texto":"$text","tenue":"$muted","linea":"#2effffff","acento":"$accent","sobreAcento":"${if (light) "#ffffff" else "#10131a"}","esquinas":24,"tamano":100}"""),
    )

    private fun tour(prefix: String) {
        shot("$prefix-inicio")
        rule.runOnIdle { below = true }
        rule.waitForIdle()
        shot("$prefix-abajo")
        listOf(Section.SCENES, Section.SEARCH, Section.SETTINGS).forEach {
            rule.runOnIdle { section = it }
            rule.waitForIdle()
            shot("$prefix-${it.name.lowercase()}")
        }
        rule.runOnIdle { menu = true }
        rule.waitForIdle()
        shot("$prefix-panel")
    }

    @Test fun temaDelCelular() {
        look = laguna
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        tour("t")
    }

    @Test fun temaClaroDelCelular() {
        look = theme(true, "#f3ede1", card = "#fffaf1", text = "#2b2418", muted = "#74654f", accent = "#9a4708")
        show(Section.HOME)
        tour("u")
    }

    @Test fun textoGrandeYClaro() {
        show(Section.HOME, UserSettings(theme = ThemeMode.LIGHT, largeText = true, highContrast = true))
        tour("c")
    }

    @Test fun vincular() {
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12)) {
                Backdrop(Art(null, Color(0xFF0A2BD6)))
                LinkPhoneScreen(first = true) {}
            }
        }
        rule.waitForIdle()
        rule.onNode(androidx.compose.ui.test.hasAnyDescendant(androidx.compose.ui.test.hasText("Usar sin celular")) and isFocused(), useUnmergedTree = true).assertExists()
        shot("10-vincular")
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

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
import com.jhonatan.tvos.ui.edit.EditScreen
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
    private var row by mutableStateOf(false)
    private var menu by mutableStateOf(false)
    private var look: PhoneTheme? = null
    private val phones = listOf(
        PhoneRow("a", "Mi 9T", Profile("p", "Jhonatan", 0), "Laguna", true, 1),
        PhoneRow("b", "Redmi", Profile("q", "Pepi", 4), "Cerezo", false, System.currentTimeMillis() - 2 * 3_600_000),
    )
    private var art by mutableStateOf(Art(null, Color(0xFF0A2BD6)))

    private fun banner(color: Int) = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.asImageBitmap()

    /** Imagen de prueba con forma de paisaje o de carátula. */
    private fun picture(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        val c = android.graphics.Canvas(it)
        c.drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFFF7B267.toInt(), 0xFF5A3560.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        c.drawCircle(w * 0.65f, h * 0.4f, h * 0.16f, android.graphics.Paint().apply { color = 0xFFFFE3A6.toInt() })
    }.asImageBitmap()

    private fun show(start: Section, set: UserSettings = UserSettings(), hero: Hero = Hero(items, true)) {
        settings = set
        section = start
        val profile = Profile("p", "Jhonatan", 0, settings)
        val weather = WeatherNow(19, 2, "Bogotá", 9, 20, sunset = 0, sunrise = 23 * 60)
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(settings, 12, look)) {
                val theme = look
                if (theme != null && section != Section.HOME) ThemeBackdrop(theme, null) else Backdrop(art)
                if (theme == null && section != Section.HOME) Box(Modifier.fillMaxSize().background(LocalTv.current.bg.copy(alpha = 0.75f)))
                DeckFrame(
                    section, menu, menu, profile, true, { menu = it },
                    { section = it; calls += it.name; menu = false },
                ) {
                    when (section) {
                        Section.APPS -> AppsScreen(apps, inputs, settings.density, { calls += it.label }, { calls += it.label }, { calls += "editar ${it.label}" }, { row = true; section = Section.HOME })
                        Section.SEARCH -> SearchScreen(apps, hero.items, true, { calls += it.label }, { calls += it.title }, { menu = true })
                        Section.SCENES -> ScenesScreen(
                            settings, 15,
                            { settings = settings.copy(activeScene = it) },
                            { id, s -> settings = settings.copy(activeScene = id, scenes = settings.scenes + (id to s)) },
                        )
                        Section.SETTINGS -> SettingsScreen(
                            settings, apps.take(settings.density.columns), 3, phones, { settings = it(settings) },
                            SettingsActions({ calls += "ordenar" }, { calls += "vincular" }, { calls += "olvidar $it" }),
                        )
                        else -> HomeScreen(
                            apps, settings.density.columns, hero, art.image == null || art.wide, false, 0, row, { row = it }, profile, weather, {},
                            { calls += it.label }, { calls += it.title }, { calls += "editar ${it.label}" }, { section = Section.APPS },
                        )
                    }
                    if (section != Section.HOME && section != Section.APPS) StatusPill(weather, profile)
                }
                if (section == Section.CONTROL) ControlCenter(profile, { section = Section.HOME })
            }
        }
        rule.waitForIdle()
    }

    private fun press(vararg keys: Int) = keys.forEach { k ->
        rule.onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key(k.toLong() shl 32)) }
        rule.waitForIdle()
    }

    private fun focused(name: String) = rule.onNode(hasContentDescription(name) and isFocused()).assertExists("$name no tiene el foco")

    private fun shot(name: String) {
        val file = File("build/capturas/$name.png").apply { parentFile!!.mkdirs() }
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun inicio() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        focused("YouTube")
        shot("1-inicio")
        press(OK, RIGHT, OK)
        assertEquals(listOf("YouTube", "Netflix"), calls)
        press(UP)
        focused(items[0].title)
        shot("1-inicio-titulo")
        press(RIGHT, OK)
        assertEquals(items[1].title, calls.last())
        press(UP)
        focused(items[1].title)
    }

    @Test fun continuarViendo() {
        art = Art(picture(600, 900), Color(0xFF6B2A3A))
        show(Section.HOME)
        shot("5-imagen-vertical")
        press(DOWN)
        focused(items[0].title)
        press(RIGHT)
        shot("2-continuar-viendo")
        press(OK)
        assertEquals(items[1].title, calls.last())
        press(DOWN)
        assertEquals(Section.APPS, section)
        focused("Pluto TV")
        press(UP, UP)
        assertEquals(Section.HOME, section)
        focused(items[0].title)
        press(UP)
        focused("YouTube")
    }

    @Test fun menu() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        press(RIGHT, LEFT)
        assertFalse("volver a la primera no abre el menú", menu)
        press(LEFT)
        assertTrue(menu)
        focused("Inicio")
        shot("4-menu")
        press(RIGHT)
        assertFalse(menu)
        focused("YouTube")
        press(LEFT, DOWN, OK)
        assertEquals(Section.APPS, section)
        focused("Pluto TV")
        press(LEFT, UP, UP, OK)
        assertEquals("el foco no sale del menú y sube hasta Buscar", Section.SEARCH, section)
    }

    @Test fun apps() {
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.APPS)
        focused("Pluto TV")
        press(DOWN)
        focused("VLC")
        shot("3-apps")
        press(DOWN, DOWN)
        focused("Tres")
        press(DOWN, RIGHT)
        shot("3-apps-final")
        press(UP, UP, UP)
        press(OK)
        assertTrue(calls.toString(), calls.last() in names.take(6))
    }

    @Test fun buscar() {
        show(Section.SEARCH)
        rule.onNode(hasSetTextAction()).performTextInput("pl")
        rule.waitForIdle()
        shot("6-buscar")
        press(DOWN)
        focused("Pluto TV")
        press(OK, LEFT)
        assertEquals("Pluto TV", calls.last())
        assertTrue(menu)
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
        press(LEFT)
        assertTrue(menu)
    }

    @Test fun control() {
        show(Section.CONTROL)
        shot("8-control")
        press(DOWN)
        focused("Temporizador")
        press(LEFT, DOWN, DOWN)
        focused("Apagar TV")
        press(DOWN, UP, UP, UP, UP, UP)
        rule.onNode(hasContentDescription("Volumen", substring = true) and isFocused()).assertExists()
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
        focused("Inicio y apps")
        shot("9-ajustes")
        press(DOWN, RIGHT)
        assertEquals("◀ ▶ cambian el valor en la misma fila", Density.COMPACT, settings.density)
        press(LEFT, LEFT, LEFT)
        assertEquals(Density.LARGE, settings.density)
        assertFalse("en el primer valor no abre el menú", menu)
        shot("9-ajustes-opcion")
        press(DOWN, OK)
        assertEquals("ordenar", calls.last())
        press(DOWN, OK)
        assertTrue(settings.highContrast)
        press(OK, UP, UP, UP)
        focused("Inicio y apps")
        press(DOWN)
        back()
        focused("Inicio y apps")
        press(RIGHT, DOWN, DOWN, OK)
        shot("9-ajustes-clima")
        back()
        focused("Elegir la ciudad")
        press(UP, UP, RIGHT, RIGHT, DOWN)
        focused("Wi-Fi")
        press(DOWN, DOWN, DOWN)
        focused("Memoria")
        shot("9-ajustes-tv")
        press(LEFT)
        focused("Wi-Fi")
        press(LEFT)
        assertTrue(menu)
    }

    @Test fun celulares() {
        look = laguna
        show(Section.SETTINGS)
        press(RIGHT, RIGHT, DOWN)
        focused("Vincular otro celular")
        shot("9-ajustes-celulares")
        press(OK)
        assertEquals("vincular", calls.last())
        press(DOWN, OK)
        focused("Jhonatan")
        shot("9-ajustes-desvincular")
        back()
        focused("Vincular otro celular")
        press(DOWN, OK, DOWN, OK)
        assertEquals("olvidar b", calls.last())
        focused("Vincular otro celular")
        press(UP)
        focused("Celulares")
    }

    private fun back() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private val laguna = theme(false, "#06263f", "#0b5a78", "#0f6e68", card = "#570c0a18", text = "#f6f7ff", muted = "#c3d3dc", accent = "#6fe3f2")

    private fun theme(light: Boolean, vararg colors: String, card: String, text: String, muted: String, accent: String) = PhoneTheme.parse(
        JSONObject("""{"nombre":"Prueba","claro":$light,"fondo":{"tipo":"difuminado","colores":${org.json.JSONArray(colors.toList())},"direccion":"diagonal"},"tarjeta":"$card","texto":"$text","tenue":"$muted","linea":"#2effffff","acento":"$accent","sobreAcento":"${if (light) "#ffffff" else "#10131a"}","esquinas":24,"tamano":100}"""),
    )

    @Test fun temaDelCelular() {
        look = laguna
        art = Art(picture(1280, 720), Color.Gray)
        show(Section.HOME)
        shot("t-inicio")
        press(LEFT)
        shot("t-menu")
        listOf(Section.APPS, Section.SCENES, Section.SEARCH, Section.SETTINGS, Section.CONTROL).forEach {
            rule.runOnIdle { section = it; menu = false }
            rule.waitForIdle()
            shot("t-${it.name.lowercase()}")
        }
    }

    @Test fun temaClaroDelCelular() {
        look = theme(true, "#f3ede1", card = "#fffaf1", text = "#2b2418", muted = "#74654f", accent = "#9a4708")
        show(Section.SETTINGS)
        shot("u-ajustes")
        listOf(Section.APPS, Section.SCENES, Section.HOME).forEach {
            rule.runOnIdle { section = it }
            rule.waitForIdle()
            shot("u-${it.name.lowercase()}")
        }
    }

    @Test fun textoGrandeYClaro() {
        show(Section.HOME, UserSettings(theme = ThemeMode.LIGHT, largeText = true, highContrast = true))
        shot("c-inicio")
        press(DOWN)
        shot("c-continuar")
        listOf(Section.APPS, Section.SCENES, Section.SETTINGS, Section.CONTROL).forEach {
            rule.runOnIdle { section = it }
            rule.waitForIdle()
            shot("c-${it.name.lowercase()}")
        }
        rule.runOnIdle { section = Section.SCENES; menu = true }
        rule.waitForIdle()
        shot("c-menu")
    }

    @Test fun sinNadaPendiente() {
        show(Section.HOME, hero = Hero(emptyList(), true))
        shot("1-inicio-vacio")
        press(DOWN)
        assertEquals(Section.APPS, section)
        press(UP, UP)
        assertEquals(Section.HOME, section)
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

    @Test fun edicion() {
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(UserSettings(), 12)) {
                EditScreen(apps, emptyList(), Density.COMPACT, "app.1", { _, _ -> }, {}, {}, {})
            }
        }
        rule.waitForIdle()
        shot("6-editar")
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

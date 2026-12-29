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
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.jhonatan.tvos.data.Density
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
import com.jhonatan.tvos.ui.deck.DeckCard
import com.jhonatan.tvos.ui.deck.DeckFrame
import com.jhonatan.tvos.ui.deck.Section
import com.jhonatan.tvos.ui.edit.EditScreen
import com.jhonatan.tvos.ui.home.Hero
import com.jhonatan.tvos.ui.home.HomeScreen
import com.jhonatan.tvos.ui.scenes.ScenesScreen
import com.jhonatan.tvos.ui.settings.AppearanceScreen
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.tvColors
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.foundation.layout.fillMaxSize

/** Las pantallas a 960 × 540 dp, como en una TV, manejadas con las flechas del mando. Deja capturas en build/capturas. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "es-rCO-w960dp-h540dp-land-television-xhdpi-keyshidden-dpad", application = android.app.Application::class)
class DeckTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val names = listOf("YouTube", "Netflix", "Disney+", "Prime Video", "Max", "Spotify", "Pluto TV", "Twitch", "TikTok", "Plex", "Kodi", "Viki", "VLC", "Play Store", "Películas y TV", "Archivos")
    private val hues = listOf(0xFFFF0033, 0xFF141414, 0xFF0B2A6B, 0xFF1399FF, 0xFF0A2BD6, 0xFF1ED760, 0xFF111111, 0xFF9146FF)
    private val apps = names.mapIndexed { i, n -> TvApp("app.$i", n, icon(hues[i % hues.size].toInt()), Color(hues[i % hues.size]), video = i < 4) }
    private val inputs = listOf(TvInput("h1", "HDMI 1"), TvInput("h2", "HDMI 2"))
    private val items = listOf(
        ShelfItem(1, "app.4", "Película de ejemplo", null, null, null, 0.7f, 38),
        ShelfItem(2, "app.1", "Serie de ejemplo con un título bastante más largo", "Temporada 1", null, null, 0.2f, 40),
    )
    private val calls = ArrayList<String>()
    private var settings by mutableStateOf(UserSettings())
    private var section by mutableStateOf(Section.HOME)

    private fun icon(color: Int) = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.asImageBitmap()

    private fun show(start: Section, set: UserSettings = UserSettings(), hero: Hero = Hero(items, true), search: Int = 0) {
        settings = set
        section = start
        rule.setContent {
            CompositionLocalProvider(LocalTv provides tvColors(settings, 12)) {
                DeckFrame(
                    section, Profile("p", "Jhonatan", 0, settings), true, null, { calls += "perfil" }, { section = it; calls += it.name }, {}, {},
                ) {
                    when (section) {
                        Section.APPS -> AppsScreen(apps, apps.take(4), inputs, settings.density, search, { calls += it.label }, { calls += it.label }, {})
                        Section.SCENES -> ScenesScreen(
                            settings, 15, inputs,
                            { settings = settings.copy(activeScene = it) },
                            { id, s -> settings = settings.copy(activeScene = id, scenes = settings.scenes + (id to s)) }, {},
                        )
                        Section.SETTINGS -> DeckCard(Modifier.fillMaxSize()) { AppearanceScreen(settings, { settings = it(settings) }, {}, {}, {}, {}, {}) }
                        else -> HomeScreen(
                            apps, apps.take(4), inputs, hero, false, 0, "Jhonatan",
                            WeatherNow(19, 2, "Bogotá", 9, 20, sunset = 0, sunrise = 23 * 60),
                            { calls += it.label }, { calls += it.title }, { calls += it.label }, { calls += "editar ${it.label}" },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun press(vararg keys: Int) = keys.forEach { k ->
        rule.onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key(k.toLong() shl 32)) }
        rule.waitForIdle()
    }

    private fun focused(name: String) = rule.onNodeWithContentDescription(name).assertIsFocused()

    private fun shot(name: String) {
        val file = File("build/capturas/$name.png").apply { parentFile!!.mkdirs() }
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun inicio() {
        show(Section.HOME)
        focused("YouTube")
        shot("1-inicio")
        press(OK)
        press(RIGHT, DOWN, OK)
        assertEquals(listOf("YouTube", "Spotify"), calls)
        press(LEFT, LEFT, OK)
        assertEquals("Película de ejemplo", calls.last())
        press(LEFT, OK)
        assertEquals(items[1].title, calls.last())
        shot("1-inicio-tarjeta")
    }

    @Test fun gruposDelInicio() {
        show(Section.HOME)
        press(UP, RIGHT, DOWN, OK)
        assertEquals("HDMI 1", calls.last())
        press(UP, LEFT, LEFT)
        shot("1-inicio-peliculas")
    }

    @Test fun secciones() {
        show(Section.HOME)
        press(DOWN, DOWN)
        focused("Inicio")
        press(RIGHT)
        focused("Apps")
        shot("1-inicio-secciones")
        press(OK)
        focused("YouTube")
        assertEquals(Section.APPS, section)
    }

    @Test fun apps() {
        show(Section.APPS)
        press(RIGHT, RIGHT)
        focused("Disney+")
        shot("2-apps")
        press(DOWN, DOWN, DOWN)
        focused("Apps")
        press(UP, OK)
        assertEquals(1, calls.size)
    }

    @Test fun escenas() {
        show(Section.SCENES)
        focused("Tarde")
        press(OK)
        assertEquals(SceneId.AFTERNOON, settings.activeScene)
        shot("3-escenas")
        press(RIGHT, LEFT, LEFT)
        assertEquals(70, settings.scene(SceneId.AFTERNOON).brightness)
        shot("3-escenas-barra")
        press(DOWN, DOWN, DOWN, LEFT, LEFT, LEFT, LEFT)
        press(OK)
        shot("3-escenas-botones")
    }

    @Test fun ajustes() {
        show(Section.SETTINGS)
        shot("4-ajustes")
    }

    @Test fun textoGrandeYClaro() {
        show(Section.HOME, UserSettings(theme = ThemeMode.LIGHT, largeText = true, highContrast = true))
        shot("5-claro-grande")
        rule.runOnIdle { section = Section.SCENES }
        rule.waitForIdle()
        shot("5-claro-grande-escenas")
    }

    @Test fun sinNadaPendiente() {
        show(Section.HOME, hero = Hero(emptyList(), true))
        shot("1-inicio-vacio")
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

package com.jhonatan.tvos

import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.jhonatan.tvos.data.AppIcons
import com.jhonatan.tvos.data.AppRepository
import com.jhonatan.tvos.data.ProfileStore
import com.jhonatan.tvos.system.TvOsAccessibilityService
import com.jhonatan.tvos.system.TvPointer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** El puntero del móvil sobre la app entera, y lo que decide al pulsar en otras. */
@Suppress("DEPRECATION")
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29, 34], qualifiers = "es-rCO-w960dp-h540dp-land-television-xhdpi-keyshidden-dpad")
class PointerTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun TvPointer.goTo(at: ComposeRect) = move((at.center.x - x).toInt(), (at.center.y - y).toInt())

    @Test fun enfocaYPulsaEnTvOs() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).grantPermissions("${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val store = ProfileStore(app)
        runBlocking { store.use("Jhonatan", null, null, 0, emptySet()); store.completeOnboarding() }
        val pointer = TvPointer(Robolectric.buildService(TvOsAccessibilityService::class.java).get())
        ActivityScenario.launch(MainActivity::class.java).use {
            fun bounds(name: String) = rule.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInWindow
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Abrir el menú").fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
            rule.runOnUiThread { assertTrue("TV-Os recibe el puntero", MainActivity.onTop() != null) }
            // El panel se abre pulsando el perfil.
            val pill = bounds("Abrir el menú")
            rule.runOnUiThread { pointer.goTo(pill); assertEquals("tvos", pointer.click()) }
            rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Escenas").fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
            val at = bounds("Escenas")
            rule.runOnUiThread { assertTrue(pointer.goTo(at)) }
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Escenas").assertIsFocused()
            rule.runOnUiThread { assertEquals("tvos", pointer.click()) }
            rule.waitUntil(5_000) { rule.onAllNodesWithText("Noche").fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
            val slider = bounds("Brillo 100")
            rule.runOnUiThread { pointer.goTo(slider); assertEquals("tvos", pointer.click()) }
            rule.waitUntil(5_000) { runBlocking { store.state.first() }.active!!.settings.scenes.isNotEmpty() }
            rule.runOnUiThread { pointer.hide() }
        }
    }

    private fun node(box: Rect, click: Boolean = false, scroll: Boolean = false, vararg inside: AccessibilityNodeInfo) = AccessibilityNodeInfo.obtain().apply {
        setBoundsInScreen(box)
        isClickable = click
        isScrollable = scroll
        isEnabled = true
        isVisibleToUser = true
        inside.forEach { shadowOf(this).addChild(it) }
    }

    @Test fun eligeElElementoMasPequeno() {
        val button = node(Rect(100, 100, 200, 160), click = true)
        val row = node(Rect(0, 80, 1000, 300), click = true, scroll = true, button)
        val root = node(Rect(0, 0, 1920, 1080), click = true, scroll = false, row)
        fun box(n: AccessibilityNodeInfo?) = n?.let { Rect().also(it::getBoundsInScreen) }
        assertEquals(Rect(100, 100, 200, 160), box(TvPointer.target(root, 150, 120)))
        assertEquals(Rect(0, 80, 1000, 300), box(TvPointer.target(root, 600, 120)))
        assertNull("la pantalla entera no cuenta", TvPointer.target(root, 1500, 900))
        assertEquals(Rect(0, 80, 1000, 300), box(TvPointer.target(root, 150, 120, scroll = true)))
    }

    @Test fun ocultaSoloLoTecnicoDelFabricante() {
        val pm = ApplicationProvider.getApplicationContext<android.app.Application>().packageManager
        fun hidden(pkg: String, label: String, system: Boolean) = AppRepository.isTechnical(pm, ResolveInfo().apply {
            nonLocalizedLabel = label
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "Main"
                applicationInfo = ApplicationInfo().apply { packageName = pkg; flags = if (system) ApplicationInfo.FLAG_SYSTEM else 0 }
            }
        })
        assertTrue(hidden("com.mstar.netplayer", "com.mstar.netplayer", true))
        assertTrue(hidden("com.otra", "com.otra.cosa.Main", true))
        assertTrue(hidden("com.otra", "Disclaimer Customization", true))
        assertFalse(hidden("com.android.vending", "Play Store", true))
        assertFalse(hidden("com.xiaomi.reloj", "Reloj", true))
        assertFalse("lo instaló el usuario", hidden("com.mstar.algo", "com.mstar.algo", false))
    }

    @Test fun iconosAntiguosSinMarcoBlanco() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        fun draw(what: (Canvas, Paint) -> Unit) = BitmapDrawable(app.resources, Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also { what(Canvas(it), Paint(Paint.ANTI_ALIAS_FLAG)) })
        val rounded = AppIcons.square(draw { c, p -> p.color = Color.YELLOW; c.drawRoundRect(20f, 20f, 180f, 180f, 30f, 30f, p) }, 168)
        assertEquals(Color.YELLOW, rounded.getPixel(1, 1))
        assertEquals(Color.YELLOW, rounded.getPixel(84, 1))
        val loose = AppIcons.square(draw { c, p -> p.color = Color.RED; c.drawRect(90f, 20f, 110f, 180f, p) }, 168)
        assertEquals(Color.WHITE, loose.getPixel(1, 1))
        assertEquals(Color.RED, loose.getPixel(84, 84))
    }
}

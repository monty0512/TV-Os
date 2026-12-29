package com.jhonatan.tvos

import android.app.Application
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import com.jhonatan.tvos.system.OverlayPanel
import com.jhonatan.tvos.system.TvOsAccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowWindowManagerImpl
import org.robolectric.shadow.api.Shadow
import java.time.Duration

/** El panel encima de una app se dibuja y se cierra sin abrir ninguna pantalla de TV-Os: la app no se deja. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], application = Application::class, qualifiers = "w960dp-h540dp-land-television-xhdpi")
class OverlayTest {
    private val service = Robolectric.buildService(TvOsAccessibilityService::class.java).create().get()
    private val windows get() = Shadow.extract<ShadowWindowManagerImpl>(service.getSystemService(WindowManager::class.java)).views
    private fun idle(ms: Long = 50) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun nextStarted() = shadowOf(service.application).nextStartedActivity

    @Test fun abreYCierraSinSalirDeLaApp() {
        val panel = OverlayPanel(service)
        panel.toggle("com.netflix.ninja")
        idle()
        val view = windows.single() as View
        view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        idle()
        assertTrue("Atrás lo cierra", windows.isEmpty())
        panel.toggle(null)
        idle()
        assertEquals(1, windows.size)
        panel.toggle(null)
        idle()
        assertTrue(windows.isEmpty())
        assertNull(nextStarted())
    }

    @Test fun mantenerElBotonDeInicioNoSaleDeLaApp() {
        val onKey = TvOsAccessibilityService::class.java.getDeclaredMethod("onKeyEvent", KeyEvent::class.java).apply { isAccessible = true }
        fun key(action: Int, code: Int = KeyEvent.KEYCODE_HOME) = onKey.invoke(service, KeyEvent(action, code))
        assertEquals("el sistema no recibe el botón", true, key(KeyEvent.ACTION_DOWN))
        idle(700)
        assertEquals("se abre al mantener, antes de soltar", 1, windows.size)
        assertEquals(true, key(KeyEvent.ACTION_UP))
        idle()
        assertEquals("al soltar sigue abierto", 1, windows.size)
        assertNull("no se abre ninguna pantalla", nextStarted())
        assertTrue("no se pide ir al Inicio", shadowOf(service).globalActionsPerformed.isEmpty())
        key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SETTINGS)
        key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SETTINGS)
        idle()
        assertTrue("SET lo cierra", windows.isEmpty())
        assertNull(nextStarted())
    }

    @Test fun alCambiarElVolumenSeDejanDeLeerLasTeclasUnRato() {
        TvOsAccessibilityService::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(service)
        val audio = service.getSystemService(android.media.AudioManager::class.java)
        fun change(level: Int) {
            audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, level, 0)
            service.contentResolver.notifyChange(android.provider.Settings.System.CONTENT_URI, null)
            idle()
        }
        fun reads() = service.reading
        assertTrue(reads())
        service.contentResolver.notifyChange(android.provider.Settings.System.CONTENT_URI, null)
        idle()
        assertTrue("otro ajuste no lo pausa", reads())
        change(4)
        assertEquals(false, reads())
        idle(4_000)
        change(6)
        idle(4_000)
        assertEquals("cada paso alarga la pausa", false, reads())
        idle(1_500)
        assertTrue("después se vuelven a leer", reads())
    }

    @Test fun losAvisosDelSistemaNoCuentanComoApp() {
        val pm = shadowOf(service.packageManager)
        listOf("com.netflix.ninja", "com.android.systemui").forEach { pm.addActivityIfNotPresent(android.content.ComponentName(it, "$it.Main")) }
        fun window(app: String, name: String) = service.onAccessibilityEvent(
            android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply { packageName = app; className = name },
        )
        window("com.netflix.ninja", "com.netflix.ninja.Main")
        assertEquals("com.netflix.ninja", service.front)
        window("com.android.systemui", "com.android.systemui.Main")
        window("com.mitv.volumen", "android.app.Dialog")
        assertEquals("com.netflix.ninja", service.front)
    }
}

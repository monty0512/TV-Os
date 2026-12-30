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

    @Test fun mantenerElVolumenCorreALaPrimera() {
        var late = false // el registro viene retrasado
        val pending = mutableListOf<String>()
        lateinit var hold: com.jhonatan.tvos.system.VolumeHold
        hold = com.jhonatan.tvos.system.VolumeHold(service, android.os.Handler(Looper.getMainLooper())) { if (late) pending += it else hold.onLine(it) }
        val audio = service.getSystemService(android.media.AudioManager::class.java)
        fun level() = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        // Líneas como las del MiTV.
        fun key(code: Int, down: Boolean, repeat: Int = 0) = hold.onLine("interceptKeyTi keyCode=$code down=$down repeatCount=$repeat keyguardOn=false canceled=false").also { idle(1) }
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 5, 0)
        hold.onLine("otra cosa de WindowManager")
        assertEquals(false, hold.works)
        key(24, true)
        idle(145)
        key(24, true)
        idle(100)
        key(24, false)
        idle(1_000)
        assertEquals("un toque no suma nada", 5, level())
        key(24, true)
        idle(600)
        assertTrue("mantener sube", level() >= 8)
        key(24, false)
        val top = level()
        idle(1_000)
        assertEquals("al soltar para", top, level())
        key(25, true)
        idle(600)
        key(25, false)
        assertTrue("mantener baja", level() < top)
        val now = level()
        key(24, true)
        key(24, true, 1)
        idle(1_000)
        assertEquals("si la TV repite, no se duplica", now, level())
        assertTrue(hold.works)
        // Se pierde la línea de soltar: para con otra tecla, con otro toque o en el tope.
        fun stopped(why: String) = level().let { idle(1_000); assertEquals(why, it, level()) }
        fun lost() { audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 2, 0); key(24, true); idle(600); assertTrue("corre", level() > 2) }
        lost(); key(20, true); stopped("otra tecla lo para")
        lost(); key(24, true); key(24, false); stopped("otro toque lo para")
        lost(); idle(5_000)
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 2, 0); stopped("el tope lo para")
        // El registro se retrasa mientras se mantiene: no da pasos a ciegas, y al ponerse al día ya sabe que se soltó.
        lost(); late = true; idle(100)
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 2, 0); stopped("retrasado, espera")
        assertEquals(1, pending.size)
        late = false; key(24, false); hold.onLine(pending.single()); stopped("ya se había soltado")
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

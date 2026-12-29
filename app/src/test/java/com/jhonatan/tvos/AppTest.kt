package com.jhonatan.tvos

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.jhonatan.tvos.data.ProfileStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** La app entera: arranca con un perfil guardado, enseña las apps instaladas, cambia de sección y guarda la escena. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29, 34], qualifiers = "es-rCO-w960dp-h540dp-land-television-xhdpi-keyshidden-dpad")
class AppTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Suppress("DEPRECATION")
    @Test fun arrancaYGuardaLaEscena() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = ApplicationInfo().apply { packageName = "com.uno"; name = "Uno"; nonLocalizedLabel = "Uno" }
        shadowOf(context.packageManager).apply {
            installPackage(PackageInfo().apply { packageName = "com.uno"; applicationInfo = info })
            addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
                ResolveInfo().apply {
                    nonLocalizedLabel = "Uno"
                    activityInfo = ActivityInfo().apply { packageName = "com.uno"; name = "Main"; applicationInfo = info }
                },
            )
        }
        // Android se lo concede a la propia app al instalarla; el simulador no.
        shadowOf(context as android.app.Application).grantPermissions("${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val store = ProfileStore(context)
        runBlocking {
            store.add(com.jhonatan.tvos.data.Profile("j", "Jhonatan", 0))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Uno").fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Uno").assertIsFocused()
            // Sin salir del Inicio: nueva persona, con su tema, y queda usando la TV.
            press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER)
            rule.onNodeWithContentDescription("Nombre").assertIsFocused()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            rule.onNode(hasSetTextAction()).performTextInput("Ana")
            press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
            rule.onNodeWithContentDescription("Tema").assertIsFocused()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            rule.onNodeWithContentDescription("Medianoche").assertIsFocused()
            press(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_CENTER)
            rule.onNodeWithContentDescription("Tema").assertIsFocused()
            press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT)
            rule.onNodeWithContentDescription("Crear").assertIsFocused()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            rule.waitUntil(5_000) { runBlocking { store.state.first() }.active?.name == "Ana" }
            assertEquals("sky", runBlocking { store.state.first() }.active?.settings?.pick?.one)
            rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Crear").fetchSemanticsNodes().isEmpty() }
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Uno").assertIsFocused()
            // Temas: editar una copia, descartarla y no quedarse sin foco.
            press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT)
            rule.onNodeWithContentDescription("Temas").assertIsFocused()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            rule.onNodeWithContentDescription("Cielo").assertIsFocused()
            rule.onRoot().performKeyInput { keyDown(Key.DirectionCenter); advanceEventTime(1_500) }
            rule.waitForIdle()
            rule.onRoot().performKeyInput { keyUp(Key.DirectionCenter) }
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Nombre").assertIsFocused()
            it.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Cielo").assertIsFocused()
            it.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Uno").assertIsFocused()
            // Desde el panel encima de otra app se llega a ajustar una escena.
            val go = MainActivity.goIntent(context, MainActivity.GO_SCENE + "NIGHT")
            it.onActivity { a -> org.robolectric.util.ReflectionHelpers.callInstanceMethod<Unit>(a, "onNewIntent", org.robolectric.util.ReflectionHelpers.ClassParameter.from(Intent::class.java, go)) }
            rule.waitUntil(5_000) { rule.onAllNodesWithText("Noche").fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
            rule.waitUntil(5_000) { runBlocking { store.state.first() }.active?.settings?.activeScene != null }
        }
        assertEquals(2, runBlocking { store.state.first() }.profiles.size)
    }

    private fun press(vararg keys: Int) = keys.forEach { k ->
        rule.onRoot().performKeyInput { pressKey(Key(k.toLong() shl 32)) }
        rule.waitForIdle()
    }
}

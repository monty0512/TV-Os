package com.jhonatan.tvos.system

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.jhonatan.tvos.ui.controlcenter.QuickPanel

/**
 * Panel dibujado encima de la app abierta. Es una ventana del servicio de accesibilidad, no una pantalla nueva:
 * la app de debajo no pasa a segundo plano. Solo existe mientras está abierto, así no gasta memoria.
 */
class OverlayPanel(private val service: AccessibilityService) {
    private var shown: Host? = null

    fun toggle(front: String?) = if (shown != null) close() else open(front)

    private fun open(front: String?) {
        val windows = service.getSystemService(WindowManager::class.java) ?: return
        val host = Host(service, ::close)
        host.addView(ComposeView(service).apply { setContent { QuickPanel(front, ::close) } })
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        )
        runCatching { windows.addView(host, params) }
            .onSuccess {
                shown = host
                host.start()
                Log.i("TvOs", "panel encima de ${front ?: "?"}")
            }
            // Nunca se sale de la app para enseñarlo.
            .onFailure { Log.w("TvOs", "panel: ${it.javaClass.simpleName} ${it.message}") }
    }

    fun close() {
        val host = shown ?: return
        shown = null
        host.stop()
        runCatching { service.getSystemService(WindowManager::class.java)?.removeView(host) }
    }

    /** Lo que Compose espera encontrar alrededor cuando no hay una actividad. */
    private class Host(context: Context, close: () -> Unit) : FrameLayout(context), SavedStateRegistryOwner, OnBackPressedDispatcherOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = saved.savedStateRegistry
        override val onBackPressedDispatcher = OnBackPressedDispatcher(close)

        init {
            saved.performRestore(null)
            setViewTreeLifecycleOwner(this)
            setViewTreeSavedStateRegistryOwner(this)
            setViewTreeOnBackPressedDispatcherOwner(this)
            isFocusableInTouchMode = true
            descendantFocusability = FOCUS_AFTER_DESCENDANTS
        }

        fun start() {
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) onBackPressedDispatcher.onBackPressed()
            return true
        }
    }
}

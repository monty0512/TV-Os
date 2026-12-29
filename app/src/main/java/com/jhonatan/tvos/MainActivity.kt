package com.jhonatan.tvos

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jhonatan.tvos.link.TvDeckLink
import com.jhonatan.tvos.ui.TvOsRoot

class MainActivity : ComponentActivity() {

    /** Se incrementa cada vez que se pulsa Inicio estando ya en TV-Os. */
    private var homeEvents by mutableIntStateOf(0)

    /**
     * Se incrementa con la pulsación larga de Inicio, si la TV la envía como "todas las apps"
     * (config_longPressOnHomeBehavior = 1). Depende del firmware; si no llega, se usa el botón ≡.
     */
    private var controlCenterEvents by mutableIntStateOf(0)

    /** false mientras otra app ocupa la pantalla. */
    private var foreground by mutableStateOf(true)

    /** Se incrementa cuando Android pide memoria con TV-Os en segundo plano. */
    private var trimEvents by mutableIntStateOf(0)

    /** Se incrementa al pulsar ≡ con TV-Os ya en pantalla: abre o cierra el Centro de control. */
    private var controlCenterToggles by mutableIntStateOf(0)

    /** Sección que pidió el móvil; el número distingue dos peticiones iguales. */
    private var sectionRequest by mutableStateOf<Pair<Int, String>?>(null)

    private fun section(intent: Intent?): Boolean {
        val name = intent?.takeIf { it.action == ACTION_SECTION }?.getStringExtra(EXTRA_SECTION) ?: return false
        sectionRequest = (sectionRequest?.first ?: 0) + 1 to name
        return true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action.isControlCenter()) controlCenterEvents++
        section(intent)
        TvDeckLink.start(this)
        setContent { TvOsRoot(homeEvents, controlCenterEvents, controlCenterToggles, foreground, trimEvents, sectionRequest) }
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        isVisible = true
    }

    override fun onResume() {
        super.onResume()
        resumed = this
    }

    override fun onPause() {
        super.onPause()
        if (resumed === this) resumed = null
    }

    override fun onStop() {
        super.onStop()
        foreground = false
        isVisible = false
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!foreground && level >= TRIM_MEMORY_BACKGROUND) trimEvents++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        when {
            intent.action.isControlCenter() && intent.getBooleanExtra(EXTRA_TOGGLE, false) -> controlCenterToggles++
            intent.action.isControlCenter() -> controlCenterEvents++
            section(intent) -> Unit
            else -> homeEvents++
        }
    }

    private fun String?.isControlCenter() = this == Intent.ACTION_ALL_APPS || this == ACTION_CONTROL_CENTER

    companion object {
        /** Lo envía el servicio de accesibilidad al pulsar ≡ en cualquier app. */
        const val ACTION_CONTROL_CENTER = "com.jhonatan.tvos.CONTROL_CENTER"
        /** Lo envía el enlace con el móvil para abrir una sección. */
        const val ACTION_SECTION = "com.jhonatan.tvos.SECTION"
        const val EXTRA_SECTION = "section"
        const val EXTRA_TOGGLE = "toggle"

        private var resumed: MainActivity? = null

        /** TV-Os si es lo que recibe las teclas ahora mismo; null si hay otra app o ventana encima. Solo en el hilo principal. */
        fun onTop(): MainActivity? = resumed?.takeIf { it.hasWindowFocus() }

        /** true mientras TV-Os está en pantalla (lo consulta el servicio de accesibilidad). */
        @Volatile
        var isVisible = false
            private set
    }
}

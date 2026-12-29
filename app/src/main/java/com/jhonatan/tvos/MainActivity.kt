package com.jhonatan.tvos

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    /** Lo que se pidió en el panel encima de otra app: el número cambia aunque se repita el sitio. */
    private var go by mutableStateOf(0 to "")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action.isControlCenter()) controlCenterEvents++
        openGo(intent)
        setContent { TvOsRoot(homeEvents, controlCenterEvents, controlCenterToggles, foreground, trimEvents, go) }
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        isVisible = true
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
            openGo(intent) -> Unit
            intent.action.isControlCenter() && intent.getBooleanExtra(EXTRA_TOGGLE, false) -> controlCenterToggles++
            intent.action.isControlCenter() -> controlCenterEvents++
            else -> homeEvents++
        }
    }

    private fun openGo(intent: Intent?): Boolean {
        val where = intent?.takeIf { it.action == ACTION_GO }?.getStringExtra(EXTRA_WHERE) ?: return false
        go = go.first + 1 to where
        return true
    }

    private fun String?.isControlCenter() = this == Intent.ACTION_ALL_APPS || this == ACTION_CONTROL_CENTER

    companion object {
        /** Lo envía el servicio de accesibilidad al mantener ≡ con TV-Os en pantalla. */
        const val ACTION_CONTROL_CENTER = "com.jhonatan.tvos.CONTROL_CENTER"
        const val EXTRA_TOGGLE = "toggle"

        private const val ACTION_GO = "com.jhonatan.tvos.GO"
        private const val EXTRA_WHERE = "where"
        const val GO_APPS = "APPS"
        /** Seguido de la escena que se ajusta. */
        const val GO_SCENE = "SCENE:"
        /** Seguido de quién se edita; sin nadie, una persona nueva. */
        const val GO_PERSON = "PERSON:"

        /** Abre TV-Os en una sección (su nombre) o en uno de los sitios de arriba. */
        fun goIntent(context: Context, where: String): Intent =
            Intent(context, MainActivity::class.java).setAction(ACTION_GO).putExtra(EXTRA_WHERE, where).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** true mientras TV-Os está en pantalla (lo consulta el servicio de accesibilidad). */
        @Volatile
        var isVisible = false
            private set
    }
}

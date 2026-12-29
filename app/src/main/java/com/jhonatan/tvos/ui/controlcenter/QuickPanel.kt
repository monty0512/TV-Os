package com.jhonatan.tvos.ui.controlcenter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.jhonatan.tvos.MainActivity
import com.jhonatan.tvos.data.AppRepository
import com.jhonatan.tvos.data.ProfileStore
import com.jhonatan.tvos.data.TvApp
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.colorsAt
import com.jhonatan.tvos.system.Inputs
import com.jhonatan.tvos.system.Volume
import com.jhonatan.tvos.ui.deck.label
import com.jhonatan.tvos.ui.theme.LocalTv
import com.jhonatan.tvos.ui.theme.tvColors
import java.util.Calendar
import kotlinx.coroutines.launch

/** Favoritas que caben, dejando sitio al Inicio. */
private const val MAX_APPS = 7

/** El panel encima de otra app: lee lo suyo al abrirse, sin depender de que TV-Os esté en pantalla. */
@Composable
fun QuickPanel(front: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { ProfileStore(context.applicationContext) }
    val repo = remember { AppRepository(context.applicationContext) }
    val state by store.state.collectAsState(initial = null)
    var apps by remember { mutableStateOf<List<TvApp>>(emptyList()) }
    val s = state ?: return
    val settings = s.active?.settings ?: UserSettings()
    LaunchedEffect(settings.favorites, settings.order, settings.hidden) {
        apps = repo.loadSome((settings.favorites?.ifEmpty { null } ?: settings.order).filter { it !in settings.hidden }, minOf(MAX_APPS, settings.density.columns))
    }
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val over = remember(front) { front?.let(repo::label) }
    /** Lo que se hace en TV-Os: aquí sí se deja la app, porque se pidió. */
    fun go(where: String) {
        onClose()
        runCatching { context.startActivity(MainActivity.goIntent(context, where)) }
    }
    CompositionLocalProvider(LocalTv provides tvColors(settings, hour, s.active?.colorsAt(hour))) {
        ControlCenter(
            PanelInfo(s.profiles, s.active, apps, remember { Inputs.list(context) }, section = null, over = over),
            PanelActions(
                onPerson = { scope.launch { store.setActive(it.id) } },
                onEditPerson = { go(MainActivity.GO_PERSON + it.id) },
                onNewPerson = { go(MainActivity.GO_PERSON) },
                onScene = { id ->
                    scope.launch { store.updateActive { it.copy(activeScene = id) } }
                    val volume = id?.let { settings.scene(it).volume } ?: -1
                    if (volume >= 0) Volume.setPercent(context, volume)
                },
                onAdjustScene = { go(MainActivity.GO_SCENE + it.name) },
                onSection = { go(it.name) },
                onApp = { app ->
                    onClose()
                    if (app.packageName != front) repo.launchIntent(app.packageName)?.let { runCatching { context.startActivity(it) } }
                },
                onAllApps = { go(MainActivity.GO_APPS) },
                onInput = {
                    onClose()
                    Inputs.open(context, it)
                },
                onClose = onClose,
            ),
        )
    }
}

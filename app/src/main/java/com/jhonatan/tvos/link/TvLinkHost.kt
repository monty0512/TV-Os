package com.jhonatan.tvos.link

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.jhonatan.tvos.MainActivity
import com.jhonatan.tvos.data.AppIcons
import com.jhonatan.tvos.data.AppRepository
import com.jhonatan.tvos.data.Density
import com.jhonatan.tvos.data.Backgrounds
import com.jhonatan.tvos.data.Images
import com.jhonatan.tvos.data.PhoneLook
import com.jhonatan.tvos.data.PhotoKind
import com.jhonatan.tvos.data.ProfileStore
import com.jhonatan.tvos.data.Scene
import com.jhonatan.tvos.data.SceneId
import com.jhonatan.tvos.data.ShelfItem
import com.jhonatan.tvos.data.UserSettings
import com.jhonatan.tvos.data.TvContentRepository
import com.jhonatan.tvos.system.Inputs
import com.jhonatan.tvos.system.Power
import com.jhonatan.tvos.system.SleepTimer
import com.jhonatan.tvos.system.TvOsAccessibilityService
import com.jhonatan.tvos.system.Volume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/** Cumple lo que pide el móvil con lo que TV-Os ya sabe hacer. Se llama desde los hilos del servidor. */
class TvLinkHost(private val context: Context, override val tvId: String) : LinkHost {
    private val pm = context.packageManager
    private val store = ProfileStore(context)
    private val content = TvContentRepository(context)
    private val repo = AppRepository(context)
    private val audio = context.getSystemService(AudioManager::class.java)

    private var shelf: List<ShelfItem> = emptyList()
    private var shelfAt = 0L

    override val tvName: String
        get() = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL

    override fun state(phone: LinkedPhone): JSONObject {
        val active = profilesNow().active
        return JSONObject()
            .put(
                "volumen",
                JSONObject().put("nivel", audio.getStreamVolume(MUSIC)).put("maximo", audio.getStreamMaxVolume(MUSIC)).put("silencio", audio.isStreamMute(MUSIC)),
            )
            // Solo dice si suena algo: Android no da el título ni la pausa sin acceso a notificaciones.
            .put("sonando", audio.isMusicActive)
            .put("temporizador", SleepTimer.remainingMinutes(context))
            .put("temporizadorMaximo", SleepTimer.MAX_MIN)
            .put("perfil", if (active == null) JSONObject.NULL else JSONObject().put("id", active.id).put("nombre", active.name))
            .put("miPerfilActivo", active != null && active.id == phone.profileId)
            .put("enInicio", MainActivity.isVisible)
            .put("favoritasVisibles", (active?.settings?.density ?: Density.MEDIUM).columns)
            .put("salvapantallas", TvOsAccessibilityService.dreaming)
            .put("escena", active?.takeIf { it.id == phone.profileId }?.settings?.activeScene?.let(::sceneName) ?: JSONObject.NULL)
            .put("apps", appsVersion(launchable()))
            .put("puede", JSONObject().put("apagar", Power.isAvailable(context)).put("puntero", Power.isAvailable(context)).put("cerrar", Power.isAvailable(context)).put("viendo", content.hasPermission()).put("activo", true).put("tema", true).put("foto", true))
    }

    private fun launchable(): List<ResolveInfo> {
        val seen = HashSet<String>()
        return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .filter { it.activityInfo.packageName != context.packageName && seen.add(it.activityInfo.packageName) && !AppRepository.isTechnical(pm, it) }
    }

    private fun updated(packageName: String): Long =
        try { pm.getPackageInfo(packageName, 0).lastUpdateTime } catch (_: PackageManager.NameNotFoundException) { 0L }

    /** Cambia al instalar, actualizar o quitar una app. */
    private fun appsVersion(apps: List<ResolveInfo>): String =
        LinkIdentity.sha256(apps.map { "${it.activityInfo.packageName}:${updated(it.activityInfo.packageName)}" }.sorted().joinToString().toByteArray()).take(16)

    override fun apps(): JSONObject {
        val found = launchable()
        val list = found
            .map { r ->
                val app = r.activityInfo
                JSONObject().put("paquete", app.packageName).put("nombre", r.loadLabel(pm).toString())
                    .put("sistema", app.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0)
                    .put("icono", updated(app.packageName).toString())
            }
            .sortedBy { it.getString("nombre").lowercase() }
        return JSONObject().put("version", appsVersion(found)).put("apps", JSONArray(list))
    }

    /** Solo de las apps de la lista: el móvil no puede preguntar por cualquier paquete. */
    override fun icon(packageName: String): ByteArray? =
        if (isListed(packageName)) AppIcons.png(context, packageName, ICON_PX) else null

    private fun isListed(packageName: String) = launchable().any { it.activityInfo.packageName == packageName }

    @Synchronized
    private fun shelfNow(): List<ShelfItem> {
        val now = SystemClock.elapsedRealtime()
        if (shelfAt == 0L || now - shelfAt > SHELF_MS) {
            shelf = runBlocking { content.watchNext() }.take(MAX_WATCHING)
            shelfAt = now
        }
        return shelf
    }

    override fun watching() = JSONArray(
        shelfNow().map {
            JSONObject().put("id", it.id).put("paquete", it.packageName).put("titulo", it.title).put("subtitulo", it.subtitle ?: "")
                .put("progreso", it.progress?.toDouble() ?: JSONObject.NULL).put("imagen", it.imageUri != null)
        },
    )

    override fun picture(id: Long): ByteArray? =
        shelfNow().firstOrNull { it.id == id }?.imageUri?.let { Images.jpeg(context, it, 960, 540) }

    override fun inputs() = JSONArray(Inputs.list(context).map { JSONObject().put("id", it.id).put("nombre", it.label) })

    private fun profilesNow() = runBlocking { store.state.first() }

    override fun profiles() = JSONArray(profilesNow().profiles.map { JSONObject().put("id", it.id).put("nombre", it.name) })

    private fun start(intent: Intent?): Boolean =
        intent != null && runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    override fun openApp(packageName: String) = isListed(packageName) && start(repo.launchIntent(packageName))

    override fun openWatching(id: Long): Boolean {
        val item = shelfNow().firstOrNull { it.id == id } ?: return false
        return start(TvContentRepository.openIntent(item)) || start(repo.launchIntent(item.packageName))
    }

    override fun openInput(id: String) = Inputs.list(context).firstOrNull { it.id == id }?.let { Inputs.open(context, it) } ?: false

    override fun openScreen(name: String): Boolean = when (name) {
        "inicio" -> start(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        "centro" -> start(Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_CONTROL_CENTER))
        "apps", "escenas" -> start(Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SECTION).putExtra(MainActivity.EXTRA_SECTION, name))
        else -> false
    }

    override fun setVolume(level: Int): Boolean = runCatching {
        audio.setStreamVolume(MUSIC, level.coerceIn(0, audio.getStreamMaxVolume(MUSIC)), AudioManager.FLAG_SHOW_UI)
    }.isSuccess

    override fun setMuted(muted: Boolean): Boolean = runCatching {
        audio.adjustStreamVolume(MUSIC, if (muted) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
    }.isSuccess

    override fun setSleep(minutes: Int): Boolean {
        if (minutes > 0 && !Power.isAvailable(context)) return false
        SleepTimer.set(context, minutes)
        return true
    }

    override fun scenes(): JSONObject {
        val s = profilesNow().active?.settings ?: UserSettings()
        val list = SCENES.map { (id, scene) ->
            val v = s.scene(scene)
            JSONObject().put("id", id).put("brillo", v.brightness).put("calidez", v.warmth).put("volumen", if (v.volume < 0) JSONObject.NULL else v.volume)
        }
        return JSONObject().put("activa", s.activeScene?.let(::sceneName) ?: JSONObject.NULL).put("escenas", JSONArray(list))
    }

    override fun setScene(id: String, brightness: Int?, warmth: Int?, volume: Int?): Boolean {
        val scene = SCENES[id]
        if (scene == null && id.isNotEmpty()) return false
        // El filtro de imagen lo pinta el servicio de accesibilidad; sin él la escena no tendría efecto.
        if (scene != null && !Power.isAvailable(context)) return false
        val settings = profilesNow().active?.settings ?: return false
        val changed = scene?.let {
            val old = settings.scene(it)
            Scene((brightness ?: old.brightness).coerceIn(Scene.MIN_BRIGHTNESS, 100), warmth ?: old.warmth, volume ?: old.volume)
        }
        runBlocking { store.updateActive { s -> s.copy(activeScene = scene, scenes = if (scene != null && changed != null) s.scenes + (scene to changed) else s.scenes) } }
        if (changed != null && changed.volume >= 0) Volume.setPercent(context, changed.volume)
        return true
    }

    override fun useProfile(id: String): Boolean {
        if (profilesNow().profiles.none { it.id == id }) return false
        runBlocking { store.setActive(id) }
        return true
    }

    private fun sceneName(id: SceneId) = SCENES.entries.first { it.value == id }.key

    override fun use(phone: LinkedPhone, name: String, favorites: List<String>?, at: Long, claimed: Set<String>): JSONObject {
        val now = System.currentTimeMillis()
        // Un reloj adelantado en el móvil no debe ganar para siempre.
        val used = runBlocking { store.use(name, phone.profileId, favorites, at.coerceAtMost(now), claimed) }
        val p = used.profile
        return JSONObject()
            .put("perfil", JSONObject().put("id", p.id).put("nombre", p.name))
            .put("ahora", now)
            .put("favoritas", JSONArray(p.favoriteApps))
            .put("cuando", p.favoritesAt)
            .put("nuevo", used.isNew)
            .put("guardados", JSONArray(if (used.isNew) used.state.profiles.filter { it.id != p.id && it.id !in claimed && it.name.isNotBlank() }.map { it.name } else emptyList<String>()))
    }

    override fun setTheme(profileId: String, look: PhoneLook): List<String>? {
        if (profilesNow().profiles.none { it.id == profileId }) return null
        runBlocking { store.setLook(profileId, look) }
        Backgrounds.keepThemePhotos(context, profilesNow().profiles.flatMapTo(HashSet()) { it.look?.photos.orEmpty() })
        return look.photos.filterNot { Backgrounds.themePhoto(context, it).exists() }
    }

    override fun themePhoto(sha: String, jpeg: ByteArray): Boolean {
        // Solo las que pidió la TV: así no se llena el disco.
        val wanted = profilesNow().profiles.any { sha in it.look?.photos.orEmpty() }
        return wanted && Backgrounds.saveThemePhoto(context, sha, jpeg).also { if (it) _photos.value++ }
    }

    override fun setPhoto(profileId: String, jpeg: ByteArray): Boolean {
        if (jpeg.isEmpty()) Backgrounds.delete(context, PhotoKind.AVATAR, profileId)
        else if (!runCatching { Backgrounds.save(context, PhotoKind.AVATAR, profileId, jpeg) }.getOrDefault(false)) return false
        runBlocking { store.setAvatar(profileId, if (jpeg.isEmpty()) 0 else System.currentTimeMillis()) }
        return true
    }

    override fun powerOff() = Power.turnOff(context)

    override fun pointer(x: Int, y: Int, wheel: Int, click: Boolean): String? = TvOsAccessibilityService.pointer { p ->
        if (p.move(x, y) && p.scroll(wheel)) { if (click) p.click() else "" } else null
    }

    override fun closeApp(packageName: String) = isListed(packageName) && TvOsAccessibilityService.close(packageName)

    companion object {
        /** Sube cuando llega la foto de un tema: la pantalla la carga entonces. */
        private val _photos = MutableStateFlow(0)
        val photos: StateFlow<Int> = _photos

        private val SCENES = linkedMapOf("dia" to SceneId.DAY, "tarde" to SceneId.AFTERNOON, "noche" to SceneId.NIGHT)
        private const val MUSIC = AudioManager.STREAM_MUSIC
        private const val ICON_PX = 192
        private const val MAX_WATCHING = 20
        private const val SHELF_MS = 15_000L
    }
}

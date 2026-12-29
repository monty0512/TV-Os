package com.jhonatan.tvos.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.UUID

data class Profile(
    val id: String,
    val name: String,
    /** Índice en [com.jhonatan.tvos.ui.theme.ProfileColors]. */
    val color: Int,
    val settings: UserSettings = UserSettings(),
    /** Momento en que se cambió el fondo enviado desde el móvil; 0 = sin fondo. */
    val backgroundVersion: Long = 0,
    /** Momento en que se cambió la foto de perfil enviada desde el móvil; 0 = inicial con color. */
    val avatarVersion: Long = 0,
    /** Tema que tiene puesto en su móvil; null = todavía no ha llegado. */
    val look: PhoneLook? = null,
    /** Cuántas de las primeras apps son favoritas y cuándo cambiaron; 0 = nunca se unieron con las del móvil. */
    val favorites: Int = FAVORITES,
    val favoritesAt: Long = 0,
) {
    val favoriteApps: List<String> get() = settings.order.take(favorites)

    /** Ajustes nuevos. Si la barra crece y estaba llena, las que entran también son favoritas, aquí y en el móvil. */
    fun adjusted(next: UserSettings, now: Long): Profile {
        val shown = next.density.columns
        val grows = shown > settings.density.columns && favorites in settings.density.columns until shown
        return if (!grows) copy(settings = next)
        else copy(settings = next, favorites = shown, favoritesAt = if (favoritesAt == 0L) 0 else now)
    }
}

/** Favoritas de un perfil nuevo. Cuántas se ven en el Inicio lo dice [Density.columns]. */
const val FAVORITES = 6

/** Resultado de [ProfilesState.used]. */
data class Used(val state: ProfilesState, val profile: Profile, val isNew: Boolean)

data class ProfilesState(
    val profiles: List<Profile>,
    val activeId: String?,
    /** false hasta vincular un móvil o elegir usar la TV sin él. */
    val onboarded: Boolean,
) {
    val active: Profile? get() = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()

    /**
     * Alguien usa la TV desde su móvil. Su perfil es [mine]; si aún no tiene, el que se llame igual
     * (así recupera lo suyo al vincular de nuevo), el que quedó sin nombre, o uno nuevo.
     */
    fun used(name: String, mine: String?, favorites: List<String>?, at: Long, claimed: Set<String>): Used {
        val found = profiles.firstOrNull { it.id == mine }
            ?: profiles.filter { sameName(it.name, name) }.let { same -> same.firstOrNull { it.id !in claimed } ?: same.firstOrNull() }
            ?: profiles.firstOrNull { it.name.isBlank() && it.id !in claimed }
        val base = found ?: Profile(UUID.randomUUID().toString(), name, profiles.size % PROFILE_COLORS)
        val next = base.copy(name = name).let { if (favorites == null) it else it.withFavorites(favorites, at) }
        val all = if (found == null) profiles + next else profiles.map { if (it.id == next.id) next else it }
        return Used(copy(profiles = all, activeId = next.id, onboarded = true), next, found == null)
    }

    private fun Profile.withFavorites(list: List<String>, at: Long): Profile {
        val joined = when {
            // La primera vez se conservan detrás las que ya tenía la TV.
            favoritesAt == 0L -> (list + favoriteApps).distinct()
            at > favoritesAt -> list.distinct()
            else -> return this
        }
        return copy(settings = settings.copy(order = joined + (settings.order - joined.toSet()), hidden = settings.hidden - joined.toSet()), favorites = joined.size, favoritesAt = at.coerceAtLeast(1))
    }

    companion object {
        const val PROFILE_COLORS = 6

        private fun sameName(a: String, b: String) = a.isNotBlank() && plain(a.trim()) == plain(b.trim())
    }
}

/** Sin mayúsculas ni tildes, para comparar. */
fun plain(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Perfiles y sus ajustes. Todo vive en el equipo; nada se sube a la nube. */
class ProfileStore(private val context: Context) {

    private object Keys {
        val PROFILES = stringPreferencesKey("profiles_json")
        val ACTIVE = stringPreferencesKey("active_profile")
        val ONBOARDED = booleanPreferencesKey("onboarded")

        // Fase 1 (un solo juego de ajustes): se migran al primer perfil.
        val LEGACY_THEME = stringPreferencesKey("theme")
        val LEGACY_ACCENT = intPreferencesKey("accent")
        val LEGACY_DENSITY = stringPreferencesKey("density")
        val LEGACY_LARGE_TEXT = booleanPreferencesKey("large_text")
        val LEGACY_HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val LEGACY_ORDER = stringPreferencesKey("order")
        val LEGACY_HIDDEN = stringSetPreferencesKey("hidden")
    }

    val state: Flow<ProfilesState> = context.dataStore.data.map(::read)

    /** Cambia los ajustes del perfil activo. */
    suspend fun updateActive(transform: (UserSettings) -> UserSettings) = edit { s ->
        val id = s.active?.id ?: return@edit s
        s.copy(profiles = s.profiles.map { if (it.id == id) it.adjusted(transform(it.settings), System.currentTimeMillis()) else it })
    }

    /** Cambia el orden desde la TV. Si toca a las favoritas, desde ahora manda este cambio sobre el del móvil. */
    suspend fun reorder(transform: (UserSettings) -> UserSettings) = edit { s ->
        s.copy(profiles = s.profiles.map { p ->
            if (p.id != s.active?.id) return@map p
            val next = p.copy(settings = transform(p.settings))
            val shown = next.settings.density.columns
            if (next.settings.order.take(shown) == p.settings.order.take(shown)) next
            else next.copy(favorites = maxOf(p.favorites, shown), favoritesAt = if (p.favoritesAt == 0L) 0 else System.currentTimeMillis())
        })
    }

    suspend fun setActive(id: String) = edit { it.copy(activeId = id) }

    /** Ver [ProfilesState.used]. */
    suspend fun use(name: String, mine: String?, favorites: List<String>?, at: Long, claimed: Set<String>): Used {
        lateinit var result: Used
        edit { s -> s.used(name, mine, favorites, at, claimed).also { result = it }.state }
        return result
    }

    suspend fun setLook(id: String, look: PhoneLook) = change(id) { it.copy(look = look) }

    /** version = 0 quita la foto. */
    suspend fun setAvatar(id: String, version: Long) = change(id) { it.copy(avatarVersion = version) }

    /** Termina la primera vez. Sin móvil hace falta un perfil donde guardar: queda sin nombre y lo adopta el primer móvil. */
    suspend fun completeOnboarding() = edit { s ->
        if (s.profiles.isNotEmpty()) s.copy(onboarded = true)
        else Profile(UUID.randomUUID().toString(), "", 0).let { ProfilesState(listOf(it), it.id, onboarded = true) }
    }

    private suspend fun change(id: String, transform: (Profile) -> Profile) = edit { s ->
        s.copy(profiles = s.profiles.map { if (it.id == id) transform(it) else it })
    }

    private suspend fun edit(transform: (ProfilesState) -> ProfilesState) {
        context.dataStore.edit { prefs -> write(prefs, transform(read(prefs))) }
    }

    private fun read(p: Preferences): ProfilesState {
        val json = p[Keys.PROFILES]
        if (json == null) {
            val legacy = readLegacy(p)
            val profiles = if (legacy != null) listOf(Profile("p1", "", 0, legacy)) else emptyList()
            return ProfilesState(profiles, profiles.firstOrNull()?.id, onboarded = false)
        }
        val arr = runCatching { JSONArray(json) }.getOrDefault(JSONArray())
        val profiles = List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Profile(
                id = o.optString("id"),
                name = o.optString("name"),
                color = o.optInt("color", 0),
                backgroundVersion = o.optLong("bgVersion", 0),
                avatarVersion = o.optLong("avatarVersion", 0),
                look = PhoneLook.restore(o.optString("look")),
                favorites = o.optInt("favorites", FAVORITES),
                favoritesAt = o.optLong("favoritesAt", 0),
                settings = UserSettings.fromJson(o.optJSONObject("settings")),
            )
        }
        return ProfilesState(profiles, p[Keys.ACTIVE], p[Keys.ONBOARDED] ?: false)
    }

    private fun write(p: MutablePreferences, s: ProfilesState) {
        val arr = JSONArray()
        s.profiles.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("color", it.color)
                    .put("bgVersion", it.backgroundVersion)
                    .put("avatarVersion", it.avatarVersion)
                    .put("look", it.look?.json ?: "")
                    .put("favorites", it.favorites)
                    .put("favoritesAt", it.favoritesAt)
                    .put("settings", it.settings.toJson()),
            )
        }
        p[Keys.PROFILES] = arr.toString()
        if (s.activeId != null) p[Keys.ACTIVE] = s.activeId else p.remove(Keys.ACTIVE)
        p[Keys.ONBOARDED] = s.onboarded
    }

    private fun readLegacy(p: Preferences): UserSettings? {
        if (p[Keys.LEGACY_THEME] == null && p[Keys.LEGACY_ORDER] == null) return null
        return UserSettings(
            theme = p[Keys.LEGACY_THEME].toEnum(ThemeMode.DARK),
            accent = p[Keys.LEGACY_ACCENT] ?: 0,
            density = p[Keys.LEGACY_DENSITY].toEnum(Density.MEDIUM),
            largeText = p[Keys.LEGACY_LARGE_TEXT] ?: false,
            highContrast = p[Keys.LEGACY_HIGH_CONTRAST] ?: false,
            order = p[Keys.LEGACY_ORDER]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
            hidden = p[Keys.LEGACY_HIDDEN] ?: emptySet(),
        )
    }
}

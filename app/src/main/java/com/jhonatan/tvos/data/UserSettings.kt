package com.jhonatan.tvos.data

import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { DARK, LIGHT, AUTO }

/** Apps por fila. Es también cuántas favoritas se ven en la barra del Inicio. */
enum class Density(val columns: Int) { LARGE(5), MEDIUM(6), COMPACT(7) }

enum class SceneId { DAY, AFTERNOON, NIGHT }

/** Escena de imagen y sonido. El brillo y la calidez son un filtro sobre la imagen: no suben el brillo de la TV. */
data class Scene(
    /** 20..100; 100 = la imagen tal cual. */
    val brightness: Int,
    /** 0..100, de neutro a cálido. */
    val warmth: Int,
    /** 0..100, o -1 si la escena no toca el volumen (hasta que se ajuste). */
    val volume: Int = -1,
) {
    /** Color ARGB del filtro; 0 = sin filtro. */
    fun filter(): Int {
        val dim = (100 - brightness.coerceIn(MIN_BRIGHTNESS, 100)) / 100f * 0.85f
        val warm = warmth.coerceIn(0, 100) / 100f * 0.35f * (1 - dim)
        val alpha = dim + warm
        if (alpha <= 0f) return 0
        fun part(value: Int) = (value * warm / alpha).toInt()
        return ((alpha * 255).toInt() shl 24) or (part(255) shl 16) or (part(120) shl 8)
    }

    companion object {
        /** Por debajo no se vería cómo volver atrás. */
        const val MIN_BRIGHTNESS = 20
    }
}

val DefaultScenes = mapOf(
    SceneId.DAY to Scene(brightness = 100, warmth = 0),
    SceneId.AFTERNOON to Scene(brightness = 80, warmth = 25),
    SceneId.NIGHT to Scene(brightness = 50, warmth = 55),
)

/** Ajustes de un perfil: cada persona ve TV-Os a su manera. */
data class UserSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val accent: Int = 0,
    /** Apps por fila. Hasta la 1.2 era el tamaño de los iconos ("density"): aquel valor no se hereda. */
    val density: Density = Density.MEDIUM,
    val largeText: Boolean = false,
    val highContrast: Boolean = false,
    /** Orden de las apps (nombres de paquete); la primera fila son las favoritas. Las que no estén aquí van al final. */
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val scenes: Map<SceneId, Scene> = DefaultScenes,
    /** null = ninguna escena puesta. */
    val activeScene: SceneId? = null,
    /** Favoritas en su orden; null = nunca se tocaron: las primeras de [order]. Ver [layout]. */
    val favorites: List<String>? = null,
    /** null = nunca se eligió un tema en la TV. */
    val pick: ThemePick? = null,
    val ownThemes: List<Theme> = emptyList(),
) {
    fun scene(id: SceneId): Scene = scenes[id] ?: DefaultScenes.getValue(id)

    fun toJson(): JSONObject = JSONObject()
        .put("theme", theme.name)
        .put("accent", accent)
        .put("columns", density.name)
        .put("largeText", largeText)
        .put("highContrast", highContrast)
        .put("order", JSONArray(order))
        .put("hidden", JSONArray(hidden.toList()))
        .put("activeScene", activeScene?.name ?: "")
        .put("favorites", favorites?.let { JSONArray(it) })
        .put("pick", pick?.toJson())
        .put("ownThemes", JSONArray(ownThemes.map { it.toJson() }))
        .put(
            "scenes",
            JSONObject().also { all ->
                scenes.forEach { (id, s) -> all.put(id.name, JSONObject().put("brightness", s.brightness).put("warmth", s.warmth).put("volume", s.volume)) }
            },
        )

    companion object {
        fun fromJson(o: JSONObject?): UserSettings {
            if (o == null) return UserSettings()
            return UserSettings(
                theme = o.optString("theme").toEnum(ThemeMode.DARK),
                accent = o.optInt("accent", 0),
                density = o.optString("columns").toEnum(Density.MEDIUM),
                largeText = o.optBoolean("largeText", false),
                highContrast = o.optBoolean("highContrast", false),
                order = o.optJSONArray("order").toStringList(),
                hidden = o.optJSONArray("hidden").toStringList().toSet(),
                favorites = o.optJSONArray("favorites")?.toStringList(),
                pick = ThemePick.fromJson(o.optJSONObject("pick")),
                ownThemes = o.optJSONArray("ownThemes")?.let { a -> List(a.length()) { a.optJSONObject(it)?.let(Theme::fromJson) }.filterNotNull() } ?: emptyList(),
                activeScene = SceneId.entries.firstOrNull { it.name == o.optString("activeScene") },
                scenes = DefaultScenes.mapValues { (id, base) ->
                    val s = o.optJSONObject("scenes")?.optJSONObject(id.name)
                    if (s == null) base else Scene(
                        s.optInt("brightness", base.brightness).coerceIn(Scene.MIN_BRIGHTNESS, 100),
                        s.optInt("warmth", base.warmth).coerceIn(0, 100),
                        s.optInt("volume", -1).coerceIn(-1, 100),
                    )
                },
            )
        }
    }
}

internal inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

internal fun JSONArray?.toStringList(): List<String> =
    if (this == null) emptyList() else List(length()) { optString(it) }.filter { it.isNotBlank() }

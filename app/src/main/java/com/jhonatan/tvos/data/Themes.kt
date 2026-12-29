package com.jhonatan.tvos.data

import androidx.annotation.StringRes
import com.jhonatan.tvos.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

enum class ThemeKind { SOLID, GRADIENT, PHOTO }

/** Un tema de la galería o hecho por la persona. Los colores que se pintan los calcula [colors], con las reglas de Phone Deck. */
data class Theme(
    val id: String,
    val name: String = "",
    /** Nombre de los que vienen con TV-Os; 0 = el suyo. */
    @StringRes val label: Int = 0,
    val kind: ThemeKind,
    val accent: Int,
    /** Fondo, tarjetas y texto de un tema sólido. */
    val solid: List<Int> = SOLID,
    val mix: List<Int> = MIX,
    val way: ThemeWay = ThemeWay.DIAGONAL,
    /** Cuánto se notan las tarjetas sobre un difuminado o una foto: negativo aclara, positivo oscurece. */
    val glass: Int = 34,
    val corners: Int = 26,
    val size: Int = 100,
    /** SHA-256 de la foto y los tres colores que la resumen. */
    val photo: String? = null,
    val tones: List<Int> = MIX,
    val blur: Int = 15,
    val dark: Int = 35,
    /** De la foto, solo sus colores: se ve como un difuminado. */
    val onlyTones: Boolean = false,
) {
    private val shown: Theme get() = when {
        kind != ThemeKind.PHOTO -> this
        onlyTones || photo == null -> copy(kind = ThemeKind.GRADIENT, mix = tones)
        else -> this
    }

    private fun parts(): Parts {
        val t = shown
        val solidKind = t.kind == ThemeKind.SOLID
        val base = when (t.kind) {
            ThemeKind.SOLID -> listOf(t.solid[0])
            ThemeKind.GRADIENT -> t.mix
            ThemeKind.PHOTO -> t.tones.map { blend(it, DARK, t.dark / 100f) }
        }
        val cards = if (solidKind) listOf(t.solid[1]) else base.map { blend(it, if (t.glass < 0) WHITE else DARK, abs(t.glass) / 100f) }
        fun worst(x: Int) = (base + cards).minOf { contrast(x, it) }
        return Parts(t, base, cards, if (solidKind) t.solid[2] else if (worst(TEXT_LIGHT) >= worst(TEXT_DARK)) TEXT_LIGHT else TEXT_DARK)
    }

    fun colors(): ThemeColors {
        val (t, base, cards, text) = parts()
        val light = luminance(text) < 0.3
        return ThemeColors(
            name = name,
            light = light,
            colors = base,
            way = t.way,
            photo = t.photo.takeIf { t.kind == ThemeKind.PHOTO },
            blur = t.blur,
            dim = if (t.kind == ThemeKind.PHOTO) t.dark else 0,
            card = when {
                t.kind == ThemeKind.SOLID -> t.solid[1]
                else -> ((abs(t.glass) * 255 / 100) shl 24) or ((if (t.glass < 0) WHITE else DARK) and 0xFFFFFF)
            },
            text = text,
            muted = blend(text, cards[0], 0.28f),
            line = if (light) 0x1F141832 else 0x1FFFFFFF,
            accent = accent,
            onAccent = on(accent),
            corners = corners,
            size = size,
        )
    }

    /** El texto y el color principal se distinguen bien sobre las tarjetas y el fondo. */
    fun readable(): Boolean {
        val (t, _, cards, text) = parts()
        return cards.all { contrast(text, it) >= 4.5 && contrast(accent, it) >= 2.5 } && (t.kind != ThemeKind.SOLID || contrast(text, t.solid[0]) >= 3)
    }

    /** Copia propia para editar. */
    fun own(name: String) = copy(id = "own-" + UUID.randomUUID(), name = name, label = 0)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("kind", kind.name).put("accent", accent)
        .put("solid", JSONArray(solid)).put("mix", JSONArray(mix)).put("way", way.name).put("glass", glass)
        .put("corners", corners).put("size", size).put("photo", photo ?: "").put("tones", JSONArray(tones))
        .put("blur", blur).put("dark", dark).put("onlyTones", onlyTones)

    private data class Parts(val theme: Theme, val base: List<Int>, val cards: List<Int>, val text: Int)

    companion object {
        val SOLID = listOf(0xFF0F1115.toInt(), 0xFF1A1D24.toInt(), 0xFFE8EAF0.toInt())
        val MIX = listOf(0xFF1B2A4E.toInt(), 0xFF5A2F6E.toInt(), 0xFFB0485F.toInt())
        private const val DARK = 0xFF0C0A18.toInt()
        private const val WHITE = -1
        private const val TEXT_LIGHT = 0xFFF6F7FF.toInt()
        private const val TEXT_DARK = 0xFF1D2030.toInt()

        fun fromJson(o: JSONObject): Theme? = runCatching {
            fun three(key: String, base: List<Int>) = o.optJSONArray(key)?.let { a -> List(a.length()) { a.getInt(it) or (0xFF shl 24) } }?.takeIf { it.size == 3 } ?: base
            Theme(
                id = o.getString("id"), name = o.optString("name"), kind = o.optString("kind").toEnum(ThemeKind.SOLID), accent = o.getInt("accent") or (0xFF shl 24),
                solid = three("solid", SOLID), mix = three("mix", MIX), way = o.optString("way").toEnum(ThemeWay.DIAGONAL), glass = o.optInt("glass", 34).coerceIn(-80, 80),
                corners = o.optInt("corners", 26).coerceIn(0, 28), size = o.optInt("size", 100).coerceIn(80, 130), photo = o.optString("photo").takeIf(ThemeColors.SHA::matches),
                tones = three("tones", MIX), blur = o.optInt("blur", 15).coerceIn(0, 100), dark = o.optInt("dark", 35).coerceIn(0, 90), onlyTones = o.optBoolean("onlyTones"),
            )
        }.getOrNull()

        /** Difuminado al azar que siempre se lee bien. */
        fun surprise(random: Random = Random): Theme {
            val hue = random.nextFloat() * 360
            val step = 35 + random.nextFloat() * 45
            return Theme(
                id = "", kind = ThemeKind.GRADIENT, accent = hsl(hue + 180, 0.85f, 0.74f),
                mix = listOf(0.13f, 0.24f, 0.29f).mapIndexed { i, l -> hsl(hue + step * i, 0.6f, l) },
            )
        }
    }
}

enum class ThemeGroup(@StringRes val label: Int) { GRADIENT(R.string.themes_gradient), DARK(R.string.themes_dark), VIVID(R.string.themes_vivid), LIGHT(R.string.themes_light) }

private fun solid(id: String, label: Int, bg: Long, card: Long, text: Long, accent: Long) =
    Theme(id, label = label, kind = ThemeKind.SOLID, solid = listOf(bg.toInt(), card.toInt(), text.toInt()), accent = accent.toInt())

private fun mixed(id: String, label: Int, a: Long, b: Long, c: Long, glass: Int, accent: Long) =
    Theme(id, label = label, kind = ThemeKind.GRADIENT, mix = listOf(a.toInt(), b.toInt(), c.toInt()), glass = glass, accent = accent.toInt())

/** Los 19 de Phone Deck. */
val BuiltInThemes: Map<ThemeGroup, List<Theme>> = mapOf(
    ThemeGroup.GRADIENT to listOf(
        mixed("aurora", R.string.theme_aurora, 0xFF101D42, 0xFF3B2060, 0xFF0F4D50, -10, 0xFF7CE0C3),
        mixed("sunset", R.string.theme_sunset, 0xFF3A1C5C, 0xFF8F3557, 0xFFA8512C, 38, 0xFFFFC56B),
        mixed("lagoon", R.string.theme_lagoon, 0xFF06263F, 0xFF0B5A78, 0xFF0F6E68, 34, 0xFF6FE3F2),
        mixed("forest", R.string.theme_forest, 0xFF0E2A20, 0xFF24563A, 0xFF4F5F26, 34, 0xFFC3E67A),
        mixed("galaxy", R.string.theme_galaxy, 0xFF0D0F33, 0xFF40207A, 0xFF7C2674, 32, 0xFFD2A8FF),
        mixed("ember", R.string.theme_ember, 0xFF1A0D10, 0xFF6A1C22, 0xFF96401A, 36, 0xFFFF9D5C),
        mixed("cherry", R.string.theme_cherry, 0xFF351A3C, 0xFF7D315D, 0xFF984465, 36, 0xFFFFB3CF),
        mixed("dawn", R.string.theme_dawn, 0xFFFFE3C7, 0xFFFFD0D6, 0xFFDCCFF7, -58, 0xFFA82F56),
        mixed("sky", R.string.theme_sky, 0xFFD3E9FF, 0xFFDFE4FF, 0xFFD2F4EC, -58, 0xFF2257C4),
    ),
    ThemeGroup.DARK to listOf(
        solid("midnight", R.string.theme_midnight, 0xFF0F1115, 0xFF1A1D24, 0xFFE8EAF0, 0xFF5B8CFF),
        solid("oled", R.string.theme_oled, 0xFF000000, 0xFF0D0D0F, 0xFFF5F5F7, 0xFFE9E9EE),
        solid("graphite", R.string.theme_graphite, 0xFF1B1C1E, 0xFF28292C, 0xFFEEEEEC, 0xFFEBA65F),
        solid("ocean", R.string.theme_ocean, 0xFF071A26, 0xFF0F2939, 0xFFE4F1F7, 0xFF3ECADD),
        solid("amber", R.string.theme_amber, 0xFF14110C, 0xFF1F1A12, 0xFFF3E9D8, 0xFFF5A524),
    ),
    ThemeGroup.VIVID to listOf(
        solid("neon", R.string.theme_neon, 0xFF0A0713, 0xFF161027, 0xFFF4EEFF, 0xFFFF4FAE),
        solid("arcade", R.string.theme_arcade, 0xFF06110C, 0xFF0D1E16, 0xFFE6FFF2, 0xFF2BFF88),
    ),
    ThemeGroup.LIGHT to listOf(
        solid("light", R.string.theme_light, 0xFFEEF0F4, 0xFFFFFFFF, 0xFF1A1D24, 0xFF2257C4),
        solid("cream", R.string.theme_cream, 0xFFF3EDE1, 0xFFFFFAF1, 0xFF33291C, 0xFFA94C26),
        solid("pastel", R.string.theme_pastel, 0xFFEEE9F8, 0xFFFBF9FF, 0xFF2F2740, 0xFF7152CF),
    ),
)

val DefaultTheme: Theme = BuiltInThemes.getValue(ThemeGroup.DARK).first()

/** Qué tema se ve: siempre el mismo, o uno de día y otro de noche. */
data class ThemePick(val auto: Boolean = false, val one: String = DefaultTheme.id, val day: String = "light", val night: String = DefaultTheme.id) {
    fun at(hour: Int) = if (!auto) one else if (hour in 7..18) day else night
    /** Elegir un tema; con dos, cambia el de noche o el de día. */
    fun with(id: String, night: Boolean) = if (!auto) copy(one = id) else if (night) copy(night = id) else copy(day = id)
    fun toJson(): JSONObject = JSONObject().put("auto", auto).put("one", one).put("day", day).put("night", night)

    companion object {
        fun fromJson(o: JSONObject?): ThemePick? = o?.let { ThemePick(it.optBoolean("auto"), it.optString("one", DefaultTheme.id), it.optString("day", "light"), it.optString("night", DefaultTheme.id)) }
    }
}

/** El tema con ese id entre los que vienen y los de la persona; el de siempre si ya no existe. */
fun themeOf(id: String, own: List<Theme>): Theme = own.firstOrNull { it.id == id } ?: BuiltInThemes.values.firstNotNullOfOrNull { l -> l.firstOrNull { it.id == id } } ?: DefaultTheme

/** El tema de esa hora; null si nunca se eligió uno en la TV. */
fun UserSettings.themeAt(hour: Int): Theme? = pick?.let { themeOf(it.at(hour), ownThemes) }

/** Borra un tema propio; donde estaba puesto vuelve el de siempre. */
fun UserSettings.without(id: String) = copy(
    ownThemes = ownThemes.filter { it.id != id },
    pick = pick?.let { p -> p.copy(one = if (p.one == id) DefaultTheme.id else p.one, day = if (p.day == id) "light" else p.day, night = if (p.night == id) DefaultTheme.id else p.night) },
)

/** Lo que se pinta: el tema elegido o, hasta entonces, el que envió el móvil. null = los colores de antes de los temas. */
fun Profile.colorsAt(hour: Int): ThemeColors? = settings.themeAt(hour)?.colors() ?: look?.at(hour)

// ---- Colores ----

private fun part(c: Int, shift: Int) = (c shr shift) and 0xFF
fun blend(a: Int, b: Int, k: Float): Int {
    fun mix(s: Int) = (part(a, s) * (1 - k) + part(b, s) * k).roundToInt() shl s
    return (0xFF shl 24) or mix(16) or mix(8) or mix(0)
}

private fun luminance(c: Int): Double {
    fun lin(s: Int) = (part(c, s) / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    return 0.2126 * lin(16) + 0.7152 * lin(8) + 0.0722 * lin(0)
}

fun contrast(a: Int, b: Int): Double {
    val x = luminance(a)
    val y = luminance(b)
    return (max(x, y) + 0.05) / (min(x, y) + 0.05)
}

/** Texto casi negro o blanco, lo que se lea mejor encima. */
fun on(c: Int): Int = 0xFF10131A.toInt().let { if (contrast(c, it) >= contrast(c, -1)) it else -1 }

fun hsl(hue: Float, s: Float, l: Float): Int {
    val h = ((hue % 360) + 360) % 360
    val a = s * min(l, 1 - l)
    fun f(n: Int): Int {
        val k = (n + h / 30) % 12
        return ((l - a * max(-1f, minOf(k - 3, 9 - k, 1f))) * 255).roundToInt().coerceIn(0, 255)
    }
    return (0xFF shl 24) or (f(0) shl 16) or (f(8) shl 8) or f(4)
}

/** Tono 0..360, saturación y luz 0..1. */
fun toHsl(c: Int): FloatArray {
    val r = part(c, 16) / 255f
    val g = part(c, 8) / 255f
    val b = part(c, 0) / 255f
    val hi = maxOf(r, g, b)
    val lo = minOf(r, g, b)
    val d = hi - lo
    val l = (hi + lo) / 2
    val h = when {
        d == 0f -> 0f
        hi == r -> ((g - b) / d + 6) % 6
        hi == g -> (b - r) / d + 2
        else -> (r - g) / d + 4
    }
    return floatArrayOf(h * 60 % 360, if (d == 0f) 0f else d / (1 - abs(2 * l - 1)), l)
}

/** Tres colores que resumen una foto (24 × 24 píxeles), uno por tercio, y el más vivo como principal. */
fun photoColors(pixels: IntArray): Pair<List<Int>, Int> {
    val third = pixels.size / 3
    val tones = List(3) { i ->
        val p = pixels.asList().subList(i * third, (i + 1) * third)
        fun avg(s: Int) = p.sumOf { part(it, s) } / third shl s
        (0xFF shl 24) or avg(16) or avg(8) or avg(0)
    }
    var best = 0f
    var accent = DefaultTheme.accent
    for (p in pixels) {
        val (h, s, l) = toHsl(p)
        val score = s * (1 - abs(l - 0.55f))
        if (score > best) {
            best = score
            accent = hsl(h, s.coerceIn(0.55f, 0.9f), 0.72f)
        }
    }
    return tones to accent
}

package com.jhonatan.tvos.data

import org.json.JSONException
import org.json.JSONObject

enum class ThemeWay { DIAGONAL, ACROSS, DOWN, CENTRE }

/** Un tema listo para pintar: colores ya calculados (ARGB). Los de la TV salen de [Theme.colors]. */
data class ThemeColors(
    val name: String,
    val light: Boolean,
    /** Uno (sólido) o tres (difuminado). */
    val colors: List<Int>,
    val way: ThemeWay,
    /** SHA-256 de la foto de fondo, o null. */
    val photo: String?,
    val blur: Int,
    val dim: Int,
    val card: Int,
    val text: Int,
    val muted: Int,
    val line: Int,
    val accent: Int,
    val onAccent: Int,
    val corners: Int,
    val size: Int,
) {
    companion object {
        /** Lanza [JSONException] si falta algo o no tiene la forma acordada. */
        fun parse(o: JSONObject): ThemeColors {
            val back = o.getJSONObject("fondo")
            val colors = back.getJSONArray("colores").let { a -> List(a.length()) { color(a.getString(it)) } }
            if (colors.size != 1 && colors.size != 3) throw JSONException("colores")
            val photo = if (back.optString("tipo") == "foto") back.getString("foto").also { if (!SHA.matches(it)) throw JSONException("foto") } else null
            return ThemeColors(
                name = o.optString("nombre").filterNot(Char::isISOControl).take(40),
                light = o.getBoolean("claro"),
                colors = colors.map { it or (0xFF shl 24) },
                way = when (back.optString("direccion")) {
                    "lados" -> ThemeWay.ACROSS
                    "abajo" -> ThemeWay.DOWN
                    "centro" -> ThemeWay.CENTRE
                    else -> ThemeWay.DIAGONAL
                },
                photo = photo,
                blur = back.optInt("difuminar").coerceIn(0, 100),
                dim = back.optInt("oscurecer").coerceIn(0, 90),
                card = color(o.getString("tarjeta")),
                text = color(o.getString("texto")) or (0xFF shl 24),
                muted = color(o.getString("tenue")),
                line = color(o.getString("linea")),
                accent = color(o.getString("acento")) or (0xFF shl 24),
                onAccent = color(o.getString("sobreAcento")) or (0xFF shl 24),
                corners = o.optInt("esquinas", 26).coerceIn(0, 28),
                size = o.optInt("tamano", 100).coerceIn(80, 140),
            )
        }

        val SHA = Regex("[0-9a-f]{64}")
        private val COLOR = Regex("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")

        /** #rrggbb o #aarrggbb. */
        private fun color(s: String): Int {
            if (!COLOR.matches(s)) throw JSONException("color")
            val v = s.drop(1).toLong(16)
            return (if (s.length == 7) v or 0xFF000000 else v).toInt()
        }
    }
}

/** Tema que envió la app del móvil hasta la 1.4: se sigue viendo hasta que la persona elija otro en la TV. */
data class PhoneLook(val json: String, val auto: Boolean, val day: ThemeColors, val night: ThemeColors) {
    /** De 7 a 19 h el de día, con el reloj de la TV. */
    fun at(hour: Int) = if (hour in 7..18) day else night
    val photos: Set<String> get() = setOfNotNull(day.photo, night.photo)

    companion object {
        fun parse(o: JSONObject): PhoneLook {
            val auto = o.optBoolean("auto")
            val day = ThemeColors.parse(o.getJSONObject(if (auto) "dia" else "tema"))
            return PhoneLook(o.toString(), auto, day, if (auto) ThemeColors.parse(o.getJSONObject("noche")) else day)
        }

        fun restore(json: String): PhoneLook? = if (json.isEmpty()) null else runCatching { parse(JSONObject(json)) }.getOrNull()
    }
}

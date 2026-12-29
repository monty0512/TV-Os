package com.jhonatan.tvos.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.jhonatan.tvos.data.ThemeColors
import com.jhonatan.tvos.data.ThemeMode
import com.jhonatan.tvos.data.ThemeWay
import com.jhonatan.tvos.data.UserSettings
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

val Accents = listOf(
    Color(0xFF5B8CFF), // el azul de Phone Deck
    Color(0xFFF5A524),
    Color(0xFF3ECF8E),
    Color(0xFFB58CFF),
)

/** Colores de avatar de los perfiles. */
val ProfileColors = listOf(
    Color(0xFF0A84FF),
    Color(0xFFBF5AF2),
    Color(0xFFFF9F0A),
    Color(0xFF30D158),
    Color(0xFFFF375F),
    Color(0xFF64D2FF),
)

data class TvColors(
    val isDark: Boolean,
    val bg: Color,
    val fg: Color,
    val fgMuted: Color,
    val tile: Color,
    /** Tarjetas y su borde. */
    val card: Color,
    val line: Color,
    /** Texto sobre el color de acento. */
    val onAccent: Color,
    val tileFocused: Color,
    val tileFocusedFg: Color,
    val accent: Color,
    val focusBorder: Color,
    val borderWidth: Dp,
    val textScale: Float,
    /** Esquinas de paneles y tarjetas. */
    val radius: Dp = 26.dp,
)

/** Los del tema del móvil si ya llegó; si no, los de la TV. */
fun tvColors(s: UserSettings, hour: Int, theme: ThemeColors? = null): TvColors {
    if (theme != null) return phoneColors(theme, s.highContrast)
    val dark = when (s.theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.AUTO -> hour !in 7..18
    }
    val accent = Accents.getOrElse(s.accent) { Accents[0] }
    val fg = if (dark) Color(0xFFE8EAF0) else Color(0xFF1A1D24)
    return TvColors(
        isDark = dark,
        bg = if (dark) Color(0xFF0F1115) else Color(0xFFEEF0F4),
        fg = fg,
        fgMuted = if (s.highContrast) fg else if (dark) Color(0xFFAAB0BE) else Color(0xFF5D6573),
        tile = if (dark) Color(0xFF2B2E36) else Color(0xFFE3E7EE),
        card = if (dark) Color(0xFF1A1D24) else Color(0xFFFFFFFF),
        line = if (dark) Color(0xFF2A2E38) else Color(0xFFD8DDE6),
        onAccent = Color(0xFF0B1020),
        tileFocused = if (dark) Color(0xFF3A3F4B) else Color(0xFFD3DAE6),
        tileFocusedFg = fg,
        accent = accent,
        focusBorder = if (dark) Color.White else Color(0xFF111318),
        borderWidth = if (s.highContrast) 5.dp else 3.dp,
        textScale = if (s.largeText) 1.25f else 1f,
    )
}

private fun phoneColors(p: ThemeColors, highContrast: Boolean): TvColors {
    val fg = Color(p.text)
    val bg = Color(p.colors[p.colors.size / 2])
    // Las tarjetas del móvil dejan ver el fondo; en la TV van también sobre imágenes, así que se mezclan con él.
    val card = Color(p.card).compositeOver(bg)
    return TvColors(
        isDark = !p.light,
        bg = bg,
        fg = fg,
        fgMuted = if (highContrast) fg else Color(p.muted).compositeOver(card),
        tile = fg.copy(alpha = 0.13f).compositeOver(card),
        card = card,
        line = Color(p.line),
        onAccent = Color(p.onAccent),
        tileFocused = fg.copy(alpha = 0.24f).compositeOver(card),
        tileFocusedFg = fg,
        accent = Color(p.accent),
        focusBorder = if (p.light) Color(0xFF111318) else Color.White,
        borderWidth = if (highContrast) 5.dp else 3.dp,
        textScale = p.size / 100f,
        radius = p.corners.dp,
    )
}

/** Fondo del tema, sin su foto. */
fun ThemeColors.brush(): Brush {
    if (colors.size == 1) return SolidColor(Color(colors[0]))
    val stops = arrayOf(0f to Color(colors[0]), 0.52f to Color(colors[1]), 1f to Color(colors[2]))
    if (way == ThemeWay.CENTRE) return Brush.radialGradient(*stops)
    return object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            // Igual que linear-gradient de CSS: 125° en diagonal, 90° a los lados, 180° hacia abajo.
            val angle = Math.toRadians(when (way) { ThemeWay.ACROSS -> 90.0; ThemeWay.DOWN -> 180.0; else -> 125.0 })
            val dx = sin(angle).toFloat()
            val dy = -cos(angle).toFloat()
            val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
            val c = size.center
            return LinearGradientShader(Offset(c.x - dx * half, c.y - dy * half), Offset(c.x + dx * half, c.y + dy * half), stops.map { it.second }, stops.map { it.first })
        }
    }
}

/** Colores para lo que va encima de una imagen: siempre los del tema oscuro. */
fun TvColors.onPicture(): TvColors = if (isDark) copy(fg = Color.White, tileFocusedFg = Color.White) else copy(
    isDark = true, bg = Color(0xFF0F1115), fg = Color.White, fgMuted = if (fgMuted == fg) Color.White else Color(0xFFAAB0BE),
    tile = Color(0xFF2B2E36), card = Color(0xFF1A1D24), line = Color(0xFF2A2E38),
    tileFocused = Color(0xFF3A3F4B), tileFocusedFg = Color.White, focusBorder = Color.White,
)

val LocalTv = staticCompositionLocalOf { tvColors(UserSettings(), 12) }

/** true en equipos con poca memoria: sin sombras ni transiciones de color. */
val LocalReducedEffects = staticCompositionLocalOf { true }

@Composable
fun TvText(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
    color: Color = LocalTv.current.fg,
    maxLines: Int = 1,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(color = color, fontSize = size * LocalTv.current.textScale, fontWeight = weight),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

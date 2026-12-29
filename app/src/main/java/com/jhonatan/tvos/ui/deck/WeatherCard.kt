package com.jhonatan.tvos.ui.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhonatan.tvos.data.Sky
import com.jhonatan.tvos.data.Weather
import com.jhonatan.tvos.data.WeatherNow
import com.jhonatan.tvos.ui.theme.TvText
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** El clima como paisaje, igual que en Phone Deck: la luz sigue la hora de la ciudad. Quieto, para no gastar en la TV. */
@Composable
fun WeatherCard(weather: WeatherNow, minuteOfDay: Int, modifier: Modifier = Modifier) {
    DeckCard(modifier, clip = true) {
        val scene = remember(weather, minuteOfDay) { Landscape(weather, minuteOfDay) }
        Canvas(Modifier.fillMaxSize()) { scene.draw(this) }
        Column(Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = 8.dp), horizontalAlignment = Alignment.End) {
            TvText("${weather.tempC}°", 36.sp, weight = FontWeight.Light, color = Color.White)
            if (weather.min != null && weather.max != null) {
                TvText("${weather.min}°~${weather.max}°", 13.sp, weight = FontWeight.Medium, color = Color.White)
            }
        }
        TvText(
            weather.city, 19.sp, weight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

/** Minuto del día en la ciudad del clima; si no se sabe su zona, el de la TV. */
fun cityMinute(weather: WeatherNow?, nowMillis: Long, tvMinute: Int): Int =
    weather?.utcOffsetSeconds?.let { Math.floorMod(nowMillis / 1000 + it, 86_400L).toInt() / 60 } ?: tvMinute

/** Colores y formas de WeatherScene, de Phone Deck. */
private class Landscape(w: WeatherNow, minute: Int) {
    private val sky = Weather.sky(w.code)
    private val bright = w.code in 0..2
    private val phase = when {
        abs(minute - w.sunrise) < 40 -> Phase.DAWN
        abs(minute - w.sunset) < 45 -> Phase.DUSK
        minute > w.sunrise && minute < w.sunset -> Phase.DAY
        else -> Phase.NIGHT
    }
    private val night = phase == Phase.NIGHT
    private val way = if (night) 0.7f else ((minute - w.sunrise).toFloat() / (w.sunset - w.sunrise).coerceAtLeast(1)).coerceIn(0f, 1f)
    private val orb = Offset(0.32f + way * 0.34f, if (night) 0.26f else 0.58f - sin(way * PI).toFloat() * 0.34f)
    private val clouds = when (w.code) { 0 -> 0; 1 -> 1; 2 -> 3; else -> 6 }

    // Cielo arriba y abajo, montañas lejanas, colinas cercanas y nubes.
    private val c: List<Color> = when (sky) {
        Sky.STORM -> if (night) of(0x11131F, 0x2B2E45, 0x1C1F31, 0x0D0F1A, 0x474B66) else of(0x2A2F45, 0x5A607C, 0x363C54, 0x1D2133, 0x7B829C)
        Sky.RAIN -> if (night) of(0x121A29, 0x2C3A50, 0x1D293B, 0x0E1521, 0x46536A) else of(0x33435A, 0x6F8299, 0x435670, 0x243449, 0x91A0B4)
        Sky.SNOW -> if (night) of(0x1A2338, 0x4A5A78, 0x6C7D99, 0x93A4BD, 0x5D6B86) else of(0x5F7899, 0xA3B6CC, 0x8FA5BF, 0xC6D4E3, 0xC3D0DE)
        Sky.FOG -> if (night) of(0x1B212C, 0x3F4856, 0x2F3744, 0x1A202A, 0x59636F) else of(0x6D7A89, 0xAAB4BE, 0x8693A1, 0x5B6876, 0xC4CCD4)
        else -> when (phase) {
            Phase.NIGHT -> of(0x0A1030, 0x29346C, 0x1A2350, 0x0B1130, 0x3A4473)
            Phase.DAWN -> of(0x41609F, 0xF0B083, 0x7A6A92, 0x3A3D63, 0xF3CDB6)
            Phase.DUSK -> of(0x3B3F7E, 0xEA8B56, 0x6A4672, 0x352848, 0xE7A58C)
            Phase.DAY -> if (bright) of(0x2369BD, 0x83BBEA, 0x4A7FAE, 0x2B6552, 0xF4F8FC) else of(0x4A678E, 0x9FB4CB, 0x5D7A99, 0x33545A, 0xD3DDE8)
        }
    }

    fun draw(d: DrawScope) = with(d) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(0f to c[0], 0.78f to c[1]))
        if (night && bright) STARS.forEachIndexed { i, (x, y) ->
            drawCircle(Color.White.copy(alpha = 0.8f), (if (i % 3 == 0) 1.5f else 1f).dp.toPx(), Offset(w * x / 100, h * y / 100))
        }
        if (bright || (sky == Sky.CLOUDY && !night)) {
            val unit = minOf(w * 0.27f, h * 0.44f) / 104
            val center = Offset(w * orb.x, h * orb.y)
            val fade = if (bright) 1f else 0.35f
            if (night) {
                drawCircle(Color(0xFFF4EFD2), 34 * unit, center, alpha = 0.12f)
                drawCircle(Color(0xFFF4EFD2), 21 * unit, center)
                drawCircle(Color(0xFFD9D2AC), 4 * unit, center + Offset(-6 * unit, -5 * unit))
                drawCircle(Color(0xFFD9D2AC), 3 * unit, center + Offset(7 * unit, 6 * unit))
            } else {
                drawCircle(Color(0xFFFFD76A), 52 * unit, center, alpha = 0.22f * fade)
                drawCircle(Color(0xFFFFDF85), 38 * unit, center, alpha = 0.35f * fade)
                drawCircle(if (phase == Phase.DAY) Color(0xFFFFE07A) else Color(0xFFFFC27A), 25 * unit, center, alpha = fade)
            }
        }
        CLOUDS.take(clouds).forEach { (x, y, k) ->
            val unit = minOf(w * 0.34f, h * 0.52f) * k / 132
            val at = Offset(w * x / 100, h * y / 100 + 13 * unit)
            fun puff(cx: Float, cy: Float, rx: Float, ry: Float) =
                drawOval(c[4], at + Offset((cx - rx) * unit, (cy - ry) * unit), Size(rx * 2 * unit, ry * 2 * unit))
            puff(0f, 0f, 64f, 16f); puff(-24f, -11f, 27f, 19f); puff(13f, -17f, 33f, 25f); puff(38f, -7f, 22f, 14f)
        }
        // Las montañas vienen en una caja de 600 × 180.
        val land = minOf(h * 0.64f, w * 0.42f)
        fun x(v: Float) = v / 600 * w
        fun y(v: Float) = h - land + (v - 120) / 180 * land
        drawPath(
            Path().apply {
                moveTo(x(0f), y(214f))
                listOf(74f to 158f, 132f to 196f, 214f to 126f, 292f to 190f, 366f to 146f, 436f to 198f, 516f to 140f, 600f to 200f, 600f to 301f, 0f to 301f)
                    .forEach { (px, py) -> lineTo(x(px), y(py)) }
                close()
            },
            c[2],
        )
        drawPath(
            Path().apply {
                moveTo(x(0f), y(252f))
                quadraticTo(x(90f), y(206f), x(196f), y(236f))
                quadraticTo(x(302f), y(266f), x(398f), y(226f))
                quadraticTo(x(494f), y(186f), x(600f), y(240f))
                lineTo(x(600f), y(301f)); lineTo(x(0f), y(301f)); close()
            },
            c[3],
        )
        if (sky == Sky.RAIN || sky == Sky.STORM || sky == Sky.SNOW) {
            val step = 22.dp.toPx()
            var row = 0
            var py = 0f
            while (py < h) {
                var px = if (row % 2 == 0) 0f else step / 2
                while (px < w) {
                    if (sky == Sky.SNOW) drawCircle(Color.White.copy(alpha = 0.8f), 1.4.dp.toPx(), Offset(px, py))
                    else drawLine(Color(0x99CFE4FF), Offset(px, py), Offset(px - 2.dp.toPx(), py + 9.dp.toPx()), 1.dp.toPx())
                    px += step
                }
                py += step * 0.8f
                row++
            }
        }
        // Para que las letras blancas se lean.
        drawRect(Brush.verticalGradient(0f to Color(0x57081020), 0.45f to Color(0x0F081020), 1f to Color(0x66081020)))
    }

    private enum class Phase { DAWN, DAY, DUSK, NIGHT }

    private companion object {
        fun of(vararg rgb: Int) = rgb.map { Color(0xFF000000 or it.toLong()) }
        val CLOUDS = listOf(
            Triple(76f, 24f, 1f), Triple(47f, 33f, 0.72f), Triple(24f, 12f, 0.58f),
            Triple(92f, 42f, 0.75f), Triple(8f, 20f, 0.8f), Triple(64f, 40f, 0.95f),
        )
        val STARS = listOf(
            7 to 12, 16 to 34, 23 to 8, 31 to 24, 39 to 11, 44 to 38, 53 to 7, 58 to 28, 78 to 10, 85 to 36, 93 to 16, 97 to 30, 12 to 48, 35 to 46,
        )
    }
}

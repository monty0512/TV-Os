package com.jhonatan.tvos.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** App instalada que se puede abrir desde el Inicio. */
data class TvApp(
    val packageName: String,
    val label: String,
    /**
     * Icono real como cuadrado lleno; la esquina la redondea quien lo pinta.
     * null mientras TV-Os está en segundo plano: se libera para dejar memoria a la app abierta.
     */
    val icon: ImageBitmap?,
    /** Color dominante del icono: fondo de la tarjeta grande cuando no hay imagen. */
    val color: Color,
    /** La app se declara de vídeo. */
    val video: Boolean = false,
)

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    suspend fun loadApps(): List<TvApp> = withContext(Dispatchers.IO) {
        val leanback = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0,
        )
        val launcher = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
        )
        val seen = HashSet<String>()
        (leanback + launcher)
            .filter { it.activityInfo.packageName != context.packageName && seen.add(it.activityInfo.packageName) && !isTechnical(pm, it) }
            .mapNotNull { runCatching { build(it) }.getOrNull() }
            .sortedBy { it.label.lowercase() }
    }

    fun launchIntent(packageName: String): Intent? =
        (pm.getLeanbackLaunchIntentForPackage(packageName) ?: pm.getLaunchIntentForPackage(packageName))
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun build(ri: ResolveInfo): TvApp {
        val info = ri.activityInfo
        val icon = info.loadIcon(pm)
        val square = AppIcons.square(icon, ICON_PX)
        return TvApp(
            packageName = info.packageName,
            label = ri.loadLabel(pm).toString(),
            // 16 bits por píxel: la mitad de memoria; los iconos ya son opacos.
            icon = (square.copy(Bitmap.Config.RGB_565, false) ?: square).asImageBitmap(),
            color = dominantColor(square),
            video = info.applicationInfo.category == ApplicationInfo.CATEGORY_VIDEO,
        )
    }

    /** Media de los píxeles ponderada por saturación y brillo, para evitar fondos grises. */
    private fun dominantColor(icon: Bitmap): Color {
        val small = Bitmap.createScaledBitmap(icon, 24, 24, true)
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var total = 0.0
        val hsv = FloatArray(3)
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val px = small.getPixel(x, y)
            if (android.graphics.Color.alpha(px) < 128) continue
            android.graphics.Color.colorToHSV(px, hsv)
            val w = hsv[1] * hsv[2] + 0.05
            r += android.graphics.Color.red(px) * w
            g += android.graphics.Color.green(px) * w
            b += android.graphics.Color.blue(px) * w
            total += w
        }
        if (total == 0.0) return Color(0xFF2C2C2E)
        return Color((r / total).toInt(), (g / total).toInt(), (b / total).toInt())
    }

    companion object {
        /** com.mstar.netplayer…: un nombre de paquete en vez de un nombre de app. */
        private val RAW_NAME = Regex("[a-z][a-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*){2,}")
        private val TECHNICAL = listOf("com.mstar.", "com.mediatek.", "com.realtek.")

        /** Herramientas del fabricante que vienen con la TV y no son para el usuario. Nunca oculta algo que él instaló. */
        fun isTechnical(pm: PackageManager, r: ResolveInfo): Boolean {
            val app = r.activityInfo
            if (app.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0) return false
            val label = r.loadLabel(pm).toString()
            return TECHNICAL.any(app.packageName::startsWith) || RAW_NAME.matches(label) || label.startsWith("Disclaimer C")
        }

        /** 84 dp a 1080p, el tamaño más grande de Apariencia. */
        private const val ICON_PX = 168
    }
}

fun darken(c: Color, amount: Float) = Color(
    red = c.red * (1 - amount),
    green = c.green * (1 - amount),
    blue = c.blue * (1 - amount),
)

fun lighten(c: Color, amount: Float) = Color(
    red = c.red + (1 - c.red) * amount,
    green = c.green + (1 - c.green) * amount,
    blue = c.blue + (1 - c.blue) * amount,
)

package com.jhonatan.tvos.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** App instalada que se puede abrir desde el Inicio. */
data class TvApp(
    val packageName: String,
    val label: String,
    /**
     * Imagen 16:9 que publica la app para la TV o, si no tiene, su icono sobre su color.
     * null mientras TV-Os está en segundo plano: se libera para dejar memoria a la app abierta.
     */
    val banner: ImageBitmap?,
    /** Color dominante: fondo del Inicio cuando no hay imagen. */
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

    /** Solo algunas, en ese orden y como mucho [max]; las que ya no están se saltan. */
    suspend fun loadSome(packages: List<String>, max: Int): List<TvApp> = withContext(Dispatchers.IO) {
        packages.asSequence().mapNotNull { pkg ->
            listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER).firstNotNullOfOrNull { c -> pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(c).setPackage(pkg), 0).firstOrNull() }
                ?.let { runCatching { build(it) }.getOrNull() }
        }.take(max).toList()
    }

    /** Las que vienen con la TV no se pueden desinstalar, solo ocultar. */
    fun canUninstall(packageName: String): Boolean =
        runCatching { pm.getApplicationInfo(packageName, 0).flags and ApplicationInfo.FLAG_SYSTEM == 0 }.getOrDefault(false)

    /** Android pregunta antes de borrarla. */
    fun uninstall(packageName: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.w("TvOs", "desinstalar $packageName: ${it.javaClass.simpleName}") }
    }

    /** Nombre de una app que se puede abrir; null si no es una de ellas (un teclado, el sistema…). */
    fun label(packageName: String): String? = if (launchIntent(packageName) == null) null else runCatching { pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString() }.getOrNull()

    fun launchIntent(packageName: String): Intent? =
        (pm.getLeanbackLaunchIntentForPackage(packageName) ?: pm.getLaunchIntentForPackage(packageName))
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun build(ri: ResolveInfo): TvApp {
        val info = ri.activityInfo
        val published = (info.loadBanner(pm) ?: info.applicationInfo.loadBanner(pm))?.let { onBlack(it) }
        val square = if (published == null) AppIcons.square(info.loadIcon(pm), BANNER_H) else null
        val color = dominantColor(published ?: square!!)
        return TvApp(
            packageName = info.packageName,
            label = ri.loadLabel(pm).toString(),
            banner = (published ?: iconBanner(square!!, color)).asImageBitmap(),
            color = color,
            video = info.applicationInfo.category == ApplicationInfo.CATEGORY_VIDEO,
        )
    }

    /** 16 bits por píxel: la mitad de memoria. Las partes transparentes quedan en negro. */
    private fun onBlack(banner: Drawable) = Bitmap.createBitmap(BANNER_W, BANNER_H, Bitmap.Config.RGB_565).also {
        banner.setBounds(0, 0, BANNER_W, BANNER_H)
        banner.draw(Canvas(it))
    }

    /** App sin imagen de TV: si el borde del icono es de un solo color, se extiende; si no, el icono va sobre su color oscurecido. */
    private fun iconBanner(icon: Bitmap, color: Color): Bitmap {
        val last = icon.width - 1
        val edge = (0..last step 6).flatMap { listOf(icon.getPixel(0, it), icon.getPixel(last, it)) }
        fun near(a: Int, b: Int) = listOf(16, 8, 0).all { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) < 24 }
        val plain = edge.all { near(it, edge[0]) }
        val out = Bitmap.createBitmap(BANNER_W, BANNER_H, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)
        canvas.drawColor(if (plain) edge[0] else darken(color, 0.55f).toArgb())
        val side = if (plain) BANNER_H else BANNER_H * 2 / 3
        val left = (BANNER_W - side) / 2
        val top = (BANNER_H - side) / 2
        val box = RectF(left.toFloat(), top.toFloat(), left + side.toFloat(), top + side.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (plain) canvas.drawBitmap(icon, null, box, paint) else {
            paint.shader = BitmapShader(icon, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setRectToRect(RectF(0f, 0f, icon.width.toFloat(), icon.height.toFloat()), box, Matrix.ScaleToFit.FILL) })
            }
            canvas.drawRoundRect(box, side * 0.23f, side * 0.23f, paint)
        }
        return out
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

        private const val BANNER_W = 320
        private const val BANNER_H = 180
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

package com.jhonatan.tvos.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import java.io.ByteArrayOutputStream

/**
 * Icono real de una app como cuadrado lleno, sin la máscara de Android: quien lo muestra redondea las esquinas.
 * Los iconos adaptables se dibujan por capas; los antiguos con transparencia van sobre blanco.
 */
object AppIcons {
    fun square(context: Context, packageName: String, size: Int): Bitmap? {
        val icon = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull() ?: return null
        return square(icon, size)
    }

    fun square(icon: Drawable, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (icon is AdaptiveIconDrawable) {
            // Las capas miden 108 y lo visible son los 72 del centro.
            val extra = size / 4
            canvas.drawColor(Color.WHITE)
            icon.background?.fill(canvas, -extra, size + extra)
            icon.foreground?.fill(canvas, -extra, size + extra)
            return bitmap
        }
        icon.fill(canvas, 0, size)
        val corner = size / 32
        val opaque = listOf(corner to corner, size - 1 - corner to corner, corner to size - 1 - corner, size - 1 - corner to size - 1 - corner)
            .all { (x, y) -> Color.alpha(bitmap.getPixel(x, y)) > 250 }
        if (!opaque) {
            canvas.drawColor(Color.WHITE)
            icon.fill(canvas, size / 10, size - size / 10)
        }
        return bitmap
    }

    fun png(context: Context, packageName: String, size: Int): ByteArray? = square(context, packageName, size)?.let { b ->
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun Drawable.fill(canvas: Canvas, from: Int, to: Int) {
        setBounds(from, from, to, to)
        draw(canvas)
    }
}

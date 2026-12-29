package com.jhonatan.tvos.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import java.io.ByteArrayOutputStream

/**
 * Icono real de una app como cuadrado lleno, sin la máscara de Android: quien lo muestra redondea las esquinas.
 * Los iconos adaptables se dibujan por capas; a los antiguos se les recorta lo transparente
 * y se rellena el fondo con el color de su propio borde.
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
        return if (opaque) bitmap else filled(bitmap, size)
    }

    private fun filled(source: Bitmap, size: Int): Bitmap {
        val px = IntArray(size * size)
        source.getPixels(px, 0, size, 0, 0, size, size)
        var left = size
        var top = size
        var right = -1
        var bottom = -1
        for (i in px.indices) if (Color.alpha(px[i]) > 128) {
            left = minOf(left, i % size); right = maxOf(right, i % size)
            top = minOf(top, i / size); bottom = maxOf(bottom, i / size)
        }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        if (right <= left || bottom <= top) return out
        // El centro de cada lado: ahí llegan al borde los cuadrados redondeados y los círculos, pero no un dibujo suelto.
        val w = right - left + 1
        val h = bottom - top + 1
        val inset = maxOf(2, size / 40)
        val cx = (left + right) / 2
        val cy = (top + bottom) / 2
        val edges = listOf(px[(top + inset) * size + cx], px[(bottom - inset) * size + cx], px[cy * size + left + inset], px[cy * size + right - inset])
        fun distance(a: Int, b: Int) = maxOf(
            kotlin.math.abs(Color.red(a) - Color.red(b)), kotlin.math.abs(Color.green(a) - Color.green(b)), kotlin.math.abs(Color.blue(a) - Color.blue(b)),
        )
        val plate = w * 10 in h * 9..h * 11 && edges.all { Color.alpha(it) > 250 && distance(it, edges[0]) < 40 }
        val box = Rect(left, top, right + 1, bottom + 1)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (plate) {
            canvas.drawColor(edges[0])
            canvas.drawBitmap(source, box, Rect(0, 0, size, size), paint)
        } else {
            val fit = size * 0.76f / maxOf(w, h)
            val dx = ((size - w * fit) / 2).toInt()
            val dy = ((size - h * fit) / 2).toInt()
            canvas.drawBitmap(source, box, Rect(dx, dy, size - dx, size - dy), paint)
        }
        return out
    }

    fun png(context: Context, packageName: String, size: Int): ByteArray? = square(context, packageName, size)?.let { b ->
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun Drawable.fill(canvas: Canvas, from: Int, to: Int) {
        setBounds(from, from, to, to)
        draw(canvas)
    }
}

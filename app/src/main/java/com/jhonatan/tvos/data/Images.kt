package com.jhonatan.tvos.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cargador de imágenes mínimo (sin librerías): content://, android.resource://, file:// y http(s).
 * Decodifica a 16 bits y al tamaño justo; guarda hasta 9 MB (dos fondos o muchas miniaturas) para no gastar RAM en el MiTV.
 */
object Images {
    private const val MAX_BYTES = 6 * 1024 * 1024
    private const val MAX_CACHE_KB = 9 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height / 512 // 2 bytes por píxel
    }
    private val failed = java.util.Collections.synchronizedSet(HashSet<String>())

    /** [blur] de 0 a 100: se consigue reduciendo y ampliando, que en la TV sale gratis comparado con un desenfoque real. */
    suspend fun load(context: Context, uri: String, maxWidth: Int, maxHeight: Int, blur: Int = 0): ImageBitmap? {
        val key = "$uri@$maxWidth/$blur"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = open(context, uri)?.use { it.readCapped() } ?: return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxWidth, maxHeight)
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let { if (blur > 0) soften(it, blur) else it }?.asImageBitmap()
                    ?: error("no se pudo decodificar (${bytes.size} bytes)")
            }.onFailure {
                if (failed.add(uri)) Log.w("TvOs", "imagen: ${it.javaClass.simpleName} ${it.message} · $uri")
            }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    /** La misma imagen desenfocada, para llenar la pantalla detrás de una pequeña. */
    suspend fun soft(image: ImageBitmap): ImageBitmap = withContext(Dispatchers.Default) { soften(image.asAndroidBitmap(), 40).asImageBitmap() }

    private fun soften(source: Bitmap, blur: Int): Bitmap {
        fun Bitmap.to(width: Int) = Bitmap.createScaledBitmap(this, width.coerceAtLeast(2), (width * height / this.width).coerceAtLeast(2), true)
        // Por mitades: de un solo paso se perderían píxeles y se verían manchas.
        var small = source
        val target = (source.width / (1 + blur * 0.4f)).toInt().coerceAtLeast(20)
        while (small.width / 2 > target) small = small.to(small.width / 2)
        small = small.to(target)
        while (small.width < 480) small = small.to(minOf(small.width * 2, 480))
        return small
    }

    /** Imagen reducida en JPG para el móvil; no pasa por la caché de la TV. */
    fun jpeg(context: Context, uri: String, maxWidth: Int, maxHeight: Int): ByteArray? = runCatching {
        val bytes = open(context, uri)?.use { it.readCapped() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxWidth, maxHeight)
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
    }.getOrNull()

    /** Se llama cuando Android pide memoria. */
    fun clear() = cache.evictAll()

    private fun open(context: Context, uri: String): InputStream? {
        val parsed = Uri.parse(uri)
        return when (parsed.scheme?.lowercase()) {
            "http", "https" -> (URL(uri).openConnection() as HttpURLConnection).run {
                connectTimeout = 5_000
                readTimeout = 8_000
                inputStream
            }
            else -> context.contentResolver.openInputStream(parsed)
        }
    }

    private fun InputStream.readCapped(): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) error("imagen demasiado grande")
        }
        return out.toByteArray()
    }

    private fun sampleSize(w: Int, h: Int, maxW: Int, maxH: Int): Int {
        var size = 1
        while (w / (size * 2) >= maxW && h / (size * 2) >= maxH) size *= 2
        // Una carátula vertical cumple lo anterior con muchos más píxeles de los que se ven.
        while ((w / size).toLong() * (h / size) > maxW.toLong() * maxH * 5 / 2) size *= 2
        return size
    }
}

package com.jhonatan.tvos.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/** Fondo 16:9 (de versiones anteriores) o foto de perfil cuadrada. */
enum class PhotoKind(val folder: String, val width: Int, val height: Int) {
    BACKGROUND("backgrounds", 1280, 720),
    AVATAR("avatars", 320, 320),
}

/** Fotos de las personas y de sus temas, en el almacenamiento interno de la app. */
object Backgrounds {

    fun file(context: Context, kind: PhotoKind, profileId: String) =
        File(File(context.filesDir, kind.folder).apply { mkdirs() }, "$profileId.jpg")

    /** URI que entiende [Images.load]; la versión evita mostrar una imagen vieja de la caché. */
    fun uri(context: Context, kind: PhotoKind, profile: Profile): String? {
        val version = if (kind == PhotoKind.AVATAR) profile.avatarVersion else profile.backgroundVersion
        return if (version == 0L) null else "file://${file(context, kind, profile.id).absolutePath}?v=$version"
    }

    private fun themeFolder(context: Context) = File(context.filesDir, "themes").apply { mkdirs() }

    /** Foto de fondo de un tema; se guarda por su huella. */
    fun themePhoto(context: Context, sha: String) = File(themeFolder(context), "$sha.jpg")

    /** Recorta la foto a la pantalla y la guarda. Devuelve su huella, los tres colores que la resumen y el principal; null si no es una imagen. */
    fun saveThemePhoto(context: Context, bytes: ByteArray): Triple<String, List<Int>, Int>? {
        val photo = decode(bytes, PhotoKind.BACKGROUND) ?: return null
        val jpeg = ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        val sha = MessageDigest.getInstance("SHA-256").digest(jpeg).joinToString("") { "%02x".format(it) }
        val file = themePhoto(context, sha)
        val part = File(file.path + ".tmp")
        part.writeBytes(jpeg)
        if (!part.renameTo(file)) return null
        val tiny = Bitmap.createScaledBitmap(photo, 24, 24, true)
        val (tones, accent) = photoColors(IntArray(24 * 24).also { tiny.getPixels(it, 0, 24, 0, 0, 24, 24) })
        return Triple(sha, tones, accent)
    }

    /** Borra las fotos que ya no usa ningún tema. */
    fun keepThemePhotos(context: Context, used: Set<String>) {
        themeFolder(context).listFiles()?.forEach { if (it.name.removeSuffix(".jpg") !in used) it.delete() }
    }

    fun delete(context: Context, kind: PhotoKind, profileId: String) {
        file(context, kind, profileId).delete()
    }

    /**
     * Guarda la foto respetando la rotación de la cámara, recortada al centro con la proporción del tipo
     * (16:9 o cuadrada) y reducida a su tamaño. Devuelve false si los bytes no son una imagen.
     */
    fun save(context: Context, kind: PhotoKind, profileId: String, bytes: ByteArray): Boolean {
        val photo = decode(bytes, kind) ?: return false
        file(context, kind, profileId).outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return true
    }

    private fun decode(bytes: ByteArray, kind: PhotoKind): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= kind.width && bounds.outHeight / (sample * 2) >= kind.height) sample *= 2
        var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null

        val rotation = runCatching {
            when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (rotation != 0f) {
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation) }, true)
        }

        val targetRatio = kind.width.toFloat() / kind.height
        val (cw, ch) = if (bitmap.width.toFloat() / bitmap.height > targetRatio) {
            (bitmap.height * targetRatio).toInt() to bitmap.height
        } else {
            bitmap.width to (bitmap.width / targetRatio).toInt()
        }
        val cropped = Bitmap.createBitmap(bitmap, (bitmap.width - cw) / 2, (bitmap.height - ch) / 2, cw, ch)
        return Bitmap.createScaledBitmap(cropped, kind.width, kind.height, true)
    }
}

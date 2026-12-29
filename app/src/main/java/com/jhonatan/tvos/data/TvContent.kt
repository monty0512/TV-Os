package com.jhonatan.tvos.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.media.tv.TvContract
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Un programa publicado por una app (canal de vista previa o "Continuar viendo"). */
data class ShelfItem(
    val id: Long,
    val packageName: String,
    val title: String,
    val subtitle: String?,
    val imageUri: String?,
    val intentUri: String?,
    /** 0..1 si se conoce cuánto se ha visto. */
    val progress: Float?,
    val minutesLeft: Int? = null,
)

/**
 * Lee los canales de vista previa y "Continuar viendo" que publican las apps (TvProvider).
 * Requiere READ_TV_LISTINGS, que concede el script de instalación. Sin el permiso devuelve listas vacías
 * y el Inicio sigue mostrando el color de cada app.
 * El proveedor no admite filtros ni orden en la consulta para apps de terceros: se filtra aquí.
 */
class TvContentRepository(private val context: Context) {

    /** Una vez por arranque. */
    private var countClips = true

    fun hasPermission(): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Programas de los canales visibles, agrupados por app. */
    suspend fun previewByPackage(): Map<String, List<ShelfItem>> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyMap()
        val browsable = browsableChannels()
        // Se recorren todas las filas pero se guardan pocas por app: unas pocas apps (Pluto TV, Viki…)
        // publican cientos de programas y no deben tapar a las demás.
        val perApp = HashMap<String, Int>()
        val clips = java.util.TreeMap<String, Int>()
        val items = query(TvContract.PreviewPrograms.CONTENT_URI, PREVIEW_COLUMNS) { c ->
            val pkg = c.string("package_name") ?: return@query null
            // Cuáles traen un vídeo de vista previa y de dónde: solo el servidor, sin títulos ni direcciones.
            if (countClips) c.string("preview_video_uri")?.let { uri -> clips.merge("$pkg ${Uri.parse(uri).let { "${it.scheme}://${it.host}" }}", 1, Int::plus) }
            if ((perApp[pkg] ?: 0) >= MAX_PER_APP) return@query null
            val channel = c.long("channel_id")
            if (browsable != null && channel != null && channel !in browsable) return@query null
            c.toItem()?.also { perApp[pkg] = (perApp[pkg] ?: 0) + 1 }
        }
        if (countClips) {
            countClips = false
            Log.i(TAG, "preview videos=${clips.values.sum()} $clips")
        }
        Log.i(TAG, "preview programs=${items.size} apps=${perApp.toSortedMap()}")
        items.groupBy { it.packageName }
    }

    /** "Continuar viendo": lo más reciente primero. */
    suspend fun watchNext(): List<ShelfItem> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val rows = query(TvContract.WatchNextPrograms.CONTENT_URI, WATCH_NEXT_COLUMNS) { c ->
            c.toItem()?.let { it to (c.long("last_engagement_time_utc_millis") ?: 0L) }
        }
        Log.i(TAG, "watch next=${rows.size} apps=${rows.groupingBy { it.first.packageName }.eachCount().toSortedMap()}")
        rows.sortedByDescending { it.second }.map { it.first }
    }

    /** null si no se pudo leer la tabla de canales (entonces no se filtra). */
    private fun browsableChannels(): Set<Long>? = runCatching {
        query(TvContract.Channels.CONTENT_URI, arrayOf("_id", "browsable")) { c ->
            if (c.int("browsable") == 1) c.long("_id") else null
        }.toSet()
    }.getOrNull()

    private fun <T> query(uri: Uri, projection: Array<String>, map: (Cursor) -> T?): List<T> = try {
        context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
            val out = ArrayList<T>()
            while (c.moveToNext() && out.size < MAX_ROWS) map(c)?.let(out::add)
            out
        } ?: emptyList()
    } catch (e: Exception) {
        Log.w(TAG, "no se pudo leer $uri: ${e.javaClass.simpleName} ${e.message}")
        emptyList()
    }

    private fun Cursor.toItem(): ShelfItem? {
        val pkg = string("package_name") ?: return null
        val title = string("title") ?: return null
        val position = long("last_playback_position_millis")
        val duration = long("duration_millis")
        return ShelfItem(
            id = long("_id") ?: return null,
            packageName = pkg,
            title = title,
            subtitle = string("episode_title") ?: string("short_description"),
            imageUri = string("poster_art_uri") ?: string("thumbnail_uri"),
            intentUri = string("intent_uri"),
            progress = if (position != null && duration != null && duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else null,
            minutesLeft = if (position != null && duration != null && duration > position) ((duration - position + 59_999) / 60_000).toInt() else null,
        )
    }

    private fun Cursor.index(name: String) = getColumnIndex(name).takeIf { it >= 0 }
    private fun Cursor.string(name: String) = index(name)?.let { if (isNull(it)) null else getString(it) }?.takeIf { it.isNotBlank() }
    private fun Cursor.long(name: String) = index(name)?.let { if (isNull(it)) null else getLong(it) }
    private fun Cursor.int(name: String) = index(name)?.let { if (isNull(it)) null else getInt(it) }

    companion object {
        const val PERMISSION = "android.permission.READ_TV_LISTINGS"
        private const val TAG = "TvOs"
        private const val MAX_ROWS = 5_000
        private val PREVIEW_COLUMNS = arrayOf(
            "_id", "package_name", "channel_id", "title", "episode_title", "short_description",
            "poster_art_uri", "thumbnail_uri", "intent_uri", "last_playback_position_millis", "duration_millis", "preview_video_uri",
        )
        private val WATCH_NEXT_COLUMNS = PREVIEW_COLUMNS.filter { it != "channel_id" && it != "preview_video_uri" }.toTypedArray() +
            "last_engagement_time_utc_millis"
        private const val MAX_PER_APP = 6

        /** Abre un programa con el intent que publicó la app. */
        fun openIntent(item: ShelfItem): Intent? = item.intentUri?.let { uri ->
            runCatching { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }.getOrNull()
        }
    }
}

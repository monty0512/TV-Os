package com.jhonatan.navegador

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.WebResourceRequest
import com.jhonatan.navegador.bloqueo.Compilador
import com.jhonatan.navegador.bloqueo.Motor
import com.jhonatan.navegador.bloqueo.Tipos
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.channels.FileChannel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Carga el índice de bloqueo, lo consulta y lo pone al día una vez por semana. */
object Bloqueo {
    @Volatile private var motor: Motor? = null
    private val listo = CountDownLatch(1)
    private const val SEMANA = 7 * 24 * 3600_000L
    private val LISTAS = listOf(
        "https://easylist.to/easylist/easylist.txt" to false,
        "https://easylist-downloads.adblockplus.org/easylistspanish.txt" to false,
        "https://easylist.to/easylist/easyprivacy.txt" to true,
    )

    fun iniciar(c: Context) = Thread {
        val copia = File(c.filesDir, "bloqueo-${BuildConfig.VERSION_CODE}.bin")
        val nuevo = File(c.filesDir, "bloqueo-web.bin")
        // Se usa la lista descargada si es posterior a la que trae la app.
        val instalada = c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime
        val abierto = nuevo.exists() && nuevo.lastModified() > instalada && abrir(nuevo)
        if (!abierto) {
            try {
                if (!copia.exists()) copiar(c, copia)
                if (!abrir(copia)) {
                    copiar(c, copia)
                    abrir(copia)
                }
            } catch (e: Exception) {
                Log.e(TAG, "listas de bloqueo", e)
            }
        }
        listo.countDown()
    }.start()

    private fun copiar(c: Context, destino: File) {
        c.filesDir.listFiles { f -> f.name.startsWith("bloqueo-") && f.name != "bloqueo-web.bin" }?.forEach { it.delete() }
        val t = File(destino.path + ".tmp")
        c.assets.open("bloqueo.bin").use { e -> t.outputStream().use { e.copyTo(it) } }
        t.renameTo(destino)
    }

    private fun abrir(f: File): Boolean = try {
        RandomAccessFile(f, "r").use { r ->
            motor = Motor(r.channel.map(FileChannel.MapMode.READ_ONLY, 0, r.length()))
        }
        true
    } catch (e: Exception) {
        Log.w(TAG, "índice ${f.name}: ${e.message}")
        false
    }

    /** Las primeras peticiones esperan a que el índice esté abierto. */
    fun motor(): Motor? {
        if (motor == null) listo.await(4, TimeUnit.SECONDS)
        return motor
    }

    /** Descarga las listas si tienen más de una semana. En segundo plano y sin tocar las actuales si algo falla. */
    fun ponerAlDia(c: Context) {
        val ahora = System.currentTimeMillis()
        if (ahora - Datos.listasRevisadas < SEMANA) return
        if (Datos.listasRevisadas == 0L) { // Recién instalada: las que trae valen por ahora.
            Datos.listasRevisadas = ahora
            return
        }
        fondo.execute {
            val t = File(c.filesDir, "bloqueo-web.tmp")
            try {
                val comp = Compilador()
                for ((url, rastreo) in LISTAS) {
                    val con = URL(url).openConnection() as HttpURLConnection
                    con.connectTimeout = 15_000
                    con.readTimeout = 30_000
                    try {
                        check(con.responseCode == 200) { "$url: ${con.responseCode}" }
                        con.inputStream.reader().use { comp.agregar(it, rastreo) }
                    } finally {
                        con.disconnect()
                    }
                }
                check(comp.total > 50_000) { "solo ${comp.total} reglas" }
                t.outputStream().use { comp.escribir(it) }
                val web = File(c.filesDir, "bloqueo-web.bin")
                check(t.renameTo(web))
                abrir(web)
                Datos.listasRevisadas = ahora
                Log.i(TAG, "listas al día: ${comp.total} reglas")
            } catch (e: Exception) {
                t.delete()
                Datos.listasRevisadas = ahora - SEMANA + 24 * 3600_000L // Otro intento mañana.
                Log.w(TAG, "listas sin actualizar: ${e.message}")
            }
        }
    }

    /** El WebView no dice qué pide la página: se deduce de las cabeceras y de la extensión. */
    fun tipo(r: WebResourceRequest): Int {
        val h = r.requestHeaders
        when (h["Sec-Fetch-Dest"]) {
            "script" -> return Tipos.SCRIPT
            "image" -> return Tipos.IMAGEN
            "style" -> return Tipos.ESTILO
            "iframe", "frame" -> return Tipos.MARCO
            "font" -> return Tipos.FUENTE
            "video", "audio" -> return Tipos.MEDIO
            "empty" -> return Tipos.XHR
        }
        val a = h["Accept"].orEmpty()
        return when {
            a.contains("text/html") -> Tipos.MARCO
            a.startsWith("image/") -> Tipos.IMAGEN
            a.startsWith("text/css") -> Tipos.ESTILO
            h.containsKey("X-Requested-With") && h["X-Requested-With"] == "XMLHttpRequest" -> Tipos.XHR
            else -> when (extension(r.url)) {
                "js", "mjs" -> Tipos.SCRIPT
                "css" -> Tipos.ESTILO
                "png", "jpg", "jpeg", "gif", "webp", "svg", "avif", "ico" -> Tipos.IMAGEN
                "woff", "woff2", "ttf", "otf" -> Tipos.FUENTE
                "mp4", "webm", "m3u8", "ts", "m4s", "mpd", "mp3", "m4a" -> Tipos.MEDIO
                else -> Tipos.SCRIPT or Tipos.XHR or Tipos.OTRO
            }
        }
    }

    private fun extension(u: Uri) = u.lastPathSegment.orEmpty().substringAfterLast('.', "").lowercase()
}

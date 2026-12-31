package com.jhonatan.navegador

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class Sitio(val url: String, val titulo: String, val fecha: Long = 0)
class Pestana(val id: Long, var url: String, var titulo: String)

/** Todo lo que el navegador recuerda. Solo queda en este TV. Se usa desde el hilo de pantalla, salvo las imágenes. */
object Datos {
    private lateinit var p: SharedPreferences
    private lateinit var imagenes: File
    private lateinit var estados: File

    val favoritos = ArrayList<Sitio>()
    val historial = ArrayList<Sitio>()
    val pestanas = ArrayList<Pestana>()
    private val sinBloqueo = HashSet<String>()

    const val MAX_PESTANAS = 6
    private const val YOUTUBE = "youtube.com"
    private const val MAX_HISTORIAL = 200

    fun iniciar(c: Context) {
        p = c.getSharedPreferences("navegador", Context.MODE_PRIVATE)
        imagenes = File(c.filesDir, "imagenes").apply { mkdirs() }
        estados = File(c.filesDir, "pestanas").apply { mkdirs() }
        leer("favoritos", favoritos)
        leer("historial", historial)
        lista("pestanas").forEach { pestanas += Pestana(it.getLong("id"), it.getString("u"), it.optString("t")) }
        sinBloqueo += p.getStringSet("sinBloqueo", emptySet())!!
        // YouTube corta el video si se bloquean sus anuncios. Una sola vez: después manda el escudo.
        if (!p.getBoolean("youtubeLibre", false)) {
            ponerBloqueo(YOUTUBE, false)
            p.edit().putBoolean("youtubeLibre", true).apply()
        }
        if (!p.contains("favoritos")) {
            favoritos += Sitio("https://www.google.com/", "Google")
            favoritos += Sitio("https://es.wikipedia.org/", "Wikipedia")
            guardarFavoritos()
        }
    }

    private fun lista(k: String): List<JSONObject> = try {
        JSONArray(p.getString(k, "[]")).let { a -> List(a.length()) { a.getJSONObject(it) } }
    } catch (_: Exception) {
        emptyList()
    }

    private fun leer(k: String, en: ArrayList<Sitio>) =
        lista(k).forEach { en += Sitio(it.getString("u"), it.optString("t"), it.optLong("f")) }

    private fun escribir(k: String, l: List<Sitio>) = p.edit()
        .putString(k, JSONArray(l.map { JSONObject().put("u", it.url).put("t", it.titulo).put("f", it.fecha) }).toString()).apply()

    // Ajustes
    var bloquear by booleano("bloquear", true)
    var emergentes by booleano("emergentes", true)
    var movil by booleano("movil", false)
    /** 0 normal, 1 grande, 2 muy grande. */
    var letra by entero("letra", 1)
    var buscador by entero("buscador", 0)
    var listasRevisadas: Long
        get() = p.getLong("listas", 0)
        set(v) = p.edit().putLong("listas", v).apply()
    /** La pestaña que se estaba viendo. */
    var pestanaActual: Long
        get() = p.getLong("actual", 0)
        set(v) = p.edit().putLong("actual", v).apply()
    /** Queda en true si Android cierra la app con una página abierta. */
    var paginaAbierta: Boolean
        get() = p.getBoolean("abierta", false)
        set(v) = p.edit().putBoolean("abierta", v).apply()

    private fun booleano(k: String, d: Boolean) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = p.getBoolean(k, d)
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) = p.edit().putBoolean(k, value).apply()
    }

    private fun entero(k: String, d: Int) = object : kotlin.properties.ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = p.getInt(k, d)
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Int) = p.edit().putInt(k, value).apply()
    }

    // Sitios donde se apagó el escudo. Lo consultan los hilos de red.
    fun bloqueaEn(sitio: String): Boolean {
        val s = if (sitio == "youtube-nocookie.com") YOUTUBE else sitio // Su reproductor dentro de otras páginas.
        return bloquear && synchronized(sinBloqueo) { s !in sinBloqueo }
    }
    fun ponerBloqueo(sitio: String, si: Boolean) {
        synchronized(sinBloqueo) { if (si) sinBloqueo -= sitio else sinBloqueo += sitio }
        p.edit().putStringSet("sinBloqueo", HashSet(sinBloqueo)).apply()
    }

    // Favoritos
    fun esFavorito(url: String) = favoritos.any { it.url == url }
    fun cambiarFavorito(url: String, titulo: String): Boolean {
        val estaba = favoritos.removeAll { it.url == url }
        if (!estaba) favoritos.add(Sitio(url, titulo))
        guardarFavoritos()
        return !estaba
    }
    private fun guardarFavoritos() = escribir("favoritos", favoritos)

    // Historial
    fun visita(url: String, titulo: String) {
        historial.removeAll { it.url == url }
        historial.add(0, Sitio(url, titulo, System.currentTimeMillis()))
        while (historial.size > MAX_HISTORIAL) historial.removeAt(historial.size - 1)
        escribir("historial", historial)
    }
    fun olvidar(url: String) {
        historial.removeAll { it.url == url }
        escribir("historial", historial)
        fondo.execute { imagen(url).delete() }
    }
    fun borrarHistorial() {
        historial.clear()
        escribir("historial", historial)
        fondo.execute { imagenes.listFiles()?.forEach { if (it.name.startsWith("v")) it.delete() } }
    }

    // Pestañas
    fun guardarPestanas() = p.edit().putString(
        "pestanas",
        JSONArray(pestanas.map { JSONObject().put("id", it.id).put("u", it.url).put("t", it.titulo) }).toString(),
    ).apply()
    fun cerrar(t: Pestana) {
        pestanas.remove(t)
        guardarPestanas()
        estado(t).delete()
    }
    fun estado(t: Pestana) = File(estados, "${t.id}")

    // Imágenes: vista previa de cada página ("v") e icono de cada sitio ("i").
    private fun nombre(s: String) = Integer.toHexString(s.hashCode()) + s.length
    private fun imagen(url: String) = File(imagenes, "v" + nombre(url))
    private fun icono(host: String) = File(imagenes, "i" + nombre(host))

    fun guardarVista(url: String, b: Bitmap) = fondo.execute {
        imagen(url).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        val todas = imagenes.listFiles { f -> f.name.startsWith("v") } ?: return@execute
        if (todas.size > 60) todas.sortedBy { it.lastModified() }.take(todas.size - 50).forEach { it.delete() }
    }
    fun guardarIcono(host: String, b: Bitmap) = fondo.execute {
        icono(host).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    fun verVista(url: String, listo: (Bitmap?) -> Unit) = ver(imagen(url), listo)
    fun verIcono(host: String, listo: (Bitmap?) -> Unit) = ver(icono(host), listo)
    private fun ver(f: File, listo: (Bitmap?) -> Unit) = fondo.execute {
        val b = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        pantalla.post { listo(b) }
    }
}

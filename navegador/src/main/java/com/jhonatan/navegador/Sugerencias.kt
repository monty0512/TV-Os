package com.jhonatan.navegador

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class Opcion(val icono: Int, val texto: String, val pista: String, val destino: String)

/** Lo que se ofrece al escribir, igual en el TV que en el celular. */
object Sugerencias {
    const val MAXIMO = 4
    private var ultima: Pair<String, List<String>>? = null

    /** De los favoritos y el historial. En el hilo de pantalla. */
    fun propias(texto: String): List<Opcion> {
        val b = texto.trim().lowercase()
        fun va(s: Sitio) = b.isEmpty() || s.titulo.lowercase().contains(b) || Direcciones.corta(s.url).lowercase().contains(b)
        return Datos.favoritos.filter(::va).take(2).map { Opcion(R.drawable.ic_star, it.titulo, "Favorito", it.url) } +
            Datos.historial.filter { va(it) && !Datos.esFavorito(it.url) }.distinctBy { it.titulo }.take(if (b.isEmpty()) 2 else 1).map {
                val busqueda = Direcciones.busqueda(it.url)
                Opcion(R.drawable.ic_history, busqueda ?: it.titulo, if (busqueda == null) hace(it.fecha) else "Buscado " + hace(it.fecha).lowercase(), it.url)
            }
    }

    fun merece(texto: String) = texto.trim().length >= 2 && !texto.contains("://")

    /** Del buscador. Fuera del hilo de pantalla. */
    fun web(b: Direcciones.Buscador, agente: String, texto: String): List<Opcion> {
        val q = texto.trim()
        val clave = b.nombre + q
        val r = synchronized(this) { ultima?.takeIf { it.first == clave }?.second } ?: pedir(b, agente, q).also { synchronized(this) { ultima = clave to it } }
        return r.map { Opcion(R.drawable.ic_search, it, "Buscar", b.buscar + URLEncoder.encode(it, "UTF-8")) }
    }

    /** Primero lo del buscador, sin dejar fuera lo guardado. */
    fun juntar(web: List<Opcion>, propias: List<Opcion>): List<Opcion> {
        val mias = propias.take(if (web.isEmpty()) MAXIMO else 2)
        return web.filter { w -> mias.none { it.texto.equals(w.texto, true) } }.take(MAXIMO - mias.size) + mias
    }

    private fun pedir(b: Direcciones.Buscador, agente: String, q: String): List<String> = try {
        val c = URL(b.sugerir + URLEncoder.encode(q, "UTF-8")).openConnection() as HttpURLConnection
        c.connectTimeout = 3000
        c.readTimeout = 3000
        c.setRequestProperty("User-Agent", agente)
        val juego = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(c.contentType.orEmpty())?.groupValues?.get(1) ?: "UTF-8"
        val a = JSONArray(c.inputStream.reader(charset(juego)).use { it.readText() }).getJSONArray(1)
        List(a.length()) { a.getString(it) }
    } catch (_: Exception) {
        emptyList()
    }
}

package com.jhonatan.navegador

import java.net.URLDecoder
import java.net.URLEncoder

object Direcciones {
    class Buscador(val nombre: String, val buscar: String, val sugerir: String)

    val BUSCADORES = listOf(
        Buscador("Google", "https://www.google.com/search?q=", "https://suggestqueries.google.com/complete/search?client=firefox&hl=es&q="),
        Buscador("DuckDuckGo", "https://duckduckgo.com/?q=", "https://duckduckgo.com/ac/?type=list&q="),
        Buscador("Bing", "https://www.bing.com/search?q=", "https://api.bing.com/osjson.aspx?query="),
    )

    private val HOST = Regex("""(localhost|\d{1,3}(\.\d{1,3}){3}|([\p{L}\d]([\p{L}\d-]*[\p{L}\d])?\.)+\p{L}{2,})(:\d+)?([/?#].*)?""")
    private val LOCAL = Regex("""(localhost|10\.|127\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.).*""")

    /** Lo que se escribe es una dirección o una búsqueda. */
    fun resolver(texto: String, buscador: Buscador): String {
        val t = texto.trim()
        val bajo = t.lowercase()
        return when {
            bajo.startsWith("http://") || bajo.startsWith("https://") -> t
            !t.contains(' ') && HOST.matches(t) -> (if (LOCAL.matches(t)) "http://" else "https://") + t
            else -> buscador.buscar + URLEncoder.encode(t, "UTF-8")
        }
    }

    /** Lo que se buscó, si [url] es una página de resultados. */
    fun busqueda(url: String): String? = BUSCADORES.firstOrNull { url.startsWith(it.buscar.substringBefore('?') + "?") }?.let {
        Regex("[?&]q=([^&#]+)").find(url)?.groupValues?.get(1)?.let { q -> runCatching { URLDecoder.decode(q, "UTF-8") }.getOrNull() }?.trim()?.ifEmpty { null }
    }

    /** Página en la que Google pide demostrar que no eres un robot. */
    fun esControl(url: String) = Regex("""https?://(www\.)?google\.[a-z.]+/sorry/.*""").matches(url)

    fun corta(url: String) = url.substringAfter("://").removePrefix("www.").removeSuffix("/")
}

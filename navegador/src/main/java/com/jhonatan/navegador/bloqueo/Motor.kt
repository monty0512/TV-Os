package com.jhonatan.navegador.bloqueo

import com.jhonatan.navegador.bloqueo.Tipos.clave
import java.nio.ByteBuffer
import java.nio.IntBuffer

/** Consulta el índice que crea [Compilador]. Sin estado modificable: lo usan varios hilos a la vez. */
class Motor(datos: ByteBuffer) {
    enum class Resultado { PERMITIR, ANUNCIO, RASTREADOR }

    private val total: Int
    private val claves: IntBuffer
    private val banderas: IntBuffer
    private val posTexto: IntBuffer
    private val posDominios: IntBuffer
    private val textos: ByteBuffer

    init {
        val d = datos.duplicate()
        d.position(0)
        require(d.remaining() >= 8 && d.int == Tipos.MAGIA) { "índice de bloqueo no válido" }
        total = d.int
        require(total >= 0 && 8L + total * 16L <= d.limit()) { "índice de bloqueo incompleto" }
        fun ints(n: Int): IntBuffer {
            val b = d.duplicate()
            b.position(8 + n * total * 4)
            b.limit(8 + (n + 1) * total * 4)
            return b.slice().asIntBuffer()
        }
        claves = ints(0)
        banderas = ints(1)
        posTexto = ints(2)
        posDominios = ints(3)
        d.position(8 + 4 * total * 4)
        textos = d.slice()
    }

    val reglas get() = total

    private fun texto(pos: Int): String {
        val n = (textos.get(pos).toInt() and 255 shl 8) or (textos.get(pos + 1).toInt() and 255)
        val b = ByteArray(n) { textos.get(pos + 2 + it) }
        return String(b, Charsets.UTF_8)
    }

    private inline fun cada(clave: Int, f: (Int) -> Unit) {
        var a = 0
        var b = total
        while (a < b) {
            val m = (a + b) ushr 1
            if (claves.get(m) < clave) a = m + 1 else b = m
        }
        while (a < total && claves.get(a) == clave) f(a++)
    }

    /**
     * ¿Se bloquea [url]? [tipo] es uno o varios bits de [Tipos] y [hostPagina] el sitio que se está viendo.
     */
    fun consultar(url: String, tipo: Int, hostPagina: String): Resultado {
        val u = url.lowercase()
        val host = hostDe(u)
        val terceros = !mismoSitio(host, hostPagina)
        var bloquea = 0
        var permite = false

        fun mirar(i: Int, esHost: Boolean, desde: Int) {
            val f = banderas.get(i)
            if (f and tipo == 0) return
            if (f and Tipos.TERCEROS != 0 && !terceros) return
            if (f and Tipos.PROPIO != 0 && terceros) return
            val exc = f and Tipos.EXCEPCION != 0
            if (if (exc) permite else bloquea != 0) return
            val pd = posDominios.get(i)
            if (pd >= 0 && !valeDominio(texto(pd), hostPagina)) return
            val t = texto(posTexto.get(i))
            if (if (esHost) !host.regionMatches(desde, t, 0, maxOf(t.length, host.length - desde)) else !coincide(t, u, f)) return
            if (exc) permite = true else bloquea = if (f and Tipos.RASTREADOR != 0) 2 else 1
        }

        var p = 0
        while (true) {
            val desde = p
            cada(clave('h', host, desde)) { mirar(it, true, desde) }
            p = host.indexOf('.', p) + 1
            if (p == 0) break
        }
        var i = 0
        while (i < u.length) {
            if (!Tipos.esTrozo(u[i])) {
                i++
                continue
            }
            val ini = i
            while (i < u.length && Tipos.esTrozo(u[i])) i++
            if (i - ini >= 2) cada(clave('t', u, ini, i)) { mirar(it, false, 0) }
        }
        cada(clave('t', "")) { mirar(it, false, 0) }
        return when {
            bloquea == 0 || permite -> Resultado.PERMITIR
            bloquea == 2 -> Resultado.RASTREADOR
            else -> Resultado.ANUNCIO
        }
    }

    /** Excepciones para la página entera: [Tipos.DOCUMENTO], [Tipos.OCULTAR] y [Tipos.OCULTAR_GENERICO]. */
    fun excepcionesDePagina(url: String): Int {
        val u = url.lowercase()
        val host = hostDe(u)
        var r = 0
        fun mirar(i: Int, esHost: Boolean) {
            val f = banderas.get(i)
            if (f and Tipos.EXCEPCION == 0) return
            val m = f and (Tipos.DOCUMENTO or Tipos.OCULTAR or Tipos.OCULTAR_GENERICO)
            if (m == 0 || r and m == m) return
            val pd = posDominios.get(i)
            if (pd >= 0 && !valeDominio(texto(pd), host)) return
            val t = texto(posTexto.get(i))
            if (if (esHost) dentroDe(host, t) else coincide(t, u, f)) r = r or m
        }
        var p = 0
        while (true) {
            cada(clave('h', host, p)) { mirar(it, true) }
            p = host.indexOf('.', p) + 1
            if (p == 0) break
        }
        var i = 0
        while (i < u.length) {
            if (!Tipos.esTrozo(u[i])) {
                i++
                continue
            }
            val ini = i
            while (i < u.length && Tipos.esTrozo(u[i])) i++
            cada(clave('t', u, ini, i)) { mirar(it, false) }
        }
        return r
    }

    /** Selectores que hay que ocultar nada más abrir [host]: los suyos y, si [generales], los de cualquier página. */
    fun selectoresIniciales(host: String, generales: Boolean): List<String> {
        val exc = excepciones(host)
        val r = LinkedHashSet<String>()
        porDominio(host) { i ->
            if (banderas.get(i) and Tipos.EXCEPCION == 0 && vale(i, host)) r += texto(posTexto.get(i))
        }
        if (generales) cada(clave('c', "*")) { i -> if (vale(i, host)) r += texto(posTexto.get(i)) }
        r.removeAll(exc)
        return r.toList()
    }

    /** Selectores generales para las clases (".x") e ids ("#x") que la página acaba de usar. */
    fun selectoresPara(host: String, nombres: List<String>): List<String> {
        var exc: Set<String>? = null
        val r = ArrayList<String>()
        for (n in nombres) {
            if (n.length < 2) continue
            cada(clave('c', n)) { i ->
                val s = texto(posTexto.get(i))
                if (s.startsWith(n) && vale(i, host)) {
                    val e = exc ?: excepciones(host).also { exc = it }
                    if (s !in e) r += s
                }
            }
        }
        return r
    }

    private fun vale(i: Int, host: String): Boolean {
        val pd = posDominios.get(i)
        return pd < 0 || valeDominio(texto(pd), host)
    }

    private inline fun porDominio(host: String, f: (Int) -> Unit) {
        var p = 0
        while (true) {
            cada(clave('d', host, p), f)
            p = host.indexOf('.', p) + 1
            if (p == 0) break
        }
    }

    private fun excepciones(host: String): Set<String> {
        val r = HashSet<String>()
        porDominio(host) { i -> if (banderas.get(i) and Tipos.EXCEPCION != 0) r += texto(posTexto.get(i)) }
        return r
    }

    companion object {
        /** Host de una dirección, sin usuario ni puerto. Vacío si no tiene. */
        fun hostDe(url: String): String {
            val a = url.indexOf("://")
            if (a < 0) return ""
            var fin = a + 3
            while (fin < url.length && url[fin] != '/' && url[fin] != '?' && url[fin] != '#') fin++
            val h = url.substring(url.lastIndexOf('@', fin - 1).let { if (it > a) it + 1 else a + 3 }, fin)
            return h.substringBefore(':').lowercase()
        }

        fun dentroDe(host: String, dominio: String) =
            host.endsWith(dominio) && (host.length == dominio.length || host[host.length - dominio.length - 1] == '.')

        /** Aproximación al dominio registrable: dos etiquetas, o tres en sufijos como .com.co. */
        fun sitio(host: String): String {
            if (host.isNotEmpty() && host.last().isDigit()) return host
            val p = host.split('.')
            val n = if (p.size > 2 && p.last().length == 2 && (p[p.size - 2].length <= 3)) 3 else 2
            return p.takeLast(n).joinToString(".")
        }

        fun mismoSitio(a: String, b: String) = sitio(a) == sitio(b)

        /** Opción domain= de una regla: gana el dominio más específico. */
        internal fun valeDominio(lista: String, host: String): Boolean {
            var largo = -1
            var vale = true
            var hayPositivos = false
            for (d in lista.split('|')) {
                val no = d.startsWith("~")
                if (!no) hayPositivos = true
                val dom = if (no) d.substring(1) else d
                if (dom.length > largo && dentroDe(host, dom)) {
                    largo = dom.length
                    vale = !no
                }
            }
            return if (largo < 0) !hayPositivos else vale
        }

        internal fun coincide(p: String, u: String, banderas: Int): Boolean {
            val fin = banderas and Tipos.ANCLA_FIN != 0
            if (banderas and Tipos.ANCLA_INICIO != 0) return desde(p, u, 0, false, fin)
            if (banderas and Tipos.ANCLA_HOST == 0) return desde(p, u, 0, true, fin)
            var i = u.indexOf("://") + 3
            if (i < 3) return false
            while (true) {
                if (desde(p, u, i, false, fin)) return true
                while (i < u.length && u[i] != '.' && u[i] != '/' && u[i] != '?' && u[i] != ':') i++
                if (i >= u.length || u[i] != '.') return false
                i++
            }
        }

        private fun separador(c: Char) = !(c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-' || c == '.' || c == '%')

        /** Comodines: '*' cualquier cosa, '^' un separador o el final. */
        private fun desde(p: String, u: String, inicio: Int, libre: Boolean, fin: Boolean): Boolean {
            var i = inicio
            var j = 0
            var estrella = if (libre) 0 else -1
            var marca = inicio
            while (true) {
                if (j == p.length) {
                    if (!fin || i == u.length) return true
                } else if (p[j] == '*') {
                    estrella = ++j
                    marca = i
                    continue
                } else if (i == u.length) {
                    return p[j] == '^' && j == p.length - 1
                } else if (p[j] == u[i] || (p[j] == '^' && separador(u[i]))) {
                    i++
                    j++
                    continue
                }
                if (estrella < 0 || marca >= u.length) return false
                i = ++marca
                j = estrella
            }
        }
    }
}

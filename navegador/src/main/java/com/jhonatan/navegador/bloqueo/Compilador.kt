package com.jhonatan.navegador.bloqueo

import com.jhonatan.navegador.bloqueo.Tipos.clave
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.io.Reader

/**
 * Convierte listas con sintaxis de Adblock Plus (EasyList) en un índice binario ordenado.
 * El motor lo lee mapeado desde el disco: casi no ocupa memoria propia.
 *
 * No admite expresiones regulares, scriptlets ni selectores extendidos (#?#, #$#): se ignoran.
 */
class Compilador {
    private val textos = ByteArrayOutputStream(1 shl 21)
    private val repetidos = HashMap<String, Int>()
    private var claves = IntArray(1 shl 16)
    private var banderas = IntArray(1 shl 16)
    private var posTexto = IntArray(1 shl 16)
    private var posDominios = IntArray(1 shl 16)
    var total = 0
        private set
    var ignoradas = 0
        private set

    fun agregar(lista: Reader, rastreadores: Boolean) {
        lista.buffered().forEachLine { linea(it.trim(), rastreadores) }
    }

    private fun linea(l: String, rastreadores: Boolean) {
        if (l.isEmpty() || l[0] == '!' || l[0] == '[') return
        val m = l.indexOf('#')
        if (m >= 0 && m + 1 < l.length) {
            when {
                l.startsWith("##+js", m) || l.startsWith("#?#", m) || l.startsWith("#$#", m) || l.startsWith("#@?#", m) -> {
                    ignoradas++
                    return
                }
                l.startsWith("##", m) -> return cosmetica(l.substring(0, m), l.substring(m + 2), false)
                l.startsWith("#@#", m) -> return cosmetica(l.substring(0, m), l.substring(m + 3), true)
            }
        }
        red(l, rastreadores)
    }

    private fun cosmetica(dominios: String, selector: String, excepcion: Boolean) {
        if (selector.contains(":-abp-") || selector.contains(":has-text") || selector.contains(":style(") ||
            selector.contains('{') || selector.contains(":xpath") || selector.contains(":remove")
        ) {
            ignoradas++
            return
        }
        val texto = texto(selector)
        val exc = if (excepcion) Tipos.EXCEPCION else 0
        val lista = dominios.lowercase().split(',').filter { it.isNotEmpty() }
        val si = lista.filter { it[0] != '~' }
        if (si.isEmpty()) {
            if (excepcion) return // Una excepción general anula la regla: no ocurre en estas listas.
            val doms = if (lista.isEmpty()) -1 else repetido(lista.joinToString("|"))
            poner(claveSimple(selector), 0, texto, doms)
        } else {
            val no = lista.filter { it[0] == '~' }
            val doms = if (no.isEmpty()) -1 else repetido(no.joinToString("|"))
            for (d in si) poner(clave('d', d), exc, texto, doms)
        }
    }

    /** ".clase…" y "#id…" se buscan por ese nombre; el resto se aplica siempre. */
    private fun claveSimple(s: String): Int {
        if (s[0] != '.' && s[0] != '#') return clave('c', "*")
        if (s.contains(',')) return clave('c', "*")
        var i = 1
        while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '-' || s[i] == '_')) i++
        if (i == 1 || (i < s.length && s[i] == '\\')) return clave('c', "*")
        return clave('c', s, 0, i)
    }

    private fun red(l: String, rastreadores: Boolean) {
        var banderas = if (rastreadores) Tipos.RASTREADOR else 0
        var p = l
        if (p.startsWith("@@")) {
            banderas = banderas or Tipos.EXCEPCION
            p = p.substring(2)
        }
        var tipos = Tipos.RED
        var doms = -1
        val corte = p.lastIndexOf('$')
        if (corte >= 0 && OPCIONES.matches(p.substring(corte + 1))) {
            var mas = 0
            var menos = 0
            for (o in p.substring(corte + 1).split(',')) {
                val no = o.startsWith("~")
                val nombre = o.removePrefix("~").substringBefore('=')
                val bit = TIPOS[nombre]
                when {
                    bit != null -> if (no) menos = menos or bit else mas = mas or bit
                    nombre == "third-party" || nombre == "3p" -> banderas = banderas or if (no) Tipos.PROPIO else Tipos.TERCEROS
                    nombre == "domain" -> doms = repetido(o.substringAfter('=').lowercase())
                    nombre == "match-case" || nombre == "important" -> Unit
                    else -> {
                        ignoradas++
                        return
                    }
                }
            }
            if (mas != 0) tipos = mas else if (menos != 0) tipos = tipos and menos.inv()
            p = p.substring(0, corte)
        }
        if (p.length > 1 && p[0] == '/' && p.last() == '/' && REGEX.containsMatchIn(p)) {
            ignoradas++
            return
        }
        p = p.lowercase()
        if (p.startsWith("||")) {
            p = p.substring(2)
            banderas = banderas or Tipos.ANCLA_HOST
            if (HOST.matches(p)) {
                val host = p.removeSuffix("^")
                poner(clave('h', host), banderas or tipos, texto(host), doms)
                return
            }
        } else if (p.startsWith("|")) {
            p = p.substring(1)
            banderas = banderas or Tipos.ANCLA_INICIO
        }
        if (p.endsWith("|")) {
            p = p.dropLast(1)
            banderas = banderas or Tipos.ANCLA_FIN
        }
        p = p.trim('*')
        if (p.length < 3 && doms == -1) {
            ignoradas++
            return
        }
        poner(claveTrozo(p, banderas), banderas or tipos, texto(p), doms)
    }

    /** El trozo más largo que en la dirección aparecerá siempre entero. */
    private fun claveTrozo(p: String, banderas: Int): Int {
        var mejor = 0
        var fin = 0
        var i = 0
        while (i < p.length) {
            if (!Tipos.esTrozo(p[i])) {
                i++
                continue
            }
            val ini = i
            while (i < p.length && Tipos.esTrozo(p[i])) i++
            val izq = if (ini == 0) banderas and (Tipos.ANCLA_HOST or Tipos.ANCLA_INICIO) != 0 else p[ini - 1] != '*'
            val der = if (i == p.length) banderas and Tipos.ANCLA_FIN != 0 else p[i] != '*'
            if (izq && der && i - ini > fin - mejor && p.substring(ini, i) !in COMUNES) {
                mejor = ini
                fin = i
            }
        }
        return if (fin - mejor < 2) clave('t', "") else clave('t', p, mejor, fin)
    }

    private fun poner(clave: Int, banderas: Int, texto: Int, dominios: Int) {
        if (total == claves.size) {
            val n = total * 2
            claves = claves.copyOf(n)
            this.banderas = this.banderas.copyOf(n)
            posTexto = posTexto.copyOf(n)
            posDominios = posDominios.copyOf(n)
        }
        claves[total] = clave
        this.banderas[total] = banderas
        posTexto[total] = texto
        posDominios[total] = dominios
        total++
    }

    private fun texto(s: String): Int {
        val pos = textos.size()
        val b = s.toByteArray(Charsets.UTF_8)
        textos.write(b.size shr 8)
        textos.write(b.size and 255)
        textos.write(b, 0, b.size)
        return pos
    }

    private fun repetido(s: String) = repetidos.getOrPut(s) { texto(s) }

    fun escribir(salida: OutputStream) {
        val orden = LongArray(total) { (claves[it].toLong() shl 32) or it.toLong() }
        orden.sort()
        DataOutputStream(salida.buffered(1 shl 16)).run {
            writeInt(Tipos.MAGIA)
            writeInt(total)
            for (o in orden) writeInt((o shr 32).toInt())
            for (o in orden) writeInt(banderas[o.toInt()])
            for (o in orden) writeInt(posTexto[o.toInt()])
            for (o in orden) writeInt(posDominios[o.toInt()])
            textos.writeTo(this)
            flush()
        }
    }

    private companion object {
        val OPCIONES = Regex("~?[a-z0-9-]+(=[^,]*)?(,~?[a-z0-9-]+(=[^,]*)?)*")
        val REGEX = Regex("""[\\\[\](){}|+?$]""")
        val HOST = Regex("""[a-z0-9._-]+\^""")
        val COMUNES = setOf("http", "https", "www", "com", "net", "org", "js", "html", "php", "img", "images", "static", "cdn", "api", "min")
        val TIPOS = mapOf(
            "script" to Tipos.SCRIPT, "image" to Tipos.IMAGEN, "stylesheet" to Tipos.ESTILO,
            "xmlhttprequest" to Tipos.XHR, "xhr" to Tipos.XHR, "subdocument" to Tipos.MARCO,
            "media" to Tipos.MEDIO, "font" to Tipos.FUENTE, "other" to Tipos.OTRO, "ping" to Tipos.OTRO,
            "object" to Tipos.OTRO, "websocket" to Tipos.OTRO, "popup" to Tipos.EMERGENTE,
            "document" to Tipos.DOCUMENTO, "elemhide" to Tipos.OCULTAR, "generichide" to Tipos.OCULTAR_GENERICO,
        )
    }
}

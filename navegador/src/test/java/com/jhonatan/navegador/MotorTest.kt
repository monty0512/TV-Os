package com.jhonatan.navegador

import com.jhonatan.navegador.bloqueo.Compilador
import com.jhonatan.navegador.bloqueo.Motor
import com.jhonatan.navegador.bloqueo.Motor.Resultado.ANUNCIO
import com.jhonatan.navegador.bloqueo.Motor.Resultado.PERMITIR
import com.jhonatan.navegador.bloqueo.Motor.Resultado.RASTREADOR
import com.jhonatan.navegador.bloqueo.Tipos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer

class MotorTest {
    private fun motor(reglas: String, rastreo: String = ""): Motor {
        val c = Compilador()
        c.agregar(reglas.reader(), false)
        c.agregar(rastreo.reader(), true)
        return Motor(ByteBuffer.wrap(ByteArrayOutputStream().also { c.escribir(it) }.toByteArray()))
    }

    private fun Motor.ver(url: String, tipo: Int = Tipos.SCRIPT, pagina: String = "diario.com") = consultar(url, tipo, pagina)

    @Test fun `host y subdominios`() {
        val m = motor("||ads.net^", "||mide.net^\$third-party")
        assertEquals(ANUNCIO, m.ver("https://ads.net/a.js"))
        assertEquals(ANUNCIO, m.ver("https://x.y.ads.net:8080/a.js"))
        assertEquals(PERMITIR, m.ver("https://noads.net/a.js"))
        assertEquals(PERMITIR, m.ver("https://ads.net.co/a.js"))
        assertEquals(PERMITIR, m.ver("https://diario.com/?u=ads.net"))
        assertEquals(RASTREADOR, m.ver("https://mide.net/p"))
        assertEquals(PERMITIR, m.ver("https://mide.net/p", pagina = "www.mide.net"))
    }

    @Test fun `patrones con comodines y anclas`() {
        val m = motor("/banner/*/ad_\n||cdn.com/pub^\n|https://uno.\n.swf|\n-ad-728x")
        assertEquals(ANUNCIO, m.ver("https://a.com/banner/x/y/ad_1.png"))
        assertEquals(PERMITIR, m.ver("https://a.com/banner/ad.png"))
        assertEquals(ANUNCIO, m.ver("https://z.cdn.com/pub?x"))
        assertEquals(ANUNCIO, m.ver("https://cdn.com/pub"))
        assertEquals(PERMITIR, m.ver("https://cdn.com/publico"))
        assertEquals(ANUNCIO, m.ver("https://uno.org/"))
        assertEquals(PERMITIR, m.ver("https://a.com/https://uno.org"))
        assertEquals(ANUNCIO, m.ver("https://a.com/x.swf"))
        assertEquals(PERMITIR, m.ver("https://a.com/x.swf?1"))
        assertEquals(ANUNCIO, m.ver("https://a.com/top-ad-728x90.gif"))
    }

    @Test fun `tipos, dominios y excepciones`() {
        val m = motor("||a.net^\$image\n/promo.js\$domain=diario.com|~foro.diario.com\n||b.net^\n@@||b.net/bueno.js\$script\n||p.net^\$popup")
        assertEquals(ANUNCIO, m.ver("https://a.net/x", Tipos.IMAGEN))
        assertEquals(PERMITIR, m.ver("https://a.net/x", Tipos.SCRIPT))
        assertEquals(ANUNCIO, m.ver("https://z.com/promo.js"))
        assertEquals(PERMITIR, m.ver("https://z.com/promo.js", pagina = "foro.diario.com"))
        assertEquals(PERMITIR, m.ver("https://z.com/promo.js", pagina = "otro.com"))
        assertEquals(PERMITIR, m.ver("https://b.net/bueno.js"))
        assertEquals(ANUNCIO, m.ver("https://b.net/malo.js"))
        assertEquals(PERMITIR, m.ver("https://p.net/"))
        assertEquals(ANUNCIO, m.ver("https://p.net/", Tipos.EMERGENTE))
    }

    @Test fun `ocultar elementos`() {
        val m = motor("##.pub\n###anuncio\n##.pub > .x\n##div[data-ad]\ndiario.com##.caja\ndiario.com#@##anuncio\n~z.com##.menosz\n@@||libre.com^\$generichide\na.com#?#.b:has-text(c)")
        assertEquals(listOf(".caja", "div[data-ad]"), m.selectoresIniciales("www.diario.com", true))
        assertEquals(listOf(".caja"), m.selectoresIniciales("diario.com", false))
        assertEquals(setOf(".pub", ".pub > .x"), m.selectoresPara("diario.com", listOf(".pub", "#anuncio", ".nada")).toSet())
        assertEquals(listOf("#anuncio"), m.selectoresPara("otro.com", listOf("#anuncio")))
        assertTrue(m.selectoresPara("z.com", listOf(".menosz")).isEmpty())
        assertEquals(Tipos.OCULTAR_GENERICO, m.excepcionesDePagina("https://www.libre.com/a"))
        assertEquals(0, m.excepcionesDePagina("https://diario.com/a"))
    }

    @Test fun `sitios y hosts`() {
        assertEquals("a.com", Motor.hostDe("https://u:p@A.com:80/x@y"))
        assertTrue(Motor.mismoSitio("cdn.eltiempo.com", "www.eltiempo.com"))
        assertTrue(Motor.mismoSitio("a.gov.co", "b.a.gov.co"))
        assertFalse(Motor.mismoSitio("a.com.co", "b.com.co"))
    }

    /** Con las listas reales que lleva la app. */
    @Test fun `listas reales`() {
        val bytes = File("src/main/assets/bloqueo.bin").readBytes()
        val m = Motor(ByteBuffer.wrap(bytes))
        assertTrue(m.reglas > 120_000)
        for (u in listOf(
            "https://securepubads.g.doubleclick.net/tag/js/gpt.js", "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
        )) assertEquals(u, ANUNCIO, m.ver(u))
        // La verificación de Google no se puede tocar: sin ella no deja demostrar que no eres un robot.
        for (u in listOf("https://www.google.com/recaptcha/api.js", "https://www.google.com/recaptcha/enterprise.js", "https://www.gstatic.com/recaptcha/releases/x/recaptcha__es.js",
            "https://www.google.com/recaptcha/api2/reload?k=x", "https://www.google.com/recaptcha/api2/payload?p=x", "https://www.google.com/xjs/_/js/k=xjs.s.es.x"))
            for (t in listOf(Tipos.SCRIPT, Tipos.XHR, Tipos.MARCO, Tipos.IMAGEN)) assertEquals(u, PERMITIR, m.consultar(u, t, "www.google.com"))
        // EasyPrivacy los trae como rastreadores.
        for (u in listOf("https://cdn.taboola.com/libtrc/x/loader.js", "https://static.criteo.net/js/ld/publishertag.js"))
            assertEquals(u, RASTREADOR, m.ver(u))
        for (u in listOf("https://www.google-analytics.com/analytics.js", "https://sb.scorecardresearch.com/beacon.js"))
            assertEquals(u, RASTREADOR, m.ver(u))
        for (u in listOf(
            "https://www.eltiempo.com/js/main.js", "https://es.wikipedia.org/w/load.php", "https://code.jquery.com/jquery-3.7.1.min.js",
            "https://cdn.jsdelivr.net/npm/bootstrap/dist/js/bootstrap.min.js", "https://www.google.com/search?q=recetas",
        )) assertEquals(u, PERMITIR, m.ver(u))
        val t = System.nanoTime()
        repeat(2000) { m.ver("https://www.eltiempo.com/files/image_640_428/uploads/2026/12/28/foto$it.jpeg?v=$it", Tipos.IMAGEN) }
        println("consulta: ${(System.nanoTime() - t) / 2000 / 1000} µs")
    }
}

/** Crea assets/bloqueo.bin. Uso: LISTAS=<carpeta con easylist.txt, easylistspanish.txt y easyprivacy.txt> ./gradlew :navegador:testDebugUnitTest --tests '*CrearIndice*' */
class CrearIndice {
    @Test fun crear() {
        val dir = System.getenv("LISTAS")?.let(::File) ?: return
        val t = System.nanoTime()
        val c = Compilador()
        for (n in listOf("easylist", "easylistspanish", "easyprivacy")) c.agregar(File(dir, "$n.txt").reader(), n == "easyprivacy")
        File("src/main/assets/bloqueo.bin").outputStream().use { c.escribir(it) }
        println("reglas ${c.total}, ignoradas ${c.ignoradas}, ${(System.nanoTime() - t) / 1_000_000} ms")
    }
}

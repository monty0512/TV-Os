package com.jhonatan.navegador

import org.junit.Assert.assertEquals
import org.junit.Test

class DireccionesTest {
    private fun r(t: String) = Direcciones.resolver(t, Direcciones.BUSCADORES[0])

    @Test fun direcciones() {
        assertEquals("https://eltiempo.com", r(" eltiempo.com "))
        assertEquals("https://es.wikipedia.org/wiki/Ñandú", r("es.wikipedia.org/wiki/Ñandú"))
        assertEquals("http://192.168.1.1", r("192.168.1.1"))
        assertEquals("HTTPS://a.co", r("HTTPS://a.co"))
        assertEquals("https://www.google.com/search?q=recetas+f%C3%A1ciles", r("recetas fáciles"))
        assertEquals("https://www.google.com/search?q=recetas", r("recetas"))
        assertEquals("https://www.google.com/search?q=javascript%3Aalert%281%29", r("javascript:alert(1)"))
        assertEquals("https://www.google.com/search?q=a.b+c", r("a.b c"))
    }
}

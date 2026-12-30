package com.jhonatan.navegador.bloqueo

/** Bits compartidos por el compilador de listas y el motor. */
internal object Tipos {
    const val SCRIPT = 1
    const val IMAGEN = 2
    const val ESTILO = 4
    const val XHR = 8
    const val MARCO = 16
    const val MEDIO = 32
    const val FUENTE = 64
    const val OTRO = 128
    const val RED = 255
    const val EMERGENTE = 256
    const val DOCUMENTO = 512
    const val OCULTAR = 1024
    const val OCULTAR_GENERICO = 2048

    // Banderas de cada entrada (bits 12 en adelante; los 12 primeros son el tipo).
    const val EXCEPCION = 1 shl 12
    const val TERCEROS = 1 shl 13
    const val PROPIO = 1 shl 14
    const val RASTREADOR = 1 shl 15
    const val ANCLA_HOST = 1 shl 16
    const val ANCLA_INICIO = 1 shl 17
    const val ANCLA_FIN = 1 shl 18

    const val MAGIA = 0x4E415631 // "NAV1"

    /** FNV-1a. El prefijo separa los espacios de claves: h (host), t (trozo), c (clase o id), d (dominio). */
    fun clave(espacio: Char, texto: String, desde: Int = 0, hasta: Int = texto.length): Int {
        var h = (-0x7ee3623b xor espacio.code) * 0x01000193
        for (i in desde until hasta) h = (h xor texto[i].code) * 0x01000193
        return h
    }

    fun esTrozo(c: Char) = c in 'a'..'z' || c in '0'..'9' || c == '%'
}

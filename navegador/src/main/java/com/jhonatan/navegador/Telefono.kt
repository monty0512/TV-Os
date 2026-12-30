package com.jhonatan.navegador

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import kotlin.concurrent.thread

/**
 * Recibe un texto escrito en el celular. Solo escucha con la ventana del código abierta, y solo
 * responde a la dirección del código, que cambia cada vez.
 */
class Telefono(private val alLlegar: (String) -> Unit) {
    private var servidor: ServerSocket? = null
    private val clave = SecureRandom().let { r -> String(CharArray(8) { "abcdefghjkmnpqrstuvwxyz23456789"[r.nextInt(31)] }) }

    /** Dirección para el código, o null si no hay red. */
    fun abrir(): String? {
        val ip = direccion() ?: return null
        val s = runCatching { ServerSocket(0) }.getOrNull() ?: return null
        servidor = s
        thread(isDaemon = true, name = "telefono") {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                runCatching { c.use(::atender) }
            }
        }
        return "http://$ip:${s.localPort}/$clave"
    }

    fun cerrar() {
        runCatching { servidor?.close() }
        servidor = null
    }

    private fun atender(c: Socket) {
        c.soTimeout = 8_000
        val e = c.getInputStream().bufferedReader()
        val pedido = e.readLine()?.take(300)?.split(' ') ?: return
        var largo = 0
        var n = 0
        while (true) {
            val l = e.readLine() ?: return
            if (l.isEmpty()) break
            if (++n > 100) return
            if (l.startsWith("content-length:", true)) largo = l.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        val (estado, cuerpo) = when {
            pedido.getOrNull(1) != "/$clave" -> "404 Not Found" to "Vuelve a leer el código del TV."
            pedido[0] == "POST" && largo in 1..8_000 -> {
                val b = CharArray(largo)
                var leidos = 0
                while (leidos < largo) {
                    val k = e.read(b, leidos, largo - leidos)
                    if (k < 0) break
                    leidos += k
                }
                val t = URLDecoder.decode(String(b, 0, leidos).substringAfter("t=", ""), "UTF-8").replace(Regex("\\s+"), " ").trim().take(2000)
                if (t.isNotEmpty()) pantalla.post { alLlegar(t) }
                "200 OK" to "Listo. Mira el TV.<p><a href=\"/$clave\">Escribir otra cosa</a>"
            }
            else -> "200 OK" to FORMULARIO
        }
        val html = (CABEZA + cuerpo).toByteArray()
        c.getOutputStream().run {
            write("HTTP/1.1 $estado\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${html.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray())
            write(html)
            flush()
        }
    }

    companion object {
        private const val CABEZA = "<!doctype html><html lang=es><meta charset=utf-8><meta name=viewport content='width=device-width'><title>Navegador del TV</title>" +
            "<style>body{font:18px system-ui;background:#0f1115;color:#e8eaf0;padding:24px;max-width:480px;margin:auto}a{color:#5b8cff}" +
            "input,button{font:inherit;width:100%;box-sizing:border-box;padding:15px;border-radius:14px;border:0;margin-top:14px}" +
            "input{background:#2b2e36;color:#fff}button{background:#5b8cff;color:#0b1020;font-weight:700}</style><h2>Navegador del TV</h2>"
        private const val FORMULARIO = "Escribe una búsqueda o una dirección." +
            "<form method=post><input name=t autofocus autocomplete=off autocapitalize=none maxlength=1500 required><button>Abrir en el TV</button></form>"

        private fun direccion() = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()

        fun qr(t: String, lado: Int): Bitmap {
            val m = QRCodeWriter().encode(t, BarcodeFormat.QR_CODE, lado, lado, mapOf(EncodeHintType.MARGIN to 1))
            return Bitmap.createBitmap(IntArray(lado * lado) { if (m.get(it % lado, it / lado)) -0x1000000 else -1 }, lado, lado, Bitmap.Config.RGB_565)
        }
    }
}

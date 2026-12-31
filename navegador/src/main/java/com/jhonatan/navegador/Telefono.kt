package com.jhonatan.navegador

import android.graphics.Bitmap
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * El celular como control para escribir y elegir. Empieza a escuchar al mostrar el código por primera
 * vez, y solo responde a su dirección secreta, que dura hasta que se cierra el navegador. Con el
 * navegador fuera de la pantalla no escucha.
 */
class Telefono(private val act: NavegadorActivity) {
    private val clave = SecureRandom().let { r -> String(CharArray(12) { "abcdefghjkmnpqrstuvwxyz23456789"[r.nextInt(31)] }) }
    private var servidor: ServerSocket? = null
    private var puerto = 0
    private var conectado = false
    private val hilos = ThreadPoolExecutor(0, 6, 20, TimeUnit.SECONDS, SynchronousQueue())
    private val pagina by lazy { act.assets.open("celular.html").use { it.readBytes() } }

    /** Dirección para el código, o null si no hay red. */
    fun abrir(): String? {
        val ip = direccion() ?: return null
        if (servidor == null && !escuchar()) return null
        return "http://$ip:$puerto/$clave"
    }

    /** Al volver al navegador, el celular sigue con el mismo enlace. */
    fun reanudar() {
        if (puerto != 0 && servidor == null) escuchar()
    }

    fun pausar() {
        runCatching { servidor?.close() }
        servidor = null
    }

    private fun escuchar(): Boolean {
        val s = try {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(puerto)) }
        } catch (e: Exception) {
            Log.w(TAG, "celular: ${e.message}")
            return false
        }
        servidor = s
        puerto = s.localPort
        thread(isDaemon = true, name = "telefono") {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                try {
                    hilos.execute { runCatching { c.use(::atender) } }
                } catch (_: RejectedExecutionException) { // Demasiadas a la vez.
                    runCatching { c.close() }
                }
            }
        }
        return true
    }

    private fun atender(c: Socket) {
        c.soTimeout = 8_000
        val e = c.getInputStream().bufferedReader()
        val pedido = e.readLine()?.take(3000)?.split(' ') ?: return
        var largo = 0
        var n = 0
        while (true) {
            val l = e.readLine() ?: return
            if (l.isEmpty()) break
            if (++n > 100) return
            if (l.startsWith("content-length:", true)) largo = l.substringAfter(':').trim().toIntOrNull() ?: 0
        }
        val ruta = pedido.getOrNull(1).orEmpty()
        val camino = ruta.substringBefore('?')
        if (camino != "/$clave" && !camino.startsWith("/$clave/")) return responder(c, "404 Not Found", "text/plain", "Vuelve a leer el código del TV.".toByteArray())
        val accion = camino.removePrefix("/$clave").trim('/')
        if (pedido[0] == "GET") when (accion) {
            "" -> {
                responder(c, "200 OK", "text/html", pagina)
                enPantalla { if (!conectado) { conectado = true; act.alConectarCelular() } }
            }
            "estado" -> json(c, estado())
            "sugerir" -> json(c, sugerir(URLDecoder.decode(ruta.substringAfter("?q=", ""), "UTF-8").take(300)))
            else -> responder(c, "404 Not Found", "text/plain", ByteArray(0))
        } else if (pedido[0] == "POST" && largo in 1..20_000) {
            // El cuerpo es JSON en ASCII, así que cada letra es un byte.
            val b = CharArray(largo)
            var leidos = 0
            while (leidos < largo) {
                val k = e.read(b, leidos, largo - leidos)
                if (k < 0) return
                leidos += k
            }
            val o = JSONObject(String(b))
            val ok = when (accion) {
                "abrir" -> o.optString("t").trim().take(2000).let { t -> t.isNotEmpty().also { si -> if (si) enPantalla { act.abrirDelCelular(t) } } }
                "elegir" -> { enPantalla { act.elegirDelCelular(o.optString("h")) }; true }
                "atras" -> { enPantalla { act.atrasDelCelular() }; true }
                "inicio" -> { enPantalla { act.inicioDelCelular() }; true }
                else -> false
            }
            json(c, JSONObject().put("ok", ok))
        } else responder(c, "405 Method Not Allowed", "text/plain", ByteArray(0))
    }

    private fun enPantalla(f: () -> Unit) = pantalla.post { if (servidor != null) f() }

    private fun estado(): JSONObject {
        val r = CompletableFuture<JSONObject>()
        pantalla.post { act.estadoParaCelular { r.complete(it) } }
        return runCatching { r.get(4, TimeUnit.SECONDS) }.getOrNull() ?: JSONObject()
    }

    private fun sugerir(q: String): JSONObject {
        val propias = CompletableFuture<List<Opcion>>()
        pantalla.post { propias.complete(Sugerencias.propias(q)) }
        val web = if (Sugerencias.merece(q)) Sugerencias.web(act.buscador, Pagina.agente(act), q) else emptyList()
        val l = Sugerencias.juntar(web, runCatching { propias.get(2, TimeUnit.SECONDS) }.getOrNull().orEmpty())
        return JSONObject().put("q", q).put("l", JSONArray(l.map {
            JSONObject().put("t", it.texto).put("u", it.destino).put("i", when (it.icono) { R.drawable.ic_star -> "favorito"; R.drawable.ic_history -> "visto"; else -> "buscar" })
        }))
    }

    private fun json(c: Socket, o: JSONObject) = responder(c, "200 OK", "application/json", o.toString().toByteArray())

    private fun responder(c: Socket, estado: String, tipo: String, b: ByteArray) = c.getOutputStream().run {
        write(("HTTP/1.1 $estado\r\nContent-Type: $tipo; charset=utf-8\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\n" +
            "Referrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n").toByteArray())
        write(b)
        flush()
    }

    companion object {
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

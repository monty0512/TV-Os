package com.jhonatan.tvos.link

import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket

class LinkRequest(val method: String, val path: String, val query: Map<String, String>, val token: String?, val body: ByteArray) {
    /** Cuerpo JSON; vacío si no hay. Lanza [JSONException] si no es un objeto JSON. */
    val json: JSONObject by lazy { if (body.isEmpty()) JSONObject() else JSONObject(String(body, Charsets.UTF_8)) }
}

class LinkResponse(val status: Int, val type: String, val body: ByteArray) {
    companion object {
        fun json(o: JSONObject, status: Int = 200) = LinkResponse(status, "application/json; charset=utf-8", o.toString().toByteArray())
        fun ok() = json(JSONObject().put("ok", true))
        fun error(status: Int, why: String) = json(JSONObject().put("error", why), status)
    }
}

/**
 * Servidor HTTPS mínimo para el móvil, sin librerías. Acepta conexiones que se reutilizan,
 * con límites de hilos, tamaño y tiempo para no cargar una TV con poca memoria.
 */
class LinkServer(
    private val identity: LinkIdentity,
    private val ports: List<Int>,
    private val log: (String) -> Unit = {},
    /** Tamaño máximo del cuerpo según la ruta y la clave. */
    private val maxBody: (path: String, token: String?) -> Int = { _, _ -> MAX_BODY },
    private val handle: (LinkRequest) -> LinkResponse,
) {
    private var server: ServerSocket? = null
    private var pool: ThreadPoolExecutor? = null
    private val open = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Socket, Boolean>())

    /** Puerto en el que escucha, o null si está cerrado. */
    @Volatile
    var port: Int? = null
        private set

    @Synchronized
    fun start(address: InetAddress? = null): Boolean {
        if (server != null) return true
        val socket = ports.firstNotNullOfOrNull { p -> runCatching { ServerSocket(p, 16, address) }.getOrNull() } ?: return false
        val workers = ThreadPoolExecutor(0, MAX_CLIENTS, 20, TimeUnit.SECONDS, SynchronousQueue()) { r ->
            Thread(r, "tvdeck").apply { isDaemon = true }
        }
        server = socket
        pool = workers
        port = socket.localPort
        Thread({
            while (!socket.isClosed) {
                val plain = try { socket.accept() } catch (_: Exception) { if (socket.isClosed) break else continue }
                open += plain
                try {
                    workers.execute { serve(plain) }
                } catch (_: RejectedExecutionException) {
                    close(plain) // Demasiados a la vez: el móvil reintenta.
                }
            }
        }, "tvdeck-accept").apply { isDaemon = true }.start()
        return true
    }

    @Synchronized
    fun stop() {
        runCatching { server?.close() }
        open.toList().forEach(::close)
        pool?.shutdown()
        server = null
        pool = null
        port = null
    }

    private fun close(s: Socket) {
        open -= s
        runCatching { s.close() }
    }

    private fun serve(plain: Socket) {
        try {
            plain.soTimeout = HANDSHAKE_MS
            plain.tcpNoDelay = true
            val tls = identity.tls.socketFactory.createSocket(plain, plain.inetAddress.hostAddress, plain.port, true) as SSLSocket
            tls.useClientMode = false
            tls.startHandshake()
            val input = BufferedInputStream(tls.inputStream)
            while (true) {
                plain.soTimeout = IDLE_MS
                val head = head(input) ?: break
                plain.soTimeout = HANDSHAKE_MS
                val (request, keep) = when (val r = read(head, input)) {
                    is Read.Ok -> r.request to r.keep
                    is Read.Bad -> { write(tls, LinkResponse.error(r.status, r.why), false); break }
                }
                val response = try {
                    handle(request)
                } catch (_: JSONException) {
                    LinkResponse.error(400, "peticion")
                } catch (e: Exception) {
                    log("${request.method} ${request.path}: ${e.javaClass.simpleName} ${e.message}")
                    LinkResponse.error(500, "interno")
                }
                write(tls, response, keep)
                if (!keep) break
            }
            runCatching { tls.close() }
        } catch (_: Exception) {
            // Conexión cortada, vencida o que no habla TLS.
        } finally {
            close(plain)
        }
    }

    private sealed interface Read {
        class Ok(val request: LinkRequest, val keep: Boolean) : Read
        class Bad(val status: Int, val why: String) : Read
    }

    /** Línea de petición y cabeceras, o null si el móvil cerró o mandó demasiado. */
    private fun head(input: InputStream): List<String>? {
        val out = ByteArrayOutputStream()
        var end = 0
        while (end < 4) {
            val b = input.read()
            if (b < 0) return null
            out.write(b)
            if (out.size() > MAX_HEAD) return null
            end = if (b == if (end % 2 == 0) '\r'.code else '\n'.code) end + 1 else if (b == '\r'.code) 1 else 0
        }
        return out.toString("ISO-8859-1").trimEnd().split("\r\n")
    }

    private fun read(head: List<String>, input: InputStream): Read {
        val first = head[0].split(' ')
        if (first.size != 3 || !first[1].startsWith("/")) return Read.Bad(400, "peticion")
        val headers = head.drop(1).associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':', "").trim() }
        if ("transfer-encoding" in headers) return Read.Bad(411, "longitud")
        val length = headers["content-length"]?.let { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return Read.Bad(400, "longitud") } ?: 0
        val token = headers["authorization"]?.takeIf { it.startsWith("Bearer ") }?.removePrefix("Bearer ")?.trim()
        if (length > maxBody(first[1].substringBefore('?'), token)) return Read.Bad(413, "tamano")
        val body = ByteArray(length)
        var got = 0
        while (got < length) {
            val n = input.read(body, got, length - got)
            if (n < 0) return Read.Bad(400, "cortada")
            got += n
        }
        val query = try {
            first[1].substringAfter('?', "").split('&').filter { it.contains('=') }
                .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        } catch (_: IllegalArgumentException) {
            return Read.Bad(400, "peticion")
        }
        return Read.Ok(
            LinkRequest(first[0], first[1].substringBefore('?'), query, token, body),
            keep = headers["connection"]?.lowercase() != "close",
        )
    }

    private fun write(socket: Socket, r: LinkResponse, keep: Boolean) {
        val head = "HTTP/1.1 ${r.status} ${REASONS[r.status] ?: "Error"}\r\nContent-Type: ${r.type}\r\nContent-Length: ${r.body.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: ${if (keep) "keep-alive" else "close"}\r\n\r\n"
        socket.getOutputStream().apply {
            write(head.toByteArray(Charsets.US_ASCII) + r.body)
            flush()
        }
    }

    companion object {
        const val MAX_BODY = 16_384
        private const val MAX_CLIENTS = 8
        private const val MAX_HEAD = 8_192
        private const val HANDSHAKE_MS = 8_000
        private const val IDLE_MS = 30_000
        private val REASONS = mapOf(200 to "OK", 400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found", 405 to "Method Not Allowed",
            409 to "Conflict", 411 to "Length Required", 413 to "Payload Too Large", 500 to "Internal Server Error", 503 to "Service Unavailable")
    }
}

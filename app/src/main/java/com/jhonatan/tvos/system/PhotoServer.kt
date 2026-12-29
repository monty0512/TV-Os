package com.jhonatan.tvos.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.text.TextUtils
import android.util.Log
import com.jhonatan.tvos.R
import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Página para enviar una foto desde el navegador del celular, en la misma red. Solo existe mientras su ventana está
 * abierta y su dirección lleva una clave al azar que nada más está en el código QR.
 * [take] guarda la foto (fuera del hilo principal) y dice si servía.
 */
class PhotoServer(private val context: Context, private val take: (ByteArray) -> Boolean) {
    private val key = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val workers = Executors.newFixedThreadPool(4)
    private var server: ServerSocket? = null

    /** La dirección de la página, o null si la TV no tiene red. */
    fun start(address: String? = localAddress(context)): String? {
        if (address == null) return null
        val socket = runCatching { ServerSocket(0) }.getOrNull() ?: return null
        server = socket
        Thread({
            while (true) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                runCatching { workers.execute { client.use { c -> runCatching { answer(c) }.onFailure { Log.w("TvOs", "foto: ${it.javaClass.simpleName}") } } } }
                    .onFailure { client.close() }
            }
        }, "foto").start()
        return "http://$address:${socket.localPort}/$key"
    }

    /** Deja terminar la respuesta en curso. */
    fun stop() {
        runCatching { server?.close() }
        workers.shutdown()
    }

    private fun answer(client: Socket) {
        client.soTimeout = 15_000
        val input = client.getInputStream()
        val head = readHead(input) ?: return
        val (method, path) = head.lineSequence().first().split(' ').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
        fun reply(status: String, body: String, type: String = "text/plain") {
            val bytes = body.toByteArray()
            client.getOutputStream().apply {
                write("HTTP/1.1 $status\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n".toByteArray())
                write(bytes)
                flush()
            }
        }
        if (path != "/$key") return reply("404 Not Found", "")
        when (method) {
            "GET" -> reply("200 OK", page(), "text/html")
            "POST" -> {
                val size = head.lineSequence().firstOrNull { it.startsWith("content-length:", ignoreCase = true) }?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
                if (size !in 1..MAX_BYTES) return reply("413 Payload Too Large", "")
                val body = ByteArray(size)
                var at = 0
                while (at < size) at += input.read(body, at, size - at).also { if (it < 0) return }
                if (take(body)) reply("200 OK", "") else reply("415 Unsupported Media Type", "")
            }
            else -> reply("405 Method Not Allowed", "")
        }
    }

    private fun readHead(input: InputStream): String? {
        val out = StringBuilder()
        while (out.length < 16_000) {
            val c = input.read()
            if (c < 0) return null
            out.append(c.toChar())
            if (c == '\n'.code && out.endsWith("\r\n\r\n")) return out.toString()
        }
        return null
    }

    private fun page(): String {
        fun s(id: Int) = TextUtils.htmlEncode(context.getString(id))
        // La foto se reduce en el celular: llega antes y en un formato que la TV entiende.
        return """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>TV-Os</title><style>
body{margin:0;min-height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:22px;background:#0f1115;color:#e8eaf0;font:600 18px system-ui,sans-serif;text-align:center;padding:24px;box-sizing:border-box}
h1{font-size:26px;margin:0}label{background:#5b8cff;color:#0b1020;padding:18px 28px;border-radius:18px;font-weight:700}input{position:absolute;opacity:0;width:1px}label:focus-within{outline:3px solid #fff}img{max-width:80vw;max-height:40vh;border-radius:18px}p{margin:0;color:#aab0be}</style></head><body>
<h1>${s(R.string.photo_title)}</h1><img id="v" alt="" hidden><label>${s(R.string.photo_page_choose)}<input id="f" type="file" accept="image/*"></label><p id="m" role="status"></p>
<div id="t" hidden data-a="${s(R.string.photo_page_sending)}" data-b="${s(R.string.photo_page_done)}" data-c="${s(R.string.photo_page_error)}"></div>
<script>const \$=i=>document.getElementById(i),t=\$('t').dataset;\$('f').onchange=async e=>{const f=e.target.files[0];if(!f)return;\$('m').textContent=t.a;
try{let b=f;const u=URL.createObjectURL(f);try{const i=new Image();i.src=u;await i.decode();const k=Math.min(1,1920/Math.max(i.naturalWidth,i.naturalHeight)),c=document.createElement('canvas');c.width=Math.round(i.naturalWidth*k);c.height=Math.round(i.naturalHeight*k);c.getContext('2d').drawImage(i,0,0,c.width,c.height);b=await new Promise(r=>c.toBlob(r,'image/jpeg',.9))||f;\$('v').src=u;\$('v').hidden=false}catch(x){}
const r=await fetch(location.pathname,{method:'POST',body:b});\$('m').textContent=r.ok?t.b:t.c}catch(x){\$('m').textContent=t.c}e.target.value=''}</script></body></html>""".replace("\\$", "$")
    }

    companion object {
        const val MAX_BYTES = 12 * 1024 * 1024

        private fun localAddress(context: Context): String? {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
            return cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
        }
    }
}

/** Fotos de una memoria USB conectada a la TV. */
object UsbPhotos {
    private const val MAX = 200
    private val TYPES = setOf("jpg", "jpeg", "png", "webp")

    val permission: String get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    fun allowed(context: Context) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Las más nuevas primero. Lee el disco: fuera del hilo principal. */
    fun list(context: Context): List<File> = context.getSystemService(StorageManager::class.java)?.storageVolumes.orEmpty()
        .filter { it.isRemovable && (it.state == Environment.MEDIA_MOUNTED || it.state == Environment.MEDIA_MOUNTED_READ_ONLY) }
        .mapNotNull { v -> (if (Build.VERSION.SDK_INT >= 30) v.directory else null) ?: v.uuid?.let { File("/storage/$it") } }
        .flatMap(::photosIn)

    fun photosIn(root: File): List<File> = root.walkTopDown().maxDepth(4).onEnter { !it.name.startsWith(".") && it.name != "Android" }
        .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() in TYPES && it.length() in 1..PhotoServer.MAX_BYTES }
        .take(MAX).sortedByDescending { it.lastModified() }.toList()
}

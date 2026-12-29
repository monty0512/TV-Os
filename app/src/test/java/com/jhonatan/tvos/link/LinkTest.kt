package com.jhonatan.tvos.link

import com.jhonatan.tvos.data.PhoneLook
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.security.cert.X509Certificate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** El enlace completo sobre HTTPS real en este equipo, con una TV de mentira detrás. */
class LinkTest {
    private class FakeTv : LinkHost {
        val calls = java.util.Collections.synchronizedList(ArrayList<String>())
        override val tvName = "Sala"
        override val tvId = "tv1"
        override fun state(phone: LinkedPhone) = JSONObject().put("perfil", phone.profileId ?: "")
        override fun apps() = JSONObject().put("version", "a1").put("apps", JSONArray())
        override fun icon(packageName: String) = if (packageName == "com.uno") byteArrayOf(1, 2, 3) else null
        override fun watching() = JSONArray()
        override fun picture(id: Long): ByteArray? = null
        override fun inputs() = JSONArray()
        override fun profiles() = JSONArray()
        override fun openApp(packageName: String) = (packageName == "com.uno").also { calls += "app $packageName" }
        override fun openWatching(id: Long) = true
        override fun openInput(id: String) = true
        override fun openScreen(name: String): Boolean = error("falla")
        override fun setVolume(level: Int) = true.also { calls += "vol $level" }
        override fun setMuted(muted: Boolean) = true
        override fun setSleep(minutes: Int) = true.also { calls += "sleep $minutes" }
        override fun scenes() = JSONObject().put("activa", "tarde")
        override fun setScene(id: String, brightness: Int?, warmth: Int?, volume: Int?) = (id == "tarde").also { calls += "escena $id $brightness $warmth $volume" }
        override fun useProfile(id: String) = id == "p1"
        override fun use(phone: LinkedPhone, name: String, favorites: List<String>?, at: Long, claimed: Set<String>) =
            JSONObject().put("perfil", JSONObject().put("id", "p1").put("nombre", name)).also { calls += "activo $name $favorites $at" }
        override fun setTheme(profileId: String, look: PhoneLook) = look.photos.toList().also { calls += "tema $profileId ${look.day.name}" }
        override fun themePhoto(sha: String, jpeg: ByteArray) = true.also { calls += "foto ${jpeg.size}" }
        override fun setPhoto(profileId: String, jpeg: ByteArray) = true.also { calls += "retrato $profileId ${jpeg.size}" }
        override fun powerOff() = false
        override fun pointer(x: Int, y: Int, wheel: Int, click: Boolean) = (if (click) "tvos" else "").also { calls += "puntero $x $y $wheel $click" }
        override fun closeApp(packageName: String) = packageName == "com.uno"
    }

    private val file = File.createTempFile("tvdeck", ".p12").apply { delete() }
    private val identity = LinkIdentity.load(file)
    private val tv = FakeTv()
    private var saved: String? = null
    private var clock = 1_000_000L
    private var access = LinkAccess(null, { clock }) { saved = it }
    private val server = LinkServer(identity, listOf(0), maxBody = { p, t -> LinkApi(access, tv).maxBody(p, t) }) { LinkApi(access, tv).handle(it) }.apply { assertTrue(start(InetAddress.getLoopbackAddress())) }

    @After fun end() { server.stop(); file.delete() }

    private fun client(pin: String = identity.fingerprint) = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) {
                if (LinkIdentity.sha256(chain[0].encoded) != pin) throw java.security.cert.CertificateException("otra TV")
            }
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
        }), null)
    }.socketFactory

    private val factory = client()

    private fun call(method: String, path: String, token: String? = null, body: String? = null, bytes: ByteArray? = body?.toByteArray()): Pair<Int, ByteArray> {
        val c = URL("https://127.0.0.1:${server.port}$path").openConnection() as HttpsURLConnection
        c.sslSocketFactory = factory
        c.setHostnameVerifier { _, _ -> true }
        c.connectTimeout = 5_000
        c.readTimeout = 5_000
        c.requestMethod = method
        token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        if (bytes != null) { c.doOutput = true; c.outputStream.use { it.write(bytes) } }
        val code = c.responseCode
        return code to ((if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0))
    }

    private fun link(): String {
        val (code, body) = call("POST", "/v1/vincular", body = """{"codigo":"${access.openCode()}","nombre":"Mi 9T"}""")
        assertEquals(200, code)
        return JSONObject(String(body)).getString("clave")
    }

    @Test fun vincularYUsar() {
        val key = link()
        assertEquals(200, call("GET", "/v1/estado", key).first)
        assertEquals(200, call("POST", "/v1/abrir", key, """{"paquete":"com.uno"}""").first)
        assertEquals(409, call("POST", "/v1/abrir", key, """{"paquete":"com.otra"}""").first)
        assertEquals(200, call("POST", "/v1/volumen", key, """{"nivel":12}""").first)
        assertTrue("vol 12" in tv.calls)
        assertEquals(200, call("POST", "/v1/escena", key, """{"id":"tarde","brillo":70}""").first)
        assertTrue("escena tarde 70 null null" in tv.calls)
        assertEquals(400, call("POST", "/v1/escena", key, """{"id":"tarde","brillo":170}""").first)
        assertArrayEquals(byteArrayOf(1, 2, 3), call("GET", "/v1/icono?paquete=com.uno", key).second)
        assertEquals(404, call("GET", "/v1/icono?paquete=com.dos", key).first)
        assertFalse("la clave no se guarda", saved!!.contains(key.substringAfter('.')))
    }

    @Test fun punteroYCerrar() {
        val key = link()
        assertEquals("""{"ok":true}""", String(call("POST", "/v1/puntero", key, """{"x":12,"y":-4}""").second))
        assertEquals("tvos", JSONObject(String(call("POST", "/v1/puntero", key, """{"x":9999,"rueda":1,"clic":true}""").second)).getString("via"))
        assertEquals(listOf("puntero 12 -4 0 false", "puntero 1920 0 1 true"), tv.calls.toList())
        assertEquals(400, call("POST", "/v1/puntero", key, """{"x":"a"}""").first)
        assertEquals(200, call("POST", "/v1/cerrar", key, """{"paquete":"com.uno"}""").first)
        assertEquals(409, call("POST", "/v1/cerrar", key, """{"paquete":"com.otra"}""").first)
        assertEquals(400, call("POST", "/v1/cerrar", key, "{}").first)
    }

    @Test fun perfilYTema() {
        val key = link()
        val photo = ByteArray(300_000) { it.toByte() }
        val sha = LinkIdentity.sha256(photo)
        val theme = """{"nombre":"Mío","claro":false,"fondo":{"tipo":"foto","colores":["#101010"],"foto":"$sha","difuminar":20,"oscurecer":30},"tarjeta":"#80202020","texto":"#ffffff","tenue":"#aaaaaa","linea":"#333333","acento":"#5b8cff","sobreAcento":"#000000","esquinas":20,"tamano":100}"""
        assertEquals("antes hay que decir quién es", 409, call("POST", "/v1/tema", key, """{"auto":false,"tema":$theme}""").first)
        assertEquals(400, call("POST", "/v1/activo", key, """{"nombre":"  "}""").first)
        assertEquals(200, call("POST", "/v1/activo", key, """{"nombre":"Jhonatan","favoritas":["com.uno"],"cuando":5}""").first)
        val (code, body) = call("POST", "/v1/tema", key, """{"auto":false,"tema":$theme}""")
        assertEquals(200, code)
        assertEquals(sha, JSONObject(String(body)).getJSONArray("faltan").getString(0))
        assertEquals(200, call("POST", "/v1/tema/foto?id=$sha", key, bytes = photo).first)
        assertEquals("la huella no coincide", 400, call("POST", "/v1/tema/foto?id=${"0".repeat(64)}", key, bytes = photo).first)
        assertEquals("tema incompleto", 400, call("POST", "/v1/tema", key, """{"auto":true,"dia":$theme}""").first)
        assertEquals(200, call("POST", "/v1/perfil/foto", key, bytes = ByteArray(9)).first)
        // La TV corta sin leer lo que sobra: el cliente ve un 413 o la conexión cortada.
        assertTrue(runCatching { call("POST", "/v1/perfil/foto", key, bytes = photo).first }.getOrDefault(413) == 413)
        assertEquals(listOf("activo Jhonatan [\"com.uno\"] 5".replace("\"", ""), "tema p1 Mío", "foto 300000", "retrato p1 9"), tv.calls.toList())
    }

    @Test fun sinClaveNoEntra() {
        assertEquals(200, call("GET", "/v1/hola").first)
        val key = link()
        listOf("estado", "apps", "icono?paquete=com.uno", "viendo", "imagen?id=1", "entradas", "perfiles", "escenas").forEach {
            assertEquals(it, 401, call("GET", "/v1/$it").first)
            assertEquals(it, 401, call("GET", "/v1/$it", key + "x").first)
        }
        listOf("abrir", "volumen", "temporizador", "perfil", "escena", "puntero", "cerrar", "activo", "tema", "tema/foto", "perfil/foto", "apagar", "olvidar").forEach { assertEquals(it, 401, call("POST", "/v1/$it", body = "{}").first) }
        assertTrue(tv.calls.isEmpty())
    }

    @Test fun codigo() {
        assertEquals(409, call("POST", "/v1/vincular", body = """{"codigo":"123456"}""").first)
        val good = access.openCode()
        val bad = if (good == "000000") "000001" else "000000"
        repeat(LinkAccess.MAX_TRIES) { assertEquals(403, call("POST", "/v1/vincular", body = """{"codigo":"$bad"}""").first) }
        assertEquals("anulado tras cinco fallos", 409, call("POST", "/v1/vincular", body = """{"codigo":"$good"}""").first)
        val late = access.openCode()
        clock += LinkAccess.CODE_MS
        assertEquals(409, call("POST", "/v1/vincular", body = """{"codigo":"$late"}""").first)
        link()
        assertFalse("sirve una sola vez", access.codeOpen)
    }

    @Test fun olvidarYRecordar() {
        val key = link()
        assertEquals(404, call("POST", "/v1/perfil", key, """{"id":"p9"}""").first)
        assertEquals(200, call("POST", "/v1/perfil", key, """{"id":"p1"}""").first)
        access = LinkAccess(saved, { clock }) { saved = it } // Como si la TV se reiniciara.
        assertEquals("p1", access.find(key)!!.profileId)
        assertEquals(200, call("POST", "/v1/perfil", key, "{}").first)
        assertEquals(200, call("POST", "/v1/olvidar", key).first)
        assertEquals(401, call("GET", "/v1/estado", key).first)
        assertNull(LinkAccess(saved) { }.find(key))
    }

    @Test fun peticionesMalas() {
        val key = link()
        assertEquals(400, call("POST", "/v1/abrir", key, "no es json").first)
        assertEquals(400, call("POST", "/v1/abrir", key, "{}").first)
        assertEquals(400, call("POST", "/v1/temporizador", key, """{"minutos":9999}""").first)
        assertEquals("el máximo es 11 h 59 min", 400, call("POST", "/v1/temporizador", key, """{"minutos":720}""").first)
        assertEquals(200, call("POST", "/v1/temporizador", key, """{"minutos":719}""").first)
        assertEquals(405, call("GET", "/v1/abrir", key).first)
        assertEquals(404, call("GET", "/v1/nada", key).first)
        assertEquals(500, call("POST", "/v1/abrir", key, """{"pantalla":"inicio"}""").first)
        assertEquals(413, call("POST", "/v1/abrir", key, "x".repeat(20_000)).first)
        assertEquals("sigue en pie", 200, call("GET", "/v1/estado", key).first)
    }

    @Test fun certificado() {
        assertEquals("el mismo tras reiniciar", identity.fingerprint, LinkIdentity.load(file).fingerprint)
        val s = client("0".repeat(64)).createSocket("127.0.0.1", server.port!!) as javax.net.ssl.SSLSocket
        assertNotNull(runCatching { s.startHandshake() }.exceptionOrNull())
    }

    @Test fun variosALaVezYConexionesMudas() {
        val key = link()
        val mute = List(3) { Socket("127.0.0.1", server.port!!) }
        val pool = Executors.newFixedThreadPool(4)
        val codes = pool.invokeAll(List(40) { Callable { call("GET", "/v1/estado", key).first } }).map { it.get() }
        pool.shutdown()
        mute.forEach { it.close() }
        assertTrue(codes.toString(), codes.all { it == 200 })
    }
}

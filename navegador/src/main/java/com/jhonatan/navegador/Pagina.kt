package com.jhonatan.navegador

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.util.Log
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.jhonatan.navegador.bloqueo.Motor
import com.jhonatan.navegador.bloqueo.Tipos
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

/** Lo que la página cuenta al resto de la app. Siempre en el hilo de pantalla. */
interface Avisos {
    fun cambio()
    fun termino(url: String)
    fun aviso(texto: String)
    fun videoCompleto(vista: View, salir: WebChromeClient.CustomViewCallback)
    fun finVideoCompleto()
    fun seCerro()
}

class EstadoVideo(val hay: Boolean, val pausa: Boolean, val pos: Double, val dur: Double)

/** Un WebView con el bloqueo puesto. Solo hay uno vivo a la vez. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class Pagina(private val act: NavegadorActivity, private val avisos: Avisos) {
    val web = WebView(act)
    val anuncios = AtomicInteger()
    val rastreadores = AtomicInteger()
    var emergentes = 0
        private set
    var video: EstadoVideo? = null
        private set
    var progreso = 0
        private set
    var destruida = false
        private set

    @Volatile private var hostPagina = ""
    @Volatile private var permisos = 0
    @Volatile private var bloquea = true
    private var enlacePulsado = ""
    /** El marco donde está el video, para mandarle las órdenes del control. */
    private var marcoVideo: ((String) -> Unit)? = null

    private val moderno = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) &&
        WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

    val bloqueados get() = anuncios.get() + rastreadores.get() + emergentes
    val url: String get() = web.url.orEmpty()
    val titulo: String get() = Direcciones.busqueda(url) ?: web.title?.takeIf { it.isNotBlank() && it != web.url && !it.startsWith("http") } ?: Direcciones.corta(url)
    val sitio get() = Motor.sitio(Motor.hostDe(url))

    init {
        web.setBackgroundColor(android.graphics.Color.WHITE)
        web.isFocusable = true
        web.defaultFocusHighlightEnabled = false // Si no, Android pone un velo blanco sobre toda la página.
        web.isVerticalScrollBarEnabled = false
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            setGeolocationEnabled(false)
        }
        ajustar()
        web.webViewClient = Cliente()
        web.webChromeClient = Cromo()
        web.setDownloadListener { _, _, _, _, _ -> avisos.aviso("Este navegador no descarga archivos") }
        if (moderno) {
            WebViewCompat.addWebMessageListener(web, "navPuente", setOf("*")) { _, m, _, principal, respuesta ->
                m.data?.let { recibir(it, principal, responderA(respuesta)) }
            }
            WebViewCompat.addDocumentStartJavaScript(web, guion(act), setOf("*"))
        } else {
            // WebView antiguo: el guion entra algo después y solo en la página principal.
            web.addJavascriptInterface(object {
                @JavascriptInterface fun postMessage(t: String) {
                    pantalla.post { if (!destruida) recibir(t, true) { web.evaluateJavascript("window.__nav&&__nav.recibir(${JSONObject.quote(it)})", null) } }
                }
            }, "navPuente")
        }
    }

    private fun responderA(r: JavaScriptReplyProxy): (String) -> Unit = { t ->
        if (!destruida) try {
            r.postMessage(t)
        } catch (e: Exception) {
            Log.d(TAG, "marco cerrado: ${e.message}")
        }
    }

    /**
     * Aplica los ajustes que cambian cómo se piden las páginas. El navegador se presenta igual en todas
     * partes: si la cabecera dice PC y las demás pistas dicen Android, Google lo toma por un robot.
     */
    fun ajustar() {
        val version = Regex("Chrome/(\\d+)").find(WebSettings.getDefaultUserAgent(act))?.groupValues?.get(1) ?: "120"
        val s = web.settings
        s.userAgentString = agente(act)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) try {
            fun marca(n: String, v: String) = UserAgentMetadata.BrandVersion.Builder().setBrand(n).setMajorVersion(v).setFullVersion("$v.0.0.0").build()
            WebSettingsCompat.setUserAgentMetadata(s, UserAgentMetadata.Builder()
                .setBrandVersionList(listOf(marca("Chromium", version), marca("Not_A Brand", "24")))
                .setFullVersion("$version.0.0.0")
                .setPlatform(if (Datos.movil) "Android" else "Linux")
                .setPlatformVersion(if (Datos.movil) "10.0.0" else "")
                .setArchitecture(if (Datos.movil) "" else "x86")
                .setBitness(if (Datos.movil) UserAgentMetadata.BITNESS_DEFAULT else 64)
                .setModel("")
                .setMobile(Datos.movil)
                .build())
        } catch (e: Exception) {
            Log.w(TAG, "pistas del navegador: ${e.message}")
        }
        // No decirle a cada página qué app la abre.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) WebSettingsCompat.setRequestedWithHeaderOriginAllowList(s, emptySet())
        s.textZoom = intArrayOf(100, 120, 145)[Datos.letra.coerceIn(0, 2)]
    }

    fun abrir(url: String) = web.loadUrl(url)

    fun orden(o: JSONObject) {
        val t = o.toString()
        marcoVideo?.invoke(t)
    }

    /** Prepara la pantalla completa en todos los marcos que pueden recibir la pulsación. */
    fun armarPantallaCompleta() {
        web.evaluateJavascript("window.__nav&&__nav.recibir('{\"t\":\"armar\"}')", null)
        orden(JSONObject().put("t", "armar"))
    }

    fun destruir() {
        if (destruida) return
        destruida = true
        marcoVideo = null
        web.stopLoading()
        (web.parent as? android.view.ViewGroup)?.removeView(web)
        web.destroy()
    }

    private fun reiniciarCuenta() {
        anuncios.set(0)
        rastreadores.set(0)
        emergentes = 0
        video = null
        marcoVideo = null
    }

    private fun prepararHost(u: String) {
        val h = Motor.hostDe(u)
        if (h.isEmpty()) return
        val m = Bloqueo.motor()
        permisos = m?.excepcionesDePagina(u) ?: 0
        bloquea = Datos.bloqueaEn(Motor.sitio(h)) && permisos and Tipos.DOCUMENTO == 0
        hostPagina = h
    }

    private fun recibir(t: String, principal: Boolean, responder: (String) -> Unit) {
        val m = try {
            JSONObject(t)
        } catch (_: Exception) {
            return
        }
        when (m.optString("t")) {
            "inicio", "nombres" -> {
                if (!bloquea || permisos and Tipos.OCULTAR != 0) return
                val inicio = m.optString("t") == "inicio"
                val host = if (principal || !inicio) hostPagina else Motor.hostDe(m.optString("url")).ifEmpty { hostPagina }
                if (!principal && !Datos.bloqueaEn(Motor.sitio(host))) return
                val generales = permisos and Tipos.OCULTAR_GENERICO == 0
                val nombres = if (inicio) emptyList() else m.optJSONArray("n")?.let { a -> List(minOf(a.length(), 800)) { a.optString(it) } }.orEmpty()
                fondoRapido.execute {
                    val motor = Bloqueo.motor() ?: return@execute
                    val s = if (inicio) motor.selectoresIniciales(host, generales) else motor.selectoresPara(host, nombres)
                    if (s.isEmpty() && !inicio) return@execute
                    val r = JSONObject().put("t", "css").put("s", JSONArray(s)).put("vigilar", generales).toString()
                    pantalla.post { responder(r) }
                }
            }
            "ancla" -> if (principal) act.puntero.ancla(m.optJSONObject("d"))
            "quieto" -> if (principal) act.puntero.alQuedarQuieta()
            // Sin la dirección de la página: solo sirve para saber por qué falló.
            "fallo" -> Log.w(TAG, "video: error ${m.optInt("c")} ${m.optString("m")}")
            "opciones" -> act.video.opciones(m)
            "anuncio" -> act.video.anuncio(m)
            "fluidez" -> Log.i(TAG, "video: ${m.optInt("w")}x${m.optInt("h")}, ${m.optInt("p")} de ${m.optInt("n")} cuadros perdidos en ${m.optInt("s")} s")
            "espera" -> Log.w(TAG, "video: sin datos hace 8 s (listo ${m.optInt("l")}, red ${m.optInt("r")}, quedan ${m.optDouble("b")} s)")
            "congelado" -> {
                Log.w(TAG, "video: la imagen no avanza (${m.optInt("n")})")
                act.video.reanimar(m.optInt("n"))
            }
            "clic" -> enlacePulsado = m.optString("href")
            "video" -> {
                val antes = video
                video = if (m.optBoolean("hay")) EstadoVideo(true, m.optBoolean("pausa"), m.optDouble("pos", 0.0), m.optDouble("dur", 0.0)) else null
                marcoVideo = if (video != null) responder else null
                if ((antes == null) != (video == null) || antes?.pausa != video?.pausa) avisos.cambio()
                act.video.actualizar(video)
            }
        }
    }

    private inner class Cliente : WebViewClient() {
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
            val u = r.url.toString()
            if (!u.startsWith("http")) return null
            if (r.isForMainFrame) {
                prepararHost(u)
                return null
            }
            if (!bloquea) return null
            // Un reproductor metido en otra página sigue lo elegido para su propio sitio.
            val marco = r.requestHeaders["Referer"]?.let(Motor::hostDe).orEmpty()
            if (marco.isNotEmpty() && !Datos.bloqueaEn(Motor.sitio(marco))) return null
            return when (Bloqueo.motor()?.consultar(u, Bloqueo.tipo(r), hostPagina)) {
                Motor.Resultado.ANUNCIO -> vacio(anuncios)
                Motor.Resultado.RASTREADOR -> vacio(rastreadores)
                else -> null
            }
        }

        /** Solo el código y el sitio, nunca la dirección: sirve para saber si el sitio negó el video. */
        override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
            if (r.url.path.orEmpty().contains("videoplayback") || Bloqueo.tipo(r) == Tipos.MEDIO) Log.w(TAG, "video: ${Motor.sitio(r.url.host.orEmpty())} respondió ${e.statusCode}")
        }

        private fun vacio(cuenta: AtomicInteger): WebResourceResponse {
            cuenta.incrementAndGet()
            return WebResourceResponse("text/plain", "utf-8", 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), ByteArrayInputStream(ByteArray(0)))
        }

        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            val e = r.url.scheme?.lowercase()
            if (e == "http" || e == "https" || e == "about" || e == "data" || e == "blob") return false
            if (r.isForMainFrame && r.hasGesture()) avisos.aviso("Ese enlace es para otra app")
            return true
        }

        override fun onPageStarted(v: WebView, u: String, icono: Bitmap?) {
            reiniciarCuenta()
            act.puntero.quitarAnillo()
            prepararHost(u)
            if (!moderno) inyectar()
            avisos.cambio()
        }

        override fun onPageCommitVisible(v: WebView, u: String) {
            if (!moderno) inyectar()
        }

        override fun doUpdateVisitedHistory(v: WebView, u: String, recarga: Boolean) = avisos.cambio()

        override fun onPageFinished(v: WebView, u: String) {
            if (!moderno) inyectar()
            if (!destruida) avisos.termino(u)
        }

        override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
            h.cancel()
            if (Motor.hostDe(e.url) == hostPagina) avisos.aviso("No se abrió: la conexión con esta página no es segura")
        }

        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
            Log.w(TAG, "la página se cerró, fallo=${d.didCrash()}")
            avisos.seCerro()
            return true
        }
    }

    private fun inyectar() = web.evaluateJavascript(guion(act), null)

    private inner class Cromo : WebChromeClient() {
        override fun onProgressChanged(v: WebView, p: Int) {
            progreso = p
            avisos.cambio()
        }

        override fun onReceivedTitle(v: WebView, t: String?) = avisos.cambio()

        override fun onReceivedIcon(v: WebView, b: Bitmap?) {
            if (b != null && b.width >= 16) Datos.guardarIcono(Motor.hostDe(url), b)
        }

        override fun onShowCustomView(v: View, c: CustomViewCallback) {
            Log.i(TAG, "video: entra a pantalla completa")
            avisos.videoCompleto(v, c)
        }
        override fun onHideCustomView() {
            Log.i(TAG, "video: sale de pantalla completa")
            avisos.finVideoCompleto()
        }

        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

        /** Cámara, micrófono y demás se niegan; los videos protegidos se permiten, como en Chrome. */
        override fun onPermissionRequest(r: PermissionRequest) {
            val ok = r.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
            if (ok.isEmpty()) r.deny() else r.grant(ok.toTypedArray())
        }

        /**
         * Ventana nueva. Una normal se abre aquí mismo y Atrás regresa. Una emergente (sin pulsar,
         * hacia un anuncio, o hacia un sitio que no es el del enlace pulsado) se descarta.
         */
        override fun onCreateWindow(v: WebView, dialogo: Boolean, gesto: Boolean, m: Message): Boolean {
            if (!gesto && Datos.emergentes) {
                contarEmergente()
                return false
            }
            val origen = hostPagina
            val temporal = WebView(act)
            var usada = false
            fun abrirAqui(u: String) {
                if (usada) return
                usada = true
                pantalla.post { temporal.destroy() }
                if (destruida || !u.startsWith("http")) return
                val h = Motor.hostDe(u)
                val esperado = Motor.mismoSitio(h, origen) || Motor.mismoSitio(h, Motor.hostDe(enlacePulsado))
                val anuncio = Bloqueo.motor()?.consultar(u, Tipos.EMERGENTE or Tipos.MARCO, origen) != Motor.Resultado.PERMITIR
                if (Datos.emergentes && bloquea && (anuncio || !esperado)) contarEmergente() else abrir(u)
            }
            temporal.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    abrirAqui(r.url.toString())
                    return true
                }
                override fun onPageStarted(v: WebView, u: String, i: Bitmap?) {
                    if (u != "about:blank") {
                        v.stopLoading()
                        abrirAqui(u)
                    }
                }
            }
            (m.obj as WebView.WebViewTransport).webView = temporal
            m.sendToTarget()
            pantalla.postDelayed({ if (!usada) { usada = true; temporal.destroy() } }, 8000)
            return true
        }

        private fun contarEmergente() {
            emergentes++
            avisos.aviso("Ventana emergente bloqueada")
            avisos.cambio()
        }
    }

    companion object {
        fun agente(c: android.content.Context): String {
            val version = Regex("Chrome/(\\d+)").find(WebSettings.getDefaultUserAgent(c))?.groupValues?.get(1) ?: "120"
            val motor = "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version.0.0.0"
            return if (Datos.movil) "Mozilla/5.0 (Linux; Android 10; K) $motor Mobile Safari/537.36" else "Mozilla/5.0 (X11; Linux x86_64) $motor Safari/537.36"
        }

        private val fondoRapido = java.util.concurrent.Executors.newSingleThreadExecutor()
        private var guion: String? = null
        private fun guion(c: NavegadorActivity) =
            guion ?: c.assets.open("pagina.js").reader().use { it.readText() }
                .let { if (av1Falla) it.replace("/*FORMATOS*/null", "/av01/i") else it }.also { guion = it }

        /** El decodificador AV1 de los TV con chip MStar daña el brillo de las primeras líneas de la imagen. */
        private val av1Falla by lazy {
            runCatching { android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos.any { it.name.equals("OMX.MS.AV1.Decoder", true) } }.getOrDefault(false)
        }
    }
}

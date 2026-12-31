package com.jhonatan.navegador

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.widget.FrameLayout
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream

class NavegadorActivity : Activity(), Avisos {
    private lateinit var raiz: FrameLayout
    private lateinit var marcoWeb: FrameLayout
    lateinit var puntero: Puntero
        private set
    private lateinit var barra: Barra
    private lateinit var linea: View
    private lateinit var capa: FrameLayout
    private lateinit var aviso: android.widget.TextView
    lateinit var video: Video
        private set

    var pagina: Pagina? = null
        private set
    private var actual: Pestana? = null
    private val pila = ArrayList<Pantalla>()
    private var barraVisible = false
    private var recargar = false
    private var tragada = 0
    private var atrasPulsado = false
    private var sitioAvisado = ""
    private var detenida = false

    val buscador get() = Direcciones.BUSCADORES[Datos.buscador.coerceIn(0, Direcciones.BUSCADORES.size - 1)]

    override fun onCreate(b: Bundle?) {
        super.onCreate(null)
        marcoWeb = FrameLayout(this)
        video = Video(this)
        puntero = Puntero(this, { pagina?.web }) { mostrarBarra() }
        barra = Barra(this).apply { visibility = View.GONE }
        linea = View(this).apply { setBackgroundColor(C.acento); pivotX = 0f }
        capa = FrameLayout(this)
        aviso = texto("", 14.5).apply {
            background = redondo(this@NavegadorActivity, Color.parseColor("#F214161D"), 23)
            setPadding(dp(20), dp(14), dp(20), dp(14))
            visibility = View.GONE
        }
        raiz = FrameLayout(this).apply {
            setBackgroundColor(C.fondo)
            for (v in listOf(marcoWeb, puntero, video)) addView(v, en(MATCH, MATCH))
            addView(linea, en(MATCH, dp(3)))
            addView(barra, en(MATCH, dp(340)))
            addView(capa, en(MATCH, MATCH))
            addView(aviso, en(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, y2 = dp(22)))
        }
        setContentView(raiz)
        actual = Datos.pestanas.find { it.id == Datos.pestanaActual }
        val cerrada = Datos.paginaAbierta
        Datos.paginaAbierta = false
        if (!abrirIntent(intent)) {
            verInicio()
            if (cerrada && actual != null) aviso("El TV se quedó sin memoria y cerró la página. Está en Pestañas.")
        }
        pantalla.postDelayed({ Bloqueo.ponerAlDia(applicationContext) }, 30_000)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        abrirIntent(i)
    }

    private fun abrirIntent(i: Intent?): Boolean {
        val u = i?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString ?: return false
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return false
        abrir(u)
        return true
    }

    // --- Pantallas ---

    private fun poner(p: Pantalla, sola: Boolean = false) {
        ocultarBarra()
        puntero.parar()
        if (sola) vaciar()
        // Las ventanas dejan ver lo de atrás; el foco no puede volver ahí.
        pila.lastOrNull()?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        marcoWeb.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        pila += p
        capa.addView(p, en(MATCH, MATCH))
        puntero.visibility = View.GONE
        p.enfocar()
    }

    private fun vaciar() {
        pila.clear()
        capa.removeAllViews()
    }

    fun volver() {
        if (pila.isEmpty()) return
        val p = pila.last()
        if (pila.size == 1 && p is Inicio) {
            moveTaskToBack(true)
            return
        }
        if (pila.size == 1 && pagina == null) return verInicio()
        pila.removeAt(pila.size - 1)
        // Primero se devuelve el foco y después se quita, para que no salte a otro sitio.
        val debajo = pila.lastOrNull()
        if (debajo != null) {
            debajo.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            debajo.enfocar()
            capa.removeView(p)
        } else {
            capa.removeView(p)
            verPagina()
        }
    }

    fun verInicio() {
        guardarActual()
        pagina?.let {
            it.orden(JSONObject().put("t", "pausar"))
            it.web.onPause()
            it.web.visibility = View.INVISIBLE
        }
        Datos.paginaAbierta = false
        linea.visibility = View.GONE
        poner(Inicio(this), sola = true)
    }

    private fun verPagina() {
        val p = pagina ?: return verInicio()
        vaciar()
        marcoWeb.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        p.web.visibility = View.VISIBLE
        p.web.onResume()
        p.web.requestFocus()
        puntero.visibility = View.VISIBLE
        Datos.paginaAbierta = true
        if (recargar) {
            recargar = false
            p.web.reload()
        }
        cambio()
    }

    fun escribir(t: String) = poner(Escribir(this, t))
    fun verCodigo() = poner(Codigo(this))
    fun verAjustes() = poner(Ajustes(this))
    fun preguntar(t: String, si: String, accion: () -> Unit) = poner(Pregunta(this, t, si, accion))
    fun verPestanas() {
        guardarActual()
        if (pila.lastOrNull() is Pestanas) capa.removeView(pila.removeAt(pila.size - 1))
        poner(Pestanas(this))
    }

    // --- Celular ---

    val telefono by lazy { Telefono(this) }

    fun alConectarCelular() {
        if (pila.lastOrNull() is Codigo) volver()
        aviso("Celular conectado")
    }

    /** Un texto escrito, o la dirección de una sugerencia. */
    fun abrirDelCelular(t: String) {
        if (video.abierto) video.cerrar()
        abrir(Direcciones.resolver(t, buscador))
    }

    fun elegirDelCelular(h: String) {
        val p = pagina ?: return
        if (pila.isNotEmpty() || !h.startsWith("http")) return
        if (video.abierto) video.cerrar()
        p.abrir(h)
    }

    fun inicioDelCelular() {
        if (video.abierto) video.cerrar()
        verInicio()
    }

    fun atrasDelCelular() {
        if (pila.isEmpty() || pila.size > 1 || pila.last() !is Inicio) atras()
    }

    /** Lo que el celular muestra: la página abierta y sus enlaces principales. */
    fun estadoParaCelular(listo: (JSONObject) -> Unit) {
        val p = pagina
        if (p == null || pila.isNotEmpty()) return listo(JSONObject())
        val o = JSONObject().put("t", p.titulo).put("b", Direcciones.busqueda(p.url) != null).put("c", p.progreso < 100)
        p.web.evaluateJavascript("window.__nav?JSON.stringify(__nav.enlaces()):null") { r ->
            runCatching { o.put("l", org.json.JSONArray(org.json.JSONTokener(r).nextValue() as String)) }
            listo(o)
        }
    }

    // --- Pestañas ---

    fun estaViva(t: Pestana) = pagina != null && t === actual

    fun abrir(url: String) {
        if (actual == null) {
            // Con todas ocupadas se reemplaza la más antigua.
            if (Datos.pestanas.size >= Datos.MAX_PESTANAS) Datos.cerrar(Datos.pestanas.first())
            actual = Pestana(System.currentTimeMillis(), url, Direcciones.corta(url)).also { Datos.pestanas += it }
        }
        recargar = false // Recargar ahora cancelaría la dirección nueva.
        actual!!.url = url
        Datos.pestanaActual = actual!!.id
        Datos.guardarPestanas()
        (pagina ?: crear()).abrir(url)
        verPagina()
    }

    fun irA(t: Pestana) {
        if (!estaViva(t)) {
            soltar()
            actual = t
            Datos.pestanaActual = t.id
            val p = crear()
            recargar = false
            if (!restaurar(p, t)) p.abrir(t.url)
        }
        verPagina()
    }

    fun nuevaPestana() {
        soltar()
        actual = null
        verInicio()
    }

    fun cerrar(t: Pestana) {
        if (t === actual) {
            pagina?.destruir()
            pagina = null
            actual = null
        }
        Datos.cerrar(t)
    }

    private fun crear(): Pagina {
        val p = Pagina(this, this)
        pagina = p
        marcoWeb.addView(p.web, en(MATCH, MATCH))
        return p
    }

    /** Guarda la pestaña y libera su memoria. */
    private fun soltar() {
        guardarActual()
        pagina?.destruir()
        pagina = null
    }

    private fun guardarActual() {
        val p = pagina ?: return
        val t = actual ?: return
        if (p.url.startsWith("http")) {
            t.url = p.url
            t.titulo = p.titulo
        }
        Datos.guardarPestanas()
        val b = Bundle()
        p.web.saveState(b) ?: return
        val k = b.keySet().firstOrNull { b.getByteArray(it) != null } ?: return
        val datos = b.getByteArray(k)!!
        val f = Datos.estado(t)
        fondo.execute { DataOutputStream(f.outputStream().buffered()).use { it.writeUTF(k); it.writeInt(datos.size); it.write(datos) } }
    }

    private fun restaurar(p: Pagina, t: Pestana): Boolean = try {
        // El guardado puede estar en cola en el hilo de fondo.
        fondo.submit {}.get()
        DataInputStream(Datos.estado(t).inputStream().buffered()).use {
            val k = it.readUTF()
            val d = ByteArray(it.readInt())
            it.readFully(d)
            p.web.restoreState(Bundle().apply { putByteArray(k, d) }) != null
        }
    } catch (e: Exception) {
        Log.d(TAG, "pestaña sin estado: ${e.message}")
        false
    }

    // --- Barra ---

    fun mostrarBarra() {
        if (pila.isNotEmpty() || pagina == null) return
        puntero.parar()
        barraVisible = true
        barra.visibility = View.VISIBLE
        puntero.visibility = View.GONE
        aviso.visibility = View.GONE
        barra.mostrar()
    }

    fun ocultarBarra() {
        if (!barraVisible) return
        barraVisible = false
        barra.cerrarPanel()
        barra.visibility = View.GONE
        if (pila.isEmpty()) {
            puntero.visibility = View.VISIBLE
            pagina?.web?.requestFocus()
        }
    }

    fun atrasEnPagina() {
        val w = pagina?.web ?: return verInicio()
        if (w.canGoBack()) {
            puntero.quitarAnillo()
            w.goBack()
        } else verInicio()
    }

    fun pantallaCompleta() {
        ocultarBarra()
        pagina?.armarPantallaCompleta()
        pantalla.postDelayed({ if (!video.abierto && pila.isEmpty()) puntero.pulsar() }, 500)
    }

    // --- Avisos de la página ---

    override fun cambio() {
        val p = pagina ?: return
        val carga = pila.isEmpty() && p.progreso in 1..99
        linea.visibility = if (carga) View.VISIBLE else View.GONE
        linea.scaleX = p.progreso / 100f
        if (barraVisible) barra.actualizar()
    }

    override fun termino(url: String) {
        val p = pagina ?: return
        if (!url.startsWith("http") || pila.isNotEmpty() || Direcciones.esControl(p.url)) return
        Datos.visita(p.url, p.titulo)
        actual?.let { it.url = p.url; it.titulo = p.titulo }
        Datos.guardarPestanas()
        if (p.bloqueados > 0 && p.sitio != sitioAvisado) {
            sitioAvisado = p.sitio
            val n = p.bloqueados
            aviso((if (n == 1) "1 anuncio o rastreador bloqueado" else "$n anuncios y rastreadores bloqueados") + "  ·  Mantén OK para abrir la barra")
        }
        val visto = p.url
        raiz.postDelayed({ if (pagina === p && p.url == visto) retratar(p) }, 2500)
    }

    /** Vista previa para Inicio y Pestañas. */
    private fun retratar(p: Pagina) {
        if (detenida || pila.isNotEmpty() || barraVisible || video.abierto || p.web.width == 0) return
        puntero.visibility = View.INVISIBLE
        raiz.postDelayed({
            val b = Bitmap.createBitmap(480, 270, Bitmap.Config.RGB_565)
            val url = p.url
            try {
                PixelCopy.request(window, Rect(0, 0, p.web.width, p.web.height), b, { r ->
                    if (r == PixelCopy.SUCCESS) Datos.guardarVista(url, b)
                    if (pila.isEmpty() && !barraVisible) puntero.visibility = View.VISIBLE
                }, pantalla)
            } catch (e: IllegalArgumentException) { // La ventana ya no está.
                if (pila.isEmpty() && !barraVisible) puntero.visibility = View.VISIBLE
            }
        }, 50)
    }

    private val esconderAviso = Runnable { aviso.visibility = View.GONE }
    override fun aviso(texto: String) {
        aviso.text = texto
        aviso.visibility = View.VISIBLE
        aviso.removeCallbacks(esconderAviso)
        aviso.postDelayed(esconderAviso, 4500)
    }

    override fun videoCompleto(vista: View, salir: WebChromeClient.CustomViewCallback) {
        if (pila.isNotEmpty()) return salir.onCustomViewHidden()
        ocultarBarra()
        puntero.parar()
        puntero.visibility = View.GONE
        video.abrir(vista, salir, pagina?.titulo.orEmpty())
    }

    override fun finVideoCompleto() {
        video.cerrado()
        if (pila.isEmpty()) puntero.visibility = View.VISIBLE
    }

    override fun seCerro() {
        if (video.abierto) video.cerrado()
        pagina?.destruir()
        pagina = null
        verInicio()
        aviso("El TV se quedó sin memoria y cerró la página. Está en Pestañas.")
    }

    private var encendida = false
    fun encendida(si: Boolean) {
        if (si == encendida) return // Cambiar la ventana en cada aviso del video la obliga a medirse otra vez.
        encendida = si
        if (si) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // --- Ajustes ---

    fun ajustesCambiaron() {
        pagina?.ajustar()
        recargar = true
    }

    fun borrarDatos() {
        Datos.borrarHistorial()
        for (t in Datos.pestanas) Datos.estado(t).delete()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        (pagina?.web ?: android.webkit.WebView(this).also { w -> w.post { w.destroy() } }).clearCache(true)
        recargar = true
    }

    // --- Mando ---

    private val abrirConOk = Runnable {
        tragada = KeyEvent.KEYCODE_DPAD_CENTER
        mostrarBarra()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val abajo = e.action == KeyEvent.ACTION_DOWN
        val k = if (e.keyCode == KeyEvent.KEYCODE_ENTER && e.source and android.view.InputDevice.SOURCE_DPAD == android.view.InputDevice.SOURCE_DPAD) KeyEvent.KEYCODE_DPAD_CENTER else e.keyCode
        if (tragada != 0 && k == tragada) {
            if (!abajo) tragada = 0
            return true
        }
        if (k == KeyEvent.KEYCODE_BACK) {
            if (abajo) atrasPulsado = true
            else if (atrasPulsado) {
                atrasPulsado = false
                if (!e.isCanceled) atras()
            }
            return true
        }
        if (video.abierto) return teclaVideo(k, abajo, e.repeatCount) || super.dispatchKeyEvent(e)
        if (pila.isNotEmpty()) return super.dispatchKeyEvent(e)
        if (barraVisible) {
            barra.tocar()
            if (k == KeyEvent.KEYCODE_MENU || (k == KeyEvent.KEYCODE_DPAD_DOWN && !barra.panelAbierto)) {
                if (abajo) {
                    tragada = k
                    ocultarBarra()
                }
                return true
            }
            return super.dispatchKeyEvent(e)
        }
        return when (k) {
            KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (abajo) {
                    if (e.repeatCount == 0) pantalla.postDelayed(abrirConOk, 550)
                } else {
                    pantalla.removeCallbacks(abrirConOk)
                    puntero.pulsar()
                }
                true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (!abajo) mostrarBarra()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (abajo && e.repeatCount == 0) video.alternar()
                true
            }
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                if (abajo) puntero.rueda(-5f)
                true
            }
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                if (abajo) puntero.rueda(5f)
                true
            }
            else -> puntero.tecla(e) || super.dispatchKeyEvent(e)
        }
    }

    private fun atras() {
        when {
            video.abierto -> if (!video.atras()) salirDelVideo()
            pila.isNotEmpty() -> if (!pila.last().atras()) volver()
            barraVisible -> if (barra.panelAbierto) barra.cerrarEscudo() else ocultarBarra()
            else -> atrasEnPagina()
        }
    }

    fun salirDelVideo() {
        video.cerrar()
        puntero.visibility = View.VISIBLE
    }

    private fun teclaVideo(k: Int, abajo: Boolean, repite: Int): Boolean {
        if (video.menuAbierto && k in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER) {
            if (abajo) video.teclaMenu(k, repite)
            return true
        }
        when (k) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE ->
                if (abajo && repite == 0) {
                    // Sin contacto con el video (marco de otro sitio en un WebView antiguo): la barra espaciadora.
                    if (k == KeyEvent.KEYCODE_DPAD_CENTER && video.omitir()) return true
                    if (pagina?.video != null) video.alternar()
                    else for (a in 0..1) pagina?.web?.dispatchKeyEvent(KeyEvent(a, KeyEvent.KEYCODE_SPACE))
                }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> if (abajo && repite % 3 == 0) video.saltar(-10)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (abajo && repite % 3 == 0) video.saltar(10)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (abajo && repite == 0) video.abrirMenu()
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> if (abajo) video.mostrar()
            else -> return false
        }
        return true
    }

    // --- Vida de la app ---

    override fun onStart() {
        super.onStart()
        detenida = false
        telefono.reanudar()
        pagina?.let {
            it.web.resumeTimers()
            if (pila.isEmpty()) {
                it.web.onResume()
                Datos.paginaAbierta = true
            }
        }
        if (pagina == null && pila.isEmpty()) actual?.let(::irA) ?: verInicio()
    }

    override fun onStop() {
        detenida = true
        telefono.pausar()
        puntero.parar()
        pantalla.removeCallbacks(abrirConOk)
        if (video.abierto) atras()
        guardarActual()
        Datos.paginaAbierta = false
        pagina?.let {
            it.orden(JSONObject().put("t", "pausar"))
            it.web.onPause()
            it.web.pauseTimers()
        }
        super.onStop()
    }

    /** Fuera de la vista y con el TV escaso de memoria, la página se guarda y se libera. */
    override fun onTrimMemory(nivel: Int) {
        super.onTrimMemory(nivel)
        if (detenida && nivel >= TRIM_MEMORY_BACKGROUND && pagina != null) {
            pagina?.web?.resumeTimers()
            soltar()
        }
    }

    override fun onDestroy() {
        pagina?.destruir()
        pagina = null
        super.onDestroy()
    }
}

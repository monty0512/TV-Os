package com.jhonatan.navegador

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import android.view.KeyEvent as K

/**
 * Recorre la app con el mando en un TV simulado y guarda capturas. Necesita las páginas de prueba:
 * adb shell am instrument -w -e sitio http://10.0.2.2:8099 com.jhonatan.navegador.test/com.jhonatan.navegador.Recorrido
 */
class Recorrido : Instrumentation() {
    private lateinit var act: NavegadorActivity
    private var sitio = ""
    private var solo = ""
    private var fallos = 0

    override fun onCreate(a: Bundle) {
        super.onCreate(a)
        sitio = a.getString("sitio", "http://10.0.2.2:8099")
        solo = a.getString("solo", "")
        start()
    }

    override fun onStart() {
        super.onStart()
        try {
            pruebas()
        } catch (e: Throwable) {
            fallos++
            Log.e(TAG, "PRUEBA rota", e)
        }
        Log.i(TAG, "PRUEBA FIN fallos=$fallos")
        finish(Activity.RESULT_OK, Bundle().apply { putInt("fallos", fallos) })
    }

    private fun ver(que: String, bien: Boolean) {
        if (!bien) fallos++
        Log.i(TAG, "PRUEBA ${if (bien) "bien" else "MAL "} $que")
    }

    private fun <T> ui(f: () -> T): T {
        var r: T? = null
        runOnMainSync { r = f() }
        @Suppress("UNCHECKED_CAST") return r as T
    }

    private fun hasta(seg: Int = 60, f: () -> Boolean): Boolean {
        val fin = SystemClock.uptimeMillis() + seg * 1000
        while (SystemClock.uptimeMillis() < fin) {
            if (ui(f)) return true
            SystemClock.sleep(200)
        }
        return false
    }

    private fun tecla(k: Int, ms: Long = 40) {
        val t = SystemClock.uptimeMillis()
        sendKeySync(KeyEvent(t, t, K.ACTION_DOWN, k, 0))
        SystemClock.sleep(ms)
        sendKeySync(KeyEvent(t, SystemClock.uptimeMillis(), K.ACTION_UP, k, 0))
        SystemClock.sleep(500)
    }

    private fun js(c: String): String {
        val l = CountDownLatch(1)
        var r = ""
        ui { act.pagina!!.web.evaluateJavascript(c) { r = it ?: ""; l.countDown() } }
        l.await(20, TimeUnit.SECONDS)
        return r.trim('"')
    }

    private fun foto(n: String) {
        SystemClock.sleep(700)
        val b = uiAutomation.takeScreenshot() ?: return Log.w(TAG, "sin captura $n").let {}
        File(targetContext.filesDir, "f-$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun buscarTexto(v: android.view.View, si: (String) -> Boolean): String? = when (v) {
        is android.widget.TextView -> v.text.toString().takeIf(si)
        is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { buscarTexto(v.getChildAt(it), si) }
        else -> null
    }

    private fun pedir(u: String, cuerpo: String?): Int {
        val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 15000
        if (cuerpo != null) {
            c.doOutput = true
            c.outputStream.use { it.write(cuerpo.toByteArray()) }
        }
        return c.responseCode.also { c.disconnect() }
    }

    private fun foco() = act.currentFocus?.contentDescription?.toString().orEmpty()

    private fun pruebaVideo() {
        js("(function(){var v=document.querySelector('video');v.style='position:fixed;left:320px;top:126px;width:320px;height:180px;z-index:9';v.muted=true;v.play()})()")
        ver("detecta el video", hasta(60) { act.pagina?.video != null })
        js("document.querySelector('video').pause()")
        SystemClock.sleep(1500)
        ui { act.pantallaCompleta() }
        ver("video a pantalla completa", hasta(40) { act.video.abierto })
        SystemClock.sleep(1500)
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK reproduce", hasta(20) { act.pagina?.video?.pausa == false })
        foto("6-video")
        var ant = suma()
        var cambios = 0
        repeat(20) { SystemClock.sleep(400); val n = suma(); if (n != ant) cambios++; ant = n }
        Log.i(TAG, "PRUEBA cambios de imagen en 8 s: $cambios")
        ver("la imagen del video avanza", cambios > 2)
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK pausa", hasta(20) { act.pagina?.video?.pausa == true })
        val antes = ui { act.pagina!!.video!!.pos }
        tecla(K.KEYCODE_DPAD_RIGHT)
        ver("▶ adelanta 10 s", hasta(20) { (act.pagina?.video?.pos ?: 0.0) > antes + 8 })
        foto("6b-video-pausa")
        tecla(K.KEYCODE_BACK)
        ver("Atrás sale del video", hasta(10) { !act.video.abierto })
        SystemClock.sleep(1500)
        js("if(document.querySelector('video').controls)document.title='con controles'")
        ver("la página recupera sus controles", hasta(10) { act.pagina?.titulo == "con controles" })
        js("document.title='Rutas y viajes'")
    }

    /** Escribe con el teclado propio, moviendo el foco como lo haría OK sobre cada letra. */
    private fun teclas(t: String) = t.forEach { c -> ui { buscarVista(act.window.decorView) { it.contentDescription == "$c" }!!.performClick() } }

    private fun buscarVista(v: android.view.View, f: (android.view.View) -> Boolean): android.view.View? {
        if (v.isShown && f(v)) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) buscarVista(v.getChildAt(i), f)?.let { return it }
        return null
    }

    private fun leer(u: String) = runCatching { org.json.JSONObject(java.net.URL(u).openStream().reader().use { it.readText() }) }.getOrNull()

    private fun pruebaEscribir() {
        ui { act.verInicio() }
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("el teclado empieza en la q", foco() == "q")
        teclas("rut")
        SystemClock.sleep(3500)
        foto("2-escribir")
        tecla(K.KEYCODE_DPAD_UP)
        ver("▲ pasa a los números", foco() == "1")
        tecla(K.KEYCODE_DPAD_UP)
        val primera = foco()
        ver("▲ otra vez llega a la primera sugerencia: $primera", primera == ui { (buscarVista(act.window.decorView) { it is Escribir } as Escribir).primera() })
        foto("2a-sugerencia")
        tecla(K.KEYCODE_BACK)
        ver("Atrás vuelve a las letras sin cerrar", foco() == "q")
        tecla(K.KEYCODE_DPAD_DOWN); tecla(K.KEYCODE_DPAD_DOWN); tecla(K.KEYCODE_DPAD_RIGHT)
        ver("las flechas recorren las letras: ${foco()}", foco() == "z")
        ui { buscarVista(act.window.decorView) { it.contentDescription == "Borrar" }!!.requestFocus() }
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("borrar quita una letra", ui { (buscarVista(act.window.decorView) { it is Escribir } as Escribir).texto } == "ru")
        ui { buscarVista(act.window.decorView) { it.contentDescription == "1" }!!.requestFocus() }
        SystemClock.sleep(1500)
        tecla(K.KEYCODE_DPAD_UP)
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK en la sugerencia la abre", hasta(20) { act.pagina != null && buscarVista(act.window.decorView) { it is Escribir } == null })
    }

    /** Lo que se ve cambia de verdad: el título y los enlaces pueden ir bien con la imagen congelada. */
    private fun pruebaDibujo(cuando: String) {
        ui { act.abrir("$sitio/verde.html") }
        hasta { act.pagina?.titulo == "Verde" && act.pagina?.progreso == 100 }
        ver("la página se dibuja $cuando", hasta(12) { SystemClock.sleep(800); color(0.9f, 0.9f) == 0xFF00AA00.toInt() })
    }

    /** Resumen de la imagen en pantalla, sin la franja de los controles. */
    private fun suma(): Int {
        val b = Bitmap.createBitmap(240, 135, Bitmap.Config.ARGB_8888)
        val l = CountDownLatch(1)
        android.view.PixelCopy.request(act.window, b, { l.countDown() }, android.os.Handler(android.os.Looper.getMainLooper()))
        l.await(10, TimeUnit.SECONDS)
        return IntArray(240 * 80).also { b.getPixels(it, 0, 240, 0, 0, 240, 80) }.contentHashCode()
    }

    private fun color(fx: Float, fy: Float): Int {
        val b = Bitmap.createBitmap(act.window.decorView.width, act.window.decorView.height, Bitmap.Config.ARGB_8888)
        val l = CountDownLatch(1)
        android.view.PixelCopy.request(act.window, b, { l.countDown() }, android.os.Handler(android.os.Looper.getMainLooper()))
        l.await(10, TimeUnit.SECONDS)
        return b.getPixel((b.width * fx).toInt(), (b.height * fy).toInt()).also { Log.i(TAG, "PRUEBA color ${Integer.toHexString(it)}") }
    }

    /** Página propia que imita las piezas del reproductor de YouTube que usa el menú. */
    private fun pruebaMenu() {
        val t = { act.pagina?.titulo.orEmpty() }
        val f = { ui { act.video.findFocus()?.contentDescription?.toString().orEmpty() } }
        val espera = { SystemClock.sleep(900) }
        ui { act.abrir("$sitio/yt.html") }
        hasta { act.pagina?.progreso == 100 && t() == "Falso" }
        SystemClock.sleep(2000)
        js("document.querySelector('video').play()")
        ver("detecta el video", hasta(60) { act.pagina?.video != null })
        ui { act.pantallaCompleta() }
        ver("video a pantalla completa", hasta(40) { act.video.abierto })
        SystemClock.sleep(1500)
        tecla(K.KEYCODE_DPAD_DOWN)
        ver("▼ abre el menú", hasta(10) { act.video.menuAbierto })
        ver("empieza en Calidad: ${f()}", f() == "Calidad 720p")
        foto("8-menu")
        tecla(K.KEYCODE_DPAD_CENTER); espera()
        ver("OK abre la lista en la elegida: ${f()}", f() == "Automática")
        repeat(3) { tecla(K.KEYCODE_DPAD_DOWN) }
        ver("▼ baja por la lista: ${f()}", f() == "480p")
        foto("8b-calidad")
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK cambia la calidad", hasta(10) { "cal large" in t() })
        ver("y el botón lo dice", hasta(10) { act.video.findFocus()?.contentDescription == "Calidad 480p" })
        tecla(K.KEYCODE_DPAD_RIGHT); tecla(K.KEYCODE_DPAD_CENTER)
        ver("subtítulos", hasta(10) { "sub true" in t() && act.video.findFocus()?.contentDescription == "Subtítulos Sí" })
        tecla(K.KEYCODE_DPAD_RIGHT); tecla(K.KEYCODE_DPAD_CENTER); espera(); tecla(K.KEYCODE_DPAD_DOWN); tecla(K.KEYCODE_DPAD_CENTER)
        ver("velocidad", hasta(10) { "vel 1.25" in t() })
        tecla(K.KEYCODE_DPAD_CENTER); espera(); tecla(K.KEYCODE_BACK)
        ver("Atrás cierra solo la lista: ${f()}", f().startsWith("Velocidad") && act.video.abierto)
        tecla(K.KEYCODE_DPAD_UP)
        ver("▲ cierra el menú", hasta(5) { !act.video.menuAbierto })
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK vuelve a pausar", hasta(10) { act.pagina?.video?.pausa == true })
        tecla(K.KEYCODE_DPAD_CENTER)
        js("anuncio(false)"); SystemClock.sleep(2000)
        tecla(K.KEYCODE_DPAD_DOWN); espera()
        ver("en un anuncio no hay menú", !act.video.menuAbierto)
        js("anuncio(true)")
        ver("sale Omitir anuncio", hasta(10) { buscarVista(act.video) { it.contentDescription == "Omitir anuncio" } != null })
        foto("8c-anuncio")
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK lo omite", hasta(10) { "omitido" in t() })
        Log.i(TAG, "PRUEBA ${ui(t)}")
        ver("y el botón se va", hasta(10) { buscarVista(act.video) { it.contentDescription == "Omitir anuncio" } == null })
        SystemClock.sleep(3000)
        tecla(K.KEYCODE_DPAD_DOWN); hasta(10) { act.video.menuAbierto }
        repeat(4) { tecla(K.KEYCODE_DPAD_RIGHT) }
        ver("el último es Salir: ${f()}", f() == "Salir")
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("y sale del video", hasta(10) { !act.video.abierto })
    }

    /** YouTube no se alcanza desde la prueba: se pregunta al filtro lo mismo que preguntaría el WebView. */
    private fun pruebaYouTube() {
        ver("YouTube viene sin bloqueo", !Datos.bloqueaEn("youtube.com") && !Datos.bloqueaEn("youtube-nocookie.com"))
        ver("los demás sitios siguen con bloqueo", Datos.bloqueaEn("eltiempo.com") && Datos.bloqueaEn("google.com"))
        ui { act.abrir("$sitio/lista.html") }
        hasta { act.pagina?.titulo == "Lista" && act.pagina?.progreso == 100 }
        val anuncio = "https://googleads.g.doubleclick.net/pagead/id"
        val medicion = "https://www.youtube.com/api/stats/ads?ver=2"
        ver("en otra página se bloquea el anuncio", corta(anuncio, "$sitio/"))
        ver("sin página de origen también", corta(anuncio, null))
        ver("dentro del reproductor de YouTube no", !corta(anuncio, "https://www.youtube.com/") && !corta(medicion, "https://www.youtube-nocookie.com/"))
        ui { Datos.ponerBloqueo("youtube.com", true) }
        ver("el escudo lo vuelve a encender", corta(medicion, "https://www.youtube.com/"))
        ui { Datos.ponerBloqueo("youtube.com", false) }
    }

    private fun corta(u: String, origen: String?): Boolean {
        val r = object : android.webkit.WebResourceRequest {
            override fun getUrl() = android.net.Uri.parse(u)
            override fun isForMainFrame() = false
            override fun isRedirect() = false
            override fun hasGesture() = false
            override fun getMethod() = "GET"
            override fun getRequestHeaders() = if (origen == null) mapOf() else mapOf("Referer" to origen)
        }
        var c: android.webkit.WebViewClient? = null
        ui { c = act.pagina!!.web.webViewClient }
        return c!!.shouldInterceptRequest(act.pagina!!.web, r) != null
    }

    private fun pruebaCelular() {
        ui { act.verCodigo() }
        val url = buscarTexto(act.window.decorView) { it.startsWith("http://") }.orEmpty()
        val casa = sitio.removePrefix("http://")
        foto("2b-codigo")
        ver("rechaza otra clave", pedir(url.dropLast(2) + "11", null) == 404 && pedir("$url/estado".replace(url.takeLast(12), "x".repeat(12)), null) == 404)
        ver("entrega la página", pedir(url, null) == 200)
        ver("al conectarse se cierra el código", hasta(10) { buscarVista(act.window.decorView) { it is Codigo } == null })
        ver("busca lo guardado", leer("$url/sugerir?q=ruta")?.getJSONArray("l")?.toString().orEmpty().contains("Rutas y viajes"))
        ver("recibe un texto", pedir("$url/abrir", "{\"t\":\"$casa/dos.html\"}") == 200)
        ver("y lo abre", hasta { act.pagina?.titulo == "Pagina dos" && act.pagina?.progreso == 100 })
        ver("recibe otro con el mismo enlace", pedir("$url/abrir", "{\"t\":\"$casa/lista.html\"}") == 200)
        ver("y también lo abre", hasta { act.pagina?.titulo == "Lista" && act.pagina?.progreso == 100 })
        SystemClock.sleep(1500)
        val l = leer("$url/estado")?.optJSONArray("l")
        ver("manda los enlaces de la página: ${l?.length()}", l?.length() == 3)
        val h = l?.optJSONObject(0)?.optString("h").orEmpty()
        ver("elegir uno lo abre en el TV", pedir("$url/elegir", "{\"h\":\"$h\"}") == 200 && hasta { act.pagina?.titulo == "Pagina dos" })
        ver("Atrás desde el celular", pedir("$url/atras", "{\"x\":1}") == 200 && hasta { act.pagina?.titulo == "Lista" })
        ui { act.telefono.pausar() }
        ver("fuera de pantalla no escucha", runCatching { pedir(url, null) }.isFailure)
        ui { act.telefono.reanudar() }
        SystemClock.sleep(500)
        ver("al volver sirve el mismo enlace", runCatching { pedir(url, null) }.getOrNull() == 200)
        enlaceCelular = url
    }
    private var enlaceCelular = ""

    private fun pruebaPuntero() {
        ui { act.abrir("$sitio/lista.html") }
        hasta { act.pagina?.titulo == "Lista" && act.pagina?.progreso == 100 }
        SystemClock.sleep(2000)
        js("window.pasos=[];addEventListener('mousemove',function(e){var a=e.target.closest('a');pasos.push(a?a.id:'-')},true)")
        repeat(3) { tecla(K.KEYCODE_DPAD_DOWN); SystemClock.sleep(2500) }
        js("document.title=pasos.filter(function(x,i){return x!='-'&&x!=pasos[i-1]}).join(' ')")
        ver("▼ pasa por los enlaces seguidos", hasta(5) { act.pagina!!.web.title.orEmpty().contains("e") }.let { ui { act.pagina!!.web.title }.also { Log.i(TAG, "PRUEBA ruta $it") }.orEmpty().let { t -> t == "e1 e2 e3" || t == "e2 e3 e4" } })
        foto("3b-salto")
    }

    private fun pruebas() {
        targetContext.filesDir.listFiles()?.filter { it.name.startsWith("f-") }?.forEach { it.delete() }
        act = startActivitySync(Intent(targetContext, NavegadorActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as NavegadorActivity
        if (solo == "celular") {
            pruebaCelular()
            pruebaDibujo("tras usar el celular")
            foto("v")
            return
        }
        if (solo == "menu") {
            pruebaMenu()
            return
        }
        if (solo == "youtube") {
            pruebaYouTube()
            return
        }
        if (solo == "cambios") {
            ui { act.abrir("$sitio/index.html") }
            ver("carga la página", hasta { act.pagina?.progreso == 100 && act.pagina?.titulo == "Rutas y viajes" })
            SystemClock.sleep(3000)
            ver("se presenta como PC", ui { act.pagina!!.web.settings.userAgentString }.contains("X11; Linux x86_64"))
            pruebaVideo()
            pruebaPuntero()
            pruebaCelular()
            pruebaEscribir()
            return
        }
        if (solo == "video") {
            ui { act.abrir("$sitio/index.html") }
            ver("carga la página", hasta { act.pagina?.progreso == 100 && act.pagina?.titulo == "Rutas y viajes" })
            SystemClock.sleep(2000)
            return pruebaVideo()
        }
        ver("el foco empieza en Buscar", foco() == "Buscar")
        foto("1-inicio")
        tecla(K.KEYCODE_DPAD_DOWN)
        ver("abajo llega a favoritos: ${foco()}", foco() == "Google")

        ui { act.abrir("$sitio/index.html") }
        ver("carga la página", hasta { act.pagina?.progreso == 100 && act.pagina?.titulo == "Rutas y viajes" })
        ver("cuenta 2 anuncios: ${act.pagina!!.anuncios.get()}", hasta(20) { act.pagina!!.anuncios.get() == 2 })
        ver("cuenta 1 rastreador: ${act.pagina!!.rastreadores.get()}", act.pagina!!.rastreadores.get() == 1)
        var oculto = false
        for (i in 0..30) {
            oculto = js("getComputedStyle(document.getElementById('ad-banner')).display") == "none"
            if (oculto) break
            SystemClock.sleep(500)
        }
        ver("oculta el hueco del anuncio", oculto)
        foto("3-pagina")

        // Un toque salta a un enlace; el anillo queda sobre él.
        repeat(2) { tecla(K.KEYCODE_DPAD_UP) ; SystemClock.sleep(700) }
        foto("3b-salto")
        ui { act.ocultarBarra() }

        tecla(K.KEYCODE_DPAD_CENTER, 900)
        ver("mantener OK abre la barra: ${foco()}", hasta(5) { foco().startsWith("Buscar") })
        tecla(K.KEYCODE_DPAD_RIGHT)
        foto("4-barra")
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("guarda en favoritos", ui { Datos.esFavorito(act.pagina!!.url) })
        tecla(K.KEYCODE_DPAD_RIGHT)
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("el escudo enfoca su interruptor: ${foco()}", foco() == "Bloquear en este sitio")
        foto("5-escudo")
        tecla(K.KEYCODE_BACK)
        ver("Atrás vuelve al escudo", foco() == "Anuncios bloqueados")
        tecla(K.KEYCODE_BACK)

        // Mantener abajo desplaza la página.
        tecla(K.KEYCODE_DPAD_DOWN, 5000)
        SystemClock.sleep(1500)
        val y = js("Math.round(scrollY)").toDoubleOrNull() ?: 0.0
        ver("mantener ▼ desplaza: $y", y > 100)
        tecla(K.KEYCODE_DPAD_UP, 9000)
        ver("arriba del todo sale la barra", hasta(10) { foco().startsWith("Buscar") })
        ui { act.ocultarBarra() }

        // Pulsar con el puntero.
        js("scrollTo(0,0)")
        js("(function(){var a=document.createElement('button');a.id='g';a.style='position:fixed;left:0;top:0;width:100%;height:100%;margin:0;z-index:9;background:#def';a.textContent='EMERGENTE';a.onclick=function(){window.open('http://malo.example/x')};document.body.appendChild(a)})()")
        SystemClock.sleep(1500)
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("bloquea la ventana emergente", hasta(20) { act.pagina!!.emergentes == 1 })
        ver("y no sale de la página", ui { act.pagina!!.url.endsWith("index.html") })
        foto("5b-emergente")
        js("(function(){var g=document.getElementById('g');g.remove();var a=document.createElement('a');a.id='h';a.href='dos.html';a.target='_blank';a.textContent='NUEVA';a.style='position:fixed;left:0;top:0;width:100%;height:100%;margin:0;z-index:9;background:#efd';document.body.appendChild(a)})()")
        SystemClock.sleep(1500)
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("un enlace a ventana nueva se abre aquí", hasta(40) { act.pagina?.titulo == "Pagina dos" })
        tecla(K.KEYCODE_BACK)
        ver("Atrás vuelve a la anterior", hasta(40) { act.pagina?.titulo == "Rutas y viajes" && act.pagina?.progreso == 100 })

        pruebaVideo()

        SystemClock.sleep(1000)
        ui { act.verPestanas() }
        foto("7-pestanas")
        ver("hay una pestaña", ui { Datos.pestanas.size == 1 })
        ui { act.nuevaPestana() }
        ver("nueva pestaña libera la anterior", ui { act.pagina == null })
        ui { act.abrir("$sitio/dos.html") }
        ver("abre en la segunda", hasta { act.pagina?.titulo == "Pagina dos" && act.pagina?.progreso == 100 } && ui { Datos.pestanas.size == 2 })
        ui { act.irA(Datos.pestanas[0]) }
        ver("la primera vuelve con su historial", hasta { act.pagina?.titulo == "Rutas y viajes" })

        SystemClock.sleep(4000)
        ui { act.verInicio() }
        foto("1b-inicio-con-datos")
        ui { act.escribir("") }
        teclas("ru")
        foto("2-escribir")
        ui { act.verCodigo() }
        ver("el código enfoca Cerrar", foco() == "Cerrar")
        foto("2b-codigo")
        ui { act.volver() }
        ui { act.volver() }
        ver("al cerrar todo queda Inicio", foco() == "Buscar")
        ui { act.verAjustes() }
        ver("Ajustes enfoca la primera fila", foco() == "Bloquear anuncios y rastreadores")
        foto("8-ajustes")
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK apaga el bloqueo", ui { !Datos.bloquear })
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("y lo enciende, sin perder el foco", ui { Datos.bloquear } && foco() == "Bloquear anuncios y rastreadores")
        tecla(K.KEYCODE_BACK)
        ver("Atrás vuelve a Inicio", foco() == "Buscar")

        pruebaCelular()
    }

}

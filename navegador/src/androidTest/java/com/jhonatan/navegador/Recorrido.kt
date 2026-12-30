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
        js("(function(){var v=document.querySelector('video');v.style='position:fixed;left:0;top:0;width:100%;height:100%;z-index:9';v.muted=true;v.play()})()")
        ver("detecta el video", hasta(60) { act.pagina?.video != null })
        // En el simulador, reproducir ocupa todo el procesador y la pulsación no llega: se pausa antes.
        js("document.querySelector('video').pause()")
        SystemClock.sleep(3000)
        ui { act.pantallaCompleta() }
        repeat(6) { Log.i(TAG, "NAVJ " + js("document.visibilityState+' '+document.hasFocus()+' '+(window.__r=(window.__r||0))+' '+(requestAnimationFrame(function(){__r++}),1)")); SystemClock.sleep(1000) }
        ver("video a pantalla completa", hasta(10) { act.video.abierto })
        SystemClock.sleep(1500)
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK reproduce", hasta(20) { act.pagina?.video?.pausa == false })
        foto("6-video")
        tecla(K.KEYCODE_DPAD_CENTER)
        ver("OK pausa", hasta(20) { act.pagina?.video?.pausa == true })
        val antes = ui { act.pagina!!.video!!.pos }
        tecla(K.KEYCODE_DPAD_RIGHT)
        ver("▶ adelanta 10 s", hasta(20) { (act.pagina?.video?.pos ?: 0.0) > antes + 8 })
        foto("6b-video-pausa")
        tecla(K.KEYCODE_BACK)
        ver("Atrás sale del video", hasta(10) { !act.video.abierto })
    }

    private fun pruebas() {
        targetContext.filesDir.listFiles()?.filter { it.name.startsWith("f-") }?.forEach { it.delete() }
        act = startActivitySync(Intent(targetContext, NavegadorActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as NavegadorActivity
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
        ui { (act.currentFocus as android.widget.EditText).setText("ru") }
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

        // Lo que manda el celular se abre; con otra clave no responde.
        ui { act.verCodigo() }
        val url = buscarTexto(act.window.decorView) { it.startsWith("http://") }.orEmpty()
        ver("rechaza otra clave", pedir(url.dropLast(2) + "zz", null) == 404)
        ver("muestra el formulario", pedir(url, null) == 200)
        ver("recibe el texto", pedir(url, "t=" + java.net.URLEncoder.encode("${sitio.removePrefix("http://")}/dos.html", "UTF-8")) == 200)
        ver("y lo abre", hasta { act.pagina?.titulo == "Pagina dos" && act.pagina?.progreso == 100 })
        ver("el código deja de escuchar", runCatching { pedir(url, null) }.isFailure)
    }

}

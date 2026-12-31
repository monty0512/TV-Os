package com.jhonatan.navegador

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.jhonatan.navegador.bloqueo.Motor

/** Una pantalla que tapa la página. */
abstract class Pantalla(protected val act: NavegadorActivity) : FrameLayout(act) {
    init {
        isClickable = true
        isFocusable = false // El foco es siempre de un botón, nunca del fondo.
    }

    /** Qué recibe el foco al abrir. */
    abstract fun enfocar()
    /** true si Atrás se usó dentro de la pantalla. */
    open fun atras() = false
    protected fun titulo(t: String) = act.texto(t, 30, tipo = C.negrita)
}

fun hace(f: Long): String {
    val min = (System.currentTimeMillis() - f) / 60_000
    return when {
        min < 1 -> "Ahora"
        min < 60 -> "Hace $min min"
        min < 24 * 60 -> "Hace ${min / 60} h"
        min < 48 * 60 -> "Ayer"
        else -> "Hace ${min / 1440} días"
    }
}

class Inicio(act: NavegadorActivity) : Pantalla(act) {
    private val buscar: View
    private val pestanas = act.boton(R.drawable.ic_copy, "${Datos.pestanas.size}", "Pestañas") { act.verPestanas() }

    init {
        background = Paisaje()
        addView(titulo("Navegador"), en(WRAP, WRAP, x = dp(48), y = dp(30)))
        buscar = act.fila(act.icono(R.drawable.ic_search, 23), act.texto("Busca o escribe una dirección", 18, C.tenue), hueco = 14).apply {
            setPadding(dp(24), 0, dp(24), 0)
            background = conFoco(context, C.caja, 29)
            isFocusable = true
            contentDescription = "Buscar"
            setOnClickListener { act.escribir("") }
        }
        val arriba = act.fila(
            pestanas,
            act.boton(R.drawable.ic_settings, "Ajustes", "Ajustes") { act.verAjustes() }, hueco = 10,
        )
        addView(arriba, en(WRAP, WRAP, Gravity.TOP or Gravity.END, y = dp(28), x2 = dp(48)))
        addView(buscar, en(MATCH, dp(58), x = dp(48), y = dp(88), x2 = dp(48)))

        addView(act.texto("Favoritos", 16, tipo = C.negrita), en(WRAP, WRAP, x = dp(48), y = dp(166)))
        if (Datos.favoritos.isEmpty()) {
            addView(act.texto("Abre una página y pulsa la estrella de la barra para guardarla aquí.", 15, C.tenue), en(WRAP, WRAP, x = dp(48), y = dp(204)))
        } else {
            val v = Datos.favoritos.map(::favorito)
            addView(carril(v, 14), en(MATCH, dp(140), y = dp(186)))
            // Bajar desde el buscador lleva siempre al primero.
            val primero = (v[0] as LinearLayout).getChildAt(0)
            primero.id = View.generateViewId()
            buscar.nextFocusDownId = primero.id
        }
        if (Datos.historial.isNotEmpty()) {
            addView(act.texto("Sigue donde ibas", 16, tipo = C.negrita), en(WRAP, WRAP, x = dp(48), y = dp(330)))
            val vistos = Datos.historial.distinctBy { Motor.sitio(Motor.hostDe(it.url)) }.take(8)
            addView(carril(vistos.map(::reciente), 18), en(MATCH, dp(185), y = dp(350)))
        }
    }

    private fun carril(v: List<View>, hueco: Int) = HorizontalScrollView(act).apply {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        isFocusable = false
        setPadding(dp(48), dp(14), dp(48), dp(6))
        addView(act.fila(*v.toTypedArray(), hueco = hueco).apply { gravity = Gravity.TOP; clipChildren = false })
        clipChildren = false
    }

    private fun favorito(s: Sitio): View {
        val host = Motor.hostDe(s.url)
        val (c1, c2) = COLORES[Math.floorMod(Motor.sitio(host).hashCode(), COLORES.size)]
        val im = ImageView(act)
        val letra = act.texto(s.titulo.ifEmpty { Direcciones.corta(s.url) }.take(1).uppercase(), 34, Color.WHITE, C.negrita)
        val dentro = FrameLayout(act).apply {
            addView(letra, en(WRAP, WRAP, Gravity.CENTER))
            addView(im, en(dp(38), dp(38), Gravity.CENTER))
        }
        val (caja, _) = act.tarjeta(dp(132), dp(78), 18, c2, dentro)
        caja.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(c1, c2)).apply { cornerRadius = dp(18).toFloat() }
        Datos.verIcono(host) { if (it != null) { im.setImageBitmap(it); letra.visibility = GONE } }
        caja.contentDescription = s.titulo
        caja.setOnClickListener { act.abrir(s.url) }
        caja.setOnLongClickListener { act.preguntar(s.titulo, "Quitar de favoritos") { Datos.cambiarFavorito(s.url, ""); act.verInicio() }; true }
        return act.columna(caja, act.texto(s.titulo, 14).apply {
            gravity = Gravity.CENTER
            layoutParams = lp(dp(132)).apply { topMargin = dp(10) }
        })
    }

    private fun reciente(s: Sitio): View {
        val (caja, im) = act.tarjeta(dp(276), dp(104), 16, C.boton)
        im.scaleType = ImageView.ScaleType.CENTER_CROP
        Datos.verVista(s.url) { im.poner(it) }
        caja.contentDescription = s.titulo
        caja.setOnClickListener { act.abrir(s.url) }
        caja.setOnLongClickListener { act.preguntar(s.titulo, "Quitar del historial") { Datos.olvidar(s.url); act.verInicio() }; true }
        return act.columna(
            caja,
            act.texto(s.titulo, 14).apply { layoutParams = lp(dp(276)).apply { topMargin = dp(9) } },
            act.texto(hace(s.fecha), 12.5, C.tenue).apply { layoutParams = lp().apply { topMargin = dp(3) } },
        )
    }

    override fun enfocar() {
        (pestanas.getChildAt(1) as TextView).text = "${Datos.pestanas.size}" // Al volver de Pestañas puede haber menos.
        buscar.requestFocus()
    }

    private companion object {
        val COLORES = listOf("#FF8A65" to "#E0482F", "#FFC857" to "#E08A1F", "#5DDC86" to "#1F9D4D", "#8F7BFF" to "#5B45D6", "#FF8FC0" to "#D63D80", "#5FD0E8" to "#1B8FB5")
            .map { Color.parseColor(it.first) to Color.parseColor(it.second) }
    }
}

/** Lo escrito, con su cursor. Al abrirse con una dirección, la primera tecla la reemplaza. */
private class Campo(act: NavegadorActivity) : android.widget.TextView(act) {
    var marcado = false
        set(v) { field = v; invalidate() }
    private val cursor = android.graphics.Paint().apply { color = C.acento }
    private val fondo = android.graphics.Paint().apply { color = Color.parseColor("#665B8CFF") }

    init {
        setTextColor(C.texto)
        textSize = 18f
        typeface = C.media
        isSingleLine = true
        gravity = Gravity.CENTER_VERTICAL
        setHorizontallyScrolling(true)
    }

    override fun onDraw(c: android.graphics.Canvas) {
        val ancho = paint.measureText(text.toString())
        // Se ve siempre el final, que es donde se escribe.
        scrollTo(maxOf(0f, ancho + dp(8) - width).toInt(), 0)
        val m = (height - dp(24)) / 2f
        if (marcado) c.drawRect(0f, m, ancho, height - m, fondo)
        super.onDraw(c)
        if (!marcado) c.drawRect(ancho + dp(2), m, ancho + dp(4), height - m, cursor)
    }
}

class Escribir(act: NavegadorActivity, inicial: String) : Pantalla(act) {
    private val campo = Campo(act)
    private val dictado: EditText
    private val lista = act.columna().apply {
        background = redondo(act, C.caja, 22, C.linea)
        setPadding(dp(8), dp(8), dp(8), dp(8))
    }
    private val teclado = Teclado(act, ::agregar, ::borrar, ::dictar) { ir(texto) }
    private val idCelular = View.generateViewId()
    private var pedido = 0
    private val delTv get() = act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    val texto get() = campo.text.toString()
    fun primera() = lista.getChildAt(0)?.contentDescription?.toString()

    init {
        background = Paisaje()
        campo.text = inicial
        campo.marcado = inicial.isNotEmpty()
        // El teclado del TV solo aparece para dictar.
        dictado = object : EditText(act) {
            override fun onKeyPreIme(k: Int, e: KeyEvent): Boolean {
                if (k != KeyEvent.KEYCODE_BACK) return super.onKeyPreIme(k, e)
                if (e.action == KeyEvent.ACTION_UP) dejarDeDictar()
                return true
            }
        }.apply {
            background = null
            setTextColor(C.texto)
            textSize = 18f
            typeface = C.media
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(0, 0, 0, 0)
            visibility = GONE
            contentDescription = "Dictado"
            setOnEditorActionListener { _, a, e ->
                if (a == EditorInfo.IME_ACTION_GO || e?.action == KeyEvent.ACTION_DOWN) ir(text.toString())
                true
            }
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable) = cambiar(s.toString())
                override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
            })
        }
        val celular = act.boton(R.drawable.ic_device_mobile, "Escribir desde el celular", "Escribir desde el celular") { act.verCodigo() }
        val barra = LinearLayout(act).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = redondo(act, C.caja, 29, C.linea)
            setPadding(dp(24), 0, dp(8), 0)
            addView(act.icono(R.drawable.ic_search, 23))
            for (v in listOf(campo, dictado)) addView(v, lp(0, MATCH, 1f).apply { marginStart = dp(14); marginEnd = dp(14) })
            addView(celular)
        }
        addView(barra, en(MATCH, dp(58), x = dp(48), y = dp(24), x2 = dp(48)))
        addView(lista, en(MATCH, WRAP, x = dp(48), y = dp(92), x2 = dp(48)))
        addView(teclado, en(MATCH, dp(226), Gravity.BOTTOM))
        celular.id = idCelular
        sugerir("")
    }

    private fun agregar(t: String) = cambiar(if (campo.marcado) t else texto + t)
    private fun borrar(todo: Boolean) = cambiar(if (todo || campo.marcado) "" else texto.dropLast(1))
    private fun cambiar(t: String) {
        campo.marcado = false
        if (t == texto || t.length > 2000) return
        campo.text = t
        sugerir(t)
    }

    private fun dictar() {
        campo.visibility = GONE
        teclado.visibility = INVISIBLE
        dictado.visibility = VISIBLE
        dictado.setText(if (campo.marcado) "" else texto)
        dictado.setSelection(dictado.text.length)
        dictado.requestFocus()
        dictado.postDelayed({ delTv.showSoftInput(dictado, 0) }, 100)
    }

    private fun dejarDeDictar() {
        delTv.hideSoftInputFromWindow(windowToken, 0)
        teclado.visibility = VISIBLE
        teclado.enfocar()
        dictado.visibility = GONE
        campo.visibility = VISIBLE
    }

    override fun atras(): Boolean {
        if (dictado.visibility == VISIBLE) dejarDeDictar()
        else if (lista.hasFocus()) teclado.enfocar()
        else return false
        return true
    }

    /** Un teclado físico también escribe. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (dictado.visibility != VISIBLE && e.action == KeyEvent.ACTION_DOWN && !KeyEvent.isGamepadButton(e.keyCode)) {
            val c = e.unicodeChar
            if (e.keyCode == KeyEvent.KEYCODE_DEL) return true.also { borrar(false) }
            if (c > 31 && e.keyCode != KeyEvent.KEYCODE_DPAD_CENTER) return true.also { agregar(String(Character.toChars(c))) }
        }
        return super.dispatchKeyEvent(e)
    }

    private fun ir(t: String) {
        if (t.isNotBlank()) act.abrir(Direcciones.resolver(t, act.buscador))
    }

    private fun sugerir(t: String) {
        val n = ++pedido
        val propias = Sugerencias.propias(t)
        // Sin red se ve lo guardado; con red, la lista cambia una sola vez.
        if (!Sugerencias.merece(t)) return mostrar(propias)
        val buscador = act.buscador
        val agente = Pagina.agente(act)
        postDelayed({
            if (n != pedido) return@postDelayed
            fondo.execute {
                val r = Sugerencias.web(buscador, agente, t)
                post { if (n == pedido) mostrar(Sugerencias.juntar(r, propias)) }
            }
        }, 250)
    }

    private fun mostrar(o: List<Opcion>) {
        val foco = (0 until lista.childCount).firstOrNull { lista.getChildAt(it).hasFocus() }
        if (foco != null) teclado.enfocar()
        lista.removeAllViews()
        lista.visibility = if (o.isEmpty()) GONE else VISIBLE
        for (x in o.take(Sugerencias.MAXIMO)) {
            val im = act.icono(x.icono, 20)
            val tx = act.texto(x.texto, 16)
            val pi = act.texto(x.pista, 13, C.tenue)
            lista.addView(LinearLayout(act).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), 0, dp(16), 0)
                background = conFoco(act, Color.TRANSPARENT, 14, true)
                isFocusable = true
                contentDescription = x.texto
                id = View.generateViewId()
                addView(im)
                addView(tx, lp(0, WRAP, 1f).apply { marginStart = dp(14); marginEnd = dp(14) })
                addView(pi)
                setOnFocusChangeListener { _, f ->
                    im.setColorFilter(if (f) Color.BLACK else C.texto)
                    tx.setTextColor(if (f) Color.BLACK else C.texto)
                    pi.setTextColor(if (f) Color.DKGRAY else C.tenue)
                }
                setOnClickListener { act.abrir(x.destino) }
            }, lp(MATCH, dp(46)))
        }
        // Desde las letras se sube a la primera, que es la que mejor responde a lo escrito.
        val primera = lista.getChildAt(0)
        for (k in teclado.arriba) k.nextFocusUpId = primera?.id ?: idCelular
        if (foco != null) lista.getChildAt(minOf(foco, lista.childCount - 1))?.requestFocus()
    }

    override fun enfocar() {
        teclado.enfocar()
    }

    override fun onDetachedFromWindow() {
        pedido++
        if (dictado.visibility == VISIBLE) delTv.hideSoftInputFromWindow(windowToken, 0)
        super.onDetachedFromWindow()
    }
}

class Pestanas(act: NavegadorActivity) : Pantalla(act) {
    private val tarjetas = ArrayList<View>()

    init {
        background = Paisaje()
        addView(titulo("Pestañas"), en(WRAP, WRAP, x = dp(48), y = dp(30)))
        val vistas = Datos.pestanas.map { t ->
            val (caja, im) = act.tarjeta(dp(264), dp(149), 18, C.boton)
            Datos.verVista(t.url) { im.poner(it) }
            val abierta = act.estaViva(t)
            if (!abierta) im.alpha = 0.55f
            caja.contentDescription = t.titulo
            caja.setOnClickListener { act.irA(t) }
            caja.setOnLongClickListener { act.preguntar(t.titulo, "Cerrar pestaña") { act.cerrar(t); act.verPestanas() }; true }
            tarjetas += caja
            pieza(caja, t.titulo, if (abierta) "Abierta ahora" else "Guardada")
        }.toMutableList()
        if (vistas.size < Datos.MAX_PESTANAS) {
            val (caja, _) = act.tarjeta(dp(264), dp(149), 18, C.boton, act.icono(R.drawable.ic_plus, 38))
            caja.contentDescription = "Nueva pestaña"
            caja.setOnClickListener { act.nuevaPestana() }
            tarjetas += caja
            vistas += pieza(caja, "Nueva pestaña", "")
        }
        vistas.forEachIndexed { i, v ->
            addView(v, en(WRAP, WRAP, x = dp(48 + (i % 3) * 300), y = dp((if (vistas.size > 3) 84 else 122) + (i / 3) * 212)))
        }
        addView(act.texto("OK la abre · Mantén OK para cerrarla", 14, C.tenue), en(WRAP, WRAP, Gravity.BOTTOM or Gravity.START, x = dp(48), y2 = dp(18)))
        clipChildren = false
    }

    private fun pieza(caja: View, t: String, s: String) = act.columna(
        caja,
        act.texto(t, 15).apply { layoutParams = lp(dp(264)).apply { topMargin = dp(12) } },
        act.texto(s, 12.5, C.tenue).apply { layoutParams = lp().apply { topMargin = dp(3) } },
    ).apply { clipChildren = false }

    override fun enfocar() {
        val i = Datos.pestanas.indexOfFirst(act::estaViva).coerceAtLeast(0)
        tarjetas[i].requestFocus()
    }
}

/** Ventana centrada sobre lo que haya detrás. */
abstract class Ventana(act: NavegadorActivity, ancho: Int) : Pantalla(act) {
    protected val caja = act.columna().apply {
        background = redondo(act, Color.parseColor("#1A1D24"), 28, C.linea)
        setPadding(dp(28), dp(22), dp(28), dp(18))
        isClickable = true
        isFocusable = false
    }

    init {
        setBackgroundColor(Color.parseColor("#AA000000"))
        addView(caja, en(dp(ancho), WRAP, Gravity.CENTER))
    }

    override fun enfocar() {
        caja.requestFocus(View.FOCUS_DOWN)
    }
}

class Pregunta(act: NavegadorActivity, t: String, si: String, accion: () -> Unit) : Ventana(act, 420) {
    init {
        caja.addView(act.texto(t, 18, tipo = C.negrita, lineas = 2))
        caja.addView(act.fila(
            act.boton(R.drawable.ic_trash, si, si) { act.volver(); accion() },
            act.boton(R.drawable.ic_x, "Cancelar", "Cancelar") { act.volver() }, hueco = 12,
        ), lp().apply { topMargin = dp(20) })
    }
}

class Codigo(act: NavegadorActivity) : Ventana(act, 640) {
    init {
        val url = act.telefono.abrir()
        caja.addView(act.texto("Escribir desde el celular", 21, tipo = C.negrita))
        if (url == null) {
            caja.addView(act.texto("Este TV no está conectado a una red de la casa.", 16, C.tenue, lineas = 2), lp().apply { topMargin = dp(16) })
        } else {
            val qr = ImageView(act).apply {
                setImageBitmap(Telefono.qr(url, dp(184)))
                background = redondo(act, Color.WHITE, 16)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = lp(dp(200), dp(200))
            }
            val pasos = act.columna()
            listOf("Conecta el celular al mismo Wi-Fi que el TV.", "Apunta la cámara al código.", "Busca y elige desde el celular. El código sirve hasta que cierres el navegador.").forEachIndexed { i, p ->
                pasos.addView(act.texto("${i + 1}.  $p", 16, lineas = 3), lp().apply { topMargin = dp(if (i == 0) 0 else 12) })
            }
            pasos.addView(act.texto(url, 12.5, C.tenue, lineas = 2), lp().apply { topMargin = dp(18) })
            caja.addView(LinearLayout(act).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(qr)
                addView(pasos, lp(0, WRAP, 1f).apply { marginStart = dp(28) })
            }, lp().apply { topMargin = dp(18) })
        }
        caja.addView(act.boton(R.drawable.ic_x, "Cerrar", "Cerrar") { act.volver() }, lp(WRAP, dp(44)).apply { topMargin = dp(18); gravity = Gravity.END })
    }
}

/** Fila de ajuste: OK pasa a la siguiente opción. */
fun NavegadorActivity.ajuste(titulo: String, pista: String, valor: () -> View, accion: () -> Unit) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(16), 0, dp(16), 0)
    background = conFoco(context, Color.TRANSPARENT, 16)
    isFocusable = true
    contentDescription = titulo
    addView(columna(texto(titulo, 15.5), texto(pista, 12.5, C.tenue).apply { layoutParams = lp().apply { topMargin = dp(3) } }), lp(0, WRAP, 1f))
    addView(valor())
    setOnClickListener {
        accion()
        if (childCount > 1) removeViewAt(1)
        addView(valor())
    }
    layoutParams = lp(MATCH, dp(54))
}

fun Context.interruptor(si: Boolean) = FrameLayout(this).apply {
    background = redondo(context, if (si) C.acento else Color.parseColor("#2BFFFFFF"), 13)
    addView(View(context).apply { background = redondo(context, Color.WHITE, 10) }, en(dp(19), dp(19), Gravity.CENTER_VERTICAL or if (si) Gravity.END else Gravity.START, x = dp(3), x2 = dp(3)))
    layoutParams = lp(dp(44), dp(25))
}

fun Context.opciones(l: List<String>, k: Int) = fila(*l.mapIndexed { i, t ->
    texto(t, 13.5, if (i == k) Color.parseColor("#111111") else C.texto).apply {
        gravity = Gravity.CENTER
        setPadding(dp(13), 0, dp(13), 0)
        background = redondo(context, if (i == k) Color.WHITE else Color.TRANSPARENT, 14)
        layoutParams = lp(WRAP, dp(28))
    }
}.toTypedArray(), hueco = 3).apply {
    background = redondo(context, Color.parseColor("#1CFFFFFF"), 17)
    setPadding(dp(3), dp(3), dp(3), dp(3))
}

class Ajustes(act: NavegadorActivity) : Ventana(act, 640) {
    private var borrar = 0

    init {
        caja.addView(act.texto("Ajustes del navegador", 21, tipo = C.negrita), lp().apply { bottomMargin = dp(8) })
        caja.addView(act.ajuste("Bloquear anuncios y rastreadores", "La lista se actualiza sola cada semana", { act.interruptor(Datos.bloquear) }) { Datos.bloquear = !Datos.bloquear; act.ajustesCambiaron() })
        caja.addView(act.ajuste("Bloquear ventanas emergentes", "Las que se abren sin que las pidas", { act.interruptor(Datos.emergentes) }) { Datos.emergentes = !Datos.emergentes })
        caja.addView(act.ajuste("Ver las páginas como", "En celular suelen ser más ligeras", { act.opciones(listOf("PC", "Celular"), if (Datos.movil) 1 else 0) }) { Datos.movil = !Datos.movil; act.ajustesCambiaron() })
        caja.addView(act.ajuste("Tamaño del texto", "Para leer desde el sofá", { act.opciones(listOf("Normal", "Grande", "Muy grande"), Datos.letra) }) { Datos.letra = (Datos.letra + 1) % 3; act.ajustesCambiaron() })
        caja.addView(act.ajuste("Buscador", "Recibe lo que escribes, para sugerir", { act.texto(act.buscador.nombre, 14) }) { Datos.buscador = (Datos.buscador + 1) % Direcciones.BUSCADORES.size })
        caja.addView(act.ajuste("Borrar historial y sesiones", "Cierra tus cuentas en las páginas", { act.texto(listOf("", "Pulsa OK otra vez", "Borrado")[borrar], 14, C.tenue) }) {
            if (borrar == 1) act.borrarDatos()
            borrar = if (borrar == 1) 2 else 1
        })
        caja.addView(act.texto("Versión ${BuildConfig.VERSION_NAME} · Listas de The EasyList authors (easylist.to), CC BY-SA 3.0 · Iconos Tabler, MIT", 11.5, C.tenue, lineas = 2), lp().apply { topMargin = dp(12) })
    }
}

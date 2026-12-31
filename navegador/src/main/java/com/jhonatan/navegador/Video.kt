package com.jhonatan.navegador

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import org.json.JSONObject
import java.util.Locale

/** Video a pantalla completa con los controles del mando. */
class Video(private val act: NavegadorActivity) : FrameLayout(act) {
    private var salir: WebChromeClient.CustomViewCallback? = null
    private var vista: View? = null
    private val titulo = act.texto("", 21, tipo = C.negrita)
    private val icono = act.icono(R.drawable.ic_player_pause, 24)
    private val pos = act.texto("0:00", 14)
    private val dur = act.texto("", 14)
    private val hecho = View(act).apply { setBackgroundColor(C.acento); pivotX = 0f; scaleX = 0f }
    private val riel = FrameLayout(act).apply {
        background = redondo(act, Color.parseColor("#45FFFFFF"), 3)
        addView(hecho, FrameLayout.LayoutParams(MATCH, MATCH))
        recortar(3)
    }
    private val avance = LinearLayout(act).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(icono)
        addView(pos, lp().apply { marginStart = dp(14); marginEnd = dp(14) })
        addView(riel, lp(0, dp(6), 1f))
        addView(dur, lp().apply { marginStart = dp(14) })
        layoutParams = lp(MATCH).apply { topMargin = dp(14) }
    }
    private val fila = act.fila().apply {
        layoutParams = lp(MATCH).apply { topMargin = dp(18) }
        visibility = GONE
    }
    private val control = act.columna(titulo, avance, fila).apply {
        gravity = Gravity.BOTTOM
        setPadding(dp(48), 0, dp(48), dp(30))
        background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(Color.parseColor("#DD000000"), Color.TRANSPARENT))
    }
    private var estado: EstadoVideo? = null
    private val esconder = Runnable {
        cerrarMenu()
        if (estado?.pausa != true) control.visibility = GONE
    }

    // El menú del video. Lo que ofrece cada sitio llega de la página.
    private var ofrece: JSONObject? = null
    private var lista: LinearLayout? = null
    private var pedido = false
    val menuAbierto get() = fila.visibility == VISIBLE

    private var anuncio: JSONObject? = null
    private val enAnuncio get() = anuncio?.optBoolean("hay") == true
    private val omitir = act.fila(act.icono(R.drawable.ic_player_track_next, 22, OSCURO), act.texto("Omitir anuncio", 17, OSCURO, C.negrita), hueco = 10).apply {
        background = redondo(act, Color.WHITE, 26)
        setPadding(dp(24), 0, dp(24), 0)
        contentDescription = "Omitir anuncio"
        visibility = GONE
    }

    val abierto get() = vista != null

    init {
        setBackgroundColor(Color.BLACK)
        visibility = GONE
        addView(control, en(MATCH, dp(250), Gravity.BOTTOM))
        addView(omitir, en(WRAP, dp(52), Gravity.BOTTOM or Gravity.END, x2 = dp(48), y2 = dp(76)))
    }

    fun abrir(v: View, c: WebChromeClient.CustomViewCallback, t: String) {
        if (vista != null) {
            c.onCustomViewHidden()
            return
        }
        vista = v
        salir = c
        titulo.text = t
        titulo.tag = null
        (v.parent as? ViewGroup)?.removeView(v)
        addView(v, 0, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
        visibility = VISIBLE
        mostrar()
    }

    /**
     * Lo pide el mando. Primero se avisa al WebView y después se quita la vista: al revés, él cree que
     * salió de la pantalla, deja de dibujar y se queda la imagen anterior.
     */
    fun cerrar() {
        val c = salir ?: return
        salir = null
        c.onCustomViewHidden()
        cerrado()
    }

    /** Lo pide la página, o ya se le avisó. */
    fun cerrado() {
        val v = vista ?: return
        cerrarMenu()
        anuncio = null
        omitir.visibility = GONE
        vista = null
        salir = null
        removeView(v)
        visibility = GONE
        removeCallbacks(esconder)
        act.pagina?.web?.run { requestLayout(); invalidate() }
    }

    /** El sonido sigue y la imagen no: se vuelve a montar la vista y, si no basta, se sale del video. */
    fun reanimar(vez: Int) {
        val v = vista ?: return
        if (vez < 5) {
            v.visibility = INVISIBLE
            post { v.visibility = VISIBLE; v.invalidate() }
        } else {
            act.aviso("El TV no tiene memoria para este video a pantalla completa. Prueba bajar la calidad.")
            cerrar()
            act.puntero.visibility = VISIBLE
        }
    }

    fun mostrar() {
        control.visibility = if (estado == null) GONE else VISIBLE
        removeCallbacks(esconder)
        postDelayed(esconder, if (menuAbierto) 9000 else 3500)
    }

    // --- Menú ---

    /** Durante un anuncio no hay menú: manda YouTube. */
    fun abrirMenu() {
        if (estado == null || enAnuncio) return mostrar()
        pedido = true
        act.pagina?.orden(JSONObject().put("t", "opciones"))
    }

    fun opciones(o: JSONObject) {
        ofrece = o
        if (!abierto || (!pedido && !menuAbierto)) return
        val foco = if (menuAbierto) fila.focusedChild?.tag else null
        val nuevo = !menuAbierto
        pedido = false
        fila.removeAllViews()
        fun poner(k: String, icono: Int, t: String, valor: String, accion: () -> Unit) =
            fila.addView(pildora(icono, t, valor, accion).apply { tag = k }, lp(WRAP, dp(46)).apply { if (fila.childCount > 0) marginStart = dp(10) })
        val cal = o.optJSONArray("cal")
        if (cal != null && cal.length() > 0) poner("cal", R.drawable.ic_badge_hd, "Calidad", o.optString("ahora")) {
            abrirLista("cal", "Calidad · si va lento, baja una", List(cal.length()) { cal.getJSONObject(it).let { c -> c.getString("t") to c.getString("v") } }, o.optString("elegida"))
        }
        if (o.has("sub")) poner("sub", R.drawable.ic_badge_cc, "Subtítulos", if (o.optBoolean("sub")) "Sí" else "No") { elegir("sub", !o.optBoolean("sub")) }
        val vel = o.optDouble("vel", 1.0)
        poner("vel", R.drawable.ic_gauge, "Velocidad", nombre(vel)) { abrirLista("vel", "Velocidad", VELOCIDADES.map { nombre(it) to it }, vel) }
        if (o.optBoolean("sig")) poner("sig", R.drawable.ic_player_track_next, "Siguiente", "") {
            elegir("sig", true)
            cerrarMenu()
        }
        poner("fin", R.drawable.ic_minimize, "Salir", "") { act.salirDelVideo() }
        fila.visibility = VISIBLE
        if (lista == null) ((0 until fila.childCount).map(fila::getChildAt).firstOrNull { it.tag == foco } ?: fila.getChildAt(0)).requestFocus()
        if (nuevo) mostrar()
    }

    private fun nombre(v: Double) = if (v == 1.0) "Normal" else (if (v % 1 == 0.0) "${v.toInt()}" else "$v".replace('.', ',')) + "×"

    private fun elegir(k: String, v: Any) {
        act.pagina?.orden(JSONObject().put("t", "poner").put("k", k).put("v", v))
        mostrar()
    }

    private fun pildora(icono: Int, t: String, valor: String, accion: () -> Unit): View {
        val i = act.icono(icono, 20)
        val a = act.texto(t, 15, tipo = C.negrita)
        val b = act.texto(valor, 15, C.tenue).apply { if (valor.isEmpty()) visibility = GONE }
        return act.fila(i, a, b, hueco = 9).apply {
            background = conFoco(act, C.boton, 23, true)
            setPadding(dp(18), 0, dp(18), 0)
            isFocusable = true
            isFocusableInTouchMode = true
            contentDescription = "$t $valor".trim()
            setOnClickListener { accion() }
            setOnFocusChangeListener { _, f ->
                i.setColorFilter(if (f) OSCURO else C.texto)
                a.setTextColor(if (f) OSCURO else C.texto)
                b.setTextColor(if (f) Color.parseColor("#4A5060") else C.tenue)
            }
        }
    }

    private fun abrirLista(k: String, rotulo: String, l: List<Pair<String, Any>>, puesta: Any) {
        val desde = fila.focusedChild ?: return
        val c = act.columna(act.texto(rotulo, 13, C.tenue).apply { setPadding(dp(14), dp(6), dp(14), dp(8)) }).apply {
            background = redondo(act, C.caja, 22, C.linea)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        for ((t, v) in l) {
            val i = act.icono(R.drawable.ic_check, 18).apply { if (v != puesta) visibility = INVISIBLE }
            val x = act.texto(t, 15.5, tipo = C.negrita)
            c.addView(act.fila(i, x, hueco = 10).apply {
                background = conFoco(act, Color.TRANSPARENT, 12, true)
                setPadding(dp(14), 0, dp(14), 0)
                isFocusable = true
                isFocusableInTouchMode = true
                contentDescription = t
                tag = v
                setOnFocusChangeListener { _, f -> (if (f) OSCURO else C.texto).let { i.setColorFilter(it); x.setTextColor(it) } }
                setOnClickListener {
                    cerrarLista()
                    elegir(k, v)
                }
            }, lp(MATCH, dp(42)))
        }
        lista = c
        addView(c, en(dp(320), WRAP, Gravity.BOTTOM or Gravity.START, x = dp(48) + desde.left, y2 = dp(88)))
        (c.findViewWithTag<View>(puesta) ?: c.getChildAt(1)).requestFocus()
        volverA = desde.tag
        mostrar()
    }

    private var volverA: Any? = null
    private fun cerrarLista() {
        val c = lista ?: return
        lista = null
        fila.findViewWithTag<View>(volverA)?.requestFocus()
        removeView(c)
    }

    private fun cerrarMenu() {
        pedido = false
        if (!menuAbierto) return
        cerrarLista()
        fila.visibility = GONE
        fila.removeAllViews()
        vista?.requestFocus()
    }

    fun teclaMenu(k: Int, repite: Int) {
        mostrar()
        val c = lista ?: fila
        val i = c.indexOfChild(c.focusedChild)
        val primero = if (lista != null) 1 else 0 // La lista empieza con su rótulo.
        val paso = when (k) {
            if (lista != null) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_LEFT -> -1
            if (lista != null) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_RIGHT -> 1
            else -> 0
        }
        when {
            paso != 0 -> c.getChildAt((i + paso).coerceIn(primero, c.childCount - 1)).requestFocus()
            repite > 0 -> Unit
            k == KeyEvent.KEYCODE_DPAD_CENTER -> c.focusedChild?.performClick()
            k == KeyEvent.KEYCODE_DPAD_UP -> cerrarMenu()
        }
    }

    /** Atrás cierra primero la lista y después el menú. */
    fun atras(): Boolean {
        if (!menuAbierto) return false
        if (lista != null) cerrarLista() else cerrarMenu()
        mostrar()
        return true
    }

    // --- Anuncios de YouTube ---

    fun anuncio(o: JSONObject) {
        if (!abierto) return
        anuncio = o
        omitir.visibility = if (o.has("x")) VISIBLE else GONE
        if (enAnuncio) cerrarMenu()
        actualizar(estado)
    }

    /** Pulsa el botón de la propia página, donde ella lo tiene. */
    fun omitir(): Boolean {
        val v = vista ?: return false
        if (omitir.visibility != VISIBLE) return false
        val x = anuncio!!.optDouble("x").toFloat() * v.width
        val y = anuncio!!.optDouble("y").toFloat() * v.height
        omitir.visibility = GONE
        val t = SystemClock.uptimeMillis()
        fun tocar(accion: Int) = MotionEvent.obtain(t, SystemClock.uptimeMillis(), accion, x, y, 0).run {
            source = InputDevice.SOURCE_TOUCHSCREEN
            v.dispatchTouchEvent(this)
            recycle()
        }
        tocar(MotionEvent.ACTION_DOWN)
        postDelayed({ if (vista === v) tocar(MotionEvent.ACTION_UP) }, 60)
        postDelayed({ if (vista === v && enAnuncio) act.pagina?.orden(JSONObject().put("t", "poner").put("k", "omitir")) }, 900)
        return true
    }

    fun actualizar(e: EstadoVideo?) {
        val cambio = estado?.pausa != e?.pausa
        estado = e
        act.encendida(e != null && !e.pausa)
        if (!abierto || e == null) return
        icono.setImageResource(if (e.pausa) R.drawable.ic_player_play else R.drawable.ic_player_pause)
        (icono as ImageView).contentDescription = if (e.pausa) "En pausa" else "Reproduciendo"
        if (titulo.tag == null) titulo.tag = titulo.text
        titulo.text = if (enAnuncio) "Anuncio · tu video sigue después" else titulo.tag as CharSequence
        pos.text = reloj(e.pos)
        dur.text = if (e.dur > 0) reloj(e.dur) else "En vivo"
        riel.visibility = if (e.dur > 0) VISIBLE else INVISIBLE
        hecho.scaleX = if (e.dur > 0) (e.pos / e.dur).toFloat().coerceIn(0f, 1f) else 0f
        if (cambio) mostrar()
    }

    fun alternar() {
        act.pagina?.orden(JSONObject().put("t", "alternar"))
        mostrar()
    }

    fun saltar(s: Int) {
        act.pagina?.orden(JSONObject().put("t", "saltar").put("s", s))
        mostrar()
    }

    private companion object {
        val OSCURO = Color.parseColor("#0F1115")
        val VELOCIDADES = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0)
    }

    private fun reloj(s: Double): String {
        val t = s.toInt()
        return if (t >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) else String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60)
    }
}

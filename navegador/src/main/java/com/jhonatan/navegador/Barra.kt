package com.jhonatan.navegador

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Barra que aparece sobre la página. Se esconde sola. */
class Barra(private val act: NavegadorActivity) : FrameLayout(act) {
    private val atras = act.boton(R.drawable.ic_arrow_left, null, "Atrás", true) { act.atrasEnPagina(); act.ocultarBarra() }
    private val recargar = act.boton(R.drawable.ic_refresh, null, "Recargar", true) { act.pagina?.web?.reload(); act.ocultarBarra() }
    private val estrella = act.boton(R.drawable.ic_star, null, "Guardar en favoritos", true) { act.pagina?.let { Datos.cambiarFavorito(it.url, it.titulo) }; actualizar() }
    private val escudo = act.boton(R.drawable.ic_shield_check, "0", "Anuncios bloqueados", true) { verEscudo() }
    private val completa = act.boton(R.drawable.ic_maximize, null, "Video a pantalla completa", true) { act.pantallaCompleta() }
    private val pestanas = act.boton(R.drawable.ic_copy, "1", "Pestañas", true) { act.verPestanas() }
    private val direccion: TextView = act.texto("", 15.5)
    private val campo = LinearLayout(act).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = conFoco(act, C.velo, 14)
        setPadding(dp(16), 0, dp(16), 0)
        isFocusable = true
        contentDescription = "Buscar o escribir otra dirección"
        addView(act.icono(R.drawable.ic_lock, 17, C.tenue))
        addView(direccion, lp(0, WRAP, 1f).apply { marginStart = dp(10) })
        setOnClickListener { act.escribir(act.pagina?.url.orEmpty()) }
    }
    private val fila = LinearLayout(act)
    private val rotulo = act.texto("", 13.5).apply {
        background = redondo(act, Color.parseColor("#1A1D24"), 11)
        setPadding(dp(13), dp(9), dp(13), dp(9))
    }
    private var panel: View? = null
    private val esconder = Runnable { act.ocultarBarra() }

    init {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#AA000000"), Color.TRANSPARENT, Color.TRANSPARENT))
        fila.gravity = Gravity.CENTER_VERTICAL
        fila.background = redondo(act, C.caja, 24, C.linea)
        fila.setPadding(dp(12), 0, dp(12), 0)
        val inicio = act.boton(R.drawable.ic_home, null, "Inicio del navegador", true) { act.verInicio() }
        val ajustes = act.boton(R.drawable.ic_settings, null, "Ajustes", true) { act.verAjustes() }
        for (v in listOf(inicio, atras, recargar, campo, estrella, escudo, completa, pestanas, ajustes)) {
            fila.addView(v, (if (v === campo) lp(0, dp(44), 1f) else lp(WRAP, dp(44))).apply { if (v !== inicio) marginStart = dp(9) })
            val antes = v.onFocusChangeListener
            v.setOnFocusChangeListener { x, f ->
                antes?.onFocusChange(x, f)
                if (f) rotular(x)
            }
        }
        addView(fila, en(MATCH, dp(68), x = dp(28), y = dp(20), x2 = dp(28)))
        addView(rotulo, en(WRAP, WRAP, y = dp(98)))
    }

    private fun rotular(v: View) {
        cerrarPanel()
        rotulo.text = v.contentDescription
        rotulo.measure(0, 0)
        rotulo.post {
            val centro = fila.left + v.left + v.width / 2f
            rotulo.translationX = (centro - rotulo.measuredWidth / 2f).coerceIn(dp(28).toFloat(), (width - dp(28) - rotulo.measuredWidth).coerceAtLeast(dp(28)).toFloat())
        }
        rotulo.visibility = VISIBLE
    }

    fun mostrar() {
        actualizar()
        campo.requestFocus()
        tocar()
    }

    /** Cada tecla aplaza el cierre. */
    fun tocar() {
        removeCallbacks(esconder)
        postDelayed(esconder, if (panel == null) 7000 else 20_000)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(esconder)
        cerrarPanel()
        super.onDetachedFromWindow()
    }

    fun actualizar() {
        val p = act.pagina ?: return
        direccion.text = Direcciones.corta(p.url)
        (campo.getChildAt(0) as ImageView).setImageResource(if (p.url.startsWith("https:")) R.drawable.ic_lock else R.drawable.ic_world)
        atras.alpha = if (p.web.canGoBack()) 1f else 0.4f
        val fav = Datos.esFavorito(p.url)
        (estrella.getChildAt(0) as ImageView).setImageResource(if (fav) R.drawable.ic_star_off else R.drawable.ic_star)
        estrella.contentDescription = if (fav) "Quitar de favoritos" else "Guardar en favoritos"
        if (estrella.isFocused) rotulo.text = estrella.contentDescription
        val activo = Datos.bloqueaEn(p.sitio)
        (escudo.getChildAt(0) as ImageView).apply {
            setImageResource(if (activo) R.drawable.ic_shield_check else R.drawable.ic_shield_off)
            setColorFilter(if (activo) C.verde else C.tenue)
        }
        (escudo.getChildAt(1) as TextView).text = "${p.bloqueados}"
        completa.visibility = if (p.video != null) VISIBLE else GONE
        (pestanas.getChildAt(1) as TextView).text = "${Datos.pestanas.size}"
    }

    val panelAbierto get() = panel != null

    fun cerrarPanel() {
        panel?.let {
            panel = null
            removeView(it)
        }
    }

    fun cerrarEscudo() {
        cerrarPanel()
        escudo.requestFocus()
    }

    private fun verEscudo() {
        val p = act.pagina ?: return
        rotulo.visibility = GONE
        val a = p.anuncios.get()
        val r = p.rastreadores.get()
        val e = p.emergentes
        fun n(x: Int, uno: String, varios: String) = if (x == 1) "1 $uno" else "$x $varios"
        val c = act.columna(
            act.fila(
                act.icono(R.drawable.ic_shield_check, 38, C.verde),
                act.columna(act.texto(n(p.bloqueados, "bloqueado", "bloqueados"), 26, tipo = C.negrita), act.texto("en esta página", 13, C.tenue)), hueco = 14,
            ),
            act.texto("${n(a, "anuncio", "anuncios")} · ${n(r, "rastreador", "rastreadores")} · ${n(e, "ventana", "ventanas")}", 14, C.tenue).apply {
                layoutParams = lp().apply { topMargin = dp(14); bottomMargin = dp(10) }
            },
        ).apply {
            background = redondo(act, Color.parseColor("#1A1D24"), 24, C.linea)
            setPadding(dp(24), dp(18), dp(24), dp(14))
        }
        val fila = if (!Datos.bloquear) {
            act.ajuste("El bloqueo está apagado", "Se enciende en Ajustes", { View(act) }) { act.verAjustes() }
        } else {
            act.ajuste("Bloquear en este sitio", "Apágalo si algo no carga", { act.interruptor(Datos.bloqueaEn(p.sitio)) }) {
                Datos.ponerBloqueo(p.sitio, !Datos.bloqueaEn(p.sitio))
                p.web.reload()
            }
        }
        c.addView(fila)
        addView(c, en(dp(372), WRAP, Gravity.TOP or Gravity.END, y = dp(100), x2 = dp(82)))
        panel = c
        fila.requestFocus()
        tocar()
    }

    override fun focusSearch(f: View?, d: Int): View? {
        // Con el panel abierto el foco no sale de él, salvo hacia arriba.
        val r = super.focusSearch(f, d)
        return if (panel != null && d != View.FOCUS_UP) f else r
    }
}

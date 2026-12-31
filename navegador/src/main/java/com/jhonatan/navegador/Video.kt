package com.jhonatan.navegador

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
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
    private val control = act.columna(titulo, LinearLayout(act).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(icono)
        addView(pos, lp().apply { marginStart = dp(14); marginEnd = dp(14) })
        addView(riel, lp(0, dp(6), 1f))
        addView(dur, lp().apply { marginStart = dp(14) })
        layoutParams = lp(MATCH).apply { topMargin = dp(14) }
    }).apply {
        gravity = Gravity.BOTTOM
        setPadding(dp(48), 0, dp(48), dp(34))
        background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(Color.parseColor("#DD000000"), Color.TRANSPARENT))
    }
    private var estado: EstadoVideo? = null
    private val esconder = Runnable { if (estado?.pausa != true) control.visibility = GONE }

    val abierto get() = vista != null

    init {
        setBackgroundColor(Color.BLACK)
        visibility = GONE
        addView(control, en(MATCH, dp(180), Gravity.BOTTOM))
    }

    fun abrir(v: View, c: WebChromeClient.CustomViewCallback, t: String) {
        if (vista != null) {
            c.onCustomViewHidden()
            return
        }
        vista = v
        salir = c
        titulo.text = t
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
        postDelayed(esconder, 3500)
    }

    fun actualizar(e: EstadoVideo?) {
        val cambio = estado?.pausa != e?.pausa
        estado = e
        act.encendida(e != null && !e.pausa)
        if (!abierto || e == null) return
        icono.setImageResource(if (e.pausa) R.drawable.ic_player_play else R.drawable.ic_player_pause)
        (icono as ImageView).contentDescription = if (e.pausa) "En pausa" else "Reproduciendo"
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

    private fun reloj(s: Double): String {
        val t = s.toInt()
        return if (t >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60) else String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60)
    }
}

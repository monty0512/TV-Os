package com.jhonatan.navegador

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Teclado propio: a diferencia del que trae el TV, deja pasar con las flechas a las sugerencias. */
@SuppressLint("ViewConstructor")
class Teclado(private val act: NavegadorActivity, private val poner: (String) -> Unit, private val borrar: (todo: Boolean) -> Unit, dictar: () -> Unit, ir: () -> Unit) : LinearLayout(act) {
    private val letras = ArrayList<TextView>()
    private var mayus = false
    private lateinit var iconoMayus: ImageView
    val arriba = ArrayList<View>()
    private val inicial: View

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setBackgroundColor(Color.parseColor("#F514161B"))
        setPadding(0, dp(4), 0, 0)
        isFocusable = false
        fila().run { "1234567890".forEach { arriba += letra(this, it) } }
        val q = fila().let { f -> "qwertyuiop".map { letra(f, it) } }
        inicial = q[0]
        fila().run { "asdfghjklñ".forEach { letra(this, it) } }
        fila().run {
            iconoMayus = dibujo(this, R.drawable.ic_arrow_big_up, "Mayúsculas", 1.45f) { cambiarMayus(!mayus) }
            "zxcvbnm".forEach { letra(this, it) }
            dibujo(this, R.drawable.ic_backspace, "Borrar", 1.45f) { }.let { im ->
                // Un toque borra una letra; mantener OK sigue borrando.
                (im.parent as View).setOnKeyListener { _, k, e ->
                    if (k != KeyEvent.KEYCODE_DPAD_CENTER && k != KeyEvent.KEYCODE_ENTER) return@setOnKeyListener false
                    if (e.action == KeyEvent.ACTION_DOWN) borrar(e.repeatCount > 25)
                    true
                }
            }
        }
        fila().run {
            tecla(this, ".com", ".com", 1.45f) { escribir(".com") }
            tecla(this, "/", "/", 1f) { escribir("/") }
            tecla(this, ".", ".", 1f) { escribir(".") }
            tecla(this, "espacio", "espacio", 4.2f) { escribir(" ") }
            addView(act.boton(R.drawable.ic_microphone, "Dictar", "Dictar", true) { dictar() }.apply {
                background = conFoco(act, TECLA, 9, true)
                setPadding(0, 0, 0, 0)
            }, lp(0, dp(33), 1.7f).apply { marginEnd = dp(6) })
            tecla(this, "Ir", "Ir", 1.7f, C.acento) { ir() }
        }
    }

    fun enfocar() {
        inicial.requestFocus()
    }

    private fun fila() = LinearLayout(act).also { addView(it, lp(dp(766), dp(33)).apply { topMargin = dp(6); marginStart = dp(6) }) }

    private fun escribir(t: String) {
        poner(t)
        if (mayus) cambiarMayus(false)
    }

    private fun cambiarMayus(si: Boolean) {
        mayus = si
        iconoMayus.alpha = if (si) 1f else 0.75f
        for (l in letras) l.text = l.text.toString().let { if (si) it.uppercase() else it.lowercase() }
    }

    private fun letra(f: LinearLayout, c: Char): View {
        val t = tecla(f, "$c", "$c", 1f) { escribir(if (mayus) "$c".uppercase() else "$c") }
        letras += t
        val tilde = "áéíóú"["aeiou".indexOf(c).takeIf { it >= 0 } ?: return t]
        t.setOnLongClickListener { escribir(if (mayus) "$tilde".uppercase() else "$tilde"); true }
        return t
    }

    private fun tecla(f: LinearLayout, t: String, descripcion: String, peso: Float, color: Int = TECLA, accion: () -> Unit) = act.texto(t, 15).apply {
        gravity = Gravity.CENTER
        background = conFoco(act, color, 9, true)
        val normal = if (color == TECLA) C.texto else Color.parseColor("#0B1020")
        setTextColor(normal)
        isFocusable = true
        contentDescription = descripcion
        setOnFocusChangeListener { _, si -> setTextColor(if (si) Color.BLACK else normal) }
        setOnClickListener { accion() }
        f.addView(this, lp(0, MATCH, peso).apply { marginEnd = dp(6) })
    }

    private fun dibujo(f: LinearLayout, icono: Int, descripcion: String, peso: Float, accion: () -> Unit): ImageView {
        val im = act.icono(icono, 19) as ImageView
        f.addView(LinearLayout(act).apply {
            gravity = Gravity.CENTER
            background = conFoco(act, TECLA, 9, true)
            isFocusable = true
            contentDescription = descripcion
            addView(im)
            setOnFocusChangeListener { _, si -> im.setColorFilter(if (si) Color.BLACK else C.texto) }
            setOnClickListener { accion() }
        }, lp(0, MATCH, peso).apply { marginEnd = dp(6) })
        return im
    }

    private companion object {
        val TECLA = Color.parseColor("#33363F")
    }
}

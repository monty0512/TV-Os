package com.jhonatan.navegador

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Colores y piezas del estilo de TV-Os. */
object C {
    val fondo = Color.parseColor("#0F1115")
    val caja = Color.parseColor("#F71A1D24")
    val boton = Color.parseColor("#2B2E36")
    val velo = Color.parseColor("#14FFFFFF")
    val linea = Color.parseColor("#1FFFFFFF")
    val texto = Color.parseColor("#E8EAF0")
    val tenue = Color.parseColor("#AAB0BE")
    val acento = Color.parseColor("#5B8CFF")
    val verde = Color.parseColor("#30D158")
    val negrita: Typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
    val media: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

fun Context.dp(v: Number) = (v.toFloat() * resources.displayMetrics.density + 0.5f).toInt()
fun View.dp(v: Number) = context.dp(v)

fun redondo(c: Context, color: Int, radio: Number, borde: Int = 0, ancho: Number = 1) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = c.dp(radio).toFloat()
    if (borde != 0) setStroke(c.dp(ancho), borde)
}

/** Fondo que cambia con el foco: borde blanco, o relleno blanco si [lleno]. */
fun conFoco(c: Context, color: Int, radio: Number, lleno: Boolean = false) = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_focused), if (lleno) redondo(c, Color.WHITE, radio) else redondo(c, color, radio, Color.WHITE, 3))
    addState(intArrayOf(), redondo(c, color, radio))
}

fun Context.texto(t: CharSequence, sp: Number, color: Int = C.texto, tipo: Typeface = C.media, lineas: Int = 1) = TextView(this).apply {
    text = t
    textSize = sp.toFloat()
    setTextColor(color)
    typeface = tipo
    includeFontPadding = false
    if (lineas > 0) {
        maxLines = lineas
        ellipsize = android.text.TextUtils.TruncateAt.END
    }
}

fun Context.icono(res: Int, tam: Number, color: Int = C.texto) = ImageView(this).apply {
    setImageResource(res)
    setColorFilter(color)
    layoutParams = LinearLayout.LayoutParams(dp(tam), dp(tam))
}

fun Context.fila(vararg v: View, hueco: Number = 0) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    v.forEachIndexed { i, x -> addView(x, (x.layoutParams as? LinearLayout.LayoutParams ?: lp()).apply { if (i > 0) marginStart = dp(hueco) }) }
}

fun Context.columna(vararg v: View) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    v.forEach { addView(it) }
}

const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
fun lp(w: Int = WRAP, h: Int = WRAP, peso: Float = 0f) = LinearLayout.LayoutParams(w, h, peso)
fun en(w: Int, h: Int, g: Int = Gravity.TOP or Gravity.START, x: Int = 0, y: Int = 0, x2: Int = 0, y2: Int = 0) =
    FrameLayout.LayoutParams(w, h, g).apply { setMargins(x, y, x2, y2) }

/** Botón con icono y texto opcional. */
fun Context.boton(icono: Int, texto: String?, descripcion: String, lleno: Boolean = false, accion: () -> Unit) = LinearLayout(this).apply {
    gravity = Gravity.CENTER
    minimumWidth = dp(44)
    setPadding(dp(if (texto == null) 11 else 14), 0, dp(if (texto == null) 11 else 14), 0)
    background = conFoco(context, C.boton, 14, lleno)
    isFocusable = true
    contentDescription = descripcion
    val im = icono(icono, 21)
    addView(im)
    val tx = texto(texto.orEmpty(), 15).apply { visibility = if (texto == null) View.GONE else View.VISIBLE }
    addView(tx, lp().apply { marginStart = dp(7) })
    setOnFocusChangeListener { _, f ->
        val color = if (f && lleno) Color.parseColor("#111111") else C.texto
        im.setColorFilter(color)
        tx.setTextColor(color)
    }
    setOnClickListener { accion() }
    layoutParams = lp(WRAP, dp(44))
}

fun View.recortar(radio: Number) {
    val r = dp(radio).toFloat()
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
    }
    clipToOutline = true
}

/** Crece un poco al recibir el foco. */
fun View.crecer(alCambiar: ((Boolean) -> Unit)? = null) = setOnFocusChangeListener { v, f ->
    v.animate().scaleX(if (f) 1.05f else 1f).scaleY(if (f) 1.05f else 1f).setDuration(120).start()
    alCambiar?.invoke(f)
}

/** Imagen con esquinas redondas y borde blanco al enfocar. [cuadro] recibe la imagen. */
fun Context.tarjeta(ancho: Int, alto: Int, radio: Number, color: Int, dentro: View? = null): Pair<FrameLayout, ImageView> {
    val im = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    val f = FrameLayout(this).apply {
        background = redondo(context, color, radio)
        recortar(radio)
        foreground = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), redondo(context, Color.TRANSPARENT, radio, Color.WHITE, 3))
        }
        addView(im, FrameLayout.LayoutParams(MATCH, MATCH))
        if (dentro != null) addView(dentro, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        isFocusable = true
        layoutParams = lp(ancho, alto)
        crecer()
    }
    return f to im
}

fun ImageView.poner(b: Bitmap?) {
    if (b != null) setImageBitmap(b)
}

/** Montañas del boceto, dibujadas sin cargar ninguna imagen. */
class Paisaje : Drawable() {
    private val pintura = Paint(Paint.ANTI_ALIAS_FLAG)
    private val camino = Path()
    override fun draw(c: Canvas) {
        val w = bounds.width() / 960f
        val h = bounds.height() / 540f
        pintura.shader = LinearGradient(0f, 0f, 0f, 540f * h, Color.parseColor("#2A3543"), Color.parseColor("#1C232D"), Shader.TileMode.CLAMP)
        c.drawRect(bounds, pintura)
        pintura.shader = null
        fun figura(color: String, vararg p: Float) {
            camino.rewind()
            for (i in p.indices step 2) if (i == 0) camino.moveTo(p[0] * w, p[1] * h) else camino.lineTo(p[i] * w, p[i + 1] * h)
            camino.close()
            pintura.color = Color.parseColor(color)
            c.drawPath(camino, pintura)
        }
        figura("#38404A", 80f, 540f, 360f, 120f, 640f, 540f)
        figura("#303945", 360f, 120f, 640f, 540f, 420f, 540f, 390f, 330f)
        figura("#343D48", 460f, 540f, 700f, 200f, 960f, 540f)
        figura("#3B424B", 0f, 480f, 300f, 455f, 600f, 462f, 960f, 480f, 960f, 540f, 0f, 540f)
    }
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(f: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
}

package app.pip

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.widget.TextView

const val ACCENT = 0xFFFF7440.toInt()

/** Colori dell'interfaccia. Con uno sfondo cambiano: [Look.GLASS] è la scheda del pannello, che lo lascia intravedere; [Look.SCENE] scrive in chiaro sopra lo sfondo scurito. */
class Palette(ctx: Context, look: Look = Look.PLAIN) {
    enum class Look { PLAIN, GLASS, SCENE }
    private val glass = look == Look.GLASS; private val scene = look == Look.SCENE
    val dark = scene || ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private fun pick(plain: Long, glassy: Long, over: Long) = (if (scene) over else if (glass) glassy else plain).toInt()
    val card = if (dark) pick(0xFF17171A, 0xD117171A, 0) else pick(0xFFFFFFFF, 0xD1FFFFFF, 0)
    val field = if (dark) pick(0xFF26262B, 0x24FFFFFF, 0x59000000) else pick(0xFFF1F1F4, 0x14101030, 0)
    val text = if (dark) 0xFFF4F4F6.toInt() else 0xFF17171A.toInt()
    val muted = if (dark) pick(0xFFA0A0AA, 0xFFC6C6CE, 0xFFDCDCE4) else pick(0xFF65656F, 0xFF484852, 0)
    val ripple = if (dark) 0x22FFFFFF else 0x14000000
    /** L'arancio pieno non è leggibile come testo sul bianco. */
    val accentText = if (dark) pick(0xFFFF9068, 0xFFFFA682, 0xFFFFB494) else pick(0xFFB8400F, 0xFF8E2E08, 0)
    companion object {
        fun panel(c: Context) = Palette(c, if (Scene.of(c, Scene.PANEL) != null) Look.GLASS else Look.PLAIN)
        fun app(c: Context) = Palette(c, if (Scene.of(c, Scene.APP) != null) Look.SCENE else Look.PLAIN)
    }
}

/** Testo nella lingua in uso. Senza argomenti il testo resta com'è, anche se contiene un "%". */
fun Context.tr(id: Int, vararg a: Any): String = if (a.isEmpty()) getString(id) else getString(id, *a)
fun View.tr(id: Int, vararg a: Any): String = context.tr(id, *a)

fun Context.dp(v: Float) = v * resources.displayMetrics.density
fun Context.dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()

fun round(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radius }

fun tappable(ripple: Int, radius: Float, content: Drawable? = null): Drawable =
    RippleDrawable(ColorStateList.valueOf(ripple), content, round(-1, radius))

fun Context.label(s: CharSequence, size: Float, color: Int, medium: Boolean = false) = TextView(this).apply {
    text = s; textSize = size; setTextColor(color); includeFontPadding = false
    typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
}

fun View.pad(h: Int, v: Int) = setPadding(context.dp(h), context.dp(v), context.dp(h), context.dp(v))

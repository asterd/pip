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

/** [glass]: la scheda lascia intravedere lo sfondo, e i campi si staccano da qualunque colore ci sia sotto. */
class Palette(ctx: Context, glass: Boolean = false) {
    val dark = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val card = if (dark) (if (glass) 0xEB17171A else 0xFF17171A).toInt() else (if (glass) 0xEFFFFFFF else 0xFFFFFFFF).toInt()
    val field = if (glass) { if (dark) 0x1FFFFFFF else 0x12101030 } else if (dark) 0xFF26262B.toInt() else 0xFFF1F1F4.toInt()
    val text = if (dark) 0xFFF4F4F6.toInt() else 0xFF17171A.toInt()
    val muted = if (dark) 0xFFA0A0AA.toInt() else 0xFF65656F.toInt()
    val ripple = if (dark) 0x22FFFFFF else 0x14000000
    /** L'arancio pieno non è leggibile come testo sul bianco. */
    val accentText = if (dark) 0xFFFF9068.toInt() else 0xFFB8400F.toInt()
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

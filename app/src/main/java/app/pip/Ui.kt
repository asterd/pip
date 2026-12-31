package app.pip

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView

const val ACCENT = 0xFFFF7440.toInt()

/** Colori dell'interfaccia. Con uno sfondo cambiano: [Look.SCENE] scrive in chiaro direttamente sopra lo sfondo; [Look.BRIGHT] in scuro su quelli chiari; [Look.GLASS] è il vetro scuro della galleria. */
class Palette(ctx: Context, look: Look = Look.PLAIN) {
    enum class Look { PLAIN, GLASS, SCENE, BRIGHT }
    private val glass = look == Look.GLASS; private val scene = look == Look.SCENE; private val bright = look == Look.BRIGHT
    val dark = scene || glass || !bright && ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private fun pick(plain: Long, glassy: Long, over: Long) = (if (scene) over else if (glass) glassy else plain).toInt()
    val card = if (dark) pick(0xFF17171A, 0xA6101014, 0) else 0xFFFFFFFF.toInt()
    val field = if (dark) pick(0xFF26262B, 0x24FFFFFF, 0x59000000) else if (bright) 0x73FFFFFF else 0xFFF1F1F4.toInt()
    val text = if (dark) 0xFFF4F4F6.toInt() else 0xFF17171A.toInt()
    val muted = if (dark) pick(0xFFA0A0AA, 0xFFD0D0D8, 0xFFE4E4EA) else if (bright) 0xFF3E3540.toInt() else 0xFF65656F.toInt()
    val ripple = if (dark) 0x22FFFFFF else 0x14000000
    /** L'arancio pieno non è leggibile come testo sul bianco. */
    val accentText = if (dark) pick(0xFFFF9068, 0xFFFFA682, 0xFFFFB494) else if (bright) 0xFF8E2E08.toInt() else 0xFFB8400F.toInt()
    companion object {
        fun panel(c: Context) = Palette(c, Scene.of(c, Scene.PANEL).let { if (it == null) Look.PLAIN else if (it.bright) Look.BRIGHT else Look.SCENE })
        fun app(c: Context) = Palette(c, if (Scene.of(c, Scene.APP) != null) Look.SCENE else Look.PLAIN)
    }
}

/** Testo nella lingua in uso. Senza argomenti il testo resta com'è, anche se contiene un "%". */
/** Chiede un permesso. Dopo due rifiuti Android non mostra più la domanda: allora si apre la pagina dove concederlo. */
fun android.app.Activity.allow(name: String, code: Int) {
    val p = getSharedPreferences("pip", Context.MODE_PRIVATE); val key = "asked" + name.substringAfterLast('.')
    if (p.getBoolean(key, false) && !shouldShowRequestPermissionRationale(name)) {
        val i = if (name.endsWith("POST_NOTIFICATIONS")) android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName) else android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))
        try { startActivity(i); return } catch (e: RuntimeException) { android.util.Log.w("Pip", "Schermata assente", e) }
    }
    p.edit().putBoolean(key, true).apply(); requestPermissions(arrayOf(name), code)
}
fun Context.tr(id: Int, vararg a: Any): String = if (a.isEmpty()) getString(id) else getString(id, *a)
fun View.tr(id: Int, vararg a: Any): String = context.tr(id, *a)

fun Context.dp(v: Float) = v * resources.displayMetrics.density
fun Context.dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()

fun round(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radius }

fun tappable(ripple: Int, radius: Float, content: Drawable? = null): Drawable =
    Press(ripple, content, round(-1, radius))

fun Context.label(s: CharSequence, size: Float, color: Int, medium: Boolean = false) = TextView(this).apply {
    text = s; textSize = size; setTextColor(color); includeFontPadding = false
    typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
}

fun View.pad(h: Int, v: Int) = setPadding(context.dp(h), context.dp(v), context.dp(h), context.dp(v))

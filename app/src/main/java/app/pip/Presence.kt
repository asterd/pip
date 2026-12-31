package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.ImageView
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** Quanto Pip si fa notare: quando si nasconde, quando tace, e il foglietto che tiene a vista per te. */
object Presence {
    private fun prefs(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
    /** Discreto: in trasparenza, fermo e senza messaggi. */
    fun calm(c: Context) = prefs(c).getBoolean("calm", false)
    fun setCalm(c: Context, on: Boolean) = set(c) { putBoolean("calm", on) }
    /** Via dallo schermo con video e giochi a schermo intero. */
    fun ducks(c: Context) = prefs(c).getBoolean("ducks", true)
    fun setDucks(c: Context, on: Boolean) = set(c) { putBoolean("ducks", on) }
    fun until(c: Context) = prefs(c).getLong("away", 0)
    fun away(c: Context) = until(c) > System.currentTimeMillis()
    fun leave(c: Context, until: Long) = set(c) { putLong("away", until) }
    fun back(c: Context) = set(c) { remove("away") }
    fun tomorrow(): Long = LocalDate.now().plusDays(1).atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun note(c: Context) = prefs(c).getString("sticky", null).orEmpty()
    fun setNote(c: Context, s: String?) = set(c) { if (s.isNullOrBlank()) remove("sticky") else putString("sticky", s.trim().take(LONGEST)) }
    private fun set(c: Context, f: android.content.SharedPreferences.Editor.() -> Unit) { prefs(c).edit().apply(f).apply(); PipService.presenceChanged() }
    const val LONGEST = 400

    private class Words(stick: String, hide: String, val back: Set<String>) { val stick = Regex(stick); val hide = Regex(hide) }
    private val it = Words("^(?:tieni (?:a vista|in vista|sott'occhio|sullo schermo)|post-?it)\\s*:?\\s+(.+)$", "^(?:nasconditi|sparisci|vai via|lasciami in pace)(?:\\s+(?:per\\s+)?(?:(un'|una\\s|due\\s|\\d{1,2}\\s?)or[ae]|(\\d{1,3})\\s?min(?:uti)?|(mezz'?\\s?ora)|fino a (domani)))?$", setOf("torna", "torna qui", "ricompari", "fatti vedere", "riappari"))
    private val en = Words("^(?:keep (?:in sight|on screen|in view)|sticky(?: note)?|post-?it)\\s*:?\\s+(.+)$", "^(?:hide|go away|disappear|leave me alone)(?:\\s+(?:for\\s+)?(?:(an\\s|one\\s|two\\s|\\d{1,2}\\s?)hours?|(\\d{1,3})\\s?min(?:ute)?s?|(half an hour)|until (tomorrow)))?$", setOf("come back", "show yourself", "reappear"))
    private val es = Words("^(?:(?:deja|ten|manten) (?:a la vista|en pantalla)|post-?it)\\s*:?\\s+(.+)$", "^(?:escondete|ocultate|desaparece|vete|dejame en paz)(?:\\s+(?:por\\s+|durante\\s+)?(?:(una\\s|dos\\s|\\d{1,2}\\s?)horas?|(\\d{1,3})\\s?min(?:utos)?|(media hora)|hasta (manana)))?$", setOf("vuelve", "aparece", "reaparece"))

    fun read(q: String, s: String): Answer.Do? {
        val w = when (Brain.lang) { "en" -> en; "es" -> es; else -> it }
        if (s in w.back) return Answer.Do(Answer.Kind.HIDE, "0")
        w.stick.find(s)?.let { m -> return Answer.Do(Answer.Kind.STICK, q.substring(m.groups[1]!!.range.first).trim().replaceFirstChar { it.uppercase() }) }
        val m = w.hide.find(s) ?: return null; val g = m.groupValues
        val minutes = if (g[4].isNotEmpty()) -1 else if (g[3].isNotEmpty()) 30 else if (g[2].isNotEmpty()) g[2].toInt() else g[1].trim().let { h -> 60 * (h.toIntOrNull() ?: if (h == "due" || h == "two" || h == "dos") 2 else 1) }
        return if (minutes == 0) null else Answer.Do(Answer.Kind.HIDE, "$minutes")
    }
    /** Fino a quando, per una richiesta di [minutes] minuti; -1 vuol dire domattina. */
    fun until(minutes: Int) = if (minutes < 0) tomorrow() else System.currentTimeMillis() + minutes * 60_000L
    fun clock(c: Context): String = java.time.Instant.ofEpochMilli(until(c)).atZone(ZoneId.systemDefault()).let { Brain.clock(it.hour, it.minute) }
}

/** Il foglietto sopra le altre app: si trascina ovunque, un tocco lo piega o lo riapre, la crocetta lo toglie. */
@SuppressLint("ViewConstructor")
class StickyView(ctx: Context, text: String, private val drag: (Float, Float, Boolean) -> Unit, private val close: () -> Unit) : LinearLayout(ctx) {
    private val words = ctx.label(text, 15f, 0xFF3B2A12.toInt(), true).apply { ellipsize = TextUtils.TruncateAt.END; setLineSpacing(ctx.dp(2f), 1f); maxWidth = ctx.dp(220); pad(14, 12) }
    private var folded = false; private var x0 = 0f; private var y0 = 0f; private var moved = false
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    init {
        gravity = Gravity.CENTER_VERTICAL; background = round(0xFFFFE08A.toInt(), ctx.dp(16f)); contentDescription = tr(R.string.stick) + ": " + text
        addView(words); addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_close); setColorFilter(0xFF7A5B22.toInt()); scaleType = ImageView.ScaleType.CENTER; contentDescription = tr(R.string.stick_remove); background = tappable(0x22000000, ctx.dp(20f)); setOnClickListener { close() } }, LayoutParams(ctx.dp(44), ctx.dp(44)))
        setOnClickListener { folded = !folded; fold() }; fold()
    }
    private fun fold() { words.maxLines = if (folded) 1 else 8; words.maxWidth = context.dp(if (folded) 90 else 220); words.requestLayout() }
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) { x0 = e.rawX; y0 = e.rawY; moved = false }; return e.actionMasked == MotionEvent.ACTION_MOVE && far(e) }
    private fun far(e: MotionEvent) = maxOf(abs(e.rawX - x0), abs(e.rawY - y0)) > slop
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (moved || far(e)) { moved = true; drag(e.rawX - x0, e.rawY - y0, false) }
            MotionEvent.ACTION_UP -> if (moved) drag(e.rawX - x0, e.rawY - y0, true) else performClick()
            MotionEvent.ACTION_CANCEL -> if (moved) drag(e.rawX - x0, e.rawY - y0, true)
        }
        return true
    }
}

/** Il posto in fondo allo schermo dove lasciare Pip per non vederlo per un'ora. */
@SuppressLint("ViewConstructor")
class NestView(ctx: Context) : View(ctx) {
    private val p = Palette(ctx); private val f = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = ctx.dp(15f) * ctx.resources.configuration.fontScale.coerceAtMost(1.3f); typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) }
    var over = false; set(v) { if (field != v) { field = v; if (v) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); invalidate() } }
    override fun onDraw(c: Canvas) {
        val r = height / 2f; f.color = if (over) ACCENT else p.card; c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, f)
        f.color = if (over) 0xFF1B1310.toInt() else p.text; c.drawText(TextUtils.ellipsize(tr(R.string.hide_hour), android.text.TextPaint(f), width - r, TextUtils.TruncateAt.END).toString(), width / 2f, r - (f.descent() + f.ascent()) / 2, f)
    }
}

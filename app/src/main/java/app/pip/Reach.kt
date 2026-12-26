package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.exp

/** Le app di una lettera, disposte attorno al pollice: le più usate nel posto più vicino. */
@SuppressLint("ViewConstructor")
class Reach(ctx: Context, private val p: Palette, private val icon: (AppEntry, (Bitmap) -> Unit) -> Unit, private val open: (AppEntry) -> Unit, private val shown: (Boolean) -> Unit) : View(ctx) {
    var apps = emptyList<AppEntry>(); var counts = emptyMap<String, Int>()
    /** Lettere aperte: di solito una, due quando dividono la stessa casella della riga. */
    var group: String? = null; private set
    val letter get() = group?.first()
    private var items = emptyList<AppEntry>(); private var spots = IntArray(0); private var anchor = 0f; private var rows = 1; private var rowH = 0f; private var over = -1; private var swell = FloatArray(0)
    private val icons = HashMap<String, Bitmap>(); private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val box = RectF()
    private val type = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    private val head = ctx.dp(52)
    /** Altezza che serve: cresce con le app e, finché si scorre, non torna indietro. */
    var need = 0; private set
    init { visibility = GONE; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun show(l: String, x: Float) {
        if (l == group) { aim(-1); return }
        group = l; anchor = x; over = -1; items = apps.filter { initial(it) in l }.sortedWith(compareByDescending<AppEntry> { counts[it.pkg] ?: 0 }.thenBy { it.norm }); icons.clear(); swell = FloatArray(items.size)
        for (a in items) icon(a) { if (group == l) { icons[a.key] = it; invalidate() } }
        val was = need; need = maxOf(need, context.dp(300), head + (items.size + COLS - 1) / COLS * context.dp(88)); if (need != was) requestLayout()
        place(); if (visibility != VISIBLE) { visibility = VISIBLE; shown(true) }; tick(); invalidate()
    }
    fun hide() { if (letter == null) return; need = 0; group = null; over = -1; items = emptyList(); icons.clear(); visibility = GONE; shown(false) }

    /** Le caselle si riempiono dalla più vicina alla lettera toccata. */
    private fun place() {
        if (width == 0) return; rows = (items.size + COLS - 1) / COLS; rowH = minOf(context.dp(92f), (height - head).coerceAtLeast(1) / rows.coerceAtLeast(1).toFloat()); val w = width / COLS.toFloat()
        val near = (0 until rows * COLS).sortedBy { val dx = (it % COLS + .5f) * w - anchor; val dy = (it / COLS + .5f) * rowH; dx * dx + dy * dy }; spots = IntArray(items.size) { near[it] }; if (swell.size != items.size) swell = FloatArray(items.size)
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = place()

    /** L'app più vicina al dito, coordinate di questa vista: il pollice non è preciso, basta arrivarci accanto. */
    fun at(x: Float, y: Float): Int {
        if (rowH == 0f || y > height) return -1; val w = width / COLS.toFloat(); var best = -1; var min = 1f
        for (i in spots.indices) { val dx = (x - (spots[i] % COLS + .5f) * w) / w; val dy = (y - height + (spots[i] / COLS + .5f) * rowH) / rowH; val d = dx * dx + dy * dy; if (d < min) { min = d; best = i } }
        return best
    }
    fun aim(i: Int) { if (i == over) return; over = i; if (i >= 0) tick(); invalidate() }
    val aimed get() = items.getOrNull(over)
    fun drop(): Boolean { val a = aimed ?: return false; hide(); open(a); return true }
    private fun tick() = performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> { parent.requestDisallowInterceptTouchEvent(true); aim(at(e.x, e.y)) }
            MotionEvent.ACTION_UP -> if (!drop()) hide()
            MotionEvent.ACTION_CANCEL -> aim(-1)
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val w = width / COLS.toFloat(); val s = minOf(context.dp(48f), rowH * .56f)
        for (i in items.indices) {
            val x = (spots[i] % COLS + .5f) * w; val y = height - (spots[i] / COLS + .5f) * rowH; val on = i == over; val goal = if (on) 1f else 0f; if (!Motion.on) swell[i] = goal else if (kotlin.math.abs(goal - swell[i]) > .01f) { swell[i] += (goal - swell[i]) * .38f; postInvalidateOnAnimation() } else swell[i] = goal; val g = swell[i]; val k = 1f + .2f * g; val top = y - rowH * .13f
            if (g > 0f) { fill.color = p.field; fill.alpha = (fill.alpha * g).toInt(); box.set(x - w / 2 + 2, y - rowH / 2, x + w / 2 - 2, y + rowH / 2); c.drawRoundRect(box, context.dp(18f), context.dp(18f), fill) }
            box.set(x - s / 2 * k, top - s / 2 * k, x + s / 2 * k, top + s / 2 * k); icons[items[i].key]?.let { c.drawBitmap(it, null, box, smooth) }
            type.textSize = 12 * resources.displayMetrics.scaledDensity(); type.color = if (on) p.accentText else p.text; c.drawText(TextUtils.ellipsize(items[i].label, type, w - context.dp(6f), TextUtils.TruncateAt.END).toString(), x, y + minOf(context.dp(33f), rowH * .42f), type)
        }
    }
    companion object { const val COLS = 5; fun initial(a: AppEntry) = a.norm.firstOrNull { it.isLetterOrDigit() }?.let { if (it.isLetter()) it.uppercaseChar() else '#' } ?: '#' }
}
@Suppress("DEPRECATION") private fun android.util.DisplayMetrics.scaledDensity() = scaledDensity

/**
 * Le iniziali delle app in una riga sotto al pollice: si scorre fino alla lettera, si sale sull'app e si lascia.
 * Le caselle hanno una larghezza minima: quando le lettere sono troppe, quelle con poche app stanno in due nella stessa.
 */
@SuppressLint("ViewConstructor")
class LetterBar(ctx: Context, private val p: Palette, private val reach: Reach) : View(ctx) {
    private var counts = sortedMapOf<Char, Int>(compareBy { if (it == '#') '\uFFFF' else it }); private var cells = emptyList<String>(); private var finger = -1f; private var rise = 0f; private var now = -1
    private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    val ready get() = counts.size > 2
    fun set(apps: List<AppEntry>) { counts.clear(); apps.forEach { val c = Reach.initial(it); counts[c] = (counts[c] ?: 0) + 1 }; split(); invalidate() }
    private fun split() {
        val l = counts.keys.map { it.toString() }.toMutableList(); val most = if (width == 0) l.size else (width / context.dp(MIN)).toInt()
        fun sum(s: String) = s.sumOf { counts[it] ?: 0 }
        while (l.size > most) { val i = (0 until l.size - 1).filter { l[it].length + l[it + 1].length == 2 && '#' !in l[it + 1] }.minByOrNull { sum(l[it]) + sum(l[it + 1]) } ?: break; l[i] += l.removeAt(i + 1) }
        cells = l
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = split()
    /** Centro della casella di una lettera. */
    fun center(c: Char) = (cells.indexOfFirst { c in it } + .5f) * width / cells.size

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (cells.isEmpty()) return false; val w = width / cells.size.toFloat(); val dx = left - (reach.parent as View).left
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent.requestDisallowInterceptTouchEvent(true); if (e.actionMasked == MotionEvent.ACTION_DOWN) { reach.hide(); now = -1 }
                // Finché il dito sta sulla riga si sceglie la lettera; appena sale, la lettera resta ferma e si sceglie l'app.
                if (e.y > -context.dp(8f) || reach.letter == null) {
                    finger = e.x
                    // La lettera scelta trattiene un po' il dito: un tremolio sul confine non la cambia.
                    if (now !in cells.indices || e.x < (now - HOLD) * w || e.x > (now + 1 + HOLD) * w) now = (e.x / w).toInt().coerceIn(cells.indices)
                    reach.show(cells[now], (now + .5f) * w + dx)
                } else reach.aim(reach.at(e.x + dx, e.y + top - (reach.parent as View).top))
                invalidate()
            }
            MotionEvent.ACTION_UP -> { finger = -1f; reach.drop(); invalidate() }
            MotionEvent.ACTION_CANCEL -> { finger = -1f; reach.hide(); invalidate() }
        }
        return true
    }
    override fun onDraw(c: Canvas) {
        val n = cells.size; if (n == 0) return; val w = width / n.toFloat(); val base = height / 2f + context.dp(5f); val size = minOf(context.dp(15f), w * .9f)
        val goal = if (finger >= 0) 1f else 0f; rise += (goal - rise) * .35f; if (kotlin.math.abs(goal - rise) > .01f) postInvalidateOnAnimation() else rise = goal
        for (i in 0 until n) {
            val x = (i + .5f) * w; val on = cells[i] == reach.group; val d = (x - finger) / context.dp(36f); val k = if (finger >= 0) exp(-d * d) * rise else 0f
            type.textSize = size * (if (cells[i].length > 1) .82f else 1f) * (1 + k * .7f); type.color = if (on) p.accentText else p.muted; c.drawText(cells[i], x, base - k * context.dp(18f), type)
        }
    }
    companion object { private const val MIN = 19f; private const val HOLD = .22f }
}

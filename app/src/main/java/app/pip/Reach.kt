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
    var letter: Char? = null; private set
    private var items = emptyList<AppEntry>(); private var spots = IntArray(0); private var anchor = 0f; private var rows = 1; private var rowH = 0f; private var over = -1
    private val icons = HashMap<String, Bitmap>(); private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG); private val box = RectF()
    private val type = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    init { visibility = GONE; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun show(l: Char, x: Float) {
        if (l == letter) { aim(-1); return }
        letter = l; anchor = x; over = -1; items = apps.filter { initial(it) == l }.sortedWith(compareByDescending<AppEntry> { counts[it.pkg] ?: 0 }.thenBy { it.norm }); icons.clear()
        for (a in items) icon(a) { if (letter == l) { icons[a.key] = it; invalidate() } }
        place(); if (visibility != VISIBLE) { visibility = VISIBLE; shown(true) }; tick(); invalidate()
    }
    fun hide() { if (letter == null) return; letter = null; over = -1; items = emptyList(); icons.clear(); visibility = GONE; shown(false) }

    /** Le caselle si riempiono dalla più vicina alla lettera toccata. */
    private fun place() {
        if (width == 0) return; rows = (items.size + COLS - 1) / COLS; rowH = minOf(context.dp(92f), height / rows.coerceAtLeast(1).toFloat()); val w = width / COLS.toFloat()
        val near = (0 until rows * COLS).sortedBy { val dx = (it % COLS + .5f) * w - anchor; val dy = (it / COLS + .5f) * rowH; dx * dx + dy * dy }; spots = IntArray(items.size) { near[it] }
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
        c.drawColor(p.card); val w = width / COLS.toFloat(); val s = context.dp(48f)
        for (i in items.indices) {
            val x = (spots[i] % COLS + .5f) * w; val y = height - (spots[i] / COLS + .5f) * rowH; val on = i == over; val k = if (on) 1.18f else 1f; val top = y - context.dp(12f)
            if (on) { fill.color = p.field; box.set(x - w / 2 + 2, y - rowH / 2, x + w / 2 - 2, y + rowH / 2); c.drawRoundRect(box, context.dp(18f), context.dp(18f), fill) }
            box.set(x - s / 2 * k, top - s / 2 * k, x + s / 2 * k, top + s / 2 * k); icons[items[i].key]?.let { c.drawBitmap(it, null, box, smooth) }
            type.textSize = 12 * resources.displayMetrics.scaledDensity(); type.color = if (on) p.accentText else p.text; c.drawText(TextUtils.ellipsize(items[i].label, type, w - context.dp(6f), TextUtils.TruncateAt.END).toString(), x, y + context.dp(33f), type)
        }
    }
    companion object { const val COLS = 5; fun initial(a: AppEntry) = a.norm.firstOrNull { it.isLetterOrDigit() }?.let { if (it.isLetter()) it.uppercaseChar() else '#' } ?: '#' }
}
@Suppress("DEPRECATION") private fun android.util.DisplayMetrics.scaledDensity() = scaledDensity

/** Le iniziali delle app in una riga sotto al pollice: si scorre fino alla lettera, si sale sull'app e si lascia. */
@SuppressLint("ViewConstructor")
class LetterBar(ctx: Context, private val p: Palette, private val reach: Reach) : View(ctx) {
    private var letters = emptyList<Char>(); private var finger = -1f; private var rise = 0f
    private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    val ready get() = letters.size > 2
    fun set(apps: List<AppEntry>) { letters = apps.map(Reach::initial).distinct().sortedBy { if (it == '#') '\uFFFF' else it }; invalidate() }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (letters.isEmpty()) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent.requestDisallowInterceptTouchEvent(true); if (e.actionMasked == MotionEvent.ACTION_DOWN) reach.hide()
                // Finché il dito sta sulla riga si sceglie la lettera; appena sale, la lettera resta ferma e si sceglie l'app.
                if (e.y > -context.dp(8f) || reach.letter == null) { finger = e.x; val i = (e.x / width * letters.size).toInt().coerceIn(letters.indices); reach.show(letters[i], (i + .5f) * width / letters.size) }
                else reach.aim(reach.at(e.x, e.y + top - (reach.parent as View).top))
                invalidate()
            }
            MotionEvent.ACTION_UP -> { finger = -1f; reach.drop(); invalidate() }
            MotionEvent.ACTION_CANCEL -> { finger = -1f; reach.hide(); invalidate() }
        }
        return true
    }
    override fun onDraw(c: Canvas) {
        val n = letters.size; if (n == 0) return; val w = width / n.toFloat(); val base = height / 2f + context.dp(4.5f); val size = minOf(context.dp(13f), w * 1.05f)
        val goal = if (finger >= 0) 1f else 0f; rise += (goal - rise) * .35f; if (kotlin.math.abs(goal - rise) > .01f) postInvalidateOnAnimation() else rise = goal
        for (i in 0 until n) {
            val x = (i + .5f) * w; val on = letters[i] == reach.letter; val d = (x - finger) / context.dp(34f); val k = if (finger >= 0) exp(-d * d) * rise else 0f
            type.textSize = size * (1 + k * .7f); type.color = if (on) p.accentText else p.muted; c.drawText(letters[i].toString(), x, base - k * context.dp(16f), type)
        }
    }
}

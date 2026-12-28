package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView

/** Schermata con i livelli di un gioco, divisi per mondi: numero, stelline e lucchetto. */
@SuppressLint("ViewConstructor")
abstract class LevelMap(ctx: Context) : ScrollView(ctx) {
    protected val p = Palette.app(ctx); protected val hues = intArrayOf(0xFF6CC58A.toInt(), 0xFFB08CF5.toInt(), 0xFFFF9A6B.toInt(), 0xFF55B9DD.toInt())
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT; private val match = ViewGroup.LayoutParams.MATCH_PARENT
    protected val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; pad(20, 24) }
    init {
        setBackgroundColor(p.card); clipToPadding = false; isFillViewport = true; addView(column)
        setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
    }
    protected fun space(top: Int) = LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(top) }
    protected fun head(title: String, sub: String) { column.addView(context.label(title, 30f, p.text, true).apply { isAccessibilityHeading = true }); column.addView(context.label(sub, 15f, p.muted), space(8)) }
    protected fun world(name: String, tip: String?, hue: Int, from: Int, count: Int, wide: Int, stars: (Int) -> Int, open: (Int) -> Boolean, say: (Int) -> String, go: (Int) -> Unit, crown: (Int) -> Boolean = { false }, hard: ((Int) -> Unit)? = null) {
        column.addView(context.label(name, 18f, p.text, true).apply { isAccessibilityHeading = true }, space(26)); if (tip != null) column.addView(context.label(tip, 14f, p.muted), space(4))
        for (row in 0 until (count + wide - 1) / wide) column.addView(LinearLayout(context).apply {
            for (i in 0 until wide) { val n = row * wide + i; val l = from + n; addView(if (n < count) Cell(context, "${n + from}", hue, stars(l), open(l), say(l)) { go(l) } else View(context), LinearLayout.LayoutParams(0, context.dp(if (wide > 3) 76 else 84), 1f).apply { if (i > 0) marginStart = context.dp(10) }) }
        }, space(10))
        // Le sfide compaiono sotto al mondo, solo per i livelli con tre stelle.
        val ready = if (hard == null) emptyList() else (from until from + count).filter { stars(it) == 3 }
        if (ready.isNotEmpty()) {
            column.addView(context.label(tr(R.string.sling_hards), 14f, p.muted), space(16))
            column.addView(LinearLayout(context).apply { for (n in 0 until count) { val l = from + n; val on = l in ready; addView(if (on) Badge(context, "${n + from}", crown(l)) { hard!!(l) } else View(context), LinearLayout.LayoutParams(0, context.dp(52), 1f).apply { if (n > 0) marginStart = context.dp(6) }) } }, space(8))
        }
    }
    /** Una sfida: corona piena se vinta. */
    private class Badge(ctx: Context, private val name: String, private val won: Boolean, go: () -> Unit) : View(ctx) {
        private val art = Art(); private val p = Palette.app(ctx); private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL); textSize = ctx.dp(14f) }
        init { background = tappable(p.ripple, ctx.dp(16f), round(p.field, ctx.dp(16f))); contentDescription = tr(R.string.sling_hard, name.toInt()) + if (won) ". " + tr(R.string.done) else ""; setOnClickListener { go() } }
        override fun onDraw(c: Canvas) { val w = width / 2f; type.color = p.text; c.drawText(name, w, height * .84f, type); c.save(); c.translate(w, height * .36f); art.crown(c, context.dp(10f), won, p.muted); c.restore() }
    }
    protected fun card(title: String, sub: String, right: String?, open: Boolean = true, act: () -> Unit) = column.addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; pad(20, 18); background = if (open) tappable(p.ripple, context.dp(24f), round(p.field, context.dp(24f))) else round(p.field, context.dp(24f)); if (open) setOnClickListener { act() }
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(context.label(title, 19f, if (open) p.text else p.muted, true)); addView(context.label(sub, 14f, p.muted), space(5)) }, LinearLayout.LayoutParams(0, wrap, 1f))
        if (right != null) addView(context.label(right, 18f, p.accentText, true))
    }, space(28))

    private class Cell(ctx: Context, private val name: String, hue: Int, private val stars: Int, private val open: Boolean, say: String, go: () -> Unit) : View(ctx) {
        private val art = Art(); private val p = Palette.app(ctx); private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) }
        init { background = if (open) tappable(p.ripple, ctx.dp(22f), round(hue, ctx.dp(22f))) else round(p.field, ctx.dp(22f)); contentDescription = say + ". " + if (open) resources.getQuantityString(R.plurals.sling_stars, stars, stars) else tr(R.string.sling_locked); if (open) setOnClickListener { go() } }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); type.textSize = context.dp(25f); type.color = if (open) 0xFF1B1310.toInt() else p.muted and 0xFFFFFF or (0x80 shl 24); c.drawText(name, w / 2, h * .5f, type)
            if (open) for (i in 0..2) { c.save(); c.translate(w / 2 + (i - 1) * context.dp(19f), h * .74f); if (i < stars) art.star(c, context.dp(7f)) else { art.fill.color = 0x33000000; c.drawCircle(0f, 0f, context.dp(3.5f), art.fill) }; c.restore() }
            else { val x = w / 2; val y = h * .72f; val k = context.dp(6f); art.fill.color = type.color; c.drawRoundRect(x - k, y - k * .3f, x + k, y + k * 1.1f, k * .3f, k * .3f, art.fill); art.line.color = type.color; art.line.strokeWidth = k * .35f; c.drawArc(x - k * .6f, y - k * 1.2f, x + k * .6f, y + k * .4f, 180f, 180f, false, art.line) }
        }
    }
}

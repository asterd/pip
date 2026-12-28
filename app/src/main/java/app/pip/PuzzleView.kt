package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Un rompicapo: si serve ogni piatto in vista finché la griglia è vuota. Senza tempo, si può tornare indietro. */
@SuppressLint("ViewConstructor")
class PuzzleView(ctx: Context, private var number: Int, quit: () -> Unit) : Stage(ctx, "bestPuzzle", quit) {
    private val book = MunchBook(ctx); private var game = Puzzle(number); private val path = ArrayList<Int>(); private var shown = emptyList<Int>()
    private class Bite(val ball: Munch.Ball, val x: Float, val y: Float, val wait: Float, var age: Float = 0f)
    private val bites = ArrayList<Bite>(); private var fx = 0f; private var fy = 0f; private var shake = 9f; private var won = -1f; private var intro = 0f; private var dead = false; private var hot = -1; private var hotAge = 9f
    private val back = tool(R.string.z_undo) { if (won < 0 && game.undo()) { shown = emptyList(); dead = game.stuck; chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK); tools() } }
    private val help = tool(R.string.z_help) { if (won < 0) { shown = game.hint(); if (shown.isEmpty()) dead = true else chime?.link(4); buzz(HapticFeedbackConstants.CLOCK_TICK) } }
    private val sky = Paint(); private val trail = Path(); private val smooth = Paint(Paint.FILTER_BITMAP_FLAG); private var coats = emptyList<Bitmap>(); private var cell = 1f; private var left0 = 0f; private var top0 = 0f
    override val text = if (p.dark) 0xFFFFF1E4.toInt() else 0xFF5A2F22.toInt()
    override val score = 0
    override val lives = -1
    override val headline get() = "$number"
    override val skipTouch = true
    override val pausable = false
    init { contentDescription = tr(R.string.m_cd); addView(back); addView(help); play(); tools() }

    private fun tool(name: Int, act: () -> Unit) = context.label(tr(name), 16f, 0, true).apply { gravity = Gravity.CENTER; background = tappable(0x22000000, context.dp(24f), round(if (p.dark) 0x2EFFFFFF else 0x8CFFFFFF.toInt(), context.dp(24f))); setOnClickListener { act() } }
    private fun tools() { val on = game.canUndo; back.isEnabled = on; back.alpha = if (on) 1f else .45f; val v = if (won < 0) VISIBLE else INVISIBLE; back.visibility = v; help.visibility = v }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(ch, l, t, r, b)
        val w = r - l; val h = context.dp(48); val y = b - t - safeBottom - context.dp(20) - h; val a = context.dp(20); val gap = context.dp(5); val e = { n: Int -> MeasureSpec.makeMeasureSpec(n, MeasureSpec.EXACTLY) }
        for ((v, x0, x1) in listOf(Triple(back, a, w / 2 - gap), Triple(help, w / 2 + gap, w - a))) { v.setTextColor(text); v.measure(e(x1 - x0), e(h)); v.layout(x0, y, x1, y + h) }
    }
    override fun arrange(w: Int, h: Int) {
        val room = h - safeTop - safeBottom; cell = min(w * .86f / game.wide, room * .48f / game.tall).coerceAtMost(w * .24f); left0 = (w - cell * game.wide) / 2; top0 = h - safeBottom - context.dp(104f) - (room * .48f + cell * game.tall) / 2
        seat(min(w * .3f, room * .17f).toInt().coerceAtLeast(1)); pip.translationX = w / 2f - pip.width / 2f; pip.translationY = safeTop + context.dp(78f)
        sky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), if (p.dark) intArrayOf(0xFF1E2140.toInt(), 0xFF4A3560.toInt()) else intArrayOf(0xFFD9ECFF.toInt(), 0xFFFFE3D3.toInt()), null, Shader.TileMode.CLAMP)
        val size = (cell * .4f * 2.6f).toInt().coerceIn(8, 700); if (coats.isEmpty() || coats[0].width != size) coats = List(6) { Art.coat(it, cell * .4f) }
    }
    private fun cx(i: Int) = left0 + (i % game.wide + .5f) * cell
    private fun cy(i: Int) = top0 + (i / game.wide + .5f) * cell

    override fun begin() { game = Puzzle(number); path.clear(); bites.clear(); shown = emptyList(); won = -1f; intro = 0f; dead = false; hot = -1; pip.mood(PipView.Mood.CALM) }
    private fun go(n: Int) { number = n; begin(); arrange(width, height); tools(); invalidate() }

    override fun touch(e: MotionEvent) {
        if (won >= 0) { if (won > 1.4f && e.actionMasked == MotionEvent.ACTION_DOWN) go(if (number < Puzzle.COUNT) number + 1 else 1); return }
        fx = e.x; fy = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { path.clear(); pick() }
            MotionEvent.ACTION_MOVE -> { for (k in 0 until e.historySize) { fx = e.getHistoricalX(k); fy = e.getHistoricalY(k); pick() }; fx = e.x; fy = e.y; pick() }
            MotionEvent.ACTION_UP -> release()
            MotionEvent.ACTION_CANCEL -> path.clear()
        }
    }
    private fun pick() {
        val i = game.cells.indices.firstOrNull { game.has(it) && hypot(cx(it) - fx, cy(it) - fy) < cell * .4f } ?: return
        when { path.isEmpty() -> path += i; path.size > 1 && path[path.size - 2] == i -> path.removeAt(path.size - 1)
            i !in path && game.near(path.last(), i) -> if (path.size < Puzzle.LONG) path += i else { say(R.string.z_long); return }
            else -> return }
        chime?.link(path.size); buzz(if (game.match(path) >= 0) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
    }
    private var said = 9f
    private fun say(s: Int) { if (said > 1f) { said = 0f; pop(tr(s), width / 2f, top0 - context.dp(18f)) } }
    private fun release() {
        if (path.size < 2) { path.clear(); return }
        val total = game.total(path); val from = path.mapIndexed { n, i -> Bite(game.cells[i], cx(i), cy(i), n * .05f) }; val k = game.eat(path); path.clear()
        if (k < 0) { shake = 0f; pip.react(PipView.Mood.PUZZLED, .9f); chime?.nope(); pop(tr(R.string.z_nope, total), width / 2f, top0 - context.dp(18f)); buzz(HapticFeedbackConstants.REJECT); return }
        shown = emptyList(); bites += from; hot = k; hotAge = 0f; pip.react(PipView.Mood.HAPPY, 1.1f); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM); for (b in from) burst(b.x, b.y, 5, 0xFF9C7FE6.toInt(), push = .35f, size = .010f)
        if (game.done) { won = 0f; book.solve(number, game.stars); party(); chime?.win(); pip.cuddle(); pip.mood(PipView.Mood.HAPPY) } else dead = game.stuck
        tools()
    }

    override fun update(dt: Float) {
        shake += dt; intro += dt; hotAge += dt; said += dt; if (won >= 0) { val was = won; won += dt; for (i in 0 until game.stars) if (was < .5f + i * .3f && won >= .5f + i * .3f) { chime?.link(3 + i * 2); burst(width / 2f + (i - 1) * context.dp(54f), starY(), 9, 0xFFFFC233.toInt(), Bit.STAR) } }
        bites.forEach { it.age += dt }; bites.removeAll { it.age - it.wait > .42f }; pip.lookAt(if (path.isEmpty()) 0f else ((fx - width / 2f) / width * 2).coerceIn(-1f, 1f))
    }

    override fun world(c: Canvas) {
        val w = width.toFloat(); val f = art.fill; c.drawRect(0f, 0f, w, height.toFloat(), sky); val pad = cell * .1f
        f.color = if (p.dark) 0x26FFFFFF else 0x80FFFFFF.toInt(); c.drawRoundRect(left0 - pad, top0 - pad, left0 + cell * game.wide + pad, top0 + cell * game.tall + pad, cell * .38f, cell * .38f, f)
        val right = game.match(path) >= 0
        if (path.isNotEmpty()) { trail.rewind(); path.forEachIndexed { n, i -> if (n == 0) trail.moveTo(cx(i), cy(i)) else trail.lineTo(cx(i), cy(i)) }; trail.lineTo(fx, fy); art.line.color = if (right) 0xFF3DBE7B.toInt() else ACCENT; art.line.strokeWidth = cell * .18f; c.drawPath(trail, art.line) }
        for (i in game.cells.indices) {
            val x = cx(i) + if (shake < .3f) sin(shake * 60f) * cell * .04f else 0f; val r = cell * .4f
            if (!game.has(i)) { f.color = (text and 0xFFFFFF) or 0x1F000000; c.drawCircle(x, cy(i), r * .16f, f); continue }
            val on = i in path; val born = ((intro - i * .03f) / .25f).coerceIn(0f, 1f); val k = born * (2 - born) * if (on) 1.12f else if (i in shown) 1f + .1f * maxOf(0f, sin(clock * 6f - shown.indexOf(i) * .9f)) else 1f
            c.save(); c.translate(x, cy(i)); c.scale(k, k); art.ball(c, coats, game.cells[i], r, type, smooth); if (on || i in shown) { art.line.color = if (right && on) 0xFF3DBE7B.toInt() else ACCENT; art.line.strokeWidth = r * .13f; c.drawCircle(0f, 0f, r * 1.06f, art.line) }; c.restore()
        }
    }

    private fun starY() = top0 + cell * .5f
    override fun hud(c: Canvas) {
        val w = width.toFloat(); val f = art.fill; val my = pip.translationY + pip.height * .56f
        for (b in bites) { val t = ((b.age - b.wait) / .42f).coerceIn(0f, 1f); c.save(); c.translate(b.x + (w / 2 - b.x) * t, b.y + (my - b.y) * t - sin(t * 3.14f) * cell * .4f); art.ball(c, coats, b.ball, cell * .4f * (1 - t * .75f), type, smooth); c.restore() }
        // I piatti in lista: quelli serviti restano, con la spunta.
        val n = game.orders.size; val size = min(context.dp(52f), (w - context.dp(32f)) / n - context.dp(6f)); val gap = context.dp(6f); var x = w / 2 - (n * size + (n - 1) * gap) / 2; val y = pip.translationY + pip.height + context.dp(8f); val sum = if (path.size > 1) game.total(path) else 0; val target = game.match(path)
        for ((i, o) in game.orders.withIndex()) {
            val on = game.served[i]; val hit = i == target; val k = if (i == hot && hotAge < .25f) 1f + (.25f - hotAge) else 1f; c.save(); c.translate(x + size / 2, y + size / 2); c.scale(k, k)
            f.color = if (on) (text and 0xFFFFFF) or 0x1A000000 else if (hit) 0xFF3DBE7B.toInt() else if (p.dark) 0xFF3A2F55.toInt() else -1; c.drawRoundRect(-size / 2, -size / 2, size / 2, size / 2, size * .32f, size * .32f, f)
            type.textSize = size * .42f; type.color = if (on) text else if (hit) 0xFF10301F.toInt() else text; type.alpha = if (on) 90 else 255; c.drawText("$o", 0f, size * .15f, type); type.alpha = 255
            if (on) { art.line.color = 0xFF3DBE7B.toInt(); art.line.strokeWidth = size * .08f; c.drawLine(-size * .2f, size * .02f, -size * .04f, size * .18f, art.line); c.drawLine(-size * .04f, size * .18f, size * .24f, -size * .16f, art.line) }
            c.restore(); x += size + gap
        }
        type.color = text; type.textSize = context.dp(16f); val ty = y + size + context.dp(30f)
        if (won < 0) c.drawText(if (sum != 0) tr(R.string.m_now, sum) else if (dead) tr(R.string.z_stuck) else if (number <= 3 && !game.canUndo) tr(R.string.z_learn) else "", w / 2, ty, type)
        else {
            type.textSize = context.dp(26f); c.drawText(tr(R.string.z_done), w / 2, ty + context.dp(6f), type)
            for (i in 0..2) { val at = won - .5f - i * .3f; c.save(); c.translate(w / 2 + (i - 1) * context.dp(54f), starY()); if (i < game.stars && at > 0) { c.rotate(maxOf(0f, .35f - at) * 160f); art.star(c, context.dp(18f) * (1f + maxOf(0f, .35f - at) * 1.6f)) } else { f.color = (text and 0xFFFFFF) or 0x33000000; c.drawCircle(0f, 0f, context.dp(8f), f) }; c.restore() }
            type.textSize = context.dp(16f); type.color = text; c.drawText(tr(if (game.stars == 3) R.string.z_perfect else R.string.z_ok), w / 2, starY() + context.dp(52f), type)
            if (won > 1.4f) { type.alpha = (170 + 80 * sin(clock * 4f)).toInt(); c.drawText(tr(R.string.l_next), w / 2, starY() + context.dp(92f), type); type.alpha = 255 }
        }
    }
    override fun words(over: Boolean, record: Boolean) = listOf("")
}

/** La mappa dei rompicapo: quattro portate da dodici. */
@SuppressLint("ViewConstructor")
class PuzzleHome(ctx: Context, play: (Int) -> Unit) : LevelMap(ctx) {
    init {
        val book = MunchBook(ctx); head(tr(R.string.z_title), tr(R.string.sling_total, (1..Puzzle.COUNT).sumOf { book.plate(it) }, Puzzle.COUNT * 3))
        for ((w, name) in intArrayOf(R.string.z_w1, R.string.z_w2, R.string.z_w3, R.string.z_w4).withIndex()) world(tr(name), null, hues[w], w * Puzzle.GROUP + 1, Puzzle.GROUP, 4, book::plate, book::open, { tr(R.string.z_name, it) }, play)
    }
}

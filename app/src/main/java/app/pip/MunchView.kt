package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.Gravity
import android.view.MotionEvent
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** "Fame di numeri": il dito unisce i batuffoli, Pip mangia la somma giusta. */
@SuppressLint("ViewConstructor")
class MunchView(ctx: Context, private val mode: Munch.Mode = Munch.Mode.CLASSIC, quit: () -> Unit) : Stage(ctx, if (mode == Munch.Mode.CLASSIC) Game.MUNCH.key else Game.MUNCH.key + mode.name, quit) {
    private class Bite(val coat: Bitmap, val x: Float, val y: Float, val wait: Float, var age: Float = 0f)

    private val book = MunchBook(ctx); private val today = MunchBook.today()
    private var game = deal()
    private var chime: Chime? = null
    /** Prossima mossa guidata, o -1 se si sa già giocare. */
    private var lesson = -1
    private val earned = ArrayList<Goal>()
    private val help = tool(); private val mix = tool(); private val rest = ImageView(ctx)
    private val path = ArrayList<Int>(); private val bites = ArrayList<Bite>()
    private var fx = 0f; private var fy = 0f; private var shake = 9f; private var belly = 0f; private var burp = 9f; private var banner = ""
    private val sky = Paint(); private val trail = Path(); private var coats = emptyList<Bitmap>()
    private var cell = 1f; private var left0 = 0f; private var top0 = 0f; private var seat0 = 1
    override val text = if (p.dark) 0xFFFFF1E4.toInt() else 0xFF5A2F22.toInt()
    override val score get() = game.score
    override val lives = -1
    override val once = mode == Munch.Mode.DAILY
    override val skipTouch get() = true
    init {
        contentDescription = tr(R.string.m_cd)
        help.setOnClickListener { if (game.help()) { chime?.link(3); buzz(HapticFeedbackConstants.CLOCK_TICK); tools() } }
        mix.setOnClickListener { if (game.mix()) { path.clear(); pip.react(PipView.Mood.PUZZLED, .8f); note(tr(R.string.m_mixed)); chime?.link(5); buzz(HapticFeedbackConstants.CONFIRM); keep(); tools() } }
        rest.apply { setImageResource(R.drawable.ic_pause); scaleType = ImageView.ScaleType.CENTER; background = tappable(0x22000000, ctx.dp(24f), round(0x33FFFFFF, ctx.dp(24f))); contentDescription = tr(R.string.pause); setOnClickListener { pause() } }
        addView(help); addView(mix); addView(rest)
        begin(); play()
    }

    private fun tool() = context.label("", 16f, text, true).apply { gravity = Gravity.CENTER; background = tappable(0x22000000, context.dp(24f), round(if (p.dark) 0x2EFFFFFF else 0x8CFFFFFF.toInt(), context.dp(24f))) }
    private fun tools() {
        help.text = tr(R.string.m_hint, game.hints); mix.text = tr(R.string.m_mix, game.mixes)
        for ((v, on) in listOf(help to (game.hints > 0 && !game.helped), mix to (game.mixes > 0))) { v.isEnabled = on; v.alpha = if (on) 1f else .45f }
        val show = if (phase == Phase.PLAY && lesson < 0) VISIBLE else INVISIBLE; help.visibility = show; mix.visibility = show; rest.visibility = show
    }
    override fun changed() = tools()
    private fun deal() = when (mode) { Munch.Mode.CLASSIC -> Munch(); Munch.Mode.DAILY -> Munch(kotlin.random.Random(today * 7919L), mode); Munch.Mode.CALM -> Munch.load(book.saved) ?: Munch(mode = mode) }
    private fun keep() { if (mode == Munch.Mode.CALM) book.saved = game.save() }
    private fun note(s: String) = pop(s, width * .29f, pip.translationY - context.dp(4f))
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (book.sound) chime = Chime(context) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); chime?.release(); chime = null }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(ch, l, t, r, b)
        val w = r - l; val h = context.dp(48); val y = b - t - safeBottom - context.dp(20) - h; val gap = context.dp(5); val a = left0.toInt(); val z = w - a; val e = { n: Int -> MeasureSpec.makeMeasureSpec(n, MeasureSpec.EXACTLY) }
        for ((v, x0, x1) in listOf(Triple(help, a, w / 2 - gap), Triple(mix, w / 2 + gap, z))) { v.measure(e(x1 - x0), e(h)); v.layout(x0, y, x1, y + h) }
        rest.setColorFilter(text); help.setTextColor(text); mix.setTextColor(text); rest.layout(w - context.dp(112), safeTop + context.dp(10), w - context.dp(64), safeTop + context.dp(58))
    }

    override fun arrange(w: Int, h: Int) {
        cell = min(w * .184f, (h - safeTop - safeBottom) * .098f); left0 = (w - cell * Munch.N) / 2; top0 = h - safeBottom - context.dp(90f) - cell * Munch.N
        seat0 = min(w * .40f, (top0 - safeTop - context.dp(84f)) * .5f).toInt().coerceAtLeast(1); seat(seat0)
        sky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), if (p.dark) intArrayOf(0xFF2B1D2E.toInt(), 0xFF5A3348.toInt()) else intArrayOf(0xFFFFE9C7.toInt(), 0xFFFFC9BD.toInt()), null, Shader.TileMode.CLAMP)
        val size = (cell * .4f * 2.6f).toInt().coerceIn(8, 700)
        if (coats.isEmpty() || coats[0].width != size) coats = List(6) { Art.coat(it, cell * .4f) }
        place()
    }
    private fun place() {
        // La pancia cresce a ogni boccone.
        val fat = 1f + belly * .07f; pip.pivotX = pip.width / 2f; pip.pivotY = pip.height * .84f
        val wob = if (burp < .8f) sin(burp * 30f) * .06f * (1 - burp / .8f) else 0f
        pip.scaleX = fat * (1 + wob); pip.scaleY = (1f + belly * .035f) * (1 - wob)
        pip.translationX = width * .29f - pip.width / 2f; pip.translationY = top0 - context.dp(30f) - pip.height * .84f
    }
    private fun cx(i: Int) = left0 + (i % Munch.N + .5f) * cell
    private fun cy(i: Int) = top0 + (i / Munch.N + .5f) * cell

    override fun begin() { game = deal(); earned.clear(); book.started(); lesson = if (book.learned) -1 else 0; path.clear(); bites.clear(); belly = 0f; burp = 9f; shake = 9f; banner = "" }

    override fun touch(e: MotionEvent) {
        if (phase != Phase.PLAY) return
        fx = e.x; fy = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                path.clear(); pick()
                if (path.isEmpty() && lesson < 0 && e.x < width * .55f && e.y in pip.translationY..top0 - context.dp(28f)) {
                    game.skip(); keep(); tools(); pip.react(PipView.Mood.PUZZLED, .8f); buzz(HapticFeedbackConstants.CLOCK_TICK)
                    note(tr(when (mode) { Munch.Mode.CLASSIC -> R.string.m_skip_time; Munch.Mode.DAILY -> R.string.m_skip_points; else -> R.string.m_skip }))
                }
            }
            MotionEvent.ACTION_MOVE -> {
                // Anche i punti intermedi, così un dito veloce non salta caselle.
                for (k in 0 until e.historySize) { fx = e.getHistoricalX(k); fy = e.getHistoricalY(k); pick() }
                fx = e.x; fy = e.y; pick()
            }
            MotionEvent.ACTION_UP -> release()
            MotionEvent.ACTION_CANCEL -> path.clear()
        }
    }

    private fun pick() {
        // Zona sensibile più piccola della casella: le diagonali non toccano i vicini.
        val i = (0 until Munch.N * Munch.N).firstOrNull { hypot(cx(it) - fx, cy(it) - fy) < cell * .4f } ?: return
        when {
            path.isEmpty() -> path += i
            path.size > 1 && path[path.size - 2] == i -> path.removeAt(path.size - 1)
            i !in path && game.near(path.last(), i) -> path += i
            else -> return
        }
        chime?.link(path.size)
        buzz(if (game.valid(path)) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun release() {
        if (path.size < 2) { path.clear(); return }
        val from = path.mapIndexed { n, i -> Bite(coats[tone(game.grid[i]!!)], cx(i), cy(i), n * .05f) }; val total = game.total(path); val close = game.sums(path); val need = game.hint.size
        val m = game.eat(path.toList()); path.clear()
        if (m == null) { shake = 0f; pip.react(PipView.Mood.PUZZLED, .9f); chime?.nope(); note(if (close) tr(R.string.m_count, need) else tr(R.string.m_nope, total)); buzz(HapticFeedbackConstants.REJECT); return }
        bites += from; pip.react(PipView.Mood.HAPPY, 1.1f); buzz(HapticFeedbackConstants.CONFIRM); if (m.levelUp) chime?.burp() else chime?.yum()
        if (lesson >= 0 && ++lesson > 2) { lesson = -1; book.learned = true }
        earned += book.bite(game, m); keep(); tools()
        pop("+${m.points}" + if (game.combo > 1) "  x${game.combo}" else "", width * .29f, pip.translationY - context.dp(4f))
        if (m.levelUp) { burp = 0f; banner = tr(R.string.m_burp, game.level); pip.cuddle() }
        else if (m.prize != null) pop(if (m.prize == Munch.Kind.STAR) tr(R.string.m_star) else tr(R.string.m_twice), width * .71f, pip.translationY - context.dp(4f))
    }

    override fun update(dt: Float) {
        game.step(dt, lesson >= 0); shake += dt; burp += dt
        bites.forEach { it.age += dt }; bites.removeAll { it.age - it.wait > .42f }
        belly += (game.meals - belly) * min(1f, dt * 6f)
        pip.lookAt(if (path.isEmpty()) .5f else ((fx - width * .29f) / width * 2).coerceIn(-1f, 1f)); place()
        if (game.over) {
            path.clear(); bites.clear(); game.grid.forEach { it!!.fall = 0f }; if (mode == Munch.Mode.DAILY) earned += book.daily(today, game.score); buzz(HapticFeedbackConstants.LONG_PRESS); end()
            if (mode == Munch.Mode.DAILY) pip.mood(PipView.Mood.HAPPY)
        }
    }

    private fun tone(b: Munch.Ball) = when (b.kind) { Munch.Kind.NUM -> (b.n - 1) / 3; Munch.Kind.LESS -> 3; else -> 5 }

    override fun world(c: Canvas) {
        val w = width.toFloat(); val f = art.fill
        c.drawRect(0f, 0f, w, height.toFloat(), sky)
        val pad = cell * .12f; f.color = if (p.dark) 0x26FFFFFF else 0x73FFFFFF
        c.drawRoundRect(left0 - pad, top0 - pad, left0 + cell * Munch.N + pad, top0 + cell * Munch.N + pad, cell * .42f, cell * .42f, f)
        val right = game.valid(path)
        if (path.isNotEmpty()) {
            trail.rewind(); path.forEachIndexed { n, i -> if (n == 0) trail.moveTo(cx(i), cy(i)) else trail.lineTo(cx(i), cy(i)) }; trail.lineTo(fx, fy)
            art.line.color = if (right) 0xFF3DBE7B.toInt() else ACCENT; art.line.strokeWidth = cell * .2f; c.drawPath(trail, art.line)
        }
        if (coats.isEmpty()) return
        val help = phase == Phase.PLAY && path.isEmpty() && (game.showHint || lesson >= 0)
        c.save(); c.clipRect(left0 - pad, top0 - pad, left0 + cell * Munch.N + pad, top0 + cell * Munch.N + pad)
        for (i in game.grid.indices) {
            val b = game.grid[i]!!; val on = path.indexOf(i); val r = cell * .4f
            c.save(); c.translate(cx(i) + if (shake < .3f) sin(shake * 60f) * cell * .04f else 0f, cy(i) - b.fall * cell)
            // Dopo un po' la soluzione comincia ad agitarsi, una pallina dopo l'altra.
            val k = if (on >= 0) 1.13f else if (help && i in game.hint) 1f + .1f * maxOf(0f, sin(clock * 6f - game.hint.indexOf(i) * .9f)) else 1f
            c.scale(k, k); ball(c, b, r)
            if (on >= 0) { art.line.color = if (right) 0xFF3DBE7B.toInt() else ACCENT; art.line.strokeWidth = r * .13f; c.drawCircle(0f, 0f, r * 1.06f, art.line) }
            c.restore()
        }
        c.restore()
        if (lesson >= 0 && path.isEmpty() && phase == Phase.PLAY) finger(c)
    }

    /** Un dito che ripassa la soluzione, per le prime mosse. */
    private fun finger(c: Canvas) {
        val h = game.hint; val t = (game.since * .9f) % (h.size + .6f); val k = (t - .3f).coerceIn(0f, h.size - 1f); val i = k.toInt().coerceAtMost(h.size - 2); val f = k - i
        val x = cx(h[i]) + (cx(h[i + 1]) - cx(h[i])) * f; val y = cy(h[i]) + (cy(h[i + 1]) - cy(h[i])) * f
        trail.rewind(); trail.moveTo(cx(h[0]), cy(h[0])); for (n in 1..i) trail.lineTo(cx(h[n]), cy(h[n])); trail.lineTo(x, y)
        art.line.color = 0x99FF7440.toInt(); art.line.strokeWidth = cell * .14f; c.drawPath(trail, art.line)
        art.fill.color = 0x55FFFFFF; c.drawCircle(x, y, cell * .34f, art.fill); art.fill.color = ACCENT; c.drawCircle(x, y, cell * .17f, art.fill)
    }

    private fun ball(c: Canvas, b: Munch.Ball, r: Float) {
        val h = (r * 1.3f).toInt(); c.drawBitmap(coats[tone(b)], null, android.graphics.Rect(-h, -h, h, h), smooth)
        if (b.kind == Munch.Kind.STAR) { art.star(c, r * .5f); return }
        val s = when (b.kind) { Munch.Kind.LESS -> "−${b.n}"; Munch.Kind.TWICE -> "×2"; else -> "${b.n}" }
        art.fill.color = 0x8CFFFFFF.toInt(); c.drawCircle(0f, 0f, r * .62f, art.fill)
        type.color = Art.INK; type.textSize = r * if (s.length > 1) .84f else 1.02f; c.drawText(s, 0f, type.textSize * .36f, type)
    }
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun hud(c: Canvas) {
        val w = width.toFloat(); val f = art.fill
        for (b in bites) {
            val t = ((b.age - b.wait) / .42f).coerceIn(0f, 1f); val mx = w * .29f; val my = pip.translationY + pip.height * .56f; val r = cell * .4f * (1 - t * .75f)
            val x = b.x + (mx - b.x) * t; val y = b.y + (my - b.y) * t - sin(t * Math.PI.toFloat()) * cell * .7f; val h = (r * 1.3f).toInt()
            c.drawBitmap(b.coat, null, android.graphics.Rect((x - h).toInt(), (y - h).toInt(), (x + h).toInt(), (y + h).toInt()), smooth)
        }
        // I traguardi appena raggiunti stanno sotto la griglia, al posto dei tasti.
        if (phase == Phase.OVER) { type.color = text; type.textSize = context.dp(16f); earned.take(3).forEachIndexed { i, g -> c.drawText(tr(R.string.m_goal, tr(g.title)), w / 2, top0 + cell * Munch.N + context.dp(34f + i * 24f), type) } }
        if (phase != Phase.PLAY && phase != Phase.PAUSED) return
        // Bocconi che mancano per essere sazio
        for (i in 0 until game.full) { c.save(); c.translate(context.dp(28f + i * 19f), safeTop + context.dp(35f)); if (i < game.meals) art.berry(c, context.dp(7.5f)) else { f.color = (text and 0xFFFFFF) or 0x30000000; c.drawCircle(0f, 0f, context.dp(4.5f), f) }; c.restore() }
        type.color = text; type.textSize = context.dp(15f)
        c.drawText(if (mode == Munch.Mode.DAILY) tr(R.string.m_dish, minOf(game.eaten + 1, Munch.DISHES), Munch.DISHES) else if (game.combo > 1) tr(R.string.m_series, game.level, game.combo) else tr(R.string.m_status, game.level), w / 2, safeTop + context.dp(72f), type)
        if (lesson >= 0 && phase == Phase.PLAY) {
            type.textSize = context.dp(20f); tr(listOf(R.string.m_learn_1, R.string.m_learn_2, R.string.m_learn_3)[lesson]).split('\n').forEachIndexed { i, s -> c.drawText(s, w / 2, safeTop + context.dp(116f + i * 27f), type) }
        }

        // Fumetto con l'ordine
        val bx = w * .71f; val hw = w * .215f; val by = pip.translationY + pip.height * .45f; val hh = context.dp(58f)
        val gold = game.golden; val ink = if (gold) Art.INK else text; f.color = if (gold) 0xFFFFD65C.toInt() else if (p.dark) 0xFF3A2530.toInt() else -1
        c.drawRoundRect(bx - hw, by - hh, bx + hw, by + hh, context.dp(26f), context.dp(26f), f)
        trail.rewind(); trail.moveTo(bx - hw + 2f, by - context.dp(2f)); trail.lineTo(bx - hw - context.dp(15f), by + context.dp(12f)); trail.lineTo(bx - hw + 2f, by + context.dp(18f)); trail.close(); c.drawPath(trail, f)
        val sum = if (path.isEmpty()) null else game.total(path); val good = path.size > 1 && sum == game.target
        // Il piatto d'oro si spegne piano piano.
        if (gold && mode != Munch.Mode.CALM) { f.color = 0x661B1310; c.drawRoundRect(bx - hw * .7f, by + hh - context.dp(9f), bx - hw * .7f + hw * 1.4f * (1 - game.since / Munch.GOLD_TIME), by + hh - context.dp(5.5f), context.dp(2f), context.dp(2f), f) }
        type.color = ink; type.alpha = if (game.wish == Munch.Wish.NONE) 190 else 255; type.textSize = context.dp(15f)
        c.drawText(if (gold) tr(R.string.m_gold) else if (game.wish == Munch.Wish.EXACT) tr(R.string.m_exact, game.hint.size) else tr(R.string.m_want), bx, by - context.dp(30f), type)
        type.alpha = 255; type.textSize = context.dp(46f) * (1 + if (game.since < .25f) (.25f - game.since) else 0f); c.drawText("${game.target}", bx, by + context.dp(15f), type)
        type.textSize = context.dp(16f); type.color = if (gold) ink else if (good) if (p.dark) 0xFF7BE3AC.toInt() else 0xFF1C7F4C.toInt() else p.accentText
        if (sum != null) c.drawText(if (good) tr(R.string.m_yum, sum) else tr(R.string.m_now, sum), bx, by + context.dp(41f), type)

        // Tempo
        if (mode == Munch.Mode.CLASSIC) {
        val l = left0; val rr = left0 + cell * Munch.N; val ty = top0 - context.dp(20f); val th = context.dp(3.5f)
        f.color = (text and 0xFFFFFF) or 0x26000000; c.drawRoundRect(l, ty - th, rr, ty + th, th, th, f)
        val low = game.time < 10f; f.color = if (low && (game.time * 4).toInt() % 2 == 0) 0xFFFF4F78.toInt() else ACCENT
        c.drawRoundRect(l, ty - th, l + maxOf(th * 2, (rr - l) * game.time / Munch.MAX), ty + th, th, th, f)
        }
        if (burp < 1.7f) { type.color = text; type.textSize = context.dp(27f); type.alpha = (255 * min(1f, (1.7f - burp) * 2.5f)).toInt(); c.drawText(banner, w / 2, safeTop + context.dp(112f), type); type.alpha = 255 }
    }

    override fun titleY() = safeTop + context.dp(108f)
    /** Senza limite di tempo non c'è una fine: l'ultima schermata riguarda le altre due modalità. */
    override fun words(over: Boolean, record: Boolean) = listOf(
        tr(if (mode == Munch.Mode.DAILY) R.string.m_daily_end else if (record) R.string.new_best else R.string.game_over),
        tr(R.string.m_result, resources.getQuantityString(R.plurals.dishes, game.eaten, game.eaten), game.level), tr(R.string.m_path, game.longest),
        if (mode == Munch.Mode.DAILY) tr(R.string.m_tomorrow) else if (record) tr(R.string.your_best) else tr(R.string.best, best),
        tr(if (mode == Munch.Mode.DAILY) R.string.tap_back else R.string.tap_again))
}

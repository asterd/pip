package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** "Lancia Pip" visto di lato, col telefono in orizzontale: si tira indietro l'elastico, si mira e si tocca in volo per il potere. */
@SuppressLint("ViewConstructor")
class SlingView(ctx: Context, private var stage: Int, private val quit: () -> Unit) : Stage(ctx, Game.SLING.key, quit) {
    /** Colori di un mondo: cielo alto e basso, colline lontane e vicine, prato, terra. */
    private class Look(val high: Int, val low: Int, val far: Int, val near: Int, val grass: Int, val earth: Int)
    private val looks = listOf(Look(H(0x7CC7FF), H(0xFFF3DC), H(0xBFE6CF), H(0x98D8A4), H(0x74CC83), H(0xD9A878)), Look(H(0xC6A9F7), H(0xFFE1E6), H(0xF6BFD3), H(0xF29DBD), H(0xFF8FB1), H(0xB97A56)),
        Look(H(0xFF9E8A), H(0xFFE9B8), H(0xE9A7A0), H(0xC98BB0), H(0xB6C56C), H(0xA87C56)), Look(H(0x93A0EE), H(0xF9D3E6), H(0xD9C6F4), H(0xC2B4F0), H(0xF4F8FF), H(0xA9BDE8)))
    private val cushions = intArrayOf(H(0xFF8FAB), H(0x7ED6B7), H(0xB79BFF), H(0xFFCB57), H(0x7FB6FF)); private val jellies = intArrayOf(H(0xFF5C7C), H(0x43C98A), H(0xFF9440), H(0x9A6BF0), H(0x35B7E0))
    private class Bye(val body: Body, var x: Float, var y: Float, var age: Float = 0f)

    private var game = Sling(stage); private val book = SlingBook(ctx); private val troupe = Troupe(art)
    private val look get() = looks[(if (game.endless) game.level - 1 else (game.castle - 1) / Castles.WORLD) % looks.size]
    override val text = H(0x3A2350)
    override val score get() = game.score
    override val lives = -1
    override val skipTouch = true
    private val main = button(true); private val side = button(false)
    init { contentDescription = tr(R.string.sling_cd); pip.visibility = INVISIBLE; addView(main); addView(side) }
    private fun button(strong: Boolean) = context.label("", 17f, if (strong) 0xFF1B1310.toInt() else text, true).apply { gravity = android.view.Gravity.CENTER; visibility = GONE; background = tappable(0x22000000, context.dp(28f), round(if (strong) ACCENT else -1, context.dp(28f))) }
    private fun offer(b: android.widget.TextView, name: Int, act: () -> Unit) { b.text = tr(name); b.visibility = VISIBLE; b.setOnClickListener { hush(); act() }; requestLayout() }
    private fun hush() { main.visibility = GONE; side.visibility = GONE }
    /** Comincia subito il castello scelto, senza schermata iniziale. */
    fun go(level: Int = stage) { stage = level; hush(); begin(); play() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (stage > 0 && phase == Phase.READY) go() }
    override fun changed() { if (game.endless) return; if (phase == Phase.PAUSED) { offer(main, R.string.sling_again) { go() }; offer(side, R.string.sling_map) { quit() } } else if (phase == Phase.PLAY) { if (done) ending() else hush() } }
    private val done get() = game.state == Sling.State.WON || game.state == Sling.State.OVER

    private var held = false; private var pull = 0f; private var angle = .5f; private var px = 0f; private var py = 0f; private var cocked = false; private val trail = FloatArray(160); private var dots = 0; private var last = FloatArray(0)
    private val byes = ArrayList<Bye>(); private val wake = ArrayList<FloatArray>(); private val rings = ArrayList<FloatArray>(); private var known = prefs.getInt("flingKnown", 0); private var intro = 0f; private var shown = 0f; private var fresh = false; private var prize: Boost? = null; private var recoil = 9f
    private val sky = Paint(); private var skyFor = -1; private val shape = Path(); private val box = RectF(); private var s = 1f; private var ox = 0f; private var ground = 0f

    override fun arrange(w: Int, h: Int) {
        seat((h * .5f).toInt().coerceAtLeast(1)); s = min((w - safeLeft - safeRight) / 24f, h / 9.6f); ox = safeLeft + (w - safeLeft - safeRight - 24f * s) * .3f; ground = h - max(safeBottom.toFloat(), s * 1.15f); skyFor = -1; troupe.comb(.48f * s)
        val bw = min(context.dp(200), w / 2 - context.dp(24)); val bh = context.dp(54); val y = (h * .68f).toInt(); val gap = context.dp(8); val both = side.visibility == VISIBLE
        for ((i, b) in listOf(side, main).withIndex()) { b.measure(MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bh, MeasureSpec.EXACTLY)); val x = if (!both) (w - bw) / 2 else if (i == 0) w / 2 - bw - gap else w / 2 + gap; b.layout(x, y, x + bw, y + bh) }
    }
    private fun X(x: Float) = ox + x * s
    private fun Y(y: Float) = ground - y * s
    override fun begin() { game = Sling(stage); held = false; pull = 0f; shown = 0f; intro = 0f; prize = null; last = FloatArray(0); byes.clear(); wake.clear(); rings.clear(); full.clear(); pip.mood(PipView.Mood.CALM); pip.settle() }

    // ---- Dita ----

    private fun slotX(i: Int) = safeLeft + context.dp(30f) + if (i == 0) 0f else context.dp(8f + i * 27f)
    private fun boostX(i: Int) = safeLeft + context.dp(30f + i * 54f)
    private val boostY get() = safeTop + context.dp(88f)
    override fun touch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (game.state == Sling.State.AIM) {
                if (e.y < safeTop + context.dp(60f)) { val i = (1 until min(5, game.queue.size)).firstOrNull { abs(e.x - slotX(it)) < context.dp(14f) }; if (i != null) { if (game.swap(i)) { chime?.link(3); buzz(HapticFeedbackConstants.CLOCK_TICK) }; return } }
                if (!game.hard && abs(e.y - boostY) < context.dp(26f)) Boost.entries.firstOrNull { abs(e.x - boostX(it.ordinal)) < context.dp(26f) }?.let { use(it); return }
                px = e.x; py = e.y; pull = 0f; cocked = false; held = true
            } else if (game.act()) { known = known or (1 shl game.power.ordinal); prefs.edit().putInt("flingKnown", known).apply() }
            MotionEvent.ACTION_MOVE -> if (held) {
                val dx = px - e.x; val dy = e.y - py; pull = (hypot(dx, dy) / (height * .34f)).coerceIn(0f, 1f); if (pull > .02f) angle = atan2(dy, max(dx, abs(dy) * .06f)).coerceIn(-.35f, 1.48f)
                if (pull > MIN != cocked) { cocked = !cocked; buzz(HapticFeedbackConstants.CLOCK_TICK) }
            }
            MotionEvent.ACTION_UP -> if (held) { held = false; if (pull > MIN && game.state == Sling.State.AIM) { last = trail.copyOf(game.path(angle, force(), trail) * 2); game.launch(angle, force()); wake.clear(); fresh = false; recoil = 0f; chime?.hop(); pip.react(PipView.Mood.HAPPY, 1.5f); buzz(HapticFeedbackConstants.CONFIRM) }; pull = 0f }
            MotionEvent.ACTION_CANCEL -> { held = false; pull = 0f }
        }
    }
    private fun use(b: Boost) { if (book.stock(b) < 1 || !game.boost(b)) { chime?.nope(); buzz(HapticFeedbackConstants.REJECT); return }; book.spend(b); pop(tr(b.title), width / 2f, height * .34f); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM); if (b == Boost.QUAKE) shake(1.3f) }
    private fun force() = ((pull - MIN) / (1 - MIN)).coerceIn(0f, 1f)

    // ---- Tempo ----

    override fun update(dt: Float) {
        intro += dt; recoil += dt; if (done) shown += dt; rings.forEach { it[2] += dt }; rings.removeAll { it[2] > .45f }
        byes.forEach { it.age += dt; it.y += dt * (1f + it.age * 1.4f) }; byes.removeAll { it.age > 2.6f }
        // Se il telefono è in affanno il gioco rallenta un poco, invece di fare più conti e andare a scatti.
        val go = min(dt, 1 / 30f); val n = if (go > .0175f) 2 else 1; repeat(n) { if (phase == Phase.PLAY) for (e in game.step(go / n).toList()) tell(e) }
        if (game.state == Sling.State.WON && main.visibility != VISIBLE) ending()
        if (game.state == Sling.State.FLY) for (q in game.flying) if (q.speed > 4f) wake += floatArrayOf(q.x, q.y, 0f); wake.forEach { it[2] += dt }; wake.removeAll { it[2] > .4f }
        dots = if (held && pull > MIN && game.state == Sling.State.AIM) game.path(angle, force(), trail) else 0
    }

    private fun hue(b: Body?) = when (b?.kind) { Body.Kind.CUSHION -> cushions[b.tone]; Body.Kind.JELLY, Body.Kind.BALLOON -> jellies[b.tone]; Body.Kind.BISCUIT -> H(0xD79A5C); Body.Kind.CANDY -> H(0xFF9FC6); Body.Kind.CHOCO -> H(0x7A4A34); else -> -1 }
    private fun tell(e: Sling.Note) {
        val x = X(e.x); val y = Y(e.y)
        when (e.what) {
            Sling.Event.HIT -> { val k = min(1f, e.force / 16); burst(x, y, (3 + k * 9).toInt(), -1, push = .1f + k * .12f, size = .008f, fall = .05f); if (k > .15f) burst(x, y, (k * 8).toInt(), hue(e.body), push = .25f, size = .005f); if (k > .4f) { shake(k * .7f, if (!fresh) .12f else 0f); fresh = true; buzz(HapticFeedbackConstants.CONFIRM) }; if (e.body?.kind == Body.Kind.PAD || e.body?.kind == Body.Kind.JELLY) chime?.hop() else if (k > .1f) chime?.pop() }
            Sling.Event.BOUNCE -> if (e.force > 3f) { burst(x, y, 6, look.grass, push = .16f, size = .006f); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Sling.Event.POWER -> { rings += floatArrayOf(e.x, e.y, 0f, if (game.power == Power.PUFF) 2.4f else 1.3f); burst(x, y, 12, tint(game.power), push = .25f, size = .008f, fall = .1f); shake(.4f, if (game.power == Power.DASH || game.power == Power.SLAM) .08f else 0f); if (game.power == Power.TRIO) chime?.link(5) else chime?.hop(); pip.react(PipView.Mood.HAPPY, 1.5f); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Sling.Event.FREE -> { val b = e.body!!; byes += Bye(b, b.x, b.y); val n = game.streak; pop("+${e.force.toInt()}" + if (n > 1) "  x$n" else "", x, y - context.dp(18f)); burst(x, y, if (b.boss) 34 else 12, H(0xFF5F8F), Bit.HEART, .3f, .011f, .1f); chime?.link(1 + n * 2); if (b.who == Cast.CLOCK) rings += floatArrayOf(b.x, b.y, 0f, 2.8f); if (game.foes.isEmpty() || b.boss) shake(.4f, .5f) }
            Sling.Event.JOY -> { rings += floatArrayOf(e.body!!.x, e.body.y, 0f, Sling.JOY + .3f); burst(x, y, 3, H(0xFF8FB4), Bit.HEART, .12f, .008f, .05f) }
            Sling.Event.CRACK -> { burst(x, y, 4, hue(e.body), push = .15f, size = .005f); if (e.body?.kind == Body.Kind.FOE) chime?.link(2) else chime?.pop() }
            Sling.Event.SHELL -> { burst(x, y, 14, H(0x7CA8FF), push = .3f, size = .008f); pop(tr(R.string.sling_shell), x, y - context.dp(16f)); chime?.nope(); shake(.3f) }
            Sling.Event.BREAK -> { val b = e.body!!; val k = hue(b); repeat(3) { burst(X(b.x + (it - 1) * b.hx * .6f * cos(b.a)), Y(b.y + (it - 1) * b.hx * .6f * sin(b.a)), 5, k, if (b.kind == Body.Kind.CUSHION) Bit.PAPER else Bit.DOT, .2f, .008f) }; burst(x, y, 5, -1, push = .1f, size = .012f, fall = .03f); shake(.35f); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Sling.Event.BOOM -> { rings += floatArrayOf(e.x, e.y, 0f, 3.2f); burst(x, y, 26, H(0xFFF4D2), push = .5f, size = .012f, fall = .5f); burst(x, y, 10, H(0xFF9440), push = .35f, size = .009f); shake(1f, .12f); chime?.burp(); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Sling.Event.POP -> { burst(x, y, 10, if (e.body?.kind == Body.Kind.PIP) -1 else hue(e.body), push = .2f, size = .008f, fall = .1f); if (e.body?.kind != Body.Kind.PIP) { chime?.pop(); shake(.3f) } }
            Sling.Event.STAR -> { pop(tr(R.string.sling_extra), x, y - context.dp(20f)); burst(x, y, 14, H(0xFFC233), Bit.STAR, .3f, .011f); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.CLEAR -> { party(); chime?.win(); pip.cuddle(); buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.BUILD -> { intro = 0f; last = FloatArray(0) }
            Sling.Event.OVER -> if (game.endless) end() else { pip.mood(PipView.Mood.WORRIED); chime?.nope(); ending() }
        }
    }
    /** I tasti di fine castello; le stelle si salvano qui, e solo se migliorano. */
    private fun ending() {
        if (game.state != Sling.State.WON) { offer(main, R.string.sling_again) { go() }; offer(side, R.string.sling_map) { quit() }; return }
        if (game.hard) { book.crown(game.castle); offer(main, R.string.sling_map) { quit() }; offer(side, R.string.sling_again) { go() }; return }
        book.earn(stage, game.stars)?.let { prize = it }; if (stage < Castles.COUNT) offer(main, R.string.sling_next) { go(stage + 1) } else offer(main, R.string.sling_map) { quit() }; offer(side, R.string.sling_again) { go() }
    }

    // ---- Disegno ----

    override fun world(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val l = look; val f = art.fill
        if (skyFor != game.level) { skyFor = game.level; sky.shader = LinearGradient(0f, 0f, 0f, ground, l.high, l.low, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w, h, sky); scenery(c, w, l)
        for (q in game.fans) wind(c, q)
        // Terra e prato, con il bordo a festoni.
        f.color = l.earth; c.drawRect(0f, ground, w, h, f); f.color = 0x14000000; for (i in 0..14) c.drawCircle(w * ((i * 37 + 9) % 100) / 100f, ground + s * (.55f + i % 3 * .22f), s * .09f, f)
        f.color = l.grass; c.drawRect(0f, ground - s * .06f, w, ground + s * .2f, f); var gx = 0f; while (gx < w + s) { c.drawCircle(gx, ground + s * .2f, s * .24f, f); gx += s * .44f }; f.color = 0x40FFFFFF; c.drawRect(0f, ground - s * .06f, w, ground, f)
        f.color = 0x1E1B1030; for (b in game.flat.bodies) if (b.kind != Body.Kind.ISLE && b.y < 5f) { val k = 1 - b.y / 6f; c.drawOval(X(b.x) - b.hx * s * k, ground - s * .02f, X(b.x) + b.hx * s * k, ground + s * .12f, f) }
        if (game.state == Sling.State.AIM && !held) for (i in 0 until last.size / 2) { f.color = 0x4DFFFFFF; c.drawCircle(X(last[i * 2]), Y(last[i * 2 + 1]), s * .05f, f) }
        sling(c, false)
        for (q in wake) { val t = 1 - q[2] / .4f; f.color = ((130 * t).toInt() shl 24) or if (game.spent) tint(game.power) and 0xFFFFFF else 0xFFFFFF; c.drawCircle(X(q[0]), Y(q[1]), s * .3f * t, f) }
        for (b in game.flat.bodies) b.rope?.let { r -> art.line.color = 0xB3FFFFFF.toInt(); art.line.strokeWidth = s * .05f; for (k in -1..1 step 2) c.drawLine(X(b.x + k * b.hx * .8f), Y(b.y + b.hy), X(r.x), Y(r.y - r.hy), art.line) }
        for (b in game.flat.bodies) if (b.kind != Body.Kind.PIP && b.kind != Body.Kind.FOE) block(c, b)
        for (b in game.flat.bodies) if (b.kind == Body.Kind.FOE) foe(c, b)
        game.star?.let { q -> val x = X(q[0]); val y = Y(q[1] + sin(clock * 2.4f) * .12f); f.color = 0x40FFE07A; c.drawCircle(x, y, s * (.75f + sin(clock * 4f) * .06f), f); c.save(); c.translate(x, y); c.rotate(sin(clock * 1.7f) * 12f); art.star(c, s * .4f); c.restore() }
        for (b in game.flying) if (b in game.flat.bodies) me(c, X(b.x), Y(b.y), b.hx * s, -Math.toDegrees(b.a.toDouble()).toFloat(), b)
        sling(c, true)
        for (b in byes) { val k = min(1f, (2.6f - b.age) * 2); val r = b.body.hx * s * k; val x = X(b.x) + sin(b.age * 3 + b.x) * s * .2f; val y = Y(b.y); art.line.color = 0x99FFFFFF.toInt(); art.line.strokeWidth = s * .03f; c.drawLine(x, y - r, x, y - r * 2f, art.line); art.heart(c, x, y - r * 2.5f, r * .62f, H(0xFF6F96)); c.save(); c.translate(x, y); c.rotate(sin(b.age * 5) * 8f); troupe.draw(c, b.body.who!!, r, 1f, 0f, clock, b.body.tone, false); c.restore() }
        for (q in rings) { val t = q[2] / .45f; art.line.color = ((200 * (1 - t)).toInt() shl 24) or 0xFFFFFF; art.line.strokeWidth = s * .22f * (1 - t); c.drawCircle(X(q[0]), Y(q[1]), s * q[3] * (.2f + .8f * t), art.line) }
        // Il velo sta sotto ai tasti di fine castello.
        if (!game.endless && done) c.drawColor(((205 * min(1f, shown * 4)).toInt() shl 24) or 0xFFFFFF)
        // Quando esce in alto, una freccia dice dov'è.
        val p = game.pip; if (game.state == Sling.State.FLY && Y(p.y) < -s * .4f) { val x = X(p.x); f.color = -1; shape.rewind(); shape.moveTo(x, context.dp(6f)); shape.lineTo(x - context.dp(9f), context.dp(20f)); shape.lineTo(x + context.dp(9f), context.dp(20f)); shape.close(); c.drawPath(shape, f) }
    }

    /** Quanto è solido un capo all'inizio, per la barra. */
    private val full = java.util.IdentityHashMap<Body, Float>()
    private fun scenery(c: Canvas, w: Float, l: Look) {
        val f = art.fill; val k = looks.indexOf(l)
        f.color = 0x59FFFFFF; c.drawCircle(w * .8f, ground * .27f, s * 1.5f, f); f.color = if (k == 3) H(0xFFF6D6) else H(0xFFE68A); c.drawCircle(w * .8f, ground * .27f, s * 1.05f, f); if (k == 3) art.stars(c, w, ground * .6f, 34, 0xB3FFFFFF.toInt())
        for (i in 0..4) { val r = s * (1.1f + i % 3 * .4f); art.cloud(c, (i * .27f * w + clock * s * (.1f + i % 3 * .06f)) % (w + 3 * r) - r, ground * (.12f + (i * 3 % 5) * .1f), r, 0x99FFFFFF.toInt()) }
        f.color = l.far; for (i in 0..3) { val r = s * (4.6f + i % 2 * 1.6f); c.drawCircle(w * (i * .33f + .03f), ground + r * .58f, r, f) }
        when (k) {
            1 -> for (i in 0..2) { val x = w * (.2f + i * .33f); val r = s * 1.05f; val y = ground - s * 1.6f; f.color = H(0xE07FA5); shape.rewind(); shape.moveTo(x - r, y); shape.lineTo(x + r, y); shape.lineTo(x + r * .7f, ground); shape.lineTo(x - r * .7f, ground); shape.close(); c.drawPath(shape, f); f.color = H(0xFFF1F5); for (q in -1..1) c.drawCircle(x + q * r * .62f, y - r * .1f, r * .5f, f); c.drawCircle(x, y - r * .62f, r * .52f, f); f.color = H(0xE83E58); c.drawCircle(x, y - r * 1.2f, r * .17f, f) }
            2 -> { val x = w * .4f; val y = ground - s * 4f; val r = s * 2.7f; art.line.color = 0x99FFFFFF.toInt(); art.line.strokeWidth = s * .1f; c.drawLine(x, y, x - r * .6f, ground, art.line); c.drawLine(x, y, x + r * .6f, ground, art.line); c.drawCircle(x, y, r, art.line); for (i in 0..7) { val a = i * PI.toFloat() / 4 + clock * .15f; val qx = x + cos(a) * r; val qy = y + sin(a) * r; art.line.color = 0x80FFFFFF.toInt(); c.drawLine(x, y, qx, qy, art.line); f.color = cushions[i % 5]; c.drawArc(qx - s * .42f, qy - s * .3f, qx + s * .42f, qy + s * .54f, 0f, 180f, true, f) }
                for (i in 0..12) { val bx = w * i / 12f; val t = (bx / w * 3) % 1f; f.color = cushions[i % 5]; val by = s * (.2f + 1.5f * t * (1 - t)); shape.rewind(); shape.moveTo(bx - s * .24f, by); shape.lineTo(bx + s * .24f, by); shape.lineTo(bx, by + s * .5f); shape.close(); c.drawPath(shape, f) } }
        }
        f.color = l.near; for (i in 0..4) { val r = s * (3.2f + i % 2 * .9f); c.drawCircle(w * (i * .26f - .02f), ground + r * .72f, r, f) }
        if (k == 0) for (i in 0..8) { val x = w * (.05f + i * .117f); val y = ground - s * (.2f + i % 3 * .1f); art.line.color = H(0x58B56C); art.line.strokeWidth = s * .05f; c.drawLine(x, y, x, ground, art.line); f.color = if (i % 2 == 0) -1 else H(0xFFB3CB); for (q in 0..4) c.drawCircle(x + cos(q * 1.257f) * s * .1f, y + sin(q * 1.257f) * s * .1f, s * .075f, f); f.color = H(0xFFC233); c.drawCircle(x, y, s * .07f, f) }
    }
    private fun wind(c: Canvas, q: Sling.Fan) {
        val f = art.fill; for (i in 0..6) { val t = (clock * .8f + i * .29f) % 1f; val x = X(q.x + (i % 3 - 1) * q.half * .62f); val y = Y(t * q.top); art.line.color = ((170 * (1 - abs(t * 2 - 1))).toInt() shl 24) or 0xFFFFFF; art.line.strokeWidth = s * .08f; c.drawLine(x, y, x, y - s * .7f, art.line) }
        val x = X(q.x); val r = q.half * s; f.color = H(0x5A6FB8); box.set(x - r, ground - s * .22f, x + r, ground + s * .1f); c.drawRoundRect(box, s * .12f, s * .12f, f); f.color = H(0xDDE7FF); val k = abs(cos(clock * 14f)); c.drawOval(x - r * .8f * k, ground - s * .36f, x + r * .8f * k, ground - s * .2f, f)
    }

    private fun shade(k: Int, by: Float): Int { fun ch(q: Int): Int { return ((k shr q and 255) * by).toInt().coerceIn(0, 255) shl q }; return (k and 0xFF000000.toInt()) or ch(16) or ch(8) or ch(0) }
    private fun slab(c: Canvas, hx: Float, hy: Float, r: Float, k: Int) { val f = art.fill; f.color = shade(k, .82f); box.set(-hx, -hy, hx, hy); c.drawRoundRect(box, r, r, f); f.color = k; box.set(-hx, -hy, hx, hy - min(hy * .28f, s * .1f)); c.drawRoundRect(box, r, r, f); f.color = 0x4DFFFFFF; box.set(-hx + r * .5f, -hy + s * .04f, hx - r * .5f, -hy + s * .1f); c.drawRoundRect(box, s * .03f, s * .03f, f) }
    private fun block(c: Canvas, b: Body) {
        val f = art.fill; val hx = b.hx * s; val hy = b.hy * s; val k = hue(b); c.save(); c.translate(X(b.x), Y(b.y)); if (b.kind != Body.Kind.BALLOON) c.rotate(-Math.toDegrees(b.a.toDouble()).toFloat())
        when (b.kind) {
            Body.Kind.CUSHION -> { slab(c, hx, hy, min(hx, hy) * .45f, k); if (hx < hy * 1.6f) { f.color = shade(k, .78f); c.drawCircle(0f, 0f, s * .07f, f); art.line.color = shade(k, .86f); art.line.strokeWidth = s * .035f; for (a in -1..1 step 2) for (q in -1..1 step 2) c.drawLine(a * s * .1f, q * s * .1f, a * hx * .55f, q * hy * .55f, art.line) } else { f.color = shade(k, .86f); var x = -hx + s * .4f; while (x < hx - s * .2f) { c.drawCircle(x, 0f, s * .05f, f); x += s * .5f } } }
            Body.Kind.BISCUIT -> { slab(c, hx, hy, s * .1f, k); f.color = H(0xA86F3C); val long = max(hx, hy); var q = -long + s * .28f; while (q <= long - s * .2f) { if (hx >= hy) c.drawCircle(q, 0f, s * .045f, f) else c.drawCircle(0f, q, s * .045f, f); q += s * .3f } }
            Body.Kind.CANDY -> { f.color = 0xD9FFE3EF.toInt(); box.set(-hx, -hy, hx, hy); c.drawRoundRect(box, s * .1f, s * .1f, f); c.save(); c.clipRect(-hx, -hy, hx, hy); art.line.color = H(0xFF7FA6); art.line.strokeWidth = s * .13f; var q = -hx - hy; while (q < hx + hy) { c.drawLine(q, hy, q + 2 * hy, -hy, art.line); q += s * .38f }; c.restore(); f.color = 0x80FFFFFF.toInt(); box.set(-hx + s * .05f, -hy + s * .04f, -hx + s * .11f, hy - s * .04f); c.drawRoundRect(box, s * .03f, s * .03f, f) }
            Body.Kind.CHOCO -> { slab(c, hx, hy, s * .08f, k); val n = max(1, (hx / s / .34f).toInt()); val m = max(1, (hy / s / .34f).toInt()); f.color = H(0x8F5B42); for (i in 0 until n) for (j in 0 until m) { val x = -hx + (i + .5f) * 2 * hx / n; val y = -hy + (j + .5f) * 2 * hy / m; box.set(x - hx / n * .72f, y - hy / m * .7f, x + hx / n * .72f, y + hy / m * .6f); c.drawRoundRect(box, s * .05f, s * .05f, f) } }
            Body.Kind.JELLY -> { val q = if (b.hit < .8f) sin(b.hit * 30f) * .1f * (1 - b.hit / .8f) else sin(clock * 3f + b.x) * .012f; c.scale(1 + q, 1 - q); f.color = (k and 0xFFFFFF) or 0xCC000000.toInt(); box.set(-hx, -hy, hx, hy); c.drawRoundRect(box, hx * .42f, hx * .42f, f); f.color = 0x59FFFFFF; box.set(-hx * .7f, -hy * .74f, -hx * .1f, -hy * .5f); c.drawRoundRect(box, hy * .12f, hy * .12f, f); c.drawCircle(hx * .3f, hy * .2f, hx * .12f, f) }
            Body.Kind.CORN -> { f.color = H(0xFFF6DA); for (i in -1..1) c.drawCircle(i * hx * .55f, -hy * .92f, hx * .36f, f); c.drawCircle(-hx * .25f, -hy * 1.16f, hx * .3f, f); f.color = -1; box.set(-hx, -hy * .8f, hx, hy); c.drawRoundRect(box, s * .06f, s * .06f, f); f.color = H(0xF0506A); for (i in -1..1) c.drawRect(i * hx * .66f - hx * .16f, -hy * .8f, i * hx * .66f + hx * .16f, hy, f); art.star(c, hx * .34f) }
            Body.Kind.PAD -> { f.color = H(0x5A4A8A); c.drawRect(-hx * .82f, 0f, -hx * .66f, hy * 1.2f, f); c.drawRect(hx * .66f, 0f, hx * .82f, hy * 1.2f, f); val q = if (b.hit < .3f) sin(b.hit / .3f * 3.14f) * s * .12f else 0f; art.line.color = H(0xFF7FA6); art.line.strokeWidth = s * .16f; shape.rewind(); shape.moveTo(-hx * .94f, -hy * .6f); shape.quadTo(0f, -hy * .6f + q * 2, hx * .94f, -hy * .6f); c.drawPath(shape, art.line) }
            Body.Kind.MILL -> { slab(c, hx, hy, hy, H(0x9A6BF0)); for (i in -1..1 step 2) { f.color = H(0xFFC233); c.drawCircle(i * hx * .86f, 0f, s * .13f, f) }; f.color = -1; c.drawCircle(0f, 0f, s * .2f, f); f.color = H(0xFF7FA6); c.drawCircle(0f, 0f, s * .11f, f) }
            Body.Kind.ISLE -> { shape.rewind(); shape.moveTo(-hx, -hy * .4f); shape.quadTo(-hx * .7f, hy * 2.6f, 0f, hy * 2.9f); shape.quadTo(hx * .7f, hy * 2.6f, hx, -hy * .4f); shape.close(); f.color = H(0xC79AE0); c.drawPath(shape, f); f.color = H(0x8FD9A8); box.set(-hx * 1.02f, -hy, hx * 1.02f, hy * .2f); c.drawRoundRect(box, hy * .6f, hy * .6f, f); f.color = 0x4DFFFFFF; box.set(-hx * .9f, -hy * .86f, hx * .9f, -hy * .6f); c.drawRoundRect(box, hy * .1f, hy * .1f, f) }
            Body.Kind.BALLOON -> { c.translate(0f, sin(clock * 2f + b.x) * s * .05f); f.color = k; c.drawOval(-hx * .92f, -hy * 1.06f, hx * .92f, hy, f); shape.rewind(); shape.moveTo(0f, hy * .9f); shape.lineTo(-hx * .16f, hy * 1.2f); shape.lineTo(hx * .16f, hy * 1.2f); shape.close(); c.drawPath(shape, f); f.color = 0x73FFFFFF; c.drawOval(-hx * .5f, -hy * .72f, -hx * .16f, -hy * .2f, f) }
            else -> {}
        }
        // Le crepe avvisano che sta per cedere.
        if (b.kind.hard > 3f && b.hp < b.kind.hard * .55f) { art.line.color = shade(k, .55f); art.line.strokeWidth = s * .04f; shape.rewind(); shape.moveTo(-hx * .5f, -hy); shape.lineTo(-hx * .1f, -hy * .2f); shape.lineTo(hx * .15f, hy * .1f); shape.lineTo(-hx * .05f, hy * .6f); shape.moveTo(hx * .15f, hy * .1f); shape.lineTo(hx * .6f, -hy * .3f); c.drawPath(shape, art.line) }
        c.restore()
    }
    private fun foe(c: Canvas, b: Body) {
        val r = b.hx * s; c.save(); c.translate(X(b.x), Y(b.y)); c.rotate(-Math.toDegrees(b.a.toDouble()).toFloat()); val q = if (b.hit < .25f) (1 - b.hit / .25f) * .22f else 0f; c.scale(1 + q, 1 - q)
        val see = if (game.state == Sling.State.FLY) ((game.pip.x - b.x) * .3f).coerceIn(-1f, 1f) else -.7f; troupe.draw(c, b.who!!, r, 0f, see, clock + b.x, b.tone, b.shell > 0 || b.who != Cast.SNAIL)
        // Chi non è una lumaca il guscio se lo mette in testa.
        if (b.shell > 0 && b.who != Cast.SNAIL) { art.fill.color = H(0x7CA8FF); c.drawArc(-r * .95f, -r * 1.25f, r * .95f, r * .5f, 180f, 180f, true, art.fill); art.fill.color = H(0x5F86DE); box.set(-r * 1.08f, -r * .48f, r * 1.08f, -r * .28f); c.drawRoundRect(box, r * .1f, r * .1f, art.fill) }
        if (b.boss) { c.save(); c.translate(0f, -r * 1.18f); art.crown(c, r * .36f); c.restore() }
        c.restore()
        if (b.boss) { val x = X(b.x); val y = Y(b.y) - r * 1.75f; val w = r * .8f; art.fill.color = 0x40000000; box.set(x - w, y - s * .08f, x + w, y + s * .08f); c.drawRoundRect(box, s * .08f, s * .08f, art.fill); art.fill.color = H(0xFF4F86); box.right = x - w + 2 * w * (1 - b.hp / full.getOrPut(b) { b.hp }).coerceIn(.04f, 1f); c.drawRoundRect(box, s * .08f, s * .08f, art.fill) }
    }
    private fun me(c: Canvas, x: Float, y: Float, r: Float, turn: Float, b: Body?) { val k = r / (pip.width * .35f); c.save(); c.translate(x, y); c.rotate(turn); val v = b?.speed ?: 0f; if (v > 12f && b!!.age < 1.2f) c.scale(1.06f, .95f); c.scale(k, k); c.translate(-pip.width / 2f, -pip.height / 2f); pip.draw(c); c.restore() }

    /** La fionda in due tempi: il braccio dietro prima di Pip, quello davanti dopo. */
    private fun sling(c: Canvas, front: Boolean) {
        val l = art.line; val x = X(Sling.SX); val y = Y(Sling.SY); val aim = game.state == Sling.State.AIM && game.queue.isNotEmpty(); val k = if (held) pull * 1.55f * s else 0f; val qx = x - cos(angle) * k; val qy = y + sin(angle) * k
        val snap = if (recoil < .35f) sin(recoil * 60f) * (1 - recoil / .35f) * s * .3f else 0f; val band = tint(game.queue.firstOrNull() ?: game.power); val r = Sling.PIP * s * if (game.giant) 1.55f else 1f
        val fx = x + if (front) -s * .34f else s * .34f; val top = y - s * .1f
        if (!front) {
            if (dots > 0) { val n = if (game.sight) dots else min(dots, 15); for (i in 0 until n) { art.fill.color = ((255 * (1 - .6f * i / n)).toInt() shl 24) or 0xFFFFFF; c.drawCircle(X(trail[i * 2]), Y(trail[i * 2 + 1]), s * .085f, art.fill) }; if (game.sight) { l.color = 0xF2FFFFFF.toInt(); l.strokeWidth = s * .07f; c.drawCircle(X(trail[dots * 2 - 2]), Y(trail[dots * 2 - 1]), s * (.46f + sin(clock * 8) * .04f), l) } }
            // I tiri che aspettano stanno in fila a terra e saltellano.
            for (i in min(3, game.queue.size - 1) downTo 1) { val hop = abs(sin(clock * 2.6f + i * 1.3f)) * s * .12f; me(c, X(Sling.SX - .55f - i * .82f), ground - s * .34f - hop, s * .3f, 0f, null); art.fill.color = tint(game.queue[i]); c.drawCircle(X(Sling.SX - .55f - i * .82f), ground - s * .8f - hop, s * .1f, art.fill) }
            l.color = H(0x8C5A3A); l.strokeWidth = s * .26f; c.drawLine(x, ground, x, Y(1.25f), l); c.drawLine(x, Y(1.25f), fx, top, l)
        }
        l.color = band; l.strokeWidth = s * (.17f - pull * .05f); if (aim && !(front && !held && false)) c.drawLine(fx, top, qx - cos(angle) * r * .7f, qy + sin(angle) * r * .7f, l) else c.drawLine(fx, top, x + snap, y + s * .1f, l)
        if (!front) { if (aim) me(c, qx, qy + if (held) 0f else sin(clock * 2.2f) * s * .02f, r, if (held) -Math.toDegrees(angle.toDouble()).toFloat() * .5f else 0f, null) }
        else { l.color = H(0xA66C45); l.strokeWidth = s * .26f; c.drawLine(x, Y(1.25f), fx, top, l); l.color = H(0xF2E3CF); l.strokeWidth = s * .1f; c.drawLine(fx - s * .1f, top + s * .16f, fx + s * .12f, top + s * .16f, l) }
    }

    // ---- Scritte e tasti ----

    private fun tint(p: Power) = when (p) { Power.PUFF -> H(0xFF7FA6); Power.TRIO -> H(0x43C98A); Power.DASH -> H(0xFFB02E); Power.SLAM -> H(0x7C7BFF); Power.BOOM -> H(0xFF5A3C); Power.SPRING -> H(0x35B7E0) }
    private fun badge(c: Canvas, p: Power, x: Float, y: Float, r: Float) {
        val l = art.line; art.fill.color = -1; c.drawCircle(x, y, r * 1.12f, art.fill); art.fill.color = tint(p); c.drawCircle(x, y, r, art.fill); l.color = -1; l.strokeWidth = r * .2f; art.fill.color = -1
        when (p) {
            Power.PUFF -> { c.drawCircle(x, y, r * .5f, l); c.drawCircle(x, y, r * .16f, art.fill) }
            Power.TRIO -> for (i in 0..2) { val a = i * 2.094f - 1.571f; c.drawCircle(x + cos(a) * r * .4f, y + sin(a) * r * .4f, r * .22f, art.fill) }
            Power.DASH -> for (i in 0..1) { val q = x + (i - .75f) * r * .5f; c.drawLine(q, y - r * .4f, q + r * .4f, y, l); c.drawLine(q + r * .4f, y, q, y + r * .4f, l) }
            Power.SLAM -> { c.drawLine(x, y - r * .5f, x, y + r * .4f, l); c.drawLine(x - r * .36f, y + r * .06f, x, y + r * .44f, l); c.drawLine(x + r * .36f, y + r * .06f, x, y + r * .44f, l) }
            Power.BOOM -> for (i in 0..7) { val a = i * .785f; c.drawLine(x + cos(a) * r * .28f, y + sin(a) * r * .28f, x + cos(a) * r * .62f, y + sin(a) * r * .62f, l) }
            Power.SPRING -> { shape.rewind(); shape.moveTo(x - r * .4f, y + r * .5f); for (i in 0..3) shape.lineTo(x + if (i % 2 == 0) r * .4f else -r * .4f, y + r * (.26f - i * .26f)); c.drawPath(shape, l) }
        }
    }
    private fun boosts(c: Canvas) {
        for (b in Boost.entries) {
            val x = boostX(b.ordinal); val y = boostY; val n = book.stock(b); val on = b == Boost.SIGHT && game.sight || b == Boost.GIANT && game.giant; val r = context.dp(20f); val f = art.fill; val l = art.line; f.color = if (on) ACCENT else if (n > 0) 0xE6FFFFFF.toInt() else 0x66FFFFFF; c.drawCircle(x, y, r, f)
            val ink = if (n > 0 || on) text else 0x663A2350; l.color = ink; l.strokeWidth = r * .13f; f.color = ink
            when (b) {
                Boost.SIGHT -> { c.drawCircle(x, y, r * .4f, l); for (i in 0..3) { val a = i * 1.571f; c.drawLine(x + cos(a) * r * .28f, y + sin(a) * r * .28f, x + cos(a) * r * .62f, y + sin(a) * r * .62f, l) } }
                Boost.GIANT -> { c.drawCircle(x, y + r * .1f, r * .38f, l); for (i in -1..1 step 2) c.drawCircle(x + i * r * .32f, y - r * .3f, r * .14f, l) }
                Boost.QUAKE -> { shape.rewind(); shape.moveTo(x - r * .62f, y); shape.lineTo(x - r * .3f, y); shape.lineTo(x - r * .12f, y - r * .42f); shape.lineTo(x + r * .14f, y + r * .42f); shape.lineTo(x + r * .32f, y); shape.lineTo(x + r * .62f, y); c.drawPath(shape, l) }
            }
            if (!on) { f.color = if (n > 0) ACCENT else 0x99FFFFFF.toInt(); c.drawCircle(x + r * .74f, y + r * .7f, r * .4f, f); type.color = 0xFF1B1310.toInt(); type.textSize = r * .56f; c.drawText("$n", x + r * .74f, y + r * .9f, type) }
        }
    }

    override fun hud(c: Canvas) {
        if (!game.endless && done) result(c)
        if (phase != Phase.PLAY || done && !game.endless) return; val w = width.toFloat(); val f = art.fill; val y = safeTop + context.dp(34f); val ready = game.state == Sling.State.AIM
        // I tiri che restano, col loro potere: il primo, più grande, è quello sulla fionda.
        game.queue.take(5).forEachIndexed { i, p -> badge(c, p, slotX(i), y, context.dp(if (i == 0 && ready) 15f + sin(clock * 4) * .6f else 10f)) }; type.color = text; if (game.queue.size > 5) { type.textSize = context.dp(15f); c.drawText("+${game.queue.size - 5}", slotX(5), y + context.dp(5f), type) }
        if (ready && !game.hard) boosts(c)
        if (intro < 2.2f) { type.textSize = context.dp(24f); type.alpha = (255 * min(1f, (2.2f - intro) * 2)).toInt(); c.drawText(tr(if (game.hard) R.string.sling_hard else R.string.sling_castle, if (game.endless) game.level else game.castle), w / 2, safeTop + context.dp(84f), type); type.alpha = 255 }
        val aim = ready && !held && game.time > .6f && intro > 1.2f; val p = if (game.state == Sling.State.FLY) game.power else game.queue.firstOrNull() ?: Power.PUFF; val new = known shr p.ordinal and 1 == 0
        val tip = when {
            game.state == Sling.State.FLY && new && !game.spent -> R.string.sling_now
            aim && stage == 1 && game.used == 0 -> R.string.sling_learn_1
            aim && new -> intArrayOf(R.string.sling_puff, R.string.sling_trio, R.string.sling_dash, R.string.sling_slam, R.string.sling_boom, R.string.sling_spring)[p.ordinal]
            aim && game.used == 0 -> when (stage) { 2 -> R.string.sling_joy; 3 -> R.string.sling_order; 4 -> R.string.sling_boosts; 8 -> R.string.sling_snail; 13 -> R.string.sling_corn; 19 -> R.string.sling_ghost; else -> 0 }
            else -> 0 }
        if (tip != 0) { type.textSize = context.dp(16f); val q = tr(tip); val half = type.measureText(q) / 2 + context.dp(16f); val by = height - safeBottom - context.dp(16f); f.color = 0xF2FFFFFF.toInt(); c.drawRoundRect(w / 2 - half, by - context.dp(24f), w / 2 + half, by + context.dp(12f), context.dp(18f), context.dp(18f), f); type.color = text; c.drawText(q, w / 2, by, type) }
    }
    /** Fine del castello: titolo, stelle che saltano fuori una alla volta e, sotto, i tasti veri. */
    private fun result(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val win = game.state == Sling.State.WON; type.color = text; type.textSize = context.dp(28f); c.drawText(tr(if (win) R.string.sling_clear else R.string.sling_lost), w / 2, h * .28f, type)
        if (win && game.hard) { val t = ((shown - .2f) / .4f).coerceIn(0f, 1f); c.save(); c.translate(w / 2, h * .42f); art.crown(c, context.dp(36f) * t * (1 + (1 - t) * 1.4f)); c.restore() }
        else if (win) for (i in 0..2) { val t = ((shown - .2f - i * .22f) / .3f).coerceIn(0f, 1f); val k = context.dp(if (i == 1) 32f else 26f) * if (t < 1) t * (1 + (1 - t) * 1.6f) else 1f; val x = w / 2 + (i - 1) * context.dp(72f); val y = h * .42f; art.fill.color = 0x333A2350; c.drawCircle(x, y, context.dp(8f), art.fill); if (i < game.stars && k > 0) { c.save(); c.translate(x, y); c.rotate((i - 1) * 9f); art.star(c, k); c.restore() } }
        type.color = text; type.textSize = context.dp(16f); val par = game.par
        c.drawText(if (!win) tr(R.string.sling_left, game.foes.size) else if (game.hard) tr(R.string.sling_crown) else prize?.let { tr(R.string.sling_prize, tr(it.title)) } ?: if (game.stars == 3) tr(R.string.sling_perfect) else resources.getQuantityString(R.plurals.sling_par, par, par), w / 2, h * if (win) .59f else .42f, type)
    }
    override fun titleY() = safeTop + context.dp(118f)
    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.sling_reached, game.level) else tr(R.string.sling_best, game.level, best), tr(R.string.tap_again))
        else listOf(tr(R.string.sling_endless), tr(R.string.sling_1), tr(R.string.sling_2), if (best > 0) tr(R.string.best, best) else "", tr(R.string.tap_play)).filter { it.isNotEmpty() }

    private companion object { const val MIN = .1f; fun H(k: Int) = k or 0xFF000000.toInt() }
}

/** Le stelle prese, castello per castello. */
class SlingBook(c: Context) {
    private val prefs = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
    private fun all() = (prefs.getString("castleStars", null) ?: "").padEnd(Castles.COUNT, '0')
    fun stars(level: Int) = all()[level - 1].digitToIntOrNull()?.coerceIn(0, 3) ?: 0
    val total get() = (1..Castles.COUNT).sumOf { stars(it) }
    /** Si può saltare un castello, non due: così nessuno resta bloccato. */
    fun open(level: Int) = level <= 2 || stars(level) > 0 || stars(level - 1) > 0 || stars(level - 2) > 0
    /** Sfide vinte: una cifra per castello, come le stelle. La sfida si apre con le tre stelle. */
    private fun crowns() = (prefs.getString("castleCrownStars", null) ?: "").padEnd(Castles.COUNT, '0')
    fun crowned(level: Int) = crowns()[level - 1] != '0'
    val crownTotal get() = crowns().count { it != '0' }
    fun crown(level: Int) = prefs.edit().putString("castleCrownStars", crowns().replaceRange(level - 1, level, "1")).apply()
    /** Potenziamenti in tasca: due per tipo all'inizio, poi uno per ogni castello finito la prima volta con tre stelle. */
    fun stock(b: Boost) = prefs.getInt("boost" + b.name, 2)
    fun spend(b: Boost) = prefs.edit().putInt("boost" + b.name, maxOf(0, stock(b) - 1)).apply()
    /** Segna le stelle; restituisce il potenziamento vinto, se c'è. */
    fun earn(level: Int, n: Int): Boost? {
        val prize = if (n == 3 && stars(level) < 3) Boost.entries[level % 3] else null; if (prize != null) prefs.edit().putInt("boost" + prize.name, minOf(9, stock(prize) + 1)).apply()
        if (n > stars(level)) prefs.edit().putString("castleStars", all().replaceRange(level - 1, level, "$n")).apply(); return prize
    }
}

/** La mappa: quattro mondi, i castelli con le loro stelle e la modalità infinita. */
@SuppressLint("ViewConstructor")
class SlingHome(ctx: Context, play: (Int) -> Unit) : LevelMap(ctx) {
    init {
        val book = SlingBook(ctx); head(tr(R.string.g_sling), tr(R.string.sling_total, book.total, Castles.COUNT * 3) + "  ·  " + tr(R.string.sling_crowns, book.crownTotal, Castles.COUNT))
        for ((w, name) in intArrayOf(R.string.sling_w1, R.string.sling_w2, R.string.sling_w3, R.string.sling_w4).withIndex()) world(tr(name), null, hues[w], w * Castles.WORLD + 1, Castles.WORLD, 3, book::stars, book::open, { tr(R.string.sling_castle, it) }, play, crown = book::crowned) { play(Sling.HARD + it) }
        val best = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE).getInt(Game.SLING.key, 0)
        card(tr(R.string.sling_endless), tr(R.string.sling_endless_how), if (best > 0) "$best" else null) { play(0) }
    }
}

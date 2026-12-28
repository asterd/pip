package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** I pezzi di "Weights", appoggiati sul punto (0, 0); [u] è mezza trave in pixel. */
class Pieces(private val art: Art) {
    private val troupe = Troupe(art); private val box = RectF(); private val path = Path()
    private fun oval(c: Canvas, x: Float, y: Float, a: Float, b: Float, k: Long) { art.fill.color = k.toInt(); c.drawOval(x - a, y - b, x + a, y + b, art.fill) }
    private fun slab(c: Canvas, l: Float, t: Float, r: Float, b: Float, q: Float, k: Long) { art.fill.color = k.toInt(); box.set(l, t, r, b); c.drawRoundRect(box, q, q, art.fill) }
    /** Un musetto semplice: occhi, guance e bocca. */
    private fun face(c: Canvas, y: Float, r: Float, scared: Boolean) {
        for (s in -1..1 step 2) { oval(c, s * r * .42f, y, r * .11f, r * if (scared) .17f else .13f, 0xFF3A2350); oval(c, s * r * .42f + r * .03f, y - r * .05f, r * .04f, r * .04f, 0xFFFFFFFF); oval(c, s * r * .7f, y + r * .2f, r * .13f, r * .08f, 0x66FF5F8F) }
        art.line.color = 0xFF3A2350.toInt(); art.line.strokeWidth = r * .08f; box.set(-r * .14f, y + r * .08f, r * .14f, y + r * .3f); if (scared) c.drawArc(box, 200f, 140f, false, art.line) else c.drawArc(box, 20f, 140f, false, art.line)
    }
    fun draw(c: Canvas, k: Weights.Kind, u: Float, i: Weights.Item? = null, t: Float = 0f, tilt: Float = 0f, scared: Boolean = false) {
        val a = k.half * u; val h = k.tall * u
        when (k) {
            Weights.Kind.BISCUIT -> { slab(c, -a, -h, a, 0f, h * .3f, 0xFFB87B40); slab(c, -a, -h, a, -h * .14f, h * .3f, 0xFFDFA468); for (s in -1..1 step 2) for (y in 0..1) oval(c, s * a * .78f, -h * (.34f + y * .42f), a * .06f, a * .06f, 0xFFA86F3C); face(c, -h * .6f, a * .72f, scared) }
            Weights.Kind.MELON -> { oval(c, 0f, -h / 2, a, h / 2, 0xFF3FA35F); c.save(); path.rewind(); path.addOval(-a, -h, a, 0f, Path.Direction.CW); c.clipPath(path); art.line.color = 0xFF2C7F47.toInt(); art.line.strokeWidth = a * .13f; for (s in -1..1) c.drawArc(s * a * .62f - a * .2f, -h * 1.05f, s * a * .62f + a * .2f, h * .05f, if (s < 0) 90f else -90f, 180f, false, art.line); c.restore(); oval(c, -a * .4f, -h * .78f, a * .2f, h * .07f, 0x59FFFFFF); face(c, -h * .5f, a * .85f, scared) }
            Weights.Kind.ICE -> { val q = i?.scale ?: 1f; if (q < .98f) oval(c, 0f, -h * .02f, a * (1.7f - q * .6f), h * .07f, 0x995AB8F0); c.save(); c.scale(q, q); slab(c, -a, -h, a, 0f, a * .28f, 0xD98FD3F7); slab(c, -a * .86f, -h * .95f, a * .86f, -h * .1f, a * .22f, 0x99D9F3FF); slab(c, -a * .7f, -h * .88f, -a * .5f, -h * .5f, a * .1f, 0xCCFFFFFF); face(c, -h * .46f, a * .82f, scared || q < .75f); c.restore() }
            Weights.Kind.BALL -> { c.save(); c.translate(0f, -a); c.rotate(i?.turn ?: 0f); oval(c, 0f, 0f, a, a, 0xFFFF7FA6); path.rewind(); path.addCircle(0f, 0f, a, Path.Direction.CW); c.clipPath(path); art.line.color = 0xFFE0567F.toInt(); art.line.strokeWidth = a * .1f; for (s in -1..1) { c.drawArc(-a * .9f, -a * .8f + s * a * .32f, a * .9f, a * .8f + s * a * .32f, 205f, 130f, false, art.line) }; c.drawArc(-a * .7f, -a * .5f, a * .5f, a * 1.1f, -60f, 120f, false, art.line); oval(c, -a * .35f, -a * .5f, a * .2f, a * .12f, 0x66FFFFFF); c.restore() }
            Weights.Kind.BALLOON -> { c.save(); c.rotate(-tilt); val y = -u * .4f + sin(t * 2.2f) * u * .012f; art.line.color = 0xFF9A8AB5.toInt(); art.line.strokeWidth = u * .012f; c.drawLine(0f, 0f, 0f, y + a * 1.2f, art.line); c.translate(0f, y); oval(c, 0f, 0f, a * 1.15f, a * 1.3f, 0xFFFF5C7C); path.rewind(); path.moveTo(0f, a * 1.2f); path.lineTo(-a * .2f, a * 1.5f); path.lineTo(a * .2f, a * 1.5f); path.close(); c.drawPath(path, art.fill); oval(c, -a * .5f, -a * .6f, a * .2f, a * .32f, 0x80FFFFFF); face(c, a * .05f, a, scared); c.restore(); slab(c, -a * .35f, -h * .35f, a * .35f, 0f, h * .1f, 0xFF7C6BD6) }
            Weights.Kind.HONEY -> { slab(c, -a, -h * .84f, a, 0f, a * .34f, 0xFFFFB531); slab(c, -a * .9f, -h * .98f, a * .9f, -h * .78f, a * .12f, 0xFFFFF1D6); for ((x, d) in DRIPS) slab(c, a * x - a * .15f, -h * .84f, a * x + a * .15f, -h * (.84f - d), a * .15f, 0xFFFFF1D6); face(c, -h * .4f, a * .8f, scared) }
            Weights.Kind.EGG -> if (i?.hatched == true) { val r = a * 1.3f; oval(c, 0f, -r * .95f, r, r * .95f, 0xFFFFD84D); for (s in -1..1 step 2) { oval(c, s * r * .95f, -r * .8f, r * .2f, r * .36f, 0xFFF5BE2E); oval(c, s * r * .35f, 0f, r * .2f, r * .08f, 0xFFFF9440) }; art.line.color = 0xFFF5BE2E.toInt(); art.line.strokeWidth = r * .1f; for (s in -1..1) c.drawLine(0f, -r * 1.85f, s * r * .16f, -r * 2.08f, art.line)
                for (s in -1..1 step 2) { oval(c, s * r * .36f, -r * 1.15f, r * .1f, r * .13f, 0xFF3A2350); oval(c, s * r * .62f, -r * .92f, r * .13f, r * .08f, 0x66FF5F8F) }; path.rewind(); path.moveTo(-r * .16f, -r * 1f); path.lineTo(r * .16f, -r); path.lineTo(0f, -r * .78f); path.close(); art.fill.color = 0xFFFF9440.toInt(); c.drawPath(path, art.fill) }
            else { val shake = if (i != null && i.landed && i.age > Weights.HATCH - 1.2f) sin(t * 40f) * 5f else 0f; c.save(); c.rotate(shake); oval(c, 0f, -h / 2, a, h / 2, 0xFFFFF3E0); oval(c, a * .45f, -h * .75f, a * .16f, a * .16f, 0xFFFFC7D6); oval(c, -a * .55f, -h * .22f, a * .18f, a * .18f, 0xFFBFE3FF); oval(c, a * .6f, -h * .3f, a * .13f, a * .13f, 0xFFC9F0D2); face(c, -h * .5f, a * .85f, scared); if (shake != 0f) { art.line.color = 0xFFB8906A.toInt(); art.line.strokeWidth = a * .07f; path.rewind(); path.moveTo(-a * .5f, -h * .8f); path.lineTo(-a * .2f, -h * .7f); path.lineTo(0f, -h * .86f); path.lineTo(a * .25f, -h * .72f); c.drawPath(path, art.line) }; c.restore() }
            Weights.Kind.SNAIL -> { val r = a * .95f; c.save(); c.translate(0f, -r * .84f); if ((i?.dir ?: -1) > 0) c.scale(-1f, 1f); troupe.draw(c, Cast.SNAIL, r, if (scared) 0f else 1f, 0f, t, 1, true); c.restore() }
        }
    }
    private companion object { val DRIPS = listOf(-.6f to .2f, -.05f to .12f, .5f to .26f) }
}

/** "Weights": Pip tiene una trave sulla testa. Si trascina per scegliere il punto, si lascia per posare. */
@SuppressLint("ViewConstructor")
class WeightsView(ctx: Context, private var level: Int, private val quit: () -> Unit) : Stage(ctx, Game.WEIGHTS.key, quit) {
    private class Look(val high: Int, val low: Int, val far: Int, val near: Int, val floor: Int)
    private val looks = listOf(Look(H(0xFFE9C2), H(0xFFF8EA), H(0xF9D9B0), H(0xF4C58F), H(0xE8AE74)), Look(H(0xBFE4FF), H(0xF1FBFF), H(0xCBE8F5), H(0xA9D8EC), H(0x86C3DD)), Look(H(0xCFE8D8), H(0xF7FBE9), H(0xBCDFC4), H(0x98CFAA), H(0x76BD8E)), Look(H(0xD9CCFA), H(0xFFEAF3), H(0xD6C3F2), H(0xC1A9EA), H(0xA78CDB)))
    private var game = Weights(level); private val book = WeightsBook(ctx); private val pieces = Pieces(art); private val troupe = Troupe(art)
    private val look get() = looks[if (game.endless) game.placed / 10 % 4 else (level - 1) / Weights.WORLD]
    override val text = H(0x3A2350)
    override val score get() = game.placed
    override val lives = -1
    override val skipTouch = true
    private val main = button(true); private val side = button(false)
    init { contentDescription = tr(R.string.x_cd); pip.visibility = INVISIBLE; addView(main); addView(side) }
    private fun button(strong: Boolean) = context.label("", 17f, if (strong) 0xFF1B1310.toInt() else text, true).apply { gravity = android.view.Gravity.CENTER; visibility = GONE; background = tappable(0x22000000, context.dp(28f), round(if (strong) ACCENT else -1, context.dp(28f))) }
    private fun offer(b: android.widget.TextView, name: Int, act: () -> Unit) { b.text = tr(name); b.visibility = VISIBLE; b.setOnClickListener { hush(); act() }; requestLayout() }
    private fun hush() { main.visibility = GONE; side.visibility = GONE }
    fun go(n: Int = level) { level = n; hush(); begin(); play() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (level > 0 && phase == Phase.READY) go() }
    override fun changed() { if (game.endless) return; if (phase == Phase.PAUSED) { offer(main, R.string.sling_again) { go() }; offer(side, R.string.x_map) { quit() } } else if (phase == Phase.PLAY) { if (done) ending() else hush() } }
    private val done get() = game.state == Weights.State.WON || game.state == Weights.State.LOST

    private var aim = 0f; private var held = false; private var shown = 0f; private var known = prefs.getInt("weightsKnown", 0); private var tip = 0; private var tipFor = 0f; private var worried = false; private var stars = 0
    private val sky = Paint(); private var skyFor: Look? = null; private val box = RectF(); private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private var u = 1f; private var floor = 0f; private var top = 0f

    override fun arrange(w: Int, h: Int) {
        seat((w * .4f).toInt()); u = w * .41f; floor = h - safeBottom - h * .1f; top = floor - w * .37f; skyFor = null; troupe.comb(w * .1f); dash.strokeWidth = context.dp(2.5f); dash.pathEffect = DashPathEffect(floatArrayOf(context.dp(1f), context.dp(9f)), 0f)
        val bw = min(context.dp(260), w - context.dp(64)); val bh = context.dp(54); var y = (h * .56f).toInt()
        for (b in listOf(main, side)) { b.measure(MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bh, MeasureSpec.EXACTLY)); b.layout((w - bw) / 2, y, (w + bw) / 2, y + bh); y += bh + context.dp(12) }
    }
    override fun begin() { game = Weights(level); aim = 0f; held = false; shown = 0f; tip = 0; tipFor = 0f; worried = false; pip.mood(PipView.Mood.CALM); pip.settle() }
    private val tilt get() = Math.toDegrees(game.angle.toDouble()).toFloat()
    private val px get() = width / 2f + game.pivot * u
    private fun X(q: Float, up: Float = 0f) = px + (q - game.pivot) * u * cos(game.angle) + (up * u + THICK * u) * sin(game.angle)
    private fun Y(q: Float, up: Float = 0f) = top + (q - game.pivot) * u * sin(game.angle) - (up * u + THICK * u) * cos(game.angle)
    /** Punto della trave sotto al dito. */
    private fun at(x: Float) = ((x - px) / (u * cos(game.angle)) + game.pivot).coerceIn(-game.plan.size + .06f, game.plan.size - .06f)

    override fun touch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (!done) { held = true; aim = at(e.x) }
            MotionEvent.ACTION_MOVE -> if (held) { val was = aim; aim = at(e.x); if ((was * 5).toInt() != (aim * 5).toInt()) buzz(HapticFeedbackConstants.CLOCK_TICK) }
            MotionEvent.ACTION_UP -> if (held) { held = false; if (game.drop(aim)) chime?.hop() }
            MotionEvent.ACTION_CANCEL -> held = false
        }
    }
    override fun update(dt: Float) {
        if (done) shown += dt; tipFor -= dt
        for (e in game.step(dt)) tell(e)
        val k = abs(game.angle) / game.limit; if (k > .6f && !worried) { worried = true; pip.mood(PipView.Mood.WORRIED) } else if (k < .4f && worried && !done) { worried = false; pip.mood(PipView.Mood.CALM) }
        // La prima volta che arriva un pezzo si spiega cosa fa.
        val q = game.current; if (q != null && known shr q.ordinal and 1 == 0) { known = known or (1 shl q.ordinal); prefs.edit().putInt("weightsKnown", known).apply(); tip = when (q) { Weights.Kind.ICE -> R.string.x_ice; Weights.Kind.BALL -> R.string.x_ball; Weights.Kind.BALLOON -> R.string.x_balloon; Weights.Kind.HONEY -> R.string.x_honey; Weights.Kind.EGG -> R.string.x_egg; Weights.Kind.SNAIL -> R.string.x_snail; else -> 0 }; if (tip != 0) tipFor = 6f }
    }
    private fun tell(e: Weights.Event) {
        val i = game.items.lastOrNull(); val x = i?.let { X(it.u, it.base) } ?: px; val y = i?.let { Y(it.u, it.base) } ?: top
        when (e) {
            Weights.Event.LAND -> { burst(x, y, 7, -1, push = .14f, size = .008f, fall = .05f); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Weights.Event.HEAVY -> { burst(x, y, 16, -1, push = .25f, size = .012f, fall = .05f); shake(.7f, .07f); chime?.burp(); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Weights.Event.MELTED -> { chime?.link(6); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Weights.Event.HATCH -> { val b = game.items.lastOrNull { it.hatched && it.age < Weights.HATCH + .2f }; if (b != null) { burst(X(b.u, b.base), Y(b.u, b.base + .15f), 14, H(0xFFF3E0), Bit.PAPER, .3f, .012f) }; shake(.6f, .08f); chime?.yum(); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Weights.Event.BUMP -> chime?.pop()
            Weights.Event.FELL -> { shake(.3f); chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }
            Weights.Event.WARN -> { chime?.link(2); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Weights.Event.GUST -> { shake(.35f); buzz(HapticFeedbackConstants.CONFIRM) }
            Weights.Event.CREAK -> { chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }
            Weights.Event.TICK -> { chime?.link(8 - game.hold.toInt() * 2); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Weights.Event.LEAVE -> chime?.pop()
            Weights.Event.WON -> { stars = game.stars; book.earn(level, stars); party(); chime?.win(); pip.mood(PipView.Mood.HAPPY); pip.cuddle(); buzz(HapticFeedbackConstants.CONFIRM); ending() }
            Weights.Event.LOST -> { shake(1f, .1f); chime?.nope(); buzz(HapticFeedbackConstants.REJECT); pip.mood(PipView.Mood.WORRIED); if (game.endless) end() else ending() }
        }
    }
    private fun ending() {
        if (game.state == Weights.State.WON) { if (level < Weights.COUNT) offer(main, R.string.sling_next) { go(level + 1) } else offer(main, R.string.x_map) { quit() }; offer(side, R.string.sling_again) { go() } }
        else { offer(main, R.string.sling_again) { go() }; offer(side, R.string.x_map) { quit() } }
    }

    // ---- Disegno ----

    private fun danger(k: Float) = if (k < .45f) H(0x3FAE6A) else if (k < .7f) H(0xF2A31B) else H(0xD9532C)
    override fun world(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val l = look; val f = art.fill
        if (skyFor !== l) { skyFor = l; sky.shader = LinearGradient(0f, 0f, 0f, floor, l.high, l.low, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w, h, sky); f.color = 0x66FFFFFF; c.drawCircle(w * .8f, h * .24f, w * .15f, f); f.color = 0x80FFFFFF.toInt(); c.drawCircle(w * .8f, h * .24f, w * .1f, f)
        for (i in 0..3) { val r = w * (.12f + i % 2 * .05f); art.cloud(c, (i * .31f * w + clock * w * (.008f + i % 3 * .004f)) % (w + 3 * r) - r, h * (.2f + (i * 2 % 5) * .07f), r, 0x99FFFFFF.toInt()) }
        f.color = l.far; c.drawCircle(w * .12f, floor + w * .22f, w * .5f, f); c.drawCircle(w * .82f, floor + w * .3f, w * .6f, f); f.color = l.near; c.drawCircle(w * .48f, floor + w * .5f, w * .62f, f); c.drawCircle(w * 1.02f, floor + w * .24f, w * .34f, f)
        f.color = l.floor; c.drawRect(0f, floor - w * .02f, w, h, f); f.color = 0x40FFFFFF; c.drawRect(0f, floor - w * .02f, w, floor - w * .008f, f)
        f.color = 0x221B1030; c.drawOval(px - w * .19f, floor - w * .004f, px + w * .19f, floor + w * .036f, f)
        // Pip si schiaccia un poco sotto al peso.
        val load = game.items.sumOf { if (it.landed) it.mass.toDouble() else 0.0 }.toFloat().coerceIn(0f, 18f) / 18f; val r = w * .155f; val sq = 1 - load * .07f
        c.save(); c.translate(px, floor); c.scale(1 + load * .05f, sq); c.translate(0f, -r * 1.02f); c.rotate(-tilt * .12f); val k = r / (pip.width * .35f); c.scale(k, k); c.translate(-pip.width / 2f, -pip.height / 2f); pip.draw(c); c.restore()
        // Le zampe reggono la trave.
        art.line.color = pip.skin.paw; art.line.strokeWidth = w * .042f; for (s in -1..1 step 2) { val q = game.pivot + s * .24f; c.drawLine(px + s * r * .86f, floor - r * 1.15f, X(q, -THICK * 1.4f), Y(q, -THICK * 1.4f), art.line) }
        c.save(); c.translate(px, top); c.rotate(tilt); c.translate(-game.pivot * u, 0f); val size = game.plan.size * u; val th = THICK * u
        f.color = H(0xA66C45); box.set(-size, -th, size, th * .55f); c.drawRoundRect(box, th * .6f, th * .6f, f); f.color = H(0xD39A6A); box.set(-size, -th, size, 0f); c.drawRoundRect(box, th * .5f, th * .5f, f); f.color = 0x4DFFFFFF; box.set(-size + th * .6f, -th * .86f, size - th * .6f, -th * .64f); c.drawRoundRect(box, th * .1f, th * .1f, f)
        f.color = H(0xA66C45); for (i in -4..4) if (abs(i * .22f) < game.plan.size - .05f) c.drawCircle(i * .22f * u, -th * .3f, th * .1f, f)
        if (game.plan.ends) for (s in -1..1 step 2) { f.color = H(0xFF8FAB); box.set(s * size - th * .55f, -th * 2.5f, s * size + th * .55f, th * .6f); c.drawRoundRect(box, th * .5f, th * .5f, f) }
        val scared = abs(game.angle) / game.limit > .7f
        for (i in game.items) if (i.landed) { c.save(); c.translate(i.u * u, -th - i.base * u); val land = if (i.age < .18f && !i.hatched) sin(i.age / .18f * 3.14f) * .14f else 0f; c.scale(1 + land, 1 - land); pieces.draw(c, i.kind, u, i, clock, tilt, scared); c.restore() }
        c.restore()
        for (i in game.items) if (!i.landed) { c.save(); c.translate(X(i.u, i.base), Y(i.u, i.base) - i.up * u); c.rotate(tilt * (1 - i.up / 1.05f)); pieces.draw(c, i.kind, u, i, clock); c.restore() }
        val q = game.current
        if (q != null && !done && phase == Phase.PLAY) {
            val a = if (held) aim else aim.coerceIn(-game.plan.size + .06f, game.plan.size - .06f); val x = X(a); val y = Y(a); val high = y - 1.05f * u; dash.color = if (held) 0xCC3A2350.toInt() else 0x663A2350; c.drawLine(x, high + u * .04f, x, y, dash)
            f.color = 0x333A2350; c.drawOval(x - q.half * u, y - u * .014f, x + q.half * u, y + u * .014f, f)
            c.save(); c.translate(x, high + if (held) 0f else sin(clock * 3f) * u * .02f); if (!game.ready) c.scale(.7f, .7f); pieces.draw(c, q, u, null, clock); c.restore()
            if (game.endless) { art.line.strokeWidth = context.dp(4f); art.line.color = danger(1 - game.patience); val g = q.half * u + context.dp(12f); box.set(x - g, high - q.tall * u / 2 - g, x + g, high - q.tall * u / 2 + g); c.drawArc(box, -90f, 360f * game.patience.coerceIn(0f, 1f), false, art.line) }
        }
        if (game.warn > 0 || game.blow > 0) {
            val x = w / 2 + game.gust * u * .66f; val come = if (game.warn > 0) min(1f, (1.2f - game.warn) * 4) else min(1f, game.blow * 4); val y = top - u * 1.45f - (1 - come) * u * .3f
            if (game.blow > 0) for (i in 0..5) { val t = (clock * 2.2f + i * .37f) % 1f; art.line.color = ((200 * (1 - t)).toInt() shl 24) or 0xFFFFFF; art.line.strokeWidth = u * .025f; val sx = x + (i % 3 - 1) * u * .13f; c.drawLine(sx, y + u * (.2f + t * .9f), sx, y + u * (.34f + t * .9f), art.line) }
            c.save(); c.translate(x, y); val puff = if (game.blow > 0) 1 + sin(clock * 30) * .03f else 1f; c.scale(come * puff, come * puff); troupe.draw(c, Cast.CLOUD, w * .1f, 0f, 0f, clock); c.restore()
        }
        // Il velo sta sotto ai tasti di fine livello.
        if (!game.endless && done) c.drawColor(((205 * min(1f, shown * 3)).toInt() shl 24) or 0xFFFFFF)
    }

    override fun hud(c: Canvas) {
        if (!game.endless && done) return result(c); if (phase != Phase.PLAY) return
        val w = width.toFloat(); val f = art.fill; type.color = text
        if (!game.endless) { type.textSize = context.dp(15f); c.drawText(tr(R.string.x_goal, level, game.total), w / 2, safeTop + context.dp(78f), type) }
        // I prossimi due pezzi, in alto a sinistra.
        val left = safeLeft + context.dp(16f); val y = safeTop + context.dp(12f)
        if (game.queue.size > 1) { f.color = 0xB3FFFFFF.toInt(); c.drawRoundRect(left, y, left + context.dp(if (game.queue.size > 2) 92f else 52f), y + context.dp(50f), context.dp(16f), context.dp(16f), f); for (i in 1..2) game.queue.getOrNull(i)?.let { c.save(); c.translate(left + context.dp(26f + (i - 1) * 42f), y + context.dp(if (it == Weights.Kind.BALLOON) 46f else 40f)); val q = context.dp(if (i == 1) 112f else 88f); pieces.draw(c, it, if (it == Weights.Kind.BALLOON) q * .85f else q); c.restore() } }
        // L'arco dell'inclinazione.
        val k = (game.angle / game.limit).coerceIn(-1f, 1f); val gx = w / 2; val gy = safeTop + context.dp(150f); val r = context.dp(52f); val l = art.line; box.set(gx - r, gy - r, gx + r, gy + r); l.strokeWidth = context.dp(7f)
        for (s in -1..1 step 2) { l.color = 0x4D3FAE6A; c.drawArc(box, 270f, s * 27f, false, l); l.color = 0x4DF2A31B; c.drawArc(box, 270f + s * 27f, s * 15f, false, l); l.color = 0x4DD9532C; c.drawArc(box, 270f + s * 42f, s * 18f, false, l) }
        l.color = danger(abs(k)); c.drawArc(box, 270f, k * 60f, false, l); val a = Math.toRadians(270.0 + k * 60).toFloat(); f.color = -1; c.drawCircle(gx + cos(a) * r, gy + sin(a) * r, context.dp(8f), f); f.color = danger(abs(k)); c.drawCircle(gx + cos(a) * r, gy + sin(a) * r, context.dp(5f), f)
        type.color = text; type.textSize = context.dp(19f); c.drawText("${abs(tilt).toInt()}°", gx + context.dp(3f), gy - context.dp(14f), type)
        if (game.state == Weights.State.HOLD) { val y0 = gy + context.dp(52f); val t = game.hold / Weights.HOLD; l.color = 0x333A2350; l.strokeWidth = context.dp(6f); val q = context.dp(30f); box.set(gx - q, y0 - q, gx + q, y0 + q); c.drawArc(box, 0f, 360f, false, l); l.color = H(0x3FAE6A); c.drawArc(box, -90f, 360f * (1 - t), false, l); type.textSize = context.dp(28f); c.drawText("${(game.hold + .99f).toInt()}", gx, y0 + context.dp(10f), type) }
        val s = if (game.state == Weights.State.HOLD) R.string.x_hold else if (level == 1 && game.placed == 0) R.string.x_drag else if (tipFor > 0) tip else 0
        if (s != 0) { type.textSize = context.dp(16f); val q = tr(s); while (type.measureText(q) > w - context.dp(56f)) type.textSize *= .94f; val half = type.measureText(q) / 2 + context.dp(16f); val by = height - safeBottom - context.dp(26f); f.color = 0xF2FFFFFF.toInt(); c.drawRoundRect(w / 2 - half, by - context.dp(24f), w / 2 + half, by + context.dp(12f), context.dp(18f), context.dp(18f), f); type.color = text; c.drawText(q, w / 2, by, type) }
    }
    private fun result(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val win = game.state == Weights.State.WON; type.color = text; type.textSize = context.dp(30f); c.drawText(tr(if (win) R.string.x_won else R.string.x_lost), w / 2, h * .3f, type)
        if (win) for (i in 0..2) { val t = ((shown - .2f - i * .22f) / .3f).coerceIn(0f, 1f); val k = context.dp(if (i == 1) 34f else 28f) * if (t < 1) t * (1 + (1 - t) * 1.6f) else 1f; val x = w / 2 + (i - 1) * context.dp(76f); val y = h * .39f; art.fill.color = 0x333A2350; c.drawCircle(x, y, context.dp(8f), art.fill); if (i < stars && k > 0) { c.save(); c.translate(x, y); c.rotate((i - 1) * 9f); art.star(c, k); c.restore() } }
        type.textSize = context.dp(16f); type.color = text
        val note = if (win) tr(R.string.x_peak, (game.peak * game.plan.limit + .5f).toInt()) else if (game.queue.isEmpty() && game.hold < Weights.HOLD) tr(R.string.x_close, String.format(resources.configuration.locales[0], "%.1f", game.hold)) else tr(R.string.x_count, game.placed, game.total)
        c.drawText(note, w / 2, h * if (win) .48f else .36f, type)
    }
    override fun titleY() = safeTop + height * .13f
    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.x_lost), tr(R.string.x_placed, game.placed), if (record) "" else tr(R.string.best, best), tr(R.string.tap_again)).filter { it.isNotEmpty() }
        else listOf(tr(R.string.x_endless), tr(R.string.x_1), tr(R.string.x_2), if (best > 0) tr(R.string.best, best) else "", tr(R.string.tap_play)).filter { it.isNotEmpty() }

    private companion object { const val THICK = .06f; fun H(k: Int) = k or 0xFF000000.toInt() }
}

/** Le stelle prese, livello per livello. */
class WeightsBook(c: Context) {
    private val prefs = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
    private fun all() = (prefs.getString("weightsStars", null) ?: "").padEnd(Weights.COUNT, '0')
    fun stars(level: Int) = all()[level - 1].digitToIntOrNull()?.coerceIn(0, 3) ?: 0
    val total get() = (1..Weights.COUNT).sumOf { stars(it) }
    /** Come nella fionda, si può saltare un livello ma non due. */
    fun open(level: Int) = level <= 2 || stars(level) > 0 || stars(level - 1) > 0 || stars(level - 2) > 0
    fun earn(level: Int, n: Int) { if (level in 1..Weights.COUNT && n > stars(level)) prefs.edit().putString("weightsStars", all().replaceRange(level - 1, level, "$n")).apply() }
}

/** La mappa: quattro capitoli e la resistenza. */
@SuppressLint("ViewConstructor")
class WeightsHome(ctx: Context, play: (Int) -> Unit) : LevelMap(ctx) {
    init {
        val book = WeightsBook(ctx); head(tr(R.string.g_weights), tr(R.string.sling_total, book.total, Weights.COUNT * 3))
        val tips = intArrayOf(R.string.x_tip1, R.string.x_tip2, R.string.x_tip3, R.string.x_tip4)
        for ((w, name) in intArrayOf(R.string.x_w1, R.string.x_w2, R.string.x_w3, R.string.x_w4).withIndex()) world(tr(name), tr(tips[w]), hues[w], w * Weights.WORLD + 1, Weights.WORLD, 3, book::stars, book::open, { tr(R.string.level, it) }, play)
        val best = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE).getInt(Game.WEIGHTS.key, 0)
        card(tr(R.string.x_endless), tr(R.string.x_endless_how), if (best > 0) "$best" else null) { play(0) }
    }
}

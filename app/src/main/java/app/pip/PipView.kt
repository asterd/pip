package app.pip

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pip: un cucciolo tondo, con quattro aspetti a scelta, che sbuca da dietro il bordo della scheda e ci si appoggia con le zampe.
 * Tutto è disegnato su Canvas; l'animazione gira solo mentre la vista è visibile.
 */
class PipView(ctx: Context, private val perched: Boolean = true, skin: Skin = Skin.current(ctx), outfit: Outfit? = Outfit.current(ctx), still: Boolean = false) : View(ctx) {
    var outfit = outfit
        set(v) { field = v; invalidate() }
    var skin = skin
        set(v) { field = v; if (width > 0) dress(); squash.kick(-5f); ears.kick(8f); invalidate() }
    /** Per la linguetta: il viso è girato verso l'interno dello schermo. */
    var peek = 0f
    enum class Mood { CALM, READING, HAPPY, PUZZLED, SLEEPY, WORRIED, LISTENING }

    private class Spring(var x: Float, val stiffness: Float = 210f, val damping: Float = 19f) {
        var target = x; private var v = 0f
        fun step(dt: Float) { v += ((target - x) * stiffness - v * damping) * dt; x += v * dt }
        fun kick(s: Float) { v = (v + s).coerceIn(-12f, 12f) }
        fun snap() { x = target; v = 0f }
    }

    private val rise = Spring(0f, 170f, 15f)
    private val lookX = Spring(0f); private val lookY = Spring(0f)
    private val tilt = Spring(0f); private val squash = Spring(0f, 260f, 13f)
    private val smile = Spring(0f, 300f, 26f); private val brow = Spring(0f)
    private val wave = Spring(0f, 160f, 17f); private val ears = Spring(0f, 190f, 9f)
    private val springs = listOf(rise, lookX, lookY, tilt, squash, smile, brow, wave, ears)

    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paw = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pawShade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A1712.toInt() }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2A1712.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFFFFF.toInt() }
    private val fur = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF9763.toInt() }
    private val pink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFC9B8.toInt() }
    private val cheek = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x80FF4F6D.toInt() }
    private val tongue = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF7088.toInt() }
    private val heart = Paint(Paint.ANTI_ALIAS_FLAG)
    private val flat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private var furBack: Bitmap? = null; private var furFront: Bitmap? = null
    private val path = Path()
    private val shape = Path()

    private val animated = ValueAnimator.areAnimatorsEnabled() && !still
    private var last = 0L; private var time = 0f; private var moodUntil = 0f
    private var waveUntil = 0f; private var heartsAt = -9f
    private var base = Mood.CALM
    private var shown = Mood.CALM; private var yawnAt = -9f; private var petUntil = 0f

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; if (!perched) rise.x = 1f; rise.target = 1f }

    fun mood(m: Mood) { if (m != Mood.CALM) rest(); base = m; if (m != Mood.CALM) moodUntil = 0f; if (time >= moodUntil) apply(m) }
    /** Espressione breve, poi torna a quella di fondo. */
    fun react(m: Mood, seconds: Float = 1.3f) { rest(); apply(m); moodUntil = time + seconds; squash.kick(if (m == Mood.HAPPY) -5f else 2f); invalidate() }
    /** Una carezza: ride, saltella e lascia andare qualche cuore. */
    fun cuddle() { heartsAt = time; ears.kick(9f); react(Mood.HAPPY, 1.6f); squash.kick(-4f) }
    fun wave() { if (animated) { wave.target = 1f; waveUntil = time + 1.5f; invalidate() } }
    fun lookAt(x: Float) { lookX.target = x.coerceIn(-1f, 1f); invalidate() }
    fun leave() { rest(); rise.target = 0f; invalidate() }
    fun settle() { springs.forEach { it.snap() }; invalidate() }

    /** Carezza continua: fa le fusa. */
    fun pet() {
        petUntil = time + .5f
        if (time - heartsAt > 1f) heartsAt = time
        apply(Mood.HAPPY); moodUntil = time + 1f
    }
    /** Volume della voce mentre ascolta: le orecchie vibrano. */
    fun hear(rms: Float) { if (rms > 2f) { ears.kick(min(rms, 10f) * .25f); squash.kick(min(rms, 10f) * .06f) } }
    // ---- Scenette ----

    enum class Act(val seconds: Float) { HOP(1.5f), WALK(4.4f), PEEK(3.4f), FLIP(1.1f), TYPE(4.2f), SNACK(3f), JUGGLE(4.2f), STRETCH(2.2f), DANCE(4.6f), BUBBLE(3.6f), BUTTERFLY(5.2f), YARN(4.4f), STAR(3.4f) }
    private var act: Act? = null; private var actAt = 0f; private var before: Act? = null
    private val props by lazy { Art() }
    // Posa del momento, in raggi: spostamento, altezza, rotazione, allungamento, zampe.
    private var ax = 0f; private var ay = 0f; private var turn = 0f; private var tall = 0f
    private var leftPaw = 0f; private var rightPaw = 0f; private var close = 0f

    /** Comincia una scenetta, a caso se non è indicata. Solo dal bordo della scheda e se Pip è tranquillo. */
    fun act(which: Act? = null) {
        if (!animated || !perched || rise.target < 1f && act == null) return
        if (shown == Mood.SLEEPY) { yawn(); return }
        if (which == null && (act != null || shown != Mood.CALM)) return
        // Le cuffie non stanno sopra a un cappello.
        val a = which ?: Act.entries.filter { it != before && it != Act.FLIP && (it != Act.DANCE || outfit == null) }.random()
        act = a; before = a; actAt = time; rise.target = 1f; if (a == Act.STRETCH) yawnAt = time + .3f
        invalidate()
    }
    /** Interrompe la scenetta: succede appena si scrive, si parla o si tocca Pip. */
    private fun rest() { if (act != null) { if (act == Act.PEEK) rise.target = 1f; act = null; lookX.target = 0f; lookY.target = 0f } }

    private fun ramp(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    private fun arc(t: Float) = if (t in 0f..1f) 4 * t * (1 - t) else 0f

    private fun pose(dt: Float) {
        ay = 0f; turn = 0f; tall = 0f; leftPaw = 0f; rightPaw = 0f; close = 0f
        var goal = 0f; var quick = 14f; val a = act; val t = time - actAt
        if (a != null) when (a) {
            Act.HOP -> { ay = maxOf(arc(t / .5f) * .42f, arc((t - .62f) / .5f) * .62f); tall = if (ay > .02f) ay * .16f else -.10f * arc((t - .5f) / .14f) - .10f * arc((t - 1.12f) / .2f); if (ay > .3f) lookY.target = -.5f else lookY.target = 0f }
            Act.WALK -> {
                // Esce dal bordo sinistro e torna con una fragola, che poi mangia.
                val out = ramp(t, .2f, 1.5f); val back = ramp(t, 2.3f, 3.9f); goal = -3.6f * (out - back); quick = 60f
                val moving = t in .2f..1.5f || t in 2.3f..3.9f
                if (moving) { val s = sin(t * 15f); ay = abs(s) * .09f; turn = s * 4f; leftPaw = maxOf(0f, s) * .2f; rightPaw = maxOf(0f, -s) * .2f }
                lookX.target = if (t < 1.9f) -1f else if (t < 3.9f) .9f else 0f
            }
            Act.PEEK -> { rise.target = if (t < .9f) 0f else if (t < 2.3f) .77f else 1f; lookX.target = if (t in 1.1f..1.6f) -1f else if (t in 1.6f..2.2f) 1f else 0f; goal = if (t in .5f..2.4f) .3f else 0f }
            Act.FLIP -> { val k = t / .85f; ay = arc(k) * 1.0f; turn = 360f * ramp(t, .06f, .8f); tall = if (k > 1f) -.14f * arc((t - .85f) / .22f) else 0f }
            Act.TYPE -> { val on = t in .5f..3.7f; lookY.target = .9f; lookX.target = sin(t * 2.4f) * .5f; close = .1f * ramp(t, .1f, .5f); if (on && t % 1.5f < 1.15f) { leftPaw = maxOf(0f, sin(t * 26f)) * .13f; rightPaw = maxOf(0f, sin(t * 26f + 2.4f)) * .13f } }
            Act.SNACK -> { close = .34f * ramp(t, 0f, .3f) * (1 - ramp(t, 2.5f, 2.8f)); leftPaw = close * .55f; rightPaw = close * .55f; if (t < 2.4f) tall = sin(t * 17f) * .035f; lookY.target = .7f }
            Act.JUGGLE -> { val s = sin(t * 5.6f); leftPaw = .1f + .14f * maxOf(0f, s); rightPaw = .1f + .14f * maxOf(0f, -s); lookX.target = s * .7f; lookY.target = -.9f }
            Act.STRETCH -> { val k = ramp(t, 0f, .7f) * (1 - ramp(t, 1.6f, 2.1f)); tall = .15f * k; leftPaw = .62f * k; rightPaw = .62f * k; turn = sin(t * 3f) * 4f * k }
            Act.DANCE -> { val s = sin(t * 7f); goal = s * .16f; quick = 40f; turn = s * 7f; ay = abs(s) * .08f; leftPaw = maxOf(0f, s) * .5f; rightPaw = maxOf(0f, -s) * .5f; lookX.target = s * .5f }
            // La farfalla gira, si posa sul naso e riparte: gli occhi la seguono, poi si incrociano.
            Act.BUTTERFLY -> { val (bx, by) = wings(t); val on = t in 2f..3.6f; lookX.target = if (on) 0f else bx.coerceIn(-1f, 1f); lookY.target = if (on) .35f else -.6f * by; if (on) tall = -.03f; if (t in 3.6f..3.9f) tall = .06f }
            Act.YARN -> { val s = roll(t); lookX.target = s; lookY.target = .7f; leftPaw = .3f * maxOf(0f, -s - .6f) / .4f; rightPaw = .3f * maxOf(0f, s - .6f) / .4f; turn = s * 4f; goal = s * .1f }
            Act.STAR -> { val k = ramp(t, .2f, 1.3f); lookY.target = if (t < 1.3f) -1f + k * .9f else .5f; lookX.target = if (t < 1.3f) .7f * (1 - k) else 0f; val h = ramp(t, .8f, 1.3f) * (1 - ramp(t, 2.9f, 3.3f)); leftPaw = .5f * h; rightPaw = .5f * h; ay = .3f * arc((t - 1f) / .45f) }
            Act.BUBBLE -> { lookY.target = if (t < 1.8f) .2f else -.9f; tall = if (t < 1.7f) sin(t * 6f) * .03f else 0f }
        }
        ax += (goal - ax) * min(1f, dt * quick)
        if (a != null && t >= a.seconds) {
            rest()
            when (a) { Act.WALK -> act(Act.SNACK); Act.SNACK -> { heartsAt = time; apply(Mood.HAPPY); moodUntil = time + 1.2f }; Act.JUGGLE, Act.FLIP, Act.STAR, Act.BUTTERFLY -> { apply(Mood.HAPPY); moodUntil = time + .9f }; else -> {} }
        }
    }

    /** Dov'è la farfalla, in raggi dal naso. */
    private fun wings(t: Float): Pair<Float, Float> { val far = 1 - ramp(t, 1.1f, 2f) + ramp(t, 3.6f, 5f) * 1.6f; return Pair((sin(t * 2.6f) * 1.1f + (if (t > 3.6f) t - 3.6f else 0f)) * far, (.75f + sin(t * 5f) * .16f) * far) }
    /** Il gomitolo da una zampa all'altra. */
    private fun roll(t: Float) = sin(t * 3.4f) * ramp(t, 0f, .5f) * (1 - ramp(t, 3.8f, 4.3f))

    /** Oggetti di scena davanti al muso; [x] e [line] sono centro e bordo della scheda. */
    private fun stage(c: Canvas, x: Float, line: Float, r: Float) {
        val a = act ?: return; val t = time - actAt
        fun at(px: Float, py: Float, turn: Float = 0f, draw: () -> Unit) { c.save(); c.translate(px, py); c.rotate(turn); draw(); c.restore() }
        when (a) {
            Act.WALK -> if (t > 2f) at(x + r * .1f, line - r * .3f - ay * r, turn * 2) { props.berry(c, r * .26f) }
            Act.SNACK -> { val left = 1f - (t / .8f).toInt() * .3f; if (t < 2.4f) at(x, line - r * .32f + sin(t * 17f) * r * .02f) { props.berry(c, r * .27f * left) }
                props.fill.color = 0xFFF0405A.toInt(); if (t in .8f..2.6f) for (i in 0..3) { val k = (t * 1.25f + i * .25f) % 1f; c.drawCircle(x + (i - 1.5f) * r * .2f * (1 + k), line - r * .3f + k * k * r * .3f, r * .025f * (1 - k), props.fill) } }
            Act.JUGGLE -> { val fade = ramp(t, 0f, .25f) * (1 - ramp(t, 3.9f, 4.2f)); for (i in 0..2) { val q = t * .9f + i / 3f; val k = q % 1f; val s = if (q.toInt() % 2 == 0) 1 else -1; at(x + s * r * .72f * (2 * k - 1), line - r * .3f - 4 * k * (1 - k) * r * 1.75f, k * 360f * s) { props.berry(c, r * .17f * fade) } } }
            Act.TYPE -> {
                val up = ramp(t, 0f, .4f) * (1 - ramp(t, 3.8f, 4.2f)); val h = r * .46f * up; val w = r * .56f; val f = props.fill
                c.save(); c.clipRect(x - r * 2, line - r * 2, x + r * 2, line + r * .1f)
                f.color = 0xFFC9D2E0.toInt(); c.drawRoundRect(x - w, line - h, x + w, line + r * .2f, r * .09f, r * .09f, f)
                f.color = 0xFFE8EDF5.toInt(); c.drawRoundRect(x - w * .94f, line - h + r * .035f, x + w * .94f, line + r * .2f, r * .07f, r * .07f, f)
                if (up > .8f) props.heart(c, x, line - h * .48f, r * .085f, 0xFFFF7440.toInt())
                f.color = 0xFFAEB9CB.toInt(); c.drawRoundRect(x - w * 1.12f, line - r * .05f * up, x + w * 1.12f, line + r * .05f * up, r * .05f, r * .05f, f); c.restore()
                // Idee che volano via mentre scrive.
                if (t in .8f..4f) for (i in 0..2) { val k = (t * .55f + i / 3f) % 1f; f.color = ((200 * sin(k * PI.toFloat())).toInt() shl 24) or 0xFFFFFF; val px = x + (i - 1) * r * .42f + sin(k * 5 + i) * r * .08f; val py = line - r * (.62f + k * 1.3f); c.drawRoundRect(px - r * .1f, py - r * .025f, px + r * (if (i == 1) .02f else .1f), py + r * .025f, r * .025f, r * .025f, f) }
            }
            Act.DANCE -> for (i in 0..2) { val k = (t * .5f + i / 3f) % 1f; val s = if (i % 2 == 0) 1 else -1; val px = x + s * r * (.95f + k * .25f); val py = line - r * (.7f + k * 1.1f)
                val col = ((255 * sin(k * PI.toFloat())).toInt() shl 24) or 0xFFD25A; props.fill.color = col; c.drawOval(px - r * .09f, py - r * .06f, px + r * .07f, py + r * .06f, props.fill); props.line.color = col; props.line.strokeWidth = r * .035f; c.drawLine(px + r * .055f, py, px + r * .055f, py - r * .27f, props.line); c.drawLine(px + r * .055f, py - r * .27f, px + r * .16f, py - r * .2f, props.line) }
            Act.BUBBLE -> { val grow = ramp(t, .2f, 1.7f); val go = ramp(t, 1.8f, 3.3f); if (t < 3.3f) at(x + sin(t * 3f) * r * .12f * go, line - r * (.5f + grow * .3f + go * 1.35f)) { props.bubble(c, r * (.06f + .42f * grow)) }
                else for (i in 0..6) { val g = i * .9f; val k = (t - 3.3f) / .3f; props.fill.color = ((255 * (1 - k)).toInt().coerceIn(0, 255) shl 24) or 0xBFEFFF; c.drawCircle(x + cos(g) * r * (.3f + k * .4f), line - r * 2.15f + sin(g) * r * (.3f + k * .4f), r * .04f, props.fill) } }
            Act.BUTTERFLY -> { val (bx, by) = wings(t); val on = t in 2f..3.6f; val fade = ramp(t, 0f, .3f) * (1 - ramp(t, 4.7f, 5.2f)); val open = .3f + .7f * abs(sin(t * if (on) 3f else 15f)); at(x + bx * r, line - r * (.62f + by), if (on) 0f else sin(t * 4f) * 14f) {
                for (s in intArrayOf(-1, 1)) { val f = props.fill; f.color = ((255 * fade).toInt() shl 24) or 0x8E7BEF; c.drawOval(if (s < 0) -r * .3f * open else 0f, -r * .24f, if (s < 0) 0f else r * .3f * open, r * .02f, f); f.color = ((255 * fade).toInt() shl 24) or 0xC3B6FF; c.drawOval(if (s < 0) -r * .22f * open else 0f, -r * .02f, if (s < 0) 0f else r * .22f * open, r * .17f, f) }
                props.fill.color = ((255 * fade).toInt() shl 24) or 0x3A2A55; c.drawRoundRect(-r * .025f, -r * .15f, r * .025f, r * .12f, r * .025f, r * .025f, props.fill) } }
            Act.YARN -> { val s = roll(t); val k = ramp(t, 0f, .3f) * (1 - ramp(t, 4.1f, 4.4f)); at(x + s * r * .85f, line - r * .17f * k, s * 230f) { props.fill.color = 0xFF5CC4B4.toInt(); c.drawCircle(0f, 0f, r * .2f * k, props.fill); props.line.color = 0xFFBDEFE6.toInt(); props.line.strokeWidth = r * .025f; for (i in -1..1) c.drawArc(-r * .17f * k, -r * (.17f + i * .06f) * k, r * .17f * k, r * (.17f - i * .06f) * k, 200f, 140f, false, props.line) } }
            Act.STAR -> { val k = ramp(t, .2f, 1.3f); val gone = 1 - ramp(t, 3f, 3.4f); val px = x + (1 - k) * r * 1.5f; val py = line - r * (.42f + (1 - k) * 1.9f)
                if (t < 1.4f) for (i in 1..5) { props.fill.color = ((130 * (1 - i / 6f)).toInt() shl 24) or 0xFFE68A; c.drawCircle(px + i * r * .11f * (1 - k), py - i * r * .14f * (1 - k), r * .07f * (1 - i / 7f), props.fill) }
                at(px, py, k * 288f + sin(t * 5f) * 6f) { props.star(c, r * .27f * gone * (1 + .1f * sin(t * 8f))) } }
            else -> {}
        }
    }

    /** Cuffie per ballare, appoggiate alla testa. */
    private fun headphones(c: Canvas, r: Float) {
        val k = ramp(time - actAt, 0f, .3f); props.line.color = 0xFF3A4152.toInt(); props.line.strokeWidth = r * .1f * k
        c.drawArc(-r * 1.0f, -r * 1.08f, r * 1.0f, r * .8f, 195f, 150f, false, props.line)
        for (s in -1..1 step 2) { props.fill.color = 0xFF3A4152.toInt(); c.drawRoundRect(s * r * 1.02f - r * .15f * k, -r * .42f, s * r * 1.02f + r * .15f * k, r * .12f, r * .14f, r * .14f, props.fill); props.fill.color = ACCENT; c.drawCircle(s * r * 1.02f, -r * .15f, r * .07f * k, props.fill) }
    }

    /** Un passo dell'animazione; separato dal disegno per poterla provare fotogramma per fotogramma. */
    fun advance(dt: Float) {
        time += dt
        if (waveUntil > 0 && time >= waveUntil) { waveUntil = 0f; wave.target = 0f }
        pose(dt)
        repeat(4) { springs.forEach { it.step(dt / 4) } }
        if (moodUntil > 0 && time >= moodUntil) { moodUntil = 0f; apply(base) }
    }

    fun yawn() { if (animated) { yawnAt = time; invalidate() } }

    private fun apply(m: Mood) {
        shown = m
        smile.target = if (m == Mood.HAPPY) 1f else 0f
        brow.target = if (m == Mood.PUZZLED) 1f else 0f
        tilt.target = when (m) { Mood.PUZZLED -> 9f; Mood.SLEEPY -> 6f; else -> 0f }
        lookY.target = when (m) { Mood.READING -> 1f; Mood.SLEEPY -> .6f; Mood.LISTENING -> -.7f; else -> 0f }
        ears.target = if (m == Mood.LISTENING) .8f else 0f
        if (m != Mood.READING) lookX.target = 0f
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = dress()

    private fun dress() {
        val r = radius(); val y = baseline()
        body.shader = LinearGradient(0f, -r, 0f, r, skin.top, skin.bottom, Shader.TileMode.CLAMP)
        shine.shader = RadialGradient(-r * .35f, -r * .55f, r * .8f, if (skin == Skin.MONKEY) 0x30FFFFFF else 0x59FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        paw.shader = LinearGradient(0f, y - r * .2f, 0f, y + r * .3f, skin.top, skin.paw, Shader.TileMode.CLAMP)
        fur.color = if (skin == Skin.CUB) 0xFFFF9763.toInt() else skin.paw
        pink.color = if (skin == Skin.MONKEY) SKIN_TONE else 0xFFFFC9B8.toInt()
        if (skin == Skin.FLUFF) { furBack = comb(r, true); furFront = comb(r, false) } else { furBack = null; furFront = null }
    }

    /** Il pelo si pettina una volta sola in un'immagine: disegnarlo a ogni fotogramma sarebbe pesante. */
    private fun comb(r: Float, back: Boolean): Bitmap {
        val size = (r * 3f).toInt().coerceAtLeast(1); val m = size / 2f
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val rnd = Random(if (back) 3 else 7)
        val hair = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        val lock = Path()
        c.translate(m, m)
        fun tuft(x: Float, y: Float, len: Float, tone: Float) {
            val d = sqrt(x * x + y * y).coerceAtLeast(.01f)
            // Verso l'esterno, con la punta che ricade un po'.
            val dx = x / d; val dy = y / d
            val bend = (rnd.nextFloat() - .5f) * .7f
            val ex = x + (dx - dy * bend) * len; val ey = y + (dy + dx * bend) * len + len * .28f
            lock.rewind(); lock.moveTo(x, y); lock.quadTo(x + dx * len * .6f, y + dy * len * .6f, ex, ey)
            hair.color = blend(skin.bottom, skin.top, tone.coerceIn(0f, 1f))
            hair.strokeWidth = r * (.035f + rnd.nextFloat() * .035f)
            c.drawPath(lock, hair)
        }
        if (back) {
            for (side in intArrayOf(-1, 1)) repeat(90) {
                val a = rnd.nextFloat() * 2 * PI.toFloat(); val k = r * .24f * sqrt(rnd.nextFloat())
                val cx = side * r * .62f; val cy = -r * .74f
                hair.color = blend(skin.bottom, skin.top, .3f + rnd.nextFloat() * .6f); hair.strokeWidth = r * .05f
                c.drawLine(cx + cos(a) * k, cy + sin(a) * k, cx + cos(a) * (k + r * .12f), cy + sin(a) * (k + r * .12f), hair)
            }
            repeat(420) {
                val a = rnd.nextFloat() * 2 * PI.toFloat(); val y = sin(a) * r * .9f
                tuft(cos(a) * r * .97f, y, r * (.14f + rnd.nextFloat() * .14f), .5f - y / r * .45f + (rnd.nextFloat() - .5f) * .3f)
            }
        } else {
            // Dal bordo verso il centro, così ogni ciocca copre la radice di quella più esterna.
            val roots = List(1100) { val a = rnd.nextFloat() * 2 * PI.toFloat(); val k = sqrt(rnd.nextFloat()) * .95f; a to k }.sortedByDescending { it.second }
            for ((a, k) in roots) {
                val x = cos(a) * r * k * 1.02f; val y = sin(a) * r * k * .94f
                tuft(x, y, r * (.10f + rnd.nextFloat() * .10f), .55f - y / r * .45f + (rnd.nextFloat() - .5f) * .4f)
            }
        }
        return out
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * t).toInt() shl s
        return (255 shl 24) or ch(16) or ch(8) or ch(0)
    }

    private fun radius() = min(width * .40f, height * (if (perched) .40f else .35f))
    /** Bordo superiore della scheda, in coordinate della vista. */
    private fun baseline() = height - radius() * .36f

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        if (animated) {
            advance(if (last == 0L) .016f else min((now - last) / 1e9f, .05f))
        } else springs.forEach { it.snap() }
        last = now

        val r = radius(); val cx = width / 2f + ax * r; val line = baseline()
        val breath = if (animated) sin(time * 2.1f) * .012f else 0f
        c.save()
        if (perched) c.clipRect(-width * 3f, -height * 2f, width * 3f, line)
        val rest = if (perched) line - r * .62f else height / 2f
        c.translate(cx, rest + (1f - rise.x) * r * 1.9f - ay * r)
        if (time < petUntil) c.translate(sin(time * 90f) * r * .012f, 0f)
        c.rotate(tilt.x + turn)
        val s = squash.x * .1f + breath + tall
        // In aria si vedono i piedini.
        if (ay > .1f) for (side in intArrayOf(-1, 1)) { flat.color = skin.paw; c.drawOval(side * r * .36f - r * .22f, r * .8f, side * r * .36f + r * .22f, r * 1.08f, flat) }
        c.scale(1f - s, 1f + s, 0f, r)
        when (skin) {
            Skin.CUB -> if (outfit != Outfit.BUNNY) ears(c, r, .66f, -.72f, .29f)
            Skin.MONKEY -> { ears(c, r, 1.02f, -.06f, .33f); if (outfit == null || outfit == Outfit.SHADES) quiff(c, r) }
            Skin.BOT -> antenna(c, r, outfit == null || outfit == Outfit.SHADES)
            Skin.FLUFF -> furBack?.let { c.save(); c.rotate(ears.x * 3f + sin(time * 1.4f) * 1.2f); c.drawBitmap(it, -it.width / 2f, -it.height / 2f, smooth); c.restore() }
        }
        if (outfit == Outfit.BUNNY) longEars(c, r)
        blob(r); c.drawPath(path, body)
        furFront?.let { c.drawBitmap(it, -it.width / 2f, -it.height / 2f, smooth) }
        c.drawPath(path, shine)
        face(c, r)
        wear(c, r)
        if (act == Act.DANCE) headphones(c, r)
        c.restore()
        if (perched) stage(c, cx, line, r)

        if (perched) {
            // Nella capriola le zampe si staccano dal bordo.
            val out = ((rise.x - .55f) / .45f).coerceIn(0f, 1f) * if (act == Act.FLIP) (1 - ay * 4f).coerceIn(0f, 1f) else 1f
            if (out > 0f) for (side in intArrayOf(-1, 1)) {
                val up = if (side > 0) wave.x.coerceIn(0f, 1.1f) else 0f
                val px = cx + side * r * (.62f - close + .55f * up); val w = r * .17f * out
                val top = line - r * .13f * out - up * r * .72f - (ay + if (side < 0) leftPaw else rightPaw) * r; val h = r * .37f * out
                c.save()
                c.rotate(up * (14f + 20f * sin(time * 13f)), px, top + h)
                c.drawRoundRect(px - w, top + r * .05f, px + w, top + h + r * .05f, w, w, pawShade)
                c.translate(0f, top - (line - r * .13f * out))
                c.drawRoundRect(px - w, line - r * .13f * out, px + w, line - r * .13f * out + h, w, w, paw)
                c.restore()
            }
        }
        hearts(c, cx, r)
        if (shown == Mood.SLEEPY && !yawning()) snore(c, cx, r)
        if (animated && isShown) postInvalidateOnAnimation()
    }

    /** Cerchio leggermente irregolare che ondeggia piano. */
    private fun blob(r: Float) {
        path.rewind()
        val n = 48
        for (i in 0..n) {
            val a = (i * 2 * PI / n).toFloat()
            val k = r * (1f + .014f * sin(a * 3 + time * 1.3f) + .010f * cos(a * 2 - time * .9f))
            val x = cos(a) * k * 1.06f; val y = sin(a) * k * .96f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun ears(c: Canvas, r: Float, x: Float, y: Float, size: Float) {
        val twitch = if (animated && time % 5.7f > 5.4f) sin(time * 40f) * 5f else 0f
        for (side in intArrayOf(-1, 1)) {
            c.save()
            c.rotate(side * (ears.x * 14f - brow.x * side * 9f) + if (side > 0) twitch else 0f, side * r * x * .75f, r * y * .7f)
            c.drawCircle(side * r * x, r * y, r * size, fur)
            c.drawCircle(side * r * (x + .01f), r * (y - .01f), r * size * .56f, pink)
            c.restore()
        }
    }

    private fun longEars(c: Canvas, r: Float) {
        for (side in intArrayOf(-1, 1)) {
            c.save(); c.translate(side * r * .34f, -r * .78f); c.rotate(side * (13f + ears.x * 10f) + sin(time * 1.3f + side) * 2f)
            flat.color = blend(skin.bottom, skin.top, .75f); c.drawOval(-r * .17f, -r * .64f, r * .17f, r * .2f, flat)
            flat.color = 0xFFFFB9C6.toInt(); c.drawOval(-r * .085f, -r * .53f, r * .085f, r * .1f, flat)
            c.restore()
        }
    }

    /** Accessorio della festa, appoggiato sulla testa. */
    private fun wear(c: Canvas, r: Float) {
        val sway = ears.x * r * .08f + sin(time * 1.5f) * r * .02f
        when (outfit) {
            Outfit.SANTA -> {
                flat.color = 0xFFE0353F.toInt()
                shape.rewind(); shape.moveTo(-r * .66f, -r * .66f); shape.cubicTo(-r * .5f, -r * 1.35f, r * .2f, -r * 1.55f, r * .74f + sway, -r * 1.08f)
                shape.cubicTo(r * .5f, -r * 1.12f, r * .5f, -r * .9f, r * .62f, -r * .66f); shape.close(); c.drawPath(shape, flat)
                flat.color = 0x22000000
                shape.rewind(); shape.moveTo(r * .1f, -r * 1.2f); shape.cubicTo(r * .3f, -r * 1.2f, r * .45f, -r * 1.05f, r * .62f, -r * .66f); shape.lineTo(r * .3f, -r * .7f); shape.close(); c.drawPath(shape, flat)
                stroke.color = 0xFFF6F3EE.toInt(); stroke.strokeWidth = r * .23f
                shape.rewind(); shape.moveTo(-r * .66f, -r * .63f); shape.quadTo(0f, -r * .88f, r * .66f, -r * .63f); c.drawPath(shape, stroke)
                flat.color = 0xFFF6F3EE.toInt(); c.drawCircle(r * .78f + sway, -r * 1.04f, r * .15f, flat)
            }
            Outfit.PARTY, Outfit.WITCH -> {
                val witch = outfit == Outfit.WITCH
                c.save(); c.rotate(if (witch) -4f else 9f, 0f, -r * .8f)
                if (witch) { flat.color = 0xFF3A2A55.toInt(); c.drawOval(-r * .84f, -r * .90f, r * .84f, -r * .60f, flat) }
                val w = if (witch) .46f else .36f; val tip = (if (witch) .14f else 0f) * r + sway
                flat.color = if (witch) 0xFF4B3770.toInt() else 0xFF3C7BE8.toInt()
                shape.rewind(); shape.moveTo(-r * w, -r * .78f); shape.lineTo(tip, -r * if (witch) 1.43f else 1.32f); shape.lineTo(r * w, -r * .78f); shape.quadTo(0f, -r * .68f, -r * w, -r * .78f); shape.close(); c.drawPath(shape, flat)
                c.save(); c.clipPath(shape)
                if (witch) { flat.color = 0xFFFF8A2B.toInt(); c.drawRect(-r, -r * .93f, r, -r * .80f, flat); flat.color = 0xFFFFD25A.toInt(); c.drawRect(-r * .09f, -r * .95f, r * .09f, -r * .78f, flat) }
                else { flat.color = 0xFFFFD25A.toInt(); for (i in 0..5) c.drawCircle((if (i % 2 == 0) -.12f else .13f) * r, -r * (.80f + i * .11f), r * .055f, flat) }
                c.restore()
                if (!witch) { flat.color = 0xFFFF5C7A.toInt(); c.drawCircle(tip, -r * 1.31f, r * .12f, flat) }
                c.restore()
            }
            Outfit.HEARTS -> for (side in intArrayOf(-1, 1)) {
                val x = side * r * .46f + sway; val y = -r * 1.2f
                stroke.color = 0xFFD9375A.toInt(); stroke.strokeWidth = r * .05f; c.drawLine(side * r * .32f, -r * .86f, x, y, stroke)
                heart.color = 0xFFFF5C7A.toInt(); love(c, x, y - r * .06f, r * .17f)
            }
            Outfit.SHADES -> {
                c.save(); c.translate(0f, -r * .62f); c.rotate(-4f)
                flat.color = 0xFF20242E.toInt()
                for (side in intArrayOf(-1, 1)) c.drawRoundRect(side * r * .32f - r * .27f, -r * .15f, side * r * .32f + r * .27f, r * .15f, r * .13f, r * .13f, flat)
                stroke.color = 0xFF20242E.toInt(); stroke.strokeWidth = r * .07f; c.drawLine(-r * .1f, -r * .05f, r * .1f, -r * .05f, stroke)
                stroke.color = 0x66FFFFFF; stroke.strokeWidth = r * .05f
                for (side in intArrayOf(-1, 1)) c.drawLine(side * r * .32f - r * .12f, r * .03f, side * r * .32f - r * .02f, -r * .07f, stroke)
                c.restore()
            }
            Outfit.FLOWER -> { c.save(); c.translate(r * .5f + sway, -r * .8f); c.rotate(sin(time * 1.1f) * 7f)
                flat.color = 0xFFFFF7F0.toInt(); for (i in 0 until 6) { c.save(); c.rotate(i * 60f); c.drawOval(-r * .1f, -r * .34f, r * .1f, -r * .06f, flat); c.restore() }
                flat.color = 0xFFFFC233.toInt(); c.drawCircle(0f, 0f, r * .11f, flat); c.restore() }
            Outfit.BOW -> { c.save(); c.translate(-r * .42f + sway, -r * .82f); c.rotate(-16f)
                for (side in intArrayOf(-1, 1)) { flat.color = 0xFFF0527F.toInt(); shape.rewind(); shape.moveTo(0f, 0f); shape.cubicTo(side * r * .16f, -r * .3f, side * r * .46f, -r * .26f, side * r * .42f, 0f); shape.cubicTo(side * r * .46f, r * .26f, side * r * .16f, r * .3f, 0f, 0f); shape.close(); c.drawPath(shape, flat)
                    flat.color = 0x26000000; c.drawOval(side * r * .23f - r * .1f, -r * .05f, side * r * .23f + r * .1f, r * .05f, flat) }
                flat.color = 0xFFD23A68.toInt(); c.drawRoundRect(-r * .09f, -r * .11f, r * .09f, r * .11f, r * .06f, r * .06f, flat); c.restore() }
            Outfit.SPROUT -> { stroke.color = 0xFF4E9B45.toInt(); stroke.strokeWidth = r * .07f; shape.rewind(); shape.moveTo(0f, -r * .92f); shape.quadTo(sway, -r * 1.08f, sway, -r * 1.2f); c.drawPath(shape, stroke)
                for (side in intArrayOf(-1, 1)) { c.save(); c.translate(sway, -r * 1.2f); c.rotate(side * (28f + sin(time * 1.6f) * 6f)); flat.color = if (side < 0) 0xFF6CC05A.toInt() else 0xFF83D06E.toInt()
                    shape.rewind(); shape.moveTo(0f, 0f); shape.cubicTo(side * r * .12f, -r * .26f, side * r * .4f, -r * .24f, side * r * .48f, -r * .04f); shape.cubicTo(side * r * .34f, r * .1f, side * r * .12f, r * .1f, 0f, 0f); shape.close(); c.drawPath(shape, flat); c.restore() } }
            Outfit.PHONES -> { stroke.color = 0xFF2C3242.toInt(); stroke.strokeWidth = r * .11f; shape.rewind(); shape.moveTo(-r * .96f, -r * .12f); shape.cubicTo(-r * .95f, -r * 1.36f, r * .95f, -r * 1.36f, r * .96f, -r * .12f); c.drawPath(shape, stroke)
                for (side in intArrayOf(-1, 1)) { flat.color = 0xFF2C3242.toInt(); c.drawRoundRect(side * r * .98f - r * .17f, -r * .32f, side * r * .98f + r * .17f, r * .2f, r * .15f, r * .15f, flat); flat.color = 0xFF7FE0D0.toInt(); c.drawRoundRect(side * r * 1.02f - r * .07f, -r * .2f, side * r * 1.02f + r * .07f, r * .08f, r * .07f, r * .07f, flat) } }
            Outfit.CHEF -> { c.save(); c.rotate(-7f, 0f, -r * .8f); flat.color = 0xFFFDFBF7.toInt(); c.drawCircle(-r * .32f, -r * 1.18f, r * .26f, flat); c.drawCircle(r * .32f, -r * 1.18f, r * .26f, flat); c.drawCircle(sway, -r * 1.3f, r * .32f, flat)
                shape.rewind(); shape.moveTo(-r * .46f, -r * 1.16f); shape.lineTo(r * .46f, -r * 1.16f); shape.lineTo(r * .42f, -r * .76f); shape.quadTo(0f, -r * .66f, -r * .42f, -r * .76f); shape.close(); c.drawPath(shape, flat)
                stroke.color = 0x1F3A2A20; stroke.strokeWidth = r * .04f; for (i in -1..1) c.drawLine(i * r * .2f, -r * .98f, i * r * .19f, -r * .78f, stroke); c.restore() }
            Outfit.CROWN -> { c.save(); c.rotate(6f, 0f, -r * .8f); flat.color = 0xFFFFC233.toInt(); shape.rewind(); shape.moveTo(-r * .46f, -r * .78f); shape.lineTo(-r * .54f, -r * 1.24f); shape.lineTo(-r * .24f, -r * 1.02f); shape.lineTo(0f, -r * 1.36f); shape.lineTo(r * .24f, -r * 1.02f); shape.lineTo(r * .54f, -r * 1.24f); shape.lineTo(r * .46f, -r * .78f); shape.quadTo(0f, -r * .68f, -r * .46f, -r * .78f); shape.close(); c.drawPath(shape, flat)
                flat.color = 0xFFFFE08A.toInt(); for (i in -1..1) c.drawCircle(i * r * .54f, -r * if (i == 0) 1.37f else 1.25f, r * .07f, flat); flat.color = 0xFFF0527F.toInt(); c.drawCircle(0f, -r * .9f, r * .075f, flat); flat.color = 0xFF62B6F2.toInt(); for (i in intArrayOf(-1, 1)) c.drawCircle(i * r * .27f, -r * .89f, r * .055f, flat); c.restore() }
            Outfit.BUNNY, null -> {}
        }
        stroke.color = INK
    }

    private fun love(c: Canvas, x: Float, y: Float, s: Float) {
        shape.rewind(); shape.moveTo(x, y + s); shape.cubicTo(x - s * 1.7f, y - s * .1f, x - s * .8f, y - s * 1.3f, x, y - s * .4f)
        shape.cubicTo(x + s * .8f, y - s * 1.3f, x + s * 1.7f, y - s * .1f, x, y + s); c.drawPath(shape, heart)
    }

    /** Ciuffo della scimmietta. */
    private fun quiff(c: Canvas, r: Float) {
        flat.color = skin.paw; flat.style = Paint.Style.STROKE; flat.strokeCap = Paint.Cap.ROUND; flat.strokeWidth = r * .1f
        val sway = ears.x * r * .1f + sin(time * 1.7f) * r * .015f
        for (i in -1..1) {
            shape.rewind(); shape.moveTo(i * r * .06f, -r * .9f)
            shape.quadTo(i * r * .10f, -r * 1.12f, i * r * .2f + r * .06f + sway, -r * (1.2f - abs(i) * .06f))
            c.drawPath(shape, flat)
        }
        flat.style = Paint.Style.FILL
    }

    private fun antenna(c: Canvas, r: Float, whole: Boolean) {
        flat.color = 0xFF9AA8BA.toInt()
        for (side in intArrayOf(-1, 1)) c.drawRoundRect(side * r * 1.05f - r * .11f, -r * .3f, side * r * 1.05f + r * .11f, r * .18f, r * .1f, r * .1f, flat)
        if (!whole) return
        val sway = ears.x * r * .14f + sin(time * 1.6f) * r * .03f
        flat.style = Paint.Style.STROKE; flat.strokeWidth = r * .06f; flat.strokeCap = Paint.Cap.ROUND
        shape.rewind(); shape.moveTo(0f, -r * .9f); shape.quadTo(0f, -r * 1.1f, sway, -r * 1.2f); c.drawPath(shape, flat)
        flat.style = Paint.Style.FILL
        val pulse = .75f + .25f * sin(time * 3f)
        glow.color = ((70 * pulse).toInt() shl 24) or (LIGHT and 0xFFFFFF); c.drawCircle(sway, -r * 1.22f, r * .19f, glow)
        glow.color = LIGHT; c.drawCircle(sway, -r * 1.22f, r * .105f, glow)
    }

    private fun face(c: Canvas, r: Float) {
        val cycle = time % 4.3f
        val blink = if (animated && cycle > 4.12f) abs((cycle - 4.21f) / .09f).coerceIn(.08f, 1f) else 1f
        val wander = if (lookX.target == 0f) sin(time * .7f) * .18f else 0f
        // Occhi grandi, bassi e distanti: sono le proporzioni di un cucciolo.
        val ox = (lookX.x + wander) * r * .12f - peek * r; val oy = -r * .08f + lookY.x * r * .08f
        val happy = smile.x > .5f
        when (skin) {
            Skin.BOT -> visor(c, r, ox * .45f)
            Skin.MONKEY -> mask(c, r, ox * .5f)
            else -> {}
        }
        val bot = skin == Skin.BOT; val capsule = bot || skin == Skin.FLUFF
        val gap = if (skin == Skin.MONKEY) .31f else if (capsule) .33f else .37f
        val w = r * if (capsule) .10f else .135f; val h = r * (if (capsule) .20f else .185f) * blink
        val eye = if (bot) glow.apply { color = LIGHT } else ink
        stroke.color = if (bot) LIGHT else INK
        for (side in intArrayOf(-1, 1)) {
            val x = ox + side * r * gap
            if (!bot && (peek == 0f || side > 0)) c.drawOval(x + side * r * .23f - r * .15f, oy + r * .17f, x + side * r * .23f + r * .15f, oy + r * .36f, cheek)
            if (shown == Mood.SLEEPY || yawning()) {
                stroke.strokeWidth = r * .07f
                c.drawArc(x - r * .14f, oy - r * .12f, x + r * .14f, oy + r * .1f, 25f, 130f, false, stroke)
                continue
            }
            if (happy) {
                stroke.strokeWidth = r * .085f
                c.drawArc(x - r * .15f, oy - r * .1f, x + r * .15f, oy + r * .2f, 200f, 140f, false, stroke)
                continue
            }
            if (shown == Mood.WORRIED) {
                stroke.strokeWidth = r * .05f
                c.drawLine(x - side * r * .10f, oy - r * .36f, x + side * r * .11f, oy - r * .28f, stroke)
            }
            val k = if (shown == Mood.LISTENING) 1.14f else if (side > 0) 1f - brow.x * .22f else 1f + brow.x * .12f
            if (capsule) {
                if (bot) { glow.color = 0x30000000 or (LIGHT and 0xFFFFFF); c.drawRoundRect(x - w * 1.7f, oy - h * k - w * .7f, x + w * 1.7f, oy + h * k + w * .7f, w * 1.7f, w * 1.7f, glow); glow.color = LIGHT }
                c.drawRoundRect(x - w * k, oy - h * k, x + w * k, oy + h * k, w * k, min(w, h) * k, eye)
                if (!bot && blink > .6f) c.drawCircle(x + w * .25f, oy - h * .48f, w * .42f * k, glint)
            } else {
                c.drawOval(x - w * k, oy - h * k, x + w * k, oy + h * k, eye)
                if (blink > .6f) {
                    c.drawCircle(x + w * .3f, oy - h * .4f, w * .40f * k, glint)
                    c.drawCircle(x - w * .35f, oy + h * .42f, w * .2f * k, glint)
                }
            }
        }
        val my = oy + r * if (skin == Skin.MONKEY) .27f else .2f
        when {
            yawning() -> {
                val open = sin((time - yawnAt) / 1.6f * PI.toFloat())
                c.drawOval(ox - r * .11f, my, ox + r * .11f, my + r * (.05f + .22f * open), eye)
            }
            shown == Mood.WORRIED -> {
                stroke.strokeWidth = r * .055f; c.drawArc(ox - r * .1f, my + r * .02f, ox + r * .1f, my + r * .2f, 205f, 130f, false, stroke)
                flat.color = 0xFF7CC8FF.toInt()
                val sx = r * .62f; val sy = -r * .42f + (time * .5f % 1f) * r * .14f
                shape.rewind(); shape.moveTo(sx, sy - r * .15f); shape.cubicTo(sx + r * .16f, sy + r * .1f, sx - r * .16f, sy + r * .1f, sx, sy - r * .15f); c.drawPath(shape, flat)
            }
            shown == Mood.SLEEPY && !bot -> c.drawOval(ox - r * .045f, my + r * .01f, ox + r * .045f, my + r * .08f, ink)
            bot -> if (happy) { stroke.strokeWidth = r * .06f; c.drawArc(ox - r * .1f, my - r * .06f, ox + r * .1f, my + r * .1f, 20f, 140f, false, stroke) }
            happy -> {
                shape.rewind(); shape.moveTo(ox - r * .14f, my); shape.lineTo(ox + r * .14f, my)
                shape.cubicTo(ox + r * .13f, my + r * .25f, ox - r * .13f, my + r * .25f, ox - r * .14f, my); shape.close()
                c.drawPath(shape, ink)
                c.save(); c.clipPath(shape); c.drawCircle(ox, my + r * .19f, r * .1f, tongue); c.restore()
            }
            brow.x > .5f -> c.drawOval(ox - r * .05f, my, ox + r * .05f, my + r * .12f, ink)
            skin == Skin.MONKEY -> {
                c.drawOval(ox - r * .055f, my - r * .13f, ox - r * .02f, my - r * .09f, ink); c.drawOval(ox + r * .02f, my - r * .13f, ox + r * .055f, my - r * .09f, ink)
                stroke.strokeWidth = r * .05f; c.drawArc(ox - r * .16f, my - r * .12f, ox + r * .16f, my + r * .1f, 25f, 130f, false, stroke)
            }
            else -> {
                stroke.strokeWidth = r * .05f
                for (side in intArrayOf(-1, 1)) c.drawArc(ox + side * r * .07f - r * .07f, my - r * .05f, ox + side * r * .07f + r * .07f, my + r * .07f, 15f, 150f, false, stroke)
            }
        }
    }

    private fun yawning() = time - yawnAt in 0f..1.6f

    /** Le "z" che salgono mentre dorme. */
    private fun snore(c: Canvas, cx: Float, r: Float) {
        for (i in 0..2) {
            val t = if (animated) (time * .38f + i / 3f) % 1f else (i + 1) / 4f
            val z = r * (.07f + .10f * t); val x = cx + r * (.92f + .26f * t) + sin(t * 5f) * r * .05f; val y = height * .34f - t * r * .62f
            stroke.color = ((230 * min(1f, (1f - t) * 2f)).toInt() shl 24) or 0x9DB4E8; stroke.strokeWidth = r * .05f
            shape.rewind(); shape.moveTo(x - z, y - z); shape.lineTo(x + z, y - z); shape.lineTo(x - z, y + z); shape.lineTo(x + z, y + z)
            c.drawPath(shape, stroke)
        }
        stroke.color = INK
    }

    private fun visor(c: Canvas, r: Float, x: Float) {
        flat.color = 0xFF161B26.toInt()
        c.drawRoundRect(x - r * .74f, -r * .5f, x + r * .74f, r * .38f, r * .42f, r * .42f, flat)
        flat.color = 0x1FFFFFFF
        c.drawRoundRect(x - r * .5f, -r * .43f, x + r * .3f, -r * .35f, r * .05f, r * .05f, flat)
    }

    private fun mask(c: Canvas, r: Float, x: Float) {
        flat.color = SKIN_TONE
        for (side in intArrayOf(-1, 1)) c.drawOval(x + side * r * .3f - r * .38f, -r * .52f, x + side * r * .3f + r * .38f, r * .34f, flat)
        c.drawOval(x - r * .66f, -r * .12f, x + r * .66f, r * .66f, flat)
    }

    private fun hearts(c: Canvas, cx: Float, r: Float) {
        for (i in 0..2) {
            val t = (time - heartsAt - i * .16f) / 1.2f
            if (t <= 0f || t >= 1f) continue
            val s = r * .17f * min(t * 5f, 1f)
            heart.color = ((255 * min(1f, (1f - t) * 2f)).toInt() shl 24) or 0xFF5C7A
            c.save()
            c.translate(cx + (i - 1) * r * .75f + sin(t * 6f + i) * r * .1f, height * .42f - t * r * 1.1f)
            love(c, 0f, 0f, s); c.restore()
        }
    }

    private companion object {
        const val INK = 0xFF2A1712.toInt()
        const val LIGHT = 0xFF6FE7FF.toInt()
        const val SKIN_TONE = 0xFFFFD9B5.toInt()
    }
}

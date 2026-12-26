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
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * "Lancia Pip": la scena in tre dimensioni, disegnata su Canvas con una prospettiva propria.
 * Le scatole diventano cuscini perché ogni faccia è un po' più piccola e ha un contorno tondo; nessun modello né immagine nell'app.
 */
@SuppressLint("ViewConstructor")
class SlingView(ctx: Context, private var stage: Int, private val quit: () -> Unit) : Stage(ctx, Game.SLING.key, quit) {
    /** Colori di un'isola: cielo in alto e in basso, erba chiara e scura, fiori. */
    private class Look(val high: Int, val low: Int, val grass: Int, val dark: Int, val bloom: Int)
    private val looks = listOf(
        Look(0xFF7CC7FF.toInt(), 0xFFFFF1DC.toInt(), 0xFFA6E58F.toInt(), 0xFF7FD08A.toInt(), 0xFFFFFFFF.toInt()),
        Look(0xFFB6A2FF.toInt(), 0xFFFFDDE6.toInt(), 0xFFB9E8B0.toInt(), 0xFF8AD3A6.toInt(), 0xFFFF9CC0.toInt()),
        Look(0xFFFF9E8A.toInt(), 0xFFFFE9B8.toInt(), 0xFFD9DE86.toInt(), 0xFFB6C56C.toInt(), 0xFFFF7F6E.toInt()),
        Look(0xFF6FD3D6.toInt(), 0xFFEFFFF2.toInt(), 0xFFF3F9FF.toInt(), 0xFFCFE2F5.toInt(), 0xFF8FC2FF.toInt()))
    private val cushions = intArrayOf(0xFFFF8FAB.toInt(), 0xFF7ED6B7.toInt(), 0xFFB79BFF.toInt(), 0xFFFFCB57.toInt(), 0xFF7FB6FF.toInt())
    private val jellies = intArrayOf(0xFFFF5C7C.toInt(), 0xFF43C98A.toInt(), 0xFFFF9440.toInt(), 0xFF9A6BF0.toInt(), 0xFF35B7E0.toInt())
    /** Batuffolo liberato, che sale contento verso il cielo. */
    private class Bye(var x: Float, var y: Float, var z: Float, val tone: Int, var age: Float = 0f)

    /** Briciola, polvere, popcorn o coriandolo: vola davvero nello spazio e rimbalza sul prato. */
    private class Chip(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val r: Float, val color: Int, val kind: Int, val life: Float, var age: Float = 0f)

    private var game = Sling(stage); private val book = SlingBook(ctx)
    private val look get() = looks[(if (game.endless) game.level - 1 else (stage - 1) / Castles.WORLD) % looks.size]
    override val text = 0xFF3A2350.toInt()
    override val score get() = game.score
    override val lives = -1
    override val skipTouch = true
    private val main = button(true); private val side = button(false)
    init { contentDescription = tr(R.string.sling_cd); pip.visibility = INVISIBLE; addView(main); addView(side) }
    private fun button(strong: Boolean) = context.label("", 17f, if (strong) 0xFF1B1310.toInt() else text, true).apply { gravity = android.view.Gravity.CENTER; visibility = GONE; background = tappable(0x22000000, context.dp(28f), round(if (strong) ACCENT else 0xE6FFFFFF.toInt(), context.dp(28f))) }
    private fun offer(b: android.widget.TextView, name: Int, act: () -> Unit) { b.setText(tr(name)); b.visibility = VISIBLE; b.setOnClickListener { hush(); act() }; requestLayout() }
    private fun hush() { main.visibility = GONE; side.visibility = GONE }
    /** Comincia subito il castello scelto, senza schermata iniziale. */
    fun go(level: Int = stage) { stage = level; hush(); begin(); play() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (stage > 0 && phase == Phase.READY) go() }
    override fun changed() { if (game.endless) return; if (phase == Phase.PAUSED) { offer(main, R.string.sling_again) { go() }; offer(side, R.string.sling_map) { quit() } } else if (phase == Phase.PLAY) { if (done) ending() else hush() } }
    private val done get() = game.state == Sling.State.WON || game.state == Sling.State.OVER

    private var pull = 0f; private var yaw = 0f; private var held = false; private var px = 0f; private var py = 0f; private var cocked = false
    private val trail = FloatArray(300); private var dots = 0; private val byes = ArrayList<Bye>(); private val wake = ArrayList<FloatArray>()
    private var known = prefs.getInt("slingKnown", 0); private val rings = ArrayList<FloatArray>(); private var intro = 0f; private var shown = 0f; private val chips = ArrayList<Chip>(); private val dice = Random(8); private var looking = false; private var peek = 0f; private var fresh = false
    private val sky = Paint(); private var skyFor = -1; private var coats = emptyList<Bitmap>(); private val shape = Path(); private val dark = Path()

    // Cinepresa: gira attorno al castello in coordinate polari, così passando da un lato all'altro non lo attraversa.
    private var ca = 0f; private var cr = 11.4f; private var ch = 3.5f; private var lx = 0f; private var ly = 1.7f; private var lz = 0f
    private var ex = 0f; private var ey = 0f; private var ez = 0f; private val rt = FloatArray(3); private val up = FloatArray(3); private val fw = FloatArray(3); private var focal = 1f; private var mx = 0f; private var my = 0f

    override fun arrange(w: Int, h: Int) {
        seat((w * .5f).toInt()); focal = min(w * 1.62f, h * .9f); mx = w / 2f; my = h * .5f; skyFor = -1
        val bw = context.dp(200); val bh = context.dp(56); val by = (h * .6f).toInt(); for ((i, b) in listOf(main, side).withIndex()) { b.measure(MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bh, MeasureSpec.EXACTLY)); val y = by + i * context.dp(68); b.layout((w - bw) / 2, y, (w + bw) / 2, y + bh) }
        val r = focal * Sling.FLUFF / 9f; if (coats.isEmpty()) coats = (0..2).map { Art.coat(it, r) }; aimCamera(1f)
    }
    override fun begin() { game = Sling(stage); held = false; pull = 0f; shown = 0f; peek = 0f; looking = false; pip.mood(PipView.Mood.CALM); reveal(); pip.settle() }
    /** Un giro attorno al castello, per farne vedere anche il retro. */
    private fun reveal() { byes.clear(); wake.clear(); chips.clear(); rings.clear(); intro = 0f; ca = game.angle - 2.6f; cr = 15.5f; ch = 6.5f; lx = 0f; ly = 1.7f; lz = 0f }

    // ---- Dita ----

    override fun touch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (game.state == Sling.State.AIM) { px = e.x; py = e.y; pull = 0f; cocked = false; looking = e.y < height * .5f; held = !looking } else if (game.act()) { known = known or (1 shl game.power.ordinal); prefs.edit().putInt("slingKnown", known).apply() }
            MotionEvent.ACTION_MOVE -> if (looking) peek = (-(e.x - px) / width * 3.4f).coerceIn(-3f, 3f) else if (held) {
                pull = ((e.y - py) / (height * .27f)).coerceIn(0f, 1f); yaw = (-(e.x - px) / width * 1.5f).coerceIn(-.9f, .9f)
                if (pull > MIN != cocked) { cocked = !cocked; buzz(HapticFeedbackConstants.CLOCK_TICK) }
            }
            MotionEvent.ACTION_UP -> if (looking) { looking = false; peek = 0f } else if (held) { held = false; if (pull > MIN && game.state == Sling.State.AIM) { game.launch(yaw, force()); wake.clear(); fresh = false; chime?.hop(); pip.react(PipView.Mood.HAPPY, 1.5f); buzz(HapticFeedbackConstants.CONFIRM) }; pull = 0f }
            MotionEvent.ACTION_CANCEL -> { held = false; looking = false; peek = 0f; pull = 0f }
        }
    }
    private fun force() = ((pull - MIN) / (1 - MIN)).coerceIn(0f, 1f)

    // ---- Tempo ----

    override fun update(dt: Float) {
        intro += dt; if (done) shown += dt; rings.forEach { it[3] += dt }; rings.removeAll { it[3] > .5f }; drift(dt)
        byes.forEach { it.age += dt; it.y += dt * (1.2f + it.age) }; byes.removeAll { it.age > 2.2f }
        // Se il telefono è in affanno il gioco rallenta un poco, invece di fare più conti e andare a scatti.
        val go = min(dt, 1 / 30f); val n = if (go > .0175f) 2 else 1; repeat(n) { if (phase == Phase.PLAY) for (e in game.step(go / n).toList()) tell(e) }
        if (game.state == Sling.State.WON && main.visibility != VISIBLE) ending()
        if (game.state == Sling.State.FLY && game.pip.speed > 3f) { wake += floatArrayOf(game.pip.x, game.pip.y, game.pip.z, 0f) }; wake.forEach { it[3] += dt }; wake.removeAll { it[3] > .45f }
        dots = if (held && pull > MIN && game.state == Sling.State.AIM) game.path(yaw, force(), trail) else 0
        aimCamera(1 - kotlin.math.exp(-dt * if (game.state == Sling.State.FLY) 3f else if (intro < 1.7f && !held) 1.9f else 4.5f))
    }

    private fun drift(dt: Float) {
        for (q in chips) { q.age += dt; if (q.kind == DUST) { val k = 1 - dt * 3f; q.vx *= k; q.vy = q.vy * k + dt * .5f; q.vz *= k } else q.vy -= 10f * dt
            q.x += q.vx * dt; q.y += q.vy * dt; q.z += q.vz * dt; if (q.y < q.r && q.vy < 0 && hypot(q.x, q.z) < Sling.EDGE && q.y > -.5f) { q.y = q.r; q.vy *= -.42f; q.vx *= .7f; q.vz *= .7f } }
        chips.removeAll { it.age > it.life }
    }
    private fun spray(n: Int, x: Float, y: Float, z: Float, color: Int, kind: Int, push: Float, size: Float, spread: Float = .2f) = repeat(min(n, 240 - chips.size)) {
        fun d(): Float { return dice.nextFloat() * 2 - 1 }
        chips += Chip(x + d() * spread, y + d() * spread, z + d() * spread, d() * push, dice.nextFloat() * push * if (kind == DUST) .5f else 1.1f, d() * push, size * (.6f + dice.nextFloat() * .7f), color, kind, if (kind == DUST) .5f + dice.nextFloat() * .5f else 1.1f + dice.nextFloat() * .9f) }
    private fun tint(b: Body) = when (b.kind) { Body.Kind.CUSHION -> cushions[b.tone]; Body.Kind.JELLY -> jellies[b.tone]; Body.Kind.BALLOON -> jellies[b.tone]; Body.Kind.BISCUIT -> 0xFFD79A5C.toInt(); else -> 0xFFFFFFFF.toInt() }

    private fun tell(e: Sling.Note) {
        view(); val on = put(e.x, e.y, e.z); val x = if (on) sx else width / 2f; val y = if (on) sy else height / 2f
        when (e.what) {
            Sling.Event.HIT -> { val k = min(1f, e.force / 15); spray((3 + k * 8).toInt(), e.x, e.y, e.z, 0xFFFFFF, DUST, 1.5f + k * 2, .16f); e.body?.let { if (it.kind != Body.Kind.PAD) spray((k * 7).toInt(), e.x, e.y, e.z, tint(it), CRUMB, 3.5f, .06f) }; if (k > .4f) { shake(k * .8f, if (!fresh) .16f else 0f); fresh = true; buzz(HapticFeedbackConstants.CONFIRM) }; if (e.body?.kind == Body.Kind.PAD) chime?.hop() else chime?.pop() }
            Sling.Event.BOUNCE -> { spray(5, e.x, .1f, e.z, look.grass, CRUMB, 2.4f, .05f); spray(4, e.x, .15f, e.z, 0xFFFFFF, DUST, 1.6f, .18f); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Sling.Event.POWER -> { rings += floatArrayOf(e.x, e.y, e.z, 0f, if (game.power == Power.PUFF) Sling.BLAST else 1.3f); spray(10, e.x, e.y, e.z, 0xFFFFFF, DUST, 3f, .2f); shake(.5f, if (game.power == Power.DASH || game.power == Power.SLAM) .1f else 0f); if (game.power == Power.TRIO) chime?.link(5) else chime?.hop(); pip.react(PipView.Mood.HAPPY, 1.5f); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Sling.Event.FREE -> { byes += Bye(e.x, e.y, e.z, (e.body?.tone ?: 0) % 3); val n = e.force.toInt(); pop(if (n > 1) "+${100 * n}  x$n" else "+100", x, y - context.dp(20f)); burst(x, y, 12, 0xFFFF5F8F.toInt(), Bit.HEART, .5f, .016f, .1f); chime?.link(1 + n * 2); if (game.fluffs.isEmpty()) shake(.3f, .55f) }
            Sling.Event.SHELL -> { spray(12, e.x, e.y + .3f, e.z, 0xFFC98A4E.toInt(), CRUMB, 4f, .08f); chime?.nope(); shake(.3f) }
            Sling.Event.BREAK -> { e.body?.let { spray(9, e.x, e.y, e.z, 0xFFD79A5C.toInt(), CRUMB, 4.2f, .075f, it.reach * .5f); spray(4, e.x, e.y, e.z, 0xFFF1D9, DUST, 2f, .24f, it.reach * .4f) }; shake(.45f); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Sling.Event.BOOM -> { val big = e.force > 1; rings += floatArrayOf(e.x, e.y, e.z, 0f, 3.3f); spray(if (big) 34 else 6, e.x, e.y, e.z, 0xFFFFF4D2.toInt(), if (big) CORN else CRUMB, if (big) 8f else 3f, if (big) .13f else .07f, .4f); spray(14, e.x, max(.2f, e.y), e.z, 0xFFFFFF, DUST, 5f, .42f, .5f); shake(1f, .14f); chime?.burp(); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Sling.Event.POP -> { spray(16, e.x, e.y, e.z, e.body?.let { tint(it) } ?: -1, CRUMB, 5f, .09f, .4f); rings += floatArrayOf(e.x, e.y, e.z, 0f, 1.2f); chime?.pop(); shake(.4f, .12f); buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.STAR -> { pop(tr(R.string.sling_extra), x, y - context.dp(20f)); burst(x, y, 14, 0xFFFFC233.toInt(), Bit.STAR, .6f, .016f); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.SPLASH -> { pop(tr(R.string.sling_oops), width / 2f, height * .5f); chime?.burp() }
            Sling.Event.CLEAR -> { party(); chime?.win(); pip.cuddle(); buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.BUILD -> reveal()
            Sling.Event.OVER -> if (game.endless) end() else { pip.mood(PipView.Mood.WORRIED); chime?.nope(); ending() }
        }
    }
    /** I tasti di fine castello; le stelle si salvano qui, e solo se migliorano. */
    private fun ending() { if (game.state != Sling.State.WON) { offer(main, R.string.sling_again) { go() }; offer(side, R.string.sling_map) { quit() }; return }
        book.earn(stage, game.stars); if (stage < Castles.COUNT) offer(main, R.string.sling_next) { go(stage + 1) } else offer(main, R.string.sling_map) { quit() }; offer(side, R.string.sling_again) { go() } }

    // ---- Cinepresa e prospettiva ----

    private fun aimCamera(k: Float) {
        val g = game; val p = g.pip; val fly = g.state == Sling.State.FLY; val done = g.state == Sling.State.CLEAR || done
        var d = g.angle + peek - ca; while (d > PI && !looking) d -= 2 * PI.toFloat(); while (d < -PI && !looking) d += 2 * PI.toFloat(); ca += if (done) k * .1f else d * k * if (g.state == Sling.State.WALK) .8f else 1f
        val near = fly && p.y > -1f; val follow = if (near) .45f else 0f
        cr += ((if (done) 13.5f else g.far + if (fly) 3f else 4.6f) - cr) * k; ch += ((if (done) 5f else if (looking) 5.5f else if (fly) 4.6f else 3.9f) - ch) * k
        lx += (p.x * follow - lx) * k; ly += ((if (near) 1.3f + max(0f, p.y - 1.3f) * .45f else 1.5f) - ly) * k; lz += (p.z * follow - lz) * k
    }
    private fun view() {
        ex = sin(ca) * cr; ey = ch; ez = cos(ca) * cr; var x = lx - ex; var y = ly - ey; var z = lz - ez; val n = sqrt(x * x + y * y + z * z); x /= n; y /= n; z /= n
        fw[0] = x; fw[1] = y; fw[2] = z; val h = hypot(x, z); rt[0] = -z / h; rt[1] = 0f; rt[2] = x / h; up[0] = -y * x / h; up[1] = h; up[2] = -y * z / h
    }
    private var sx = 0f; private var sy = 0f; private var sd = 0f
    /** Porta un punto sullo schermo; falso se sta dietro alla cinepresa. */
    private fun put(x: Float, y: Float, z: Float): Boolean {
        val dx = x - ex; val dy = y - ey; val dz = z - ez; sd = dx * fw[0] + dy * fw[1] + dz * fw[2]; if (sd < NEAR) return false
        val k = focal / sd; sx = mx + (dx * rt[0] + dz * rt[2]) * k; sy = my - (dx * up[0] + dy * up[1] + dz * up[2]) * k; return true
    }

    private val flat = FloatArray(64 * 3)
    /** Poligono piano di [n] vertici in [flat], ritagliato dove passa dietro alla cinepresa. */
    private fun trace(to: Path, n: Int) {
        var first = true; var lastD = 0f; var ax = 0f; var ay = 0f; var az = 0f
        for (i in 0..n) {
            val j = i % n * 3; val x = flat[j]; val y = flat[j + 1]; val z = flat[j + 2]; val d = (x - ex) * fw[0] + (y - ey) * fw[1] + (z - ez) * fw[2] - NEAR * 1.01f
            if (i > 0 && d * lastD < 0) { val t = lastD / (lastD - d); if (put(ax + (x - ax) * t, ay + (y - ay) * t, az + (z - az) * t)) { if (first) to.moveTo(sx, sy) else to.lineTo(sx, sy); first = false } }
            if (d >= 0 && i < n && put(x, y, z)) { if (first) to.moveTo(sx, sy) else to.lineTo(sx, sy); first = false }
            ax = x; ay = y; az = z; lastD = d
        }
        if (!first) to.close()
    }
    private fun disc(x: Float, y: Float, z: Float, r: Float, n: Int = 40, wave: Float = 0f) { for (i in 0 until n) { val a = i * 2 * PI.toFloat() / n; val k = r * (1 + wave * (sin(a * 5) + sin(a * 3 + 1) * .7f)); flat[i * 3] = x + cos(a) * k; flat[i * 3 + 1] = y; flat[i * 3 + 2] = z + sin(a) * k } }
    private fun mix(a: Int, b: Int, t: Float): Int {
        val k = (t.coerceIn(0f, 1f) * 256).toInt()
        fun ch(s: Int): Int { val p = (a ushr s) and 255; val q = (b ushr s) and 255; return (p + ((q - p) * k shr 8)) shl s }
        return ch(24) or ch(16) or ch(8) or ch(0)
    }

    // ---- Disegno ----

    override fun world(c: Canvas) {
        view(); val w = width.toFloat(); val h = height.toFloat(); val l = look; val f = art.fill
        val brink = !put(sin(ca) * (Sling.EDGE + .3f), 0f, cos(ca) * (Sling.EDGE + .3f)) || sy < h // si vede il bordo vicino dell'isola?
        if (skyFor != game.level) { skyFor = game.level; sky.shader = LinearGradient(0f, 0f, 0f, h * .62f, l.high, l.low, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w, h, sky); far(c, brink)
        island(c, l, brink)
        shadows(c)

        val s = game.solid.bodies; order(s)
        for (i in 0 until s.size) { val b = s[rank[i]]
            when (b.kind) { Body.Kind.PIP -> if (game.state != Sling.State.AIM) { if (b === game.pip) trail(c); me(c, b.x, b.y, b.z, b.hx, b) }; Body.Kind.FLUFF -> fluff(c, b); Body.Kind.BALLOON -> balloon(c, b); else -> box(c, b) } }
        game.star?.let { q -> val y = q[1] + sin(clock * 2.4f) * .12f; if (put(q[0], y, q[2])) { val k = focal / sd; f.color = 0x4DFFE79A; c.drawCircle(sx, sy, k * (.62f + sin(clock * 4) * .04f), f); c.save(); c.translate(sx, sy); c.scale(.45f + .55f * abs(cos(clock * 1.6f)), 1f); art.star(c, k * .3f); c.restore() } }
        for (b in byes) if (put(b.x + sin(b.age * 3 + b.x) * .2f, b.y, b.z)) { val r = focal / sd * Sling.FLUFF * min(1f, (2.2f - b.age) * 2); c.save(); c.translate(sx, sy); c.rotate(sin(b.age * 5) * 9f); art.fluff(c, coats[b.tone % 3], r, 1f, 0f, false); c.restore() }
        for (q in chips) if (put(q.x, q.y, q.z)) { val k = focal / sd * q.r; val t = 1 - q.age / q.life; if (sx < -k || sx > w + k) continue
            when (q.kind) {
                DUST -> { f.color = ((150 * t).toInt() shl 24) or (q.color and 0xFFFFFF); c.drawCircle(sx, sy, k * (1.6f - t * .8f), f) }
                CORN -> { val g = k * min(1f, t * 4); f.color = 0xFFFFE7A6.toInt(); c.drawCircle(sx, sy + g * .4f, g * .8f, f); f.color = -1; c.drawCircle(sx - g * .6f, sy - g * .1f, g * .7f, f); c.drawCircle(sx + g * .6f, sy - g * .15f, g * .7f, f); c.drawCircle(sx, sy - g * .6f, g * .7f, f) }
                else -> { val g = k * min(1f, t * 4); f.color = q.color or (255 shl 24); c.save(); c.translate(sx, sy); c.rotate(q.age * 500 * if (q.vx > 0) 1 else -1); c.drawRoundRect(-g, -g * .75f, g, g * .75f, g * .35f, g * .35f, f); c.restore() }
            } }
        for (q in rings) if (put(q[0], q[1], q[2])) { val t = q[3] / .5f; val k = focal / sd; if (t < .22f && q[4] > 2) { f.color = ((200 * (1 - t / .22f)).toInt() shl 24) or 0xFFF6DD; c.drawCircle(sx, sy, k * q[4] * .5f, f) }; art.line.color = ((230 * (1 - t)).toInt() shl 24) or 0xFFFFFF; art.line.strokeWidth = k * .1f * q[4] * (1 - t); c.drawCircle(sx, sy, k * q[4] * (.25f + .75f * sqrt(t)), art.line) }
        if (game.state == Sling.State.AIM || game.state == Sling.State.WALK || game.state == Sling.State.FLY && game.time < .5f) sling(c)
        if (!game.endless && done && phase == Phase.PLAY) result(c)
        if (phase == Phase.READY && isAttachedToWindow) postInvalidateOnAnimation()
    }
    /** Nuvole e fiori si disegnano una volta sola: poi si copiano, ed è molto più leggero. */
    private val puff by lazy { Bitmap.createBitmap(248, 124, Bitmap.Config.ARGB_8888).also { art.cloud(Canvas(it), 124f, 76f, 120f, -1) } }
    private var bud: Bitmap? = null; private var budFor = 0
    private fun bud(l: Look) = bud?.takeIf { budFor == l.bloom } ?: Bitmap.createBitmap(72, 48, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); val f = art.fill; val k = 19f; f.color = l.bloom; for (j in 0..4) { val b = j * 1.257f; c.drawCircle(36 + cos(b) * k, 24 + sin(b) * k * .55f, k * .64f, f) }; f.color = 0xFFFFC233.toInt(); c.drawCircle(36f, 24f, k * .6f, f); bud = it; budFor = l.bloom }
    private val stamp = Paint(Paint.FILTER_BITMAP_FLAG); private val area = android.graphics.RectF()
    private fun cloud(c: Canvas, s: Float, alpha: Int) { val w = s * 1.0333f; if (sx + w < 0 || sx - w > width || sy - s * .63f > height || sy + s * .4f < 0) return; stamp.alpha = alpha; area.set(sx - w, sy - s * .6333f, sx + w, sy + s * .4f); c.drawBitmap(puff, null, area, stamp) }

    /** Nuvole e isolette lontane: girano con la vista e fanno sentire lo spazio. */
    private fun far(c: Canvas, brink: Boolean) {
        val rnd = Random(3); val f = art.fill; val w = width.toFloat()
        f.color = 0x99FFF6D8.toInt(); if (put(ex - 60f, ey + 26f, ez - 90f)) { c.drawCircle(sx, sy, w * .13f, f); f.color = 0x40FFF6D8; c.drawCircle(sx, sy, w * .19f, f) }
        for (i in 0 until 22) {
            val a = i * .2856f + rnd.nextFloat() * .2f + clock * .004f; val e = -.02f + rnd.nextFloat() * .5f; val s = .7f + rnd.nextFloat() * .8f; if (!put(ex + sin(a) * 60f, ey + e * 60f, ez + cos(a) * 60f)) continue
            cloud(c, focal * .11f * s, 0xA6)
        }
        for (i in 0 until 5) {
            val a = .5f + i * 1.256f; if (!put(sin(a) * 34f, -3f + i % 3 * 1.6f + sin(clock * .5f + i) * .25f, cos(a) * 34f)) continue; val k = focal / sd * (1.6f + i % 2); if (sx + k < 0 || sx - k > w) continue
            shape.rewind(); shape.moveTo(sx - k, sy); shape.quadTo(sx - k * .5f, sy + k * .8f, sx, sy + k * 1.25f); shape.quadTo(sx + k * .5f, sy + k * .7f, sx + k, sy); shape.close(); f.color = mix(0xFFD9A98A.toInt(), look.low, .45f); c.drawPath(shape, f)
            f.color = mix(look.dark, look.low, .4f); c.drawOval(sx - k, sy - k * .2f, sx + k, sy + k * .24f, f); for (j in 0..2) c.drawCircle(sx + (j - 1) * k * .42f, sy - k * (.22f + j % 2 * .14f), k * .24f, f)
        }
        // Mare di nuvole sotto l'isola
        for (i in 0 until 16) { val a = i * .3927f; val r = 17f + i % 3 * 5f; if ((brink || cos(a - ca) < 0) && put(sin(a) * r, -7f, cos(a) * r)) cloud(c, focal / sd * 3.4f, 0xB3) }
    }

    private fun island(c: Canvas, l: Look, brink: Boolean) {
        val f = art.fill; val r = Sling.EDGE + .3f
        // Terra: una scodella a gradoni, dal basso verso l'alto.
        if (brink) for (i in 5 downTo 1) { val t = i / 5f; disc(0f, -.45f - t * t * 5f, 0f, r * sqrt(1 - t * t * .9f), wave = .018f); shape.rewind(); trace(shape, 40); f.color = mix(0xFFDDA27C.toInt(), 0xFF9A6A6E.toInt(), t); c.drawPath(shape, f) }
        disc(0f, -.42f, 0f, r + .02f, wave = .018f); shape.rewind(); trace(shape, 40); f.color = mix(l.dark, 0xFF2F6B5A.toInt(), .28f); c.drawPath(shape, f)
        disc(0f, 0f, 0f, r, wave = .018f); shape.rewind(); trace(shape, 40); f.color = l.dark; c.drawPath(shape, f)
        for ((q, t) in RINGS) { disc(0f, 0f, 0f, q, wave = .02f); shape.rewind(); trace(shape, 40); f.color = mix(l.dark, l.grass, t); c.drawPath(shape, f) }
        val rnd = Random(9); val bud = bud(l); stamp.alpha = 255
        for (i in 0 until 46) {
            val a = rnd.nextFloat() * 6.283f; val q = 2.5f + sqrt(rnd.nextFloat()) * 6.6f; val x = sin(a) * q; val z = cos(a) * q; if (!put(x, .04f, z)) continue; val k = focal / sd * .075f
            if (sx < -k * 3 || sx > width + k * 3 || sy > height + k * 3) continue
            if (i % 2 == 0) { area.set(sx - k * 1.9f, sy - k * 1.27f, sx + k * 1.9f, sy + k * 1.27f); c.drawBitmap(bud, null, area, stamp) }
            else { art.line.color = mix(l.dark, 0xFF2F8B6A.toInt(), .35f); art.line.strokeWidth = k * .5f; for (j in -1..1) c.drawLine(sx + j * k * .7f, sy, sx + j * k * 1.5f, sy - k * (1.9f - abs(j) * .5f), art.line) }
        }
    }

    /** Ombre a terra, unite in un solo disegno così dove si toccano non diventano più scure. */
    private fun shadows(c: Canvas) {
        dark.rewind(); dark.fillType = Path.FillType.WINDING
        for (b in game.solid.bodies) {
            if (b.y < -.2f || hypot(b.x, b.z) > Sling.EDGE - .2f || b === game.pip && game.state == Sling.State.AIM) continue
            if (b.kind.ball) { disc(b.x + b.y * SX, .01f, b.z + b.y * SZ, b.hx * .95f, 14); trace(dark, 14); continue }
            var n = 0; for (i in 0 until 8) { corner(b, i, 1f); hull[n * 2] = q3[0] + max(0f, q3[1]) * SX; hull[n * 2 + 1] = q3[2] + max(0f, q3[1]) * SZ; n++ }
            wrap(n)
        }
        if (held || game.state == Sling.State.AIM) { val o = pulled(); disc(o[0] + o[1] * SX, .01f, o[2] + o[1] * SZ, .46f, 14); trace(dark, 14) }
        art.fill.color = 0x38204A5A; c.drawPath(dark, art.fill)
    }
    private val hull = FloatArray(32); private val q3 = FloatArray(3); private val idx = IntArray(20)
    private fun corner(b: Body, i: Int, k: Float) { val p = if (i and 1 == 0) b.hx * k else -b.hx * k; val q = if (i and 2 == 0) b.hy * k else -b.hy * k; val r = if (i and 4 == 0) b.hz * k else -b.hz * k; val m = b.m; q3[0] = b.x + m[0] * p + m[1] * q + m[2] * r; q3[1] = b.y + m[3] * p + m[4] * q + m[5] * r; q3[2] = b.z + m[6] * p + m[7] * q + m[8] * r }
    /** Involucro convesso dei punti in [hull], sempre nello stesso verso, aggiunto alle ombre. */
    private fun wrap(n: Int) {
        val k = convex(hull, n)
        for (i in 0 until k) { flat[i * 3] = hull[idx[i] * 2]; flat[i * 3 + 1] = .01f; flat[i * 3 + 2] = hull[idx[i] * 2 + 1] }; trace(dark, k)
    }

    private val sorted = IntArray(12)
    private fun turn(h: FloatArray, a: Int, b: Int, c: Int) = (h[b * 2] - h[a * 2]) * (h[c * 2 + 1] - h[a * 2 + 1]) - (h[b * 2 + 1] - h[a * 2 + 1]) * (h[c * 2] - h[a * 2])
    private fun convex(h: FloatArray, n: Int): Int {
        for (i in 0 until n) { var j = i; while (j > 0 && (h[sorted[j - 1] * 2] > h[i * 2] || h[sorted[j - 1] * 2] == h[i * 2] && h[sorted[j - 1] * 2 + 1] > h[i * 2 + 1])) { sorted[j] = sorted[j - 1]; j-- }; sorted[j] = i }
        var k = 0; for (i in 0 until n) { val p = sorted[i]; while (k >= 2 && turn(h, idx[k - 2], idx[k - 1], p) <= 1e-6f) k--; idx[k++] = p }; val t = k + 1
        for (i in n - 2 downTo 0) { val p = sorted[i]; while (k >= t && turn(h, idx[k - 2], idx[k - 1], p) <= 1e-6f) k--; idx[k++] = p }; return k - 1
    }

    // ---- Chi sta davanti a chi ----

    private var rank = IntArray(0); private var over = Array(0) { BooleanArray(0) }; private var under = IntArray(0); private var dist = FloatArray(0); private var spot = FloatArray(0)
    /** Dal più lontano al più vicino. Fra due solidi decide il piano che li separa: chi sta dalla parte della cinepresa va disegnato dopo. */
    private fun order(s: List<Body>) {
        val n = s.size; if (rank.size < n) { rank = IntArray(n + 8); under = IntArray(n + 8); dist = FloatArray(n + 8); over = Array(n + 8) { BooleanArray(n + 8) }; spot = FloatArray(n * 3 + 24) }
        for (i in 0 until n) { val b = s[i]; dist[i] = (b.x - ex) * fw[0] + (b.y - ey) * fw[1] + (b.z - ez) * fw[2]; under[i] = 0; if (put(b.x, b.y, b.z)) { spot[i * 3] = sx; spot[i * 3 + 1] = sy; spot[i * 3 + 2] = b.reach * focal / max(.3f, sd - b.reach) * 1.05f } else spot[i * 3 + 2] = 1e6f }
        for (i in 0 until n) for (j in i + 1 until n) {
            // Se sullo schermo non si toccano, l'ordine non conta.
            val dx = spot[i * 3] - spot[j * 3]; val dy = spot[i * 3 + 1] - spot[j * 3 + 1]; val q = spot[i * 3 + 2] + spot[j * 3 + 2]; if (dx * dx + dy * dy > q * q) { over[i][j] = false; over[j][i] = false; continue }
            val f = front(s[i], s[j]); val k = if (f == 0) dist[i] < dist[j] else f > 0; over[i][j] = k; over[j][i] = !k; if (k) under[i]++ else under[j]++ }
        // under: quanti vanno disegnati prima. In caso di giro vizioso si prende il più lontano.
        for (k in 0 until n) { var best = -1; for (i in 0 until n) if (under[i] >= 0 && (best < 0 || under[i] < under[best] || under[i] == under[best] && dist[i] > dist[best])) best = i
            rank[k] = best; under[best] = -1; for (i in 0 until n) if (under[i] > 0 && over[i][best]) under[i]-- }
    }
    /** 1 se [a] sta davanti a [b], -1 se sta dietro, 0 se il piano non basta a dirlo. */
    private fun front(a: Body, b: Body): Int {
        var best = -.06f; var out = 0
        for (t in 0..1) { val p = if (t == 0) a else b; val q = if (t == 0) b else a; if (p.kind.ball) continue; val m = p.m; val n = q.m
            for (i in 0..2) { val d = (q.x - p.x) * m[i] + (q.y - p.y) * m[3 + i] + (q.z - p.z) * m[6 + i]
                val r = if (q.kind.ball) q.hx else q.hx * abs(m[i] * n[0] + m[3 + i] * n[3] + m[6 + i] * n[6]) + q.hy * abs(m[i] * n[1] + m[3 + i] * n[4] + m[6 + i] * n[7]) + q.hz * abs(m[i] * n[2] + m[3 + i] * n[5] + m[6 + i] * n[8])
                val gap = abs(d) - p.half(i) - r; if (gap <= best) continue
                val g = if (d < 0) -1f else 1f; val eye = ((ex - p.x) * m[i] + (ey - p.y) * m[3 + i] + (ez - p.z) * m[6 + i]) * g - p.half(i) - gap / 2
                best = gap; out = if (eye > 0 == (t == 0)) -1 else 1 } }
        return out
    }

    // ---- Oggetti ----

    private val pts = FloatArray(8); private val holes = FloatArray(72)
    private fun box(c: Canvas, b: Body) {
        val m = b.m; val q = b.sq; val give = when (b.kind) { Body.Kind.CUSHION -> 1f; Body.Kind.JELLY -> 1.15f; Body.Kind.PAD -> .8f; else -> .16f }; val hx = b.hx * (1 + give * (q[0] - (q[1] + q[2]) * .45f)); val hy = b.hy * (1 + give * (q[1] - (q[0] + q[2]) * .45f)); val hz = b.hz * (1 + give * (q[2] - (q[0] + q[1]) * .45f)); val hs = floatArrayOf(hx, hy, hz)
        if (b.kind == Body.Kind.WOOD && b.wy == 0f) pole(c, b)
        if (!put(b.x, b.y, b.z)) return; if (sd < 1.2f) return; val k = focal / sd; val soft = b.kind == Body.Kind.CUSHION; val jelly = b.kind == Body.Kind.JELLY
        val bevel = min(hx, min(hy, hz)) * if (soft) .42f else if (jelly) .34f else .3f; val base = if (soft) cushions[b.tone] else if (jelly) jellies[b.tone] else when (b.kind) { Body.Kind.CORN -> if (b.fuse >= 0 && (b.fuse * 24).toInt() % 2 == 0) 0xFFFFE04A.toInt() else 0xFFFFF6E6.toInt(); Body.Kind.PAD -> 0xFF5B8DF5.toInt(); Body.Kind.WOOD -> 0xFFB9774A.toInt(); Body.Kind.RAFT -> 0xFFDCE8FF.toInt(); else -> 0xFFE9B677.toInt() }
        val f = art.fill; val line = art.line; var n = 0; val big = b.reach * k; if (sx + big < 0 || sx - big > width || sy + big < 0 || sy - big > height) return
        for (i in 0..2) {
            val x = ex - b.x; val y = ey - b.y; val z = ez - b.z; val d = x * m[i] + y * m[3 + i] + z * m[6 + i]; if (abs(d) <= hs[i]) continue
            val g = if (d < 0) -1f else 1f; face(b, hs, i, g, hs[i] - bevel, bevel); if (!ok) return
            for (j in 0..7) rimPts[n * 8 + j] = pts[j]; seen[n * 2] = i; seen[n * 2 + 1] = g.toInt(); n++
        }
        if (n == 0) return
        // Sagoma morbida, leggermente più scura: fa da bordo e da spessore.
        val rim = mix(base, 0xFF6A3A6E.toInt(), .2f); val see = if (jelly) 0xCC else 0xFF
        f.color = rim and 0xFFFFFF or (see shl 24); puffy(c, rimPts, hullOf(n * 4), bevel * k)
        for (q in 0 until n) {
            val i = seen[q * 2]; val g = seen[q * 2 + 1].toFloat(); val lit = max(0f, (m[i] * LX + m[3 + i] * LY + m[6 + i] * LZ) * g)
            val tone = if (lit > .5f) mix(base, -1, (lit - .5f) * .7f) else mix(mix(base, 0xFF7A4A9A.toInt(), .26f), base, lit * 2f)
            face(b, hs, i, g, hs[i], bevel * 1.15f); if (!ok) continue
            f.color = if (jelly) tone and 0xFFFFFF or (0x99 shl 24) else tone; for (j in 0..3) idx[j] = j; puffy(c, pts, 4, bevel * .65f * k)
            if (min(hx, min(hy, hz)) * k > 5f || b.kind == Body.Kind.PAD) detail(c, b, hs, i, g, k, tone, soft, jelly)
        }
    }
    private val rimPts = FloatArray(24)
    /** Involucro convesso dei primi [n] punti di [rimPts]: gli indici, in ordine, in [idx]. */
    private fun hullOf(n: Int): Int = convex(rimPts, n)
    /** Poligono convesso gonfiato di [r], con gli angoli tondi: un solo riempimento, senza contorni, che per la scheda grafica costa pochissimo. */
    private fun puffy(c: Canvas, p: FloatArray, n: Int, r: Float) {
        if (n < 3) return; var area = 0f; for (i in 0 until n) { val a = idx[i] * 2; val b = idx[(i + 1) % n] * 2; area += p[a] * p[b + 1] - p[b] * p[a + 1] }; val o = if (area > 0) r else -r; shape.rewind(); var pnx = 0f; var pny = 0f
        for (i in -1..n) {
            val a = idx[(i + n) % n] * 2; val b = idx[(i + 1) % n] * 2; val dx = p[b] - p[a]; val dy = p[b + 1] - p[a + 1]; val l = hypot(dx, dy); val nx = if (l < .01f) pnx else dy / l * o; val ny = if (l < .01f) pny else -dx / l * o
            if (i >= 0) { val x = p[a]; val y = p[a + 1]; if (i == 0) shape.moveTo(x + nx, y + ny) else {
                val bx = pnx + nx; val by = pny + ny; val q = 2 * r * r / max(bx * bx + by * by, r * r * .7f); shape.lineTo(x + pnx, y + pny); shape.quadTo(x + bx * q, y + by * q, x + nx, y + ny) } }
            pnx = nx; pny = ny
        }
        shape.close(); c.drawPath(shape, art.fill)
    }
    private val seen = IntArray(6); private var ok = false
    /** I quattro angoli di una faccia, ristretti di [cut]. */
    private fun face(b: Body, hs: FloatArray, i: Int, g: Float, h: Float, cut: Float) {
        val u = (i + 1) % 3; val v = (i + 2) % 3; ok = true
        for (j in 0..3) { on(b, i, h * g, u, (hs[u] - cut) * if (j == 0 || j == 3) 1 else -1, v, (hs[v] - cut) * if (j < 2) 1 else -1); if (!ok) return; pts[j * 2] = sx; pts[j * 2 + 1] = sy }
    }
    private fun on(b: Body, i: Int, h: Float, u: Int, p: Float, v: Int, q: Float) { val m = b.m; if (!put(b.x + m[i] * h + m[u] * p + m[v] * q, b.y + m[3 + i] * h + m[3 + u] * p + m[3 + v] * q, b.z + m[6 + i] * h + m[6 + u] * p + m[6 + v] * q)) ok = false }
    /** Bottone e pieghe sui cuscini, buchi sui biscotti, riflessi sulle gelatine. */
    private fun detail(c: Canvas, b: Body, hs: FloatArray, i: Int, g: Float, k: Float, tone: Int, soft: Boolean, jelly: Boolean) {
        val u = (i + 1) % 3; val v = (i + 2) % 3; val hu = hs[u]; val hv = hs[v]; val h = hs[i] * g; val line = art.line; val f = art.fill; val small = min(hu, hv)
        if (soft) {
            line.color = mix(tone, 0xFF5A2A6A.toInt(), .2f); line.strokeWidth = k * .035f; val reach = small * .42f
            on(b, i, h, u, 0f, v, 0f); val x = sx; val y = sy; for (j in 0..3) { on(b, i, h, u, reach * if (j < 2) 1 else -1, v, reach * if (j % 2 == 0) 1 else -1); c.drawLine(x, y, sx, sy, line) }
            f.color = mix(tone, -1, .45f); c.drawCircle(x, y, k * min(.075f, small * .3f), f)
        } else if (jelly) {
            line.color = 0x99FFFFFF.toInt(); line.strokeWidth = k * .07f; on(b, i, h, u, hu * .55f, v, hv * .6f); val x = sx; val y = sy; on(b, i, h, u, hu * .55f, v, hv * .05f); c.drawLine(x, y, sx, sy, line); on(b, i, h, u, hu * .55f, v, -hv * .25f); c.drawPoint(sx, sy, line)
        } else if (b.kind == Body.Kind.CORN) {
            if (i == 1) { if (g > 0) { val rnd = Random(b.tone); repeat(9) { on(b, i, h + .04f, u, (rnd.nextFloat() * 2 - 1) * hu * .66f, v, (rnd.nextFloat() * 2 - 1) * hv * .66f); f.color = if (it % 3 == 0) 0xFFFFD75E.toInt() else 0xFFFFF7DF.toInt(); c.drawCircle(sx, sy, k * .13f, f) } } }
            else { f.color = mix(0xFFF0405A.toInt(), tone, .12f); val across = if (i == 0) v else u; val hw = hs[across]; for (q in -1..1) { ok = true; shape.rewind(); for (n in 0..3) { val a = (q * .58f + if (n == 0 || n == 3) -.15f else .15f) * hw; val e = hs[1] * if (n < 2) .86f else -.86f; on(b, i, h, across, a, 1, e); if (n == 0) shape.moveTo(sx, sy) else shape.lineTo(sx, sy) }; shape.close(); if (ok) c.drawPath(shape, f) } }
        } else if (b.kind == Body.Kind.PAD) {
            if (i == 1 && g > 0) for (e in 0..1) { shape.rewind(); for (n in 0..15) { val a = n * .41888f; on(b, i, h, u, cos(a) * hu * (.72f - e * .36f), v, sin(a) * hv * (.72f - e * .36f)); if (n == 0) shape.moveTo(sx, sy) else shape.lineTo(sx, sy) }; shape.close(); line.color = -1; line.strokeWidth = k * .07f; c.drawPath(shape, line) }
        } else if (b.kind == Body.Kind.WOOD || b.kind == Body.Kind.RAFT) {
            line.color = mix(tone, if (b.kind == Body.Kind.WOOD) 0xFF5A2E1C.toInt() else 0xFF6B8AD6.toInt(), .35f); line.strokeWidth = k * .03f; val far = if (hu > hv) u else v; val near = if (far == u) v else u; for (q in -1..1) { on(b, i, h, far, hs[far] * (q * .55f - .2f), near, hs[near] * q * .3f); val x = sx; val y = sy; on(b, i, h, far, hs[far] * (q * .55f + .2f), near, hs[near] * q * .3f); c.drawLine(x, y, sx, sy, line) }
        } else {
            f.color = mix(tone, 0xFF8A4A2A.toInt(), .45f); val nu = max(1, (hu / .28f).toInt()); val nv = max(1, (hv / .28f).toInt())
            var n = 0; for (p in 0 until min(nu, 6)) for (q in 0 until min(nv, 6)) { on(b, i, h, u, hu * ((p + .5f) / min(nu, 6) * 2 - 1) * .84f, v, hv * ((q + .5f) / min(nv, 6) * 2 - 1) * .84f); holes[n++] = sx; holes[n++] = sy }
            line.color = f.color; line.strokeWidth = k * .068f; c.drawPoints(holes, 0, n, line)
        }
    }
    private fun pole(c: Canvas, b: Body) { if (!put(b.x, 0f, b.z)) return; val x = sx; val y = sy; if (!put(b.x, b.y, b.z)) return; art.line.color = 0xFF8A5638.toInt(); art.line.strokeWidth = focal / sd * .2f; c.drawLine(x, y, sx, sy, art.line); art.fill.color = 0xFFFFCB57.toInt(); c.drawCircle(sx, sy, focal / sd * .22f, art.fill) }
    private fun balloon(c: Canvas, b: Body) {
        if (!put(b.x, b.y, b.z)) return; val k = focal / sd; val x = sx; val y = sy; val r = b.hx * k; val f = art.fill; val l = art.line; val base = jellies[b.tone]
        l.color = 0xB3FFFFFF.toInt(); l.strokeWidth = k * .025f; for (q in game.solid.bodies) if (q.tie === b) for (i in 0..3) { val u = q.hx * if (i and 1 == 0) .85f else -.85f; val v = q.hz * if (i and 2 == 0) .85f else -.85f; ok = true; on(q, 1, q.hy, 0, u, 2, v); if (ok) c.drawLine(x, y + r * 1.1f, sx, sy, l) }
        c.save(); c.translate(x, y); c.rotate(sin(clock * 1.7f + b.x) * 4f); f.color = mix(base, 0xFF6A3A6E.toInt(), .2f); shape.rewind(); shape.moveTo(0f, r * .95f); shape.lineTo(-r * .16f, r * 1.2f); shape.lineTo(r * .16f, r * 1.2f); shape.close(); c.drawPath(shape, f); f.color = base; c.drawOval(-r * .94f, -r * 1.06f, r * .94f, r * 1.04f, f); f.color = 0x59FFFFFF; c.drawOval(-r * .62f, -r * .78f, -r * .08f, -r * .12f, f); c.restore()
    }
    /** Di quanto una palla è ruotata, vista dalla cinepresa. */
    private fun roll(b: Body): Float { val m = b.m; return Math.toDegrees(atan2(m[1] * rt[0] + m[4] * rt[1] + m[7] * rt[2], m[1] * up[0] + m[4] * up[1] + m[7] * up[2]).toDouble()).toFloat() }

    private fun fluff(c: Canvas, b: Body) {
        if (!put(b.x, b.y, b.z)) return; val r = focal / sd * b.hx; val near = game.state == Sling.State.FLY && hypot(b.x - game.pip.x, b.z - game.pip.z) < 3f
        c.save(); c.translate(sx, sy); c.rotate(roll(b) + if (near && !game.solid.awake) sin(clock * 40f) * 3f else 0f); val s = 1 + sin(clock * 3f + b.x * 4) * .025f; c.scale(2 - s, s)
        art.fluff(c, coats[b.tone % 3], r, 0f, 0f, (clock + b.x * 3 + b.z) % 3.1f > 2.95f)
        if (b.armor > 0) { val f = art.fill; f.color = 0xFFB9743F.toInt(); c.drawArc(-r * 1.12f, -r * 1.2f, r * 1.12f, r * .75f, 180f, 180f, true, f); f.color = 0xFFDDA064.toInt(); c.drawRoundRect(-r * 1.2f, -r * .42f, r * 1.2f, -r * .16f, r * .13f, r * .13f, f); c.drawCircle(0f, -r * 1.18f, r * .16f, f); f.color = 0x40FFFFFF; c.drawOval(-r * .7f, -r * 1.02f, -r * .15f, -r * .6f, f) }
        c.restore()
    }
    private fun me(c: Canvas, x: Float, y: Float, z: Float, r: Float, b: Body?) {
        if (!put(x, y, z)) return; val k = focal / sd * r / (pip.width * .35f)
        c.save(); c.translate(sx, sy); if (b != null) c.rotate(if (game.state == Sling.State.FLY) roll(b) else 0f); val q = (b?.sq?.minOrNull() ?: 0f).coerceAtLeast(-.3f); c.scale(k * (1 - q * .7f), k * (1 + q)); c.translate(-pip.width / 2f, -pip.height / 2f); pip.draw(c); c.restore()
    }
    /** Scia di sbuffi dietro a Pip in volo. */
    private fun trail(c: Canvas) { for (q in wake) if (put(q[0], q[1], q[2])) { val t = 1 - q[3] / .45f; art.fill.color = ((120 * t).toInt() shl 24) or if (game.spent) hue(game.power) and 0xFFFFFF else 0xFFFFFF; c.drawCircle(sx, sy, focal / sd * (if (game.spent) .42f else .3f) * t, art.fill) } }

    // ---- Fionda ----

    private val held3 = FloatArray(3)
    /** Dove sta Pip mentre si tira indietro l'elastico. */
    private fun pulled(): FloatArray { val a = game.angle - yaw * if (held) 1f else 0f; val k = if (held) pull * 1.25f else 0f; held3[0] = game.spotX + sin(a) * k; held3[1] = Sling.SEAT - k * .38f; held3[2] = game.spotZ + cos(a) * k; return held3 }
    private fun sling(c: Canvas) {
        val band = hue(if (game.state == Sling.State.FLY) game.power else game.queue.firstOrNull() ?: game.power)
        val a = game.angle; val x = game.spotX - sin(a) * .1f; val z = game.spotZ - cos(a) * .1f; val rx = cos(a); val rz = -sin(a); val line = art.line; val aim = game.state == Sling.State.AIM; val o = pulled(); val f = art.fill
        // Traccia: palline in aria e la loro ombra a terra, che fa capire la profondità.
        if (aim && dots > 0) {
            val show = if (stage in 1..Castles.WORLD || game.endless && game.level < 4) dots else max(6, (dots * .72f).toInt())
            for (i in 0 until min(show, dots) step 1) { val px = trail[i * 3]; val py = trail[i * 3 + 1]; val pz = trail[i * 3 + 2]; val fade = 1 - .6f * i / dots
                if (py > 0 && hypot(px, pz) < Sling.EDGE && put(px, .02f, pz)) { f.color = 0x33204A5A; val k = focal / sd; c.drawOval(sx - k * .1f, sy - k * .045f, sx + k * .1f, sy + k * .045f, f) }
                if (put(px, py, pz)) { f.color = ((255 * fade).toInt() shl 24) or 0xFFFFFF; c.drawCircle(sx, sy, focal / sd * .1f, f) } }
            if (show == dots) { val i = dots - 1; if (put(trail[i * 3], trail[i * 3 + 1], trail[i * 3 + 2])) { line.color = 0xF2FFFFFF.toInt(); line.strokeWidth = focal / sd * .07f; c.drawCircle(sx, sy, focal / sd * (.42f + sin(clock * 8) * .04f), line) } }
        }
        fun post(s: Int) { if (!put(x, .3f, z)) return; val x0 = sx; val y0 = sy; if (!put(x + rx * s * .7f, .5f, z + rz * s * .7f)) return; val x1 = sx; val y1 = sy; if (!put(x + rx * s * .8f, 1.42f, z + rz * s * .8f)) return; val k = focal / sd
            shape.rewind(); shape.moveTo(x0, y0); shape.quadTo(x1, y1, sx, sy); line.color = 0xFF9A5F3C.toInt(); line.strokeWidth = k * .2f; c.drawPath(shape, line); line.color = 0xFFC98A5C.toInt(); line.strokeWidth = k * .1f; c.drawPath(shape, line); f.color = band; c.drawCircle(sx, sy, k * .15f, f) }
        fun strap(s: Int, from: Float) { if (!put(x + rx * s * .8f, 1.36f, z + rz * s * .8f)) return; val x0 = sx; val y0 = sy; if (!put(o[0] + rx * s * .42f, o[1] - .05f, o[2] + rz * s * .42f)) return; line.color = band; line.strokeWidth = focal / sd * from; c.drawLine(x0, y0, sx, sy, line) }
        if (put(x, -.02f, z)) { val x0 = sx; val y0 = sy; if (put(x, .34f, z)) { val k = focal / sd; line.color = 0xFF9A5F3C.toInt(); line.strokeWidth = k * .26f; c.drawLine(x0, y0, sx, sy, line); line.color = 0xFFC98A5C.toInt(); line.strokeWidth = k * .14f; c.drawLine(x0, y0, sx, sy, line) } }
        post(-1); post(1)
        if (aim) { val shaky = if (held && pull > .85f) sin(clock * 60f) * .012f else 0f; strap(-1, .1f); strap(1, .1f); me(c, o[0] + rx * shaky, o[1], o[2] + rz * shaky, Sling.SIZE, null)
            if (held && pull > .02f && put(o[0], o[1] - .12f, o[2])) { val k = focal / sd; line.color = band; line.strokeWidth = k * .11f; c.drawArc(sx - k * .5f, sy - k * .1f, sx + k * .5f, sy + k * .42f, 8f, 164f, false, line) } }
        else if (game.state == Sling.State.FLY) { if (put(x - rx * .8f, 1.36f, z - rz * .8f)) { val x0 = sx; val y0 = sy; if (put(x + rx * .8f, 1.36f, z + rz * .8f)) { line.color = band; line.strokeWidth = focal / sd * .09f; val q = sin(game.time * 50f) * (1 - game.time * 2) * focal / sd * .3f; shape.rewind(); shape.moveTo(x0, y0); shape.quadTo((x0 + sx) / 2, (y0 + sy) / 2 + q, sx, sy); c.drawPath(shape, line) } } }
        else me(c, game.pip.x, game.pip.y, game.pip.z, Sling.SIZE, null)
    }

    // ---- Scritte ----

    private fun hue(p: Power) = when (p) { Power.PUFF -> 0xFFFF6F91.toInt(); Power.TRIO -> 0xFF8468F0.toInt(); Power.DASH -> 0xFFFF8A2B.toInt(); Power.SLAM -> 0xFF2FA4DC.toInt() }
    /** Simbolo di un potere: palla che cresce, tre palline, freccia in avanti, freccia in giù. */
    private fun badge(c: Canvas, p: Power, x: Float, y: Float, r: Float) {
        val f = art.fill; val l = art.line; f.color = -1; c.drawCircle(x, y, r * 1.14f, f); f.color = hue(p); c.drawCircle(x, y, r, f); f.color = -1; l.color = -1; l.strokeWidth = r * .2f
        when (p) {
            Power.PUFF -> { c.drawCircle(x, y, r * .26f, f); l.strokeWidth = r * .14f; c.drawCircle(x, y, r * .58f, l) }
            Power.TRIO -> { c.drawCircle(x, y - r * .36f, r * .26f, f); c.drawCircle(x - r * .4f, y + r * .3f, r * .26f, f); c.drawCircle(x + r * .4f, y + r * .3f, r * .26f, f) }
            Power.DASH -> for (i in 0..1) { val q = x - r * .3f + i * r * .42f; c.drawLine(q - r * .14f, y - r * .38f, q + r * .2f, y, l); c.drawLine(q + r * .2f, y, q - r * .14f, y + r * .38f, l) }
            Power.SLAM -> { c.drawLine(x, y - r * .5f, x, y + r * .28f, l); c.drawLine(x - r * .34f, y - r * .04f, x, y + r * .32f, l); c.drawLine(x + r * .34f, y - r * .04f, x, y + r * .32f, l); c.drawLine(x - r * .42f, y + r * .58f, x + r * .42f, y + r * .58f, l) }
        }
    }

    override fun hud(c: Canvas) {
        if (phase != Phase.PLAY || done && !game.endless) return; val w = width.toFloat(); val f = art.fill; val y = safeTop + context.dp(34f); val ready = game.state == Sling.State.AIM || game.state == Sling.State.WALK
        // I tiri che restano, col loro potere: il primo, più grande, è quello sulla fionda.
        var x = context.dp(30f); game.queue.take(4).forEachIndexed { i, p -> val r = context.dp(if (i == 0 && ready) 15f + sin(clock * 4) * .6f else 9.5f); badge(c, p, x, y, r); x += context.dp(if (i == 0 && ready) 31f else 24f) }
        type.color = text; if (game.queue.size > 4) { type.textSize = context.dp(15f); c.drawText("+${game.queue.size - 4}", x + context.dp(2f), y + context.dp(5f), type) }
        val left = game.fluffs; val q = min(context.dp(10f), w * .8f / max(1, left.size) / 2.5f); left.forEachIndexed { i, b -> c.save(); c.translate(w / 2 + (i - (left.size - 1) / 2f) * q * 2.5f, safeTop + context.dp(68f)); art.fluff(c, coats[b.tone % 3], q, 0f, 0f, false); c.restore() }
        if (intro < 2.2f) { type.textSize = context.dp(26f); type.alpha = (255 * min(1f, (2.2f - intro) * 2)).toInt(); c.drawText(tr(R.string.sling_castle, if (game.endless) game.level else stage), w / 2, safeTop + context.dp(118f), type); type.alpha = 255 }
        if (game.state == Sling.State.CLEAR) { type.textSize = context.dp(26f); c.drawText(tr(R.string.sling_clear), w / 2, safeTop + context.dp(118f), type) }
        val aim = game.state == Sling.State.AIM && !held && !looking && game.time > .8f && intro > 1.5f; val p = if (game.state == Sling.State.FLY) game.power else game.queue.firstOrNull() ?: Power.PUFF; val new = known shr p.ordinal and 1 == 0
        val tip = when {
            game.state == Sling.State.FLY && new && !game.spent -> R.string.sling_now
            aim && stage == 1 && game.used == 0 -> R.string.sling_learn_1
            aim && new -> when (p) { Power.PUFF -> R.string.sling_puff; Power.TRIO -> R.string.sling_trio; Power.DASH -> R.string.sling_dash; Power.SLAM -> R.string.sling_slam }
            aim && stage == 2 -> R.string.sling_learn_3; aim && stage == 4 -> R.string.sling_look; else -> 0 }
        if (tip != 0) { type.textSize = context.dp(16f); val s = tr(tip); val half = type.measureText(s) / 2 + context.dp(16f); val by = height - safeBottom - context.dp(46f); f.color = 0xE6FFFFFF.toInt(); c.drawRoundRect(w / 2 - half, by - context.dp(24f), w / 2 + half, by + context.dp(14f), context.dp(19f), context.dp(19f), f); c.drawText(s, w / 2, by + context.dp(1f), type) }
    }
    /** Fine del castello: titolo, stelle che saltano fuori una alla volta e, sotto, i tasti veri. */
    private fun result(c: Canvas) {
        val w = width.toFloat(); val win = game.state == Sling.State.WON; c.drawColor(((195 * min(1f, shown * 4)).toInt() shl 24) or 0xFFFFFF); type.color = text; type.textSize = context.dp(30f); c.drawText(tr(if (win) R.string.sling_clear else R.string.sling_lost), w / 2, height * .34f, type)
        if (win) for (i in 0..2) { val t = ((shown - .2f - i * .22f) / .3f).coerceIn(0f, 1f); val k = context.dp(if (i == 1) 34f else 27f) * if (t < 1) t * (1 + (1 - t) * 1.6f) else 1f; val x = w / 2 + (i - 1) * context.dp(76f); val y = height * .445f + if (i == 1) -context.dp(8f) else 0f
            art.fill.color = 0x333A2350; c.drawCircle(x, y, context.dp(9f), art.fill); if (i < game.stars && k > 0) { c.save(); c.translate(x, y); c.rotate((i - 1) * 9f); art.star(c, k); c.restore() } }
        type.color = text; type.textSize = context.dp(16f); val par = Castles.plan(stage).par
        c.drawText(if (!win) tr(R.string.sling_left, game.fluffs.size) else if (game.stars == 3) tr(R.string.sling_perfect) else resources.getQuantityString(R.plurals.sling_par, par, par), w / 2, height * if (win) .53f else .4f, type)
    }
    override fun titleY() = safeTop + context.dp(124f)
    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.sling_reached, game.level) else tr(R.string.sling_best, game.level, best), tr(R.string.tap_again))
        else listOf(tr(R.string.sling_endless), tr(R.string.sling_1), tr(R.string.sling_2), tr(R.string.sling_3), if (best > 0) tr(R.string.best, best) else "", tr(R.string.tap_play))

    private companion object {
        const val DUST = 0; const val CRUMB = 1; const val CORN = 2
        const val NEAR = .35f; const val MIN = .12f; const val LX = -.42f; const val LY = .82f; const val LZ = .39f; const val SX = .42f; const val SZ = -.36f
        val RINGS = listOf(9.9f to .45f, 8.2f to .8f, 6.2f to .62f, 4.2f to 1f)
    }
}

/** Le stelle prese, castello per castello. */
class SlingBook(c: Context) {
    private val prefs = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
    private fun all() = (prefs.getString("slingStars", null) ?: "").padEnd(Castles.COUNT, '0')
    fun stars(level: Int) = all()[level - 1].digitToIntOrNull()?.coerceIn(0, 3) ?: 0
    val total get() = (1..Castles.COUNT).sumOf { stars(it) }
    /** Si può saltare un castello, non due: così nessuno resta bloccato. */
    fun open(level: Int) = level <= 2 || stars(level) > 0 || stars(level - 1) > 0 || stars(level - 2) > 0
    fun earn(level: Int, n: Int) { if (n > stars(level)) prefs.edit().putString("slingStars", all().replaceRange(level - 1, level, "$n")).apply() }
}

/** La mappa: quattro mondi, i castelli con le loro stelle e la modalità infinita. */
@SuppressLint("ViewConstructor")
class SlingHome(ctx: Context, play: (Int) -> Unit) : android.widget.ScrollView(ctx) {
    init {
        val p = Palette.app(ctx); val book = SlingBook(ctx); val match = android.view.ViewGroup.LayoutParams.MATCH_PARENT; val wrap = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
        setBackgroundColor(p.card); clipToPadding = false; isFillViewport = true
        setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); android.view.WindowInsets.CONSUMED }
        fun space(top: Int) = android.widget.LinearLayout.LayoutParams(match, wrap).apply { topMargin = ctx.dp(top) }
        val column = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL; pad(20, 24) }; addView(column)
        column.addView(ctx.label(tr(R.string.g_sling), 30f, p.text, true).apply { isAccessibilityHeading = true })
        column.addView(ctx.label(tr(R.string.sling_total, book.total, Castles.COUNT * 3), 15f, p.muted), space(8))
        for ((w, name) in intArrayOf(R.string.sling_w1, R.string.sling_w2, R.string.sling_w3, R.string.sling_w4).withIndex()) {
            column.addView(ctx.label(tr(name), 18f, p.text, true).apply { isAccessibilityHeading = true }, space(if (w == 0) 22 else 26))
            for (row in 0..1) column.addView(android.widget.LinearLayout(ctx).apply {
                for (i in 0..2) { val l = w * Castles.WORLD + row * 3 + i + 1; addView(Cell(ctx, l, w, book.stars(l), book.open(l)) { play(l) }, android.widget.LinearLayout.LayoutParams(0, ctx.dp(84), 1f).apply { if (i > 0) marginStart = ctx.dp(10) }) }
            }, space(10))
        }
        val best = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE).getInt(Game.SLING.key, 0)
        column.addView(android.widget.LinearLayout(ctx).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL; pad(20, 18); background = tappable(p.ripple, ctx.dp(24f), round(p.field, ctx.dp(24f))); setOnClickListener { play(0) }
            addView(android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL; addView(ctx.label(tr(R.string.sling_endless), 19f, p.text, true)); addView(ctx.label(tr(R.string.sling_endless_how), 14f, p.muted), space(5)) }, android.widget.LinearLayout.LayoutParams(0, wrap, 1f))
            if (best > 0) addView(ctx.label("$best", 18f, p.accentText, true))
        }, space(28))
    }
    private class Cell(ctx: Context, private val level: Int, world: Int, private val stars: Int, private val open: Boolean, go: () -> Unit) : android.view.View(ctx) {
        private val art = Art(); private val p = Palette.app(ctx); private val hue = intArrayOf(0xFF6CC58A.toInt(), 0xFFB08CF5.toInt(), 0xFFFF9A6B.toInt(), 0xFF55B9DD.toInt())[world]
        private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL) }
        init { background = if (open) tappable(p.ripple, ctx.dp(22f), round(hue, ctx.dp(22f))) else round(p.field, ctx.dp(22f)); contentDescription = tr(R.string.sling_castle, level) + ". " + if (open) resources.getQuantityString(R.plurals.sling_stars, stars, stars) else tr(R.string.sling_locked); if (open) setOnClickListener { go() } }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); type.textSize = context.dp(25f); type.color = if (open) 0xFF1B1310.toInt() else p.muted and 0xFFFFFF or (0x80 shl 24); c.drawText("$level", w / 2, h * .5f, type)
            if (open) for (i in 0..2) { c.save(); c.translate(w / 2 + (i - 1) * context.dp(19f), h * .74f); if (i < stars) { art.fill.color = 0x40000000; art.star(c, context.dp(7f)) } else { art.fill.color = 0x33000000; c.drawCircle(0f, 0f, context.dp(3.5f), art.fill) }; c.restore() }
            else { val x = w / 2; val y = h * .72f; val k = context.dp(6f); art.fill.color = type.color; c.drawRoundRect(x - k, y - k * .3f, x + k, y + k * 1.1f, k * .3f, k * .3f, art.fill); art.line.color = type.color; art.line.strokeWidth = k * .35f; c.drawArc(x - k * .6f, y - k * 1.2f, x + k * .6f, y + k * .4f, 180f, 180f, false, art.line) }
        }
    }
}

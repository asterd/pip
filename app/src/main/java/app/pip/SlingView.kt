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
class SlingView(ctx: Context, quit: () -> Unit) : Stage(ctx, Game.SLING.key, quit) {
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

    private var game = Sling()
    private val look get() = looks[(game.level - 1) / 2 % looks.size]
    override val text = 0xFF3A2350.toInt()
    override val score get() = game.score
    override val lives = -1
    override val skipTouch = true
    init { contentDescription = tr(R.string.sling_cd); pip.visibility = INVISIBLE }

    private var pull = 0f; private var yaw = 0f; private var held = false; private var px = 0f; private var py = 0f; private var cocked = false
    private val trail = FloatArray(300); private var dots = 0; private val byes = ArrayList<Bye>(); private val wake = ArrayList<FloatArray>()
    private var learnt = prefs.getBoolean("slingPuff", false); private var ring = -1f; private val ringAt = FloatArray(3); private var intro = 0f
    private val sky = Paint(); private var skyFor = -1; private var coats = emptyList<Bitmap>(); private val shape = Path(); private val dark = Path()

    // Cinepresa: gira attorno al castello in coordinate polari, così passando da un lato all'altro non lo attraversa.
    private var ca = 0f; private var cr = 11.4f; private var ch = 3.5f; private var lx = 0f; private var ly = 1.7f; private var lz = 0f
    private var ex = 0f; private var ey = 0f; private var ez = 0f; private val rt = FloatArray(3); private val up = FloatArray(3); private val fw = FloatArray(3); private var focal = 1f; private var mx = 0f; private var my = 0f

    override fun arrange(w: Int, h: Int) {
        seat((w * .5f).toInt()); focal = min(w * 1.62f, h * .9f); mx = w / 2f; my = h * .5f; skyFor = -1
        val r = focal * Sling.FLUFF / 9f; if (coats.isEmpty()) coats = (0..2).map { Art.coat(it, r) }; aimCamera(1f)
    }
    override fun begin() { game = Sling(); byes.clear(); wake.clear(); held = false; pull = 0f; ring = -1f; intro = 0f; ca = -1.1f; cr = 15f; ch = 7f; lx = 0f; ly = 1.7f; lz = 0f; pip.settle() }

    // ---- Dita ----

    override fun touch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (game.state == Sling.State.AIM) { held = true; px = e.x; py = e.y; pull = 0f; cocked = false } else if (game.puff() && !learnt) { learnt = true; prefs.edit().putBoolean("slingPuff", true).apply() }
            MotionEvent.ACTION_MOVE -> if (held) {
                pull = ((e.y - py) / (height * .27f)).coerceIn(0f, 1f); yaw = (-(e.x - px) / width * 1.5f).coerceIn(-.9f, .9f)
                if (pull > MIN != cocked) { cocked = !cocked; buzz(HapticFeedbackConstants.CLOCK_TICK) }
            }
            MotionEvent.ACTION_UP -> if (held) { held = false; if (pull > MIN && game.state == Sling.State.AIM) { game.launch(yaw, force()); wake.clear(); chime?.hop(); pip.react(PipView.Mood.HAPPY, 1.5f); buzz(HapticFeedbackConstants.CONFIRM) }; pull = 0f }
            MotionEvent.ACTION_CANCEL -> { held = false; pull = 0f }
        }
    }
    private fun force() = ((pull - MIN) / (1 - MIN)).coerceIn(0f, 1f)

    // ---- Tempo ----

    override fun update(dt: Float) {
        intro += dt; if (ring >= 0) { ring += dt; if (ring > .5f) ring = -1f }
        byes.forEach { it.age += dt; it.y += dt * (1.2f + it.age) }; byes.removeAll { it.age > 2.2f }
        val n = kotlin.math.ceil(dt * 60f - .01f).toInt().coerceIn(1, 4); repeat(n) { if (phase == Phase.PLAY) for (e in game.step(dt / n).toList()) tell(e) }
        if (game.state == Sling.State.FLY && game.pip.speed > 3f) { wake += floatArrayOf(game.pip.x, game.pip.y, game.pip.z, 0f) }; wake.forEach { it[3] += dt }; wake.removeAll { it[3] > .45f }
        dots = if (held && pull > MIN && game.state == Sling.State.AIM) game.path(yaw, force(), trail) else 0
        aimCamera(1 - kotlin.math.exp(-dt * if (game.state == Sling.State.FLY) 3f else 4f))
    }

    private fun tell(e: Sling.Event) {
        val at = game.at; view(); val on = put(at[0], at[1], at[2]); val x = if (on) sx else width / 2f; val y = if (on) sy else height / 2f
        when (e) {
            Sling.Event.HIT -> { val k = min(1f, game.force / 14); burst(x, y, (4 + k * 14).toInt(), 0xE6FFFFFF.toInt(), push = .25f + k * .4f, size = .014f, fall = .2f); shake(k * .9f); chime?.pop(); if (k > .3f) buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.BOUNCE -> { burst(x, y, 6, look.dark, push = .25f); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Sling.Event.PUFF -> { ring = 0f; at.copyInto(ringAt); burst(x, y, 16, 0xFFFFFFFF.toInt(), push = .7f, size = .016f, fall = 0f); shake(.9f, .12f); chime?.hop(); pip.cuddle(); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Sling.Event.FREE -> { game.lost.forEach { byes += Bye(it.x, it.y, it.z, it.tone) }; game.lost.clear(); pop(if (game.streak > 1) "+${100 * game.streak}  x${game.streak}" else "+100", x, y - context.dp(20f)); burst(x, y, 12, 0xFFFF5F8F.toInt(), Bit.HEART, .5f, .016f, .1f); chime?.link(1 + game.streak * 2); pip.react(PipView.Mood.HAPPY, 1.2f); if (game.fluffs.isEmpty()) shake(.3f, .5f) }
            Sling.Event.STAR -> { pop(tr(R.string.sling_extra), x, y - context.dp(20f)); burst(x, y, 14, 0xFFFFC233.toInt(), Bit.STAR, .6f, .016f); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.SPLASH -> { pop(tr(R.string.sling_oops), width / 2f, height * .5f); chime?.burp() }
            Sling.Event.CLEAR -> { party(); chime?.win(); pip.cuddle(); buzz(HapticFeedbackConstants.CONFIRM) }
            Sling.Event.BUILD -> { intro = 0f; ca = -1.1f; cr = 15f; ch = 7f; byes.clear(); wake.clear() }
            Sling.Event.OVER -> end()
        }
    }

    // ---- Cinepresa e prospettiva ----

    private fun aimCamera(k: Float) {
        val g = game; val p = g.pip; val fly = g.state == Sling.State.FLY; val done = g.state == Sling.State.CLEAR
        var d = g.angle - ca; while (d > PI) d -= 2 * PI.toFloat(); while (d < -PI) d += 2 * PI.toFloat(); ca += d * k * if (g.state == Sling.State.WALK) .8f else 1f; if (done) ca += k * .12f
        val near = fly && p.y > -1f; val follow = if (near) .45f else 0f
        cr += ((if (done) 12.5f else g.far + if (fly) 2.6f else 4.5f) - cr) * k; ch += ((if (done) 5f else if (fly) 4.4f else 3.7f) - ch) * k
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
            when (b.kind) { Body.Kind.PIP -> if (game.state != Sling.State.AIM) { trail(c); me(c, b.x, b.y, b.z, b.hx, b) }; Body.Kind.FLUFF -> fluff(c, b); else -> box(c, b) } }
        game.star?.let { q -> val y = q[1] + sin(clock * 2.4f) * .12f; if (put(q[0], y, q[2])) { val k = focal / sd; f.color = 0x4DFFE79A; c.drawCircle(sx, sy, k * (.62f + sin(clock * 4) * .04f), f); c.save(); c.translate(sx, sy); c.scale(.45f + .55f * abs(cos(clock * 1.6f)), 1f); art.star(c, k * .3f); c.restore() } }
        for (b in byes) if (put(b.x + sin(b.age * 3 + b.x) * .2f, b.y, b.z)) { val r = focal / sd * Sling.FLUFF * min(1f, (2.2f - b.age) * 2); c.save(); c.translate(sx, sy); c.rotate(sin(b.age * 5) * 9f); art.fluff(c, coats[b.tone], r, 1f, 0f, false); c.restore() }
        if (ring >= 0 && put(ringAt[0], ringAt[1], ringAt[2])) { val t = ring / .5f; art.line.color = ((220 * (1 - t)).toInt() shl 24) or 0xFFFFFF; art.line.strokeWidth = focal / sd * .3f * (1 - t); c.drawCircle(sx, sy, focal / sd * Sling.BLAST * (.25f + .75f * sqrt(t)), art.line) }
        if (game.state == Sling.State.AIM || game.state == Sling.State.WALK || game.state == Sling.State.FLY && game.time < .5f) sling(c)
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
            if (b.y < -.2f || hypot(b.x, b.z) > Sling.EDGE - .2f || b.kind == Body.Kind.PIP && game.state == Sling.State.AIM) continue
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
        val o = (0 until n).sortedWith(compareBy({ hull[it * 2] }, { hull[it * 2 + 1] })); fun turn(a: Int, b: Int, c: Int) = (hull[b * 2] - hull[a * 2]) * (hull[c * 2 + 1] - hull[a * 2 + 1]) - (hull[b * 2 + 1] - hull[a * 2 + 1]) * (hull[c * 2] - hull[a * 2])
        var k = 0; for (p in o) { while (k >= 2 && turn(idx[k - 2], idx[k - 1], p) <= 1e-6f) k--; idx[k++] = p }; val t = k + 1; for (j in n - 2 downTo 0) { val p = o[j]; while (k >= t && turn(idx[k - 2], idx[k - 1], p) <= 1e-6f) k--; idx[k++] = p }; k--
        for (i in 0 until k) { flat[i * 3] = hull[idx[i] * 2]; flat[i * 3 + 1] = .01f; flat[i * 3 + 2] = hull[idx[i] * 2 + 1] }; trace(dark, k)
    }

    // ---- Chi sta davanti a chi ----

    private var rank = IntArray(0); private var over = Array(0) { BooleanArray(0) }; private var under = IntArray(0); private var dist = FloatArray(0)
    /** Dal più lontano al più vicino. Fra due solidi decide il piano che li separa: chi sta dalla parte della cinepresa va disegnato dopo. */
    private fun order(s: List<Body>) {
        val n = s.size; if (rank.size < n) { rank = IntArray(n + 8); under = IntArray(n + 8); dist = FloatArray(n + 8); over = Array(n + 8) { BooleanArray(n + 8) } }
        for (i in 0 until n) { val b = s[i]; dist[i] = (b.x - ex) * fw[0] + (b.y - ey) * fw[1] + (b.z - ez) * fw[2]; under[i] = 0 }
        for (i in 0 until n) for (j in i + 1 until n) { val f = front(s[i], s[j]); val k = if (f == 0) dist[i] < dist[j] else f > 0; over[i][j] = k; over[j][i] = !k; if (k) under[i]++ else under[j]++ }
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

    private val pts = FloatArray(8)
    private fun box(c: Canvas, b: Body) {
        val m = b.m; val wob = sin(b.wobble * 22f) * b.wobble * .09f; val hx = b.hx * (1 + wob); val hy = b.hy * (1 - wob * 1.4f); val hz = b.hz * (1 + wob); val hs = floatArrayOf(hx, hy, hz)
        if (!put(b.x, b.y, b.z)) return; if (sd < 1.2f) return; val k = focal / sd; val soft = b.kind == Body.Kind.CUSHION; val jelly = b.kind == Body.Kind.JELLY
        val bevel = min(hx, min(hy, hz)) * if (soft) .42f else if (jelly) .34f else .3f; val base = if (soft) cushions[b.tone] else if (jelly) jellies[b.tone] else 0xFFE9B677.toInt()
        val f = art.fill; val line = art.line; line.strokeWidth = 2 * bevel * k; var n = 0; shape.rewind()
        for (i in 0..2) {
            val x = ex - b.x; val y = ey - b.y; val z = ez - b.z; val d = x * m[i] + y * m[3 + i] + z * m[6 + i]; if (abs(d) <= hs[i]) continue
            val g = if (d < 0) -1f else 1f; face(b, hs, i, g, hs[i] - bevel, bevel); if (!ok) return
            shape.moveTo(pts[0], pts[1]); for (j in 1..3) shape.lineTo(pts[j * 2], pts[j * 2 + 1]); shape.close(); seen[n * 2] = i; seen[n * 2 + 1] = g.toInt(); n++
        }
        if (n == 0) return
        // Sagoma morbida, leggermente più scura: fa da bordo e da spessore.
        val rim = mix(base, 0xFF6A3A6E.toInt(), .2f); val see = if (jelly) 0xCC else 0xFF
        f.color = rim and 0xFFFFFF or (see shl 24); line.color = f.color; if (jelly) { fat.color = f.color; fat.strokeWidth = line.strokeWidth; c.drawPath(shape, fat) } else { c.drawPath(shape, line); c.drawPath(shape, f) }
        for (q in 0 until n) {
            val i = seen[q * 2]; val g = seen[q * 2 + 1].toFloat(); val lit = max(0f, (m[i] * LX + m[3 + i] * LY + m[6 + i] * LZ) * g)
            val tone = if (lit > .5f) mix(base, -1, (lit - .5f) * .7f) else mix(mix(base, 0xFF7A4A9A.toInt(), .26f), base, lit * 2f)
            face(b, hs, i, g, hs[i], bevel * 1.15f); if (!ok) continue; shape.rewind(); shape.moveTo(pts[0], pts[1]); for (j in 1..3) shape.lineTo(pts[j * 2], pts[j * 2 + 1]); shape.close()
            fat.color = if (jelly) tone and 0xFFFFFF or (0x99 shl 24) else tone; fat.strokeWidth = bevel * 1.3f * k; c.drawPath(shape, fat)
            detail(c, b, hs, i, g, k, tone, soft, jelly)
        }
    }
    private val fat = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL_AND_STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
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
        } else {
            f.color = mix(tone, 0xFF8A4A2A.toInt(), .45f); val nu = max(1, (hu / .28f).toInt()); val nv = max(1, (hv / .28f).toInt())
            for (p in 0 until min(nu, 6)) for (q in 0 until min(nv, 6)) { on(b, i, h, u, hu * ((p + .5f) / min(nu, 6) * 2 - 1) * .84f, v, hv * ((q + .5f) / min(nv, 6) * 2 - 1) * .84f); c.drawCircle(sx, sy, k * .034f, f) }
        }
    }
    /** Di quanto una palla è ruotata, vista dalla cinepresa. */
    private fun roll(b: Body): Float { val m = b.m; return Math.toDegrees(atan2(m[1] * rt[0] + m[4] * rt[1] + m[7] * rt[2], m[1] * up[0] + m[4] * up[1] + m[7] * up[2]).toDouble()).toFloat() }

    private fun fluff(c: Canvas, b: Body) {
        if (!put(b.x, b.y, b.z)) return; val r = focal / sd * b.hx; val near = game.state == Sling.State.FLY && hypot(b.x - game.pip.x, b.z - game.pip.z) < 3f
        c.save(); c.translate(sx, sy); c.rotate(roll(b) + if (near && !game.solid.awake) sin(clock * 40f) * 3f else 0f); val s = 1 + sin(clock * 3f + b.x * 4) * .025f; c.scale(2 - s, s)
        art.fluff(c, coats[b.tone], r, 0f, 0f, (clock + b.x * 3 + b.z) % 3.1f > 2.95f); c.restore()
    }
    private fun me(c: Canvas, x: Float, y: Float, z: Float, r: Float, b: Body?) {
        if (!put(x, y, z)) return; val k = focal / sd * r / (pip.width * .35f)
        c.save(); c.translate(sx, sy); if (b != null) c.rotate(if (game.state == Sling.State.FLY) roll(b) else 0f); c.scale(k, k); c.translate(-pip.width / 2f, -pip.height / 2f); pip.draw(c); c.restore()
    }
    /** Scia di sbuffi dietro a Pip in volo. */
    private fun trail(c: Canvas) { for (q in wake) if (put(q[0], q[1], q[2])) { val t = 1 - q[3] / .45f; art.fill.color = ((110 * t).toInt() shl 24) or 0xFFFFFF; c.drawCircle(sx, sy, focal / sd * .3f * t, art.fill) } }

    // ---- Fionda ----

    private val held3 = FloatArray(3)
    /** Dove sta Pip mentre si tira indietro l'elastico. */
    private fun pulled(): FloatArray { val a = game.angle - yaw * if (held) 1f else 0f; val k = if (held) pull * 1.25f else 0f; held3[0] = game.spotX + sin(a) * k; held3[1] = Sling.SEAT - k * .38f; held3[2] = game.spotZ + cos(a) * k; return held3 }
    private fun sling(c: Canvas) {
        val a = game.angle; val x = game.spotX - sin(a) * .1f; val z = game.spotZ - cos(a) * .1f; val rx = cos(a); val rz = -sin(a); val line = art.line; val aim = game.state == Sling.State.AIM; val o = pulled(); val f = art.fill
        // Traccia: palline in aria e la loro ombra a terra, che fa capire la profondità.
        if (aim && dots > 0) {
            val show = if (game.level <= 3) dots else max(6, (dots * max(.5f, 1 - game.level * .05f)).toInt())
            for (i in 0 until min(show, dots) step 1) { val px = trail[i * 3]; val py = trail[i * 3 + 1]; val pz = trail[i * 3 + 2]; val fade = 1 - .6f * i / dots
                if (py > 0 && hypot(px, pz) < Sling.EDGE && put(px, .02f, pz)) { f.color = 0x33204A5A; val k = focal / sd; c.drawOval(sx - k * .1f, sy - k * .045f, sx + k * .1f, sy + k * .045f, f) }
                if (put(px, py, pz)) { f.color = ((255 * fade).toInt() shl 24) or 0xFFFFFF; c.drawCircle(sx, sy, focal / sd * .1f, f) } }
            if (show == dots) { val i = dots - 1; if (put(trail[i * 3], trail[i * 3 + 1], trail[i * 3 + 2])) { line.color = 0xF2FFFFFF.toInt(); line.strokeWidth = focal / sd * .07f; c.drawCircle(sx, sy, focal / sd * (.42f + sin(clock * 8) * .04f), line) } }
        }
        fun post(s: Int) { if (!put(x, .3f, z)) return; val x0 = sx; val y0 = sy; if (!put(x + rx * s * .7f, .5f, z + rz * s * .7f)) return; val x1 = sx; val y1 = sy; if (!put(x + rx * s * .8f, 1.42f, z + rz * s * .8f)) return; val k = focal / sd
            shape.rewind(); shape.moveTo(x0, y0); shape.quadTo(x1, y1, sx, sy); line.color = 0xFF9A5F3C.toInt(); line.strokeWidth = k * .2f; c.drawPath(shape, line); line.color = 0xFFC98A5C.toInt(); line.strokeWidth = k * .1f; c.drawPath(shape, line); f.color = 0xFFFF6F91.toInt(); c.drawCircle(sx, sy, k * .15f, f) }
        fun band(s: Int, from: Float) { if (!put(x + rx * s * .8f, 1.36f, z + rz * s * .8f)) return; val x0 = sx; val y0 = sy; if (!put(o[0] + rx * s * .42f, o[1] - .05f, o[2] + rz * s * .42f)) return; line.color = 0xFFFF6F91.toInt(); line.strokeWidth = focal / sd * from; c.drawLine(x0, y0, sx, sy, line) }
        if (put(x, -.02f, z)) { val x0 = sx; val y0 = sy; if (put(x, .34f, z)) { val k = focal / sd; line.color = 0xFF9A5F3C.toInt(); line.strokeWidth = k * .26f; c.drawLine(x0, y0, sx, sy, line); line.color = 0xFFC98A5C.toInt(); line.strokeWidth = k * .14f; c.drawLine(x0, y0, sx, sy, line) } }
        post(-1); post(1)
        if (aim) { val shaky = if (held && pull > .85f) sin(clock * 60f) * .012f else 0f; band(-1, .1f); band(1, .1f); me(c, o[0] + rx * shaky, o[1], o[2] + rz * shaky, Sling.SIZE, null)
            if (held && pull > .02f && put(o[0], o[1] - .12f, o[2])) { val k = focal / sd; line.color = 0xFFFF6F91.toInt(); line.strokeWidth = k * .11f; c.drawArc(sx - k * .5f, sy - k * .1f, sx + k * .5f, sy + k * .42f, 8f, 164f, false, line) } }
        else if (game.state == Sling.State.FLY) { if (put(x - rx * .8f, 1.36f, z - rz * .8f)) { val x0 = sx; val y0 = sy; if (put(x + rx * .8f, 1.36f, z + rz * .8f)) { line.color = 0xFFFF6F91.toInt(); line.strokeWidth = focal / sd * .09f; val q = sin(game.time * 50f) * (1 - game.time * 2) * focal / sd * .3f; shape.rewind(); shape.moveTo(x0, y0); shape.quadTo((x0 + sx) / 2, (y0 + sy) / 2 + q, sx, sy); c.drawPath(shape, line) } } }
        else me(c, game.pip.x, game.pip.y, game.pip.z, Sling.SIZE, null)
    }

    // ---- Scritte ----

    override fun hud(c: Canvas) {
        if (phase != Phase.PLAY) return; val w = width.toFloat(); val f = art.fill; val y = safeTop + context.dp(34f); val r = context.dp(11f); val x = context.dp(28f)
        f.color = 0x99FFFFFF.toInt(); c.drawRoundRect(x - r * 1.7f, y - r * 1.6f, x + r * 1.9f + type.apply { textSize = context.dp(20f) }.measureText("×${game.throws}"), y + r * 1.6f, r * 1.6f, r * 1.6f, f)
        f.color = pip.skin.top; c.drawCircle(x - r * .7f, y - r * .75f, r * .4f, f); c.drawCircle(x + r * .7f, y - r * .75f, r * .4f, f); c.drawCircle(x, y, r, f); f.color = Art.INK; c.drawCircle(x - r * .35f, y, r * .14f, f); c.drawCircle(x + r * .35f, y, r * .14f, f)
        type.color = text; type.textSize = context.dp(20f); type.textAlign = Paint.Align.LEFT; c.drawText("×${game.throws}", x + r * 1.5f, y + context.dp(7f), type); type.textAlign = Paint.Align.CENTER
        val left = game.fluffs; val q = context.dp(10f); left.forEachIndexed { i, b -> c.save(); c.translate(w / 2 + (i - (left.size - 1) / 2f) * q * 2.5f, safeTop + context.dp(68f)); art.fluff(c, coats[b.tone], q, 0f, 0f, false); c.restore() }
        if (intro < 2f && game.level > 0) { type.textSize = context.dp(26f); type.alpha = (255 * min(1f, (2f - intro) * 2)).toInt(); c.drawText(tr(R.string.sling_castle, game.level), w / 2, safeTop + context.dp(118f), type); type.alpha = 255 }
        if (game.state == Sling.State.CLEAR) { type.textSize = context.dp(26f); c.drawText(tr(R.string.sling_clear), w / 2, safeTop + context.dp(118f), type) }
        val tip = when { game.state == Sling.State.AIM && !held && game.level == 1 && game.time > .6f -> R.string.sling_learn_1; game.state == Sling.State.FLY && !learnt && !game.puffed -> R.string.sling_learn_2; game.state == Sling.State.AIM && !held && game.level == 2 && game.time > .6f -> R.string.sling_learn_3; else -> 0 }
        if (tip != 0) { type.textSize = context.dp(17f); val s = tr(tip); val half = type.measureText(s) / 2 + context.dp(16f); val by = height - safeBottom - context.dp(46f); f.color = 0xD9FFFFFF.toInt(); c.drawRoundRect(w / 2 - half, by - context.dp(24f), w / 2 + half, by + context.dp(14f), context.dp(19f), context.dp(19f), f); c.drawText(s, w / 2, by + context.dp(1f), type) }
    }
    override fun titleY() = safeTop + context.dp(124f)
    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.sling_reached, game.level) else tr(R.string.sling_best, game.level, best), tr(R.string.tap_again))
        else listOf(tr(R.string.g_sling), tr(R.string.sling_1), tr(R.string.sling_2), tr(R.string.sling_3), if (best > 0) tr(R.string.best, best) else "", tr(R.string.tap_play))

    private companion object {
        const val NEAR = .35f; const val MIN = .12f; const val LX = -.42f; const val LY = .82f; const val LZ = .39f; const val SX = .42f; const val SZ = -.36f
        val RINGS = listOf(9.1f to .45f, 7.6f to .8f, 5.6f to .62f, 3.6f to 1f)
    }
}

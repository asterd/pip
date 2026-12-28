package app.pip

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Un corpo del mondo di "Lancia Pip": rettangolo o cerchio, in metri, con la y verso l'alto. */
class Body(val kind: Kind, var x: Float, var y: Float, var hx: Float, var hy: Float, val round: Boolean, val tone: Int) {
    /** [weight] è la densità, [hard] il colpo che lo rompe (0: indistruttibile), [bounce] quanto rimbalza. */
    enum class Kind(val weight: Float, val hard: Float, val bounce: Float, val grip: Float) {
        PIP(2.1f, 0f, .32f, .5f), FOE(1.1f, 2f, .15f, .6f),
        CUSHION(.7f, 15f, .12f, .75f), BISCUIT(.8f, 5.5f, .04f, .65f), CANDY(.6f, 2.6f, .04f, .5f), CHOCO(1.7f, 24f, .02f, .7f), JELLY(.8f, 0f, .85f, .7f),
        CORN(.6f, 2.4f, .05f, .6f), PAD(0f, 0f, 1.05f, .4f), MILL(0f, 0f, .3f, .4f), ISLE(0f, 0f, .05f, .8f), BALLOON(.1f, 1f, .4f, .2f)
    }
    var a = 0f; var vx = 0f; var vy = 0f; var w = 0f
    var im = 0f; var ii = 0f
    /** Fermo a mezz'aria: appeso a un palloncino, oppure chi vola. */
    var held = false
    var hp = kind.hard; var bounce = kind.bounce
    var who: Cast? = null; var shell = 0; var boss = false
    /** Palloncino che lo regge. */
    var rope: Body? = null
    /** Quanto è fresco l'ultimo colpo, per farlo tremolare. */
    var hit = 9f; var age = 0f; var homeY = y
    init { weigh() }
    fun weigh(k: Float = 1f) { val m = kind.weight * k * if (round) 3.1416f * hx * hx else 4 * hx * hy; if (m <= 0) { im = 0f; ii = 0f } else { im = 1 / m; ii = 1 / (m * if (round) hx * hx * .5f else (hx * hx + hy * hy) / 3) } }
    val mass get() = if (im > 0) 1 / im else 0f
    val speed get() = hypot(vx, vy)
    val reach get() = if (round) hx else hypot(hx, hy)
    internal val m get() = if (held) 0f else im
    internal val i get() = if (held) 0f else ii
}

/**
 * Fisica in due dimensioni: contatti calcolati sugli spigoli e risolti a impulsi, ricordando quelli del passo prima, così le torri stanno ferme.
 * Finché nulla le tocca, le costruzioni dormono e non costano niente.
 */
class Flat {
    val bodies = ArrayList<Body>()
    var awake = false
    /** Urti di questo passo: chi, contro chi (null è il terreno), forza, punto. */
    class Hit(val a: Body, val b: Body?, val force: Float, val x: Float, val y: Float)
    val hits = ArrayList<Hit>()
    private val ground = Body(Body.Kind.ISLE, 0f, -10f, 200f, 10f, false, 0)
    private class Point(val id: Int, val x: Float, val y: Float, val gap: Float) { var pn = 0f; var pt = 0f; var kn = 0f; var kt = 0f; var goal = 0f }
    private class Pair(val a: Body, val b: Body) { var nx = 0f; var ny = 0f; val points = ArrayList<Point>(2); val old = ArrayList<Point>(2); var seen = 0 }
    private val pairs = HashMap<Long, Pair>(); private val ids = java.util.IdentityHashMap<Body, Int>(); private var next = 1; private var tick = 0; private var still = 0f
    private val active = ArrayList<Pair>()

    fun wake() { awake = true; still = 0f }
    private fun id(b: Body) = ids.getOrPut(b) { next++ }
    fun remove(b: Body) { bodies.remove(b); ids.remove(b); pairs.values.removeAll { it.a === b || it.b === b }; wake() }

    fun step(dt: Float) { hits.clear(); if (awake) repeat(SUB) { sub(dt / SUB) } }

    private fun sub(h: Float) {
        tick++; var top = 0f
        for (b in bodies) { if (b.im > 0 && !b.held) { b.vy -= G * h; if (b.speed > 40f) { val k = 40f / b.speed; b.vx *= k; b.vy *= k }; b.w = b.w.coerceIn(-18f, 18f) * (1 - .25f * h) } }
        active.clear()
        for (i in bodies.indices) { val a = bodies[i]; if (a.y - a.reach < .02f) meet(ground, a); for (k in i + 1 until bodies.size) { val b = bodies[k]; if (a.m == 0f && b.m == 0f && a.i == 0f && b.i == 0f) continue; val r = a.reach + b.reach; if (abs(a.x - b.x) < r && abs(a.y - b.y) < r && !ghostly(a, b)) meet(a, b) } }
        if (tick % 60 == 0) pairs.values.removeAll { it.seen < tick - 2 }
        for (p in active) ready(p, h)
        repeat(10) { for (p in active) solve(p) }
        for (b in bodies) if (b.im > 0 && !b.held) { if (b.speed > 40f) { val k = 40f / b.speed; b.vx *= k; b.vy *= k }; b.x += b.vx * h; b.y += b.vy * h; b.a += b.w * h; top = maxOf(top, b.speed, abs(b.w) * b.reach) } else if (b.kind == Body.Kind.MILL) b.a += b.w * h
        // Tutto fermo per mezzo secondo: si torna a dormire.
        still = if (top < .12f) still + h else 0f; if (still > .5f) { awake = false; for (b in bodies) if (b.im > 0) { b.vx = 0f; b.vy = 0f; b.w = 0f } }
    }
    /** I fantasmini attraversano i muri: li sente solo Pip. */
    private fun ghostly(a: Body, b: Body) = a.who == Cast.GHOST && b.kind != Body.Kind.PIP || b.who == Cast.GHOST && a.kind != Body.Kind.PIP

    private fun meet(a: Body, b: Body) {
        val key = if (a === ground) id(b).toLong() else { val i = id(a); val k = id(b); (min(i, k).toLong() shl 32) or maxOf(i, k).toLong() }
        val p = pairs.getOrPut(key) { Pair(a, b) }
        p.old.clear(); if (p.seen == tick - 1) p.old += p.points; p.points.clear()
        if (p.a.round && p.b.round) balls(p) else if (p.a.round || p.b.round) mixed(p) else boxes(p)
        p.seen = tick; if (p.points.isEmpty()) return
        for (q in p.points) p.old.firstOrNull { it.id == q.id }?.let { q.pn = it.pn; q.pt = it.pt }
        active += p
    }
    private fun balls(p: Pair) { val dx = p.b.x - p.a.x; val dy = p.b.y - p.a.y; val d = hypot(dx, dy); val r = p.a.hx + p.b.hx; if (d >= r) return; p.nx = if (d > 1e-4f) dx / d else 0f; p.ny = if (d > 1e-4f) dy / d else 1f; p.points += Point(0, p.a.x + p.nx * p.a.hx, p.a.y + p.ny * p.a.hx, d - r) }
    private fun mixed(p: Pair) {
        val o = if (p.a.round) p.a else p.b; val q = if (p.a.round) p.b else p.a; val c = cos(q.a); val s = sin(q.a); val dx = o.x - q.x; val dy = o.y - q.y; val lx = c * dx + s * dy; val ly = -s * dx + c * dy
        val inside = abs(lx) < q.hx && abs(ly) < q.hy; var kx = lx.coerceIn(-q.hx, q.hx); var ky = ly.coerceIn(-q.hy, q.hy); var nx: Float; var ny: Float; val gap: Float
        if (inside) { if (q.hx - abs(lx) < q.hy - abs(ly)) { nx = if (lx > 0) 1f else -1f; ny = 0f; kx = nx * q.hx; gap = abs(lx) - q.hx - o.hx } else { nx = 0f; ny = if (ly > 0) 1f else -1f; ky = ny * q.hy; gap = abs(ly) - q.hy - o.hx } }
        else { nx = lx - kx; ny = ly - ky; val d = hypot(nx, ny); if (d >= o.hx) return; nx /= d; ny /= d; gap = d - o.hx }
        // La normale va sempre dal primo al secondo.
        val wx = c * nx - s * ny; val wy = s * nx + c * ny; val sign = if (q === p.a) 1f else -1f; p.nx = wx * sign; p.ny = wy * sign; p.points += Point(0, q.x + c * kx - s * ky, q.y + s * kx + c * ky, gap)
    }
    private val vx = FloatArray(2); private val vy = FloatArray(2); private val vi = IntArray(2)
    private fun boxes(p: Pair) {
        val a = p.a; val b = p.b; val ca = cos(a.a); val sa = sin(a.a); val cb = cos(b.a); val sb = sin(b.a); val dx = b.x - a.x; val dy = b.y - a.y
        val ax = ca * dx + sa * dy; val ay = -sa * dx + ca * dy; val bx = cb * dx + sb * dy; val by = -sb * dx + cb * dy
        val c = abs(ca * cb + sa * sb); val s = abs(sa * cb - ca * sb)
        val g0 = abs(ax) - a.hx - c * b.hx - s * b.hy; val g1 = abs(ay) - a.hy - s * b.hx - c * b.hy; val g2 = abs(bx) - b.hx - c * a.hx - s * a.hy; val g3 = abs(by) - b.hy - s * a.hx - c * a.hy
        if (g0 > 0 || g1 > 0 || g2 > 0 || g3 > 0) return
        var axis = 0; var best = g0; if (g1 > .95f * best + .01f * a.hy) { axis = 1; best = g1 }; if (g2 > .95f * best + .01f * b.hx) { axis = 2; best = g2 }; if (g3 > .95f * best + .01f * b.hy) axis = 3
        val main = if (axis < 2) a else b; val other = if (axis < 2) b else a; val cm = if (axis < 2) ca else cb; val sm = if (axis < 2) sa else sb; val co = if (axis < 2) cb else ca; val so = if (axis < 2) sb else sa; val flat = axis % 2 == 0
        val side = when (axis) { 0 -> ax; 1 -> ay; 2 -> -bx; else -> -by }; val sg = if (side > 0) 1f else -1f
        // Normale uscente dal corpo di riferimento, e la sua tangente.
        val nx = (if (flat) cm else -sm) * sg; val ny = (if (flat) sm else cm) * sg; val tx = -ny; val ty = nx; val front = main.x * nx + main.y * ny + if (flat) main.hx else main.hy; val wide = if (flat) main.hy else main.hx; val mid = main.x * tx + main.y * ty
        // Il lato dell'altro corpo più rivolto verso di noi.
        val lx = -(co * nx + so * ny); val ly = -(-so * nx + co * ny); var x0: Float; var y0: Float; var x1: Float; var y1: Float; val face: Int
        if (abs(lx) > abs(ly)) { val k = if (lx > 0) 1f else -1f; x0 = other.hx * k; x1 = x0; y0 = -other.hy * k; y1 = other.hy * k; face = if (k > 0) 0 else 2 } else { val k = if (ly > 0) 1f else -1f; y0 = other.hy * k; y1 = y0; x0 = other.hx * k; x1 = -other.hx * k; face = if (k > 0) 1 else 3 }
        vx[0] = other.x + co * x0 - so * y0; vy[0] = other.y + so * x0 + co * y0; vx[1] = other.x + co * x1 - so * y1; vy[1] = other.y + so * x1 + co * y1; vi[0] = face; vi[1] = (face + 1) % 4
        for (e in 0..1) { val k = if (e == 0) 1f else -1f; val d0 = (vx[0] * tx + vy[0] * ty - mid) * k - wide; val d1 = (vx[1] * tx + vy[1] * ty - mid) * k - wide; if (d0 > 0 && d1 > 0) return; if (d0 * d1 < 0) { val t = d0 / (d0 - d1); val o = if (d0 > 0) 0 else 1; val qx = vx[0] + (vx[1] - vx[0]) * t; val qy = vy[0] + (vy[1] - vy[0]) * t; vx[o] = qx; vy[o] = qy; vi[o] = 4 + e } }
        val sign = if (main === a) 1f else -1f; p.nx = nx * sign; p.ny = ny * sign
        for (i in 0..1) { val gap = vx[i] * nx + vy[i] * ny - front; if (gap <= 0) p.points += Point(axis * 16 + vi[i], vx[i] - nx * gap, vy[i] - ny * gap, gap) }
    }

    private fun ready(p: Pair, h: Float) {
        val a = p.a; val b = p.b; val tx = p.ny; val ty = -p.nx; var worst = 0f; var wx = 0f; var wy = 0f
        for (q in p.points) {
            val rax = q.x - a.x; val ray = q.y - a.y; val rbx = q.x - b.x; val rby = q.y - b.y
            val na = rax * p.ny - ray * p.nx; val nb = rbx * p.ny - rby * p.nx; val ta = rax * ty - ray * tx; val tb = rbx * ty - rby * tx; val m = a.m + b.m
            q.kn = 1 / (m + a.i * na * na + b.i * nb * nb).coerceAtLeast(1e-6f); q.kt = 1 / (m + a.i * ta * ta + b.i * tb * tb).coerceAtLeast(1e-6f)
            val vn = (b.vx - b.w * rby - a.vx + a.w * ray) * p.nx + (b.vy + b.w * rbx - a.vy - a.w * rax) * p.ny
            val e = if (a.kind == Body.Kind.PIP || b.kind == Body.Kind.PIP || a.round || b.round) maxOf(a.bounce, b.bounce) else min(.2f, maxOf(a.bounce, b.bounce))
            q.goal = maxOf(-.18f / h * min(0f, q.gap + .01f), if (vn < -1.2f) -e * vn else 0f); if (-vn > worst) { worst = -vn; wx = q.x; wy = q.y }
            push(p, q, q.pn * p.nx + q.pt * tx, q.pn * p.ny + q.pt * ty)
        }
        if (worst > 1.3f) { val m = 1 / (a.im + b.im).coerceAtLeast(.02f); hits += Hit(if (a === ground) b else a, if (a === ground) null else b, worst * m, wx, wy) }
    }
    private fun push(p: Pair, q: Point, x: Float, y: Float) { val a = p.a; val b = p.b; a.vx -= x * a.m; a.vy -= y * a.m; a.w -= a.i * ((q.x - a.x) * y - (q.y - a.y) * x); b.vx += x * b.m; b.vy += y * b.m; b.w += b.i * ((q.x - b.x) * y - (q.y - b.y) * x) }
    private fun solve(p: Pair) {
        val a = p.a; val b = p.b; val tx = p.ny; val ty = -p.nx; val grip = kotlin.math.sqrt(a.kind.grip * b.kind.grip)
        for (q in p.points) {
            var dx = b.vx - b.w * (q.y - b.y) - a.vx + a.w * (q.y - a.y); var dy = b.vy + b.w * (q.x - b.x) - a.vy - a.w * (q.x - a.x)
            var was = q.pn; q.pn = maxOf(0f, was + (q.goal - dx * p.nx - dy * p.ny) * q.kn); var d = q.pn - was; push(p, q, d * p.nx, d * p.ny)
            dx = b.vx - b.w * (q.y - b.y) - a.vx + a.w * (q.y - a.y); dy = b.vy + b.w * (q.x - b.x) - a.vy - a.w * (q.x - a.x)
            was = q.pt; val top = grip * q.pn; q.pt = (was - (dx * tx + dy * ty) * q.kt).coerceIn(-top, top); d = q.pt - was; push(p, q, d * tx, d * ty)
        }
    }
    companion object { const val G = 10f; const val SUB = 2 }
}

package app.pip

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Un oggetto solido: scatola di semilati [hx], [hy], [hz], oppure palla di raggio [hx]. L'asse y va verso l'alto. */
class Body(val kind: Kind, var x: Float, var y: Float, var z: Float, var hx: Float, val hy: Float = hx, val hz: Float = hx, turn: Float = 0f, val tone: Int = 0) {
    enum class Kind(val ball: Boolean, val density: Float, val grip: Float, val bounce: Float) {
        GROUND(false, 0f, .8f, 0f), PIP(true, 5.5f, .5f, .4f), FLUFF(true, 1.4f, .6f, .3f), CUSHION(false, .7f, .75f, .25f), BISCUIT(false, 1.5f, .65f, .05f), JELLY(false, 1f, .6f, .95f)
    }
    var vx = 0f; var vy = 0f; var vz = 0f; var wx = 0f; var wy = 0f; var wz = 0f
    /** Orientamento: quaternione e, in colonna, gli assi dell'oggetto. */
    private var qw = cos(turn / 2); private var qx = 0f; private var qy = sin(turn / 2); private var qz = 0f; val m = FloatArray(9)
    var im = 0f; var ii = 0f
    val startY = y; var fallen = false
    /** Tremolio morbido dopo un colpo, solo da vedere. */
    var wobble = 0f
    init { weigh(); spin() }

    fun weigh() {
        if (kind == Kind.GROUND) return
        val mass = kind.density * if (kind.ball) 4.19f * hx * hx * hx else 8 * hx * hy * hz
        im = 1 / mass; ii = 1 / if (kind.ball) .4f * mass * hx * hx else mass / 3 * (hx * hx + hy * hy + hz * hz) * .667f
    }
    val reach get() = if (kind.ball) hx else sqrt(hx * hx + hy * hy + hz * hz)
    fun half(i: Int) = when (i) { 0 -> hx; 1 -> hy; else -> hz }
    val speed get() = sqrt(vx * vx + vy * vy + vz * vz)
    fun rest() { vx = 0f; vy = 0f; vz = 0f; wx = 0f; wy = 0f; wz = 0f }

    fun move(h: Float) {
        x += vx * h; y += vy * h; z += vz * h
        val k = h / 2; val w = qw; val a = qx; val b = qy; val c = qz
        qw += k * (-wx * a - wy * b - wz * c); qx += k * (wx * w + wy * c - wz * b); qy += k * (wy * w + wz * a - wx * c); qz += k * (wz * w + wx * b - wy * a); spin()
    }
    private fun spin() {
        val n = 1 / sqrt(qw * qw + qx * qx + qy * qy + qz * qz); qw *= n; qx *= n; qy *= n; qz *= n
        m[0] = 1 - 2 * (qy * qy + qz * qz); m[1] = 2 * (qx * qy - qw * qz); m[2] = 2 * (qx * qz + qw * qy)
        m[3] = 2 * (qx * qy + qw * qz); m[4] = 1 - 2 * (qx * qx + qz * qz); m[5] = 2 * (qy * qz - qw * qx)
        m[6] = 2 * (qx * qz - qw * qy); m[7] = 2 * (qy * qz + qw * qx); m[8] = 1 - 2 * (qx * qx + qy * qy)
    }
}

/**
 * Fisica di pochi solidi: trova i contatti e li risolve a impulsi, ripartendo da quelli del passo prima così le pile stanno ferme.
 * Il terreno è il piano y = 0 dentro il raggio [edge]; oltre si cade.
 */
class Solid(private val edge: Float, private val hit: (Body, Body, Float, Float, Float, Float) -> Unit) {
    private class Touch {
        lateinit var a: Body; lateinit var b: Body
        var x = 0f; var y = 0f; var z = 0f; var nx = 0f; var ny = 0f; var nz = 0f; var deep = 0f
        var ax = 0f; var ay = 0f; var az = 0f; var bx = 0f; var by = 0f; var bz = 0f
        var tx = 0f; var ty = 0f; var tz = 0f; var sx = 0f; var sy = 0f; var sz = 0f
        var kn = 0f; var kt = 0f; var ks = 0f; var goal = 0f; var grip = 0f; var pn = 0f; var pt = 0f; var ps = 0f
    }
    val bodies = ArrayList<Body>()
    /** Finché nessuno lo tocca, il castello è fermo e non costa nulla. */
    var awake = false
    private val ground = Body(Body.Kind.GROUND, 0f, 0f, 0f, 1f)
    private var now = ArrayList<Touch>(); private var old = ArrayList<Touch>(); private val spare = ArrayList<Touch>()

    fun calm(limit: Float) = !awake || bodies.all { it.kind == Body.Kind.PIP || it.y < -1f || it.speed < limit && abs(it.wx) + abs(it.wy) + abs(it.wz) < limit * 3 }
    fun freeze() { bodies.forEach { it.rest() }; awake = false; spare += now; now.clear() }

    fun step(dt: Float) { repeat(2) { sub(dt / 2) } }

    private fun fixed(b: Body) = b.im == 0f || !awake && b.kind != Body.Kind.PIP

    private fun sub(h: Float) {
        for (b in bodies) if (!fixed(b)) { b.vy -= GRAVITY * h; val k = 1 - .25f * h; b.wx *= k; b.wy *= k; b.wz *= k }
        val t = old; old = now; now = t; now.clear()
        for (i in bodies.indices) {
            val a = bodies[i]; if (!fixed(a)) floor(a)
            for (j in i + 1 until bodies.size) {
                val b = bodies[j]; if (fixed(a) && fixed(b)) continue
                val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z; val r = a.reach + b.reach
                if (dx * dx + dy * dy + dz * dz > r * r) continue
                val n = now.size
                if (a.kind.ball && b.kind.ball) balls(a, b) else if (a.kind.ball) ballBox(b, a) else if (b.kind.ball) ballBox(a, b) else boxes(a, b)
                if (now.size > n && !awake) awake = true
            }
        }
        for (c in now) ready(c, h)
        for (c in now) { push(c, c.pn, c.nx, c.ny, c.nz); push(c, c.pt, c.tx, c.ty, c.tz); push(c, c.ps, c.sx, c.sy, c.sz) }
        repeat(10) { for (c in now) solve(c) }
        spare += old; old.clear()
        for (b in bodies) if (!fixed(b)) b.move(h)
    }

    private fun touch(a: Body, b: Body, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, deep: Float) {
        val c = if (spare.isEmpty()) Touch() else spare.removeAt(spare.size - 1)
        c.a = a; c.b = b; c.x = x; c.y = y; c.z = z; c.nx = nx; c.ny = ny; c.nz = nz; c.deep = deep; c.pn = 0f; c.pt = 0f; c.ps = 0f; now += c
    }
    private fun floor(b: Body) {
        if (b.kind.ball) { if (b.y < b.hx && b.y > -.3f && b.x * b.x + b.z * b.z < edge * edge) { touch(ground, b, b.x, 0f, b.z, 0f, 1f, 0f, b.hx - b.y); val k = if (b.kind == Body.Kind.PIP) .985f else .97f; b.wx *= k; b.wy *= k; b.wz *= k; b.vx *= .994f; b.vz *= .994f }; return }
        if (b.y > b.reach) return
        val m = b.m
        for (i in 0 until 8) {
            val p = if (i and 1 == 0) b.hx else -b.hx; val q = if (i and 2 == 0) b.hy else -b.hy; val r = if (i and 4 == 0) b.hz else -b.hz
            val y = b.y + m[3] * p + m[4] * q + m[5] * r; if (y > 0 || y < -.6f) continue
            val x = b.x + m[0] * p + m[1] * q + m[2] * r; val z = b.z + m[6] * p + m[7] * q + m[8] * r
            if (x * x + z * z < edge * edge) touch(ground, b, x, 0f, z, 0f, 1f, 0f, -y)
        }
    }
    private fun balls(a: Body, b: Body) {
        val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z; val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f); val deep = a.hx + b.hx - d
        if (deep > 0) touch(a, b, a.x + dx / d * a.hx, a.y + dy / d * a.hx, a.z + dz / d * a.hx, dx / d, dy / d, dz / d, deep)
    }
    private fun ballBox(a: Body, b: Body) {
        val m = a.m; val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z
        val p = m[0] * dx + m[3] * dy + m[6] * dz; val q = m[1] * dx + m[4] * dy + m[7] * dz; val r = m[2] * dx + m[5] * dy + m[8] * dz
        val cp = p.coerceIn(-a.hx, a.hx); val cq = q.coerceIn(-a.hy, a.hy); val cr = r.coerceIn(-a.hz, a.hz)
        var np = p - cp; var nq = q - cq; var nr = r - cr; val d = sqrt(np * np + nq * nq + nr * nr); val deep: Float
        if (d > b.hx) return
        if (d > 1e-4f) { np /= d; nq /= d; nr /= d; deep = b.hx - d }
        else { // Centro dentro la scatola: si esce dalla faccia più vicina.
            val ep = a.hx - abs(p); val eq = a.hy - abs(q); val er = a.hz - abs(r); np = 0f; nq = 0f; nr = 0f
            if (ep <= eq && ep <= er) np = if (p < 0) -1f else 1f else if (eq <= er) nq = if (q < 0) -1f else 1f else nr = if (r < 0) -1f else 1f
            deep = b.hx + min(ep, min(eq, er))
        }
        touch(a, b, a.x + m[0] * cp + m[1] * cq + m[2] * cr, a.y + m[3] * cp + m[4] * cq + m[5] * cr, a.z + m[6] * cp + m[7] * cq + m[8] * cr,
            m[0] * np + m[1] * nq + m[2] * nr, m[3] * np + m[4] * nq + m[5] * nr, m[6] * np + m[7] * nq + m[8] * nr, deep)
    }

    // Poligono da ritagliare: al più otto vertici.
    private var poly = FloatArray(48); private var clip = FloatArray(48); private val c9 = FloatArray(9)
    private fun boxes(a: Body, b: Body) {
        val p = a.m; val q = b.m; val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z
        // Prodotti fra gli assi delle due scatole.
        for (i in 0..2) for (j in 0..2) c9[i * 3 + j] = p[i] * q[j] + p[3 + i] * q[3 + j] + p[6 + i] * q[6 + j]
        var best = -1e9f; var axis = -1; var nx = 0f; var ny = 0f; var nz = 0f
        for (i in 0..2) {
            val d = dx * p[i] + dy * p[3 + i] + dz * p[6 + i]; val s = abs(d) - a.half(i) - b.hx * abs(c9[i * 3]) - b.hy * abs(c9[i * 3 + 1]) - b.hz * abs(c9[i * 3 + 2])
            if (s > 0) return; if (s > best + .002f) { best = s; axis = i; val g = if (d < 0) -1f else 1f; nx = p[i] * g; ny = p[3 + i] * g; nz = p[6 + i] * g }
        }
        for (j in 0..2) {
            val d = dx * q[j] + dy * q[3 + j] + dz * q[6 + j]; val s = abs(d) - b.half(j) - a.hx * abs(c9[j]) - a.hy * abs(c9[3 + j]) - a.hz * abs(c9[6 + j])
            if (s > 0) return; if (s > best + .002f) { best = s; axis = 3 + j; val g = if (d < 0) -1f else 1f; nx = q[j] * g; ny = q[3 + j] * g; nz = q[6 + j] * g }
        }
        for (i in 0..2) for (j in 0..2) {
            var ex = p[3 + i] * q[6 + j] - p[6 + i] * q[3 + j]; var ey = p[6 + i] * q[j] - p[i] * q[6 + j]; var ez = p[i] * q[3 + j] - p[3 + i] * q[j]
            val n = sqrt(ex * ex + ey * ey + ez * ez); if (n < .05f) continue
            ex /= n; ey /= n; ez /= n; val d = dx * ex + dy * ey + dz * ez; var s = abs(d)
            for (k in 0..2) s -= a.half(k) * abs(ex * p[k] + ey * p[3 + k] + ez * p[6 + k]) + b.half(k) * abs(ex * q[k] + ey * q[3 + k] + ez * q[6 + k])
            if (s > 0) return; if (s > best * .9f + .01f) { best = s; axis = 6 + i * 3 + j; val g = if (d < 0) -1f else 1f; nx = ex * g; ny = ey * g; nz = ez * g }
        }
        if (axis >= 6) return edges(a, b, (axis - 6) / 3, (axis - 6) % 3, nx, ny, nz, -best)
        val flip = axis >= 3; val r = if (flip) b else a; val o = if (flip) a else b; val i = axis % 3; val rm = r.m; val om = o.m
        val g = if (flip) -1f else 1f; val fx = nx * g; val fy = ny * g; val fz = nz * g // normale uscente dalla faccia di riferimento
        var k = 0; var low = 9f; var side = 1f
        for (j in 0..2) { val d = fx * om[j] + fy * om[3 + j] + fz * om[6 + j]; if (-abs(d) < low - 1e-4f) { low = -abs(d); k = j; side = if (d > 0) -1f else 1f } }
        val u = (k + 1) % 3; val v = (k + 2) % 3; val hk = o.half(k) * side; val hu = o.half(u); val hv = o.half(v); var n = 4
        for (c in 0..3) { val su = if (c == 0 || c == 3) hu else -hu; val sv = if (c < 2) hv else -hv; for (e in 0..2) poly[c * 3 + e] = (if (e == 0) o.x else if (e == 1) o.y else o.z) + om[e * 3 + k] * hk + om[e * 3 + u] * su + om[e * 3 + v] * sv }
        for (e in 1..2) { val ax = (i + e) % 3; val lim = r.half(ax); val base = r.x * rm[ax] + r.y * rm[3 + ax] + r.z * rm[6 + ax]
            n = cut(n, rm[ax], rm[3 + ax], rm[6 + ax], base + lim); n = cut(n, -rm[ax], -rm[3 + ax], -rm[6 + ax], -base + lim); if (n == 0) return }
        val face = r.x * fx + r.y * fy + r.z * fz + r.half(i)
        for (c in 0 until n) { val x = poly[c * 3]; val y = poly[c * 3 + 1]; val z = poly[c * 3 + 2]; val deep = face - (x * fx + y * fy + z * fz); if (deep > 0) touch(a, b, x + fx * deep / 2, y + fy * deep / 2, z + fz * deep / 2, nx, ny, nz, deep) }
    }
    private fun cut(n: Int, nx: Float, ny: Float, nz: Float, lim: Float): Int {
        var o = 0; if (n == 0) return 0
        var px = poly[n * 3 - 3]; var py = poly[n * 3 - 2]; var pz = poly[n * 3 - 1]; var pd = px * nx + py * ny + pz * nz - lim
        for (i in 0 until n) {
            val x = poly[i * 3]; val y = poly[i * 3 + 1]; val z = poly[i * 3 + 2]; val d = x * nx + y * ny + z * nz - lim
            if (d * pd < 0) { val t = pd / (pd - d); clip[o * 3] = px + (x - px) * t; clip[o * 3 + 1] = py + (y - py) * t; clip[o * 3 + 2] = pz + (z - pz) * t; o++ }
            if (d <= 0) { clip[o * 3] = x; clip[o * 3 + 1] = y; clip[o * 3 + 2] = z; o++ }
            px = x; py = y; pz = z; pd = d
        }
        val t = poly; poly = clip; clip = t; return o
    }
    /** Spigolo contro spigolo: un solo punto, a metà fra i due. */
    private fun edges(a: Body, b: Body, i: Int, j: Int, nx: Float, ny: Float, nz: Float, deep: Float) {
        val p = a.m; val q = b.m; var ax = a.x; var ay = a.y; var az = a.z; var bx = b.x; var by = b.y; var bz = b.z
        for (k in 0..2) {
            if (k != i) { val s = if (nx * p[k] + ny * p[3 + k] + nz * p[6 + k] > 0) a.half(k) else -a.half(k); ax += p[k] * s; ay += p[3 + k] * s; az += p[6 + k] * s }
            if (k != j) { val s = if (nx * q[k] + ny * q[3 + k] + nz * q[6 + k] > 0) -b.half(k) else b.half(k); bx += q[k] * s; by += q[3 + k] * s; bz += q[6 + k] * s }
        }
        val dx = bx - ax; val dy = by - ay; val dz = bz - az; val e = c9[i * 3 + j]; val g = 1 - e * e; if (g < 1e-4f) return
        val da = dx * p[i] + dy * p[3 + i] + dz * p[6 + i]; val db = dx * q[j] + dy * q[3 + j] + dz * q[6 + j]
        val s = ((da - db * e) / g).coerceIn(-a.half(i), a.half(i)); val t = ((da * e - db) / g).coerceIn(-b.half(j), b.half(j))
        touch(a, b, (ax + p[i] * s + bx + q[j] * t) / 2, (ay + p[3 + i] * s + by + q[3 + j] * t) / 2, (az + p[6 + i] * s + bz + q[6 + j] * t) / 2, nx, ny, nz, deep)
    }

    private fun weight(c: Touch, x: Float, y: Float, z: Float): Float {
        fun part(b: Body, rx: Float, ry: Float, rz: Float): Float { if (fixed(b)) return 0f; val p = ry * z - rz * y; val q = rz * x - rx * z; val r = rx * y - ry * x; return b.im + b.ii * (p * p + q * q + r * r) }
        return 1 / (part(c.a, c.ax, c.ay, c.az) + part(c.b, c.bx, c.by, c.bz)).coerceAtLeast(1e-6f)
    }
    private fun along(c: Touch, x: Float, y: Float, z: Float): Float { val a = c.a; val b = c.b
        return (b.vx + b.wy * c.bz - b.wz * c.by - a.vx - a.wy * c.az + a.wz * c.ay) * x + (b.vy + b.wz * c.bx - b.wx * c.bz - a.vy - a.wz * c.ax + a.wx * c.az) * y + (b.vz + b.wx * c.by - b.wy * c.bx - a.vz - a.wx * c.ay + a.wy * c.ax) * z }
    private fun ready(c: Touch, h: Float) {
        val a = c.a; val b = c.b; c.ax = c.x - a.x; c.ay = c.y - a.y; c.az = c.z - a.z; c.bx = c.x - b.x; c.by = c.y - b.y; c.bz = c.z - b.z
        if (abs(c.ny) > .7f) { val n = 1 / sqrt(c.ny * c.ny + c.nz * c.nz); c.tx = 0f; c.ty = c.nz * n; c.tz = -c.ny * n } else { val n = 1 / sqrt(c.nx * c.nx + c.nz * c.nz); c.tx = c.nz * n; c.ty = 0f; c.tz = -c.nx * n }
        c.sx = c.ny * c.tz - c.nz * c.ty; c.sy = c.nz * c.tx - c.nx * c.tz; c.sz = c.nx * c.ty - c.ny * c.tx
        c.kn = weight(c, c.nx, c.ny, c.nz); c.kt = weight(c, c.tx, c.ty, c.tz); c.ks = weight(c, c.sx, c.sy, c.sz); c.grip = sqrt(a.kind.grip * b.kind.grip)
        val v = along(c, c.nx, c.ny, c.nz); c.goal = min(2f, max(0f, c.deep - .01f) * .2f / h)
        if (v < -1.2f) { c.goal = max(c.goal, -v * max(a.kind.bounce, b.kind.bounce)); hit(a, b, -v, c.x, c.y, c.z) }
        for (o in old) if (o.a === a && o.b === b) { val dx = o.x - c.x; val dy = o.y - c.y; val dz = o.z - c.z; if (dx * dx + dy * dy + dz * dz < .01f && o.nx * c.nx + o.ny * c.ny + o.nz * c.nz > .9f) { c.pn = o.pn; c.pt = o.pt; c.ps = o.ps; o.pn = 0f; o.pt = 0f; o.ps = 0f; break } }
    }
    private fun push(c: Touch, k: Float, x: Float, y: Float, z: Float) {
        if (k == 0f) return; val a = c.a; val b = c.b; val px = x * k; val py = y * k; val pz = z * k
        if (!fixed(a)) { a.vx -= px * a.im; a.vy -= py * a.im; a.vz -= pz * a.im; a.wx -= (c.ay * pz - c.az * py) * a.ii; a.wy -= (c.az * px - c.ax * pz) * a.ii; a.wz -= (c.ax * py - c.ay * px) * a.ii }
        if (!fixed(b)) { b.vx += px * b.im; b.vy += py * b.im; b.vz += pz * b.im; b.wx += (c.by * pz - c.bz * py) * b.ii; b.wy += (c.bz * px - c.bx * pz) * b.ii; b.wz += (c.bx * py - c.by * px) * b.ii }
    }
    private fun solve(c: Touch) {
        val n = c.pn; c.pn = max(0f, n + (c.goal - along(c, c.nx, c.ny, c.nz)) * c.kn); push(c, c.pn - n, c.nx, c.ny, c.nz)
        val lim = c.pn * c.grip
        val t = c.pt; c.pt = (t - along(c, c.tx, c.ty, c.tz) * c.kt).coerceIn(-lim, lim); push(c, c.pt - t, c.tx, c.ty, c.tz)
        val s = c.ps; c.ps = (s - along(c, c.sx, c.sy, c.sz) * c.ks).coerceIn(-lim, lim); push(c, c.ps - s, c.sx, c.sy, c.sz)
    }
    companion object { const val GRAVITY = 12f }
}

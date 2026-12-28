package app.pip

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
 * Regole di "Lancia Pip". Pip vola con la fionda contro un castello per liberare i batuffoli imbronciati.
 * Il tiro dopo parte dal lato in cui è atterrato: così si gira attorno al castello e si sceglie da dove colpirlo.
 * [stage] è il castello da giocare; con 0 si va avanti all'infinito finché ci sono tiri.
 * Oltre [HARD] è la sfida dello stesso castello: ruotato, con i tiri in ordine inverso e metà dei batuffoli col guscio.
 */
class Sling(val stage: Int, private val rnd: Random = Random.Default) {
    enum class Event { HIT, BOUNCE, POWER, FREE, SHELL, STAR, SPLASH, BREAK, BOOM, POP, CLEAR, BUILD, OVER }
    enum class State { AIM, FLY, WALK, CLEAR, WON, OVER }
    /** Qualcosa da mostrare: dove, quanto forte, di che oggetto. */
    class Note(val what: Event, val x: Float, val y: Float, val z: Float, val force: Float = 0f, val body: Body? = null)

    var state = State.AIM; private set
    var level = 0; private set
    var score = 0; private set
    /** Poteri dei tiri rimasti: il primo è quello pronto sulla fionda. */
    val queue = ArrayList<Power>()
    var used = 0; private set
    var streak = 0; private set
    var time = 0f; private set
    /** Potere del tiro in volo, e se è già stato usato. */
    var power = Power.PUFF; private set
    var spent = false; private set
    var stars = 0; private set
    val endless get() = stage == 0
    val hard get() = stage > HARD
    /** Il castello vero, senza il segno della sfida. */
    val castle get() = if (hard) stage - HARD else stage
    /** Si può cambiare l'ordine dei tiri finché non si è lanciato: [i] passa davanti. */
    fun swap(i: Int): Boolean { if (state != State.AIM || i !in 1 until queue.size) return false; queue.add(0, queue.removeAt(i)); return true }
    val solid = Solid(EDGE, ::hit, ::settleBreaks); val pip = Body(Body.Kind.PIP, 0f, SEAT, 0f, SIZE)
    var angle = 0f; private set
    var far = 8f; private set
    val spotX get() = sin(angle) * far
    val spotZ get() = cos(angle) * far
    var star: FloatArray? = null; private set
    val fluffs get() = solid.bodies.filter { it.kind == Body.Kind.FLUFF }
    var plan = Castles.plan(1); private set
    private val notes = ArrayList<Note>(); private val told = ArrayList<Note>(); private val broken = ArrayList<Body>(); private val popped = ArrayList<Body>(); private var still = 0f; private val from = FloatArray(3); private var slamming = false; private var lastBump = 0f

    private fun next() {
        level++; solid.bodies.clear(); solid.freeze(); angle = 0f; far = 8f; used = 0; star = null
        val k = if (endless) (if (level <= 4) level * 2 else 1 + rnd.nextInt(Castles.COUNT)) else castle; plan = Castles.plan(k)
        val spin = if (endless && level > 4) rnd.nextInt(4) * PI.toFloat() / 2 else if (hard) PI.toFloat() / 2 else 0f; plan.make(Castles(solid.bodies, spin)); if (hard) fluffs.forEachIndexed { i, b -> if (i % 2 == 0) b.armor = 1 }; star = plan.star?.let { floatArrayOf(it[0] * cos(spin) + it[2] * sin(spin), it[1], -it[0] * sin(spin) + it[2] * cos(spin)) }
        if (endless) repeat(if (level == 1) 5 else 3) { if (queue.size < MAX) queue += Power.entries[if (level < 3) rnd.nextInt(2) else rnd.nextInt(4)] } else { queue.clear(); (if (hard) plan.powers.reversed() else plan.powers).forEach { queue += when (it) { 'P' -> Power.PUFF; 'T' -> Power.TRIO; 'D' -> Power.DASH; else -> Power.SLAM } } }
        solid.bodies += pip; seat(); state = State.AIM; time = 0f
    }
    private fun seat() { pip.hx = SIZE; pip.weigh(); pip.rest(); pip.x = spotX; pip.y = SEAT; pip.z = spotZ; spent = false; slamming = false; pip.sq.fill(0f) }
    private fun note(e: Event, b: Body, force: Float = 0f) { notes += Note(e, b.x, b.y, b.z, force, b) }

    /** Direzione e velocità di un tiro: [yaw] rispetto al centro, positivo verso destra; [pull] da 0 a 1. */
    private fun aim(yaw: Float, pull: Float, v: FloatArray) {
        val s = 6f + 12.5f * pull.coerceIn(0f, 1f); val a = angle - yaw; val flat = s * cos(PITCH); v[0] = -sin(a) * flat; v[1] = s * sin(PITCH); v[2] = -cos(a) * flat
    }
    /** Traccia del tiro: terne x, y, z ogni ventesimo di secondo, fino al primo ostacolo. Restituisce quanti punti. */
    fun path(yaw: Float, pull: Float, out: FloatArray): Int {
        val v = FloatArray(3); aim(yaw, pull, v); var x = spotX; var y = SEAT; var z = spotZ; var n = 0; val h = 1 / 240f
        while (n * 3 + 2 < out.size) {
            repeat(12) { v[1] -= Solid.GRAVITY * h; x += v[0] * h; y += v[1] * h; z += v[2] * h }
            out[n * 3] = x; out[n * 3 + 1] = y; out[n * 3 + 2] = z; n++
            if (y < SIZE && hypot(x, z) < EDGE || y < -4) break
            if (solid.bodies.any { it !== pip && near(it, x, y, z) < SIZE }) break
        }
        return n
    }
    private fun near(b: Body, x: Float, y: Float, z: Float): Float {
        val dx = x - b.x; val dy = y - b.y; val dz = z - b.z; if (b.kind.ball) return sqrt(dx * dx + dy * dy + dz * dz) - b.hx
        var s = 0f; for (i in 0..2) { val d = dx * b.m[i] + dy * b.m[3 + i] + dz * b.m[6 + i]; val o = max(0f, abs(d) - b.half(i)); s += o * o }; return sqrt(s)
    }

    fun launch(yaw: Float, pull: Float) {
        if (state != State.AIM || queue.isEmpty()) return
        val v = FloatArray(3); aim(yaw, pull, v); pip.vx = v[0]; pip.vy = v[1]; pip.vz = v[2]; pip.wx = v[2] * .4f; pip.wz = -v[0] * .4f
        power = queue.removeAt(0); used++; streak = 0; still = 0f; time = 0f; state = State.FLY
    }

    /** Il tocco in volo: ogni tiro ha il suo potere, da usare una volta sola. */
    fun act(): Boolean {
        if (state != State.FLY || spent || pip.y < -1) return false
        spent = true; note(Event.POWER, pip); val flat = hypot(pip.vx, pip.vz).coerceAtLeast(.5f)
        when (power) {
            Power.PUFF -> { pip.vy = max(pip.vy, 0f) + 4.5f; blast(pip.x, pip.y, pip.z, BLAST, 8f, pip) }
            Power.TRIO -> for (k in -1..1 step 2) { val a = k * .24f; val b = Body(Body.Kind.PIP, pip.x + pip.vz / flat * k * .75f, pip.y, pip.z - pip.vx / flat * k * .75f, SMALL); b.vx = pip.vx * cos(a) + pip.vz * sin(a); b.vz = pip.vz * cos(a) - pip.vx * sin(a); b.vy = pip.vy + .5f; b.wx = pip.wx; b.wz = pip.wz; solid.bodies += b }
            // Dritto verso il castello, appena in discesa: buca i biscotti.
            Power.DASH -> { pip.vx = pip.vx / flat * 23f; pip.vz = pip.vz / flat * 23f; pip.vy = -2.2f - max(0f, pip.y - 2.5f) * 1.4f }
            Power.SLAM -> { pip.vx *= .12f; pip.vz *= .12f; pip.vy = -21f; slamming = true }
        }
        return true
    }

    private fun blast(x: Float, y: Float, z: Float, r: Float, push: Float, but: Body?) {
        solid.awake = true
        for (b in solid.bodies.toList()) if (b !== but) {
            val dx = b.x - x; val dy = b.y - y; val dz = b.z - z; val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(.3f); val reach = r + min(.6f, b.reach * .4f); if (d > reach) continue
            val q = 1 - d / reach; if (!b.held) { val k = push * q * min(1.5f, sqrt(b.im)) / d; b.vx += dx * k; b.vy += dy * k + push * q * .35f; b.vz += dz * k; b.wx += dz * k * .5f; b.wz -= dx * k * .5f }; b.dent(dx / d, dy / d, dz / d, 9f * q)
            when (b.kind) { Body.Kind.FLUFF -> if (q > .32f) free(b, 9f); Body.Kind.CORN -> if (q > .1f) light(b); Body.Kind.BALLOON -> pop(b); Body.Kind.BISCUIT -> if (q > .45f) crack(b); else -> {} }
        }
    }
    private fun light(b: Body) { if (b.fuse < 0) b.fuse = .16f }
    private fun crack(b: Body) { if (b !in broken && (!b.crumb || max(b.hx, max(b.hy, b.hz)) > .3f)) broken += b }
    private fun pop(b: Body) { if (b !in popped) popped += b }
    private fun free(f: Body, v: Float) { if (f in freed) return; if (f.armor > 0 && v < 14f) { if (f.fuse <= 0) { f.armor--; f.fuse = .25f; note(Event.SHELL, f) } } else if (f.fuse <= 0) freed += f }
    private val freed = ArrayList<Body>()

    private fun hit(a: Body, b: Body, v: Float, x: Float, y: Float, z: Float): Boolean {
        var through = false; val ap = a.kind == Body.Kind.PIP; val bp = b.kind == Body.Kind.PIP
        for (k in 0..1) { val f = if (k == 0) a else b; val o = if (k == 0) b else a; val p = o.kind == Body.Kind.PIP
            when (f.kind) {
                Body.Kind.FLUFF -> if (v > 4.4f || p) { val bare = f.armor == 0 && f.fuse <= 0; free(f, v); if (p && bare) { o.vx *= .93f; o.vz *= .93f; through = true } }
                Body.Kind.BALLOON -> { pop(f); if (p) through = true }
                Body.Kind.CORN -> if (v > if (p) 4f else 6.5f) light(f)
                // Il biscotto si spezza e Pip prosegue, un po' più lento.
                Body.Kind.BISCUIT -> if (v > if (p) (if (f.crumb) 9f else 7f) else 9f) { crack(f); if (p) { val s = if (power == Power.DASH && spent) .93f else .72f; o.vx *= s; o.vy *= s; o.vz *= s; through = true } }
                else -> {}
            } }
        if ((ap || bp) && v > 2f && time - lastBump !in 0f.. .06f) { lastBump = time; notes += Note(if (a.kind == Body.Kind.GROUND) Event.BOUNCE else Event.HIT, x, y, z, v, if (ap) b else a) }
        if (slamming && (a === pip || b === pip) && v > 6f) { slamming = false; notes += Note(Event.BOOM, x, y, z, 1f, pip); shock = floatArrayOf(x, y, z) }
        return through
    }
    private var shock: FloatArray? = null

    /** Dopo ogni passetto: ciò che si è rotto diventa pezzi, senza aspettare il fotogramma. */
    private fun settleBreaks() {
        shock?.let { shock = null; blast(it[0], it[1], it[2], 3f, 7.5f, pip) }
        for (b in broken) if (solid.bodies.remove(b)) {
            note(Event.BREAK, b); score += 5; val axis = if (b.hx >= b.hy && b.hx >= b.hz) 0 else if (b.hy >= b.hz) 1 else 2; val h = b.half(axis); if (h < .26f || solid.bodies.size > 90) continue
            val n = if (h > 1.1f) 3 else 2; for (i in 0 until n) { val p = b.piece(axis, (i - (n - 1) / 2f) * 2 * h / n, h / n * .97f); p.vx += (rnd.nextFloat() - .5f) * 1.6f; p.vy += rnd.nextFloat() * .8f; p.vz += (rnd.nextFloat() - .5f) * 1.6f; p.wx += (rnd.nextFloat() - .5f) * 4; p.wz += (rnd.nextFloat() - .5f) * 4; solid.bodies += p }
        }
        broken.clear()
        for (b in popped) if (solid.bodies.remove(b)) { note(Event.POP, b); score += 20; solid.awake = true; for (r in solid.bodies) if (r.tie === b) { r.tie = null; r.held = false } }
        popped.clear()
    }

    init { next() }

    fun step(dt: Float): List<Note> {
        notes.removeAll(told); told.clear(); time += dt; for (b in solid.bodies) { b.jiggle(dt); if (b.kind == Body.Kind.FLUFF && b.fuse > 0) b.fuse -= dt }
        when (state) {
            State.FLY, State.CLEAR -> fly(dt)
            State.AIM, State.WALK -> {
                if (solid.bodies.any { it.kind == Body.Kind.WOOD }) for (b in solid.bodies) if (b.kind == Body.Kind.WOOD) b.move(dt)
                if (state == State.WALK) { val k = min(1f, time / WALK); val s = k * k * (3 - 2 * k); pip.x = from[0] + (spotX - from[0]) * s; pip.z = from[2] + (spotZ - from[2]) * s; pip.y = from[1] + (SEAT - from[1]) * s + sin(k * PI.toFloat()) * 1.6f; if (k >= 1) { seat(); state = State.AIM; time = 0f } }
            }
            else -> {}
        }
        told += notes; return told
    }

    private fun fly(dt: Float) {
        if (spent && power == Power.PUFF && pip.hx < BIG && state == State.FLY) { pip.hx = min(BIG, pip.hx + dt * 5f); pip.weigh() }
        for (b in solid.bodies) if (b.y < -9f) { b.y = -9f; b.rest() }
        solid.step(dt)
        for (b in solid.bodies.toList()) if (b.kind == Body.Kind.CORN && b.fuse >= 0) { b.fuse -= dt; if (b.fuse < 0 && solid.bodies.remove(b)) { note(Event.BOOM, b, 2f); score += 30; blast(b.x, b.y, b.z, 3.3f, 11f, null) } }
        star?.let { s -> if (solid.bodies.any { it.kind == Body.Kind.PIP && hypot(hypot(s[0] - it.x, s[1] - it.y), s[2] - it.z) < it.hx + .6f }) { star = null; score += 200; if (queue.size < MAX) queue.add(0, Power.PUFF); notes += Note(Event.STAR, s[0], s[1], s[2]) } }
        for (b in solid.bodies) {
            if (b.fallen || b.kind == Body.Kind.PIP || b.held) continue
            if (b.kind == Body.Kind.FLUFF) { if (b.startY - b.y > .9f) free(b, 20f) } else if (b.startY - b.y > .6f) { b.fallen = true; score += 10 }
        }
        for (f in freed) if (solid.bodies.remove(f)) { streak++; score += 100 * streak; note(Event.FREE, f, streak.toFloat()) }
        freed.clear()
        if (state == State.CLEAR) { if (time > REST) { if (endless) { next(); notes += Note(Event.BUILD, 0f, 0f, 0f) } else state = State.WON }; return }
        if (pip.y < -3.5f && still >= 0) { still = -99f; note(Event.SPLASH, pip) }
        val lying = solid.bodies.all { it.kind != Body.Kind.PIP || it.y < -3.5f || it.speed < .55f }; if (still >= 0) still = if (lying) still + dt else 0f
        if (solid.bodies.none { it.kind == Body.Kind.FLUFF }) {
            state = State.CLEAR; time = 0f; score += queue.size * 150
            stars = if (used <= plan.par) 3 else if (used <= plan.par + 1) 2 else 1; notes += Note(Event.CLEAR, pip.x, pip.y, pip.z); return
        }
        if (time > 1f && (still > .3f || still < 0) && solid.calm(.3f) && solid.bodies.none { it.kind == Body.Kind.CORN && it.fuse >= 0 } || time > LIMIT) settle()
    }

    private fun settle() {
        solid.bodies.removeAll { it !== pip && (it.y < -1f || it.kind == Body.Kind.PIP) }; solid.freeze()
        if (queue.isEmpty()) { state = State.OVER; note(Event.OVER, pip); return }
        from[0] = pip.x; from[1] = max(pip.y, -2f); from[2] = pip.z; val d = hypot(pip.x, pip.z); val a = if (d < .8f) angle else atan2(pip.x, pip.z); angle = a; far = d.coerceIn(7f, 8.6f)
        // Un posto libero dai pezzi caduti, il più vicino possibile.
        search@ for (i in 0..24) for (r in floatArrayOf(far, 7.6f, 8.6f)) {
            val t = a + (if (i % 2 == 0) i else -i) * .09f; val x = sin(t) * r; val z = cos(t) * r
            if (solid.bodies.none { it !== pip && near(it, x, SEAT, z) < .8f }) { angle = t; far = r; break@search }
        }
        state = State.WALK; time = 0f; pip.rest()
    }

    companion object { const val HARD = 100;
        const val EDGE = 10.4f; const val SIZE = .5f; const val BIG = 1f; const val SMALL = .38f; const val SEAT = 1.15f; const val PITCH = .62f; const val FLUFF = .42f; const val BLAST = 3.1f; const val MAX = 8
        const val WALK = .8f; const val REST = 2.2f; const val LIMIT = 9f
    }
}

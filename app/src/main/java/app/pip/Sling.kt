package app.pip

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Regole di "Lancia Pip". Pip vola con la fionda contro un castello di cuscini per liberare i batuffoli imbronciati.
 * Il tiro dopo parte dal lato in cui è atterrato: così si gira attorno al castello e si sceglie da dove colpirlo.
 */
class Sling(private val rnd: Random = Random.Default) {
    enum class Event { HIT, BOUNCE, PUFF, FREE, STAR, SPLASH, CLEAR, BUILD, OVER }
    enum class State { AIM, FLY, WALK, CLEAR, OVER }

    var state = State.AIM; private set
    var level = 0; private set
    var score = 0; private set
    var throws = 6; private set
    /** Batuffoli liberati con l'ultimo tiro. */
    var streak = 0; private set
    var time = 0f; private set
    var puffed = false; private set
    val solid = Solid(EDGE, ::hit); val pip = Body(Body.Kind.PIP, 0f, SEAT, 0f, SIZE)
    /** Dove sta la fionda: angolo attorno al castello e distanza. */
    var angle = 0f; private set
    var far = 7f; private set
    val spotX get() = sin(angle) * far
    val spotZ get() = cos(angle) * far
    /** Stella sospesa: chi la prende al volo guadagna un tiro. */
    var star: FloatArray? = null; private set
    val fluffs get() = solid.bodies.filter { it.kind == Body.Kind.FLUFF }
    /** Dove è successa l'ultima cosa, e quanto forte. */
    val at = FloatArray(3); var force = 0f; private set
    private val events = ArrayList<Event>(); private val free = ArrayList<Body>(); private var still = 0f; private var from = FloatArray(3)

    private fun next() {
        level++; solid.bodies.clear(); solid.freeze(); angle = 0f; far = 7f; build(); solid.bodies += pip; seat(); state = State.AIM; time = 0f
    }
    private fun seat() { pip.hx = SIZE; pip.weigh(); pip.rest(); pip.x = spotX; pip.y = SEAT; pip.z = spotZ; puffed = false }

    /** Direzione e velocità di un tiro: [yaw] rispetto al centro, positivo verso destra; [pull] da 0 a 1. */
    private fun aim(yaw: Float, pull: Float, v: FloatArray) {
        val s = 5f + 12f * pull.coerceIn(0f, 1f); val a = angle - yaw; val flat = s * cos(PITCH)
        v[0] = -sin(a) * flat; v[1] = s * sin(PITCH); v[2] = -cos(a) * flat
    }
    /** Traccia del tiro: terne x, y, z ogni ventesimo di secondo, fino al primo ostacolo. Restituisce quanti punti. */
    fun path(yaw: Float, pull: Float, out: FloatArray): Int {
        val v = FloatArray(3); aim(yaw, pull, v); var x = spotX; var y = SEAT; var z = spotZ; var n = 0; val h = 1 / 120f
        while (n * 3 + 2 < out.size) {
            repeat(6) { v[1] -= Solid.GRAVITY * h; x += v[0] * h; y += v[1] * h; z += v[2] * h }
            out[n * 3] = x; out[n * 3 + 1] = y; out[n * 3 + 2] = z; n++
            if (y < SIZE && hypot(x, z) < EDGE || y < -4) break
            if (solid.bodies.any { it !== pip && near(it, x, y, z) < SIZE }) break
        }
        return n
    }
    private fun near(b: Body, x: Float, y: Float, z: Float): Float {
        val dx = x - b.x; val dy = y - b.y; val dz = z - b.z; if (b.kind.ball) return sqrt(dx * dx + dy * dy + dz * dz) - b.hx
        var s = 0f; for (i in 0..2) { val d = dx * b.m[i] + dy * b.m[3 + i] + dz * b.m[6 + i]; val o = max(0f, kotlin.math.abs(d) - b.half(i)); s += o * o }; return sqrt(s)
    }

    fun launch(yaw: Float, pull: Float) {
        if (state != State.AIM) return
        val v = FloatArray(3); aim(yaw, pull, v); pip.vx = v[0]; pip.vy = v[1]; pip.vz = v[2]; pip.wx = v[2] * .5f; pip.wz = -v[0] * .5f
        throws--; streak = 0; still = 0f; time = 0f; state = State.FLY
    }
    /** In volo Pip si gonfia, una volta per tiro: rimbalza in su e spinge via tutto quello che ha attorno. */
    fun puff(): Boolean {
        if (state != State.FLY || puffed || pip.y < -1) return false
        puffed = true; pip.vy = max(pip.vy, 0f) + 4.5f; events += Event.PUFF; at[0] = pip.x; at[1] = pip.y; at[2] = pip.z
        for (b in solid.bodies) if (b !== pip) {
            val dx = b.x - pip.x; val dy = b.y - pip.y; val dz = b.z - pip.z; val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(.3f); if (d > BLAST) continue
            solid.awake = true; val k = 8.5f * (1 - d / BLAST) * min(1.4f, sqrt(b.im)) / d; b.vx += dx * k; b.vy += dy * k + k * .4f; b.vz += dz * k; b.wobble = 1f
            if (b.kind == Body.Kind.FLUFF && d < BLAST * .75f) free += b
        }
        return true
    }

    private fun hit(a: Body, b: Body, v: Float, x: Float, y: Float, z: Float) {
        for (f in arrayOf(a, b)) { f.wobble = max(f.wobble, min(1f, v / 9)); if (f.kind == Body.Kind.FLUFF && (v > 3.2f || a === pip || b === pip)) free += f }
        if ((a === pip || b === pip) && v > force) { force = v; at[0] = x; at[1] = y; at[2] = z; bump = if (a.kind == Body.Kind.GROUND) Event.BOUNCE else Event.HIT }
    }
    private var bump: Event? = null

    fun step(dt: Float): List<Event> {
        events.removeAll(gone); gone.clear(); time += dt; for (b in solid.bodies) b.wobble = max(0f, b.wobble - dt * 1.6f)
        when (state) {
            State.FLY, State.CLEAR -> fly(dt)
            State.WALK -> {
                val k = min(1f, time / WALK); val s = k * k * (3 - 2 * k); pip.x = from[0] + (spotX - from[0]) * s; pip.z = from[2] + (spotZ - from[2]) * s; pip.y = from[1] + (SEAT - from[1]) * s + sin(k * PI.toFloat()) * 1.6f
                if (k >= 1) { seat(); state = State.AIM; time = 0f }
            }
            else -> {}
        }
        gone += events; return events
    }
    private val gone = ArrayList<Event>()

    private fun fly(dt: Float) {
        force = 0f; bump = null
        if (puffed && pip.hx < BIG && state == State.FLY) { pip.hx = min(BIG, pip.hx + dt * 5f); pip.weigh() }
        for (b in solid.bodies) if (b.y < -9f) { b.y = -9f; b.rest() }
        solid.step(dt); bump?.let { if (force > 2f) events += it }
        star?.let { s -> val dx = s[0] - pip.x; val dy = s[1] - pip.y; val dz = s[2] - pip.z; if (dx * dx + dy * dy + dz * dz < (pip.hx + .55f) * (pip.hx + .55f)) { star = null; throws = min(MAX, throws + 1); score += 50; at[0] = s[0]; at[1] = s[1]; at[2] = s[2]; events += Event.STAR } }
        for (b in solid.bodies) {
            if (b.fallen || b === pip) continue
            if (b.kind == Body.Kind.FLUFF) { if (b.startY - b.y > .9f) free += b } else if (b.startY - b.y > .6f) { b.fallen = true; score += 10 }
        }
        for (f in free) if (solid.bodies.remove(f)) { streak++; score += 100 * streak; at[0] = f.x; at[1] = f.y; at[2] = f.z; lost += f; events += Event.FREE }
        free.clear()
        if (state == State.CLEAR) { if (time > REST) { next(); throws = min(MAX, throws + 3); events += Event.BUILD }; return }
        if (pip.y < -3.5f && still >= 0) { still = -99f; events += Event.SPLASH }
        val lying = pip.y < -3.5f || pip.speed < .5f; if (still >= 0) still = if (lying) still + dt else 0f
        if (fluffs.isEmpty()) { state = State.CLEAR; time = 0f; events += Event.CLEAR; return }
        if (time > 1f && (still > .3f || still < 0) && solid.calm(.4f) || time > LIMIT) settle()
    }
    /** Batuffoli appena liberati: la vista li fa volare via contenti. */
    val lost = ArrayList<Body>()

    private fun settle() {
        solid.bodies.removeAll { it !== pip && it.y < -1f }; solid.freeze()
        if (throws <= 0) { state = State.OVER; events += Event.OVER; return }
        from = floatArrayOf(pip.x, max(pip.y, -2f), pip.z); val d = hypot(pip.x, pip.z)
        val a = if (d < .8f) angle else atan2(pip.x, pip.z); angle = a; far = d.coerceIn(6.2f, 8f)
        // Un posto libero dai cuscini caduti, il più vicino possibile.
        search@ for (i in 0..24) for (r in floatArrayOf(far, 7f, 8f)) {
            val t = a + (if (i % 2 == 0) i else -i) * .09f; val x = sin(t) * r; val z = cos(t) * r
            if (solid.bodies.none { it !== pip && near(it, x, SEAT, z) < .8f }) { angle = t; far = r; break@search }
        }
        state = State.WALK; time = 0f; pip.rest()
    }

    // ---- Castelli ----

    private var spin = 0f
    private fun put(kind: Body.Kind, x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, turn: Float = 0f) {
        val c = cos(spin); val s = sin(spin); solid.bodies += Body(kind, x * c + z * s, y, -x * s + z * c, hx, hy, hz, spin + turn, rnd.nextInt(5))
    }
    private fun fluff(x: Float, y: Float, z: Float) { val c = cos(spin); val s = sin(spin); solid.bodies += Body(Body.Kind.FLUFF, x * c + z * s, y + FLUFF, -x * s + z * c, FLUFF, tone = rnd.nextInt(3)) }
    private val soft = Body.Kind.CUSHION; private val hard = Body.Kind.BISCUIT; private val jelly = Body.Kind.JELLY

    private fun tower(x: Float, z: Float, n: Int, kind: Body.Kind) { for (i in 0 until n) put(kind, x, .5f + i, z, .5f, .5f, .5f); fluff(x, n.toFloat(), z) }
    private fun arch(x: Float, z: Float, turn: Float, under: Boolean, over: Boolean, y: Float = 0f) {
        val c = cos(turn); val s = sin(turn); for (k in -1..1 step 2) put(hard, x + k * c * .95f, y + .8f, z - k * s * .95f, .28f, .8f, .42f, turn)
        put(soft, x, y + 1.8f, z, 1.35f, .2f, .5f, turn); if (under) fluff(x, y, z); if (over) fluff(x, y + 2f, z)
    }
    private fun pyramid(n: Int) { for (r in 0 until n) for (i in 0 until n - r) put(if (r % 2 == 0) soft else jelly, (i - (n - r - 1) / 2f) * 1.06f, .5f + r, 0f, .5f, .5f, .5f); fluff(0f, n.toFloat(), 0f); fluff(-n * .5f - .7f, 0f, 0f); fluff(n * .5f + .7f, 0f, 0f) }
    private fun wall(z: Float, w: Int, h: Int) { for (r in 0 until h) for (i in 0 until w - r % 2) put(hard, (i - (w - r % 2 - 1) / 2f) * 1.24f, .36f + r * .72f, z, .6f, .36f, .4f) }
    private fun fort(floors: Int) {
        for (f in 0 until floors) { val y = f * 1.9f; val r = 1.05f - f * .2f; for (k in 0..3) put(if (f == 0) hard else soft, if (k and 1 == 0) r else -r, y + .8f, if (k and 2 == 0) r else -r, .28f, .8f, .28f); put(if (f % 2 == 0) soft else jelly, 0f, y + 1.75f, 0f, r + .4f, .15f, r + .4f); fluff(0f, y, 0f) }
        fluff(0f, floors * 1.9f, 0f)
    }
    private fun planks(n: Int) { for (i in 0 until n) for (k in -1..1 step 2) { val a = i % 2 == 0; put(if (i % 3 == 2) jelly else soft, if (a) 0f else k * .7f, .25f + i * .5f, if (a) k * .7f else 0f, if (a) 1.1f else .3f, .25f, if (a) .3f else 1.1f) }; fluff(.0f + if (n % 2 == 0) .7f else 0f, n * .5f, if (n % 2 == 0) 0f else .7f) }
    private fun bridge() { for (k in -1..1 step 2) for (i in 0..2) put(if (i == 1) jelly else soft, k * 1.7f, .5f + i, 0f, .5f, .5f, .5f); put(hard, 0f, 3.16f, 0f, 2.3f, .16f, .5f); fluff(-1.2f, 3.32f, 0f); fluff(1.2f, 3.32f, 0f); fluff(0f, 0f, 0f) }
    private fun ring() { for (k in 0..2) { val a = k * 2.094f; arch(sin(a) * 1.9f, cos(a) * 1.9f, a, false, true) }; fluff(0f, 0f, 0f) }

    private fun build() {
        spin = 0f; star = null
        when (if (level <= 8) level else 9) {
            1 -> { tower(0f, 0f, 3, soft); tower(1.7f, -.6f, 1, soft) }
            2 -> { arch(0f, 0f, 0f, true, true); tower(-2.4f, -.5f, 1, jelly) }
            3 -> pyramid(3)
            4 -> { wall(1.4f, 4, 4); tower(-1.2f, -.4f, 1, soft); tower(1.2f, -.4f, 1, soft) }
            5 -> fort(2)
            6 -> { planks(7); tower(-2.6f, 0f, 2, jelly); tower(2.6f, 0f, 2, jelly) }
            7 -> ring()
            8 -> bridge()
            else -> {
                spin = rnd.nextInt(8) * PI.toFloat() / 4
                when (rnd.nextInt(6)) { 0 -> pyramid(4); 1 -> fort(2 + rnd.nextInt(2)); 2 -> planks(6 + rnd.nextInt(5)); 3 -> ring(); 4 -> bridge(); else -> { arch(-1.45f, 0f, 0f, true, true); arch(1.45f, 0f, 0f, true, true) } }
                if (level % 3 == 0) { spin = 0f; wall(4.2f, 4, 2) }
                // Torri attorno, solo dove c'è davvero posto.
                spin = 0f; var left = min(3, 1 + (level - 9) / 4)
                repeat(40) { val t = rnd.nextFloat() * 6.28f; val x = sin(t) * 3.7f; val z = cos(t) * 3.7f; if (left > 0 && solid.bodies.all { near(it, x, it.y, z) > .85f }) { left--; tower(x, z, 1 + rnd.nextInt(2), if (rnd.nextBoolean()) hard else jelly) } }
            }
        }
        if (level % 2 == 0) { val a = (rnd.nextFloat() - .5f) * 1.3f; star = floatArrayOf(sin(a) * 3.4f, 3.6f + rnd.nextFloat() * .8f, cos(a) * 3.4f) }
    }

    init { next() }

    companion object {
        const val EDGE = 9.6f; const val SIZE = .5f; const val BIG = 1f; const val SEAT = 1.15f; const val PITCH = .7f; const val FLUFF = .42f; const val BLAST = 3.2f; const val MAX = 9
        const val WALK = .8f; const val REST = 2.4f; const val LIMIT = 7f
    }
}

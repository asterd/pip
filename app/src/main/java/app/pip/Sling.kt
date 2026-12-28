package app.pip

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Il potere di ogni Pip, che si usa toccando mentre è in volo. */
enum class Power { PUFF, TRIO, DASH, SLAM, BOOM, SPRING }
/** Potenziamenti da usare prima di un tiro: se ne guadagnano prendendo tre stelle. */
enum class Boost(val title: Int) { SIGHT(R.string.b_sight), GIANT(R.string.b_giant), QUAKE(R.string.b_quake) }

/**
 * Regole di "Lancia Pip": fionda a sinistra, costruzione a destra, da far cadere con pochi tiri.
 * Chi fa pace è così contento che contagia i vicini: capire da chi cominciare vale quanto la mira.
 * [stage] è il castello; con 0 si va avanti senza fine, oltre [HARD] è la sfida dello stesso castello.
 */
class Sling(val stage: Int, private val rnd: Random = Random.Default) {
    enum class Event { HIT, BOUNCE, POWER, FREE, JOY, SHELL, BREAK, CRACK, BOOM, POP, STAR, CLEAR, BUILD, OVER }
    enum class State { AIM, FLY, CLEAR, WON, OVER }
    class Note(val what: Event, val x: Float, val y: Float, val force: Float = 0f, val body: Body? = null)
    /** Colonna d'aria che spinge in alto. */
    class Fan(val x: Float, val half: Float, val top: Float)

    val flat = Flat()
    val queue = ArrayList<Power>()
    val fans = ArrayList<Fan>()
    var pip = body(); private set
    /** I Pip in volo: uno, o tre con il potere del trio. */
    val flying = ArrayList<Body>()
    var state = State.AIM; private set
    var power = Power.PUFF; private set
    var spent = false; private set
    var level = 1; private set
    var score = 0; private set
    var used = 0; private set
    var stars = 0; private set
    var streak = 0; private set
    var time = 0f; private set
    var star: FloatArray? = null; private set
    /** Potenziamenti attivi sul prossimo tiro. */
    var sight = false; private set
    var giant = false; private set
    private val notes = ArrayList<Note>(); private var plan = Castles.plan(1); private var jumps = 0; private var calm = 0f

    val endless get() = stage == 0
    val hard get() = stage > HARD
    val castle get() = if (hard) stage - HARD else stage
    val foes get() = flat.bodies.filter { it.kind == Body.Kind.FOE }
    val par get() = plan.par
    init { build() }

    private fun body(r: Float = PIP) = Body(Body.Kind.PIP, SX, SY, r, r, true, 0)
    private fun build() {
        val k = if (endless) (if (level <= 6) level else 1 + rnd.nextInt(Castles.COUNT)) else castle; plan = Castles.plan(k); flat.bodies.clear(); fans.clear(); flat.awake = false
        plan.make(Castles(flat.bodies, fans)); star = plan.star?.copyOf(); val shots = plan.powers.map { Power.entries["PTDSBM".indexOf(it)] }
        if (endless) repeat(if (level == 1) 4 else 2) { if (queue.size < MAX) queue += if (it == 0) shots[0] else Power.entries[rnd.nextInt(min(6, 1 + level))] }
        else { queue.clear(); queue += if (hard) shots.take(min(shots.size - 1, plan.par + 1)) else shots }
        if (hard || endless && level > 6) foes.forEachIndexed { i, b -> if (i % 2 == 0 && !b.boss) b.shell = 1 }
    }

    /** Un tiro in fila passa avanti, finché si sta mirando. */
    fun swap(i: Int): Boolean { if (state != State.AIM || i !in 1 until queue.size) return false; queue.add(0, queue.removeAt(i)); return true }
    fun boost(b: Boost): Boolean {
        if (state != State.AIM || hard || queue.isEmpty()) return false
        when (b) {
            Boost.SIGHT -> { if (sight) return false; sight = true }
            Boost.GIANT -> { if (giant) return false; giant = true }
            Boost.QUAKE -> { flat.wake(); for (q in flat.bodies) if (q.im > 0 && !q.held) { q.vx += (rnd.nextFloat() - .5f) * 5f; q.vy += 1.5f + rnd.nextFloat() * 3f; q.w += (rnd.nextFloat() - .5f) * 4f }; for (q in foes) hurt(q, 1.1f, null); time = 0f; state = State.FLY; spent = true; power = Power.PUFF; notes += Note(Event.BOOM, 15f, 0f, 2f) }
        }
        return true
    }

    /** Lancia con angolo [a] (radianti) e forza [k] da 0 a 1. */
    fun launch(a: Float, k: Float) {
        if (state != State.AIM || queue.isEmpty()) return
        power = queue.removeAt(0); used++; streak = 0; time = 0f; calm = 0f; spent = false; jumps = 0; state = State.FLY
        pip = body(if (giant) PIP * 1.55f else PIP); val v = speed(k); pip.vx = cos(a) * v; pip.vy = sin(a) * v; pip.w = -3f; if (power == Power.SPRING) pip.bounce = .78f
        giant = false; sight = false; flying.clear(); flying += pip; flat.bodies += pip; flat.wake()
    }
    private fun speed(k: Float) = 6f + 12.5f * k.coerceIn(0f, 1f)
    /** La traiettoria prevista, a coppie x, y; si ferma dove Pip toccherebbe qualcosa. */
    fun path(a: Float, k: Float, out: FloatArray, dt: Float = .05f): Int {
        var x = SX; var y = SY; val v = speed(k); val vx = cos(a) * v; var vy = sin(a) * v; var n = 0; val r = if (giant) PIP * 1.55f else PIP
        while (n < out.size / 2) { repeat(4) { val h = dt / 4; vy -= Flat.G * h; x += vx * h; y += vy * h; for (f in fans) if (y < f.top && kotlin.math.abs(x - f.x) < f.half) vy += LIFT * h; if (y < r || touches(x, y, r)) { out[n * 2] = x; out[n * 2 + 1] = y; return n + 1 } }; out[n * 2] = x; out[n * 2 + 1] = y; n++ }
        return n
    }
    private fun touches(x: Float, y: Float, r: Float) = flat.bodies.any { b -> val dx = x - b.x; val dy = y - b.y; if (b.round) hypot(dx, dy) < r + b.hx else { val c = cos(b.a); val s = sin(b.a); val lx = kotlin.math.abs(c * dx + s * dy) - b.hx; val ly = kotlin.math.abs(-s * dx + c * dy) - b.hy; hypot(maxOf(0f, lx), maxOf(0f, ly)) < r } }

    /** Usa il potere del Pip in volo. */
    fun act(): Boolean {
        if (state != State.FLY || spent || pip !in flat.bodies) return false
        val p = pip; flat.wake(); var force = 1f
        when (power) {
            Power.PUFF -> { p.hx *= 1.9f; p.hy = p.hx; p.weigh(.62f); push(p.x, p.y, 2.5f, 6f, 1f, p) }
            Power.TRIO -> for (s in intArrayOf(-1, 1)) { val a = s * .2f; val q = body(p.hx * .86f); q.x = p.x; q.y = p.y + s * p.hx * 1.9f; q.vx = p.vx * cos(a) - p.vy * sin(a); q.vy = p.vx * sin(a) + p.vy * cos(a); flying += q; flat.bodies += q }
            Power.DASH -> { val v = p.speed.coerceAtLeast(1f); val go = maxOf(23f, v * 1.8f); p.vx *= go / v; p.vy *= go / v; p.weigh(1.25f) }
            Power.SLAM -> { p.vx *= .08f; p.vy = -25f; p.weigh(1.7f) }
            Power.BOOM -> { force = 2f; blast(p.x, p.y, 3.1f, 13f, 9f, p) }
            Power.SPRING -> { p.vy = maxOf(p.vy, 0f) * .3f + 8.5f; p.vx = p.vx.coerceAtLeast(5f) + 2f; if (++jumps < 2) { notes += Note(Event.POWER, p.x, p.y, force); return true } }
        }
        spent = true; notes += Note(Event.POWER, p.x, p.y, force); return true
    }

    /** Spinge via da un punto; l'effetto cala con la distanza. */
    private fun push(x: Float, y: Float, r: Float, v: Float, harm: Float, but: Body? = null) {
        for (b in flat.bodies.toList()) { if (b === but || b.im == 0f) continue; val dx = b.x - x; val dy = b.y - y; val d = hypot(dx, dy); val k = 1 - (d - b.reach * .6f).coerceAtLeast(0f) / r; if (k <= 0) continue
            if (!b.held) { val g = v * k / (1f + b.mass * .35f); b.vx += dx / d.coerceAtLeast(.2f) * g; b.vy += dy / d.coerceAtLeast(.2f) * g + g * .35f; b.w += (rnd.nextFloat() - .5f) * g }; if (b.kind != Body.Kind.PIP) hurt(b, harm * k, null) }
        flat.wake()
    }
    private fun blast(x: Float, y: Float, r: Float, v: Float, harm: Float, but: Body?) { notes += Note(Event.BOOM, x, y, harm / 4); push(x, y, r, v, harm, but) }

    /** Toglie [k] di resistenza; a zero si rompe, scoppia o fa pace. */
    private fun hurt(b: Body, k: Float, by: Body?) {
        if (b.kind.hard == 0f || b.hp <= 0 || b !in flat.bodies || k <= 0) return
        if (b.shell > 0) { if (k > 1f) { b.shell = 0; b.hit = 0f; notes += Note(Event.SHELL, b.x, b.y, k, b) }; return }
        val was = b.hp; b.hp -= k; b.hit = 0f
        if (b.hp > 0) { if (b.kind == Body.Kind.FOE || was > b.kind.hard * .55f && b.hp <= b.kind.hard * .55f) notes += Note(Event.CRACK, b.x, b.y, k, b); return }
        when (b.kind) {
            Body.Kind.FOE -> free(b)
            Body.Kind.CORN -> { flat.remove(b); score += 50; blast(b.x, b.y, 2.7f, 11f, 7f, null) }
            Body.Kind.BALLOON -> { flat.remove(b); score += 50; notes += Note(Event.POP, b.x, b.y, k, b); for (q in flat.bodies) if (q.rope === b) { q.rope = null; q.held = false }; flat.wake() }
            else -> { flat.remove(b); score += if (b.kind == Body.Kind.CHOCO) 80 else 30; notes += Note(Event.BREAK, b.x, b.y, k, b) }
        }
    }
    private fun free(b: Body) {
        flat.remove(b); streak++; val gain = (if (b.boss) 1000 else 200) * streak; score += gain; notes += Note(Event.FREE, b.x, b.y, gain.toFloat(), b)
        if (b.who == Cast.CLOCK) push(b.x, b.y, 2.8f, 9f, 3f)
        // La gioia è contagiosa: chi sta vicino si addolcisce un po'.
        for (q in foes) if (q.hp > 0 && hypot(q.x - b.x, q.y - b.y) < JOY + b.hx) { notes += Note(Event.JOY, q.x, q.y, 0f, b); if (q.shell == 0) hurt(q, 1.1f, null) }
    }

    fun step(dt: Float): List<Note> {
        val out = ArrayList<Note>(notes); notes.clear(); time += dt
        for (b in flat.bodies) { b.age += dt; b.hit += dt; if (b.who == Cast.GHOST) b.y = b.homeY + sin(b.age * 1.7f + b.x) * .22f }
        when (state) {
            State.WON, State.OVER -> { flat.step(dt); return out }
            State.CLEAR -> { flat.step(dt); if (time > 2f) if (endless) { level++; flying.clear(); build(); state = State.AIM; time = 0f; out += Note(Event.BUILD, 0f, 0f) } else state = State.WON; return out }
            else -> {}
        }
        if (flat.awake) for (f in fans) for (b in flat.bodies) if (b.im > 0 && !b.held && b.y < f.top && kotlin.math.abs(b.x - f.x) < f.half) b.vy += LIFT * dt * min(1.4f, 1f / b.mass.coerceAtLeast(.7f))
        flat.step(dt)
        for (h in flat.hits.toList()) land(h)
        star?.let { s -> flying.firstOrNull { it in flat.bodies && hypot(it.x - s[0], it.y - s[1]) < it.hx + .55f }?.let { star = null; score += 200; if (queue.size < MAX) queue += Power.PUFF; notes += Note(Event.STAR, s[0], s[1]) } }
        for (b in flat.bodies.toList()) if (b.x !in -6f..34f || b.y < -3f) { if (b.kind == Body.Kind.FOE) free(b) else flat.remove(b) }
        if (state == State.FLY) settle(dt)
        out += notes; notes.clear(); return out
    }

    private fun land(h: Flat.Hit) {
        val a = h.a; val b = h.b; val mine = a.kind == Body.Kind.PIP || b?.kind == Body.Kind.PIP; val k = h.force
        if (mine) { val other = if (a.kind == Body.Kind.PIP) b else a; notes += Note(if (other == null) Event.BOUNCE else Event.HIT, h.x, h.y, k, other)
            // La picchiata fa tremare tutto intorno al punto in cui arriva.
            val p = if (a.kind == Body.Kind.PIP) a else b!!; if (power == Power.SLAM && spent && p === pip && jumps == 0) { jumps = 1; push(h.x, h.y, 2.6f, 7f, 3.5f, p) } } else if (k > 5f) notes += Note(Event.HIT, h.x, h.y, k * .6f, b ?: a)
        val boost = if (mine) 1.15f * if (power == Power.DASH && spent) 1.7f else 1f else .8f
        for (q in listOf(a, b)) if (q != null && q.kind != Body.Kind.PIP) hurt(q, (k * boost - if (q.kind == Body.Kind.FOE) 1.1f else 1.5f).coerceAtMost(if (q.boss) 6f else 99f), if (mine) pip else null)
    }

    private fun settle(dt: Float) {
        if (foes.isEmpty()) { state = State.CLEAR; time = 0f; score += queue.size * 300; stars = if (used <= plan.par) 3 else if (used == plan.par + 1) 2 else 1; notes += Note(Event.CLEAR, pip.x, pip.y); return }
        val live = flying.filter { it in flat.bodies }; calm = if (live.all { it.speed < .9f } && !flat.bodies.any { it.im > 0 && !it.held && it.speed > 1.2f }) calm + dt else 0f
        if (calm < .55f && time < 9f) return
        for (p in live) { notes += Note(Event.POP, p.x, p.y, 0f, p); flat.remove(p) }; flying.clear(); time = 0f; streak = 0
        if (queue.isEmpty()) { state = State.OVER; notes += Note(Event.OVER, SX, SY) } else state = State.AIM
    }
    companion object { const val HARD = 100; const val PIP = .46f; const val SX = 2.7f; const val SY = 2.15f; const val MAX = 7; const val JOY = 1.35f; const val LIFT = 26f }
}

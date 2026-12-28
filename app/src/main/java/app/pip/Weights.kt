package app.pip

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Regole di "Weights": Pip regge una trave sulla testa e ci si posa sopra quello che arriva, senza farla inclinare troppo.
 * Le posizioni sulla trave vanno da -1 a 1; il peso conta quanto la distanza dal punto in cui Pip la regge.
 * [level] 0 è la resistenza: pezzi senza fine, sempre più in fretta.
 */
class Weights(val level: Int, private val rnd: Random = Random.Default) {
    /** Peso, mezza larghezza e altezza di ogni cosa. */
    enum class Kind(val mass: Float, val half: Float, val tall: Float) {
        BISCUIT(1.8f, .14f, .17f), MELON(3f, .15f, .27f), ICE(2f, .12f, .24f), BALL(1.5f, .1f, .2f), BALLOON(-1.2f, .09f, .1f), HONEY(1f, .11f, .21f), EGG(.7f, .1f, .24f), SNAIL(1.1f, .14f, .2f)
    }
    enum class Event { LAND, HEAVY, MELTED, HATCH, BUMP, FELL, WARN, GUST, CREAK, TICK, LEAVE, WON, LOST }
    enum class State { PLACE, HOLD, WON, LOST }
    class Item(val kind: Kind, var u: Float) {
        var mass = kind.mass; var v = 0f; var age = 0f; var turn = 0f; var base = 0f
        /** Altezza sopra al punto d'appoggio finché cade; a zero è posato. */
        var up = 0f; var fall = 0f; var hatched = false; var dir = 1
        val landed get() = up <= 0f
        val scale get() = if (kind == Kind.ICE) sqrt((mass / Kind.ICE.mass).coerceIn(.05f, 1f)) else if (hatched) 1.15f else 1f
    }
    /** [cap] è lo sbilanciamento che porta al limite; [wind] la forza delle folate; [sway] quanto ondeggia Pip; [size] la lunghezza della trave. */
    class Plan(val queue: String, val cap: Float, val off: Float = 0f, val wind: Float = 0f, val sway: Float = 0f, val size: Float = 1f, val ends: Boolean = true, val pre: List<Pair<Char, Float>> = emptyList(), val limit: Float = 32f)

    val plan = if (level == 0) Plan("", 2.6f, wind = .9f, ends = false) else PLANS[(level - 1).coerceIn(PLANS.indices)]
    val items = ArrayList<Item>(); val queue = ArrayList<Kind>()
    val endless get() = level == 0
    /** Inclinazione in radianti: positiva se pende a destra. */
    var angle = 0f; private set
    private var spin = 0f
    var time = 0f; private set
    var state = State.PLACE; private set
    var placed = 0; private set
    var fallen = 0; private set
    var hold = HOLD; private set
    /** Inclinazione massima raggiunta, da 0 a 1 del limite. */
    var peak = 0f; private set
    /** Verso della folata in arrivo o in corso, e quanto manca. */
    var gust = 0; private set
    var warn = 0f; private set
    var blow = 0f; private set
    /** In resistenza, il tempo per decidere. */
    var patience = 1f; private set
    private var next = 5f; private var over = 0f; private var creak = false; private var rest = 0f; private var tick = 3
    val total = plan.queue.length
    val limit get() = Math.toRadians(plan.limit.toDouble()).toFloat()
    val pivot get() = plan.off + (plan.sway + if (endless) (placed - 20).coerceIn(0, 40) * .002f else 0f) * sin(time * .9f)
    private val cap get() = if (endless) (plan.cap - placed * .03f).coerceAtLeast(1.15f) else plan.cap
    private val wait get() = (6.5f - placed * .09f).coerceAtLeast(2.4f)
    /** Il pezzo che si sta per posare. */
    val current get() = queue.firstOrNull()

    init { for ((c, u) in plan.pre) items += Item(of(c), u); if (endless) refill() else plan.queue.forEach { queue += of(it) }; stack() }
    private fun of(c: Char) = Kind.entries["BMISPHEL".indexOf(c)]
    private fun refill() { while (queue.size < 4) { val n = placed + queue.size; val open = when { n < 4 -> 2; n < 8 -> 4; n < 14 -> 5; n < 20 -> 7; else -> 8 }; queue += if (n < 2) Kind.BISCUIT else Kind.entries[rnd.nextInt(open)] } }

    /** Lascia cadere il pezzo sopra al punto [u] della trave. */
    fun drop(u: Float): Boolean {
        if (state != State.PLACE || rest > 0 || queue.isEmpty()) return false
        items += Item(queue.removeAt(0), u.coerceIn(-plan.size + .06f, plan.size - .06f)).also { it.up = 1.05f }; placed++; rest = .45f; patience = 1f; if (endless) refill(); return true
    }
    val ready get() = state == State.PLACE && rest <= 0 && queue.isNotEmpty()

    /** Sbilanciamento attuale, senza il vento; serve anche per capire dove conviene posare. */
    fun torque(): Float { val p = pivot; var t = 0f; for (i in items) if (i.landed) t += i.mass * (i.u - p); return t }

    fun step(dt: Float): List<Event> {
        val out = ArrayList<Event>(); var left = dt.coerceAtMost(.04f); while (left > 0 && state != State.WON && state != State.LOST) { val h = minOf(left, 1 / 120f); sub(h, out); left -= h }
        if (state == State.LOST) { angle += spin * dt; spin += dt * 2.5f * if (angle > 0) 1 else -1; angle = angle.coerceIn(-1.1f, 1.1f); for (i in items) { i.u += dt * 1.6f * sin(angle); i.turn += dt * 200 } }
        return out
    }
    private fun sub(h: Float, out: ArrayList<Event>) {
        time += h; rest = maxOf(0f, rest - h); weather(h, out)
        for (i in items.toList()) { i.age += h; if (!i.landed) { i.fall += 9f * h; i.up -= i.fall * h; if (i.up <= 0f) touch(i, out) } else live(i, h, out) }
        if (endless && items.size > 13) { items.removeAt(0); out += Event.LEAVE }
        stack()
        val load = items.sumOf { if (it.landed) abs(it.mass).toDouble() else 0.0 }.toFloat(); val inertia = 1f + load * .12f; val stiff = PULL * cap.let { it / limit } + if (level in 1..2) 1.2f else 0f
        val push = PULL * (torque() * cos(angle) + if (blow > 0) gust * plan.wind * (if (endless) (placed / 25f).coerceIn(.4f, 1.2f) else 1f) else 0f)
        spin += (push - stiff * angle - 1.0f * sqrt(stiff * inertia) * spin) / inertia * h; angle += spin * h
        val k = abs(angle) / limit; peak = maxOf(peak, minOf(1f, k)); if (k > .7f != creak) { creak = !creak; if (creak) out += Event.CREAK }
        if (k >= 1f) { over += h; angle = angle.coerceIn(-limit * 1.04f, limit * 1.04f); if (over > .25f) { state = State.LOST; out += Event.LOST; return } } else over = 0f
        if (endless && ready) { patience -= h / wait; if (patience <= 0f) drop(sin(time * 1.3f) * .8f) }
        if (state == State.PLACE && queue.isEmpty() && items.all { it.landed }) { state = State.HOLD; hold = HOLD; tick = 3; out += Event.TICK }
        if (state == State.HOLD) { hold -= h; if (hold.toInt() + 1 < tick && hold > 0) { tick--; out += Event.TICK }; if (hold <= 0) { state = State.WON; out += Event.WON } }
    }
    private fun weather(h: Float, out: ArrayList<Event>) {
        if (plan.wind == 0f || endless && placed < 8) return
        if (blow > 0) { blow -= h; if (blow <= 0) next = 3.4f + rnd.nextFloat() * 2.4f; return }
        if (warn > 0) { warn -= h; if (warn <= 0) { blow = 1.1f; out += Event.GUST }; return }
        next -= h; if (next <= 0) { warn = 1.2f; gust = if (rnd.nextBoolean()) 1 else -1; out += Event.WARN }
    }
    private fun touch(i: Item, out: ArrayList<Event>) {
        i.up = 0f; i.age = 0f
        // Un gomitolo non resta in cima agli altri: scivola nel posto libero più vicino.
        if (i.kind == Kind.BALL) { val block = items.filter { it !== i && it.landed && abs(it.u - i.u) < it.kind.half + i.kind.half }; if (block.isNotEmpty()) { val spots = block.flatMap { b -> listOf(b.u - b.kind.half - i.kind.half - .01f, b.u + b.kind.half + i.kind.half + .01f) }.filter { s -> abs(s) < plan.size && items.none { it !== i && it.landed && abs(it.u - s) < it.kind.half + i.kind.half } }; spots.minByOrNull { abs(it - i.u) }?.let { i.u = it } } }
        i.dir = if (angle > 0) -1 else 1; spin += i.mass * (i.u - pivot) * .5f / (1f + items.size * .25f); out += if (i.mass > 2.5f) Event.HEAVY else Event.LAND
    }
    private fun live(i: Item, h: Float, out: ArrayList<Event>) {
        when (i.kind) {
            Kind.ICE -> { i.mass -= Kind.ICE.mass / MELT * h; if (i.mass < .08f) { items.remove(i); out += Event.MELTED } }
            Kind.EGG -> if (!i.hatched && i.age > HATCH) { i.hatched = true; i.mass = 2.4f; spin += (i.u - pivot) * .9f; out += Event.HATCH }
            Kind.BALL -> {
                val sticky = items.any { it.kind == Kind.HONEY && it.landed && abs(it.u - i.u) < .34f }; i.v += (sin(angle) * 2.4f - i.v * if (sticky) 7f else .55f) * h; val was = i.u; i.u += i.v * h; i.turn += Math.toDegrees((i.u - was) / .1).toFloat()
                for (o in items) if (o !== i && o.landed && o.base < .05f && abs(o.u - i.u) < o.kind.half * o.scale + i.kind.half) { val s = if (i.u > o.u) 1 else -1; i.u = o.u + s * (o.kind.half * o.scale + i.kind.half); if (i.v * s < 0) { if (abs(i.v) > .25f) out += Event.BUMP; if (o.kind == Kind.BALL) { val q = i.v; i.v = o.v * .8f; o.v = q * .8f } else i.v *= -.3f } }
                val edge = plan.size - if (plan.ends) i.kind.half else 0f; if (abs(i.u) > edge) if (plan.ends) { i.u = edge * if (i.u > 0) 1 else -1; if (abs(i.v) > .2f) out += Event.BUMP; i.v *= -.35f } else { items.remove(i); fallen++; out += Event.FELL }
            }
            // Cammina in salita, piano; davanti a un ostacolo aspetta.
            Kind.SNAIL -> if (i.base < .05f) { if (abs(angle) > .03f) i.dir = if (angle > 0) -1 else 1; val to = i.u + i.dir * .055f * h; if (abs(to) < plan.size - i.kind.half && items.none { it !== i && it.landed && it.base < .05f && abs(it.u - to) < it.kind.half + i.kind.half && (it.u - i.u) * i.dir > 0 }) i.u = to }
            else -> {}
        }
    }
    /** Chi sta sopra a qualcosa si appoggia lì; se quello sotto si scioglie, scende. */
    private fun stack() { for ((n, i) in items.withIndex()) { var b = 0f; for (k in 0 until n) { val o = items[k]; if (o.landed && o.kind != Kind.BALLOON && i.kind != Kind.BALL && abs(o.u - i.u) < (o.kind.half * o.scale + i.kind.half) * .82f) b = maxOf(b, o.base + o.kind.tall * o.scale) }; i.base = if (!i.landed || i.age < .02f || b > i.base) b else b + (i.base - b) * .86f } }

    /** Tre stelline a chi resta quasi in piano, due a chi non rischia troppo. */
    val stars get() = when { state != State.WON -> 0; peak <= .45f && fallen == 0 -> 3; peak <= .7f -> 2; else -> 1 }

    companion object {
        const val COUNT = 24; const val WORLD = 6; const val HOLD = 3f; const val MELT = 11f; const val HATCH = 3.5f; private const val PULL = 2.6f
        val PLANS = listOf(
            Plan("BB", 3.6f), Plan("BMBB", 3.1f), Plan("BSBM", 2.8f), Plan("MBBM", 2.8f, pre = listOf('B' to -.6f)), Plan("SBSBB", 2.8f), Plan("BMSMBB", 2.7f, pre = listOf('M' to .3f)),
            Plan("BIBB", 1.9f), Plan("BPMB", 2.2f), Plan("IBPBI", 2.2f, .12f), Plan("MPBIB", 2.2f, -.15f), Plan("IISBPB", 2.4f, pre = listOf('M' to -.3f)), Plan("PMIBSPB", 2.3f, .13f),
            Plan("BBMB", 2.3f, wind = .5f), Plan("HSBSB", 2.1f), Plan("EMBEB", 2.2f, wind = .5f), Plan("HSEBIB", 2.4f, wind = .6f), Plan("EPBEMB", 2.2f, -.12f, .5f), Plan("SHEIBPM", 2.4f, wind = .7f, pre = listOf('B' to .4f)),
            Plan("BSEIHBPMB", 2.6f, sway = .04f, ends = false), Plan("LBLBMSPEB", 2.5f, size = .9f, ends = false), Plan("SHSBEIMPB", 2.4f, sway = .05f, ends = false), Plan("MEELBPISBB", 2.5f, wind = .7f, size = .92f, ends = false), Plan("ISEPLMBHSEB", 2.7f, .08f, .6f, size = .92f, ends = false), Plan("BSEIPLMHSEBM", 3.1f, wind = .55f, sway = .03f, size = .92f, ends = false))
    }
}

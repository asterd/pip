package app.pip

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Regole di "Sole e nanna": un pianetino mezzo al sole e mezzo al buio, da girare col dito.
 * I girasoli vogliono luce, i dormiglioni buio, gli indecisi prima l'una e poi l'altro. Pip ci cammina sopra e raccoglie le stelle.
 *
 * Tutto è in raggi del pianeta. Nella vista x va a destra, y in alto e z verso chi guarda; il sole e Pip lì stanno fermi.
 */
class Globe(private val rnd: Random = Random.Default) {
    enum class Kind { SUN, MOON, FLIP }
    enum class Event { HAPPY, TURN, SAD, STAR, OUCH, HARMONY, ECLIPSE, DAY, OVER }
    /** Un punto sulla superficie, fermo rispetto al suolo; [v] è dove si trova ora nella vista. */
    open class Spot(val at: FloatArray) { val v = FloatArray(3); var age = 0f }
    class Critter(val kind: Kind, at: FloatArray) : Spot(at) {
        var mood = .55f; var night = kind == Kind.MOON; var right = false
        /** Da quanto è contento, o triste: poi lascia il posto. */
        var gone = -1f; var glad = false
    }

    val turn = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    val critters = ArrayList<Critter>(); val stars = ArrayList<Spot>(); val thorns = ArrayList<Spot>()
    /** Chi è stato accontentato lascia una casetta. */
    val homes = ArrayList<Spot>()
    var score = 0; private set
    var lives = 3; private set
    var level = 1; private set
    var fed = 0; private set
    val goal get() = 3 + 2 * level
    var safe = 0f; private set
    /** Secondi di eclissi rimasti: è buio dappertutto. */
    var eclipse = 0f; private set
    /** Giornata finita: si aspetta [next]. */
    var rest = false; private set
    private var calm = 0f; private var spawn = .2f; private var shine = 5f; private var bramble = 3f; private var dark = 24f; private var spins = floatArrayOf(0f, 0f); private var held = false
    val over get() = lives <= 0
    /** Con tutti al posto giusto i punti crescono, fino a x4. */
    val harmony get() = 1 + minOf((calm / 2.2f).toInt(), 3)
    var last: Spot? = null; private set

    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    fun view(p: FloatArray, out: FloatArray) { for (i in 0..2) out[i] = turn[i * 3] * p[0] + turn[i * 3 + 1] * p[1] + turn[i * 3 + 2] * p[2] }

    /** Ruota il mondo attorno a un asse della vista. */
    fun spin(x: Float, y: Float, z: Float, a: Float) {
        val n = sqrt(x * x + y * y + z * z); if (n < 1e-6f || a == 0f) return
        val u = x / n; val v = y / n; val w = z / n; val c = cos(a); val s = sin(a); val k = 1 - c
        val r = floatArrayOf(c + u * u * k, u * v * k - w * s, u * w * k + v * s, v * u * k + w * s, c + v * v * k, v * w * k - u * s, w * u * k - v * s, w * v * k + u * s, c + w * w * k)
        val o = turn.copyOf(); for (i in 0..2) for (j in 0..2) turn[i * 3 + j] = r[i * 3] * o[j] + r[i * 3 + 1] * o[3 + j] + r[i * 3 + 2] * o[6 + j]
        tidy()
    }
    /** Gli arrotondamenti si accumulano: le righe tornano perpendicolari e lunghe uno. */
    private fun tidy() {
        val m = turn; var n = sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]); for (i in 0..2) m[i] /= n
        val d = m[0] * m[3] + m[1] * m[4] + m[2] * m[5]; for (i in 0..2) m[3 + i] -= d * m[i]
        n = sqrt(m[3] * m[3] + m[4] * m[4] + m[5] * m[5]); for (i in 3..5) m[i] /= n
        m[6] = m[1] * m[5] - m[2] * m[4]; m[7] = m[2] * m[3] - m[0] * m[5]; m[8] = m[0] * m[4] - m[1] * m[3]
    }

    /** Il dito trascina il suolo di [dx], [dy] raggi in [dt] secondi; lasciandolo il pianeta continua per inerzia. */
    fun drag(dx: Float, dy: Float, dt: Float) {
        spin(0f, 1f, 0f, dx); spin(1f, 0f, 0f, dy); held = true
        val k = .4f; val t = maxOf(dt, .004f); spins[0] += ((dx / t).coerceIn(-7f, 7f) - spins[0]) * k; spins[1] += ((dy / t).coerceIn(-7f, 7f) - spins[1]) * k
    }
    fun release() { held = false }
    val speed get() = sqrt(spins[0] * spins[0] + spins[1] * spins[1])
    val sideways get() = spins[0]

    /** Un posto libero, non sotto i piedi di Pip; all'inizio sempre in vista. */
    private fun place(gap: Float): FloatArray? {
        val v = FloatArray(3)
        repeat(60) {
            val z = rnd.nextFloat() * 2 - 1; val a = rnd.nextFloat() * 2 * PI.toFloat(); val r = sqrt(1 - z * z); val p = floatArrayOf(r * cos(a), r * sin(a), z); view(p, v)
            if (dot(v, PIP) < .86f && (level > 2 || v[2] > .1f) && (critters + stars + thorns).all { dot(it.at, p) < cos(gap) }) return p
        }
        return null
    }

    fun step(dt: Float): List<Event> {
        if (over || rest) return emptyList()
        val out = ArrayList<Event>(2)
        if (!held) { spin(0f, 1f, 0f, spins[0] * dt); spin(1f, 0f, 0f, spins[1] * dt) }
        val k = exp(-dt * if (held) 9f else 1.7f); spins[0] *= k; spins[1] *= k
        safe = maxOf(0f, safe - dt); eclipse = maxOf(0f, eclipse - dt)
        if (level >= 4) { dark -= dt; if (dark <= 0f) { dark = 26f; eclipse = 6f; out += Event.ECLIPSE } }

        // Arrivi
        spawn -= dt; shine -= dt; bramble -= dt
        val here = critters.count { it.gone < 0 }
        if (spawn <= 0f && here < minOf(1 + level, 9)) {
            place(.46f)?.let { p ->
                val suns = critters.count { !it.night }; val moons = critters.count { it.night }
                val kind = if (level >= 3 && rnd.nextFloat() < .22f) Kind.FLIP else if (suns > moons) Kind.MOON else if (moons > suns) Kind.SUN else if (fed + here == 0 || rnd.nextBoolean()) Kind.SUN else Kind.MOON
                critters += Critter(kind, p)
            }
            spawn = (2.4f - level * .15f).coerceAtLeast(.9f)
        }
        if (shine <= 0f && stars.size < 2) { place(.3f)?.let { stars += Spot(it) }; shine = 6f + rnd.nextFloat() * 3 }
        if (level >= 2 && bramble <= 0f && thorns.size < minOf(level - 1, 4)) { place(.4f)?.let { thorns += Spot(it) }; bramble = 4f }

        // Umore: sale in fretta al posto giusto, scende piano in quello sbagliato.
        var all = true; var n = 0; val fall = 1f / (27f - level * 2.2f).coerceAtLeast(5f)
        for (c in critters) {
            view(c.at, c.v); c.age += dt
            if (c.gone >= 0) { c.gone += dt; continue }
            n++; c.right = (dot(c.v, SUN) > 0f && eclipse <= 0f) != c.night; if (!c.right) all = false
            c.mood += if (c.right) dt / (2.6f + level * .06f) else if (c.age > 1.5f) -dt * fall else 0f
            if (c.mood >= 1f && c.kind == Kind.FLIP && !c.night) { c.night = true; c.mood = .5f; last = c; out += Event.TURN }
            else if (c.mood >= 1f) { c.gone = 0f; c.glad = true; fed++; score += 10 * harmony; last = c; homes += Spot(c.at); if (homes.size > 40) homes.removeAt(0); out += Event.HAPPY }
            else if (c.mood <= 0f) { c.gone = 0f; lives--; calm = 0f; last = c; out += if (over) Event.OVER else Event.SAD; if (over) return out }
        }
        critters.removeAll { it.gone > 1.1f }
        val was = harmony; calm = if (all && n >= 2) calm + dt else if (n < 2) calm else maxOf(0f, calm - dt * 2.5f); if (harmony > was) out += Event.HARMONY

        // Sotto i piedi di Pip
        for (s in stars) { view(s.at, s.v); s.age += dt }; for (t in thorns) { view(t.at, t.v); t.age += dt }
        stars.firstOrNull { dot(it.v, PIP) > .965f }?.let { s -> stars -= s; last = s; score += 15 * harmony; for (c in critters) if (c.gone < 0) c.mood = minOf(.98f, c.mood + .15f); out += Event.STAR }
        stars.removeAll { it.age > 16f }
        if (safe <= 0f) thorns.firstOrNull { it.age > 1f && dot(it.v, PIP) > .98f }?.let { t -> thorns -= t; bramble = 5f; last = t; lives--; safe = 2f; calm = 0f; out += if (over) Event.OVER else Event.OUCH; if (over) return out }

        if (fed >= goal) { rest = true; score += 50 * level; out += Event.DAY }
        return out
    }

    /** Nuovo giorno, nuovo pianeta. */
    fun next() {
        level++; fed = 0; rest = false; if (lives < 3) lives++
        critters.clear(); stars.clear(); thorns.clear(); homes.clear(); calm = 0f; spawn = .3f; shine = 4f; bramble = 2f; dark = 14f; eclipse = 0f; safe = 1.5f
    }

    companion object {
        private fun unit(x: Float, y: Float, z: Float): FloatArray { val n = sqrt(x * x + y * y + z * z); return floatArrayOf(x / n, y / n, z / n) }
        /** Direzione del sole: in alto a sinistra, un po' verso chi guarda. */
        val SUN = unit(-.86f, .42f, .22f)
        /** Dove sta Pip: quasi in cima. */
        val PIP = unit(0f, .9f, .436f)
    }
}

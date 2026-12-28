package app.pip

import kotlin.math.abs
import kotlin.random.Random

/**
 * Regole di "Fame di numeri": si uniscono batuffoli vicini, anche in diagonale, finché il totale è quello che Pip vuole mangiare.
 * Il totale si calcola nell'ordine del dito: per questo 2, 3 e x2 fa 10, ma 2, x2 e 3 fa 7.
 */
class Munch(private val rnd: Random = Random.Default, val mode: Mode = Mode.CLASSIC) {
    /** CLASSIC è a tempo, DAILY ha un numero fisso di piatti uguali per tutti, CALM non finisce mai. */
    enum class Mode { CLASSIC, DAILY, CALM }
    enum class Kind { NUM, LESS, TWICE, STAR }
    /** Richieste speciali: un numero esatto di batuffoli, oppure un piatto d'oro da servire in fretta. */
    enum class Wish { NONE, EXACT, GOLD }
    /** [fall] sono le caselle che gli restano da cadere: serve solo al disegno. */
    class Ball(val kind: Kind, val n: Int, var fall: Float = 0f) { val tone get() = when (kind) { Kind.NUM -> (n - 1) / 3; Kind.LESS -> 3; else -> 5 } }
    class Meal(val points: Int, val seconds: Float, val levelUp: Boolean, val prize: Kind?, val gold: Boolean, val mixed: Boolean)

    val grid = arrayOfNulls<Ball>(N * N)
    var target = 0; private set
    var level = 1; private set
    /** Bocconi nel livello: a [full] Pip è sazio e si passa al successivo. */
    var meals = 0; private set
    val full = if (mode == Mode.DAILY) 3 else 5
    var score = 0; private set
    var time = START; private set
    var combo = 1; private set
    var eaten = 0; private set
    var longest = 0; private set
    /** Una soluzione sicura dell'ordine in corso, usata come aiuto. */
    var hint = emptyList<Int>(); private set
    var since = 0f; private set
    var wish = Wish.NONE; private set
    /** Aiuti e mescolate rimasti; se ne guadagna uno a ogni livello, alternati. */
    var hints = 2; private set
    var mixes = 1; private set
    /** Chi ha chiesto aiuto vede la soluzione fino al prossimo piatto. */
    var helped = false; private set
    val over get() = when (mode) { Mode.CLASSIC -> time <= 0f; Mode.DAILY -> eaten >= DISHES; Mode.CALM -> false }
    /** Il piatto d'oro vale doppio solo per qualche secondo. */
    val golden get() = wish == Wish.GOLD && (mode == Mode.CALM || since < GOLD_TIME)
    val showHint get() = helped || since > when (mode) { Mode.CLASSIC -> 11f; Mode.DAILY -> 45f; Mode.CALM -> 25f }

    init { for (i in grid.indices) grid[i] = fresh(); order() }

    private fun fresh(): Ball {
        val k = rnd.nextFloat()
        return if (level >= 2 && k < .05f) Ball(Kind.TWICE, 2) else if (level >= 3 && k < .05f + minOf(level, 8) * .014f) Ball(Kind.LESS, rnd.nextInt(1, 5)) else Ball(Kind.NUM, rnd.nextInt(1, minOf(5 + level, 9) + 1))
    }

    fun near(a: Int, b: Int) = a != b && abs(a % N - b % N) <= 1 && abs(a / N - b / N) <= 1

    /** Totale di un percorso. La stella vale quanto manca in quel momento. */
    fun total(path: List<Int>): Int {
        var t = 0
        for (i in path) { val b = grid[i]!!; t = when (b.kind) { Kind.NUM -> t + b.n; Kind.LESS -> t - b.n; Kind.TWICE -> t * 2; Kind.STAR -> target } }
        return t
    }
    /** La somma torna, ma non è detto che il numero di batuffoli sia quello chiesto. */
    fun sums(path: List<Int>) = path.size >= 2 && path.toSet().size == path.size && path.zipWithNext().all { (a, b) -> near(a, b) } && total(path) == target
    fun valid(path: List<Int>) = sums(path) && (wish != Wish.EXACT || path.size == hint.size)

    /** Il nuovo ordine nasce da un percorso che esiste davvero: c'è sempre almeno una soluzione. */
    private fun order() {
        val before = target; val most = 12 + level * 5; val long = minOf(2 + level / 2, 4); helped = false
        val k = rnd.nextFloat(); val next = if (level >= 2 && k < .13f) Wish.GOLD else if (level >= 3 && k < .32f) Wish.EXACT else Wish.NONE
        repeat(400) { n ->
            val path = ArrayList<Int>().apply { add(rnd.nextInt(N * N)) }
            val size = if (n > 300) 2 else if (next == Wish.EXACT) rnd.nextInt(3, 5) else rnd.nextInt(2, long + 1)
            while (path.size < size) path += grid.indices.filter { near(path.last(), it) && it !in path }.randomOrNull(rnd) ?: break
            if (path.any { grid[it]!!.kind == Kind.STAR }) return@repeat
            val t = total(path)
            if (t in (if (n > 300) 2 else 4 + level.coerceAtMost(6))..most && t != before) { target = t; hint = path; since = 0f; wish = next; return }
        }
        // Griglia sfortunata: si cambia tutta. In pratica non succede.
        for (i in grid.indices) grid[i] = Ball(Kind.NUM, rnd.nextInt(1, 7), N.toFloat()); order()
    }

    /** [still] ferma l'orologio, per le prime mosse guidate. */
    fun step(dt: Float, still: Boolean = false) {
        for (b in grid) if (b!!.fall > 0) b.fall = maxOf(0f, b.fall - dt * (5f + b.fall * 3f))
        if (over) return
        if (mode == Mode.CLASSIC && !still) time = maxOf(0f, time - dt)
        since += dt
    }

    /** Mangia il percorso se la somma è giusta; altrimenti la serie si interrompe e non cambia altro. */
    fun eat(path: List<Int>): Meal? {
        if (over) return null
        if (!valid(path)) { combo = 1; return null }
        combo = if (eaten > 0 && since < (if (mode == Mode.CLASSIC) 6f else 10f)) minOf(combo + 1, 4) else 1
        val gold = golden; val special = if (gold || wish == Wish.EXACT) 2 else 1
        val mixed = path.any { grid[it]!!.kind == Kind.TWICE } && path.any { grid[it]!!.kind == Kind.LESS }
        val points = 10 * path.size * (path.size - 1) / 2 * combo * special; score += points; eaten++; longest = maxOf(longest, path.size)
        val seconds = (1.5f + path.size * 1.6f - level * .45f).coerceAtLeast(1f) + if (gold) 3f else 0f; time = minOf(MAX, time + seconds)
        // I percorsi lunghi lasciano un premio dove finisce il dito.
        val prize = if (path.size >= 5) Kind.STAR else if (path.size == 4) Kind.TWICE else null
        for (i in path) grid[i] = null
        if (prize != null) grid[path.last()] = Ball(prize, 2)
        meals++; val up = meals >= full
        if (up) { meals = 0; level++; time = minOf(MAX, time + 6f); if (level % 2 == 0) hints = minOf(hints + 1, 3) else mixes = minOf(mixes + 1, 3) }
        for (x in 0 until N) {
            var to = N - 1
            for (y in N - 1 downTo 0) grid[y * N + x]?.let { b -> if (to != y) { grid[y * N + x] = null; grid[to * N + x] = b; b.fall += to - y }; to-- }
            val holes = to + 1; for (y in to downTo 0) grid[y * N + x] = fresh().also { it.fall = holes + .4f }
        }
        order(); return Meal(points, seconds, up, prize, gold, mixed)
    }

    /** Cambia piatto: costa secondi o punti, secondo la modalità. */
    fun skip() {
        if (over) return
        when (mode) { Mode.CLASSIC -> time = maxOf(.1f, time - 4f); Mode.DAILY -> score = maxOf(0, score - 30); Mode.CALM -> {} }
        combo = 1; order()
    }

    fun help(): Boolean { if (over || hints == 0 || helped) return false; hints--; helped = true; return true }

    /** Rimescola gli stessi batuffoli e propone un piatto nuovo. */
    fun mix(): Boolean {
        if (over || mixes == 0) return false
        mixes--; val all = grid.map { it!! }.shuffled(rnd); for (i in grid.indices) grid[i] = all[i].also { it.fall = .5f + (N - i / N) * .3f }
        order(); return true
    }

    /** Partita da riprendere: una riga di numeri. */
    fun save() = (listOf(level, meals, score, eaten, longest, hints, mixes, target, wish.ordinal, hint.size) + hint + grid.flatMap { listOf(it!!.kind.ordinal, it.n) }).joinToString(",")

    companion object {
        const val N = 5; const val START = 60f; const val MAX = 75f; const val DISHES = 15; const val GOLD_TIME = 9f

        /** Torna null se il testo non è una partita valida. */
        fun load(s: String?): Munch? {
            val v = s?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
            if (v.size < 10 || v[9] !in 2..25 || v.size != 10 + v[9] + 2 * N * N) return null
            val m = Munch(mode = Mode.CALM); val cells = v.drop(10 + v[9])
            if (cells.filterIndexed { i, _ -> i % 2 == 0 }.any { it !in Kind.entries.indices } || v[8] !in Wish.entries.indices || v[0] < 1) return null
            m.level = v[0]; m.meals = v[1]; m.score = v[2]; m.eaten = v[3]; m.longest = v[4]; m.hints = v[5]; m.mixes = v[6]; m.target = v[7]; m.wish = Wish.entries[v[8]]; m.hint = v.subList(10, 10 + v[9])
            for (i in m.grid.indices) m.grid[i] = Ball(Kind.entries[cells[i * 2]], cells[i * 2 + 1])
            return m.takeIf { it.hint.all { h -> h in it.grid.indices } && it.valid(it.hint) }
        }
    }
}

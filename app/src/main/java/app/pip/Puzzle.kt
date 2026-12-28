package app.pip

import kotlin.random.Random

/**
 * Rompicapo di "Fame di numeri": griglia piccola, tutti i piatti in vista, niente tempo. Vanno serviti tutti usando ogni batuffolo una volta sola.
 * I piatti nascono dividendo la griglia in percorsi, quindi una soluzione c'è sempre; i semi sono scelti perché le soluzioni siano poche.
 */
class Puzzle(val number: Int, seed: Int = SEEDS[(number - 1).coerceIn(SEEDS.indices)]) {
    val wide: Int; val tall: Int
    val cells: Array<Munch.Ball>
    /** I piatti chiesti, dal più piccolo, e quali sono già stati serviti. */
    val orders: List<Int>
    val served: BooleanArray
    var left: Int; private set
    var undos = 0; private set
    var hints = 0; private set
    private val past = ArrayList<Pair<Int, List<Int>>>()
    private val routes: List<Route>

    /** Percorso che vale un piatto: caselle come bit e ordine del dito. */
    private class Route(val mask: Int, val sum: Int, val path: IntArray)

    init {
        val step = (number - 1) / GROUP; wide = if (step == 0) 3 else 4; tall = intArrayOf(3, 3, 4, 5)[step.coerceIn(0, 3)]; val r = Random(seed); val n = wide * tall
        cells = Array(n) { val k = r.nextFloat(); if (step >= 2 && k < .1f) Munch.Ball(Munch.Kind.LESS, r.nextInt(1, 5)) else if (step >= 3 && k < .18f) Munch.Ball(Munch.Kind.TWICE, 2) else Munch.Ball(Munch.Kind.NUM, r.nextInt(1, 10)) }
        var cut: List<List<Int>>? = null; while (cut == null) cut = split(r, n)
        orders = cut.map { total(it) }.sorted(); served = BooleanArray(orders.size); left = (1 shl n) - 1; routes = trace()
    }

    fun near(a: Int, b: Int) = a != b && kotlin.math.abs(a % wide - b % wide) <= 1 && kotlin.math.abs(a / wide - b / wide) <= 1
    fun has(i: Int) = left shr i and 1 == 1
    fun total(path: List<Int>): Int { var t = 0; for (i in path) { val b = cells[i]; t = when (b.kind) { Munch.Kind.LESS -> t - b.n; Munch.Kind.TWICE -> t * 2; else -> t + b.n } }; return t }

    /** Divide la griglia in percorsi da due a [LONG] caselle; null se il caso non aiuta. */
    private fun split(r: Random, n: Int): List<List<Int>>? {
        val free = (0 until n).toMutableSet(); val out = ArrayList<List<Int>>()
        while (free.isNotEmpty()) {
            // Si parte dalla casella con meno vicini liberi, così non restano isole.
            val path = arrayListOf(free.minByOrNull { a -> free.count { near(a, it) } * 10 + r.nextInt(10) }!!); val size = r.nextInt(2, LONG + 1)
            while (path.size < size) path += free.filter { near(path.last(), it) && it !in path }.randomOrNull(r) ?: break
            if (path.size < 2 || total(path) < 2) return null
            free -= path.toSet(); out += path
        }
        return out
    }

    private fun trace(): List<Route> {
        val out = HashMap<Long, Route>(); val want = orders.toSet(); val path = IntArray(LONG)
        fun go(size: Int, mask: Int, sum: Int) {
            if (size >= 2 && sum in want) out.getOrPut(mask.toLong() shl 12 or sum.toLong()) { Route(mask, sum, path.copyOf(size)) }
            if (size == LONG) return
            for (i in cells.indices) if (mask shr i and 1 == 0 && (size == 0 || near(path[size - 1], i))) { path[size] = i; val b = cells[i]; go(size + 1, mask or (1 shl i), when (b.kind) { Munch.Kind.LESS -> sum - b.n; Munch.Kind.TWICE -> sum * 2; else -> sum + b.n }) }
        }
        go(0, 0, 0); return out.values.toList()
    }

    /** Quante soluzioni restano da qui, contando fino a [most]; [first] riceve la prima mossa di una di esse. */
    fun ways(most: Int, first: ((IntArray) -> Unit)? = null): Int {
        val need = orders.filterIndexed { i, _ -> !served[i] }.groupingBy { it }.eachCount().toMutableMap(); val by = Array(cells.size) { i -> routes.filter { it.mask shr i and 1 == 1 && it.mask and left == it.mask } }; var found = 0; var steps = 0
        fun go(rest: Int, top: Route?) {
            if (found >= most || steps++ > 400_000) return
            if (rest == 0) { if (need.values.all { it == 0 }) { if (found++ == 0) top?.let { first?.invoke(it.path) } }; return }
            // La casella coperta da meno percorsi è quella che decide.
            var pick = -1; var few = Int.MAX_VALUE; for (i in cells.indices) if (rest shr i and 1 == 1) { val n = by[i].count { it.mask and rest == it.mask && (need[it.sum] ?: 0) > 0 }; if (n < few) { few = n; pick = i } }
            if (few == 0) return
            for (q in by[pick]) if (q.mask and rest == q.mask && (need[q.sum] ?: 0) > 0) { need[q.sum] = need[q.sum]!! - 1; go(rest and q.mask.inv(), top ?: q); need[q.sum] = need[q.sum]!! + 1 }
        }
        go(left, null); return found
    }

    val done get() = left == 0
    val stuck get() = !done && ways(1) == 0
    val canUndo get() = past.isNotEmpty()
    /** Indice del piatto servito da un percorso, o -1. */
    fun match(path: List<Int>): Int = if (path.size !in 2..LONG || path.toSet().size != path.size || path.any { !has(it) } || path.zipWithNext().any { (a, b) -> !near(a, b) }) -1 else { val t = total(path); orders.indices.firstOrNull { !served[it] && orders[it] == t } ?: -1 }
    fun eat(path: List<Int>): Int { val k = match(path); if (k >= 0) { served[k] = true; for (i in path) left = left and (1 shl i).inv(); past += k to path.toList() }; return k }
    fun undo(): Boolean { val (k, path) = past.removeLastOrNull() ?: return false; served[k] = false; for (i in path) left = left or (1 shl i); undos++; return true }
    /** Il primo piatto di una soluzione possibile da qui; vuoto se bisogna tornare indietro. */
    fun hint(): List<Int> { var out = emptyList<Int>(); ways(1) { out = it.toList() }; if (out.isNotEmpty()) hints++; return out }
    /** Tre stelline a chi non torna indietro e non chiede aiuto, due con un ripensamento o due. */
    val stars get() = when (undos + hints * 2) { 0 -> 3; 1, 2 -> 2; else -> 1 }

    companion object {
        const val GROUP = 12; const val COUNT = 48; const val LONG = 5
        val SEEDS = intArrayOf(1043, 2023, 3020, 4019, 5037, 6034, 7034, 8012, 9035, 10043, 11033, 12009, 13016, 14042, 15056, 16029, 17009, 18015, 19029, 20023, 21019, 22010, 23025, 24033, 25035, 26027, 27002, 28010, 29015, 30000, 31003, 32024, 33016, 34005, 35009, 36021, 37023, 38009, 39020, 40040, 41033, 42012, 43057, 44044, 45021, 46008, 47056, 48047)
    }
}

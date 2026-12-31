package app.pip

import android.content.Context

/** Missioni di un gioco: tre alla volta, da completare in una partita sola. Finite tutte e tre si sale di grado e si sblocca un potenziamento. */
enum class Quests(val key: String, private val texts: IntArray, private val table: Array<IntArray>) {
    CATCH("best", intArrayOf(R.string.qc_deliver, R.string.qc_tower, R.string.qc_day, R.string.qc_score, R.string.qc_close, R.string.qc_star, R.string.qc_clean), arrayOf(
        intArrayOf(0, 20, 1, 5, 2, 2), intArrayOf(3, 150, 5, 2, 4, 3), intArrayOf(1, 8, 2, 3, 0, 40), intArrayOf(6, 1, 3, 400, 4, 6), intArrayOf(0, 70, 5, 6, 2, 4),
        intArrayOf(1, 10, 3, 900, 6, 2), intArrayOf(2, 6, 4, 12, 5, 10), intArrayOf(0, 140, 3, 1800, 6, 3), intArrayOf(1, 12, 2, 8, 4, 20), intArrayOf(3, 4000, 0, 220, 6, 4))),
    PUFF("bestPuff", intArrayOf(R.string.qp_wave, R.string.qp_calm, R.string.qp_score, R.string.qp_graze, R.string.qp_boss, R.string.qp_streak, R.string.qp_hug), arrayOf(
        intArrayOf(0, 3, 1, 15, 3, 3), intArrayOf(2, 400, 6, 1, 5, 12), intArrayOf(4, 1, 1, 40, 3, 8), intArrayOf(0, 7, 2, 1500, 6, 3), intArrayOf(5, 30, 3, 15, 1, 80),
        intArrayOf(4, 2, 2, 4000, 0, 10), intArrayOf(5, 50, 6, 6, 3, 30), intArrayOf(0, 14, 1, 150, 2, 8000), intArrayOf(4, 3, 5, 80, 3, 45), intArrayOf(0, 20, 2, 16000, 4, 4))),
    DREAM("bestDream", intArrayOf(R.string.qd_floor, R.string.qd_calm, R.string.qd_friend, R.string.qd_boss, R.string.qd_hug, R.string.qd_level, R.string.qd_buttons), arrayOf(
        intArrayOf(0, 3, 1, 12, 4, 1), intArrayOf(5, 5, 2, 1, 6, 15), intArrayOf(3, 1, 1, 40, 4, 3), intArrayOf(0, 8, 5, 9, 2, 2), intArrayOf(3, 2, 6, 40, 1, 90), intArrayOf(0, 13, 4, 8, 2, 4), intArrayOf(3, 4, 5, 16, 6, 90)));

    val last get() = table.size
    /** Coppie misura e traguardo; oltre l'ultimo grado i traguardi continuano a crescere. */
    fun at(rank: Int): List<IntArray> = table[(rank - 1).coerceIn(table.indices)].let { t -> List(3) { i -> intArrayOf(t[i * 2], t[i * 2 + 1] * (2 + maxOf(0, rank - last)) / 2) } }
    fun text(c: Context, q: IntArray) = c.tr(texts[q[0]], q[1])
}

class QuestLog(private val c: Context, val of: Quests) {
    private val prefs = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
    val rank get() = maxOf(1, prefs.getInt(of.key + "Rank", 1))
    private val mask get() = prefs.getInt(of.key + "Quests", 0)
    /** Quelle raggiunte in questa partita, da festeggiare a fine corsa. */
    fun done(i: Int) = mask shr i and 1 == 1
    val list get() = of.at(rank)
    /** Aggiorna una misura; restituisce il testo della missione appena compiuta. */
    fun reach(metric: Int, value: Int): String? {
        var said: String? = null
        list.forEachIndexed { i, q -> if (q[0] == metric && value >= q[1] && !done(i)) { prefs.edit().putInt(of.key + "Quests", mask or (1 shl i)).apply(); said = of.text(c, q) } }
        return said
    }
    /** A fine partita: se sono tutte compiute si sale di grado. */
    fun close(): Boolean { if (mask != 7) return false; prefs.edit().putInt(of.key + "Rank", rank + 1).putInt(of.key + "Quests", 0).apply(); return true }
}

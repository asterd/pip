package app.pip

import android.content.Context
import java.time.LocalDate

/** Accessori delle feste: si indossano sopra qualunque aspetto. */
enum class Outfit(val title: Int, val level: Int = 1) {
    SANTA(R.string.out_santa), PARTY(R.string.out_party), HEARTS(R.string.out_hearts), BUNNY(R.string.out_bunny), SHADES(R.string.out_shades), WITCH(R.string.out_witch),
    // Questi arrivano con l'amicizia.
    FLOWER(R.string.out_flower, 2), BOW(R.string.out_bow, 3), SPROUT(R.string.out_sprout, 4), PHONES(R.string.out_phones, 6), CHEF(R.string.out_chef, 8), CROWN(R.string.out_crown, 10);

    companion object {
        const val AUTO = "AUTO"; const val NONE = "NONE"
        private fun prefs(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
        fun choice(c: Context) = prefs(c).getString("outfit", AUTO)!!
        fun choose(c: Context, v: String) = prefs(c).edit().putString("outfit", v).apply()

        fun current(c: Context, day: LocalDate = LocalDate.now()): Outfit? = when (val v = choice(c)) {
            AUTO -> of(day); NONE -> null; else -> entries.firstOrNull { it.name == v }
        }

        /** Il vestito giusto per il giorno. */
        fun of(d: LocalDate): Outfit? {
            val md = d.monthValue * 100 + d.dayOfMonth
            return when {
                md == 1231 || md == 101 -> PARTY
                md >= 1208 || md <= 106 -> SANTA
                md in 212..214 -> HEARTS
                md in 812..817 -> SHADES
                md in 1025..1031 -> WITCH
                d in easter(d.year).minusDays(6)..easter(d.year).plusDays(1) -> BUNNY
                else -> null
            }
        }

        fun hello(d: LocalDate): Int? = when (d.monthValue * 100 + d.dayOfMonth) {
            1224 -> R.string.day_eve; 1225 -> R.string.day_xmas; 1231 -> R.string.day_last; 101 -> R.string.day_new
            214 -> R.string.day_love; 815 -> R.string.day_aug; 1031 -> R.string.day_witch
            else -> if (d == easter(d.year)) R.string.day_easter else null
        }

        /** Algoritmo gregoriano anonimo. */
        fun easter(y: Int): LocalDate {
            val a = y % 19; val b = y / 100; val c = y % 100
            val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
            val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
            val m = (a + 11 * h + 22 * l) / 451; val n = h + l - 7 * m + 114
            return LocalDate.of(y, n / 31, n % 31 + 1)
        }
    }
}

/**
 * Vita propria del mini Pip: movimenti e pensierini rari.
 * Nessuna sveglia: i controlli girano solo a schermo acceso e si fermano con batteria bassa o risparmio energetico.
 */
object Life {
    fun loves(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE).getBoolean("love", true)
    fun setLoves(c: Context, on: Boolean) = c.getSharedPreferences("pip", Context.MODE_PRIVATE).edit().putBoolean("love", on).apply()

    /** Prossimo mini-movimento: ogni 2-5 minuti di schermo acceso. Il primo arriva presto, perché il telefono spesso si guarda solo per poco. */
    fun pause(woken: Boolean = false) = if (woken) kotlin.random.Random.nextLong(8_000L, 30_000L) else kotlin.random.Random.nextLong(120_000L, 300_000L)

    /** È il momento di un pensierino? Al massimo uno ogni 20-52 ore, solo di giorno. */
    fun due(c: Context, now: Long, hour: Int): Boolean {
        if (!loves(c) || hour !in 9..20) return false
        val p = c.getSharedPreferences("pip", Context.MODE_PRIVATE); val next = p.getLong("nextLove", 0)
        if (next == 0L) { p.edit().putLong("nextLove", now + hours(3, 24)).apply(); return false }
        return now >= next
    }

    fun thought(c: Context, now: Long, day: LocalDate = LocalDate.now()): String {
        val p = c.getSharedPreferences("pip", Context.MODE_PRIVATE); val thoughts = c.resources.getStringArray(R.array.thoughts)
        val i = (p.getInt("thought", kotlin.random.Random.nextInt(thoughts.size)) + 5) % thoughts.size
        p.edit().putInt("thought", i).putLong("nextLove", now + hours(20, 52) * p.getInt("loveWait", 1)).apply()
        return Outfit.hello(day)?.let { c.tr(R.string.feast_love, c.tr(it)) } ?: thoughts[i]
    }
    /** Un messaggio chiuso subito non era gradito: il prossimo aspetta il doppio, fino a una decina di giorni. Se resta a schermo, si torna piano al solito ritmo. */
    fun received(c: Context, shut: Boolean) { val p = c.getSharedPreferences("pip", Context.MODE_PRIVATE); val w = p.getInt("loveWait", 1); val n = if (shut) minOf(8, w * 2) else maxOf(1, w - 1); if (n != w) p.edit().putInt("loveWait", n).putLong("nextLove", System.currentTimeMillis() + hours(20, 52) * n).apply() }
    private fun hours(a: Int, b: Int) = kotlin.random.Random.nextLong(a * 3_600_000L, b * 3_600_000L)
}

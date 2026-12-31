package app.pip

import android.app.AlarmManager
import android.content.Context
import android.os.BatteryManager
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min

/** Un suggerimento: [key] distingue i casi dello stesso tipo, [yes] è il testo del pulsante, [n] serve all'azione. */
class Tip(val kind: Hints.Kind, val key: String, val text: String, val yes: String, val n: Long = 0)

/**
 * Suggerimenti da quello che Pip sa già: memoria, timer, rinvii, spesa, sveglia e batteria.
 * Uno per volta. Chi ne rifiuta un tipo due volte non lo vede più.
 */
object Hints {
    enum class Kind(val icon: Int) { CHARGE(R.drawable.ic_bell), STUCK(R.drawable.ic_bell), TIMER(R.drawable.ic_timer), PACE(R.drawable.ic_check), SHOP(R.drawable.ic_cart) }
    private const val DAY = 86_400_000L
    private fun prefs(c: Context) = c.getSharedPreferences("hints", Context.MODE_PRIVATE)
    fun on(c: Context) = !prefs(c).getBoolean("off", false)
    /** Riaccendendoli si riparte da capo: anche i tipi rifiutati tornano. */
    fun setOn(c: Context, on: Boolean) = prefs(c).edit().clear().putBoolean("off", !on).apply()

    fun best(c: Context, at: LocalDateTime = LocalDateTime.now()): Tip? {
        if (!on(c)) return null; val p = prefs(c); val now = ms(at)
        return Kind.entries.asSequence().filter { p.getInt("no$it", 0) < 2 && p.getLong("rest$it", 0) <= now }
            .mapNotNull { find(c, it, at) }.firstOrNull { p.getLong("rest" + it.key, 0) <= now }
    }

    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun local(t: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(t), ZoneId.systemDefault())

    private fun find(c: Context, k: Kind, at: LocalDateTime): Tip? = when (k) {
        Kind.CHARGE -> {
            val b = c.getSystemService(BatteryManager::class.java); val level = b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            charge(c, at, level, b.isCharging, c.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime)
        }
        Kind.STUCK -> Reminders.all(c).filter { !it.timer && it.late >= 3 && (it.fired || local(it.at).toLocalDate() <= at.toLocalDate()) }.maxByOrNull { it.late }
            ?.let { Tip(k, "$k${it.id}", c.tr(R.string.tip_stuck, it.text, it.late), c.tr(R.string.tip_stuck_yes, Brain.clock(9, 0)), it.id.toLong()) }
        Kind.TIMER -> if (Reminders.all(c).any { it.timer }) null else timer(Habits.timerLog(c), at)?.let { Tip(k, "$k$it", c.resources.getQuantityString(R.plurals.tip_timer, it, it), c.tr(R.string.tip_timer_yes), it.toLong()) }
        Kind.PACE -> Recall.known.filter { it.place.isEmpty() }.mapNotNull { f ->
            val pace = Recall.pace(f)?.takeIf { it >= 5 } ?: return@mapNotNull null; val gone = (at.toLocalDate().toEpochDay() - local(f.times[0]).toLocalDate().toEpochDay()).toInt()
            if (gone > pace && gone <= pace * 3) Triple(f, gone, pace) else null
        }.maxByOrNull { it.second.toFloat() / it.third }?.let { (f, gone, pace) -> Tip(k, "$k${f.id}", c.tr(R.string.tip_pace, f.text, gone, pace), c.tr(if (at.dayOfWeek == DayOfWeek.SATURDAY) R.string.tip_pace_tomorrow else R.string.tip_pace_saturday), f.id) }
        Kind.SHOP -> if (at.dayOfWeek != DayOfWeek.SATURDAY || at.hour !in 8..12) null else Shop.left(c).takeIf { it >= 3 }?.let { Tip(k, "$k", c.tr(R.string.tip_shop, it), c.tr(R.string.tip_shop_yes)) }
    }

    /** Di sera, con poca batteria e una sveglia la mattina dopo. */
    fun charge(c: Context, at: LocalDateTime, level: Int, charging: Boolean, alarm: Long?): Tip? {
        if (charging || level !in 1..30 || at.hour in 3..20 || alarm == null) return null
        val wake = local(alarm); if (wake.hour !in 4..11 || alarm - ms(at) !in 0..14 * 3_600_000L) return null
        return Tip(Kind.CHARGE, "${Kind.CHARGE}", c.tr(R.string.tip_charge, level, Brain.clock(wake.hour, wake.minute)), c.tr(R.string.tip_charge_yes))
    }

    /** La durata usata a quest'ora, un'ora prima o dopo, in almeno quattro giorni degli ultimi quattordici. Mai se è già servita da poco. */
    fun timer(log: List<Pair<Int, Long>>, at: LocalDateTime): Int? {
        val now = ms(at); val m = at.hour * 60 + at.minute
        val near = log.filter { now - it.second in 0..14 * DAY }.groupBy({ it.first }, { local(it.second) }).filterValues { l -> l.none { now - ms(it) < 3 * 3_600_000L } }
            .mapValues { (_, l) -> l.filter { t -> val d = abs(t.hour * 60 + t.minute - m); min(d, 1440 - d) <= 60 }.map { it.toLocalDate() }.toSet().size }
        return near.filterValues { it >= 4 }.maxByOrNull { it.value }?.key
    }

    /** Il giorno proposto per rifare una cosa: sabato mattina, o domani se è già sabato. */
    fun day(at: LocalDateTime): LocalDateTime = generateSequence(at.toLocalDate().plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek == DayOfWeek.SATURDAY || at.dayOfWeek == DayOfWeek.SATURDAY }.atTime(10, 0)

    fun accept(c: Context, t: Tip, now: Long = System.currentTimeMillis()) = prefs(c).edit().remove("no${t.kind}").putLong("rest" + t.key, now + if (t.kind == Kind.PACE) 7 * DAY else DAY / 2).apply()
    /** Un no vale tre giorni; al secondo, quel tipo non torna più. Dice se è stato l'ultimo. */
    fun refuse(c: Context, t: Tip, now: Long = System.currentTimeMillis()): Boolean {
        val n = prefs(c).getInt("no${t.kind}", 0) + 1; prefs(c).edit().putInt("no${t.kind}", n).putLong("rest${t.kind}", now + 3 * DAY).apply(); return n >= 2
    }
    /** Visto e ignorato per tre giorni: riposa una settimana. */
    fun seen(c: Context, t: Tip, day: LocalDate = LocalDate.now()) {
        val p = prefs(c); val e = p.edit(); val d = day.toEpochDay(); if (p.getLong("day" + t.key, 0) == d) return
        val n = p.getInt("seen" + t.key, 0) + 1; e.putLong("day" + t.key, d)
        if (n > 3) e.putInt("seen" + t.key, 0).putLong("rest" + t.key, ms(day.plusDays(7).atStartOfDay())) else e.putInt("seen" + t.key, n); e.apply()
    }
    /** Fuori dal pannello: al massimo uno al giorno, e solo se oggi non è già stato visto. */
    fun outside(c: Context, at: LocalDateTime = LocalDateTime.now()): Tip? {
        val d = at.toLocalDate().toEpochDay(); val p = prefs(c); if (at.hour < 8 || p.getLong("out", 0) == d) return null
        return best(c, at)?.takeIf { p.getLong("day" + it.key, 0) != d }?.also { p.edit().putLong("out", d).apply(); seen(c, it, at.toLocalDate()) }
    }
}

/** Le parole di Pip: dipendono dal momento e da quanto vi conoscete, e non si ripetono a breve distanza. */
object Wit {
    private fun prefs(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
    /** Una frase da una o più liste, diversa dalle ultime dette. */
    fun pick(c: Context, vararg lists: Int): String {
        val all = lists.flatMap { c.resources.getStringArray(it).toList() }; val p = prefs(c); val said = p.getString("said", null).orEmpty().split(',').filter { it.isNotEmpty() }
        fun id(s: String) = Integer.toHexString(s.hashCode())
        val s = all.filter { id(it) !in said }.randomOrNull() ?: all.minBy { said.lastIndexOf(id(it)) }
        p.edit().putString("said", (said - id(s) + id(s)).takeLast(24).joinToString(",")).apply(); return s
    }
    fun thought(c: Context) = Bond.level(c).let { l -> if (l >= 6) pick(c, R.array.thoughts, R.array.thoughts_friend, R.array.thoughts_close) else if (l >= 3) pick(c, R.array.thoughts, R.array.thoughts_friend) else pick(c, R.array.thoughts) }

    /** Un record appena fatto: Pip ne parla la prossima volta che vi vedete. */
    fun cheer(c: Context) = prefs(c).edit().putLong("cheer", System.currentTimeMillis()).apply()
    /** Il pannello si è aperto. */
    fun met(c: Context, now: Long = System.currentTimeMillis()) { val p = prefs(c); p.edit().putInt("opens", if (now - p.getLong("openAt", 0) < 3 * 60_000) p.getInt("opens", 0) + 1 else 1).putLong("openAt", now).apply() }

    /** Il saluto del pannello. Batteria, ricarica e feste hanno già il loro. */
    fun hello(c: Context, v: Vibe, at: LocalDateTime = LocalDateTime.now()): String {
        if (v.fixed) return v.hello(c); val p = prefs(c); val now = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (now - p.getLong("cheer", 0) in 0..3_600_000) { p.edit().remove("cheer").apply(); return pick(c, R.array.wit_record) }
        if (now - p.getLong("openAt", 0) in 0..180_000 && p.getInt("opens", 0) == 3) return pick(c, R.array.wit_again)
        // Una volta su due il saluto semplice: una battuta sempre stanca.
        if (kotlin.random.Random.nextBoolean()) return v.hello(c)
        return pick(c, when {
            v.mood == PipView.Mood.SLEEPY -> R.array.wit_night
            at.dayOfWeek == DayOfWeek.MONDAY && at.hour < 12 -> R.array.wit_monday
            at.dayOfWeek == DayOfWeek.FRIDAY && at.hour >= 16 -> R.array.wit_friday
            else -> Bond.level(c).let { if (it >= 6) R.array.wit_close else if (it >= 3) R.array.wit_friend else R.array.wit_new }
        })
    }
}

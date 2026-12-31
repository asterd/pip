package app.pip

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/** Frasi per lista della spesa, respiro, concentrazione, amicizia e promemoria a ore. Una tabella per lingua, le stesse regole per tutte. */
object Extra {
    private class Words(val list: Set<String>, add: String, remove: String, colon: String, val calm: Set<String>, focus: String, val bond: Set<String>, hours: String, val one: Set<String>, val numbers: Map<String, Int>, val and: Regex) {
        val add = Regex(add); val remove = Regex(remove); val colon = Regex(colon); val focus = Regex(focus); val hours = Regex(hours)
    }
    private val it = Words(setOf("spesa", "la spesa", "lista spesa", "lista della spesa", "la lista della spesa"),
        "^(?:aggiungi|metti|segna)\\s+(.+?)\\s+(?:alla|nella|sulla)\\s+(?:lista(?: della spesa)?|spesa)$", "^(?:togli|cancella|rimuovi|elimina)\\s+(.+?)\\s+dalla\\s+(?:lista(?: della spesa)?|spesa)$", "^(?:lista della )?spesa\\s*:\\s*(.+)$",
        setOf("respira", "respiro", "respirazione", "respiriamo", "calma", "calmami", "rilassami", "relax", "sono stressato", "sono stressata", "sono agitato", "sono agitata"),
        "^(?:concentrazione|concentrati|concentrarmi|fammi concentrare|pomodoro|focus|studio)(?:\\s+(?:(?:per|di)\\s+)?(\\d{1,3})\\s*(?:min|minuti|m|')?)?$", setOf("amicizia", "legame", "tu e pip", "io e pip", "quanto mi vuoi bene", "quanto mi vuoi bene?", "mi vuoi bene", "mi vuoi bene?"),
        "^(?:ricordami|ricorda|avvisami|promemoria)\\b[\\s:,]*(?:(?:di|che)\\s+)?(.*?)[\\s,]*\\bogni\\s+(?:(ora)|(\\d|un'|due|tre|quattro)\\s*or[ae])\\b(.*)$", setOf("un'"), mapOf("due" to 2, "tre" to 3, "quattro" to 4), Regex("\\s*(?:[,;\\n]|\\be\\b)\\s*"))
    private val en = Words(setOf("shopping", "shopping list", "my shopping list", "groceries", "grocery list"),
        "^(?:add|put)\\s+(.+?)\\s+(?:to|on)\\s+(?:the |my )?(?:shopping list|grocery list|groceries|shopping|list)$", "^(?:remove|delete|take)\\s+(.+?)\\s+(?:from|off)\\s+(?:the |my )?(?:shopping list|grocery list|groceries|shopping|list)$", "^(?:shopping(?: list)?|groceries)\\s*:\\s*(.+)$",
        setOf("breathe", "breathing", "breathe with me", "calm", "calm down", "calm me down", "relax", "help me relax", "i'm stressed", "i am stressed", "i'm anxious"),
        "^(?:focus|pomodoro|study|concentrate|help me focus)(?:\\s+(?:for\\s+)?(\\d{1,3})\\s*(?:min|mins|minutes|m|')?)?$", setOf("friendship", "bond", "you and pip", "me and pip", "do you love me", "do you love me?"),
        "^(?:remind me|reminder|alert me)\\b[\\s:,]*(?:(?:to|that)\\s+)?(.*?)[\\s,]*\\b(?:every\\s+(?:(hour)|(\\d|two|three|four)\\s*hours?)|hourly)\\b(.*)$", setOf(), mapOf("two" to 2, "three" to 3, "four" to 4), Regex("\\s*(?:[,;\\n]|\\band\\b)\\s*"))
    private val es = Words(setOf("compra", "la compra", "lista de la compra", "la lista de la compra", "lista del super", "lista de compras", "el super"),
        "^(?:anade|agrega|pon|apunta|mete)\\s+(.+?)\\s+(?:a|en)\\s+(?:la\\s+)?(?:lista(?: de la compra| de compras| del super)?|compra)$", "^(?:quita|borra|elimina)\\s+(.+?)\\s+de\\s+(?:la\\s+)?(?:lista(?: de la compra| de compras| del super)?|compra)$", "^(?:lista de (?:la )?)?compras?\\s*:\\s*(.+)$",
        setOf("respira", "respirar", "respiracion", "respiremos", "calma", "calmame", "relajame", "relax", "estoy estresado", "estoy estresada", "estoy nervioso", "estoy nerviosa"),
        "^(?:concentracion|concentrate|concentrarme|ayudame a concentrarme|pomodoro|enfoque|estudio|estudiar)(?:\\s+(?:(?:por|durante|de)\\s+)?(\\d{1,3})\\s*(?:min|minutos|m|')?)?$", setOf("amistad", "tu y pip", "yo y pip", "pip y yo", "me quieres", "¿me quieres?", "me quieres?", "cuanto me quieres", "¿cuanto me quieres?", "cuanto me quieres?"),
        "^(?:recuerdame|recuerda|avisame|recordatorio)\\b[\\s:,]*(?:(?:de|que)\\s+)?(.*?)[\\s,]*\\bcada\\s+(?:(hora)|(\\d|dos|tres|cuatro)\\s*horas?)\\b(.*)$", setOf(), mapOf("dos" to 2, "tres" to 3, "cuatro" to 4), Regex("\\s*(?:[,;\\n]|\\by\\b)\\s*"))
    private val words get() = when (Brain.lang) { "en" -> en; "es" -> es; else -> it }

    /** [q] è già senza "ehi Pip" e "per favore". */
    fun read(q: String, now: LocalDateTime): Answer? {
        val w = words; val s = AppSearch.normalize(q.replace('’', '\'')).trimEnd('.', '!', ' '); if (s.isEmpty() || s.length > q.length) return null
        fun cut(m: MatchResult, g: Int) = m.groups[g]!!.range.let { q.substring(it.first, it.last + 1) }
        (Recall.read(q, s) ?: Cues.read(q, s) ?: Presence.read(q, s))?.let { return it }
        if (s in w.list) return Answer.Do(Answer.Kind.SHOP)
        (w.remove.find(s))?.let { return Answer.Do(Answer.Kind.SHOP, "-" + cut(it, 1)) }
        (w.add.find(s) ?: w.colon.find(s))?.let { m -> val l = split(cut(m, 1)); return if (l.isEmpty()) null else Answer.Do(Answer.Kind.SHOP, "+" + l.joinToString("\n")) }
        if (s in w.calm) return Answer.Do(Answer.Kind.CALM)
        if (s in w.bond) return Answer.Do(Answer.Kind.BOND)
        w.focus.find(s)?.let { m -> val n = m.groupValues[1].toIntOrNull(); return if (n != null && n !in 1..180) null else Answer.Do(Answer.Kind.FOCUS, "${n ?: 25}") }
        w.hours.find(s)?.let { m ->
            val n = if (m.groupValues[3].isEmpty() || m.groupValues[3] in w.one) 1 else m.groupValues[3].toIntOrNull() ?: w.numbers[m.groupValues[3]] ?: return null
            val every = Every.entries.firstOrNull { it.gap == n } ?: return null
            // Quello che resta attorno a "ogni due ore" è la cosa da ricordare; con un orario preciso decide il lettore normale.
            val text = (cut(m, 1) + " " + cut(m, 4).trim().replace(Regex("^(?:di|to|de)\\s+", RegexOption.IGNORE_CASE), "")).trim(' ', ',', '.', ':'); if (text.isEmpty() || text.any { it.isDigit() }) return null
            return Answer.Remind(every.next(now.withSecond(0).withNano(0), now), text.replaceFirstChar { it.uppercase() }, false, true, false, every)
        }
        return null
    }
    fun split(s: String) = s.split(words.and).map { it.trim(' ', '.', ',').replaceFirstChar { c -> c.uppercase() } }.filter { it.isNotEmpty() }
}

/** La lista della spesa: una sola, con le voci già prese in fondo. */
object Shop {
    class Item(val text: String, val taken: Boolean)
    private fun prefs(c: Context) = c.getSharedPreferences("shop", Context.MODE_PRIVATE)
    fun all(c: Context): List<Item> = prefs(c).items { Item(it.getString("text"), it.getBoolean("taken")) }.sortedBy { it.taken }
    fun left(c: Context) = all(c).count { !it.taken }
    private fun save(c: Context, l: List<Item>) { prefs(c).edit().putString("items", JSONArray().apply { l.forEach { put(JSONObject().put("text", it.text).put("taken", it.taken)) } }.toString()).apply(); Widget.refresh(c) }
    private fun same(a: String, b: String) = AppSearch.normalize(a) == AppSearch.normalize(b)
    /** Una voce che c'è già non si ripete: se era presa, torna da prendere. */
    fun add(c: Context, l: List<String>) = save(c, all(c).filter { x -> l.none { same(it, x.text) } }.let { was -> was.filter { !it.taken } + l.distinctBy { AppSearch.normalize(it) }.map { Item(it, false) } + was.filter { it.taken } })
    fun flip(c: Context, text: String) = save(c, all(c).map { if (it.text == text) Item(it.text, !it.taken) else it })
    fun remove(c: Context, text: String): Boolean { val l = all(c); val n = l.filter { !same(it.text, text) }; if (n.size < l.size) save(c, n); return n.size < l.size }
    /** Toglie quello che è già stato preso. */
    fun clean(c: Context) = save(c, all(c).filter { !it.taken })
    fun put(c: Context, l: List<Item>) = save(c, l)
}

/** L'amicizia con Pip: cresce usandolo, non cala mai, e ogni tanto porta un accessorio. */
object Bond {
    enum class Gain(val hearts: Int, val most: Int) { DAY(5, 1), USE(1, 6), CUDDLE(1, 4), DONE(2, 4), PLAY(2, 3) }
    const val TOP = 12
    private fun prefs(c: Context) = c.getSharedPreferences("bond", Context.MODE_PRIVATE)
    /** Cuori che servono per arrivare a un livello: 0, 20, 50, 90, 140… */
    fun need(level: Int) = (level - 1) * (level + 2) * 5
    fun level(hearts: Int) = (TOP downTo 1).first { hearts >= need(it) }
    fun hearts(c: Context) = prefs(c).getInt("hearts", 0)
    fun days(c: Context) = prefs(c).getInt("days", 0)
    fun level(c: Context) = level(hearts(c))
    /** Ogni gesto vale poche volte al giorno, così non si guadagna a forza di tocchi. Torna il livello nuovo, se è salito. */
    fun gain(c: Context, g: Gain, day: Long = LocalDate.now().toEpochDay()): Int? {
        val p = prefs(c); val e = p.edit(); val fresh = p.getLong("day", 0) != day
        if (fresh) { Gain.entries.forEach { e.remove(it.name) }; e.putLong("day", day).putInt("days", p.getInt("days", 0) + 1) }
        val n = if (fresh) 0 else p.getInt(g.name, 0); if (n >= g.most) { return null }
        val was = p.getInt("hearts", 0); val now = was + g.hearts; e.putInt(g.name, n + 1).putInt("hearts", now).apply()
        return level(now).takeIf { it > level(was) }
    }
    fun open(c: Context, o: Outfit) = level(c) >= o.level
}

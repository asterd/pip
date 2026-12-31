package app.pip

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.pow

sealed interface Answer {
    /** [asked] è falso quando l'ora è solo dentro una nota: lì il promemoria è un suggerimento. */
    class Remind(val at: LocalDateTime, val text: String, val timer: Boolean, val asked: Boolean, val loud: Boolean = timer, val every: Every = Every.ONCE) : Answer
    /** Parola chiave senza il resto: "timer" o "sveglia" propongono delle scelte. */
    class Pick(val timer: Boolean, val options: List<Pair<String, Remind>>) : Answer
    enum class Kind { TORCH, WEB, MAP, SETTINGS, HABITS, QUICK, HELP, ABOUT, COIN, DICE, NUMBER, CHOOSE, PHONE, MESSAGE, BATTERY, SHOP, CALM, FOCUS, BOND, RECALL, CUE, STICK, HIDE }
    class Do(val kind: Kind, val arg: String = "") : Answer
    /** "Ricordami di..." senza dire quando. */
    class When(val text: String, val choices: List<Remind>) : Answer
    class Value(val text: String) : Answer
}

/** Capisce promemoria, timer, calcoli e conversioni scritti in italiano. Tutto sul telefono. */
object Brain {
    /** Lingua delle frasi, tenuta allineata a quella dei testi da [PipApp]. */
    @Volatile var lang = "it"
    var english: Boolean
        get() = lang == "en"
        set(v) { lang = if (v) "en" else "it" }
    val spanish get() = lang == "es"
    @Volatile var h24 = true
    /** Lingua per la dettatura. */
    fun tag(): String = java.util.Locale.getDefault().let { when {
        english -> if (it.language == "en" && it.country.isNotEmpty()) it.toLanguageTag() else "en-US"
        // "es-419" vale per tutta l'America Latina, ma il riconoscimento vuole un paese.
        spanish -> if (it.language == "es" && it.country.length == 2) "es-${it.country}" else "es-ES"
        else -> "it-IT"
    } }

    /** Un orario come si legge: 15:00 oppure 3:00 PM. */
    fun clock(h: Int, m: Int) = if (h24) "%d:%02d".format(h % 24, m) else "%d:%02d %s".format((h + 11) % 12 + 1, m, if (h % 24 < 12) "AM" else "PM")

    /** Toglie i modi di dire attorno al comando: "ehi Pip, ... per favore". */
    private val manners = Regex("^(?:(?:ehi|hey|ok|ciao)\\s+pip\\b[\\s,:]*|pip[,:]\\s*)?(?:(?:per favore|per piacere|please)[\\s,]+)?|[\\s,]+(?:per favore|per piacere|please)[.!?]*$", RegexOption.IGNORE_CASE)
    fun plain(q: String) = if (spanish) BrainEs.plain(q) else q.trim().replace(manners, "").trim()

    /** Le voci di "scegli tra a, b o c", con le maiuscole di chi scrive. */
    fun choices(s: String, lead: Regex, or: Regex): Answer.Do? {
        val m = lead.find(s) ?: return null
        val all = s.substring(m.range.last + 1).trimEnd('?', ' ').split(or).map { it.trim() }.filter { it.isNotEmpty() }
        return if (all.size < 2) null else Answer.Do(Answer.Kind.CHOOSE, all.joinToString("\n") { it.replaceFirstChar { c -> c.uppercase() } })
    }
    fun between(m: MatchResult?): Answer.Do? = m?.let { Answer.Do(Answer.Kind.NUMBER, if (it.groupValues[1].isEmpty()) "1-100" else it.groupValues[1] + "-" + it.groupValues[2]) }

    /** Un comando appena iniziato: Pip chiede il pezzo che manca. Il testo è "domanda|esempio". */
    fun prompt(q: String): Int? = if (spanish) BrainEs.prompt(AppSearch.normalize(plain(q))) else when (AppSearch.normalize(plain(q))) {
        in (if (english) setOf("remind me", "remind me to", "reminder") else setOf("ricordami", "ricordami di", "promemoria")) -> R.string.need_remind
        in (if (english) setOf("note", "note:", "write down") else setOf("segna", "annota", "nota", "nota:")) -> R.string.need_note
        in (if (english) setOf("choose", "choose between", "pick") else setOf("scegli", "scegli tra")) -> R.string.need_choice
        in (if (english) setOf("search", "search for") else setOf("cerca")) -> R.string.need_search
        in (if (english) setOf("directions", "directions to", "navigate to") else setOf("portami", "portami a", "indicazioni")) -> R.string.need_place
        else -> null
    }

    fun answer(q0: String, now: LocalDateTime): Answer? {
        val q = plain(q0); Extra.read(q, now)?.let { return it }
        // Un racconto ("ho pagato il bollo") vale solo se la frase non è già un comando; un orario detto di passaggio non lo è.
        val a = asked(q, now); return if (a == null || a is Answer.Remind && !a.asked) (if (command(q) == null) Recall.keep(q) else null) ?: a else a
    }
    private fun asked(q: String, now: LocalDateTime): Answer? {
        if (english) return BrainEn.answer(q, now)
        if (spanish) return BrainEs.answer(q, now)
        val s = canon(q); if (s.isEmpty()) return null
        return Orders.phrase(s, now) ?: action(low(s)) ?: choices(s, Regex("^scegli\\s+(?:(?:tra|fra)\\s+)?", RegexOption.IGNORE_CASE), Regex(",|\\s(?:o|e|oppure)\\s", RegexOption.IGNORE_CASE)) ?: today(low(s).trimEnd('?', ' '), now) ?: days(low(s), now) ?: reminder(s, now) ?: (Units.convert(low(s).removePrefix("converti ")) ?: Calc.eval(low(s).removePrefix("calcola ")))?.let { Answer.Value(it) }
    }

    private fun low(s: String) = AppSearch.normalize(s.replace('’', '\''))

    // ---- Parole chiave ----

    private val lead = Regex("^(?:(?:imposta|metti|mettimi|fai|fammi|avvia|fai partire|crea|aggiungi|nuovo|nuova|punta)\\s+)(?:(?:un|una|il|la|lo)\\s+)?(?=(?:timer|sveglia|promemoria|conto alla rovescia)\\b)")
    private val keys = listOf("timer", "ricordami", "promemoria", "svegliami", "sveglia", "avvisami")

    /** Riporta la frase alla parola chiave: "metti un timer di 5 min" → "timer di 5 min", "tiemr 5" → "timer 5". */
    fun canon(q: String): String {
        var s = q.trim()
        lead.find(low(s))?.let { s = s.substring(it.range.last + 1) }
        val first = low(s).takeWhile { it.isLetter() }
        if (first.length >= 5 && first !in keys) keys.firstOrNull { it[0] == first[0] && AppSearch.distance(first, it) == 1 }?.let { s = it + s.substring(first.length) }
        return s
    }

    private fun today(s: String, now: LocalDateTime): Answer? = when (s) {
        "che ore sono", "che ora e", "ora esatta" -> Answer.Value(clock(now.hour, now.minute))
        "che giorno e", "che giorno e oggi", "data di oggi", "che data e oggi", "oggi che giorno e" -> Answer.Value(dayNames[now.dayOfWeek.value - 1].replaceFirstChar { it.uppercase() } + " ${now.dayOfMonth} ${MONTHS.split('|')[now.monthValue - 1]}")
        else -> null
    }
    private val dice = Regex("(?:(?:lancia|tira) )?(?:(?:il|un|i|([1-6]|due|tre|quattro|cinque|sei)) )?dad([oi])")
    private val number = Regex("(?:un )?numero (?:(?:a )?caso|casuale|(?:(?:a caso|casuale) )?(?:da|tra|fra) (\\d{1,6}) (?:a|e) (\\d{1,6}))")
    private val web = Regex("^(?:cerca|googla)\\s+(?:su (?:google|internet)\\s+)?(.+)$")
    private val map = Regex("^(?:portami|naviga|indicazioni|strada)\\s+(?:(?:fino )?(?:a|al|alla|all'|in|per|verso|da)\\s*(?<=[\\s']))?(.+)$")
    private fun action(s: String): Answer.Do? {
        Orders.find(s)?.let { return it }
        return when {
            s.matches(Regex("(?:(accendi|spegni)\\s+)?(?:la\\s+)?torcia|(?:accendi|spegni) (?:la )?luce")) -> Answer.Do(Answer.Kind.TORCH, if (s.startsWith("acc")) "on" else if (s.startsWith("sp")) "off" else "")
            s.matches(Regex("(?:impostazioni|opzioni)(?: (?:di )?pip)?")) -> Answer.Do(Answer.Kind.SETTINGS, if (s.endsWith("pip")) "pip" else "")
            s in setOf("abitudini", "le mie abitudini", "statistiche") -> Answer.Do(Answer.Kind.HABITS)
            s in setOf("numeri rapidi", "numeri", "rapidi", "chiamate rapide") -> Answer.Do(Answer.Kind.QUICK)
            s in setOf("aiuto", "help", "comandi", "cosa sai fare", "cosa sai fare?") -> Answer.Do(Answer.Kind.HELP)
            s in setOf("info", "informazioni", "informazioni su pip", "info pip", "versione", "novita") -> Answer.Do(Answer.Kind.ABOUT)
            s.matches(Regex("testa (?:o )?croce\\??|croce o testa\\??|moneta|(?:lancia|tira) (?:la |una )?moneta")) -> Answer.Do(Answer.Kind.COIN)
            else -> dice.matchEntire(s)?.let { m -> Answer.Do(Answer.Kind.DICE, m.groupValues[1].let { n -> (numbers[n]?.toInt() ?: n.toIntOrNull())?.toString() ?: if (m.groupValues[2] == "i") "2" else "" }) } ?: between(number.matchEntire(s)) ?: web.find(s)?.let { Answer.Do(Answer.Kind.WEB, it.groupValues[1]) } ?: map.find(s)?.let { Answer.Do(Answer.Kind.MAP, it.groupValues[1]) }
        }
    }

    private val until = Regex("^(?:quanti giorni (?:mancano )?|quanto manca |giorni )(?:a|al|alla|all') ?(.+?)\\??$")
    private val weekday = Regex("^che giorno (?:e|sara|cade) (.+?)\\??$")
    private fun days(s: String, now: LocalDateTime): Answer? {
        val a = until.find(s); val b = weekday.find(s); val x = (a ?: b)?.groupValues?.get(1) ?: return null
        val today = now.toLocalDate()
        fun next(f: (Int) -> LocalDate) = f(today.year).let { if (it < today) f(today.year + 1) else it }
        val date = when (x) {
            "natale" -> next { LocalDate.of(it, 12, 25) }; "capodanno" -> next { LocalDate.of(it, 1, 1) }; "ferragosto" -> next { LocalDate.of(it, 8, 15) }
            "pasqua" -> next { Outfit.easter(it) }; "halloween" -> next { LocalDate.of(it, 10, 31) }; "san valentino" -> next { LocalDate.of(it, 2, 14) }
            else -> day.matchEntire(if (x[0].isDigit()) "il $x" else x)?.let { date(it, now) } ?: return null
        }
        val n = ChronoUnit.DAYS.between(today, date)
        return Answer.Value(if (b != null) dayNames[date.dayOfWeek.value - 1].replaceFirstChar { it.uppercase() } else when (n) { 0L -> "È oggi!"; 1L -> "1 giorno"; else -> "$n giorni" })
    }

    // ---- Comandi ----

    sealed interface Command
    class Open(val name: String) : Command
    class Jot(val text: String) : Command
    private val open = Regex("^(?:apri|avvia|lancia)\\s+(?:l'|(?:la|il|lo|le|i|gli)\\s+)?(.+)$")
    private val jot = Regex("^(?:(?:segna|annota|appunta|prendi nota)(?:ti)?(?:\\s+(?:che|di))?[\\s:]+|nota:\\s*)(.+)$")

    fun command(q0: String): Command? {
        val q = plain(q0)
        if (Extra.read(q, LocalDateTime.MIN.plusYears(1)) != null) return null
        if (english) return BrainEn.command(q)
        if (spanish) return BrainEs.command(q)
        val s = low(canon(q))
        if (action(s) != null || trigger.containsMatchIn(s)) return null
        open.find(s)?.let { return Open(it.groupValues[1]) }
        return jot.find(s)?.let { Jot(q.trim().substring(it.groups[1]!!.range.first).replaceFirstChar { c -> c.uppercase() }) }
    }

    // ---- Promemoria ----

    private val numbers = mapOf("un'" to 1.0, "un" to 1.0, "uno" to 1.0, "una" to 1.0, "due" to 2.0, "tre" to 3.0, "quattro" to 4.0,
        "cinque" to 5.0, "sei" to 6.0, "sette" to 7.0, "otto" to 8.0, "nove" to 9.0, "dieci" to 10.0, "quindici" to 15.0,
        "venti" to 20.0, "trenta" to 30.0, "quaranta" to 40.0, "cinquanta" to 50.0)
    private const val NUM = "(\\d{1,4}(?:[.,]\\d)?|un'|una|uno|un|due|tre|quattro|cinque|sei|sette|otto|nove|dieci|quindici|venti|trenta|quaranta|cinquanta)"
    private const val UNIT = "(settimane|settimana|giorni|giorno|ore|ora|h|minuti|minuto|min|m|secondi|secondo|sec|s)"
    private const val PIECE = "$NUM\\s*$UNIT\\b"
    private const val SPAN = "(?:mezz'?\\s?ora|(?:un|tre) quart[oi] d'ora|$PIECE(?:\\s*(?:,|e)?\\s*(?:$PIECE|mezza|mezzo|un quarto))*)"
    private val span = Regex(SPAN); private val piece = Regex(PIECE)
    private val within = Regex("\\b(?:tra|fra)\\s+$SPAN")
    private val trigger = Regex("^(ricordamelo|ricordami|ricorda|promemoria|avvisami|avvertimi|svegliami|sveglia|timer|conto alla rovescia)\\b[\\s:,]*")
    private val clock = Regex("\\b(?:(?:per|verso|entro) le|alle|all'|ore)\\s*(?:ore\\s+)?(\\d{1,2}|una)\\b(?:\\s*(?:[:.,]|e)\\s*(\\d{1,2}\\b|mezza|un quarto|tre quarti))?")
    private val digital = Regex("\\b(\\d{1,2}):(\\d{2})\\b")
    private val noon = Regex("\\b(?:a|per|entro)?\\s*(mezzogiorno|mezzanotte)\\b")
    private val period = Regex("\\b(?:(?:di|del|della|questo|questa|nel|in)\\s+)?(mattina|mattino|pomeriggio|sera|notte)\\b")
    private const val MONTHS = "gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre"
    private const val DAYS = "lunedi|martedi|mercoledi|giovedi|venerdi|sabato|domenica"
    private val day = Regex("\\b(?:(?:per|entro)\\s+)?(?:(oggi|stasera|stanotte|stamattina|domattina|dopodomani|domani)|(?:questo\\s+)?($DAYS)(?:\\s+prossimo)?|(?:il\\s+)?(\\d{1,2})\\s+($MONTHS)|(?:il\\s+)(\\d{1,2})/(\\d{1,2}))\\b")

    private fun seconds(s: String): Double {
        if (s.contains("mezz") && s.contains("ora") && piece.find(s) == null) return 1800.0
        if (s.contains("quart") && s.contains("d'ora")) return if (s.contains("tre")) 2700.0 else 900.0
        var total = 0.0; var last = 0.0
        for (m in piece.findAll(s)) {
            val n = numbers[m.groupValues[1]] ?: m.groupValues[1].replace(',', '.').toDouble()
            val u = m.groupValues[2]
            last = when { u.startsWith("sett") -> 604800.0; u.startsWith("g") -> 86400.0; u.startsWith("o") || u == "h" -> 3600.0; u.startsWith("m") -> 60.0; else -> 1.0 }
            total += n * last
        }
        if (s.contains("mezz")) total += last / 2 else if (s.contains("un quarto")) total += last / 4
        return total
    }

    private val monthly = Regex("\\b(?:il (?:giorno )?(\\d{1,2}) (?:di|del) ogni mese|ogni mese,? (?:il|il giorno) (\\d{1,2})(?! (?:$MONTHS)|/))\\b")
    private val each = Regex("\\b(?:(?:ogni|tutti i|tutte le) (giorno|giorni|mattina|mattine|pomeriggio|pomeriggi|sera|sere|notte|notti|settimana|mese|$DAYS)|(?:nei |ogni )?giorn[io] (feriali|feriale|lavorativi|lavorativo)|dal (lunedi) al venerdi)\\b")
    /** "Ogni lunedì alle 9": si legge la prima volta come un promemoria normale, e a parte ogni quanto si ripete. */
    private fun repeated(q: String, now: LocalDateTime): Answer.Remind? {
        val s = low(q); val t = trigger.find(s)?.takeIf { it.groupValues[1] != "timer" && it.groupValues[1] != "conto alla rovescia" } ?: return null
        val m = monthly.find(s); val e = if (m == null) each.find(s, t.range.last + 1) ?: return null else null
        if (m != null) return repeat(q, m.range, monthDay((m.groupValues[1] + m.groupValues[2]).toInt(), now)?.let { "${it.dayOfMonth} ${MONTHS.split('|')[it.monthValue - 1]}" } ?: return null, Every.MONTH, now, ::reminder)
        val w = e!!.groupValues[1]; val free = day.find(s.removeRange(e.range)) == null
        return when {
            w.isEmpty() -> repeat(q, e.range, "domani", Every.WORKDAYS, now, ::reminder)
            w == "settimana" || w == "mese" -> repeat(q, e.range, if (free) "domani" else "", if (w == "mese") Every.MONTH else Every.WEEK, now, ::reminder)
            w in DAYS.split('|') -> repeat(q, e.range, w, Every.WEEK, now, ::reminder)
            else -> repeat(q, e.range, "domani" + when (w[0]) { 'm' -> " mattina"; 'p' -> " pomeriggio"; 's' -> " sera"; 'n' -> " notte"; else -> "" }, Every.DAY, now, ::reminder)
        }
    }
    /** Il prossimo giorno [n] del mese, saltando i mesi che non ce l'hanno. */
    fun monthDay(n: Int, now: LocalDateTime): LocalDate? = if (n !in 1..31) null else (0L..3L).map { now.toLocalDate().withDayOfMonth(1).plusMonths(it) }.firstOrNull { it.lengthOfMonth() >= n && it.withDayOfMonth(n) > now.toLocalDate() }?.withDayOfMonth(n)
    /** Rilegge la frase con [first] al posto della ripetizione. "Domani" serve a togliere i dubbi sull'ora: se oggi è ancora in tempo, si parte da oggi. */
    fun repeat(q: String, cut: IntRange, first: String, every: Every, now: LocalDateTime, read: (String, LocalDateTime) -> Answer?): Answer.Remind? {
        val r = read(q.replaceRange(cut, first).replace(Regex(" {2,}"), " ").trim(), now) as? Answer.Remind ?: return null; var at = r.at
        if (every == Every.DAY || every == Every.WORKDAYS) { if (at.minusDays(1) > now) at = at.minusDays(1); while (every == Every.WORKDAYS && at.dayOfWeek.value > 5) at = at.plusDays(1) }
        return Answer.Remind(at, r.text, false, r.asked, r.loud, every)
    }

    private fun reminder(q: String, now: LocalDateTime): Answer? {
        repeated(q, now)?.let { return it }
        val s = low(q)
        val t = trigger.find(s); val word = t?.groupValues?.get(1)
        val from = t?.range?.last?.plus(1) ?: 0
        val cuts = ArrayList<IntRange>()

        val timer = word == "timer" || word == "conto alla rovescia"
        if (timer) return timer(q, s, from, now)
        tail.find(s)?.let { return timer("timer " + it.groupValues[1], "timer " + it.groupValues[1], 6, now) }
        if (word == "sveglia" || word == "svegliami") {
            if (from >= s.length) return Answer.Pick(false, listOf(6 to 30, 7 to 0, 7 to 30, 8 to 0, 8 to 30, 9 to 0).map { (h, m) ->
                val at = now.toLocalDate().atTime(h, m).let { if (it > now) it else it.plusDays(1) }
                "%d:%02d".format(h, m) to Answer.Remind(at, "Sveglia", false, true, true)
            })
            // "Sveglia 7:30" e "sveglia domani 7" valgono come "alle 7".
            if (!clock.containsMatchIn(s)) Regex("(?<![\\d/])(\\d{1,2})(?:[:.](\\d{2}))?$").find(s)?.let { m -> if (m.range.first >= from) return reminder(q.substring(0, m.range.first) + "alle " + m.value, now) }
        }
        if (t == null && span.matches(s) && !s.contains(Regex("giorn|settiman"))) {
            val m = span.find(s, from) ?: return null
            val sec = seconds(m.value).toLong(); if (sec !in 1..86400L * 7) return null
            return Answer.Remind(now.plusSeconds(sec), rest(q, from, listOf(m.range)).ifEmpty { "Timer" }, true, true)
        }
        val name = if (word != null && word.startsWith("svegl")) "Sveglia" else "Promemoria"
        within.find(s, from)?.let { m ->
            val sec = seconds(m.value).toLong(); if (sec !in 1..86400L * 366) return null
            val text = rest(q, from, listOf(m.range))
            if (t == null && text.isEmpty()) return null
            return Answer.Remind(now.plusSeconds(sec), text.ifEmpty { name }, false, t != null, name == "Sveglia")
        }

        val c = clock.find(s, from); val g = if (c == null) digital.find(s, from) else null
        val n = if (c == null && g == null) noon.find(s, from) else null
        val d = day.find(s, from)
        val dayWord = d?.groupValues?.get(1).orEmpty()
        val timed = c != null || g != null || n != null
        val p = if (timed || d != null) period.find(s, from) else null
        listOfNotNull(c, g, n, d, p).forEach { cuts += it.range }
        val text = rest(q, from, cuts)
        if (!timed && d == null) {
            if (t == null || name == "Sveglia" || text.isEmpty()) return null
            return Answer.When(text, choices(text, now))
        }
        if (t == null && text.isEmpty()) return null

        val part = when {
            p != null -> p.groupValues[1].replace("mattino", "mattina")
            dayWord == "stasera" -> "sera"; dayWord == "stanotte" -> "notte"
            dayWord == "stamattina" || dayWord == "domattina" -> "mattina"
            else -> ""
        }
        val date: LocalDate? = date(d, now) ?: if (d != null) return null else null
        var minute = 0
        val hour = when {
            n != null -> if (n.groupValues[1] == "mezzogiorno") 12 else 24
            c != null || g != null -> {
                val m = (c ?: g)!!
                minute = when (val x = m.groupValues[2]) { "" -> 0; "mezza" -> 30; "un quarto" -> 15; "tre quarti" -> 45; else -> x.toInt() }
                if (m.groupValues[1] == "una") 1 else m.groupValues[1].toInt()
            }
            else -> when (part) { "pomeriggio" -> 15; "sera" -> 20; "notte" -> 23; else -> 9 }
        }
        if (hour > 24 || minute > 59) return null
        val result = resolve(now, date, d?.groupValues?.get(2).orEmpty().isNotEmpty(), dayWord == "stanotte", hour, minute,
            hour >= 12 || !timed || g != null && g.value.startsWith("0") || name == "Sveglia", Part.entries.firstOrNull { it.it == part }) ?: return null
        return Answer.Remind(result, text.ifEmpty { name }, false, t != null, name == "Sveglia")
    }

    enum class Part(val it: String, val en: String) { MORNING("mattina", "morning"), AFTERNOON("pomeriggio", "afternoon"), EVENING("sera", "evening"), NIGHT("notte", "night") }

    /** Il prossimo momento sensato per l'ora detta. [sure] vale quando mattina e pomeriggio non sono in dubbio. */
    fun resolve(now: LocalDateTime, date: LocalDate?, weekday: Boolean, tonight: Boolean, h: Int, minute: Int, sure: Boolean, part: Part?): LocalDateTime? {
        var hour = h
        when (part) {
            Part.AFTERNOON, Part.EVENING -> if (hour in 1..11) hour += 12
            Part.NIGHT -> if (hour in 8..11) hour += 12
            else -> {}
        }
        val fixed = sure || part != null
        fun at(day: LocalDate, h: Int) = day.atStartOfDay().plusHours(h.toLong()).plusMinutes(minute.toLong())
        val today = now.toLocalDate()
        return when {
            date == null || tonight && hour < 8 -> {
                val hours = if (fixed || hour == 0) listOf(hour) else listOf(hour, hour + 12)
                (0L..1L).flatMap { i -> hours.map { at(today.plusDays(i), it) } }.filter { it > now }.minOrNull()
            }
            date == today && !weekday -> (if (fixed) listOf(hour) else listOf(hour, hour + 12)).map { at(today, it) }.firstOrNull { it > now }
            else -> {
                // "Domani alle 3" vuol dire quasi sempre le 15.
                if (!fixed && hour in 1..6) hour += 12
                val r = at(date, hour)
                if (r > now) r else if (weekday) r.plusDays(7) else null
            }
        }
    }

    private val tail = Regex("^($SPAN) (?:di )?timer$")
    private val bare = Regex("(?<![\\d:])(\\d{1,3})(?::(\\d{2}))?(?![\\d:])|\\b(due|tre|quattro|cinque|sei|sette|otto|nove|dieci|quindici|venti|trenta|quaranta|cinquanta)\\b")

    /** Dopo "timer" un numero da solo sono minuti; senza numero si sceglie da una lista. */
    private fun timer(q0: String, s0: String, from: Int, now: LocalDateTime): Answer? {
        // 10' e 30" come si scrivono a mano.
        fun marks(x: String) = x.replace(Regex("(\\d) ?(?:''|\"|”)"), "$1 sec").replace(Regex("(\\d) ?['’](?!\\p{L})"), "$1 min")
            // "1 ora e 20" e "1h30".
            .replace(Regex("(\\bora|\\bore|\\d ?h) ?(?:e )?(\\d{1,2})\\b(?! ?(?:min|sec|m\\b|s\\b))", RegexOption.IGNORE_CASE), "$1 $2 min")
        val q = marks(q0); val s = low(q)
        val m = span.find(s, from) ?: bare.find(s, from)
        if (m == null) {
            val label = rest(q, from, emptyList()).ifEmpty { "Timer" }
            return Answer.Pick(true, listOf(1, 3, 5, 10, 15, 30).map { "$it min" to Answer.Remind(now.plusMinutes(it.toLong()), label, true, true) })
        }
        val sec = if (span.matches(m.value)) seconds(m.value).toLong()
            else m.groupValues[3].let { w -> if (w.isNotEmpty()) (numbers[w]!! * 60).toLong() else m.groupValues[1].toLong() * 60 + (m.groupValues[2].toLongOrNull() ?: 0) }
        if (sec !in 1..86400L * 7) return null
        return Answer.Remind(now.plusSeconds(sec), rest(q, from, listOf(m.range)).ifEmpty { "Timer" }, true, true)
    }

    /** Il nome dato a un timer, se ne ha uno suo. */
    fun named(t: String) = t.takeIf { it != "Timer" && it != "Temporizador" }

    /** Tempo che manca: 4:32 oppure 1:04:32. */
    fun left(ms: Long): String {
        val t = (ms.coerceAtLeast(0) + 999) / 1000
        return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60) else "%d:%02d".format(t / 60, t % 60)
    }

    private fun date(m: MatchResult?, now: LocalDateTime): LocalDate? {
        val today = now.toLocalDate(); val g = m?.groupValues ?: return null
        return when {
            g[1].isNotEmpty() -> when (g[1]) { "domani", "domattina" -> today.plusDays(1); "dopodomani" -> today.plusDays(2); else -> today }
            g[2].isNotEmpty() -> today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(DAYS.split('|').indexOf(g[2]) + 1)))
            else -> try {
                val month = if (g[4].isNotEmpty()) MONTHS.split('|').indexOf(g[4]) + 1 else g[6].toInt()
                val x = LocalDate.of(today.year, month, (g[3] + g[5]).toInt())
                if (x < today) x.plusYears(1) else x
            } catch (e: DateTimeException) { null }
        }
    }

    fun choices(text: String, now: LocalDateTime): List<Answer.Remind> {
        val today = now.toLocalDate()
        return listOfNotNull(now.plusHours(1), today.atTime(20, 0).takeIf { it > now.plusHours(1) }, today.plusDays(1).atTime(9, 0))
            .map { Answer.Remind(it, text, false, true) }
    }

    fun rest(q: String, from: Int, cuts: List<IntRange>, joints: String = "di|che|per|da"): String {
        val b = StringBuilder()
        for (i in from until q.length) if (cuts.none { i in it }) b.append(q[i]) else if (b.isNotEmpty() && b.last() != ' ') b.append(' ')
        return b.toString().replace(Regex("\\s+"), " ").trim(' ', ',', ':', '.', '-')
            .replace(Regex("^(?:(?:$joints)(?:\\s+|$))+", RegexOption.IGNORE_CASE), "").trim().replaceFirstChar { it.uppercase() }
    }

    private val dayNames = listOf("lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica")
    /** Come [describe], ma da mettere in mezzo a una frase. */
    fun inline(at: LocalDateTime, now: LocalDateTime) = describe(at, now).let { if (english && it[0] !in "IT") it else it.replaceFirstChar { c -> c.lowercase() } }

    fun describe(at: LocalDateTime, now: LocalDateTime): String {
        if (english) return BrainEn.describe(at, now)
        if (spanish) return BrainEs.describe(at, now)
        val hm = clock(at.hour, at.minute)
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate())
        val near = ChronoUnit.SECONDS.between(now, at)
        return when {
            at < now -> "Scaduto alle $hm"
            near < 60 -> "Tra $near s"
            near < 3570 -> "Tra ${(near + 30) / 60} min, alle $hm"
            days == 0L -> "Oggi alle $hm"
            days == 1L -> "Domani alle $hm"
            days < 7 -> "${dayNames[at.dayOfWeek.value - 1].replaceFirstChar { it.uppercase() }} alle $hm"
            else -> "${at.dayOfMonth} ${MONTHS.split('|')[at.monthValue - 1]} alle $hm"
        }
    }

    /** 1.234,5 in italiano e in spagnolo, 1,234.5 in inglese. */
    fun show(v: Double): String? {
        if (!v.isFinite() || kotlin.math.abs(v) >= 1e15) return null
        val b = BigDecimal(v).setScale(if (kotlin.math.abs(v) < .01) 8 else 4, RoundingMode.HALF_UP).stripTrailingZeros()
        val p = b.abs().toPlainString().split('.')
        val whole = p[0].reversed().chunked(3).joinToString(if (english) "," else ".").reversed()
        return (if (b.signum() < 0) "−" else "") + whole + if (p.size > 1) (if (english) "." else ",") + p[1] else ""
    }

    fun number(s: String): Double? = when {
        english -> if (s.matches(Regex("\\d{1,3}(,\\d{3})+(\\.\\d+)?"))) s.replace(",", "") else s.replace(',', '.')
        s.contains(',') -> s.replace(".", "").replace(',', '.')
        s.matches(Regex("[1-9]\\d{0,2}(\\.\\d{3})+")) -> s.replace(".", "")
        else -> s
    }.toDoubleOrNull()
}

object Calc {
    private val off = Regex("^([\\d.,]+) ?% off (?:of )?([\\d.,]+)$")
    private val discount = Regex("^sconto (?:del )?([\\d.,]+) ?% (?:su|di) ([\\d.,]+)$")

    fun eval(s: String): String? {
        discount.find(s)?.let { m ->
            val a = Brain.number(m.groupValues[1]) ?: return null; val b = Brain.number(m.groupValues[2]) ?: return null
            return Brain.show(b * (1 - a / 100))
        }
        off.find(s)?.let { m ->
            val a = Brain.number(m.groupValues[1]) ?: return null; val b = Brain.number(m.groupValues[2]) ?: return null
            return Brain.show(b * (1 - a / 100))
        }
        val e = s.removePrefix("quanto fa ").trimEnd('=', '?', ' ').let { if (Brain.english) BrainEn.sums(it) else it }
            .replace(Regex("\\bdiviso( per)?\\b"), "/").replace(Regex("\\bper\\b"), "*").replace(Regex("\\bpiu\\b"), "+").replace(Regex("\\bmeno\\b"), "-")
            .replace(Regex("% ?(di|su|of) "), "@").replace(Regex("(?<=[\\d)% ])x(?=[\\d( ])"), "*").replace('×', '*').replace('÷', '/').replace(':', '/').replace('−', '-').replace("€", "").replace(" ", "")
        // Serve almeno un'operazione: un numero da solo non è una domanda.
        if (e.length > 80 || !e.matches(Regex("[\\d.,+\\-*/^()%@]+")) || !e.drop(1).contains(Regex("[+\\-*/^@%]")) || !e.contains(Regex("\\d"))) return null
        return try { P(e).run { val v = sum(); if (i != e.length) null else Brain.show(v) } } catch (x: IllegalArgumentException) { null }
    }

    private class P(val s: String) {
        var i = 0; private var percent = false
        private fun eat(c: Char) = (i < s.length && s[i] == c).also { if (it) i++ }
        fun sum(): Double {
            var a = product(); percent = false
            while (true) {
                val sign = if (eat('+')) 1 else if (eat('-')) -1 else return a
                val b = product()
                // "80 - 20%" è il 20% di 80.
                a += sign * if (percent) a * b else b
                percent = false
            }
        }
        private fun product(): Double {
            var a = power()
            while (true) {
                if (eat('*')) { a *= power(); percent = false } else if (eat('/')) { a /= power(); percent = false } else return a
            }
        }
        private fun power(): Double { val a = atom(); return if (eat('^')) { val b = power(); percent = false; a.pow(b) } else a }
        private fun atom(): Double {
            percent = false
            if (eat('-')) return -atom()
            val v = if (eat('(')) { val x = sum(); require(eat(')')); percent = false; x } else {
                val from = i; while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == ',')) i++
                requireNotNull(Brain.number(s.substring(from, i)))
            }
            if (eat('@')) return v / 100 * atom().also { percent = false }
            if (eat('%')) { percent = true; return v / 100 }
            return v
        }
    }
}

object Units {
    private class U(val kind: Char, val k: Double, val label: String)
    private val all = HashMap<String, U>().apply {
        fun u(kind: Char, k: Double, label: String, names: String) = names.split(' ').forEach { put(it, U(kind, k, label)) }
        u('l', 1000.0, "km", "km chilometro chilometri"); u('l', 1.0, "m", "m metro metri"); u('l', .01, "cm", "cm centimetro centimetri"); u('l', .001, "mm", "mm millimetro millimetri")
        u('l', 1609.344, "miglia", "miglio miglia mi mile miles"); u('l', .3048, "piedi", "piede piedi ft"); u('l', .0254, "pollici", "pollice pollici in inch"); u('l', .9144, "iarde", "iarda iarde yd")
        u('w', 1.0, "kg", "kg chilo chili"); u('w', .001, "g", "g grammo grammi"); u('w', .1, "etti", "etto etti"); u('w', .45359237, "libbre", "libbra libbre lb lbs"); u('w', .028349523, "once", "oncia once oz"); u('w', 1000.0, "t", "t tonnellata tonnellate")
        u('v', 1.0, "l", "l litro litri"); u('v', .001, "ml", "ml millilitro millilitri"); u('v', .01, "cl", "cl centilitro centilitri"); u('v', 3.785411784, "galloni", "gallone galloni gal"); u('v', .24, "tazze", "tazza tazze")
        u('s', 1.0, "km/h", "km/h kmh"); u('s', 1.609344, "mph", "mph"); u('s', 3.6, "m/s", "m/s"); u('s', 1.852, "nodi", "nodo nodi")
        // Nomi inglesi delle stesse misure.
        fun same(of: String, names: String) = names.split(' ').forEach { put(it, getValue(of)) }
        same("km", "kilometer kilometers kilometre kilometres"); same("m", "meter meters metre metres"); same("cm", "centimeter centimeters centimetre centimetres"); same("mm", "millimeter millimeters millimetre millimetres")
        same("ft", "foot feet"); same("in", "inches"); same("yd", "yard yards"); same("kg", "kilo kilos kilogram kilograms"); same("g", "gram grams"); same("lb", "pound pounds"); same("oz", "ounce ounces"); same("t", "ton tons tonne tonnes")
        same("l", "liter liters litre litres"); same("ml", "milliliter milliliters millilitre millilitres"); same("gal", "gallon gallons"); same("tazza", "cup cups"); same("nodi", "knot knots")
        u('t', 0.0, "°C", "c °c celsius"); u('t', 1.0, "°F", "f °f fahrenheit")
    }
    private val home = mapOf("miglia" to "km", "piedi" to "m", "pollici" to "cm", "iarde" to "m", "libbre" to "kg", "once" to "g", "galloni" to "l", "mph" to "km/h", "nodi" to "km/h", "°F" to "c")
    private val labels = mapOf("miglia" to "miles", "piedi" to "ft", "pollici" to "in", "iarde" to "yd", "etti" to "hg", "libbre" to "lb", "once" to "oz", "galloni" to "gal", "tazze" to "cups", "nodi" to "knots")
    // Solo in spagnolo: "pie" e "once" in altre lingue sono altre parole.
    private val spanish = HashMap<String, U>().apply {
        fun same(of: String, names: String) = names.split(' ').forEach { put(it, all.getValue(of)) }
        same("km", "kilometro kilometros"); same("m", "metros"); same("cm", "centimetro centimetros"); same("mm", "milimetro milimetros"); same("mi", "milla millas"); same("ft", "pie pies"); same("in", "pulgada pulgadas"); same("yd", "yarda yardas")
        same("g", "gramo gramos"); same("lb", "libra libras"); same("oz", "onza onzas"); same("t", "tonelada toneladas"); same("l", "litros"); same("ml", "mililitro mililitros"); same("cl", "centilitro centilitros"); same("gal", "galon galones"); same("tazza", "taza tazas"); same("nodi", "nudo nudos")
    }
    private val nombres = mapOf("miglia" to "millas", "piedi" to "pies", "pollici" to "pulgadas", "iarde" to "yardas", "etti" to "hg", "libbre" to "libras", "once" to "onzas", "galloni" to "galones", "tazze" to "tazas", "nodi" to "nudos")
    private fun unit(s: String) = (if (Brain.spanish) spanish[s] else null) ?: all[s]
    private val ask = Regex("^(-?[\\d.,]+)\\s*([a-z°/]+)(?:\\s+(?:in|a|to)\\s+([a-z°/]+))?$")

    fun convert(s: String): String? {
        val m = ask.find(s.replace("gradi ", "").replace("degrees ", "").trimEnd('?', ' ')) ?: return null
        val v = (if (m.groupValues[1].startsWith("-")) Brain.number(m.groupValues[1].drop(1))?.unaryMinus() else Brain.number(m.groupValues[1])) ?: return null
        val a = unit(m.groupValues[2]) ?: return null
        val b = unit(m.groupValues[3].ifEmpty { home[a.label] ?: return null }) ?: return null
        if (a.kind != b.kind || a === b) return null
        val r = if (a.kind == 't') { if (a.k == 0.0) v * 9 / 5 + 32 else (v - 32) * 5 / 9 } else v * a.k / b.k
        // Due decimali bastano, tranne per i valori piccoli.
        val shown = if (kotlin.math.abs(r) >= 1) BigDecimal(r).setScale(2, RoundingMode.HALF_UP).toDouble() else r
        return Brain.show(shown)?.let { "$it ${(if (Brain.english) labels else if (Brain.spanish) nombres else emptyMap())[b.label] ?: b.label}" }
    }
}

/** Umore di fondo, secondo l'ora e la batteria. [arg] è un numero o l'id di un altro testo. */
class Vibe(val mood: PipView.Mood, private val words: Int, private val arg: Int = 0) {
    /** Un saluto che dice già qualcosa: non si scambia con una battuta. */
    val fixed get() = words == R.string.hello_hungry || words == R.string.hello_feast || words == R.string.hello_charging
    fun hello(c: android.content.Context) = when (words) { R.string.hello_hungry -> c.tr(words, arg); R.string.hello_feast -> c.tr(words, c.tr(arg)); else -> c.tr(words) }
    companion object {
        fun asleep(hour: Int) = hour >= 23 || hour < 6
        fun of(hour: Int, battery: Int, charging: Boolean) = when {
            battery in 0..15 && !charging -> Vibe(PipView.Mood.WORRIED, R.string.hello_hungry, battery)
            asleep(hour) -> Vibe(PipView.Mood.SLEEPY, R.string.hello_asleep)
            charging && battery in 0..99 -> Vibe(PipView.Mood.CALM, R.string.hello_charging)
            hour < 12 -> Vibe(PipView.Mood.CALM, R.string.hello_morning)
            hour < 18 -> Vibe(PipView.Mood.CALM, R.string.hello_day)
            else -> Vibe(PipView.Mood.CALM, R.string.hello_evening)
        }
    }
}

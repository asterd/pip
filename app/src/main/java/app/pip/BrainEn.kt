package app.pip

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Le stesse capacità di [Brain], per le frasi scritte in inglese. */
object BrainEn {
    private fun low(s: String) = AppSearch.normalize(s.replace('’', '\''))

    fun answer(q: String, now: LocalDateTime): Answer? {
        val s = canon(q); if (s.isEmpty()) return null; val l = low(s)
        // I conti prima dei promemoria: in "12 divided by 2" quel "by 2" sembrerebbe un orario.
        return Orders.phrase(s, now) ?: action(l) ?: Brain.choices(s, Regex("^(?:choose|pick|decide)\\s+(?:between\\s+|from\\s+)?", RegexOption.IGNORE_CASE), Regex(",|\\s(?:or|and)\\s", RegexOption.IGNORE_CASE)) ?: today(l.trimEnd('?', ' '), now) ?: days(l, now) ?: (Units.convert(l.replace(Regex("^(?:convert|what is|what's) "), "")) ?: Calc.eval(l.removePrefix("calculate ")))?.let { Answer.Value(it) } ?: reminder(s, now)
    }

    // ---- Keywords ----

    private val lead = Regex("^(?:(?:please|can you)\\s+)?(?:set|start|make|create|add|new|put)\\s+(?:me\\s+)?(?:up\\s+)?(?:(?:an|a|the|my|new)\\s+)*(?=(?:timer|alarm|reminder|countdown)\\b|.+\\b(?:timer|countdown)\\b)")
    private val keys = listOf("timer", "remind", "reminder", "alarm")

    private fun canon(q: String): String {
        var s = q.trim()
        lead.find(low(s))?.let { s = s.substring(it.range.last + 1) }
        val first = low(s).takeWhile { it.isLetter() }
        if (first.length >= 5 && first !in keys) keys.firstOrNull { it[0] == first[0] && AppSearch.distance(first, it) == 1 }?.let { s = it + s.substring(first.length) }
        return s
    }

    private val light = Regex("(?:(?:turn|switch) (on|off) )?(?:the )?(?:flashlight|torch)(?: (on|off))?|(?:turn|switch) (?:the )?(?:flashlight|torch) (on|off)")
    private fun today(s: String, now: LocalDateTime): Answer? = when (s) {
        "what time is it", "what's the time", "current time" -> Answer.Value(Brain.clock(now.hour, now.minute))
        "what day is it", "what day is today", "what day is it today", "today's date", "what's the date", "what date is it" -> Answer.Value(names[now.dayOfWeek.value - 1] + ", " + MONTHS.split('|')[now.monthValue - 1].replaceFirstChar { it.uppercase() } + " ${now.dayOfMonth}")
        else -> null
    }
    private val dice = Regex("(?:(?:roll|throw) )?(?:(?:a|the|([1-6]|two|three|four|five|six)) )?(die|dice)")
    private val number = Regex("(?:a )?random number(?: (?:from|between) (\\d{1,6}) (?:to|and) (\\d{1,6}))?|number (?:from|between) (\\d{1,6}) (?:to|and) (\\d{1,6})")
    private val web = Regex("^(?:search(?: (?:for|google for|the web for))?|google|look up)\\s+(.+)$")
    private val map = Regex("^(?:navigate to|directions to|take me to|route to|navigate)\\s+(.+)$")
    private fun action(s: String): Answer.Do? {
        Orders.find(s)?.let { return it }
        light.matchEntire(s)?.let { m -> return Answer.Do(Answer.Kind.TORCH, m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()) }
        return when {
            s.matches(Regex("(?:pip )?(?:settings|options)")) -> Answer.Do(Answer.Kind.SETTINGS, if (s.startsWith("pip")) "pip" else "")
            s in setOf("habits", "my habits", "stats", "statistics") -> Answer.Do(Answer.Kind.HABITS)
            s in setOf("speed dial", "quick dial", "favorites", "favourites") -> Answer.Do(Answer.Kind.QUICK)
            s in setOf("help", "commands", "what can you do", "what can you do?", "what can i ask") -> Answer.Do(Answer.Kind.HELP)
            s in setOf("about", "about pip", "info", "version", "what's new") -> Answer.Do(Answer.Kind.ABOUT)
            s.matches(Regex("heads (?:or )?tails\\??|coin|coin (?:flip|toss)|(?:flip|toss) (?:a |the )?coin")) -> Answer.Do(Answer.Kind.COIN)
            else -> dice.matchEntire(s)?.let { m -> Answer.Do(Answer.Kind.DICE, m.groupValues[1].let { n -> (numbers[n]?.toInt() ?: n.toIntOrNull())?.toString().orEmpty() }) }
                ?: number.matchEntire(s)?.groupValues?.let { g -> Answer.Do(Answer.Kind.NUMBER, if (g[1].isNotEmpty()) g[1] + "-" + g[2] else if (g[3].isNotEmpty()) g[3] + "-" + g[4] else "1-100") } ?: web.find(s)?.let { Answer.Do(Answer.Kind.WEB, it.groupValues[1]) } ?: map.find(s)?.let { Answer.Do(Answer.Kind.MAP, it.groupValues[1]) }
        }
    }

    private val until = Regex("^(?:how many days (?:until|till|to)|how long (?:until|till)|days (?:until|till|to)) (.+?)\\??$")
    private val weekday = Regex("^what day (?:is|will be) (.+?)\\??$")
    private fun days(s: String, now: LocalDateTime): Answer? {
        val a = until.find(s); val b = weekday.find(s); val x = (a ?: b)?.groupValues?.get(1) ?: return null
        val today = now.toLocalDate()
        fun next(f: (Int) -> LocalDate) = f(today.year).let { if (it < today) f(today.year + 1) else it }
        val date = when (x.removeSuffix(" day").removeSuffix("'s")) {
            "christmas", "xmas" -> next { LocalDate.of(it, 12, 25) }; "new year" -> next { LocalDate.of(it, 1, 1) }; "halloween" -> next { LocalDate.of(it, 10, 31) }
            "easter" -> next { Outfit.easter(it) }; "valentine", "valentines" -> next { LocalDate.of(it, 2, 14) }
            "thanksgiving" -> next { LocalDate.of(it, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY)) }
            else -> day.matchEntire(x)?.let { date(it, now) } ?: return null
        }
        val n = ChronoUnit.DAYS.between(today, date)
        return Answer.Value(if (b != null) names[date.dayOfWeek.value - 1] else when (n) { 0L -> "It’s today!"; 1L -> "1 day"; else -> "$n days" })
    }

    // ---- Commands ----

    private val open = Regex("^(?:open|launch|start)\\s+(?:the\\s+)?(.+)$")
    private val jot = Regex("^(?:(?:write down|jot down|note down|take a note|make a note)(?:\\s+(?:that|of|to))?[\\s:]+|note(?: to self)?:\\s*)(.+)$")
    fun command(q: String): Brain.Command? {
        val s = low(canon(q))
        if (action(s) != null || trigger.containsMatchIn(s) || tail.containsMatchIn(s)) return null
        open.find(s)?.let { return Brain.Open(it.groupValues[1]) }
        return jot.find(low(q.trim()))?.let { Brain.Jot(q.trim().substring(it.groups[1]!!.range.first).replaceFirstChar { c -> c.uppercase() }) }
    }

    // ---- Reminders ----

    private val numbers = "zero one two three four five six seven eight nine ten eleven twelve".split(' ').withIndex().associate { it.value to it.index.toDouble() } +
        mapOf("a" to 1.0, "an" to 1.0, "fifteen" to 15.0, "twenty" to 20.0, "twenty-five" to 25.0, "thirty" to 30.0, "forty" to 40.0, "forty-five" to 45.0, "fifty" to 50.0, "ninety" to 90.0)
    private const val WORDS = "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|twenty-five|twenty|thirty|forty-five|forty|fifty|ninety"
    private const val UNIT = "(weeks?|days?|hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)"
    private const val PIECE = "(?:(\\d{1,4}(?:\\.\\d)?|$WORDS)[\\s-]*$UNIT|\\b(an?)\\s+(week|day|hour|minute|second))\\b"
    private const val SPAN = "(?:half an hour|(?:a )?quarter of an hour|$PIECE(?:\\s*(?:,|and)?\\s*(?:$PIECE|a half|a quarter))*)"
    private val span = Regex(SPAN); private val piece = Regex(PIECE)
    private val within = Regex("\\b(?:in|after)\\s+$SPAN")
    private val trigger = Regex("^(remind me|reminder|remind|alarm|wake me(?: up)?|timer|countdown)\\b[\\s:,]*")
    private val exact = Regex("\\b(?:(?:at|by|around|for)\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.?|p\\.m\\.?)(?![a-z])")
    private val past = Regex("\\b(?:(?:at|by|around|for)\\s+)?(half|a quarter|quarter|five|ten|twenty|\\d{1,2}) (past|to) (\\d{1,2}|$WORDS)\\b(?:\\s*(am|pm)\\b)?")
    private val clock = Regex("\\b(?:at|by|around)\\s+(\\d{1,2}|$WORDS)\\b(?:[:.](\\d{2})\\b)?(?:\\s*o'?clock)?")
    private val digital = Regex("\\b(?:for\\s+)?(\\d{1,2}):(\\d{2})\\b")
    private val noon = Regex("\\b(?:(?:at|by|around)\\s+)?(noon|midday|midnight)\\b")
    private val period = Regex("\\b(?:(?:in the|this|at)\\s+)?(morning|afternoon|evening|night)\\b")
    private const val MONTHS = "january|february|march|april|may|june|july|august|september|october|november|december"
    private const val DAYS = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
    private val day = Regex("\\b(?:(?:on|by)\\s+)?(?:(today|tonight|tomorrow|(?:the )?day after tomorrow)|(?:this\\s+|next\\s+)?($DAYS)|(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?($MONTHS)|($MONTHS)\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?)\\b")
    private const val JOINTS = "to|that|about|for|of"

    private fun seconds(s: String): Long {
        val all = piece.findAll(s).toList()
        if (s.contains("half an hour")) return 1800; if (s.contains("quarter of")) return 900
        var total = 0.0; var last = 0.0
        for (m in all) {
            val n = m.groupValues[1].ifEmpty { m.groupValues[3] }; val u = m.groupValues[2].ifEmpty { m.groupValues[4] }
            last = when (u[0]) { 'w' -> 604800.0; 'd' -> 86400.0; 'h' -> 3600.0; 'm' -> 60.0; else -> 1.0 }
            total += (numbers[n] ?: n.toDouble()) * last
        }
        if (s.endsWith("a half")) total += last / 2 else if (s.endsWith("a quarter")) total += last / 4
        return total.toLong()
    }

    private val monthly = Regex("\\b(?:every month on the (\\d{1,2})(?:st|nd|rd|th)?|(?:on )?the (\\d{1,2})(?:st|nd|rd|th)? of (?:every|each) month)\\b")
    private val each = Regex("\\b(?:(?:every|each) (day|morning|afternoon|evening|night|week|month|weekday|$DAYS)|(daily|weekly|monthly)|on (weekdays))\\b")
    private fun repeated(q: String, now: LocalDateTime): Answer.Remind? {
        val s = low(q); val t = trigger.find(s)?.takeIf { it.groupValues[1] != "timer" && it.groupValues[1] != "countdown" } ?: return null
        val m = monthly.find(s); val e = if (m == null) each.find(s, t.range.last + 1) ?: return null else null
        if (m != null) return Brain.repeat(q, m.range, "on " + (Brain.monthDay((m.groupValues[1] + m.groupValues[2]).toInt(), now)?.let { "${it.dayOfMonth} ${MONTHS.split('|')[it.monthValue - 1]}" } ?: return null), Every.MONTH, now, ::reminder)
        val w = e!!.groupValues.drop(1).first { it.isNotEmpty() }; val first = if (day.find(s.removeRange(e.range)) == null) "tomorrow" else ""
        return when (w) {
            "weekday", "weekdays" -> Brain.repeat(q, e.range, "tomorrow", Every.WORKDAYS, now, ::reminder)
            "week", "weekly" -> Brain.repeat(q, e.range, first, Every.WEEK, now, ::reminder); "month", "monthly" -> Brain.repeat(q, e.range, first, Every.MONTH, now, ::reminder)
            "day", "daily" -> Brain.repeat(q, e.range, "tomorrow", Every.DAY, now, ::reminder)
            "morning", "afternoon", "evening", "night" -> Brain.repeat(q, e.range, "tomorrow $w", Every.DAY, now, ::reminder)
            else -> Brain.repeat(q, e.range, "on $w", Every.WEEK, now, ::reminder)
        }
    }

    private fun reminder(q: String, now: LocalDateTime): Answer? {
        repeated(q, now)?.let { return it }
        val s = low(q); val t = trigger.find(s); val word = t?.groupValues?.get(1); val from = t?.range?.last?.plus(1) ?: 0
        if (word == "timer" || word == "countdown") return timer(q, s, from, now)
        tail.find(s)?.let { m ->
            // "10 minute pasta timer" e "pasta timer 8 min": 1 e 10 sono durata e nome nella prima forma, 12 e 11 nella seconda.
            val time = (m.groups[1] ?: m.groups[12])!!.value; val name = (m.groups[10] ?: m.groups[11])!!.range
            return timer("timer $time ${q.substring(name)}", "timer $time ${s.substring(name)}", 6, now)
        }
        val alarm = word == "alarm" || word?.startsWith("wake") == true
        if (alarm) {
            if (from >= s.length) return Answer.Pick(false, listOf(6 to 30, 7 to 0, 7 to 30, 8 to 0, 8 to 30, 9 to 0).map { (h, m) ->
                val at = now.toLocalDate().atTime(h, m).let { if (it > now) it else it.plusDays(1) }
                Brain.clock(h, m) to Answer.Remind(at, "Alarm", false, true, true)
            })
            // "alarm 7", "alarm for 7:30", "alarm tomorrow 6".
            if (listOf(exact, past, clock, noon).none { it.containsMatchIn(s) }) Regex("(?:\\bfor\\s+)?(\\d{1,2}(?:[:.]\\d{2})?)$").find(s)?.let { m -> if (m.range.first >= from) return reminder(q.substring(0, m.range.first) + "at " + m.groupValues[1], now) }
        }
        if (t == null && span.matches(s) && !s.contains(Regex("day|week"))) return seconds(s).takeIf { it in 1..86400L * 7 }?.let { Answer.Remind(now.plusSeconds(it), "Timer", true, true) }
        val name = if (alarm) "Alarm" else "Reminder"
        within.find(s, from)?.let { m ->
            val sec = seconds(m.value); if (sec !in 1..86400L * 366) return null
            val text = Brain.rest(q, from, listOf(m.range), JOINTS)
            if (t == null && text.isEmpty()) return null
            return Answer.Remind(now.plusSeconds(sec), text.ifEmpty { name }, false, t != null, alarm)
        }

        val e = exact.find(s, from); val h = if (e == null) past.find(s, from) else null; val c = if (e == null && h == null) clock.find(s, from) else null
        val g = if (e == null && h == null && c == null) digital.find(s, from) else null; val n = if (e == null && h == null && c == null && g == null) noon.find(s, from) else null
        val d = day.find(s, from); val timed = listOf(e, h, c, g, n).any { it != null }
        val p = if (timed || d != null) period.find(s, from) else null
        val text = Brain.rest(q, from, listOfNotNull(e, h, c, g, n, d, p).map { it.range }, JOINTS)
        if (!timed && d == null) return if (t == null || alarm || text.isEmpty()) null else Answer.When(text, Brain.choices(text, now))
        if (t == null && text.isEmpty()) return null
        val date = if (d != null) date(d, now) ?: return null else null

        fun num(x: String) = x.toIntOrNull() ?: numbers[x]?.toInt() ?: 99
        val part = p?.groupValues?.get(1)?.let { w -> Brain.Part.entries.first { it.en == w } } ?: if (d?.groupValues?.get(1) == "tonight") Brain.Part.EVENING else null
        var minute = 0; var sure = false
        val hour = when {
            n != null -> if (n.groupValues[1] == "midnight") 24 else 12
            e != null -> { minute = e.groupValues[2].toIntOrNull() ?: 0; sure = true; half(num(e.groupValues[1]), e.groupValues[3]) }
            h != null -> {
                val k = when (val x = h.groupValues[1]) { "half" -> 30; "quarter", "a quarter" -> 15; else -> num(x) }; val base = num(h.groupValues[3])
                val to = h.groupValues[2] == "to"; minute = if (to) 60 - k else k; val at = if (to) (base + 10) % 12 + 1 else base
                if (h.groupValues[4].isNotEmpty()) { sure = true; half(at, h.groupValues[4]) } else at
            }
            c != null || g != null -> (c ?: g)!!.let { minute = it.groupValues[2].toIntOrNull() ?: 0; num(it.groupValues[1]) }
            else -> when (part) { Brain.Part.AFTERNOON -> 15; Brain.Part.EVENING -> 20; Brain.Part.NIGHT -> 23; else -> 9 }
        }
        if (hour > 24 || minute > 59) return null
        // Mattina e pomeriggio già decisi: la parte del giorno non deve spostare di nuovo l'ora.
        val at = Brain.resolve(now, date, d?.groupValues?.get(2).orEmpty().isNotEmpty(), d?.groupValues?.get(1) == "tonight" && sure, hour, minute, sure || hour >= 12 || !timed || alarm, if (sure) null else part) ?: return null
        return Answer.Remind(at, text.ifEmpty { name }, false, t != null, alarm)
    }
    private fun half(h: Int, x: String) = if (h > 12) if (x[0] == 'p' && h < 24) h else 99 else h % 12 + if (x[0] == 'p') 12 else 0

    private val tail = Regex("^(?:($SPAN) ((?:[^\\d]+ )?)timer|(.+) timer ($SPAN|\\d{1,3}))$")
    private val bare = Regex("(?<![\\d:])(\\d{1,3})(?::(\\d{2}))?(?![\\d:])|\\b($WORDS)\\b")

    private fun timer(q0: String, s0: String, from: Int, now: LocalDateTime): Answer? {
        fun marks(x: String) = x.replace(Regex("(\\d) ?(?:''|\"|”)"), "$1 sec").replace(Regex("(\\d) ?['’](?!\\p{L})"), "$1 min")
            .replace(Regex("(\\bhours?|\\d ?h) ?(?:and )?(\\d{1,2})\\b(?! ?(?:min|sec|m\\b|s\\b))", RegexOption.IGNORE_CASE), "$1 $2 min")
        val q = marks(q0); val s = low(q); val m = span.find(s, from) ?: bare.find(s, from)
        if (m == null) {
            val label = Brain.rest(q, from, emptyList(), JOINTS).ifEmpty { "Timer" }
            return Answer.Pick(true, listOf(1, 3, 5, 10, 15, 30).map { "$it min" to Answer.Remind(now.plusMinutes(it.toLong()), label, true, true) })
        }
        val sec = if (span.matches(m.value)) seconds(m.value) else m.groupValues[3].let { w -> if (w.isNotEmpty()) (numbers[w]!! * 60).toLong() else m.groupValues[1].toLong() * 60 + (m.groupValues[2].toLongOrNull() ?: 0) }
        if (sec !in 1..86400L * 7) return null
        return Answer.Remind(now.plusSeconds(sec), Brain.rest(q, from, listOf(m.range), JOINTS).ifEmpty { "Timer" }, true, true)
    }

    private fun date(m: MatchResult, now: LocalDateTime): LocalDate? {
        val today = now.toLocalDate(); val g = m.groupValues
        return when {
            g[1].isNotEmpty() -> if (g[1].endsWith("after tomorrow")) today.plusDays(2) else if (g[1] == "tomorrow") today.plusDays(1) else today
            g[2].isNotEmpty() -> today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(DAYS.split('|').indexOf(g[2]) + 1)))
            else -> try {
                val x = LocalDate.of(today.year, MONTHS.split('|').indexOf(g[4] + g[5]) + 1, (g[3] + g[6]).toInt()); if (x < today) x.plusYears(1) else x
            } catch (e: DateTimeException) { null }
        }
    }

    private val names = DAYS.split('|').map { it.replaceFirstChar { c -> c.uppercase() } }
    fun describe(at: LocalDateTime, now: LocalDateTime): String {
        val hm = Brain.clock(at.hour, at.minute); val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate()); val near = ChronoUnit.SECONDS.between(now, at)
        return when {
            at < now -> "Was due at $hm"
            near < 60 -> "In $near s"
            near < 3570 -> "In ${(near + 30) / 60} min, at $hm"
            days == 0L -> "Today at $hm"
            days == 1L -> "Tomorrow at $hm"
            days < 7 -> "${names[at.dayOfWeek.value - 1]} at $hm"
            else -> "${MONTHS.split('|')[at.monthValue - 1].replaceFirstChar { it.uppercase() }} ${at.dayOfMonth} at $hm"
        }
    }

    /** Operazioni a parole: "12 divided by 4" → "12 / 4". */
    fun sums(s: String) = s.replace(Regex("^(?:what is|what's|how much is) "), "").replace(Regex("\\bdivided by\\b"), "/").replace(Regex("\\b(?:times|multiplied by)\\b"), "*")
        .replace(Regex("\\bplus\\b"), "+").replace(Regex("\\bminus\\b"), "-")

    private val spoken = Regex("\\b(at|for) ($WORDS)\\b(?! ?(?:min|hour|sec|day|week|people))", RegexOption.IGNORE_CASE)
    fun clean(s: String) = s.trim().trimEnd('?', '!').replace(Regex("\\b([ap])\\.\\s?m\\b\\.?", RegexOption.IGNORE_CASE), "$1m").trimEnd('.')
        .replace(Regex("(\\d) ?per ?cent", RegexOption.IGNORE_CASE), "$1%").replace(spoken) { "${it.groupValues[1]} ${numbers[it.groupValues[2].lowercase()]!!.toInt()}" }
}

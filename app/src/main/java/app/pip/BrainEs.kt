package app.pip

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Le stesse capacità di [Brain], per le frasi scritte in spagnolo. Le regole leggono il testo senza accenti: "mañana" è "manana". */
object BrainEs {
    private fun low(s: String) = AppSearch.normalize(s.replace('’', '\''))

    private val manners = Regex("^[¿¡\\s]*(?:(?:oye|hola|hey|ey|ok)[\\s,]+pip\\b[\\s,:]*|pip[,:]\\s*)?[¿¡\\s]*(?:por favor[\\s,]+)?[¿¡\\s]*|[\\s,]+por favor[\\s.!?]*$", RegexOption.IGNORE_CASE)
    /** Toglie i modi di dire attorno al comando, e i segni che in spagnolo aprono domande ed esclamazioni. */
    fun plain(q: String) = q.trim().replace(manners, "").trim().let { if (q.contains('¿') || q.contains('¡')) it.trimEnd('?', '!', ' ') else it }

    fun answer(q: String, now: LocalDateTime): Answer? {
        val s = canon(q); if (s.isEmpty()) return null; val l = low(s)
        // I conti prima dei promemoria: in "20 para las 9" e "12 entre 2" i numeri dicono cose diverse.
        return Orders.phrase(s, now) ?: action(l) ?: Brain.choices(s, Regex("^(?:elige|escoge|decide|elegir|escoger)\\s+(?:entre\\s+)?", RegexOption.IGNORE_CASE), Regex(",|\\s(?:o|u|y|e)\\s", RegexOption.IGNORE_CASE)) ?: today(l.trimEnd('?', '!', ' '), now) ?: days(l, now) ?: (Units.convert(measures(l)) ?: Calc.eval(sums(l)))?.let { Answer.Value(it) } ?: reminder(s, now)
    }

    /** Un comando appena iniziato, come in [Brain.prompt]. */
    fun prompt(s: String): Int? = when (s) {
        "recuerdame", "recuerdame que", "recordatorio" -> R.string.need_remind
        "anota", "apunta", "nota", "nota:" -> R.string.need_note
        "elige", "elige entre", "escoge", "escoge entre" -> R.string.need_choice
        "busca", "buscar", "busca en internet" -> R.string.need_search
        "llevame", "llevame a", "como llegar", "como llegar a", "indicaciones" -> R.string.need_place
        else -> null
    }

    // ---- Parole chiave ----

    private const val TIMER = "temporizador|timer|cuenta atras|cuenta regresiva"
    private const val ALARM = "alarma|despertador|despiertame|despertame|despertarme|me despiertas"
    private const val REMIND = "recuerdamelo|recuerdame|recordamelo|recordame|recordarme|me recuerdas|recuerda|recordatorio|avisame|avisarme|me avisas"
    private val lead = Regex("^(?:(?:puedes|podrias|quiero|necesito)\\s+)?(?:(?:pon(?:me|er|erme|ga|gas)?|crea(?:me|r)?|inicia(?:r)?|empieza|programa(?:me|r)?|activa(?:r)?|configura(?:r)?|anade|agrega(?:r)?|haz(?:me)?|nuev[oa])\\s+)?(?:(?:un|una|el|la|mi|otro|otra|nuev[oa])\\s+){0,2}(?=(?:$TIMER|alarma|despertador|recordatorio|recordarme|avisarme|despertarme)\\b)")
    private val keys = listOf("temporizador", "timer", "recuerdame", "recuerdamelo", "recordatorio", "alarma", "despertador", "despiertame", "avisame")
    private val trigger = Regex("^($REMIND|$ALARM|$TIMER)\\b[\\s:,]*")

    private fun canon(q: String): String {
        var s = q.trim()
        lead.find(low(s))?.let { s = s.substring(it.range.last + 1) }
        val l = low(s); val first = l.takeWhile { it.isLetter() }
        if (first.length >= 5 && !trigger.containsMatchIn(l)) keys.firstOrNull { it[0] == first[0] && AppSearch.distance(first, it) == 1 }?.let { s = it + s.substring(first.length) }
        return s
    }

    private val light = Regex("(?:(enciende|encender|prende|prender|activa|pon|apaga|apagar|desactiva|quita) )?(?:la )?(?:linterna|flash)|(enciende|prende|apaga) la luz")
    private fun today(s: String, now: LocalDateTime): Answer? = when (s) {
        "que hora es", "que horas son", "la hora", "dime la hora", "hora actual" -> Answer.Value(Brain.clock(now.hour, now.minute))
        "que dia es", "que dia es hoy", "hoy que dia es", "que fecha es", "que fecha es hoy", "fecha de hoy", "a que dia estamos", "en que dia estamos", "a cuanto estamos" -> Answer.Value(names[now.dayOfWeek.value - 1].replaceFirstChar { it.uppercase() } + ", ${now.dayOfMonth} de ${MONTHS.split('|')[now.monthValue - 1]}")
        else -> null
    }
    private val dice = Regex("(?:(?:lanza|tira|echa) )?(?:(?:el|un|los|unos|([1-6]|dos|tres|cuatro|cinco|seis)) )?dado(s?)")
    private val number = Regex("(?:(?:dame|dime|elige) )?(?:un )?numero (?:(?:al azar|aleatorio)|(?:(?:al azar|aleatorio) )?(?:del?|entre(?: el)?) (\\d{1,6}) (?:al?|y(?: el)?) (\\d{1,6}))")
    private val web = Regex("^(?:busca(?:r|me)?|googlea)\\s+(?:en (?:google|internet|la web)\\s+)?(?!en (?:google|internet|la web)$)(.+)$")
    private val map = Regex("^(?:llevame|navega|como llegar|como llego|como se llega|indicaciones|ruta(?= (?:a|al|hasta|hacia)\\b))\\s+(?:(?:hasta|hacia|para|al|a|en)\\s+)?(?!(?:hasta|hacia|para|al|a|en)$)(.+?)\\??$")
    private fun action(s: String): Answer.Do? {
        Orders.find(s)?.let { return it }
        light.matchEntire(s)?.let { m -> val w = m.groupValues[1] + m.groupValues[2]; return Answer.Do(Answer.Kind.TORCH, if (w.isEmpty()) "" else if (w.startsWith("apag") || w == "desactiva" || w == "quita") "off" else "on") }
        return when {
            s.matches(Regex("(?:ajustes|configuracion|opciones)(?: (?:de )?pip)?")) -> Answer.Do(Answer.Kind.SETTINGS, if (s.endsWith("pip")) "pip" else "")
            s in setOf("habitos", "mis habitos", "estadisticas") -> Answer.Do(Answer.Kind.HABITS)
            s in setOf("marcacion rapida", "marcado rapido", "numeros rapidos", "contactos rapidos", "llamadas rapidas") -> Answer.Do(Answer.Kind.QUICK)
            s.trimEnd('?') in setOf("ayuda", "comandos", "que puedes hacer", "que sabes hacer", "que puedo pedir", "que puedo pedirte") -> Answer.Do(Answer.Kind.HELP)
            s in setOf("info", "informacion", "informacion de pip", "acerca de", "acerca de pip", "version", "novedades") -> Answer.Do(Answer.Kind.ABOUT)
            // Ogni paese ha le sue facce della moneta.
            s.matches(Regex("(?:cara (?:o )?(?:cruz|sello|ceca)|cruz o cara|aguila o sol|moneda|(?:(?:lanza|tira|echa) )?(?:una |la )moneda|(?:lanza|tira) moneda|echa un volado)\\??")) -> Answer.Do(Answer.Kind.COIN)
            else -> dice.matchEntire(s)?.let { m -> Answer.Do(Answer.Kind.DICE, m.groupValues[1].let { n -> (numbers[n]?.toInt() ?: n.toIntOrNull())?.toString() ?: if (m.groupValues[2].isNotEmpty()) "2" else "" }) } ?: Brain.between(number.matchEntire(s))
                ?: web.find(s)?.let { Answer.Do(Answer.Kind.WEB, it.groupValues[1]) } ?: map.find(s)?.let { Answer.Do(Answer.Kind.MAP, it.groupValues[1]) }
        }
    }

    private val until = Regex("^(?:cuantos dias (?:(?:faltan|quedan) )?(?:para|hasta|a)|cuanto (?:falta|queda) (?:para|hasta)|dias (?:para|hasta)|faltan para) (.+?)\\??$")
    private val weekday = Regex("^(?:en )?que dia (?:de la semana )?(?:es|sera|cae|caera) (.+?)\\??$")
    private fun days(s: String, now: LocalDateTime): Answer? {
        val a = until.find(s); val b = weekday.find(s); val x = (a ?: b)?.groupValues?.get(1) ?: return null
        val today = now.toLocalDate()
        fun next(f: (Int) -> LocalDate) = f(today.year).let { if (it < today) f(today.year + 1) else it }
        val date = when (x.replace(Regex("^(?:(?:el|la) )?(?:(?:dia|domingo) de )?(?:los )?"), "")) {
            "navidad" -> next { LocalDate.of(it, 12, 25) }; "nochebuena" -> next { LocalDate.of(it, 12, 24) }; "nochevieja", "fin de ano" -> next { LocalDate.of(it, 12, 31) }
            "ano nuevo" -> next { LocalDate.of(it, 1, 1) }; "reyes", "reyes magos" -> next { LocalDate.of(it, 1, 6) }; "pascua", "pascuas" -> next { Outfit.easter(it) }
            "halloween" -> next { LocalDate.of(it, 10, 31) }; "muertos" -> next { LocalDate.of(it, 11, 2) }; "san valentin" -> next { LocalDate.of(it, 2, 14) }
            else -> day.matchEntire(x)?.let { date(it, now) } ?: return null
        }
        val n = ChronoUnit.DAYS.between(today, date)
        return Answer.Value(if (b != null) names[date.dayOfWeek.value - 1].replaceFirstChar { it.uppercase() } else when (n) { 0L -> "¡Es hoy!"; 1L -> "1 día"; else -> "$n días" })
    }

    // ---- Comandi ----

    private val open = Regex("^(?:abre|abrir|abreme|inicia|ejecuta|lanza)\\s+(?:(?:el|la|los|las)\\s+)?(?:(?:app|aplicacion) de\\s+)?(.+)$")
    // "Apunta cena en el calendario" è un evento, non una nota.
    private val jot = Regex("^(?!.*\\b(?:al|en el|en mi) calendario\\b)(?:(?:anota|apunta)(?:me)?(?:\\s+que)?[\\s:]+|toma nota(?:\\s+(?:de que|de|que))?[\\s:]+|nota:\\s*)(.+)$")
    fun command(q: String): Brain.Command? {
        val s = low(canon(q))
        if (action(s) != null || trigger.containsMatchIn(s) || tail.containsMatchIn(s)) return null
        open.find(s)?.let { return Brain.Open(it.groupValues[1]) }
        return jot.find(low(q.trim()))?.let { Brain.Jot(q.trim().substring(it.groups[1]!!.range.first).replaceFirstChar { c -> c.uppercase() }) }
    }

    // ---- Promemoria ----

    /** Da zero a novantanove, come si scrivono: "veintidos", "cuarenta y cinco". */
    private val numbers: Map<String, Double> = buildMap {
        "cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciseis diecisiete dieciocho diecinueve veinte veintiuno veintidos veintitres veinticuatro veinticinco veintiseis veintisiete veintiocho veintinueve".split(' ').forEachIndexed { i, w -> put(w, i.toDouble()) }
        val ones = "uno dos tres cuatro cinco seis siete ocho nueve".split(' ')
        "treinta cuarenta cincuenta sesenta setenta ochenta noventa".split(' ').forEachIndexed { i, w -> val t = 30.0 + i * 10; put(w, t); ones.forEachIndexed { k, o -> put("$w y $o", t + k + 1) } }
        put("un", 1.0); put("una", 1.0)
    }
    /** Il valore di un numero scritto in cifre o a parole. */
    fun value(s: String): Int? = s.toIntOrNull() ?: numbers[s]?.toInt()
    private val WORDS = (numbers.keys - setOf("cero", "uno", "un", "una")).sortedByDescending { it.length }.joinToString("|")
    private val HOURS = numbers.keys.filter { numbers.getValue(it) in 1.0..24.0 && it != "un" && it != "uno" }.sortedByDescending { it.length }.joinToString("|")
    private const val UNIT = "(semanas?|dias?|horas?|hrs?|hs|h|minutos?|mins?|m|segundos?|segs?|s)"
    private val PIECE = "\\b(\\d{1,4}(?:[.,]\\d)?|$WORDS|un|una)\\s*$UNIT\\b"
    private val SPAN = "(?:media\\s+hora|(?:(?:un|tres)\\s+)?cuartos?\\s+de\\s+hora|(?:una\\s+)?hora\\s+y\\s+(?:media|cuarto)|$PIECE(?:\\s*(?:,|\\by\\b)?\\s*$PIECE|\\s+y\\s+(?:medi[ao]|(?:un\\s+)?cuarto)\\b)*)"
    private val span = Regex(SPAN); private val piece = Regex(PIECE)
    private val within = Regex("\\b(?:en|dentro\\s+de|de\\s+aqui\\s+a)\\s+$SPAN")

    private const val AT = "(?:(?:a\\s+eso\\s+de|a\\s+partir\\s+de|antes\\s+de|sobre|hacia|para|a)\\s+las?)"
    /** Mattina, pomeriggio o sera detti insieme all'ora: tre gruppi, uno solo pieno. */
    private const val SIDE = "(?:\\s*(?:(?:de|por|en|a)\\s+la\\s+(manana|tarde|noche|madrugada)\\b|del\\s+(mediodia)\\b|\\b([ap])\\.?\\s?m\\b\\.?))?"
    private const val PAST = "(media|cuarto|\\d{1,2}|cinco|diez|quince|veinte|veinticinco|treinta(?: y cinco)?|cuarenta(?: y cinco)?|cincuenta(?: y cinco)?)"
    private val exact = Regex("\\b(?:$AT\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*([ap])\\.?\\s?m\\b\\.?")
    /** "Un cuarto para las 9", come si dice in America Latina. */
    private val short = Regex("\\b(?:a\\s+)?(?:(?:un\\s+)?(cuarto)|(5|10|20|25|cinco|diez|veinte|veinticinco)(?:\\s+minutos)?)\\s+para\\s+las?\\s+(\\d{1,2}|$HOURS)\\b$SIDE")
    private val clock = Regex("\\b$AT\\s+(\\d{1,2}|$HOURS)(?:[:.h](\\d{2})\\b|\\s*(?:horas|hrs|hs|h)\\b|\\b)(?:\\s+y\\s+$PAST\\b|\\s+menos\\s+$PAST\\b)?(?:\\s+minutos\\b)?(?:\\s+en\\s+punto\\b)?$SIDE")
    private val digital = Regex("\\b(\\d{1,2}):(\\d{2})\\b$SIDE")
    private val noon = Regex("\\b(?:(?:al?|para\\s+el|para\\s+la|hacia\\s+el)\\s+(?:la\\s+)?)?(mediodia|medianoche)\\b")
    private const val MONTHS = "enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|octubre|noviembre|diciembre"
    private const val DAYS = "lunes|martes|miercoles|jueves|viernes|sabado|domingo"
    // "Llego tarde" non è un'ora: da sola, "tarde" vale solo subito dopo un giorno.
    private val period = Regex("\\b(?:(?:de|por|en|a)\\s+la|esta)\\s+(manana|tarde|noche|madrugada)\\b|(?<=\\b(?:hoy|manana|$DAYS) )(tarde|noche)\\b")
    // "Mañana" è domani, ma dopo "la" è il mattino.
    private val day = Regex("\\b(?:(?:para|de|desde)\\s+)?(?:(hoy|esta\\s+(?:noche|tarde|manana)|pasado\\s+manana|(?<!\\bla )manana)|(?:(?:el|del|este)\\s+)?(?:proximo\\s+)?($DAYS)(?:\\s+(?:que\\s+viene|proximo))?|(?:(?:el|del)\\s+)?(?:dia\\s+)?(\\d{1,2}|primero|uno)[º°]?\\s+(?:de\\s+)?($MONTHS|setiembre)(?:\\s+del?\\s+(\\d{4}))?|(?:el|del)\\s+(?:dia\\s+)?(\\d{1,2})/(\\d{1,2})|(?:el|del)\\s+dia\\s+(\\d{1,2}))\\b")
    private const val JOINTS = "que|de|para|por"
    private val dangling = Regex("(?:\\s+(?:de|del|para|por|el|la|a))+$", RegexOption.IGNORE_CASE)
    private fun rest(q: String, from: Int, cuts: List<IntRange>) = Brain.rest(q, from, cuts, JOINTS).replace(dangling, "")

    private fun seconds(s: String): Long {
        if (s.contains(Regex("media\\s+hora"))) return 1800
        if (s.contains(Regex("de\\s+hora"))) return if (s.contains("tres")) 2700 else 900
        var total = 0.0; var last = 3600.0; var any = false
        for (m in piece.findAll(s)) {
            val u = m.groupValues[2]; last = when { u.startsWith("sem") -> 604800.0; u[0] == 'd' -> 86400.0; u[0] == 'h' -> 3600.0; u[0] == 'm' -> 60.0; else -> 1.0 }
            total += (numbers[m.groupValues[1]] ?: m.groupValues[1].replace(',', '.').toDouble()) * last; any = true
        }
        // "Hora y media", senza numero davanti.
        if (!any) total = 3600.0
        if (s.contains(Regex("\\by\\s+medi[ao]$"))) total += last / 2 else if (s.endsWith("cuarto")) total += last / 4
        return total.toLong()
    }

    private const val EACH = "lunes|martes|miercoles|jueves|viernes|sabados?|domingos?"
    private const val WORK = "dias?\\s+(?:laborables?|laborales?|habil(?:es)?)"
    private val monthly = Regex("\\b(?:(?:el\\s+)?(?:dia\\s+)?(\\d{1,2})\\s+de\\s+cada\\s+mes|(?:cada\\s+mes|todos\\s+los\\s+meses),?\\s+el\\s+(?:dia\\s+)?(\\d{1,2})(?!\\s+(?:de\\s+)?(?:$MONTHS)|/))\\b")
    private val each = Regex("\\b(?:($WORK\\b|(?:los|todos\\s+los|cada)\\s+$WORK|entre\\s+semana|del?\\s+lunes\\s+a\\s+viernes)|(?:cada|todos\\s+los|todas\\s+las)\\s+(dias?|mananas?|tardes?|noches?|semanas?|mes(?:es)?|$EACH)|los\\s+($EACH)|(a\\s+diario|diariamente|semanalmente|mensualmente))\\b")
    private fun repeated(q: String, now: LocalDateTime): Answer.Remind? {
        val s = low(q); val t = trigger.find(s)?.takeIf { !it.groupValues[1].matches(Regex(TIMER)) } ?: return null
        val m = monthly.find(s); val e = if (m == null) each.find(s, t.range.last + 1) ?: return null else null
        if (m != null) return Brain.repeat(q, m.range, "el " + (Brain.monthDay((m.groupValues[1] + m.groupValues[2]).toInt(), now)?.let { "${it.dayOfMonth} de ${MONTHS.split('|')[it.monthValue - 1]}" } ?: return null), Every.MONTH, now, ::reminder)
        val w = e!!.groupValues.drop(2).firstOrNull { it.isNotEmpty() }; val first = if (day.find(s.removeRange(e.range)) == null) "mañana" else ""
        return when {
            w == null -> Brain.repeat(q, e.range, "mañana", Every.WORKDAYS, now, ::reminder)
            w.startsWith("semana") -> Brain.repeat(q, e.range, first, Every.WEEK, now, ::reminder); w.startsWith("mes") || w.startsWith("mens") -> Brain.repeat(q, e.range, first, Every.MONTH, now, ::reminder)
            w.startsWith("dia") || w.startsWith("a ") || w.startsWith("a\t") -> Brain.repeat(q, e.range, "mañana", Every.DAY, now, ::reminder)
            w.trimEnd('s') in setOf("manana", "tarde", "noche") -> Brain.repeat(q, e.range, "mañana por la ${w.trimEnd('s').replace("manana", "mañana")}", Every.DAY, now, ::reminder)
            else -> Brain.repeat(q, e.range, "el " + if (w.startsWith("sab") || w.startsWith("dom")) w.trimEnd('s') else w, Every.WEEK, now, ::reminder)
        }
    }

    private val loose = Regex("(?<=[\\s:,])(?:(?:a|para)\\s+)?(\\d{1,2}(?:[:.]\\d{2})?(?:\\s+(?:y|menos)\\s+$PAST)?$SIDE)$")
    private fun reminder(q: String, now: LocalDateTime): Answer? {
        repeated(q, now)?.let { return it }
        val s = low(q); val t = trigger.find(s); val word = t?.groupValues?.get(1); val from = t?.range?.last?.plus(1) ?: 0
        if (word != null && word.matches(Regex(TIMER))) return timer(q, s, from, now)
        tail.find(s)?.let { return timer("timer " + it.groupValues[1], "timer " + it.groupValues[1], 6, now) }
        val alarm = word != null && word.matches(Regex(ALARM))
        if (alarm) {
            if (from >= s.length) return Answer.Pick(false, listOf(6 to 30, 7 to 0, 7 to 30, 8 to 0, 8 to 30, 9 to 0).map { (h, m) ->
                val at = now.toLocalDate().atTime(h, m).let { if (it > now) it else it.plusDays(1) }
                Brain.clock(h, m) to Answer.Remind(at, "Alarma", false, true, true)
            })
            // "Alarma 7:30", "alarma mañana 6", "alarma 7 de la tarde".
            if (listOf(exact, short, clock, noon, within).none { it.containsMatchIn(s) }) loose.find(s, from - 1)?.let { m -> return reminder(q.substring(0, m.range.first) + "a las " + q.substring(m.groups[1]!!.range), now) }
        }
        if (t == null && span.matches(s) && !s.contains(Regex("dia|semana"))) return seconds(s).takeIf { it in 1..86400L * 7 }?.let { Answer.Remind(now.plusSeconds(it), "Temporizador", true, true) }
        val name = if (alarm) "Alarma" else "Recordatorio"
        within.find(s, from)?.let { m ->
            val sec = seconds(m.value); if (sec !in 1..86400L * 366) return null
            val text = rest(q, from, listOf(m.range))
            if (t == null && text.isEmpty()) return null
            return Answer.Remind(now.plusSeconds(sec), text.ifEmpty { name }, false, t != null, alarm)
        }

        val e = exact.find(s, from); val h = if (e == null) short.find(s, from) else null; val c = if (e == null && h == null) clock.find(s, from) else null
        val g = if (e == null && h == null && c == null) digital.find(s, from) else null; val n = if (e == null && h == null && c == null && g == null) noon.find(s, from) else null
        val d = day.find(s, from); val timed = listOf(e, h, c, g, n).any { it != null }
        val p = if (timed || d != null) period.find(s, from) else null
        val text = rest(q, from, listOfNotNull(e, h, c, g, n, d, p).map { it.range })
        if (!timed && d == null) return if (t == null || alarm || text.isEmpty()) null else Answer.When(text, Brain.choices(text, now))
        if (t == null && text.isEmpty()) return null
        val date = if (d != null) date(d, now) ?: return null else null

        // La parte del giorno detta con l'ora vale più di quella detta altrove.
        val told = when { e != null -> e.groupValues[3] + "m"; h != null -> h.groupValues.drop(4).joinToString(""); c != null -> c.groupValues.drop(5).joinToString(""); g != null -> g.groupValues.drop(3).joinToString(""); else -> "" }
        val part = told.replace(Regex("^([ap])$"), "$1m").ifEmpty { p?.let { it.groupValues[1] + it.groupValues[2] } ?: d?.groupValues?.get(1).orEmpty().takeIf { it.startsWith("esta") }?.substringAfterLast(' ').orEmpty() }
        val sure = part.isNotEmpty(); var minute = 0
        fun less(base: Int, k: Int): Int { minute = 60 - k; return if (base == 1 && !sure) 12 else base - 1 }
        val hour = when {
            n != null -> if (n.groupValues[1] == "medianoche") 24 else 12
            e != null -> { minute = e.groupValues[2].toIntOrNull() ?: 0; turn(e.groupValues[1].toInt(), part) }
            h != null -> less(turn(value(h.groupValues[3]) ?: 99, part), if (h.groupValues[1].isNotEmpty()) 15 else value(h.groupValues[2]) ?: 99)
            c != null -> { val base = turn(value(c.groupValues[1]) ?: 99, part)
                if (c.groupValues[4].isNotEmpty()) less(base, past(c.groupValues[4])) else { minute = c.groupValues[2].toIntOrNull() ?: past(c.groupValues[3]); base } }
            g != null -> { minute = g.groupValues[2].toInt(); turn(g.groupValues[1].toInt(), part) }
            else -> when (part) { "tarde" -> 17; "noche" -> 20; "madrugada" -> 5; else -> 9 }
        }
        if (hour !in 0..24 || minute !in 0..59) return null
        val tonight = d?.groupValues?.get(1).orEmpty().matches(Regex("esta\\s+noche"))
        val at = Brain.resolve(now, date, d?.groupValues?.get(2).orEmpty().isNotEmpty(), tonight, hour, minute, sure || hour >= 12 || !timed || alarm || g != null && g.value.startsWith("0"), null) ?: return null
        return Answer.Remind(at, text.ifEmpty { name }, false, t != null, alarm)
    }
    private fun past(s: String) = when (s) { "" -> 0; "media" -> 30; "cuarto" -> 15; else -> value(s) ?: 99 }
    /** Porta l'ora sulle 24: "las 8 de la noche" sono le 20, ma "las 2 de la noche" restano le 2. */
    private fun turn(h: Int, part: String) = when (part) {
        "am" -> if (h > 12) 99 else h % 12
        "pm", "tarde" -> if (h in 1..11) h + 12 else h
        "noche" -> if (h == 12) 24 else if (h in 6..11) h + 12 else h
        "madrugada" -> if (h == 12) 24 else h
        "mediodia" -> if (h in 1..4) h + 12 else h
        else -> h
    }

    private val tail = Regex("^($SPAN) (?:de )?(?:$TIMER)$")
    private val bare = Regex("(?<![\\d:])(\\d{1,3})(?::(\\d{2}))?(?![\\d:])|\\b($WORDS)\\b")

    /** Dopo "temporizador" un numero da solo sono minuti; senza numero si sceglie da una lista. */
    private fun timer(q0: String, s0: String, from: Int, now: LocalDateTime): Answer? {
        fun marks(x: String) = x.replace(Regex("(\\d) ?(?:''|\"|”)"), "$1 seg").replace(Regex("(\\d) ?['’](?!\\p{L})"), "$1 min")
            .replace(Regex("(\\bhoras?|\\d ?h) ?(?:y )?(\\d{1,2})\\b(?! ?(?:min|seg|m\\b|s\\b))", RegexOption.IGNORE_CASE), "$1 $2 min")
        val q = marks(q0); val s = low(q); val m = span.find(s, from) ?: bare.find(s, from)
        if (m == null) {
            val label = rest(q, from, emptyList()).ifEmpty { "Temporizador" }
            return Answer.Pick(true, listOf(1, 3, 5, 10, 15, 30).map { "$it min" to Answer.Remind(now.plusMinutes(it.toLong()), label, true, true) })
        }
        val sec = if (span.matches(m.value)) seconds(m.value) else m.groupValues[3].let { w -> if (w.isNotEmpty()) (numbers[w]!! * 60).toLong() else m.groupValues[1].toLong() * 60 + (m.groupValues[2].toLongOrNull() ?: 0) }
        if (sec !in 1..86400L * 7) return null
        return Answer.Remind(now.plusSeconds(sec), rest(q, from, listOf(m.range)).ifEmpty { "Temporizador" }, true, true)
    }

    private fun date(m: MatchResult, now: LocalDateTime): LocalDate? {
        val today = now.toLocalDate(); val g = m.groupValues
        return when {
            g[1].isNotEmpty() -> if (g[1].startsWith("pasado")) today.plusDays(2) else if (g[1] == "manana") today.plusDays(1) else today
            g[2].isNotEmpty() -> today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(DAYS.split('|').indexOf(g[2]) + 1)))
            g[8].isNotEmpty() -> Brain.monthDay(g[8].toInt(), now)
            else -> try {
                val month = if (g[4].isNotEmpty()) MONTHS.split('|').indexOf(g[4].replace("setiembre", "septiembre")) + 1 else g[7].toInt()
                val n = (g[3] + g[6]).let { it.toIntOrNull() ?: 1 }
                if (g[5].isNotEmpty()) LocalDate.of(g[5].toInt(), month, n).takeIf { it >= today } else LocalDate.of(today.year, month, n).let { if (it < today) it.plusYears(1) else it }
            } catch (e: DateTimeException) { null }
        }
    }

    private val names = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
    fun describe(at: LocalDateTime, now: LocalDateTime): String {
        // "A la 1:05", "a las 13:05".
        val hm = (if (at.hour == 1) "a la " else "a las ") + Brain.clock(at.hour, at.minute); val days = ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate()); val near = ChronoUnit.SECONDS.between(now, at)
        return when {
            at < now -> "Venció $hm"
            near < 60 -> "En $near s"
            near < 3570 -> "En ${(near + 30) / 60} min, $hm"
            days == 0L -> "Hoy $hm"
            days == 1L -> "Mañana $hm"
            days < 7 -> "El ${names[at.dayOfWeek.value - 1]} $hm"
            else -> "El ${at.dayOfMonth} de ${MONTHS.split('|')[at.monthValue - 1]} $hm"
        }
    }

    // ---- Conti e misure ----

    private const val NUM = "([\\d.,]+) ?%"
    /** Operazioni a parole: "12 entre 4" → "12 / 4", "20% de descuento en 80" → "20% off 80". */
    private fun sums(s: String) = s.replace(Regex("^(?:(?:cuanto (?:es|son|da|hace)|calcula) )?(?:el (?=\\d))?"), "").trimEnd('?', '=', ' ').replace(" por ciento", "%")
        .replace(Regex("^$NUM (?:de )?descuento (?:en|sobre|a|de) ([\\d.,]+)$"), "$1% off $2").replace(Regex("^descuento (?:del? )?$NUM (?:en|sobre|a|de) ([\\d.,]+)$"), "$1% off $2").replace(Regex("^([\\d.,]+) con (?:un )?$NUM (?:de )?descuento$"), "$2% off $1")
        .replace(Regex("% ?(?:de|del|sobre) "), "% of ").replace(Regex("\\b(?:dividido (?:entre|por|para)|dividido|entre)\\b"), "/").replace(Regex("\\bpor\\b"), "*").replace(Regex("\\bmas\\b"), "+").replace(Regex("\\bmenos\\b"), "-")

    private val swap = Regex("^cuant[oa]s ([a-z]+) (?:son|hay en|es) ([\\d.,]+ ?[a-z]+)\\??$")
    /** Porta la domanda nella forma che [Units] conosce: "convierte 5 millas a km" → "5 millas in km". */
    private fun measures(s: String) = s.replace(swap, "$2 in $1").replace(Regex("^(?:convierte|convertir|cuanto (?:es|son)|pasa) "), "").replace(Regex("\\bgrados? "), "").replace("centigrados", "celsius").replace(Regex(" en (?=[a-z°/]+\\??$)"), " in ")

    private val spoken = Regex("\\b(las?) ($HOURS)(?![\\p{L}])(?! ?(?:min|hora|seg|d[ií]a|semana|persona|veces))", RegexOption.IGNORE_CASE)
    private val accents = mapOf("dieciséis" to "dieciseis", "veintidós" to "veintidos", "veintitrés" to "veintitres")
    /** Dal parlato allo scritto: "a las nueve" → "a las 9", "18 por ciento" → "18%". */
    fun clean(s: String) = accents.entries.fold(s.trim().trim('¿', '¡', '?', '!')) { x, (a, b) -> x.replace(a, b) }.replace(Regex("\\b([ap])\\.\\s?m\\b\\.?", RegexOption.IGNORE_CASE), "$1m").trimEnd('.')
        .replace(Regex("(\\d) ?por ?ciento", RegexOption.IGNORE_CASE), "$1%").replace(spoken) { "${it.groupValues[1]} ${numbers.getValue(it.groupValues[2].lowercase()).toInt()}" }
}

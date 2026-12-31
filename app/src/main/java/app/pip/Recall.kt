package app.pip

import android.content.Context
import android.text.format.DateUtils
import org.json.JSONArray
import org.json.JSONObject

/** Una cosa detta a Pip: dove sta un oggetto ([place]), oppure quando si è fatto qualcosa ([times], dalla più recente). */
class Fact(val id: Long, val text: String, val place: String, val times: List<Long>) {
    val words = Recall.words(text)
}

/** Memoria per le domande di tutti i giorni: "dove ho messo il passaporto?", "quando ho cambiato il filtro?". Resta sul telefono. */
object Recall {
    /** [here] separa l'oggetto dal posto; [ago] legge "3 giorni fa"; [park] e [cars] fanno trovare l'auto comunque la si chiami. */
    private class Words(put: String, here: String, park: String, val car: String, val cars: Set<String>, did: String, val not: Set<String>, val days: Map<String, Int>, ago: String, where: String, whereI: String, whenI: String, val list: Set<String>, val stop: Set<String>) {
        val put = Regex("$put\\s+(.+?)\\s+(?=(?:$here)(?:\\s|(?<=')))(.+)$"); val park = Regex(park); val did = Regex(did); val ago = Regex(ago); val where = Regex(where); val whereI = Regex(whereI); val whenI = Regex(whenI)
        val day = Regex("(?:^|[\\s,]+)(?:${days.keys.joinToString("|")})(?=[\\s,]|$)")
    }
    private const val IT_PUT = "(?:messo|lasciato|riposto|nascosto|conservato|appoggiato)"
    private val it = Words("^ho\\s+(?:gia\\s+|appena\\s+)?$IT_PUT", "nel|nello|nella|nell'|nei|negli|nelle|in|su|sul|sullo|sulla|sull'|sui|sugli|sulle|sopra|sotto|dietro|dentro|davanti|fuori|accanto|vicino|da|dal|dallo|dalla|dall'|a|al|allo|alla|all'|tra|fra",
        "^ho\\s+(?:parcheggiato|lasciato la macchina|lasciato l'auto)\\s+(?:(?:la\\s+)?(?:macchina|auto)\\s+|l'auto\\s+)?(.+)$", "Auto", setOf("auto", "macchina", "parcheggiato", "parcheggio"),
        "^(?:ho\\s+(?:gia\\s+|appena\\s+)?(\\p{L}+(?:[aiu]t[oaie]|tt[oaie]|s[oaie]|st[oaie]|rt[oaie]|nt[oaie]))|sono\\s+(andat[oa]|stat[oa]))\\s+(.+)$", setOf("tutto", "tutta", "tutti", "tutte", "tanto", "tanta", "tanti", "tante", "questo", "questa", "questi", "queste", "altri", "stato", "sentito che", "intenso", "spesso", "sonno"),
        mapOf("oggi" to 0, "adesso" to 0, "ora" to 0, "stamattina" to 0, "stasera" to 0, "poco fa" to 0, "ieri sera" to 1, "ieri" to 1, "l'altro ieri" to 2, "altro ieri" to 2), "(?:^|[\\s,]+)(\\d{1,3}|un|una|due|tre)\\s+(giorn|settiman|mes)[a-z]+\\s+fa(?=[\\s,]|$)",
        "^(?:dov'e|dove\\s+(?:e|sono|sta|stanno|si trova|si trovano))\\s+(.+)$", "^dove\\s+(?:ho\\s+(?:messo|lasciato|riposto|nascosto|conservato|appoggiato|parcheggiato)|tengo)\\b\\s*(.*)$",
        "^(?:quando|quanto tempo fa|(?:quando (?:e stata )?)?l'?ultima volta che|da quanto(?: tempo)? non)\\s+(?:e stata l'ultima volta che\\s+)?(?:ho\\s+|sono\\s+)?(.+)$", setOf("memoria", "la memoria", "cosa ricordi", "cosa ti ricordi", "cosa ti ho detto", "ricordi"),
        setOf("il", "lo", "la", "i", "gli", "le", "l", "un", "una", "uno", "di", "del", "della", "dello", "dei", "a", "al", "alla", "da", "dal", "in", "nel", "per", "con", "mio", "mia", "miei", "mie", "ho", "e", "che"))
    private val en = Words("^i(?:'ve| have)?\\s+(?:just\\s+)?(?:put|left|placed|stored|kept|hid|stashed)", "in|on|at|under|behind|inside|near|by|next|over|above|below|beside|between|with|upstairs|downstairs",
        "^i(?:'ve| have)?\\s+(?:just\\s+)?parked\\s+(?:(?:the|my)\\s+car\\s+)?(.+)$", "Car", setOf("car", "park", "parked"),
        "^i(?:'ve| have)?\\s+(?:just\\s+)?((?!need|feed|speed)[a-z]{2,}ed|paid|bought|sent|gave|took|made|cut|got|saw|met|fed|did|went|put|swapped|ran|wrote|read|sold|lent|spoke|told|had)()\\s+(.+)$", setOf("red", "bed"),
        mapOf("today" to 0, "just now" to 0, "now" to 0, "this morning" to 0, "tonight" to 0, "last night" to 1, "yesterday" to 1, "the day before yesterday" to 2), "(?:^|[\\s,]+)(\\d{1,3}|a|one|two|three)\\s+(day|week|month)s?\\s+ago(?=[\\s,]|$)",
        "^(?:where's|where\\s+(?:is|are))\\s+(.+)$", "^where\\s+(?:did\\s+i|have\\s+i|do\\s+i)\\s+(?:put|leave|left|place|store|keep|hide|park|parked)\\b\\s*(.*)$",
        "^(?:when\\s+(?:did|have)\\s+i(?:\\s+last)?|(?:when was )?(?:the )?last time i|how long ago did i|how long since i)\\s+(.+)$", setOf("memory", "what do you remember", "my memory", "what did i tell you"),
        setOf("the", "a", "an", "my", "of", "to", "in", "on", "at", "for", "with", "i", "did", "have", "it", "last"))
    private val es = Words("^(?:(?:ya )?he\\s+(?:puesto|dejado|guardado|metido|escondido)|puse|deje|guarde|meti|escondi)", "en|sobre|bajo|debajo|detras|dentro|encima|junto|cerca|entre|al|a|con|delante",
        "^(?:he\\s+(?:aparcado|estacionado)|aparque|estacione)\\s+(?:el\\s+(?:coche|carro|auto)\\s+)?(.+)$", "Coche", setOf("coche", "carro", "auto", "aparcado", "aparque", "estacione", "estacionado"),
        "^(?:(?:ya )?he\\s+(\\p{L}+(?:ado|ido|cho|to|so))|()\\p{L}{2,}[ei])\\s+(.+)$", setOf("tanto", "esto", "que", "aqui", "alli", "ahi", "asi", "cafe", "jose", "bebe", "porque", "quiere", "este", "puede", "tiene"),
        mapOf("hoy" to 0, "ahora" to 0, "esta manana" to 0, "esta noche" to 0, "anoche" to 1, "ayer" to 1, "anteayer" to 2), "(?:^|[\\s,]+)hace\\s+(\\d{1,3}|un|una|dos|tres)\\s+(dia|semana|mes)(?:es|s)?(?=[\\s,]|$)",
        "^donde\\s+(?:esta|estan|se encuentra)\\s+(.+)$", "^donde\\s+(?:puse|deje|guarde|meti|escondi|aparque|estacione|he\\s+(?:puesto|dejado|guardado|metido|escondido|aparcado|estacionado))\\b\\s*(.*)$",
        "^(?:cuando|cuanto hace que|(?:cuando fue )?la ultima vez que)\\s+(?:fue la ultima vez que\\s+)?(?:no\\s+)?(?:he\\s+)?(.+)$", setOf("memoria", "que recuerdas", "que te he dicho", "que te dije", "recuerdos"),
        setOf("el", "la", "los", "las", "un", "una", "de", "del", "a", "al", "en", "por", "para", "con", "mi", "mis", "he", "que", "y"))
    private val table get() = when (Brain.lang) { "en" -> en; "es" -> es; else -> it }
    private val spanishPast = Regex("^\\p{L}{2,}[éí]\\s", RegexOption.IGNORE_CASE)

    fun words(s: String) = table.stop.let { stop -> AppSearch.words(s).filter { it !in stop }.toSet() }
    private fun big(s: String) = s.trim(' ', ',', '.', ':').replaceFirstChar { it.uppercase() }
    private val article = Regex("^(?:il |lo |la |i |gli |le |l'|the |el |los |las |my |mis? )", RegexOption.IGNORE_CASE)

    /** Quello che c'è da ricordare in [q], con [now] come ora di oggi; null se non è una frase di questo tipo. */
    fun tell(q0: String, now: Long): Fact? {
        val w = table; var q = q0.trim().trimEnd('.', '!', ' ').replace('’', '\''); var s = AppSearch.normalize(q); if (s.length != q.length || s.endsWith("?")) return null
        var ago = 0L
        val time = w.ago.find(s)?.also { m -> val n = m.groupValues[1].toIntOrNull() ?: if (m.groupValues[1].length < 4 && m.groupValues[1] !in setOf("due", "two", "dos", "tre")) 1 else if (m.groupValues[1] in setOf("due", "two", "dos")) 2 else 3
            ago = n * when (m.groupValues[2][0]) { 'g', 'd' -> 1L; 's', 'w' -> 7L; else -> 30L } } ?: w.day.find(s)?.also { m -> ago = w.days.getValue(m.value.trim(' ', ',')).toLong() }
        if (time != null) { q = q.removeRange(time.range).trim(' ', ','); s = AppSearch.normalize(q) }
        fun cut(m: MatchResult, g: Int) = m.groups[g]!!.range.let { q.substring(it.first, it.last + 1) }
        val at = now - ago * DateUtils.DAY_IN_MILLIS
        w.park.find(s)?.let { return Fact(now, w.car, big(cut(it, 1)), listOf(at)) }
        w.put.find(s)?.let { return Fact(now, big(cut(it, 1).replace(article, "")), big(cut(it, 2)), listOf(at)) }
        val m = w.did.find(s) ?: return null; val verb = m.groupValues[1] + m.groupValues[2]
        // "Cambié" è un fatto, "cambie" no: in spagnolo decide l'accento.
        if (verb.isEmpty() && !spanishPast.containsMatchIn(q) || verb.ifEmpty { s.substringBefore(' ') } in w.not) return null
        val from = (m.groups[1]?.takeIf { it.value.isNotEmpty() } ?: m.groups[2]?.takeIf { it.value.isNotEmpty() })?.range?.first ?: 0
        return Fact(now, big(q.substring(from)), "", listOf(at))
    }

    /** "+frase" da ricordare, "?id" una risposta trovata, "!where" e "!when" se non lo sa ancora, vuoto per l'elenco. */
    fun read(q: String, s0: String): Answer.Do? {
        val w = table; val s = s0.trimEnd('?', ' ').removePrefix("¿"); fun does(a: String) = Answer.Do(Answer.Kind.RECALL, a)
        if (s in w.list) return does("")
        w.whereI.find(s)?.let { m -> val x = words(m.groupValues[1]); return does(find(x.ifEmpty { w.cars }, true)?.let { "?${it.id}" } ?: "!where") }
        // "Dov'è la farmacia" non riguarda la memoria: si risponde solo se l'oggetto è noto.
        w.where.find(s)?.let { m -> find(words(m.groupValues[1]), true)?.let { return does("?${it.id}") } }
        w.whenI.find(s)?.let { m -> find(words(m.groupValues[1]), false)?.let { return does("?${it.id}") } }
        return null
    }
    fun keep(q: String) = if (tell(q, 0) != null) Answer.Do(Answer.Kind.RECALL, "+$q") else null

    private fun near(a: String, b: String) = a == b || a.commonPrefixWith(b).length.let { it >= 3 && it >= minOf(a.length, b.length) - 1 && maxOf(a.length, b.length) - it <= 4 }
    fun find(x: Set<String>, place: Boolean): Fact? {
        if (x.isEmpty()) return null; val car = place && x.any { it in table.cars }
        return known.filter { (it.place.isNotEmpty()) == place }.map { f -> f to if (car && f.text == table.car) x.size else x.count { a -> f.words.any { near(a, it) } } }
            .filter { it.second * 2 > x.size || it.second * 2 == x.size && x.size > 2 }.maxWithOrNull(compareBy({ it.second }, { it.first.times.first() }))?.first
    }

    // ---- Archivio ----

    /** Copia in memoria: serve a capire le domande mentre si scrive, senza rileggere il disco. */
    @Volatile var known = emptyList<Fact>(); private set
    private fun prefs(c: Context) = c.getSharedPreferences("memory", Context.MODE_PRIVATE)
    fun load(c: Context) { known = prefs(c).items { o -> Fact(o.getLong("id"), o.getString("text"), o.getString("place"), o.getJSONArray("times").let { a -> List(a.length()) { a.getLong(it) } }) }.filter { it.times.isNotEmpty() } }
    fun json(l: List<Fact>) = JSONArray().apply { l.forEach { put(JSONObject().put("id", it.id).put("text", it.text).put("place", it.place).put("times", JSONArray(it.times))) } }
    fun save(c: Context, l: List<Fact>) { known = l; prefs(c).edit().putString("items", json(l).toString()).apply() }
    /** Un oggetto ha un posto solo, l'ultimo; di un'azione si tengono le ultime volte. Torna quello salvato e l'elenco di prima, per annullare. */
    fun add(c: Context, f: Fact): Pair<Fact, List<Fact>> {
        val was = known; val old = was.firstOrNull { it.place.isEmpty() == f.place.isEmpty() && it.words == f.words }
        val n = Fact(old?.id ?: generateSequence(f.id) { it + 1 }.first { id -> was.none { it.id == id } }, f.text, f.place, if (f.place.isNotEmpty() || old == null) f.times else (f.times + old.times).distinct().sortedDescending().take(12))
        save(c, listOf(n) + was.filter { it !== old }); return n to was
    }

    /** "Oggi", "Ieri", "23 giorni fa". */
    fun ago(c: Context, at: Long, now: Long = System.currentTimeMillis()): String {
        val z = java.time.ZoneId.systemDefault(); fun d(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(z).toLocalDate().toEpochDay()
        return when (val n = d(now) - d(at)) { in Long.MIN_VALUE..0 -> c.tr(R.string.mem_today); 1L -> c.tr(R.string.mem_yesterday); in 2..59 -> c.tr(R.string.mem_days, n.toInt()); else -> c.tr(R.string.mem_months, (n / 30).toInt()) }
    }
    fun date(c: Context, at: Long): String = DateUtils.formatDateTime(c, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)
    /** Ogni quanti giorni, in media, da tre volte in su. */
    fun pace(f: Fact): Int? = if (f.times.size < 3) null else ((f.times.first() - f.times.last()) / (f.times.size - 1) / DateUtils.DAY_IN_MILLIS).toInt().takeIf { it > 0 }
}

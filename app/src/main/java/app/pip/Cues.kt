package app.pip

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Un momento, invece di un orario. Tutti si riconoscono senza permessi e senza controllare di continuo. */
enum class Moment(val title: Int) { UNPLUG(R.string.cue_unplug), PLUG(R.string.cue_plug), AUDIO(R.string.cue_audio), UNLOCK(R.string.cue_unlock), CALL(R.string.cue_call) }

class Cue(val id: Long, val text: String, val moment: Moment)

/** "Ricordami di richiamare Anna dopo la chiamata": aspettano il loro momento e poi diventano promemoria come gli altri. */
object Cues {
    private class Words(start: String, val lead: Regex, unplug: String, plug: String, audio: String, unlock: String, call: String) {
        val start = Regex(start); val moments = listOf(Moment.UNPLUG to Regex(unplug), Moment.PLUG to Regex(plug), Moment.AUDIO to Regex(audio), Moment.UNLOCK to Regex(unlock), Moment.CALL to Regex(call))
    }
    private const val IT_WHEN = "\\b(?:quando|appena|non appena)\\s+"
    private const val IT_POWER = "(?:caricatore|caricabatterie|carica|ricarica|presa|corrente)"
    private val it = Words("^(?:ricordami|ricorda|avvisami|promemoria)\\b[\\s:,]*", Regex("^(?:di|che|del|della)\\s+", RegexOption.IGNORE_CASE),
        "$IT_WHEN(?:stacco|scollego)\\s+(?:il telefono|il cellulare)(?=\\s+(?:di|che)\\b|[,\\s]*$)|$IT_WHEN(?:stacco|scollego|tolgo|levo)\\s+(?:(?:il telefono|il cellulare)\\s+)?(?:(?:da|dal|dalla|il|la)\\s+)?$IT_POWER\\b", "$IT_WHEN(?:metto|attacco|collego)\\s+(?:(?:il telefono|il cellulare)\\s+)?(?:(?:in|sotto|al|alla|il)\\s+)?$IT_POWER\\b",
        "$IT_WHEN(?:metto|collego|connetto|attacco|indosso)\\s+(?:le\\s+|gli\\s+)?(?:cuffie|cuffiette|auricolari)\\b", "$IT_WHEN(?:sblocco|riprendo|prendo|riapro)\\s+(?:in mano\\s+)?(?:il\\s+)?(?:telefono|cellulare)\\b|\\b(?:la\\s+)?prossima volta che (?:sblocco|prendo|uso|apro)\\s+(?:il\\s+)?(?:telefono|cellulare)\\b|\\bal prossimo sblocco\\b",
        "\\b(?:dopo|finita|a fine|alla fine della|al termine della)\\s+(?:la\\s+|questa\\s+)?(?:chiamata|telefonata)\\b|$IT_WHEN(?:finisco|chiudo|riattacco|termino)\\s*(?:(?:la|questa)\\s+)?(?:chiamata|telefonata|di telefonare)\\b")
    private const val EN_WHEN = "\\b(?:when|as soon as|once)\\s+i\\s+"
    private const val EN_POWER = "(?:(?:the|my)\\s+)?(?:charger|phone|power|cable)"
    private val en = Words("^(?:remind me|reminder|alert me)\\b[\\s:,]*", Regex("^(?:to|that|about)\\s+", RegexOption.IGNORE_CASE),
        "$EN_WHEN(?:unplug|disconnect|take)\\s+$EN_POWER(?:\\s+(?:off|from)\\s+(?:the\\s+)?(?:charger|charge))?\\b|${EN_WHEN}stop charging\\b", "$EN_WHEN(?:plug in|connect|charge)\\s+$EN_POWER\\b|${EN_WHEN}plug\\s+$EN_POWER\\s+in\\b|${EN_WHEN}start charging\\b",
        "$EN_WHEN(?:connect|plug in|put on|wear|use)\\s+(?:(?:my|the)\\s+)?(?:headphones|earphones|earbuds|headset|airpods)\\b", "$EN_WHEN(?:unlock|pick up|open|use)\\s+(?:(?:my|the)\\s+)?phone\\b|\\bnext time i (?:unlock|pick up|open|use)\\s+(?:(?:my|the)\\s+)?phone\\b|\\b(?:at|on) (?:the )?next unlock\\b",
        "\\bafter\\s+(?:the\\s+|this\\s+|my\\s+)?(?:phone\\s+)?call\\b|$EN_WHEN(?:hang up|finish (?:the|this|my) call|end (?:the|this|my) call)\\b|\\bwhen (?:the|this|my) call ends\\b")
    private const val ES_WHEN = "\\b(?:cuando|al|en cuanto|apenas)\\s+"
    private const val ES_POWER = "(?:cargador|enchufe|corriente|carga)"
    private val es = Words("^(?:recuerdame|recuerda|avisame|recordatorio)\\b[\\s:,]*", Regex("^(?:de|que)\\s+", RegexOption.IGNORE_CASE),
        "$ES_WHEN(?:desenchuf[eoa]r?|desconect[eoa]r?|quit[eoa]r?)\\s+(?:(?:el telefono|el movil|el celular)\\s*)?(?:(?:del?|de la|el)\\s+)?(?:$ES_POWER)?(?=\\s|$)", "$ES_WHEN(?:enchuf[eoa]r?|conect[eoa]r?|pong[ao]|poner|ponga)\\s+(?:(?:el telefono|el movil|el celular)\\s*)?(?:(?:a|al|el|a la)\\s+)?(?:$ES_POWER|cargar)\\b",
        "$ES_WHEN(?:conect[eoa]r?|pong[ao]|me ponga|ponerme)\\s+(?:los\\s+)?(?:auriculares|audifonos|cascos)\\b", "$ES_WHEN(?:desbloque[eoa]r?|coj[ao]|us[eoa]r?)\\s+(?:el\\s+)?(?:telefono|movil|celular)\\b|\\b(?:la\\s+)?proxima vez que (?:desbloque[eo]|coj[ao]|us[eo]|abr[ao])\\s+(?:el\\s+)?(?:telefono|movil|celular)\\b",
        "\\b(?:despues de|tras|al terminar|al acabar|cuando (?:termine|acabe|cuelgue))\\s*(?:la\\s+|esta\\s+)?(?:llamada)\\b|\\b(?:al colgar|cuando cuelgue)\\b")
    private val table get() = when (Brain.lang) { "en" -> en; "es" -> es; else -> it }

    fun read(q: String, s: String): Answer.Do? {
        val w = table; val t = w.start.find(s) ?: return null
        val (moment, at) = w.moments.firstNotNullOfOrNull { (m, r) -> r.find(s, t.range.last + 1)?.let { m to it.range } } ?: return null
        val text = listOf(q.substring(t.range.last + 1, at.first), q.substring(at.last + 1, s.length)).map { it.trim(' ', ',', ':', '.').replace(w.lead, "") }.filter { it.isNotEmpty() }.joinToString(" ")
        return if (text.isEmpty()) null else Answer.Do(Answer.Kind.CUE, moment.name + "|" + text.replaceFirstChar { it.uppercase() })
    }
    fun of(a: Answer.Do) = Cue(0, a.arg.substringAfter('|'), Moment.valueOf(a.arg.substringBefore('|')))

    private fun prefs(c: Context) = c.getSharedPreferences("cues", Context.MODE_PRIVATE)
    fun all(c: Context): List<Cue> = prefs(c).items { o -> Cue(o.getLong("id"), o.getString("text"), Moment.entries.firstOrNull { it.name == o.getString("moment") } ?: Moment.UNLOCK) }
    private fun save(c: Context, l: List<Cue>) { prefs(c).edit().putString("items", JSONArray().apply { l.forEach { put(JSONObject().put("id", it.id).put("text", it.text).put("moment", it.moment.name)) } }.toString()).commit(); PipService.cuesChanged() }
    fun add(c: Context, text: String, m: Moment): Cue { val l = all(c); return Cue(maxOf(System.currentTimeMillis(), (l.maxOfOrNull { it.id } ?: 0) + 1), text, m).also { save(c, l + it) } }
    fun remove(c: Context, id: Long) = save(c, all(c).filter { it.id != id })
    /** Il momento è arrivato: ognuno suona una volta sola. */
    fun fire(c: Context, m: Moment) { val l = all(c); val (now, later) = l.partition { it.moment == m }; if (now.isEmpty()) return; save(c, later); now.forEach { Reminders.now(c, it.text) } }
}

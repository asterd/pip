package app.pip

import java.time.LocalDateTime

/** Cosa si può fare con un testo copiato, condiviso o annotato. Tutto sul telefono, niente viene salvato da solo. */
object Clip {
    enum class Kind { CALL, CHAT, MAIL, LINK, MAP, REMIND, VALUE, WEB, LATER, NOTE, STICK }
    class Act(val kind: Kind, val arg: String, val remind: Answer.Remind? = null)

    private val link = Regex("(?:https?://|www\\.)[^\\s<>\"]+", RegexOption.IGNORE_CASE)
    private val mail = Regex("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+")
    private val iban = Regex("\\b[A-Z]{2}\\d{2} ?(?:[A-Z0-9]{1,4} ?){3,8}")
    private val phone = Regex("(?<![\\p{L}\\d/.,:€$-])\\+?\\(?\\d[\\d ().\\-/]{6,17}\\d(?![\\d/:€%]|[.,]\\d)")
    private val date = Regex("\\d{1,4}[./-]\\d{1,2}[./-]\\d{1,4}")
    private val street = Regex("\\b(?:via|viale|piazza|piazzale|corso|largo|vicolo|strada|contrada|lungomare|lungotevere)\\s+\\p{L}[\\p{L}'’. ]{1,40}?,?\\s*(?:n\\.?\\s*)?\\d{1,4}(?:/?[a-z])?\\b(?:,?\\s*\\d{5})?(?-i:,?\\s+\\p{Lu}[\\p{L}'’]+(?:\\s\\p{Lu}[\\p{L}'’]+)*)?", RegexOption.IGNORE_CASE)
    private val calle = Regex("(?<![\\p{L}\\d])(?:calle|c/|avenida|avda\\.?|av\\.|plaza|paseo|camino|carretera|carrera|ronda|bulevar|calzada)\\s*\\p{L}[\\p{L}'’. ]{1,40}?,?\\s*(?:n\\.?[º°]?\\s*|#\\s*)?\\d{1,5}\\b(?:,?\\s*\\d{5}\\b)?(?-i:,?\\s+\\p{Lu}[\\p{L}'’]+(?:\\s\\p{Lu}[\\p{L}'’]+)*)?", RegexOption.IGNORE_CASE)
    private val road = Regex("\\b\\d{1,5}\\s+(?:\\p{Lu}[\\p{L}'’.]+\\s+){1,4}(?:Street|St|Road|Rd|Avenue|Ave|Lane|Ln|Drive|Dr|Boulevard|Blvd|Square|Way|Court|Ct)\\b\\.?(?:,\\s*\\p{Lu}[\\p{L} ]+)?")

    fun acts(raw: String, now: LocalDateTime): List<Act> {
        val t = raw.take(4000).replace(Regex("\\s+"), " ").trim(); if (t.isEmpty()) return emptyList(); val out = ArrayList<Act>()
        val url = link.find(t)?.value?.trimEnd('.', ',', ')', ';', '!', '?'); if (url != null) out += Act(Kind.LINK, if (url.startsWith("www", true)) "https://$url" else url)
        mail.find(t.replace(link, " "))?.let { out += Act(Kind.MAIL, it.value.trimEnd('.')) }
        // Negli IBAN e nelle date ci sono tante cifre, ma non sono numeri da chiamare.
        val bare = t.replace(link, " ").replace(mail, " ").replace(iban, " ").replace(date, " ")
        phone.find(bare)?.value?.let { s -> val n = s.filter { it.isDigit() || it == '+' }; if (n.count { it.isDigit() } in 8..15) { out += Act(Kind.CALL, n); out += Act(Kind.CHAT, n) } }
        (street.find(t) ?: road.find(t) ?: if (Brain.spanish) calle.find(t) else null)?.let { out += Act(Kind.MAP, it.value.trim()) }
        if (t.length <= 300) when (val a = Brain.answer(t, now)) {
            is Answer.Remind -> if (a.text.isNotBlank()) out += Act(Kind.REMIND, a.text, a)
            is Answer.Value -> if (out.isEmpty()) out += Act(Kind.VALUE, a.text)
            else -> {}
        }
        out += Act(Kind.NOTE, raw.trim()); if (out.none { it.kind == Kind.REMIND }) out += Act(Kind.LATER, t.take(200)); if (raw.trim().length <= Presence.LONGEST) out += Act(Kind.STICK, raw.trim()); if (url == null && t.length <= 160) out += Act(Kind.WEB, t)
        return out
    }
}

/** Le app che l'utente ha fissato in cima al pannello. */
object Pins {
    const val MAX = 10
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("pip", android.content.Context.MODE_PRIVATE)
    fun all(c: android.content.Context): List<String> = prefs(c).getString("pins", "")!!.split('|').filter { it.isNotEmpty() }
    fun flip(c: android.content.Context, key: String): Boolean { val l = all(c); val on = key !in l; prefs(c).edit().putString("pins", (if (on) (l + key).takeLast(MAX) else l - key).joinToString("|")).apply(); return on }
}

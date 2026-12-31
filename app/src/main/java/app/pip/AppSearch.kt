package app.pip

import java.text.Normalizer

class AppEntry(val label: String, val pkg: String, val activity: String) {
    val norm = AppSearch.normalize(label)
    val compact = norm.filter { it.isLetterOrDigit() }
    val words = AppSearch.words(label)
    val initials = words.mapNotNull { it.firstOrNull() }.joinToString("")
    val sounds by lazy { (words + compact).map(AppSearch::sound).distinct() }
    val key get() = "$pkg/$activity"
}

/** Ricerca tollerante: pezzi di nome, iniziali, refusi e parole d'uso comune ("posta" trova Gmail). */
object AppSearch {
    private val common = mapOf(
        "fb" to listOf("katana"), "ig" to listOf("instagram"), "yt" to listOf("youtube"), "tg" to listOf("telegram"),
        "photos" to listOf("photos", "gallery", "camera", "foto"), "pictures" to listOf("photos", "gallery"), "camera" to listOf("camera"),
        "mail" to listOf("gm", "outlook", "mail"), "maps" to listOf("maps", "waze"), "directions" to listOf("maps", "waze"), "music" to listOf("spotify", "music"),
        "bank" to listOf("bank", "banca"), "payments" to listOf("wallet", "walletnfcrel", "paypal", "satispay"), "messages" to listOf("messaging", "whatsapp", "telegram"),
        "calculator" to listOf("calculator"), "alarm" to listOf("deskclock", "clockpackage"), "clock" to listOf("deskclock", "clockpackage"),
        "calendar" to listOf("calendar"), "weather" to listOf("weather"), "settings" to listOf("settings"), "phone" to listOf("dialer"),
        "foto" to listOf("photos", "gallery", "camera"),
        "galleria" to listOf("photos", "gallery"),
        "fotocamera" to listOf("camera"),
        "posta" to listOf("gm", "outlook", "mail"),
        "email" to listOf("gm", "outlook", "mail"),
        "mappe" to listOf("maps", "waze"),
        "navigatore" to listOf("maps", "waze"),
        "musica" to listOf("spotify", "music"),
        "internet" to listOf("chrome", "firefox", "browser"),
        "browser" to listOf("chrome", "firefox", "browser"),
        "banca" to listOf("bank", "banca"),
        "pagamenti" to listOf("wallet", "walletnfcrel", "paypal", "satispay"),
        "messaggi" to listOf("messaging", "whatsapp", "telegram"),
        "chat" to listOf("messaging", "whatsapp", "telegram"),
        "calcolatrice" to listOf("calculator"),
        "sveglia" to listOf("deskclock", "clockpackage"),
        "timer" to listOf("deskclock", "clockpackage"),
        "calendario" to listOf("calendar"),
        "meteo" to listOf("weather"),
        "impostazioni" to listOf("settings"),
        "telefono" to listOf("dialer"),
        "video" to listOf("youtube", "netflix"),
    )
    private val spanish = common + mapOf(
        "fotos" to listOf("photos", "gallery", "camera"), "galeria" to listOf("photos", "gallery"), "camara" to listOf("camera"), "correo" to listOf("gm", "outlook", "mail"), "mapas" to listOf("maps", "waze"),
        "navegador" to listOf("chrome", "firefox", "browser"), "banco" to listOf("bank", "banca", "banco"), "pagos" to listOf("wallet", "walletnfcrel", "paypal"), "mensajes" to listOf("messaging", "whatsapp", "telegram"),
        "calculadora" to listOf("calculator"), "alarma" to listOf("deskclock", "clockpackage"), "reloj" to listOf("deskclock", "clockpackage"), "clima" to listOf("weather"), "tiempo" to listOf("weather"), "ajustes" to listOf("settings"),
    )
    private val aliases get() = if (Brain.spanish) spanish else common

    /** Minuscole e senza accenti, conservando la lunghezza (serve per evidenziare). */
    fun normalize(s: String): String = buildString(s.length) {
        for (c in s) append(Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar())
    }

    fun words(label: String): List<String> =
        normalize(label.replace(Regex("(\\p{Ll})(\\p{Lu})"), "$1 $2"))
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    fun search(query: String, apps: List<AppEntry>, usage: Map<String, Int> = emptyMap(), limit: Int = 5): List<AppEntry> {
        val q = normalize(query.trim())
        if (q.isEmpty()) return emptyList()
        // Le ipotesi sugli errori di battitura servono solo se nessun nome corrisponde davvero.
        val hits = apps.mapNotNull { a -> score(q, a, false)?.let { a to it } }.ifEmpty { apps.mapNotNull { a -> score(q, a)?.let { a to it } } }
        return hits.map { (a, s) -> a to s + minOf(usage[a.pkg] ?: 0, 60) }
            .sortedWith(compareByDescending<Pair<AppEntry, Int>> { it.second }.thenBy { it.first.norm.length }.thenBy { it.first.norm })
            .take(limit).map { it.first }
    }

    private const val SURE = 500
    /** Nessuna corrispondenza esatta: [a] è un'ipotesi su un errore di battitura. */
    fun guess(q: String, a: AppEntry) = (score(normalize(q.trim()), a) ?: 0) < SURE

    fun score(q: String, a: AppEntry, guess: Boolean = true): Int? {
        val whole = q.filter { it.isLetterOrDigit() }
        if (whole.isEmpty()) return null
        val tokens = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size == 1) return token(whole, a, guess)
        if (a.compact.startsWith(whole)) return 900
        if (a.compact.contains(whole)) return 700
        return tokens.map { token(it, a, guess) ?: return null }.min()
    }

    private fun token(q: String, a: AppEntry, guess: Boolean): Int? = when {
        a.compact == q -> 1000
        a.compact.startsWith(q) -> 900
        a.words.any { it.startsWith(q) } -> 800
        q.length >= 2 && a.initials.startsWith(q) -> 700
        // Prima del pezzo di nome: "posta" è anche dentro "Impostazioni".
        q in aliases && aliasHit(q, a.pkg) -> 650
        a.compact.contains(q) -> 600
        aliasHit(q, a.pkg) -> 500
        !guess -> null
        else -> listOfNotNull(
            a.words.plus(a.compact).mapNotNull { near(q, it) }.minOrNull()?.let { 450 - (it * 50).toInt() },
            if (q.length >= 4) ear(q).sound.let { s -> a.sounds.mapNotNull { near(s, it, if (s.length > 4) 1.0 else .7) }.minOrNull() }?.let { 400 - (it * 50).toInt() } else null,
            if (q.length >= 3 && tightSubsequence(q, a.compact)) 300 else null,
            if (ear(q).keys.any { aliasHit(it, a.pkg) }) 280 else null,
        ).maxOrNull()
    }

    private fun aliasHit(q: String, pkg: String): Boolean {
        val segments = pkg.lowercase().split('.')
        return aliases.any { (k, targets) ->
            (if (q.length < 3) k == q else k.startsWith(q)) && targets.any { t -> segments.any { if (t.length <= 3) it == t else it.contains(t) } }
        }
    }

    /** Ciò che dipende solo dal testo cercato: si calcola una volta, non per ogni app. */
    private class Ear(val q: String) {
        val sound = sound(q)
        val keys = if (q.length < 5) emptyList() else aliases.keys.filter { it.length >= 5 && near(q, it, if (q.length >= 7) 1.0 else .7) != null }
    }
    private var heard: Ear? = null
    private fun ear(q: String) = heard?.takeIf { it.q == q } ?: Ear(q).also { heard = it }

    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    /** Tasti vicini sulla tastiera: scambiarli è l'errore più comune. */
    private fun close(a: Char, b: Char): Boolean {
        val r = rows.indexOfFirst { a in it }; val s = rows.indexOfFirst { b in it }
        if (r < 0 || s < 0 || kotlin.math.abs(r - s) > 1) return false
        val gap = rows[s].indexOf(b) - rows[r].indexOf(a)
        return if (r == s) gap == 1 || gap == -1 else gap == 0 || gap == r - s
    }

    /** Quanto [q] somiglia all'inizio di [word]: 0 è uguale, null è troppo diverso. Doppie, lettere scambiate e tasti vicini pesano meno. */
    private fun near(q: String, word: String, most: Double = if (q.length >= 7) 2.0 else if (q.length > 4) 1.0 else .7): Double? {
        val n = q.length; val m = minOf(word.length, n + 2)
        if (n < 4 || m < n - 2 || m == 0) return null
        val d = Array(n + 1) { i -> DoubleArray(m + 1) { j -> if (i == 0) j.toDouble() else if (j == 0) i.toDouble() else 0.0 } }
        for (i in 1..n) for (j in 1..m) {
            val a = q[i - 1]; val b = word[j - 1]
            val extra = d[i - 1][j] + if (i > 1 && a == q[i - 2]) .5 else 1.0
            val missing = d[i][j - 1] + if (j > 1 && b == word[j - 2]) .5 else 1.0
            d[i][j] = minOf(extra, missing, d[i - 1][j - 1] + if (a == b) 0.0 else if (close(a, b)) .5 else 1.0)
            if (i > 1 && j > 1 && a == word[j - 2] && q[i - 2] == b) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + .7)
        }
        val cost = (1..m).minOf { d[n][it] }
        // Anche la prima lettera può essere sbagliata, ma allora il resto deve tornare.
        return cost.takeIf { it <= if (q[0] == word[0]) most else if (n >= 5) minOf(most, 1.0) else -1.0 }
    }

    /** Come suona, alla buona: "iutub" e "youtube", "feisbuk" e "facebook" finiscono vicini. */
    fun sound(s: String): String {
        var t = s
        for ((from, to) in listOf("ph" to "f", "ck" to "k", "sh" to "s", "ch" to "k", "ce" to "se", "ci" to "si", "qu" to "k", "x" to "ks", "y" to "i", "j" to "i", "w" to "u", "v" to "u",
            "ou" to "u", "oo" to "u", "ee" to "i", "ea" to "i", "ei" to "a", "ai" to "a", "c" to "k", "q" to "k", "z" to "s", "h" to "")) t = t.replace(from, to)
        return t.filterIndexed { i, c -> i == 0 || c != t[i - 1] }
    }

    /** Distanza di Damerau-Levenshtein: due lettere invertite contano come un solo errore. */
    fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    /** "wtsp" trova WhatsApp, ma le lettere devono essere vicine e partire dalla prima. */
    private fun tightSubsequence(q: String, name: String): Boolean {
        if (name.isEmpty() || name[0] != q[0]) return false
        var i = 0
        for ((at, c) in name.withIndex()) if (c == q[i] && ++i == q.length) return at < q.length * 2
        return false
    }
}

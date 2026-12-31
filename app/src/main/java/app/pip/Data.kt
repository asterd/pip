package app.pip

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Process
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Dati salvati illeggibili: si mettono da parte e si riparte, invece di chiudersi a ogni avvio. */
private fun <T> SharedPreferences.read(key: String, empty: T, parse: (String) -> T): T {
    val s = getString(key, null) ?: return empty
    return try { parse(s) } catch (e: JSONException) { Log.w("Pip", "Dati illeggibili: $key", e); edit().putString("$key.bad", s).remove(key).apply(); empty }
}
fun <T> SharedPreferences.items(key: String = "items", item: (JSONObject) -> T): List<T> = read(key, emptyList()) { s -> JSONArray(s).let { a -> List(a.length()) { item(a.getJSONObject(it)) } } }
fun SharedPreferences.table(key: String): JSONObject = read(key, JSONObject()) { JSONObject(it) }

class Note(val id: Long, val text: String)

class NoteStore(ctx: Context) {
    companion object {
        private var shared: NoteStore? = null
        /** Una sola copia: linguetta e riquadro rapido scrivono le stesse note. */
        fun shared(ctx: Context) = shared ?: NoteStore(ctx.applicationContext).also { shared = it }
    }

    private val prefs = ctx.getSharedPreferences("notes", Context.MODE_PRIVATE)
    private val items = ArrayList<Note>()

    init { items += prefs.items { Note(it.getLong("id"), it.getString("text")) } }

    fun all(): List<Note> = items.toList()
    fun add(text: String) { items.add(0, Note(System.currentTimeMillis(), text)); save() }
    fun update(id: Long, text: String) {
        val i = items.indexOfFirst { it.id == id }
        if (i < 0) add(text) else { items[i] = Note(id, text); save() }
    }
    fun remove(id: Long): Int { val i = items.indexOfFirst { it.id == id }; if (i >= 0) { items.removeAt(i); save() }; return i }
    /** Aggiunge le note che mancano, nell'ordine in cui erano. */
    fun merge(l: List<Note>) { val have = items.map { it.text }.toSet(); items += l.filter { it.text !in have }.distinctBy { it.text }.map { n -> if (items.any { it.id == n.id }) Note(maxOf(System.currentTimeMillis(), items.maxOf { it.id }) + 1 + l.indexOf(n), n.text) else n }; save() }
    fun restore(at: Int, n: Note) { items.add(at.coerceIn(0, items.size), n); save() }

    private fun save() {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("id", it.id).put("text", it.text)) }
        prefs.edit().putString("items", a.toString()).apply()
    }
}

class Usage(val recent: List<String>, val counts: Map<String, Int>, val usual: List<String> = emptyList(), val calls: List<Contact> = emptyList())

class Contact(val name: String, val number: String) { val words = AppSearch.words(name) }

object Contacts {
    fun load(ctx: Context): List<Contact> {
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return emptyList()
        val out = ArrayList<Contact>()
        ctx.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, "${Phone.STARRED} DESC, ${Phone.DISPLAY_NAME}")?.use {
            while (it.moveToNext()) out += Contact(it.getString(0) ?: continue, it.getString(1) ?: continue)
        }
        return out.distinctBy { it.name to it.number.filter { c -> c.isDigit() }.takeLast(9) }
    }

    private val calling = Regex("^(?:chiama|telefona a|chiamare|call|phone|ring)\\s+")
    private val llamando = Regex("^(?:(?:llama(?:r|le)?|telefonea|marca)\\s+(?:a la|al|a)|llama(?:r)?)\\s+")
    private val verb get() = if (Brain.spanish) llamando else calling
    fun isCall(q: String) = verb.containsMatchIn(AppSearch.normalize(q.trim()))

    /** "Chiama Anna", oppure solo il nome da tre lettere in su. */
    fun search(q: String, all: List<Contact>): List<Contact> {
        val s = AppSearch.normalize(q.trim()); val call = verb.find(s)
        val parts = AppSearch.words(if (call != null) s.substring(call.range.last + 1) else s)
        if (parts.isEmpty() || call == null && parts.sumOf { it.length } < 3) return emptyList()
        return all.filter { c -> parts.all { p -> c.words.any { it.startsWith(p) } } }.take(if (call != null) 5 else 3)
    }
}

object Apps {
    fun hasUsageAccess(ctx: Context): Boolean =
        ctx.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED

    /** App aperte tramite Pip: riserva per quando manca l'accesso all'uso. */
    fun opened(ctx: Context): List<String> =
        ctx.getSharedPreferences("pip", Context.MODE_PRIVATE).getString("opened", "")!!.split('|').filter { it.isNotEmpty() }

    fun remember(ctx: Context, pkg: String) {
        val list = (listOf(pkg) + opened(ctx).filter { it != pkg }).take(10)
        ctx.getSharedPreferences("pip", Context.MODE_PRIVATE).edit().putString("opened", list.joinToString("|")).apply()
    }

    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name) }
            .distinctBy { it.key }
    }

    /** App aperte negli ultimi tre giorni, dalla più recente, senza la schermata Home e Pip. */
    fun usage(ctx: Context): Usage {
        if (!hasUsageAccess(ctx)) return Usage(opened(ctx), emptyMap(), calls = Habits.calls(ctx).map { it.first })
        val homes = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .map { it.activityInfo.packageName }
            // Le Impostazioni dichiarano una Home di riserva, ma sono un'app da mostrare.
            .filter { it != "com.android.settings" }.toSet() + ctx.packageName
        val now = System.currentTimeMillis()
        val events = ctx.getSystemService(UsageStatsManager::class.java).queryEvents(minOf(now - 3 * 86_400_000L, maxOf(Habits.until(ctx), now - 8 * 86_400_000L)), now)
            ?: return Usage(emptyList(), emptyMap())
        val last = HashMap<String, Long>(); val counts = HashMap<String, Int>()
        val opens = ArrayList<Pair<String, Long>>()
        val e = UsageEvents.Event(); var previous = ""
        while (events.getNextEvent(e)) {
            if (e.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
            val p = e.packageName
            if (p != previous) { counts.merge(p, 1, Int::plus); if (p !in homes) opens += p to e.timeStamp }
            previous = p
            if (p !in homes) last[p] = e.timeStamp
        }
        Habits.learn(ctx, opens, now)
        val usual = if (Habits.on(ctx)) Habits.usual(Habits.table(ctx), java.time.LocalDateTime.now()) else emptyList()
        return Usage(last.entries.sortedByDescending { it.value }.map { it.key }, counts, usual, Habits.calls(ctx).map { it.first })
    }
}

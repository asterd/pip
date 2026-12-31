package app.pip

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Copia dei dati in un file scelto da chi usa Pip. Ripristinare aggiunge e non cancella: note, promemoria e numeri già presenti restano.
 * Restano fuori i permessi, le abitudini e ciò che vale solo su questo telefono.
 */
object Backup {
    private const val KIND = "pip-backup"; private const val VERSION = 1; const val LIMIT = 4 shl 20
    private val local = setOf("on", "voiceService", "tile", "opened", "clipUsed", "nextLove", "thought", "tone", "limited", "reachSeen", "askedPOST_NOTIFICATIONS", "askedREAD_CONTACTS", "askedCALL_PHONE", "askedREAD_CALL_LOG", "x", "y", "side", "copied", "away", "sticky", "stickyX", "stickyY", "loveWait", "said", "cheer", "opens", "openAt")
    private fun p(c: Context, n: String) = c.getSharedPreferences(n, Context.MODE_PRIVATE)
    class Counts(val notes: Int, val reminders: Int, val quick: Int)

    private fun pack(p: SharedPreferences) = JSONObject().apply { p.all.forEach { (k, v) -> if (k !in local && !k.endsWith(".bad")) when (v) {
        is Boolean -> put(k, JSONArray().put("b").put(v)); is Int -> put(k, JSONArray().put("i").put(v)); is Long -> put(k, JSONArray().put("l").put(v))
        is Float -> put(k, JSONArray().put("f").put(v.toDouble())); is String -> put(k, JSONArray().put("s").put(v)); is Set<*> -> put(k, JSONArray().put("x").put(JSONArray(v.toList())))
    } } }

    fun make(c: Context): String = JSONObject().put("kind", KIND).put("version", VERSION)
        .put("notes", JSONArray().apply { NoteStore.shared(c).all().forEach { put(JSONObject().put("id", it.id).put("text", it.text)) } })
        .put("reminders", JSONArray().apply { Reminders.all(c).filter { !it.fired && !it.timer }.forEach { put(JSONObject().put("at", it.at).put("text", it.text).put("loud", it.loud).put("ring", it.ring.name).put("every", it.every.name).put("start", it.start)) } })
        .put("quick", JSONArray().apply { Quick.all(c).forEach { put(JSONObject().put("name", it.name).put("number", it.number)) } })
        .put("shop", JSONArray().apply { Shop.all(c).forEach { put(JSONObject().put("text", it.text).put("taken", it.taken)) } }).put("bond", pack(p(c, "bond"))).put("memory", Recall.json(Recall.known))
        .put("settings", pack(p(c, "pip"))).put("munch", pack(p(c, "munch"))).toString(1)

    /** Il file si legge tutto prima di toccare qualcosa: se è rovinato non cambia nulla e torna null. */
    fun read(s: String): JSONObject? = try { JSONObject(s).takeIf { it.optString("kind") == KIND && it.getInt("version") <= VERSION && plan(it) != null } } catch (e: JSONException) { null }
    private fun JSONObject.list(k: String) = (optJSONArray(k) ?: JSONArray()).let { a -> List(a.length()) { a.getJSONObject(it) } }
    private class Plan(val notes: List<Note>, val reminders: List<Reminder>, val quick: List<Contact>, val pip: Map<String, Any>, val munch: Map<String, Any>, val shop: List<Shop.Item>, val bond: Map<String, Any>, val memory: List<Fact>)
    private fun plan(o: JSONObject) = Plan(o.list("notes").map { Note(it.getLong("id"), it.getString("text")) }, o.list("reminders").map { val at = it.getLong("at"); Reminder(0, at, it.getString("text"), false, start = it.optLong("start", at), ring = Ring.of(it.optString("ring"), it.getBoolean("loud")), every = Every.entries.firstOrNull { e -> e.name == it.optString("every") } ?: Every.ONCE) },
        o.list("quick").map { Contact(it.getString("name"), it.getString("number")) }, open(o.optJSONObject("settings")), open(o.optJSONObject("munch")), o.list("shop").map { Shop.Item(it.getString("text"), it.getBoolean("taken")) }, open(o.optJSONObject("bond")),
        o.list("memory").map { f -> Fact(f.getLong("id"), f.getString("text"), f.getString("place"), f.getJSONArray("times").let { a -> List(a.length()) { a.getLong(it) } }) }.filter { it.times.isNotEmpty() })
    private fun open(o: JSONObject?): Map<String, Any> = o?.keys()?.asSequence()?.filter { it !in local }?.associateWith { k -> o.getJSONArray(k).let { a -> when (a.getString(0)) {
        "b" -> a.getBoolean(1); "i" -> a.getInt(1); "l" -> a.getLong(1); "f" -> a.getDouble(1).toFloat(); "s" -> a.getString(1); "x" -> a.getJSONArray(1).let { x -> (0 until x.length()).map { x.getString(it) }.toSet() }; else -> throw JSONException("Tipo $k") } } }.orEmpty()

    private fun at(ms: Long) = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), java.time.ZoneId.systemDefault())
    fun counts(o: JSONObject) = plan(o).let { Counts(it.notes.size, it.reminders.size, it.quick.size) }

    /** Torna quanti numeri rapidi non ci stavano. */
    fun restore(c: Context, o: JSONObject, now: Long = System.currentTimeMillis()): Int {
        val b = plan(o); NoteStore.shared(c).merge(b.notes)
        val have = Reminders.all(c).map { it.at to it.text }.toSet(); b.reminders.map { r -> if (r.every == Every.ONCE || r.at > now) r else r.copy(at = r.every.next(at(r.start), at(now)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()) }
            .filter { it.at > now && (it.at to it.text) !in have }.forEach { r -> val n = Reminders.add(c, r.at, r.text, false, ring = r.ring, every = r.every); if (r.every != Every.ONCE) Reminders.update(c, n.copy(start = r.start)) }
        val left = b.quick.count { q -> !Quick.put(c, q.name, q.number) && Quick.valid(q.number) && Quick.all(c).none { Quick.key(it.number) == Quick.key(q.number) } }
        // La foto non è nella copia: senza, lo sfondo resta quello di adesso.
        put(p(c, "pip"), b.pip.filterValues { it != Scene.PHOTO.name || Scene.hasPhoto(c) }); put(p(c, "munch"), b.munch); put(p(c, "bond"), b.bond)
        val shop = Shop.all(c); Shop.put(c, shop + b.shop.filter { x -> shop.none { AppSearch.normalize(it.text) == AppSearch.normalize(x.text) } })
        // Di un oggetto vale il posto detto per ultimo; delle azioni si uniscono le date.
        b.memory.sortedBy { it.times.first() }.forEach { f -> val was = Recall.known.firstOrNull { it.place.isEmpty() == f.place.isEmpty() && it.words == f.words }; if (f.place.isEmpty() || was == null || was.times.first() < f.times.first()) Recall.add(c, f) }; return left
    }
    /** Record e stelle non scendono mai; un valore di tipo diverso da quello in uso si salta, altrimenti la lettura fallirebbe. */
    private fun put(p: SharedPreferences, m: Map<String, Any>) = p.edit().apply { m.forEach { (k, v) ->
        val was = p.all[k]; if (was != null && was::class != v::class && !(was is Set<*> && v is Set<*>)) return@forEach
        when (v) {
            is Boolean -> putBoolean(k, v); is Long -> putLong(k, v); is Float -> putFloat(k, v)
            is Int -> putInt(k, if (was is Int) maxOf(was, v) else v)
            is String -> putString(k, if (was !is String) v else if (k.endsWith("Stars")) best(was, v) else if (k.endsWith("Times")) quickest(was, v) else v)
            is Set<*> -> putStringSet(k, (v + (was as? Set<*>).orEmpty()).map { "$it" }.toSet())
        }
    } }.commit()
    /** Tempi separati da virgole: di ognuno resta il più basso, e 0 vuol dire mai fatto. */
    private fun quickest(a: String, b: String): String {
        val (x, y) = listOf(a, b).map { s -> s.split(',').map { it.toIntOrNull() ?: 0 } }
        return List(maxOf(x.size, y.size)) { i -> listOf(x.getOrElse(i) { 0 }, y.getOrElse(i) { 0 }).filter { it > 0 }.minOrNull() ?: 0 }.joinToString(",")
    }
    private fun best(a: String, b: String) = String(CharArray(maxOf(a.length, b.length)) { i -> maxOf(a.getOrElse(i) { '0' }, b.getOrElse(i) { '0' }) })
}

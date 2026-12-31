package app.pip

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Abitudini: quante volte apri ogni app per ora del giorno, separando feriali e weekend.
 * Solo conteggi, solo su questo telefono. Si aggiorna quando apri Pip, senza lavoro in background.
 */
object Habits {
    private const val SLOTS = 48
    private const val HALF_LIFE = 14 * 86_400_000L
    private fun prefs(c: Context) = c.getSharedPreferences("habits", Context.MODE_PRIVATE)

    fun on(c: Context) = prefs(c).getBoolean("on", true)
    fun setOn(c: Context, v: Boolean) { if (!v) forget(c); prefs(c).edit().putBoolean("on", v).commit() }
    /** Cancella tutto e riparte da adesso, senza rileggere il passato. */
    fun forget(c: Context) { val on = on(c); prefs(c).edit().clear().putBoolean("on", on).putLong("until", System.currentTimeMillis()).commit() }

    fun slot(t: LocalDateTime) = t.hour + if (t.dayOfWeek >= DayOfWeek.SATURDAY) 24 else 0
    fun until(c: Context) = prefs(c).getLong("until", 0)

    fun table(c: Context): Map<String, FloatArray> {
        val o = prefs(c).table("apps")
        return o.keys().asSequence().associateWith { k -> o.optJSONArray(k).let { a -> FloatArray(SLOTS) { (a?.optDouble(it, 0.0) ?: 0.0).toFloat() } } }
    }

    /** Aggiunge le aperture nuove (app, istante). Il passato pesa sempre meno: ogni due settimane la metà. */
    fun learn(c: Context, opens: List<Pair<String, Long>>, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()) {
        if (!on(c)) return
        val last = until(c); val fresh = opens.filter { it.second in (last + 1)..now }
        val t = table(c).toMutableMap()
        if (last > 0) { val k = Math.pow(.5, (now - last).coerceAtLeast(0).toDouble() / HALF_LIFE).toFloat(); t.values.forEach { a -> for (i in a.indices) a[i] *= k } }
        for ((p, at) in fresh) t.getOrPut(p) { FloatArray(SLOTS) }[slot(LocalDateTime.ofInstant(Instant.ofEpochMilli(at), zone))] += 1f
        val o = JSONObject()
        t.filter { it.value.sum() > .3f }.forEach { (k, a) -> o.put(k, JSONArray().apply { a.forEach { put((it * 100).toInt() / 100.0) } }) }
        prefs(c).edit().putString("apps", o.toString()).putLong("until", now).apply()
    }

    /** Le app che apri di solito a quest'ora. Vuoto finché non c'è abbastanza storia. */
    fun usual(t: Map<String, FloatArray>, now: LocalDateTime, max: Int = 5): List<String> {
        val h = now.hour; val shift = slot(now) - h; val other = 24 - shift
        fun score(a: FloatArray) = a[shift + h] + .5f * (a[shift + (h + 1) % 24] + a[shift + (h + 23) % 24]) + .25f * a[other + h]
        return t.map { it.key to score(it.value) }.filter { it.second >= 2f }.sortedByDescending { it.second }.take(max).map { it.first }.takeIf { it.size >= 3 }.orEmpty()
    }

    fun rhythm(t: Map<String, FloatArray>) = FloatArray(24) { h -> t.values.sumOf { (it[h] + it[h + 24]).toDouble() }.toFloat() }

    // ---- Timer ----

    fun usedTimer(c: Context, minutes: Int) {
        if (!on(c) || minutes !in 1..600) return
        val o = prefs(c).table("timers"); o.put("$minutes", o.optInt("$minutes") + 1)
        val log = (timerLog(c) + (minutes to System.currentTimeMillis())).takeLast(60)
        prefs(c).edit().putString("timers", o.toString()).putString("timerLog", log.joinToString(",") { "${it.first}:${it.second}" }).apply()
    }
    /** Durata e ora degli ultimi timer: serve a proporre quello solito al momento giusto. */
    fun timerLog(c: Context): List<Pair<Int, Long>> = prefs(c).getString("timerLog", null).orEmpty().split(',').mapNotNull { s -> val m = s.substringBefore(':').toIntOrNull(); val t = s.substringAfter(':').toLongOrNull(); if (m == null || t == null) null else m to t }
    /** Sei durate: prima quelle che usi davvero (almeno due volte), poi le classiche. In ordine crescente. */
    fun timers(c: Context): List<Int> {
        val o = prefs(c).table("timers")
        val mine = o.keys().asSequence().map { it.toInt() to o.getInt(it) }.filter { it.second >= 2 }.sortedByDescending { it.second }.take(4).map { it.first }.toList()
        return (mine + listOf(5, 10, 15, 3, 30, 1).filter { it !in mine }).take(6).sorted()
    }

    // ---- Chiamate ----

    fun canCalls(c: Context) = c.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    /** Chi senti più spesso negli ultimi 60 giorni. Il registro si legge al momento e non si copia. */
    fun calls(c: Context, max: Int = 5): List<Pair<Contact, Int>> {
        if (!on(c) || !canCalls(c)) return emptyList()
        val names = HashMap<String, String>(); val numbers = HashMap<String, String>(); val n = HashMap<String, Int>()
        c.contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE), "${CallLog.Calls.DATE} > ?",
            arrayOf("${System.currentTimeMillis() - 60 * 86_400_000L}"), "${CallLog.Calls.DATE} DESC")?.use {
            while (it.moveToNext()) {
                val type = it.getInt(2); if (type != CallLog.Calls.OUTGOING_TYPE && type != CallLog.Calls.INCOMING_TYPE) continue
                val number = it.getString(0)?.takeIf { s -> s.count { d -> d.isDigit() } >= 3 } ?: continue
                val key = number.filter { d -> d.isDigit() }.takeLast(9)
                n.merge(key, 1, Int::plus); numbers.putIfAbsent(key, number); it.getString(1)?.takeIf { s -> s.isNotBlank() }?.let { s -> names.putIfAbsent(key, s) }
            }
        }
        return n.entries.filter { it.value >= 2 }.sortedByDescending { it.value }.take(max).map { Contact(names[it.key] ?: numbers[it.key]!!, numbers[it.key]!!) to it.value }
    }
}

/** Quello che Pip ha imparato, in chiaro, con il modo di spegnerlo e cancellarlo. */
class HabitsActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var column: LinearLayout
    private var sure = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Palette.app(this)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; pad(20, 20) }
        setContentView(backed(ScrollView(this).apply {
            setBackgroundColor(p.card); clipToPadding = false; addView(column)
            setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        }))
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (p.dark) 0 else light, light)
    }
    override fun onResume() { super.onResume(); load() }
    override fun onRequestPermissionsResult(c: Int, ps: Array<String>, r: IntArray) = load()

    private fun load() = Hub.get(this).load { apps, _, granted, _ ->
        if (isDestroyed) return@load
        val time = if (granted) getSystemService(UsageStatsManager::class.java).run { val now = System.currentTimeMillis(); queryAndAggregateUsageStats(now - 7 * 86_400_000L, now) }.mapValues { it.value.totalTimeInForeground } else emptyMap()
        show(apps, time, Habits.table(this), if (Habits.canCalls(this)) Habits.calls(this) else emptyList(), granted)
    }

    private fun space(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    private fun title(s: String) = column.addView(label(s, 18f, p.text, true).apply { isAccessibilityHeading = true }, space(32))
    private fun text(s: String, top: Int = 10) = column.addView(label(s, 15f, p.muted).apply { setLineSpacing(dp(4f), 1f) }, space(top))
    private fun button(s: String, color: Int, act: () -> Unit) = column.addView(label(s, 16f, color, true).apply {
        gravity = Gravity.CENTER; minimumHeight = dp(52); background = tappable(p.ripple, dp(18f), round(p.field, dp(18f))); setOnClickListener { act() }
    }, space(12))

    fun show(apps: List<AppEntry>, time: Map<String, Long>, table: Map<String, FloatArray>, calls: List<Pair<Contact, Int>>, granted: Boolean) {
        column.removeAllViews()
        column.addView(label(tr(R.string.habits), 30f, p.text, true))
        text(tr(R.string.habits_intro))
        if (Habits.on(this)) {
            title(tr(R.string.most_used))
            val byPkg = apps.associateBy { it.pkg }
            val top = time.entries.filter { it.key in byPkg && it.value >= 60_000 }.sortedByDescending { it.value }.take(6)
            if (top.isEmpty()) text(if (granted) tr(R.string.few_data) else tr(R.string.need_usage))
            top.forEach { (k, ms) -> row(byPkg.getValue(k), ms, top[0].value) }

            val r = Habits.rhythm(table)
            title(tr(R.string.rhythm))
            if (r.sum() < 20) text(tr(R.string.rhythm_few)) else {
                val peak = r.indices.maxBy { r[it] }
                text(tr(R.string.peak, Brain.clock(peak, 0), Brain.clock((peak + 1) % 24, 0)))
                column.addView(Bars(r), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)).apply { topMargin = dp(14) })
            }

            title(tr(R.string.frequent))
            if (!Habits.canCalls(this)) {
                text(tr(R.string.calls_why))
                button(tr(R.string.calls_allow), p.accentText) { allow(Manifest.permission.READ_CALL_LOG, 3) }
            } else if (calls.isEmpty()) text(tr(R.string.calls_few))
            else calls.forEach { (c, n) -> column.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56); background = tappable(p.ripple, dp(16f))
                addView(initials(context, c.name, p, 40))
                addView(label(c.name, 16f, p.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) })
                addView(label(resources.getQuantityString(R.plurals.calls, n, n), 14f, p.muted))
                setOnClickListener { Hub.get(context).start(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", c.number, null))) }
            }, space(4)) }
        }
        title(tr(R.string.your_data))
        button(if (Habits.on(this)) tr(R.string.habits_stop) else tr(R.string.habits_start), p.text) { Habits.setOn(this, !Habits.on(this)); sure = false; load() }
        if (Habits.on(this)) button(if (sure) tr(R.string.confirm_delete) else tr(R.string.delete_data), if (sure) p.accentText else p.text) { if (sure) Habits.forget(this); sure = !sure; load() }
    }

    private fun row(a: AppEntry, ms: Long, max: Long) = column.addView(LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        val icon = android.widget.ImageView(context); Hub.get(context).icon(a) { icon.setImageBitmap(it) }
        addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(context).apply {
                addView(label(a.label, 16f, p.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val m = ms / 60_000; addView(label(if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min", 14f, p.muted))
            })
            addView(object : View(context) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ACCENT }
                override fun onDraw(c: Canvas) { val h = height.toFloat(); c.drawRoundRect(0f, 0f, maxOf(h, width * ms.toFloat() / max), h, h / 2, h / 2, paint) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(5)).apply { topMargin = dp(7) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) })
    }, space(16))

    @SuppressLint("ViewConstructor")
    private inner class Bars(val v: FloatArray) : View(this) {
        private val bar = Paint(Paint.ANTI_ALIAS_FLAG); private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.muted; textSize = dp(12f); textAlign = Paint.Align.CENTER }
        init { contentDescription = tr(R.string.chart_opens) }
        override fun onDraw(c: Canvas) {
            val top = v.max(); val step = width / 24f; val w = step * .62f; val floor = height - dp(22f)
            for (h in 0..23) {
                val x = step * (h + .5f); val y = maxOf(dp(3f), floor * v[h] / top)
                bar.color = if (v[h] == top) ACCENT else if (p.dark) 0xFF55555F.toInt() else 0xFFC9C9D2.toInt()
                c.drawRoundRect(x - w / 2, floor - y, x + w / 2, floor, w / 2, w / 2, bar)
                if (h % 6 == 0) c.drawText("$h", x, height - dp(4f), type)
            }
        }
    }
}

/** Cerchio con le iniziali del contatto. */
fun initials(c: Context, name: String, p: Palette, size: Int): View {
    val s = AppSearch.words(name).filter { it[0].isLetter() }.take(2).joinToString("") { it[0].uppercase() }.ifEmpty { "#" }
    return c.label(s, size * .36f, p.accentText, true).apply {
        gravity = Gravity.CENTER; background = round(if (p.dark) 0xFF4A2F26.toInt() else 0xFFFFE4D9.toInt(), c.dp(size / 2f)); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = LinearLayout.LayoutParams(c.dp(size), c.dp(size))
    }
}

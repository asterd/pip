package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Traguardi di "Fame di numeri": si sbloccano una volta sola. */
enum class Goal(val title: Int, val how: Int, val done: (MunchBook) -> Boolean) {
    FIRST(R.string.g1, R.string.g1_how, { it.dishes >= 1 }), HUNDRED(R.string.g2, R.string.g2_how, { it.dishes >= 100 }), THOUSAND(R.string.g3, R.string.g3_how, { it.dishes >= 1000 }),
    FIVE(R.string.g4, R.string.g4_how, { it.longest >= 5 }), SEVEN(R.string.g5, R.string.g5_how, { it.longest >= 7 }), COMBO(R.string.g6, R.string.g6_how, { it.combo >= 4 }),
    LEVEL5(R.string.g7, R.string.g7_how, { it.level >= 5 }), LEVEL10(R.string.g8, R.string.g8_how, { it.level >= 10 }), GOLD(R.string.g9, R.string.g9_how, { it.golds >= 10 }),
    MIXED(R.string.g10, R.string.g10_how, { it.mixed >= 1 }), DAILY(R.string.g11, R.string.g11_how, { it.last > 0 }), WEEK(R.string.g12, R.string.g12_how, { it.streak >= 7 })
}

/** Memoria del gioco: statistiche, sfida del giorno, partita in sospeso e traguardi. */
class MunchBook(c: Context) {
    private val prefs = c.getSharedPreferences("munch", Context.MODE_PRIVATE)
    private fun n(k: String) = prefs.getInt(k, 0)
    private fun put(k: String, v: Int) = prefs.edit().putInt(k, v).apply()
    val games get() = n("games"); val dishes get() = n("dishes"); val longest get() = n("longest"); val combo get() = n("combo"); val level get() = n("level"); val golds get() = n("golds"); val mixed get() = n("mixed")
    /** Ultimo giorno di sfida completato, in giorni dal 1970. */
    val last get() = n("day"); val dayScore get() = n("dayScore"); val streak get() = n("streak")
    fun streak(today: Int) = if (last >= today - 1) streak else 0
    fun played(today: Int) = last == today
    var sound get() = prefs.getBoolean("sound", true); set(v) = prefs.edit().putBoolean("sound", v).apply()
    /** Le prime mosse guidate sono già state fatte. */
    var learned get() = prefs.getBoolean("learned", false); set(v) = prefs.edit().putBoolean("learned", v).apply()
    var saved: String? get() = prefs.getString("saved", null); set(v) = prefs.edit().putString("saved", v).apply()

    /** Stelline dei rompicapo, una cifra ciascuno. Se ne può saltare uno, non due. */
    private fun plates() = (prefs.getString("puzzleStars", null) ?: "").padEnd(Puzzle.COUNT, '0')
    fun plate(n: Int) = plates()[n - 1].digitToIntOrNull()?.coerceIn(0, 3) ?: 0
    val solved get() = (1..Puzzle.COUNT).count { plate(it) > 0 }
    fun open(n: Int) = n <= 2 || plate(n) > 0 || plate(n - 1) > 0 || plate(n - 2) > 0
    fun solve(n: Int, stars: Int) { if (stars > plate(n)) prefs.edit().putString("puzzleStars", plates().replaceRange(n - 1, n, "$stars")).apply() }

    fun started() = put("games", games + 1)
    fun bite(m: Munch, meal: Munch.Meal): List<Goal> {
        put("dishes", dishes + 1); put("longest", maxOf(longest, m.longest)); put("combo", maxOf(combo, m.combo)); put("level", maxOf(level, m.level))
        if (meal.gold) put("golds", golds + 1); if (meal.mixed) put("mixed", mixed + 1)
        return fresh()
    }
    fun daily(today: Int, score: Int): List<Goal> {
        if (last != today) { put("streak", if (last == today - 1) streak + 1 else 1); put("dayScore", score); put("day", today) }
        return fresh()
    }
    fun has(g: Goal) = g.name in prefs.getStringSet("goals", emptySet())!!
    private fun fresh(): List<Goal> {
        val new = Goal.entries.filter { !has(it) && it.done(this) }
        if (new.isNotEmpty()) prefs.edit().putStringSet("goals", prefs.getStringSet("goals", emptySet())!! + new.map { it.name }).apply()
        return new
    }
    companion object { fun today() = LocalDate.now().toEpochDay().toInt() }
}

/** Prima schermata di "Fame di numeri": modalità, statistiche e traguardi. */
@SuppressLint("ViewConstructor")
class MunchHome(ctx: Context, private val puzzles: () -> Unit = {}, private val play: (Munch.Mode) -> Unit) : ScrollView(ctx) {
    private val p = Palette.app(ctx); private val book = MunchBook(ctx); private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT; private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; pad(20, 24) }
    init {
        setBackgroundColor(p.card); clipToPadding = false; isFillViewport = true; addView(column)
        setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        render()
    }
    private fun space(top: Int) = LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(top) }
    private fun head(s: String) = column.addView(context.label(s, 18f, p.text, true).apply { isAccessibilityHeading = true }, space(30))

    private fun card(title: String, sub: String, right: String?, main: Boolean, act: () -> Unit) = column.addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; pad(20, 18); setOnClickListener { act() }
        background = tappable(p.ripple, context.dp(24f), round(if (main) ACCENT else p.field, context.dp(24f)))
        val ink = if (main) 0xFF1B1310.toInt() else p.text
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(context.label(title, 19f, ink, true)); addView(context.label(sub, 14f, if (main) ink else p.muted).apply { setLineSpacing(context.dp(2f), 1f) }, space(5))
        }, LinearLayout.LayoutParams(0, wrap, 1f))
        if (right != null) addView(context.label(right, 18f, if (main) ink else p.accentText, true).apply { setPadding(context.dp(12), 0, 0, 0) })
    }, space(10))

    private fun line(title: String, value: String, act: (() -> Unit)? = null) = column.addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = context.dp(if (act != null) 52 else 40)
        addView(context.label(title, 16f, p.text), LinearLayout.LayoutParams(0, wrap, 1f)); addView(context.label(value, 16f, if (act != null) p.accentText else p.muted, true))
        if (act != null) { background = tappable(p.ripple, context.dp(14f)); setOnClickListener { act() } }
    }, LinearLayout.LayoutParams(match, wrap))

    private fun render() {
        column.removeAllViews(); val today = MunchBook.today(); val best = context.getSharedPreferences("pip", Context.MODE_PRIVATE).getInt(Game.MUNCH.key, 0)
        column.addView(context.label(tr(R.string.g_munch), 30f, p.text, true).apply { isAccessibilityHeading = true })
        column.addView(context.label(tr(R.string.g_munch_how), 15f, p.muted), space(8))
        column.addView(android.view.View(context), LinearLayout.LayoutParams(1, context.dp(10)))
        card(tr(R.string.m_classic), tr(R.string.m_classic_how), if (best > 0) "$best" else null, true) { play(Munch.Mode.CLASSIC) }
        card(tr(R.string.z_title), tr(R.string.z_how), tr(R.string.z_solved, book.solved, Puzzle.COUNT), false) { puzzles() }
        val streak = book.streak(today)
        if (book.played(today)) card(tr(R.string.m_daily), tr(R.string.m_daily_done, book.dayScore) + if (streak > 1) "\n" + tr(R.string.m_streak, streak) else "", null, false) { share() }
        else card(tr(R.string.m_daily), if (streak > 1) tr(R.string.m_streak, streak) else tr(R.string.m_daily_how), null, false) { play(Munch.Mode.DAILY) }
        val old = Munch.load(book.saved)
        card(tr(R.string.m_calm), if (old != null) tr(R.string.m_calm_saved, old.level, old.score) else tr(R.string.m_calm_how), null, false) { play(Munch.Mode.CALM) }
        column.addView(android.view.View(context), LinearLayout.LayoutParams(1, context.dp(12)))
        if (old != null) line(tr(R.string.m_calm), tr(R.string.m_restart)) { book.saved = null; play(Munch.Mode.CALM) }
        if (book.learned) line(tr(R.string.m_learn), tr(R.string.open)) { book.learned = false; play(Munch.Mode.CLASSIC) }
        line(tr(R.string.m_sound), tr(if (book.sound) R.string.m_on else R.string.m_off)) { book.sound = !book.sound; render() }
        if (book.dishes > 0) {
            head(tr(R.string.m_stats)); column.addView(android.view.View(context), LinearLayout.LayoutParams(1, context.dp(6)))
            line(tr(R.string.m_games), "${book.games}"); line(tr(R.string.m_dishes), "${book.dishes}"); line(tr(R.string.m_longest), "${book.longest}"); line(tr(R.string.m_level), "${book.level}")
        }
        head(tr(R.string.m_goals, Goal.entries.count { book.has(it) }, Goal.entries.size))
        for (g in Goal.entries.sortedByDescending { book.has(it) }) column.addView(LinearLayout(context).apply {
            val on = book.has(g); gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER; background = round(if (on) ACCENT else p.field, context.dp(20f)); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                if (on) { setImageResource(R.drawable.ic_check); setColorFilter(0xFF1B1310.toInt()) }
            }, LinearLayout.LayoutParams(context.dp(40), context.dp(40)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; addView(context.label(tr(g.title), 16f, if (on) p.text else p.muted, true)); addView(context.label(tr(g.how), 14f, p.muted), space(4))
            }, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = context.dp(14) })
            if (on) stateDescription = tr(R.string.done)
        }, space(14))
    }

    private fun share() {
        val day = LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(resources.configuration.locales[0]))
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tr(R.string.m_share, day, book.dayScore))
        try { context.startActivity(Intent.createChooser(i, null)) } catch (e: android.content.ActivityNotFoundException) { android.util.Log.w("Pip", "Condivisione non disponibile", e) }
    }
}

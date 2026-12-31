package app.pip

import android.app.Activity
import android.content.Context
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.LocalDateTime
import java.time.ZoneId

/** Suggerimenti: compaiono quando servono, spariscono quando non sono graditi. */
class HintsTest : Screens() {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val day = 86_400_000L
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    // Mercoledì sera.
    private val eve = LocalDateTime.of(2026, 5, 6, 20, 30)
    @Before fun clean() { for (n in listOf("hints", "habits", "bond", "shop", "pip", "memory", "reminders")) c.getSharedPreferences(n, 0).edit().clear().commit(); Recall.load(c); Reminders.all(c).forEach { Reminders.remove(c, it.id) } }

    @Test fun timerSolito() {
        fun log(vararg d: Long) = d.map { 10 to ms(eve.minusDays(it).plusMinutes(it * 7)) }
        assertNull(Hints.timer(log(1, 2, 3), eve)); assertEquals(10, Hints.timer(log(1, 2, 4, 6), eve)); assertNull("Altra ora", Hints.timer(log(1, 2, 4, 6), eve.minusHours(5))); assertNull("Già usato", Hints.timer(log(1, 2, 4, 6) + (10 to ms(eve.minusHours(1))), eve)); assertNull("Vecchio", Hints.timer(log(15, 16, 17, 18), eve))
        assertEquals("A cavallo della mezzanotte", 5, Hints.timer((2L..5).map { 5 to ms(LocalDateTime.of(2026, 5, 6, 23, 50).minusDays(it)) }, LocalDateTime.of(2026, 5, 6, 0, 20)))
        repeat(3) { Habits.usedTimer(c, 10) }; assertEquals(3, Habits.timerLog(c).size); Habits.forget(c); assertTrue(Habits.timerLog(c).isEmpty())
    }

    @Test fun batteria() {
        val wake = ms(LocalDateTime.of(2026, 5, 7, 6, 30)); val at = eve.withHour(22)
        assertTrue(Hints.charge(c, at, 18, false, wake)!!.text.let { "18%" in it && "6:30" in it }); assertNull(Hints.charge(c, at, 18, true, wake)); assertNull(Hints.charge(c, at, 60, false, wake)); assertNull(Hints.charge(c, at, 18, false, null)); assertNull(Hints.charge(c, at.withHour(15), 18, false, wake)); assertNull(Hints.charge(c, at, 18, false, wake + 2 * day))
    }

    @Test fun ripetizioni() {
        fun did(vararg ago: Long) = Recall.save(c, listOf(Fact(1, "Cambiato il filtro", "", ago.map { ms(eve) - it * day })))
        did(34, 64, 94); val t = Hints.best(c, eve)!!; assertEquals(Hints.Kind.PACE, t.kind); assertTrue(t.text, "34" in t.text && "30" in t.text)
        did(20, 50, 80); assertNull(Hints.best(c, eve)); did(34, 64); assertNull("Troppo poco", Hints.best(c, eve)); did(200, 230, 260); assertNull("Abbandonato", Hints.best(c, eve))
        assertEquals(LocalDateTime.of(2026, 5, 9, 10, 0), Hints.day(eve)); assertEquals(LocalDateTime.of(2026, 5, 10, 10, 0), Hints.day(LocalDateTime.of(2026, 5, 9, 11, 0)))
        // Un no basta per tre giorni, due per sempre; riaccendendo si ricomincia.
        did(34, 64, 94); assertFalse(Hints.refuse(c, t, ms(eve))); assertNull(Hints.best(c, eve.plusDays(2))); assertNotNull(Hints.best(c, eve.plusDays(4))); assertTrue(Hints.refuse(c, t, ms(eve.plusDays(4)))); assertNull(Hints.best(c, eve.plusDays(20)))
        Hints.setOn(c, false); assertNull(Hints.best(c, eve)); Hints.setOn(c, true); assertNotNull(Hints.best(c, eve))
        // Ignorato per giorni, si fa da parte per una settimana.
        for (d in 0L..3) Hints.seen(c, t, eve.toLocalDate().plusDays(d)); assertNull(Hints.best(c, eve.plusDays(4))); assertNotNull(Hints.best(c, eve.plusDays(11)))
        // Fuori dal pannello uno al giorno.
        Hints.setOn(c, true); assertNotNull(Hints.outside(c, eve)); assertNull(Hints.outside(c, eve.plusMinutes(9))); assertNotNull(Hints.outside(c, eve.plusDays(1))); Hints.seen(c, t, eve.toLocalDate().plusDays(2)); assertNull("Già visto nel pannello", Hints.outside(c, eve.plusDays(2)))
    }

    @Test fun spesaERinvii() {
        Shop.add(c, listOf("Latte", "Pane", "Uova")); assertNull(Hints.best(c, eve)); assertEquals(Hints.Kind.SHOP, Hints.best(c, LocalDateTime.of(2026, 5, 9, 9, 30))?.kind); Shop.flip(c, "Pane"); assertNull(Hints.best(c, LocalDateTime.of(2026, 5, 9, 9, 30)))
        var r = Reminders.add(c, System.currentTimeMillis(), "Chiamare Anna", false); repeat(2) { Reminders.snooze(c, r.id); r = Reminders.all(c).single() }; assertEquals(2, r.late); assertNull(Hints.best(c)?.takeIf { it.kind == Hints.Kind.STUCK }); Reminders.snooze(c, r.id, 1)
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = panel(a); val seen = texts(v); val tip = Hints.best(c)
        // Vicino a mezzanotte il rinvio cade già domani e non c'è nulla da proporre.
        if (tip?.kind == Hints.Kind.STUCK) { assertTrue("$seen", seen.any { "Chiamare Anna" in it && "3" in it }); shot(v, "h-rinvii"); press(v, tip.yes); val n = Reminders.all(c).single(); assertEquals(java.time.LocalDate.now().plusDays(1).atTime(9, 0), n.local()); assertEquals(0, n.late); assertNull(Hints.best(c)) }
    }

    @Test fun pannello() {
        val now = System.currentTimeMillis(); Recall.save(c, listOf(Fact(1, "Cambiato il filtro", "", listOf(34L, 64L, 94L).map { now - it * day })))
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); var v = panel(a); shot(v, "h-filtro"); val t = Hints.best(c)!!; press(v, t.yes); assertEquals("Cambiato il filtro?", Reminders.all(c).single().text); shot(v, "h-preso"); assertNull(Hints.best(c)); press(v, a.getString(R.string.undo)); assertTrue(Reminders.all(c).isEmpty())
        clean(); val l = LocalDateTime.now(); c.getSharedPreferences("habits", 0).edit().putString("timerLog", (1L..5).joinToString(",") { "10:" + ms(l.minusDays(it)) }).commit()
        v = panel(a); shot(v, "h-timer"); press(v, a.getString(R.string.tip_timer_yes)); val r = Reminders.all(c).single(); assertTrue(r.timer); assertEquals(10, Reminders.length(r))
        clean(); c.getSharedPreferences("habits", 0).edit().putString("timerLog", (1L..5).joinToString(",") { "10:" + ms(l.minusDays(it)) }).commit(); v = panel(a); val x = all(v).first { it.contentDescription == a.getString(R.string.tip_no) }; x.performClick(); assertFalse(texts(v).contains(a.getString(R.string.tip_timer_yes))); shot(v, "h-no")
    }
    private fun all(v: android.view.View): List<android.view.View> = listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun texts(v: android.view.View) = all(v).mapNotNull { (it as? android.widget.TextView)?.text?.toString() }
    private fun press(v: android.view.View, s: String) { val t = all(v).first { (it as? android.widget.TextView)?.text?.toString() == s }; assertTrue(s, t.performClick()) }

    @Test fun battute() {
        val m = LocalDateTime.of(2026, 5, 4, 9, 0); val v = Vibe.of(9, 80, false); fun set(id: Int) = c.resources.getStringArray(id).toSet()
        val said = (1..40).map { Wit.hello(c, v, m) }.toSet(); assertTrue("$said", said.all { it in set(R.array.wit_monday) || it == v.hello(c) }); assertTrue(said.size > 2)
        // Frasi diverse prima di ripetersi.
        c.getSharedPreferences("pip", 0).edit().clear().commit(); val n = set(R.array.thoughts).size; assertEquals(n, (1..n).map { Wit.thought(c) }.toSet().size)
        // Più confidenza, più libertà.
        assertTrue((1..60).none { Wit.thought(c) in set(R.array.thoughts_friend) + set(R.array.thoughts_close) }); c.getSharedPreferences("bond", 0).edit().putInt("hearts", Bond.need(6)).commit(); assertTrue((1..60).any { Wit.thought(c) in set(R.array.thoughts_close) })
        // Batteria scarica: l'informazione viene prima della battuta.
        val low = Vibe.of(9, 9, false); Wit.cheer(c); assertEquals(low.hello(c), Wit.hello(c, low)); assertTrue(Wit.hello(c, v) in set(R.array.wit_record)); assertFalse(Wit.hello(c, v) in set(R.array.wit_record))
        repeat(3) { Wit.met(c) }; assertTrue(Wit.hello(c, v) in set(R.array.wit_again))
    }

    /** Dal bordo: il fumetto si apre con un tocco, e non esce due volte. */
    @Test fun fuori() {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); c.getSharedPreferences("pip", 0).edit().putBoolean("on", true).commit(); Recall.save(c, listOf(Fact(1, "Cambiato il filtro", "", listOf(34L, 64L, 94L).map { System.currentTimeMillis() - it * day })))
        val s = Robolectric.buildService(PipService::class.java).create().startCommand(0, 1).get(); fun f(n: String) = PipService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(s)
        try {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)); val say = PipService::class.java.getDeclaredMethod("say", String::class.java, Boolean::class.java).apply { isAccessible = true }
            say.invoke(s, Hints.best(c)!!.text, true); val b = f("bubble") as android.widget.TextView; assertTrue("filtro" in b.text); b.performClick(); assertNull(f("bubble")); assertNotNull(f("panel")); assertEquals("Non conta come messaggio rifiutato", 1, c.getSharedPreferences("pip", 0).getInt("loveWait", 1))
        } finally { s.onDestroy(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false); clean() }
    }
}

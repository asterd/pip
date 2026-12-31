package app.pip

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w411dp-h891dp-420dpi")
class ExtraTest {
    private val now = LocalDateTime.of(2026, 5, 6, 10, 20)
    private val c: Context get() = RuntimeEnvironment.getApplication()
    @After fun back() { Brain.lang = "it" }
    private fun ask(q: String) = Brain.answer(q, now)
    private fun does(q: String, k: Answer.Kind, arg: String = "") { val a = ask(q) as? Answer.Do; assertEquals("$q: ${ask(q)}", k, a?.kind); assertEquals(q, arg, a?.arg); assertNull(q, Brain.command(q)) }
    private fun hours(q: String, every: Every, text: String) { val a = ask(q) as Answer.Remind; assertEquals(q, every, a.every); assertEquals(q, text, a.text); assertEquals(q, now.plusHours(every.gap.toLong()), a.at) }

    @Test fun frasi() {
        does("spesa", Answer.Kind.SHOP); does("Aggiungi latte, uova e pane alla spesa", Answer.Kind.SHOP, "+Latte\nUova\nPane"); does("spesa: caffè", Answer.Kind.SHOP, "+Caffè"); does("togli latte dalla lista", Answer.Kind.SHOP, "-latte")
        does("respira", Answer.Kind.CALM); does("concentrati 45 minuti", Answer.Kind.FOCUS, "45"); does("ehi Pip, pomodoro", Answer.Kind.FOCUS, "25"); does("tu e pip", Answer.Kind.BOND)
        hours("ricordami di bere ogni 2 ore", Every.HOURS2, "Bere"); hours("ricordami ogni ora di alzarmi", Every.HOUR, "Alzarmi"); hours("Avvisami ogni tre ore: collirio", Every.HOURS3, "Collirio")
        // Queste restano ciò che erano.
        assertTrue(Brain.command("segna comprare il latte") is Brain.Jot); assertEquals(Every.DAY, (ask("ricordami ogni giorno alle 9 di bere") as Answer.Remind).every); assertTrue(ask("aggiungi al calendario cena venerdì alle 20").let { it is Answer.Do && it.kind == Answer.Kind.PHONE })
        Brain.lang = "en"
        does("add milk and eggs to the shopping list", Answer.Kind.SHOP, "+Milk\nEggs"); does("shopping list", Answer.Kind.SHOP); does("focus for 50 min", Answer.Kind.FOCUS, "50"); does("I’m stressed", Answer.Kind.CALM); hours("remind me to drink every 2 hours", Every.HOURS2, "Drink"); hours("remind me every hour to stand up", Every.HOUR, "Stand up")
        Brain.lang = "es"
        does("añade leche y huevos a la compra", Answer.Kind.SHOP, "+Leche\nHuevos"); does("compra", Answer.Kind.SHOP); does("concéntrate 25 min", Answer.Kind.FOCUS, "25"); does("respira", Answer.Kind.CALM); hours("recuérdame beber agua cada 2 horas", Every.HOURS2, "Beber agua")
    }

    @Test fun soloDiGiorno() {
        val first = LocalDateTime.of(2026, 5, 6, 9, 30); var at = first
        repeat(200) { at = Every.HOURS4.next(first, at); assertTrue("$at", at.hour in 8..22) }
        assertEquals(LocalDateTime.of(2026, 5, 7, 8, 30), Every.HOUR.next(first, LocalDateTime.of(2026, 5, 6, 21, 40)))
    }

    @Test fun spesa() {
        Shop.add(c, listOf("Latte", "Uova")); Shop.flip(c, "Latte"); assertEquals(1, Shop.left(c)); assertEquals("Uova", Shop.all(c)[0].text)
        Shop.add(c, listOf("latte", "Pane", "pane")); assertEquals(3, Shop.left(c)); assertTrue(Shop.remove(c, "UOVA")); assertTrue(!Shop.remove(c, "riso"))
        Bond.gain(c, Bond.Gain.DAY); val copy = Backup.make(c); Shop.flip(c, "Pane"); Shop.clean(c); assertEquals(1, Shop.all(c).size); Backup.restore(c, Backup.read(copy)!!); assertEquals(listOf("latte", "Pane"), Shop.all(c).map { it.text }); assertEquals(5, Bond.hearts(c))
    }

    @Test fun amicizia() {
        for (l in 2..Bond.TOP) { assertEquals(l, Bond.level(Bond.need(l))); assertEquals(l - 1, Bond.level(Bond.need(l) - 1)) }
        repeat(50) { Bond.gain(c, Bond.Gain.CUDDLE, 10) }; assertEquals(4, Bond.hearts(c)); assertEquals(1, Bond.days(c))
        var up = 0; for (d in 11L..60L) for (g in Bond.Gain.entries) repeat(9) { if (Bond.gain(c, g, d) != null) up++ }
        assertEquals(Bond.level(c) - 1, up); assertEquals(51, Bond.days(c)); assertTrue(Outfit.entries.all { it.level <= Bond.TOP })
    }

    @Test fun concentrazione() {
        val r = Reminders.focus(c, 50); assertEquals(1, Reminders.all(c).size); Reminders.fire(c, r.id); assertEquals(1, Reminders.focused(c))
        Reminders.after(c, r.id); val b = Reminders.all(c).single(); assertEquals(2, b.phase); assertEquals(10, Reminders.length(b)); Reminders.fire(c, b.id); Reminders.after(c, b.id); assertEquals(50, Reminders.length(Reminders.all(c).single())); assertEquals(1, Reminders.focused(c))
    }

    /** In un altro fuso "alle 9" resta alle 9; un timer no. */
    @Test fun viaggio() {
        val was = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Rome")); val at = LocalDateTime.now().plusDays(2).withHour(9).withMinute(0).withSecond(0).withNano(0)
            val r = Reminders.add(c, at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), "Medicina", false); val t = Reminders.add(c, System.currentTimeMillis() + 7_200_000, "Timer", true)
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York")); Reminders.moved(c)
            assertEquals(at, Reminders.find(c, r.id)!!.local()); assertEquals(t.at, Reminders.find(c, t.id)!!.at)
        } finally { java.util.TimeZone.setDefault(was) }
    }

    @Test fun schermate() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val v = CalmView(a) {}; repeat(70) { v.step(.1f) }; shot(v, "x-respira")
        for (d in 1L..14L) for (g in Bond.Gain.entries) repeat(9) { Bond.gain(c, g, d) }
        val b = Robolectric.buildActivity(BondActivity::class.java).setup().get(); val root = b.findViewById<FrameLayout>(android.R.id.content).getChildAt(0); (root.parent as FrameLayout).removeView(root); shot(root, "x-amicizia")
        Reminders.add(c, System.currentTimeMillis() + 7_200_000, "Chiamare la nonna", false)
        val w = Widget.make(c).apply(a, FrameLayout(a)); val box = FrameLayout(a).apply { setBackgroundColor(0xFF7A9BC8.toInt()); addView(w, FrameLayout.LayoutParams(a.dp(380), a.dp(72)).apply { setMargins(a.dp(12), a.dp(60), 0, 0) }) }; shot(box, "x-widget")
        assertTrue(w.findViewById<View>(R.id.w_mic) != null)
    }

    private fun shot(v: View, name: String) {
        v.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1782, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 822, 1782)
        val b = android.graphics.Bitmap.createBitmap(822, 1782, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
        java.io.File(java.io.File("build/screens").apply { mkdirs() }, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}

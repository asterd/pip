package app.pip

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import java.time.LocalDateTime

/** Ogni comando risponde nella sua scheda, in cima all'elenco. */
class ReplyTest : Screens() {
    private val now = LocalDateTime.parse("2026-01-14T10:00")
    private fun calm(ms: Long = 1200) = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
    private fun look(v: View, name: String) { v.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1782, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 822, 1782); val b = android.graphics.Bitmap.createBitmap(822, 1782, android.graphics.Bitmap.Config.ARGB_8888); b.eraseColor(-0x333334); v.draw(android.graphics.Canvas(b)); java.io.File("build/screens").apply { mkdirs() }.let { d -> java.io.File(d, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } }
    private fun texts(v: View): List<String> = if (v is TextView) listOf(v.text.toString()) else if (v is ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) } else emptyList()
    private fun find(v: View, s: String): View? = if (v is TextView && v.text.toString() == s) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), s) } else null
    private fun k(q: String) = (Brain.answer(q, now) as? Answer.Do)?.let { it.kind.name + ":" + it.arg }

    @Test fun ilCasoNonEDiParte() {
        val n = 4000; val heads = (1..n).count { Toss.of(Answer.Do(Answer.Kind.COIN)).values[0] == 0 }; assertTrue("Teste: $heads", heads in 1800..2200)
        val faces = (1..6000).groupingBy { Toss.of(Answer.Do(Answer.Kind.DICE)).values[0] }.eachCount(); assertEquals((1..6).toSet(), faces.keys); assertTrue("$faces", faces.values.all { it in 850..1150 })
        val all = (1..2000).map { Toss.of(Answer.Do(Answer.Kind.NUMBER, "3-7")).values[0] }.toSet(); assertEquals((3..7).toSet(), all)
        assertEquals(3, Toss.of(Answer.Do(Answer.Kind.DICE, "3")).values.size)
    }

    @Test fun frasi() {
        for (q in listOf("testa o croce", "Testa croce", "croce o testa?", "moneta", "lancia una moneta", "ehi Pip, testa o croce per favore")) assertEquals(q, "COIN:", k(q))
        assertEquals("DICE:2", k("dadi")); assertEquals("DICE:3", k("tira tre dadi")); assertEquals("DICE:", k("tira un dado")); assertEquals("NUMBER:1-100", k("numero a caso")); assertEquals("NUMBER:1-10", k("numero tra 1 e 10"))
        assertEquals("CHOOSE:Pizza\nSushi\nPasta al forno", k("scegli tra pizza, sushi o pasta al forno")); assertNull(k("scegli")); assertNull(k("scegli pizza")); assertEquals("TORCH:on", k("accendi la luce")); assertEquals("TORCH:", k("pip, torcia per favore"))
        assertEquals("10:00", (Brain.answer("che ore sono?", now) as Answer.Value).text); assertEquals("Mercoledì 14 gennaio", (Brain.answer("che giorno è oggi?", now) as Answer.Value).text)
        assertEquals("Comprare il latte", (Brain.command("ehi pip segna comprare il latte") as Brain.Jot).text)
        assertEquals(R.string.need_remind, Brain.prompt("Ricordami ")); assertEquals(R.string.need_choice, Brain.prompt("scegli tra")); assertNull(Brain.prompt("ricordami il pane"))
        Brain.english = true
        try {
            assertEquals("COIN:", k("heads or tails")); assertEquals("DICE:2", k("roll two dice")); assertEquals("DICE:", k("dice")); assertEquals("NUMBER:1-50", k("random number from 1 to 50")); assertEquals("NUMBER:1-100", k("random number")); assertEquals("CHOOSE:Tea\nCoffee", k("choose between tea or coffee"))
            assertEquals("Wednesday, January 14", (Brain.answer("what day is it?", now) as Answer.Value).text); assertEquals(R.string.need_note, Brain.prompt("note:"))
        } finally { Brain.english = false }
    }

    @Test fun schede() {
        val a = Robolectric.buildActivity(android.app.Activity::class.java).setup().get(); val v = panel(a); a.setContentView(v); v.enter(); calm(); v.pip.settle(); look(v, "r-inizio")
        assertTrue(texts(v).containsAll(listOf("Chiedi a Pip", "Timer", "Testa o croce")))
        // La moneta esce appena la frase è completa; ogni tocco rilancia e tutte e due le facce si vedono.
        find(v, "Testa o croce")!!.performClick(); calm(); val seen = HashSet<String>(); look(v, "r-moneta")
        repeat(40) { val h = v.findViewWithTag<TextView>("head"); seen += h.text.toString(); (h.parent.parent as View).performClick(); calm() }
        assertEquals(setOf("Testa", "Croce"), seen); assertTrue(texts(v).any { it.startsWith("Tocca per rilanciare · Testa ") }); assertEquals("testa o croce", v.input.text.toString())
        v.input.setText("dado"); calm(); assertTrue(v.findViewWithTag<TextView>("head").text.toString().toInt() in 1..6); look(v, "r-dado")
        v.input.setText("scegli tra pizza, sushi o pasta"); calm(); assertTrue(v.findViewWithTag<TextView>("head").text.toString() in listOf("Pizza", "Sushi", "Pasta")); look(v, "r-scegli")
        v.input.setText("5 miglia in km"); calm(); go(v); calm(); assertTrue(texts(v).containsAll(listOf("8,05 km", "Copiato"))); look(v, "r-misura")
        v.input.setText("ricordami "); calm(); assertTrue(texts(v).contains("Cosa devo ricordarti?")); go(v); assertTrue(NoteStore(a).all().isEmpty()); look(v, "r-manca")
        v.input.setText("ti"); calm(); assertTrue(texts(v).contains("timer 10 min")); look(v, "r-idee")
        // Quello che è stato fatto resta scritto, senza doppioni, e si annulla.
        v.input.setText("ricordami domani alle 9 di chiamare Anna"); calm(); go(v); calm(); assertTrue(texts(v).contains("Promemoria impostato")); assertEquals(1, texts(v).count { it.contains("Chiamare Anna") }); look(v, "r-fatto")
        find(v, "Annulla")!!.performClick(); calm(); assertTrue(Reminders.all(a).isEmpty()); assertTrue(texts(v).none { it.contains("Chiamare Anna") })
        v.input.setText("segna comprare il latte"); calm(); go(v); calm(); assertTrue(texts(v).contains("Nota salvata")); assertEquals(1, texts(v).count { it == "Comprare il latte" })
        v.input.setText("x"); v.input.setText(""); calm(); assertTrue(!texts(v).contains("Nota salvata")); assertEquals(1, texts(v).count { it == "Comprare il latte" })
    }
}

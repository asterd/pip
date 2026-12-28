package app.pip

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class BrainTest {
    // Mercoledì 14 gennaio 2026, 14:20
    private val now = LocalDateTime.of(2026, 1, 14, 14, 20)
    private fun r(q: String) = Brain.answer(q, now) as? Answer.Remind
    private fun check(q: String, at: String, text: String) { val x = r(q); assertNotNull(q, x); assertEquals(q, LocalDateTime.parse(at), x!!.at); assertEquals(q, text, x.text) }
    private fun v(q: String) = (Brain.answer(q, now) as? Answer.Value)?.text

    @Test fun orari() {
        check("ricordami alle 18 di chiamare Anna", "2026-01-14T18:00", "Chiamare Anna")
        check("Ricordami di chiamare Anna alle 6", "2026-01-14T18:00", "Chiamare Anna")
        check("ricordami la riunione domani alle 9:30", "2026-01-15T09:30", "La riunione")
        check("ricordami domani alle 3 il dentista", "2026-01-15T15:00", "Il dentista")
        check("promemoria: bollette venerdì", "2026-01-16T09:00", "Bollette")
        check("ricordami stasera di buttare l’umido", "2026-01-14T20:00", "Buttare l’umido")
        check("ricordami la torta alle 5 e mezza", "2026-01-14T17:30", "La torta")
        check("ricordami il 3 marzo il compleanno di Luca", "2026-03-03T09:00", "Il compleanno di Luca")
        check("ricordami il 2 gennaio gli auguri", "2027-01-02T09:00", "Gli auguri")
        check("ricordami mercoledì alle 10 la palestra", "2026-01-21T10:00", "La palestra")
        check("svegliami alle 7", "2026-01-15T07:00", "Sveglia")
        check("ricordami domani sera alle 8 la partita", "2026-01-15T20:00", "La partita")
        check("ricordami a mezzanotte gli auguri", "2026-01-15T00:00", "Gli auguri")
        check("ricordami stanotte alle 2 il backup", "2026-01-15T02:00", "Il backup")
        check("ricordami di comprare le 3 uova alle 18", "2026-01-14T18:00", "Comprare le 3 uova")
    }
    @Test fun durate() {
        check("timer 10 min", "2026-01-14T14:30", "Timer")
        check("timer pasta 8 minuti", "2026-01-14T14:28", "Pasta")
        check("10 minuti", "2026-01-14T14:30", "Timer")
        check("timer 1h 30 min", "2026-01-14T15:50", "Timer")
        check("ricordami tra un'ora e mezza il forno", "2026-01-14T15:50", "Il forno")
        check("ricordami fra mezz'ora di uscire", "2026-01-14T14:50", "Uscire")
        check("ricordami tra due giorni il pacco", "2026-01-16T14:20", "Il pacco")
        assertTrue(r("timer 30 secondi")!!.timer)
    }
    @Test fun suggerimenti() {
        assertFalse(r("Cena con Marco domani alle 20")!!.asked)
        assertTrue(Brain.answer("ricordami di comprare il latte", now) is Answer.When)
        for (q in listOf("Comprare il latte", "whatsapp", "domani", "ricordami", "ricordami alle 45 x", "ricordami oggi alle 13 x", "ricordami il 31 febbraio x"))
            assertNull(q, r(q))
    }
    @Test fun calcoli() {
        assertEquals("43,2", v("18% di 240")); assertEquals("64", v("80 - 20%")); assertEquals("64", v("sconto 20% su 80"))
        assertEquals("14", v("2+3*4")); assertEquals("20", v("(2+3)x4")); assertEquals("1.234,5", v("1.200 + 34,5")); assertEquals("0,3", v("0,1+0,2"))
        assertEquals("512", v("2^3^2")); assertEquals("−4", v("-6+2")); assertEquals("6", v("quanto fa 12 diviso 2?")); assertEquals("122", v("100 + 22%"))
        assertEquals("0,5", v("50%"))
        for (q in listOf("2048", "5/0", "2+", "7-eleven", "(2", "+", "-", "1..2+3", "%")) assertNull(q, v(q))
    }
    @Test fun conversioni() {
        assertEquals("8,05 km", v("5 miglia in km")); assertEquals("8,05 km", v("5 miglia")); assertEquals("21,11 °C", v("70 f")); assertEquals("68 °F", v("20 gradi c in f"))
        assertEquals("2,2 libbre", v("1 kg in libbre")); assertEquals("30,48 cm", v("12 pollici")); assertNull(v("5 kg in km")); assertNull(v("3 mele"))
    }
    /** Il timer deve essere un timer comunque lo si scriva. */
    @Test fun timer() {
        for ((q, sec, text) in listOf(Triple("timer 10", 600L, "Timer"), Triple("Timer 5 minuti", 300L, "Timer"), Triple("timer di 5 minuti", 300L, "Timer"), Triple("timer 5min", 300L, "Timer"),
            Triple("imposta un timer di 20 minuti", 1200L, "Timer"), Triple("metti timer 3 min", 180L, "Timer"), Triple("avvia un timer da 2 minuti", 120L, "Timer"), Triple("timer 1:30", 90L, "Timer"),
            Triple("timer 10'", 600L, "Timer"), Triple("timer 30\"", 30L, "Timer"), Triple("timer cinque", 300L, "Timer"), Triple("timer 5 m", 300L, "Timer"), Triple("timer pasta 8", 480L, "Pasta"),
            Triple("timer 10 minuti per la pasta", 600L, "La pasta"), Triple("timer: 45 sec", 45L, "Timer"), Triple("tiemr 5", 300L, "Timer"), Triple("5 minuti timer", 300L, "Timer"), Triple("timer mezz'ora", 1800L, "Timer"),
            Triple("timer un'ora", 3600L, "Timer"), Triple("TIMER 2 ORE", 7200L, "Timer"), Triple("timer 1 ora e 20", 4800L, "Timer"), Triple("timer 1h30", 5400L, "Timer"), Triple("timer 1 ora e 20 minuti", 4800L, "Timer"))) {
            val a = r(q); assertNotNull(q, a); assertTrue(q, a!!.timer && a.asked); assertEquals(q, now.plusSeconds(sec), a.at); assertEquals(q, text, a.text); assertNull(q, Brain.command(q))
        }
        for (q in listOf("timer", "Timer ", "metti un timer", "timer pasta")) { val a = Brain.answer(q, now); assertTrue(q, a is Answer.Pick && a.timer) }
        assertEquals("4:32", Brain.left(271_500)); assertEquals("1:04:05", Brain.left(3_845_000)); assertEquals("0:00", Brain.left(-5))
    }
    @Test fun paroleChiave() {
        check("sveglia 7:30", "2026-01-15T07:30", "Sveglia"); check("sveglia alle 7", "2026-01-15T07:00", "Sveglia"); check("sveglia domani 6", "2026-01-15T06:00", "Sveglia"); check("metti la sveglia alle 6:45", "2026-01-15T06:45", "Sveglia")
        assertTrue(r("sveglia 7")!!.loud); assertTrue(Brain.answer("sveglia", now) is Answer.Pick); check("ricrodami alle 18 il pane", "2026-01-14T18:00", "Il pane")
        fun k(q: String) = (Brain.answer(q, now) as? Answer.Do)?.let { it.kind.name + ":" + it.arg }
        assertEquals("TORCH:", k("torcia")); assertEquals("TORCH:off", k("spegni la torcia")); assertEquals("WEB:ricetta tiramisu", k("cerca ricetta tiramisù")); assertEquals("MAP:perugia", k("portami a Perugia")); assertEquals("MAP:alba", k("portami alba"))
        assertEquals("SETTINGS:pip", k("impostazioni pip")); assertEquals("SETTINGS:", k("Impostazioni")); assertEquals("COIN:", k("lancia la moneta")); assertEquals("DICE:", k("dado")); assertEquals("HELP:", k("Aiuto")); assertEquals("HABITS:", k("abitudini"))
        assertEquals("345 giorni", v("quanti giorni a Natale")); assertEquals("81 giorni", v("quanti giorni mancano a pasqua?")); assertEquals("Martedì", v("che giorno è il 3 marzo")); assertEquals("8", v("calcola 5+3")); assertEquals("8,05 km", v("converti 5 miglia in km"))
        for (q in listOf("time", "cerca", "tinder", "torcia elettrica")) assertNull(q, Brain.answer(q, now))
    }
    @Test fun parlato() {
        assertEquals("ricordami alle 9 di uscire", Voice.clean("ricordami alle nove di uscire.")); assertEquals("18% di 240", Voice.clean("18 per cento di 240"))
        assertEquals("alle 23", Voice.clean("alle ventitré")); assertEquals("alle settembrine", Voice.clean("alle settembrine"))
        assertEquals("spotify", (Brain.command("Apri Spotify") as Brain.Open).name); assertEquals("fotocamera", (Brain.command("apri la fotocamera") as Brain.Open).name)
        assertEquals("Comprare il latte", (Brain.command("segna: comprare il latte") as Brain.Jot).text); assertEquals("Il PIN è cambiato", (Brain.command("annota che il PIN è cambiato") as Brain.Jot).text)
        for (q in listOf("nota spese", "aprile", "segnalibri", "apri")) assertNull(q, Brain.command(q))
    }
    @Test fun feste() {
        fun d(y: Int, m: Int, g: Int) = Outfit.of(java.time.LocalDate.of(y, m, g))
        assertEquals(java.time.LocalDate.of(2026, 4, 5), Outfit.easter(2026)); assertEquals(java.time.LocalDate.of(2027, 3, 28), Outfit.easter(2027)); assertEquals(java.time.LocalDate.of(2024, 3, 31), Outfit.easter(2024))
        assertEquals(Outfit.SANTA, d(2026, 12, 24)); assertEquals(Outfit.PARTY, d(2026, 12, 31)); assertEquals(Outfit.PARTY, d(2027, 1, 1)); assertEquals(Outfit.SANTA, d(2027, 1, 6)); assertNull(d(2027, 1, 7))
        assertEquals(Outfit.BUNNY, d(2026, 4, 5)); assertEquals(Outfit.WITCH, d(2026, 10, 31)); assertNull(d(2026, 6, 1))
    }
    @Test fun umore() {
        assertEquals(PipView.Mood.SLEEPY, Vibe.of(2, 80, false).mood); assertEquals(PipView.Mood.WORRIED, Vibe.of(2, 9, false).mood); assertEquals(PipView.Mood.CALM, Vibe.of(10, 9, true).mood)
    }
    @Test fun gioco() {
        val g = Catch(2f, kotlin.random.Random(1)); var n = 0
        // Chi insegue sempre l'oggetto più basso prende anche i peperoncini: la partita finisce.
        while (!g.over && n++ < 100_000) { if (g.choosing) g.pick(g.offers[0]); g.step(.016f, g.items.maxByOrNull { it.y }?.x ?: .5f) }
        assertTrue(g.over); assertTrue(g.score > 0)
        // Chi sta fermo in un angolo non accumula oggetti all'infinito, e a fine giornata paga la quota mancata con un cuore.
        val h = Catch(2f, kotlin.random.Random(2)); while (!h.choosing && !h.over) { h.step(.016f, -1f); assertTrue(h.items.size < 20); assertTrue(h.time < 60f) }; assertEquals(1, h.day); assertEquals(2, h.lives)
    }
}

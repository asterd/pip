package app.pip

import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import android.os.Looper
import java.time.LocalDateTime

/** Il pannello che si alza, le lettere sotto al pollice e i testi copiati. */
class RaiseTest : Screens() {
    private val many = apps + listOf("Amazon", "Agenda", "Banca", "Bussola", "Calcolatrice", "Contatti", "Camera", "Drive", "Duolingo", "Eventi", "Fogli", "File", "Google", "Home", "Impostazioni", "Kindle", "LinkedIn", "Meteo", "Messaggi", "Netflix", "Orologio", "PayPal", "Pinterest", "Radio", "Registratore", "Shazam", "Satispay", "Salute", "Strava", "Skype", "Telefono", "Traduttore", "Trenitalia", "Uber", "Vinted", "Wallet", "Waze", "Zoom", "1Password").map { AppEntry(it, "p." + it.lowercase(), "M") }
    private fun <T> PanelView.get(n: String): T { @Suppress("UNCHECKED_CAST") return PanelView::class.java.getDeclaredField(n).apply { isAccessible = true }.get(this) as T }
    private fun make(a: Activity, h: PanelHost = host(a)) = PanelView(a, h).apply { setData(many, Usage(apps.map { it.pkg }, mapOf("p.spotify" to 30, "p.strava" to 9)), true); vibe = Vibe.of(10, 80, false); pip.settle() }
    private var t0 = 0L
    private fun PanelView.touch(what: Int, x: Float, y: Float) { t0 += 16; dispatchTouchEvent(MotionEvent.obtain(1, t0, what, x, y, 0)) }
    private fun PanelView.where(v: View): FloatArray { var x = 0f; var y = 0f; var c: View = v; while (c !== this) { x += c.x; y += c.y; c = c.parent as View }; return floatArrayOf(x, y) }
    private fun settle(v: PanelView, name: String) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(900)); v.pip.settle(); shot(v, name) }
    private fun act() = Robolectric.buildActivity(Activity::class.java).setup().get()

    @Test fun siAlza() {
        val a = act(); Pins.flip(a, many[3].key); var closed = 0
        val v = make(a, object : PanelHost by host(a) { override fun closed() { closed++ } }); a.setContentView(v); settle(v, "r-basso"); val deck = v.get<View>("deck"); val low = deck.height; val at = v.where(v.get("handle"))
        // Trascinando la maniglia la scheda segue il dito.
        val x = at[0] + 60; val y = at[1] + 20; v.touch(0, x, y); v.touch(2, x, y - 60); v.touch(2, x, y - 200); shot(v, "r-mezzo"); val mid = deck.height; assertTrue("$low $mid", mid > low + 120 && mid < low + 260)
        for (i in 1..12) v.touch(2, x, y - 200 - i * 30); v.touch(1, x, y - 560); settle(v, "r-alto"); assertEquals(1f, v.get<Float>("up")); assertTrue("Arriva in cima: ${v.where(v.pip)[1]}", v.where(v.pip)[1] < 60)
        val list = v.get<ViewGroup>("list"); assertTrue("Ci sono tutte le app", list.childCount > 12)
        // Scrivendo torna basso, vicino al pollice; svuotando il campo torna alto.
        v.input.setText("gm"); settle(v, "r-scrivo"); assertTrue(deck.height < low + 10); v.input.setText(""); settle(v, "r-x"); assertTrue(deck.height > mid)
        val q = v.where(v.get("handle")); v.touch(0, x, q[1] + 20); for (i in 1..14) v.touch(2, x, q[1] + 20 + i * 100); v.touch(1, x, q[1] + 1420); settle(v, "r-x"); assertEquals("Un passo alla volta", 0, closed); assertEquals(0f, v.get<Float>("up")); (v.get<View>("handle")).performClick(); settle(v, "r-x"); assertEquals(1f, v.get<Float>("up"))
        v.back(); settle(v, "r-x"); assertEquals("Indietro abbassa, non chiude", 0f, v.get<Float>("up")); assertEquals(low, deck.height); assertEquals(0, closed)
        val p = v.where(v.get("handle")); v.touch(0, x, p[1] + 20); for (i in 1..10) v.touch(2, x, p[1] + 20 + i * 40); v.touch(1, x, p[1] + 420); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(900)); assertEquals("Tirata giù si chiude", 1, closed)
    }

    @Test fun lettere() {
        val a = act(); val v = make(a); a.setContentView(v); settle(v, "r-x"); val bar = v.get<LetterBar>("letters"); val reach = v.get<Reach>("reach"); val b = v.where(bar); val y = b[1] + 40
        val all = many.map(Reach::initial).distinct().sortedBy { if (it == '#') '\uFFFF' else it }; fun x(c: Char) = b[0] + bar.center(c)
        v.touch(0, x('M'), y); v.touch(2, x('P'), y); v.touch(2, x('S'), y); assertEquals('S', reach.letter); shot(v, "r-lettera"); shot(v, "r-lettera")
        // La più usata è la più vicina: si sale e si lascia.
        val d = v.where(reach); v.touch(2, x('S'), d[1] + reach.height - 60); assertEquals("Spotify", reach.aimed?.label); shot(v, "r-app"); v.touch(1, x('S'), d[1] + reach.height - 60); assertEquals("Spotify", launched)
        // Lasciando sulla riga le app restano lì, da toccare con calma; indietro le chiude.
        launched = null; val w = make(a); a.setContentView(w); settle(w, "r-x"); w.touch(0, x('W'), y); w.touch(1, x('W'), y); val r = w.get<Reach>("reach"); assertEquals('W', r.letter); assertNull(launched); shot(w, "r-ferma"); val home = w.get<View>("crumb"); assertEquals(View.VISIBLE, home.visibility); assertEquals("Torna alla home", w.get<View>("lead").contentDescription); home.performClick(); assertNull(r.letter); assertEquals(View.GONE, home.visibility); assertEquals("Cerca", w.get<View>("lead").contentDescription)
        w.touch(0, x('W'), y); w.touch(1, x('W'), y); w.back(); assertNull(r.letter)
        for (c in all) { w.touch(0, x(c), y); assertTrue(c in r.group!!); shot(w, "r-x"); val n = many.count { Reach.initial(it) in r.group!! }; val o = w.where(r); val hit = (0 until 5).flatMap { i -> (0 until 40).map { j -> r.at((i + .5f) * r.width / 5, r.height - j * r.height / 40f - 1) } }.filter { it >= 0 }.toSet(); assertEquals("Tutte raggiungibili: $c", n, hit.size); assertTrue("Accanto vale lo stesso", (0 until n).all { it in hit }); assertTrue(o[1] > 0); w.touch(3, 0f, 0f) }
    }

    @Test fun fissaEcopia() {
        val a = act(); val v = make(a); a.setContentView(v); settle(v, "r-x")
        fun find(g: View, s: String): View? = if (g is android.widget.TextView && g.text.toString() == s) g else if (g is ViewGroup) (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), s) } else null
        fun tap(s: String, long: Boolean = false) { var c: View = find(v, s) ?: error("Manca: $s"); while (if (long) !c.isLongClickable else !c.hasOnClickListeners()) c = c.parent as View; if (long) c.performLongClick() else c.performClick() }
        tap("Gmail", true); settle(v, "r-menu"); tap("Fissa in alto"); settle(v, "r-fissata"); assertEquals(listOf(apps[1].key), Pins.all(a)); assertTrue(find(v, "Le tue app") != null)
        val c = a.getSystemService(android.content.ClipboardManager::class.java)
        fun put(d: android.content.ClipData) { c.setPrimaryClip(d) }
        put(android.content.ClipData.newPlainText("chat", "Ciao, il mio numero è 347 123 4567, ci vediamo domani alle 15 in via Roma 12, Perugia")); v.clock = { 3_600_000 }; v.peek(); assertNull("Copia vecchia: non si propone", v.get("copied")); v.clock = { 0 }; v.peek(); settle(v, "r-copiato"); tap("Hai copiato un testo"); settle(v, "r-scelte")
        tap("Scrivi su WhatsApp"); assertEquals("https://wa.me/393471234567", started?.dataString)
        val w = make(a); w.clock = { 0 }; w.peek(); assertNull("Già usato: non si ripropone", w.get("copied"))
        // Le password copiate dai gestori sono segnate come riservate: Pip le ignora.
        val secret = android.content.ClipData.newPlainText("x", "abc"); secret.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }; put(secret); w.peek(); assertNull(w.get("copied"))
        val s = Robolectric.buildActivity(PanelActivity::class.java, android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "Guarda https://esempio.it/a?b=1.")).setup().get()
        val pv = PanelActivity::class.java.getDeclaredField("panel").apply { isAccessible = true }.get(s) as PanelView; shadowOf(Looper.getMainLooper()).idle(); assertEquals("Guarda https://esempio.it/a?b=1.", pv.get<String>("clip")); pv.back(); assertNull(pv.get("clip"))
    }

    @Test fun testiCopiati() {
        val now = LocalDateTime.of(2026, 3, 10, 9, 0)
        fun k(t: String) = Clip.acts(t, now).map { it.kind.name }.filter { it !in setOf("NOTE", "LATER", "WEB", "STICK") }.joinToString("+")
        fun arg(t: String, k: Clip.Kind) = Clip.acts(t, now).first { it.kind == k }.arg
        assertEquals("+393471234567", arg("+39 347 123 4567", Clip.Kind.CALL)); assertEquals("0755012345", arg("tel. 075/5012345", Clip.Kind.CALL)); assertEquals("https://www.pip.it", arg("vai su www.pip.it.", Clip.Kind.LINK))
        assertEquals("anna@casa.it", arg("scrivi a anna@casa.it.", Clip.Kind.MAIL)); assertEquals("Via Giuseppe Verdi 8, 06121 Perugia", arg("Ci troviamo in Via Giuseppe Verdi 8, 06121 Perugia alle otto", Clip.Kind.MAP)); assertEquals("piazza Italia, 4", arg("sono in piazza Italia, 4", Clip.Kind.MAP))
        assertEquals("REMIND", k("Dentista domani alle 15")); assertEquals("VALUE", k("18% di 240"))
        // Cifre che non sono numeri di telefono.
        for (t in listOf("IT60 X054 2811 1010 0000 0123 456", "IT60X0542811101000000123456", "Fattura del 12/03/2025", "2025-03-12", "Codice 482913", "Totale 1.250.000,00 €", "ordine A12345678901", "Ciao come stai?", "https://negozio.it/p/3471234567")) assertFalse("$t → ${k(t)}", k(t).contains("CALL"))
        assertTrue(Clip.acts("  \n ", now).isEmpty()); assertTrue(Clip.acts("x".repeat(5000), now).isNotEmpty())
        Brain.english = true; try { assertEquals("12 Baker Street, London", arg("Meet at 12 Baker Street, London", Clip.Kind.MAP)) } finally { Brain.english = false }
    }

    /** Uno strappo così rapido che arrivano solo due o tre punti: conta comunque. */
    @Test fun strappo() {
        val a = act(); val v = make(a); a.setContentView(v); settle(v, "r-x"); val x = v.width / 2f
        fun flick(dy: Float) { val q = v.where(v.get("handle"))[1] + 20f; v.touch(0, x, q); v.touch(2, x, q + dy); v.touch(1, x, q + dy * 1.6f); settle(v, "r-x") }
        flick(-300f); assertEquals(1f, v.get<Float>("up")); flick(300f); assertEquals(0f, v.get<Float>("up")); flick(-300f); assertEquals(1f, v.get<Float>("up"))
    }
}

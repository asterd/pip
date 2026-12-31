package app.pip

import android.app.Activity
import android.content.Context
import android.content.Intent
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSettings
import java.time.LocalDateTime

/** Memoria, momenti, foglietti e modi per non dare fastidio. */
class DailyTest : Screens() {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val day = 86_400_000L
    @Before fun clean() { Recall.save(c, emptyList()); Cues.all(c).forEach { Cues.remove(c, it.id) } }
    @After fun back() { Brain.lang = "it"; Recall.save(c, emptyList()) }
    private fun ask(q: String) = Brain.answer(q, LocalDateTime.of(2026, 5, 6, 10, 20))
    private fun does(q: String, k: Answer.Kind, arg: String) { val a = ask(q) as? Answer.Do; assertEquals("$q: ${ask(q)}", k, a?.kind); assertEquals(q, arg, a?.arg); assertNull(q, Brain.command(q)) }
    private fun tell(q: String, text: String, place: String, ago: Long = 0) { val f = Recall.tell(q, 1000 * day); assertNotNull(q, f); assertEquals(q, text, f!!.text); assertEquals(q, place, f.place); assertEquals(q, 1000 - ago, f.times.single() / day); does(q, Answer.Kind.RECALL, "+$q"); Recall.add(c, f) }
    private fun finds(q: String, text: String?) { val a = ask(q) as? Answer.Do; val f = Recall.known.firstOrNull { "?${it.id}" == a?.arg }; assertEquals(q, text, f?.text) }

    @Test fun ricorda() {
        tell("ho messo il passaporto nel cassetto della scrivania", "Passaporto", "Nel cassetto della scrivania"); tell("Ho lasciato le chiavi di scorta da Anna", "Chiavi di scorta", "Da Anna"); tell("ho parcheggiato in via Roma 12", "Auto", "In via Roma 12")
        tell("ho cambiato il filtro della caldaia 3 giorni fa", "Cambiato il filtro della caldaia", "", 3); tell("ieri ho pagato il bollo", "Pagato il bollo", "", 1); tell("sono andata dal dentista due settimane fa", "Andata dal dentista", "", 14); tell("ho dato l'acqua alle piante", "Dato l'acqua alle piante", "")
        finds("dov'è il passaporto?", "Passaporto"); finds("dove ho messo il passaporto", "Passaporto"); finds("Dov’è la macchina?", "Auto"); finds("dove ho parcheggiato?", "Auto"); finds("dove sono le chiavi", "Chiavi di scorta")
        finds("quando ho cambiato il filtro?", "Cambiato il filtro della caldaia"); finds("da quanto non cambio il filtro", "Cambiato il filtro della caldaia"); finds("quando è stata l'ultima volta che ho pagato il bollo?", "Pagato il bollo"); finds("quando sono andata dal dentista", "Andata dal dentista")
        // Quello che non sa non lo inventa, e una farmacia non è un ricordo.
        does("dove ho messo il cacciavite?", Answer.Kind.RECALL, "!where"); assertNull(ask("dov'è la farmacia")); assertNull(ask("quando arriva Marco"))
        for (q in listOf("ho bisogno di latte", "ho tutto sotto controllo", "ho una riunione alle 15", "ho sonno")) assertNull(q, Recall.tell(q, 0))
        // Un oggetto si sposta, un'azione si ripete.
        tell("ho messo il passaporto in valigia", "Passaporto", "In valigia"); assertEquals(1, Recall.known.count { it.text == "Passaporto" })
        for (d in listOf(40L, 70L)) Recall.add(c, Fact(d, "Pagato il bollo", "", listOf((1000 - d) * day))); val f = Recall.known.first { it.text == "Pagato il bollo" }; assertEquals(3, f.times.size); assertEquals(999, f.times[0] / day); assertEquals(34, Recall.pace(f))
        val copy = Backup.make(c); val n = Recall.known.size; Recall.save(c, emptyList()); Backup.restore(c, Backup.read(copy)!!); assertEquals(n, Recall.known.size); Backup.restore(c, Backup.read(copy)!!); assertEquals(n, Recall.known.size); Recall.load(c); assertEquals(n, Recall.known.size)
    }

    @Test fun ricordaAltreLingue() {
        Brain.lang = "en"; tell("I put the passport in the desk drawer", "Passport", "In the desk drawer"); tell("I parked on Baker Street", "Car", "On Baker Street"); tell("I changed the filter 2 weeks ago", "Changed the filter", "", 14); tell("I paid the road tax yesterday", "Paid the road tax", "", 1)
        finds("where's my passport?", "Passport"); finds("where did I park?", "Car"); finds("where is the car", "Car"); finds("when did I change the filter?", "Changed the filter"); finds("when did I last pay the road tax", "Paid the road tax"); assertNull(Recall.tell("I need milk", 0)); assertNull(Recall.tell("I have a meeting", 0))
        Brain.lang = "es"; Recall.save(c, emptyList()); tell("he puesto el pasaporte en el cajón", "Pasaporte", "En el cajón"); tell("aparqué en la calle Mayor", "Coche", "En la calle Mayor"); tell("he cambiado el filtro hace 3 días", "Cambiado el filtro", "", 3); tell("ayer pagué la luz", "Pagué la luz", "", 1)
        for (q in listOf("qué puedes hacer", "José llega mañana", "aquí hace frío")) assertNull(q, Recall.tell(q, 0))
        finds("¿dónde está el pasaporte?", "Pasaporte"); finds("¿dónde aparqué?", "Coche"); finds("¿cuándo cambié el filtro?", "Cambiado el filtro"); finds("cuando pagué la luz", "Pagué la luz")
    }

    @Test fun momenti() {
        fun cue(q: String, m: Moment, t: String) = does(q, Answer.Kind.CUE, "$m|$t")
        cue("ricordami di richiamare Anna dopo la chiamata", Moment.CALL, "Richiamare Anna"); cue("ricordami quando stacco il caricatore di prendere le chiavi", Moment.UNPLUG, "Prendere le chiavi"); cue("ricordami quando stacco il telefono dalla carica di prendere le chiavi", Moment.UNPLUG, "Prendere le chiavi")
        cue("ricordami di prendere le chiavi quando stacco il telefono", Moment.UNPLUG, "Prendere le chiavi"); cue("ricordami quando metto le cuffie di finire il podcast", Moment.AUDIO, "Finire il podcast"); cue("ricordami di scrivere a Marco la prossima volta che sblocco il telefono", Moment.UNLOCK, "Scrivere a Marco"); cue("avvisami quando metto in carica di fare il backup", Moment.PLUG, "Fare il backup")
        assertTrue(ask("ricordami di chiamare Anna alle 18") is Answer.Remind); assertTrue(ask("ricordami di comprare il caricatore domani alle 9") is Answer.Remind)
        Brain.lang = "en"; cue("remind me to call Anna back after the call", Moment.CALL, "Call Anna back"); cue("remind me when I unplug the charger to take the keys", Moment.UNPLUG, "Take the keys"); cue("remind me to text Mark next time I unlock my phone", Moment.UNLOCK, "Text Mark"); cue("remind me when I plug in my headphones to finish the podcast", Moment.AUDIO, "Finish the podcast")
        Brain.lang = "es"; cue("recuérdame llamar a Ana después de la llamada", Moment.CALL, "Llamar a Ana"); cue("recuérdame coger las llaves cuando desenchufe el cargador", Moment.UNPLUG, "Coger las llaves"); cue("recuérdame escribir a Marcos la próxima vez que use el móvil", Moment.UNLOCK, "Escribir a Marcos")
    }

    @Test fun presenza() {
        does("tieni a vista gate B22", Answer.Kind.STICK, "Gate B22"); does("post-it: codice 4821", Answer.Kind.STICK, "Codice 4821"); does("nasconditi", Answer.Kind.HIDE, "60"); does("nasconditi per 2 ore", Answer.Kind.HIDE, "120"); does("nasconditi per 20 minuti", Answer.Kind.HIDE, "20"); does("nasconditi per mezz'ora", Answer.Kind.HIDE, "30"); does("nasconditi fino a domani", Answer.Kind.HIDE, "-1"); does("torna", Answer.Kind.HIDE, "0")
        Brain.lang = "en"; does("keep in sight gate B22", Answer.Kind.STICK, "Gate B22"); does("hide for an hour", Answer.Kind.HIDE, "60"); does("hide until tomorrow", Answer.Kind.HIDE, "-1"); Brain.lang = "es"; does("deja a la vista puerta B22", Answer.Kind.STICK, "Puerta B22"); does("escóndete 2 horas", Answer.Kind.HIDE, "120"); does("escóndete hasta mañana", Answer.Kind.HIDE, "-1")
        // Un messaggio chiuso subito allunga l'attesa, uno letto la accorcia.
        val p = c.getSharedPreferences("pip", Context.MODE_PRIVATE); Life.received(c, true); Life.received(c, true); assertEquals(4, p.getInt("loveWait", 1)); assertTrue(p.getLong("nextLove", 0) > System.currentTimeMillis() + 3 * day); Life.received(c, false); assertEquals(3, p.getInt("loveWait", 1)); p.edit().clear().commit()
    }

    /** Il servizio vero: i momenti arrivano, il foglietto c'è, Pip sa sparire e tornare. */
    @Test fun servizio() {
        ShadowSettings.setCanDrawOverlays(true); val p = c.getSharedPreferences("pip", Context.MODE_PRIVATE); p.edit().clear().putBoolean("on", true).commit(); Reminders.all(c).forEach { Reminders.remove(c, it.id) }
        val s = Robolectric.buildService(PipService::class.java).create().startCommand(0, 1).get(); fun <T> f(n: String): T { @Suppress("UNCHECKED_CAST") return PipService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(s) as T }; fun wait(ms: Long = 1500) = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        try {
            wait(100); val h = f<HandleView>("handle"); assertEquals(0, h.visibility)
            Cues.add(c, "Prendere le chiavi", Moment.UNPLUG); Cues.add(c, "Scrivere a Marco", Moment.UNLOCK); Cues.add(c, "Richiamare Anna", Moment.CALL); assertNotNull(f<Any?>("line")); assertNull(f<Any?>("ears"))
            c.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED)); wait(); assertEquals(listOf("Prendere le chiavi"), Reminders.all(c).filter { it.fired }.map { it.text }); assertEquals(2, Cues.all(c).size)
            c.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED)); wait(); assertEquals("Una volta sola", 1, Reminders.all(c).size)
            c.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT)); wait(); assertEquals(2, Reminders.all(c).size)
            val am = c.getSystemService(android.media.AudioManager::class.java); am.mode = android.media.AudioManager.MODE_IN_CALL; wait(); assertEquals(2, Reminders.all(c).size)
            Presence.setNote(c, "Gate B22"); assertNotNull(f<Any?>("sticky")); shot(f<StickyView>("sticky").also { (it.parent as? android.view.ViewGroup)?.removeView(it) }, "w-foglietto"); Presence.setNote(c, null); assertNull(f<Any?>("sticky"))
            Presence.leave(c, Presence.until(60)); assertEquals(4, h.visibility); wait(61 * 60_000); assertEquals("Torna da solo", 0, h.visibility.let { if (Presence.away(c)) 0 else it })
            Presence.leave(c, Presence.until(60)); Presence.back(c); assertEquals(0, h.visibility)
            // Schermo intero: trasparente e intoccabile, poi come prima.
            var gone = true; s.barGone = { gone }; fun bars(on: Boolean) { h.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setVisible(android.view.WindowInsets.Type.statusBars(), on).build()); wait(700) }
            val lp = f<android.view.WindowManager.LayoutParams>("spot"); gone = false; bars(false); assertEquals("Senza la seconda conferma resta", 1f, lp.alpha); bars(true); gone = true; bars(false); assertEquals(0f, lp.alpha); assertTrue(lp.flags and android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0); bars(true); assertEquals(1f, lp.alpha); assertEquals(0, lp.flags and android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            Presence.setCalm(c, true); assertEquals(.55f, lp.alpha); Presence.setCalm(c, false)
            // Trascinato in fondo al centro: si nasconde e non cambia posto.
            val y = lp.y; val drag = PipService::class.java.getDeclaredMethod("drag", Float::class.java, Float::class.java, Boolean::class.java).apply { isAccessible = true }; val b = s.getSystemService(android.view.WindowManager::class.java).currentWindowMetrics.bounds
            drag.invoke(s, b.width() / 2f, b.height() - 160f, false); assertNotNull(f<Any?>("nest")); drag.invoke(s, b.width() / 2f, b.height() - 160f, true); assertNull(f<Any?>("nest")); assertTrue(Presence.away(c)); assertEquals(y, lp.y); Presence.back(c)
            // Pannello preparato al tocco: se il dito poi si allontana, si butta e la bozza resta.
            h.ready(); wait(100); assertNotNull(f<Any?>("warm")); wait(1500); assertNull(f<Any?>("warm")); h.ready(); wait(100); val w = f<Any?>("warm"); h.performClick(); assertSame(w, f<Any?>("panel"))
        } finally { s.onDestroy(); p.edit().clear().commit(); Reminders.all(c).forEach { Reminders.remove(c, it.id) }; ShadowSettings.setCanDrawOverlays(false) }
    }

    /** Tocco, swipe e pressione lunga, anche quando il telefono è lento a consegnarli. */
    @Test fun gesti() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); var got = ""
        val h = HandleView(a, { got += "apri " }) { _, _, end -> got += if (end) "posa " else "sposta " }; h.search = { got += "cerca " }; h.talk = { got += "detta " }; h.side = 1; a.setContentView(h); shadowOf(android.os.Looper.getMainLooper()).idle()
        fun run(dx: Float, dy: Float, lasts: Long, stall: Long, still: Long = 0): String {
            got = ""; val t = 1000L; fun ev(k: Int, at: Long, x: Float, y: Float) { val m = android.view.MotionEvent.obtain(t, t + at, k, x, y, 0); h.onTouchEvent(m); m.recycle() }; val d = a.resources.displayMetrics.density
            ev(0, 0, 500f, 500f); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(stall)); for (i in 1..4) ev(2, still + (lasts - still) * i / 4, 500f + dx * d * i / 4, 500f + dy * d * i / 4); ev(1, lasts, 500f + dx * d, 500f + dy * d); return got.trim()
        }
        for (stall in listOf(0L, 2000L)) { assertEquals("apri", run(0f, 0f, 80, stall)); assertEquals("apri", run(6f, 8f, 120, stall)); assertEquals("cerca", run(-60f, 4f, 160, stall)); assertEquals("detta", run(4f, -90f, 160, stall)) }
        assertTrue(run(-60f, -90f, 900, 500, 500).let { it.startsWith("sposta") && it.endsWith("posa") })
    }

    /** Android scarta tutte le scorciatoie se il parametro di una rimanda a una risorsa: qui devono essere valori semplici. */
    @Test fun scorciatoie() {
        val x = java.io.File("src/main/res/xml/shortcuts.xml").readText(); assertEquals(4, Regex("<shortcut ").findAll(x).count()); assertEquals(emptyList<String>(), Regex("<extra [^>]*value=\"@[^>]*>").findAll(x).map { it.value }.toList())
        for ((extra, seen) in listOf("ask" to c.getString(R.string.shop_ask))) { val a = Robolectric.buildActivity(PanelActivity::class.java, Intent(Intent.ACTION_VIEW).putExtra(extra, "shop")).setup().get(); val v = PanelActivity::class.java.getDeclaredField("panel").apply { isAccessible = true }.get(a) as PanelView; assertEquals(seen, v.input.text.toString().trim()); a.finish() }
    }

    @Test fun schermate() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = panel(a)
        v.input.setText("ho messo il passaporto nel cassetto"); shot(v, "w-ricorda"); go(v); assertEquals(1, Recall.known.size); assertEquals(0, NoteStore(a).all().size); v.pip.settle(); shot(v, "w-ricordato")
        for ((d, t) in listOf(23L to "Cambiato il filtro", 53L to "Cambiato il filtro", 85L to "Cambiato il filtro", 1L to "Pagato il bollo")) Recall.add(a, Fact(d, t, "", listOf(System.currentTimeMillis() - d * day)))
        v.input.setText("dov'è il passaporto?"); shot(v, "w-dove"); v.input.setText("quando ho cambiato il filtro?"); shot(v, "w-quando"); v.input.setText("dove ho messo il cacciavite"); shot(v, "w-boh"); v.input.setText("memoria"); go(v); shot(v, "w-memoria"); v.back()
        v.input.setText("ricordami di richiamare Anna dopo la chiamata"); shot(v, "w-momento"); go(v); Cues.add(a, "Prendere le chiavi", Moment.UNPLUG); v.input.setText("x"); v.input.setText(""); v.pip.settle(); shot(v, "w-casa"); v.offer("Il codice del cancello è 4821"); shot(v, "w-testo")
    }
}

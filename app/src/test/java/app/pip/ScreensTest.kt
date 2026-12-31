package app.pip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Disegna le schermate vere in build/screens, senza emulatore. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "it-w411dp-h891dp-xhdpi")
abstract class Screens {
    protected val names = listOf("WhatsApp", "Gmail", "Spotify", "Google Maps", "Instagram", "Chrome", "Telegram", "Foto", "YouTube", "Calendario")
    protected val apps = names.map { AppEntry(it, "p." + it.lowercase().replace(" ", ""), "M") }
    protected var launched: String? = null
    protected var started: android.content.Intent? = null

    @org.junit.Before fun senzaVestiti() = Outfit.choose(RuntimeEnvironment.getApplication(), Outfit.NONE)

    protected fun host(a: Activity) = object : PanelHost {
        override val notes = NoteStore(a)
        override fun launch(app: AppEntry) { launched = app.label }
        override fun icon(app: AppEntry, done: (Bitmap) -> Unit) {
            val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            round(Color.HSVToColor(floatArrayOf(names.indexOf(app.label) * 36f, .55f, .8f)), 48f).apply { setBounds(0, 0, 96, 96); draw(Canvas(b)) }
            done(b)
        }
        override fun start(i: android.content.Intent) { started = i }
        override val canListen = true
        override fun listen(on: Boolean) {}
        override fun voiceChoice(download: Boolean) {}
        override fun grantUsage() {}
        override fun closed() {}
    }

    protected fun shot(v: View, name: String) {
        val w = 822; val h = 1782
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(0xFF9FB4C4.toInt()); v.draw(this) }
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun panel(a: Activity, granted: Boolean = true) =
        PanelView(a, host(a)).apply { setData(apps, Usage(apps.map { it.pkg }, emptyMap()), granted); vibe = Vibe.of(10, 80, false); pip.settle() }

    protected fun go(v: PanelView) = v.input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "it-w411dp-h891dp-xhdpi")
class ScreensTest : Screens() {
    private fun screens(tag: String) {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val v = panel(a)
        listOf("Chiamare l'idraulico per la caldaia", "Regalo per Anna: il libro di cui parlava a cena, quello con la copertina verde", "Parcheggio B2, posto 114")
            .forEach { v.input.setText(it); v.input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO) }
        assertEquals(3, NoteStore(a).all().size)
        v.pip.settle(); shot(v, "$tag-home")
        v.input.setText("am"); v.pip.settle(); shot(v, "$tag-cerca")
        v.input.setText("Comprare il latte"); v.pip.settle(); shot(v, "$tag-nota")
        v.input.setText("gmial"); v.input.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_GO)
        assertEquals("Gmail", launched)
        shot(panel(a, false), "$tag-senza-permesso")
        val m = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        shot(m.findViewById(android.R.id.content), "$tag-setup")
        for (sk in Skin.entries) { Skin.choose(a, sk); shot(panel(a), "$tag-${sk.name}") }
        Skin.choose(a, Skin.CUB)
    }

    /** Ritratti: ogni aspetto con espressioni, saluto, coccola e linguetta. */
    @Test fun ritratti() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val out = Bitmap.createBitmap(2520, 1240, Bitmap.Config.ARGB_8888); val c = Canvas(out).apply { drawColor(0xFF6A7780.toInt()) }
        fun size(v: View, w: Int, h: Int) {
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
        }
        fun put(v: View, x: Float, y: Float) { c.save(); c.translate(x, y); v.draw(c); c.restore() }
        val scratch = Canvas(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888))
        Skin.entries.forEachIndexed { row, sk ->
            val y = row * 310f + 20
            listOf(PipView.Mood.CALM, PipView.Mood.HAPPY, PipView.Mood.PUZZLED, PipView.Mood.SLEEPY, PipView.Mood.WORRIED).forEachIndexed { i, m ->
                val v = PipView(a, false, sk).apply { mood(m); settle() }; size(v, 280, 280); put(v, i * 310f + 20, y)
            }
            listOf<(PipView) -> Unit>({ it.wave() }, { it.cuddle() }).forEachIndexed { i, act ->
                val v = PipView(a, true, sk).apply { settle() }; size(v, 256, 240); act(v)
                repeat(35) { Thread.sleep(16); v.draw(scratch) }
                put(v, 1580f + i * 310, y + 20)
            }
            Skin.choose(a, sk)
            val h = HandleView(a, {}) { _, _, _ -> }; size(h, 48, 240); assertEquals(sk, Skin.current(a))
            c.save(); c.scale(2f, 2f, 2320f, y); put(h, 2320f, y - 40); c.restore()
        }
        Skin.choose(a, Skin.CUB)
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "ritratti.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }


    @Test fun assistente() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val v = PanelView(a, host(a)).apply {
            setData(apps, Usage(apps.map { it.pkg }, emptyMap()), true, listOf(Contact("Anna Rossi", "333 000 0000"), Contact("Marco Bianchi", "333 000 0001"))); vibe = Vibe.of(10, 80, false)
        }
        fun type(q: String, name: String) { v.input.setText(q); v.pip.settle(); shot(v, name) }
        type("ricordami domani alle 9:30 di chiamare Anna", "a-promemoria"); go(v)
        type("timer pasta 8 min", "a-timer"); go(v)
        assertEquals(listOf("Pasta", "Chiamare Anna"), Reminders.all(a).map { it.text })
        v.pip.settle(); shot(v, "a-home")
        type("18% di 240", "a-conto"); type("ricordami di comprare il latte", "a-quando"); type("anna", "a-contatto")
        v.input.setText("chiama anna"); go(v); assertEquals("tel:333%20000%200000", started?.dataString)
        shot(panel(a).apply { vibe = Vibe.of(2, 80, false); pip.settle() }, "a-notte")
        shot(panel(a).apply { vibe = Vibe.of(15, 12, false); pip.settle() }, "a-batteria")
    }

    @Test fun voce() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = panel(a)
        v.askVoice(true); v.pip.settle(); shot(v, "v-scelta")
        v.listening(); v.pip.settle(); shot(v, "v-ascolta")
        v.heard("ricordami domani", false); v.heard("ricordami domani alle 9 di chiamare Anna", true); v.pip.settle(); shot(v, "v-promemoria")
        assertEquals("Un promemoria aspetta conferma", 0, Reminders.all(a).size)
        v.heard("timer 5 minuti", true); assertEquals(1, Reminders.all(a).size)
        v.heard("segna comprare il latte", true); assertEquals("Comprare il latte", NoteStore(a).all().first().text)
        v.heard("apri la spotify", true); assertEquals("Spotify", launched)
    }

    @Test fun vestiti() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val out = Bitmap.createBitmap(6 * 300 + 20, 4 * 300 + 20, Bitmap.Config.ARGB_8888); val c = Canvas(out).apply { drawColor(0xFF6A7780.toInt()) }
        Skin.entries.forEachIndexed { row, sk -> Outfit.entries.forEachIndexed { i, o ->
            val v = PipView(a, i % 2 == 1, sk, o, true).apply { if (i == 2) mood(PipView.Mood.HAPPY); settle() }
            v.measure(View.MeasureSpec.makeMeasureSpec(280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 280, 280)
            c.save(); c.translate(i * 300f + 20, row * 300f + 20); v.draw(c); c.restore()
        } }
        File("build/screens").mkdirs(); File("build/screens/vestiti.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Outfit.choose(a, Outfit.SANTA.name); shot(panel(a), "v-natale")
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        val m = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); shot(m.findViewById(android.R.id.content), "v-setup")
    }

    /** Pensierino e mini-movimento nel servizio vero, e silenzio quando serve. */
    @Test fun vita() {
        val app = RuntimeEnvironment.getApplication(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        val c = Robolectric.buildService(PipService::class.java).create().startCommand(0, 1); val s = c.get()
        fun field(n: String) = PipService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(s)
        val say = PipService::class.java.getDeclaredMethod("say", String::class.java, Boolean::class.java).apply { isAccessible = true }
        say.invoke(s, "Ti voglio bene. Fine del messaggio.", false)
        val b = field("bubble") as View; val lp = b.layoutParams as android.view.WindowManager.LayoutParams
        org.junit.Assert.assertTrue("Il fumetto sta nello schermo: ${lp.x}", lp.x >= 0 && lp.x + b.measuredWidth <= 822)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(8, java.util.concurrent.TimeUnit.SECONDS); org.junit.Assert.assertNull(field("bubble"))
        val h = field("handle") as HandleView; h.stir(); org.robolectric.shadows.ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals("Il movimento finisce", null, HandleView::class.java.getDeclaredField("motion").apply { isAccessible = true }.get(h))
        assertEquals(null, field("badge")); val tm = Reminders.add(app, System.currentTimeMillis() + 300_000, "Timer", true); org.junit.Assert.assertNotNull(field("badge")); Reminders.remove(app, tm.id); assertEquals(null, field("badge"))
        c.destroy()
        // Frequenza: il primo mai subito, poi mai prima di 20 ore, mai di notte, mai se disattivati.
        app.getSharedPreferences("pip", 0).edit().remove("nextLove").commit()
        val t = 1_800_000_000_000L; val hour = 3_600_000L
        assertEquals(false, Life.due(app, t, 12)); assertEquals(false, Life.due(app, t + 2 * hour, 12)); assertEquals(true, Life.due(app, t + 25 * hour, 12))
        assertEquals(false, Life.due(app, t + 25 * hour, 23)); Life.thought(app, t); assertEquals(false, Life.due(app, t + 19 * hour, 12)); assertEquals(true, Life.due(app, t + 53 * hour, 12))
        Life.setLoves(app, false); assertEquals(false, Life.due(app, t + 99 * hour, 12))
    }

    /** Il caso segnalato: scrivere un timer e toccare il tasto non deve creare una nota. */
    @Test fun tastoTimer() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = panel(a)
        val button = PanelView::class.java.getDeclaredField("save").apply { isAccessible = true }.get(v) as View
        for (q in listOf("timer 5 minuti", "timer 10", "sveglia 7")) { v.input.setText(q); button.performClick() }
        assertEquals(0, NoteStore(a).all().size); assertEquals(3, Reminders.all(a).size); assertEquals(2, Reminders.all(a).count { it.timer })
        v.input.setText("timer"); v.pip.settle(); shot(v, "t-scelta"); button.performClick(); go(v); assertEquals(0, NoteStore(a).all().size)
        v.input.setText("timer pasta 8"); v.pip.settle(); shot(v, "t-avvia"); v.input.setText(""); v.pip.settle(); shot(v, "t-home")
        val t = Reminders.all(a).first { it.timer }; Reminders.plus(a, t.id); assertEquals(t.at + 60_000, Reminders.find(a, t.id)!!.at)
        v.input.setText("Comprare il pane"); button.performClick(); assertEquals("Comprare il pane", NoteStore(a).all().single().text)
        v.input.setText("nota comprare le uova"); button.performClick(); assertEquals("Comprare le uova", NoteStore(a).all().first().text)
        v.input.setText("impostazioni pip"); button.performClick(); assertEquals(SettingsActivity::class.java.name, started?.component?.className)
        val w = panel(a); w.input.setText("aiuto"); go(w); w.pip.settle(); shot(w, "t-aiuto")
        val icon = Bitmap.createBitmap(1000, 440, Bitmap.Config.ARGB_8888); val c = Canvas(icon).apply { drawColor(-1) }
        a.getDrawable(R.mipmap.ic_launcher)!!.apply { setBounds(20, 20, 420, 420); draw(c); setBounds(480, 60, 624, 204); draw(c); setBounds(680, 60, 752, 132); draw(c) }
        (a.getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable).monochrome!!.apply { setTint(0xFF3B5BA5.toInt()); setBounds(480, 230, 680, 430); draw(c) }
        File("build/screens/icona.png").outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun abitudini() {
        val a = Robolectric.buildActivity(HabitsActivity::class.java).setup().get(); val zone = java.time.ZoneId.of("Europe/Rome")
        fun at(day: Int, h: Int) = java.time.LocalDateTime.of(2026, 1, day, h, 10).atZone(zone).toInstant().toEpochMilli()
        // Feriali 12-16 gennaio: Gmail, Spotify e Chrome alle 8; Instagram e YouTube alle 21.
        val opens = (12..16).flatMap { g -> listOf("p.gmail" to at(g, 8), "p.spotify" to at(g, 8), "p.chrome" to at(g, 8), "p.instagram" to at(g, 21), "p.youtube" to at(g, 21), "p.foto" to at(g, 21)) }
        Habits.learn(a, opens, at(16, 23), zone); val t = Habits.table(a)
        assertEquals(setOf("p.gmail", "p.spotify", "p.chrome"), Habits.usual(t, java.time.LocalDateTime.of(2026, 1, 19, 8, 30)).toSet())
        assertEquals(setOf("p.instagram", "p.youtube", "p.foto"), Habits.usual(t, java.time.LocalDateTime.of(2026, 1, 19, 21, 0)).toSet())
        assertEquals(emptyList<String>(), Habits.usual(t, java.time.LocalDateTime.of(2026, 1, 19, 15, 0)))
        Habits.learn(a, opens, at(16, 23), zone); assertEquals("Non conta due volte", 5f, Habits.table(a)["p.gmail"]!![8], .01f)
        Habits.learn(a, emptyList(), at(16, 23) + 14 * 86_400_000L, zone); assertEquals("Dopo due settimane vale la metà", 2.5f, Habits.table(a)["p.gmail"]!![8], .05f)
        repeat(3) { Habits.usedTimer(a, 8) }; assertEquals(listOf(3, 5, 8, 10, 15, 30), Habits.timers(a))
        val people = listOf(Contact("Anna Rossi", "333") to 14, Contact("Marco Bianchi", "334") to 9, Contact("Studio Verdi", "335") to 4)
        a.show(apps, mapOf("p.whatsapp" to 17_000_000L, "p.instagram" to 12_300_000L, "p.youtube" to 9_000_000L, "p.chrome" to 4_000_000L, "p.spotify" to 2_100_000L), t, people, true)
        shot(a.findViewById(android.R.id.content), "h-abitudini")
        val v = PanelView(a, host(a)).apply { setData(apps, Usage(apps.map { it.pkg }, emptyMap(), listOf("p.gmail", "p.spotify", "p.chrome", "p.calendario"), people.map { it.first }), true); vibe = Vibe.of(8, 80, false); pip.settle() }
        shot(v, "h-pannello")
        Habits.setOn(a, false); assertEquals(0, Habits.table(a).size); Habits.learn(a, opens, at(16, 23), zone); assertEquals(0, Habits.table(a).size)
    }

    /** Alla chiusura il velo e la scheda arrivano a zero prima che la finestra venga tolta, una volta sola. */
    @Test fun chiusura() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); var closed = 0; var left = -1
        lateinit var v: PanelView
        v = PanelView(a, object : PanelHost by host(a) { override fun closed() { closed++; left = v.background.alpha } }); a.setContentView(v); v.enter()
        org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS); org.junit.Assert.assertTrue(v.background.alpha > 100)
        v.close(); v.close(); org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertEquals(1, closed); assertEquals(0, left)
    }

    @Test fun icone() {
        val a = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); val pm = a.packageManager
        val wear = SettingsActivity::class.java.getDeclaredMethod("wear", String::class.java).apply { isAccessible = true }
        fun shown() = pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER).setPackage(a.packageName), 0).map { it.activityInfo.name }
        assertEquals(listOf("app.pip.MainActivity"), shown()); wear.invoke(a, "IconNight"); assertEquals(listOf("app.pip.IconNight"), shown()); wear.invoke(a, "MainActivity"); assertEquals(listOf("app.pip.MainActivity"), shown())
    }

    @Test fun avviso() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(a.application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val r = Reminders.add(a, System.currentTimeMillis() + 1000, "Chiamare Anna per il compleanno", false)
        val alarms = org.robolectric.Shadows.shadowOf(a.getSystemService(android.app.AlarmManager::class.java))
        assertEquals(r.at, alarms.scheduledAlarms.single().triggerAtTime)
        val nm = org.robolectric.Shadows.shadowOf(a.getSystemService(android.app.NotificationManager::class.java))
        Reminders.fire(a, r.id); assertEquals(1, nm.size()); org.junit.Assert.assertTrue(Reminders.find(a, r.id)!!.fired)
        val before = alarms.scheduledAlarms.size; Reminders.rescheduleAll(a); assertEquals(before, alarms.scheduledAlarms.size)
        Reminders.snooze(a, r.id); assertEquals(0, nm.size()); assertEquals(1, Reminders.all(a).size)
        val f = android.widget.FrameLayout(a).apply { setPadding(20, 1100, 20, 0); addView(AlertView(a, r) {}.apply { pip.settle() }) }
        shot(f, "a-avviso")
    }

    @Test fun gioco() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val g = CatchView(a) {}; shot(g, "g-inizio")
        fun touch(x: Float) = g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_DOWN, x, 900f, 0))
        val game = CatchView::class.java.getDeclaredField("game").apply { isAccessible = true }; fun now() = game.get(g) as Catch
        fun phase() = g.phase.toString()
        // I frutti cadono a caso: finché si prova la giornata, il giocatore finto non può perdere.
        val lives = Catch::class.java.getDeclaredField("lives").apply { isAccessible = true }
        // Raccoglie, e quando la pila è alta va al cesto; a fine giornata sceglie una carta.
        fun run(frames: Int, until: () -> Boolean = { false }) { var n = 0; while (n++ < frames && !until() && phase() == "PLAY") { val m = now(); lives.setInt(m, 3); if (n % 8 == 0) touch(822 * (if (m.load.size >= 6) m.nest else m.items.filter { it.kind != Catch.Kind.CHILI && it.y < m.top }.maxByOrNull { it.y }?.x ?: .5f)); g.advance(.016f) } }
        touch(411f); run(60); shot(g, "g-giorno"); run(4000) { now().load.size == 5 }; shot(g, "g-partita"); run(4000) { now().banked > 0 }; run(12); shot(g, "g-cesto")
        run(9000) { phase() == "CHOOSE" }; assertEquals("CHOOSE", phase()); repeat(40) { g.advance(.016f) }; shot(g, "g-scelta")
        fun tap(x: Float, y: Float) { for (k in 0..1) g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, k, x, y, 0)) }
        tap(411f, 60f); assertEquals("Fuori dalle carte non succede nulla", "CHOOSE", phase()); tap(411f, 900f); assertEquals("PLAY", phase()); assertEquals(2, now().day); org.junit.Assert.assertEquals(1, now().perks.values.sum())
        g.pause(); shot(g, "g-pausa"); touch(411f)
        var n = 0
        while (phase() != "OVER" && n++ < 60_000) { if (phase() == "CHOOSE") { repeat(40) { g.advance(.016f) }; tap(411f, 900f) }; if (n % 20 == 0) touch(80f + (n * 13) % 660); g.advance(.016f) }
        assertEquals("OVER", phase()); touch(400f); assertEquals("Non deve ripartire subito", "OVER", phase())
        org.junit.Assert.assertTrue(a.getSharedPreferences("pip", 0).getInt("best", 0) > 0)
        shot(g, "g-fine")
    }

    @Test fun giochiNuovi() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val pr = a.getSharedPreferences("pip", 0)
        fun ev(g: View, t: Int, x: Float) = g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, t, x, 1600f, 0))
        shot(GameMenu(a) {}, "n-menu")
        val g = PuffView(a) {}; shot(g, "n-coccole0"); ev(g, 0, 411f); var picks = 0
        val puff = PuffView::class.java.getDeclaredField("game").apply { isAccessible = true }
        fun now() = puff.get(g) as Puff
        val taken = HashSet<String>(); var n = 0
        while (g.phase != Stage.Phase.OVER && n++ < 90_000) {
            if (g.phase == Stage.Phase.CHOOSE) { repeat(40) { g.advance(1 / 60f) }; if (taken.add("scelta")) shot(g, "n-scelta"); for (k in 0..1) g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, k, 411f, 900f, 0)); picks++; assertEquals(Stage.Phase.PLAY, g.phase); ev(g, 0, 411f) }
            // Insegue i batuffoli e non muore mai prima di aver visto i primi capi.
            val m = now(); if (m.wave < 17) Puff::class.java.getDeclaredField("lives").apply { isAccessible = true }.setInt(m, 3)
            val to = m.foes.filter { it.happy < 0 }.maxByOrNull { it.y }?.x ?: .5f; ev(g, 0, 0f); ev(g, 2, (to - PuffView::class.java.getDeclaredField("aim").apply { isAccessible = true }.getFloat(g)) * 822); g.advance(1 / 60f)
            if (m.foes.any { it.happy < 0 && it.y > .45f }) for (w in listOf(3, 5, 6, 10, 13, 15)) if (m.wave == w && (w % 5 != 0 || m.drops.size > 4) && taken.add("$w")) shot(g, "n-coccole$w")
        }
        org.junit.Assert.assertTrue(picks > 5)
        assertEquals(Stage.Phase.OVER, g.phase); org.junit.Assert.assertTrue(pr.getInt("bestPuff", 0) > 0); ev(g, 0, 400f); assertEquals(Stage.Phase.OVER, g.phase); shot(g, "n-coccole-fine")


        val field = LandView::class.java.getDeclaredField("land").apply { isAccessible = true }
        for (level in 1..4) {
            pr.edit().putInt("landLevel", level).commit(); val l = LandView(a) {}; shot(l, "n-paese$level-0"); ev(l, 0, 270f); org.junit.Assert.assertEquals(Stage.Phase.PLAY, l.phase)
            // Corre e salta a intervalli, con due dita: basta per vedere diversi punti del livello.
            repeat(60 * 5) { l.touchFor(it % 70 < 30); l.advance(1 / 60f) }; shot(l, "n-paese$level-1"); repeat(60 * 4) { l.touchFor(it % 50 < 25); l.advance(1 / 60f) }; shot(l, "n-paese$level-2")
        }
        for ((k, sign) in listOf("?", "T", "^", "M", "r", "!").withIndex()) {
            val lv = (5..40).first { n -> Land.make(n).let { m -> if (sign == "M") m.movers.isNotEmpty() else if (sign == "r") m.foes.any { it.kind == Land.Kind.HOG } else m.grid.any { it.contains(sign[0]) } } }
            pr.edit().putInt("landLevel", lv).commit(); val l = LandView(a) {}; shot(l, "n-x"); ev(l, 0, 270f); val m = field.get(l) as Land
            val at = when (sign) { "M" -> m.movers[0].x0; "r" -> m.foes.first { it.kind == Land.Kind.HOG }.x; else -> m.grid.first { it.contains(sign[0]) }.indexOf(sign[0]) + .5f }
            Land::class.java.getDeclaredField("x").apply { isAccessible = true }.setFloat(m, (at / 8).toInt() * 8 + .5f); ev(l, 1, 270f); l.advance(1 / 60f); shot(l, "n-pezzo$k")
        }
        // I pezzi con le meccaniche dei mondi.
        for ((k, sign) in listOf("c" to 12, "u" to 20, "i" to 28, "S" to 6).withIndex()) {
            val l = LandView(a, sign.second) {}; shot(l, "n-x"); ev(l, 0, 270f); val m = field.get(l) as Land; val at = m.grid.first { it.contains(sign.first[0]) }.indexOf(sign.first[0]); Land::class.java.getDeclaredField("x").apply { isAccessible = true }.setFloat(m, (at / 8) * 8 + .5f); ev(l, 1, 270f); repeat(150) { l.advance(1 / 60f) }; shot(l, "n-mondo$k")
        }
        // Al traguardo: riepilogo, si salva subito, e un tocco porta al livello dopo.
        pr.edit().putInt("landLevel", 2).commit(); val l = LandView(a) {}; shot(l, "n-x"); ev(l, 0, 270f)
        val w = field.get(l) as Land; Land::class.java.getDeclaredField("x").apply { isAccessible = true }.setFloat(w, w.goal - .5f); repeat(120) { l.advance(1 / 60f) }; shot(l, "n-paese-fine")
        val lb = LandBook(a); assertEquals(3, lb.top); org.junit.Assert.assertTrue(lb.stars(2) in 1..3 && lb.time(2) > 0 && lb.time(1) == 0); ev(l, 0, 270f); assertEquals(3, (field.get(l) as Land).level); assertEquals(Stage.Phase.PLAY, l.phase)
        pr.edit().putInt("landLevel", 14).putString("landStars", "3323123211321").commit(); shot(LandHome(a) {}, "n-paese-mappa")
        l.pause(); assertEquals(Stage.Phase.PAUSED, l.phase)
        // Parole chiave.
        assertEquals(Game.PUFF, Game.asked("Coccole")); assertEquals(Game.LAND, Game.asked("gioca a paese morbido")); org.junit.Assert.assertTrue(Game.known("gioca") && Game.asked("gioca") == null && !Game.known("whatsapp"))
        val v = panel(a); v.input.setText("avventura"); (PanelView::class.java.getDeclaredField("save").apply { isAccessible = true }.get(v) as View).performClick(); assertEquals("LAND", started?.getStringExtra("game"))
        // Dal gioco si torna al menu, dal menu si esce.
        val act = Robolectric.buildActivity(GameActivity::class.java).setup().get(); GameActivity::class.java.getDeclaredMethod("play", Game::class.java).apply { isAccessible = true }.invoke(act, Game.LAND)
        @Suppress("DEPRECATION") act.onBackPressed(); org.junit.Assert.assertFalse(act.isFinishing); @Suppress("DEPRECATION") act.onBackPressed(); org.junit.Assert.assertTrue(act.isFinishing)
    }
    @Test fun rompicapo() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val g = PuzzleView(a, 1) {}; shot(g, "z-inizio"); repeat(60) { g.advance(1 / 60f) }; shot(g, "z-gioco")
        val field = PuzzleView::class.java.getDeclaredField("game").apply { isAccessible = true }; fun f(n: String) = PuzzleView::class.java.getDeclaredField(n).apply { isAccessible = true }.getFloat(g)
        fun z() = field.get(g) as Puzzle
        fun drag(path: List<Int>) { val s = f("cell"); path.forEachIndexed { n, i -> g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, if (n == 0) 0 else 2, f("left0") + (i % z().wide + .5f) * s, f("top0") + (i / z().wide + .5f) * s, 0)) }; g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, 1, 0f, 0f, 0)); repeat(30) { g.advance(1 / 60f) } }
        // La soluzione si calcola su una copia, così in partita non risulta nessun aiuto.
        val copy = Puzzle(1); val first = copy.hint(); copy.eat(first); drag(first); org.junit.Assert.assertTrue(z().served.any { it }); shot(g, "z-dopo")
        while (!copy.done) { val h = copy.hint(); copy.eat(h); drag(h) }; org.junit.Assert.assertTrue(z().done); repeat(90) { g.advance(1 / 60f) }; shot(g, "z-fine"); assertEquals(3, MunchBook(a).plate(1))
        g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, 0, 400f, 900f, 0)); assertEquals(2, z().number)
        for (n in listOf(20, 30, 48)) { val v = PuzzleView(a, n) {}; shot(v, "z-x"); repeat(70) { v.advance(1 / 60f) }; shot(v, "z-$n") }
        for (n in 2..14) MunchBook(a).solve(n, 1 + n % 3); shot(PuzzleHome(a) {}, "z-mappa"); shot(MunchHome(a) {}, "z-home")
        // Un passo indietro alla volta: rompicapo, mappa, Fame di numeri, menu, fuori.
        val act = Robolectric.buildActivity(GameActivity::class.java).setup().get()
        fun call(n: String) = GameActivity::class.java.getDeclaredMethod(n).apply { isAccessible = true }.invoke(act)
        fun top() = act.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        GameActivity::class.java.getDeclaredMethod("play", Game::class.java).apply { isAccessible = true }.invoke(act, Game.MUNCH); call("puzzles"); org.junit.Assert.assertTrue(top() is PuzzleHome); call("leave"); org.junit.Assert.assertTrue(top() is MunchHome); call("leave"); org.junit.Assert.assertTrue(top() is GameMenu); call("leave"); org.junit.Assert.assertTrue(act.isFinishing)
    }

    /** La fionda in orizzontale: mappa, mira, volo, poteri, potenziamenti, tutte le costruzioni e le due fini. */
    @Test fun fionda() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val book = SlingBook(a); shot(SlingHome(a) {}, "p-mappa0"); assertEquals(0, book.total); org.junit.Assert.assertTrue(book.open(2) && !book.open(3)); for (l in 1..8) book.earn(l, 1 + l % 3); book.earn(1, 1); assertEquals(2, book.stars(1)); org.junit.Assert.assertTrue(book.open(10) && !book.open(11)); shot(SlingHome(a) {}, "p-mappa")
        fun wide(v: View, n: String) { v.measure(View.MeasureSpec.makeMeasureSpec(1782, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1782, 822); val b = Bitmap.createBitmap(1782, 822, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("build/screens/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val sling = SlingView::class.java.getDeclaredField("game").apply { isAccessible = true }
        fun of(v: SlingView) = sling.get(v) as Sling
        for (l in 1..Castles.COUNT) { val v = SlingView(a, l) {}; wide(v, "p-x"); v.go(); repeat(150) { v.advance(1 / 60f) }; wide(v, "p-castello$l"); of(v).launch(.42f, .72f); repeat(48) { v.advance(1 / 60f) }; of(v).act(); repeat(if (l % 2 == 0) 14 else 30) { v.advance(1 / 60f) }; wide(v, "p-colpo$l") }
        val o = SlingView(a, 1) {}; wide(o, "p-x"); o.go()
        fun at(k: Int, x: Float, y: Float) = o.onTouchEvent(android.view.MotionEvent.obtain(0, 0, k, x, y, 0))
        fun run(t: Float) = repeat((t * 60).toInt()) { o.advance(1 / 60f) }
        run(1f)
        at(0, 700f, 500f); at(2, 695f, 503f); at(1, 695f, 503f); assertEquals("Un tiro appena accennato non parte", Sling.State.AIM, of(o).state)
        val was = book.stock(Boost.SIGHT); at(0, 60f, 176f); at(1, 60f, 176f); org.junit.Assert.assertTrue(of(o).sight); assertEquals(was - 1, book.stock(Boost.SIGHT))
        at(0, 700f, 500f); at(2, 500f, 600f); run(.05f); wide(o, "p-mira"); at(1, 500f, 600f); assertEquals(Sling.State.FLY, of(o).state); run(.4f); at(0, 900f, 400f); org.junit.Assert.assertTrue(of(o).spent); run(.1f); wide(o, "p-volo")
        var n = 0; while (of(o).state != Sling.State.OVER && n++ < 60) { if (of(o).state == Sling.State.AIM) of(o).launch(1.4f, 0f); run(1f) }; assertEquals(Sling.State.OVER, of(o).state); wide(o, "p-perso"); o.pause(); assertEquals(Stage.Phase.PAUSED, o.phase); wide(o, "p-pausa")
        o.go(); run(.1f); of(o).flat.bodies.removeAll { it.kind == Body.Kind.FOE }; of(o).launch(.3f, .3f); run(5f); assertEquals(Sling.State.WON, of(o).state); wide(o, "p-vinto"); assertEquals(3, book.stars(1))
        val hd = SlingView(a, Sling.HARD + 3) {}; wide(hd, "p-x"); hd.go(); repeat(150) { hd.advance(1 / 60f) }; wide(hd, "p-sfida"); of(hd).flat.bodies.removeAll { it.kind == Body.Kind.FOE }; of(hd).launch(.3f, .3f); repeat(300) { hd.advance(1 / 60f) }; wide(hd, "p-corona"); org.junit.Assert.assertTrue(book.crowned(3) && book.crownTotal == 1)
        val e = SlingView(a, 0) {}; wide(e, "p-inizio"); e.onTouchEvent(android.view.MotionEvent.obtain(0, 100, 0, 1f, 700f, 0)); n = 0; while (e.phase == Stage.Phase.PLAY && n++ < 90) { of(e).launch(1.4f, 0f); repeat(60) { e.advance(1 / 60f) } }; assertEquals("Finiti i tiri si perde", Stage.Phase.OVER, e.phase); repeat(60) { e.advance(1 / 60f) }; wide(e, "p-fine")
        // Tutto il cast, imbronciato e contento.
        val b = Bitmap.createBitmap(1700, 760, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFFDDF0FF.toInt()); val t = Troupe(Art()); t.comb(60f); for (w in Cast.entries) for (j in 0..1) { c.save(); c.translate(140f + w.ordinal % 5 * 355f + j * 165f, 180f + w.ordinal / 5 * 360f); t.draw(c, w, 60f, j.toFloat(), 0f, 1f, w.ordinal); c.restore() }; File("build/screens/cast.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Weights: mappa, mira, ogni pezzo, folata, conto alla rovescia, le due fini e la resistenza. */
    @Test fun weights() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val book = WeightsBook(a); org.junit.Assert.assertTrue(book.open(2) && !book.open(3)); for (l in 1..9) book.earn(l, 1 + l % 3); book.earn(2, 1); assertEquals(3, book.stars(2)); shot(WeightsHome(a) {}, "x-mappa")
        val field = WeightsView::class.java.getDeclaredField("game").apply { isAccessible = true }
        fun of(v: WeightsView) = field.get(v) as Weights
        fun run(v: WeightsView, t: Float) = repeat((t * 60).toInt()) { v.advance(1 / 60f) }
        fun ev(v: View, k: Int, x: Float) = v.onTouchEvent(android.view.MotionEvent.obtain(0, 0, k, x, 1200f, 0))
        val v = WeightsView(a, 1) {}; shot(v, "x-0"); v.go(); run(v, .5f); ev(v, 0, 300f); ev(v, 2, 240f); run(v, .1f); shot(v, "x-mira"); ev(v, 1, 240f); assertEquals(1, of(v).placed); run(v, .2f); shot(v, "x-cade"); run(v, .8f); ev(v, 0, 580f); ev(v, 1, 580f); run(v, 2f); assertEquals(Weights.State.HOLD, of(v).state); shot(v, "x-conto"); run(v, 3f); assertEquals(Weights.State.WON, of(v).state); org.junit.Assert.assertTrue(book.stars(1) >= 2); shot(v, "x-vinto")
        v.go(2); run(v, .3f); repeat(4) { ev(v, 0, 790f); ev(v, 1, 790f); run(v, 1f) }; assertEquals(Weights.State.LOST, of(v).state); shot(v, "x-perso"); v.go(); assertEquals(0, of(v).placed); v.pause(); shot(v, "x-pausa")
        for (l in listOf(9, 18, 20, 24)) { val g = WeightsView(a, l) {}; shot(g, "x-x"); g.go(); run(g, .2f); var n = 0; while (of(g).queue.size > 2 && of(g).state == Weights.State.PLACE && n++ < 40) { val w = of(g); val m = w.current!!.mass; val u = (-17..17).map { it / 20f }.minByOrNull { x -> kotlin.math.abs(w.torque() + m * (x - w.pivot)) + if (w.items.any { kotlin.math.abs(it.u - x) < it.kind.half + w.current!!.half }) .25f else 0f }!!; w.drop(u); run(g, 1f); if (w.blow > 0 || w.warn > 0) shot(g, "x-vento$l") }; shot(g, "x-livello$l") }
        val e = WeightsView(a, 0) {}; shot(e, "x-resistenza"); e.onTouchEvent(android.view.MotionEvent.obtain(0, 100, 0, 1f, 700f, 0)); run(e, 3f); shot(e, "x-resistenza1"); var n = 0; while (e.phase == Stage.Phase.PLAY && n++ < 200) { of(e).drop(.9f); run(e, 1f) }; assertEquals(Stage.Phase.OVER, e.phase); run(e, 1f); shot(e, "x-fine")
        assertEquals(Game.WEIGHTS, Game.asked("bilancia")); shot(GameMenu(a) {}, "x-menu")
        // Fine a tutti i pezzi, in fila.
        val b = Bitmap.createBitmap(1700, 420, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFFF3EAFF.toInt()); val q = Pieces(Art()); for (k in Weights.Kind.entries) { c.save(); c.translate(110f + k.ordinal * 185f, 360f); q.draw(c, k, 560f, null, 1f); c.restore() }; val chick = Weights.Item(Weights.Kind.EGG, 0f).also { it.hatched = true }; c.save(); c.translate(1600f, 360f); q.draw(c, Weights.Kind.EGG, 560f, chick, 1f); c.restore(); File("build/screens/pezzi.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun LandView.touchFor(jump: Boolean) {
        val pp = Array(2) { android.view.MotionEvent.PointerProperties().apply { id = it } }; val pc = Array(2) { i -> android.view.MotionEvent.PointerCoords().apply { x = if (i == 0) 270f else 700f; y = 1600f } }
        onTouchEvent(android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_MOVE, if (jump) 2 else 1, pp, pc, 0, 0, 1f, 1f, 0, 0, 0, 0))
    }

    @Test fun indietro() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); var closed = 0
        val v = PanelView(a, object : PanelHost by host(a) { override fun closed() { closed++ } }).apply { setData(apps, Usage(apps.map { it.pkg }, emptyMap()), true); pip.settle() }; a.setContentView(v)
        val help = PanelView::class.java.getDeclaredField("help").apply { isAccessible = true }; val lead = PanelView::class.java.getDeclaredField("lead").apply { isAccessible = true }.get(v) as View
        fun idle() = org.robolectric.shadows.ShadowLooper.idleMainLooper(600, java.util.concurrent.TimeUnit.MILLISECONDS)
        fun find(g: View, s: String): View? = if (g is android.widget.TextView && g.text.toString() == s) g else (g as? android.view.ViewGroup)?.let { x -> (0 until x.childCount).firstNotNullOfOrNull { find(x.getChildAt(it), s) } }
        fun tap(s: String) { var x = find(v, s)!!; while (!x.hasOnClickListeners()) x = x.parent as View; x.performClick() }
        tap("Cosa puoi chiedere"); assertEquals(true, help.get(v)); shot(v, "q-aiuto"); tap("Torna al menu"); assertEquals(false, help.get(v))
        // Dalla freccia nel campo: esempio, elenco, inizio.
        tap("Cosa puoi chiedere"); tap("Torcia"); assertEquals("torcia", v.input.text.toString()); assertEquals("Indietro", lead.contentDescription)
        lead.performClick(); assertEquals("", v.input.text.toString()); assertEquals(true, help.get(v)); lead.performClick(); assertEquals(false, help.get(v)); assertEquals("Cerca", lead.contentDescription)
        // Il gesto indietro fa lo stesso e solo dall'inizio chiude.
        fun back() { v.dispatchKeyEvent(android.view.KeyEvent(1, 4)); idle() }
        tap("Cosa puoi chiedere"); back(); assertEquals(0, closed); v.input.setText("gma"); back(); assertEquals("", v.input.text.toString()); assertEquals(0, closed); back(); assertEquals(1, closed)
    }

    @Test fun numeriRapidi() {
        val act = Robolectric.buildActivity(QuickActivity::class.java).setup().get(); val content = act.findViewById<View>(android.R.id.content)
        shot(content, "q-vuoto")
        assertEquals(true, Quick.put(act, "Mamma", "+39 333 1234567")); assertEquals("Doppio", false, Quick.put(act, "Altro", "3331234567")); assertEquals(false, Quick.put(act, "X", "a"))
        assertEquals(true, Quick.put(act, "", "112")); assertEquals(true, Quick.put(act, "Studio Verdi", "075 555 0101")); assertEquals(listOf("Mamma", "112", "Studio Verdi"), Quick.all(act).map { it.name })
        Quick.up(act, 2); Quick.up(act, 0); assertEquals(listOf("Mamma", "Studio Verdi", "112"), Quick.all(act).map { it.name })
        assertEquals(true, Quick.put(act, "Mamma cell", "3331234567", 0)); Quick.remove(act, 2); assertEquals(listOf("Mamma cell", "Studio Verdi"), Quick.all(act).map { it.name })
        Quick.put(act, "Mamma", "3331234567", 0); Quick.put(act, "Luca Neri", "340 555 0102"); val again = Robolectric.buildActivity(QuickActivity::class.java).setup().get(); shot(again.findViewById(android.R.id.content), "q-elenco")
        // Nel pannello: un tocco compone; chi è già rapido non si ripete tra i frequenti.
        val v = PanelView(act, host(act)).apply { setData(apps, Usage(apps.take(5).map { it.pkg }, emptyMap(), calls = listOf(Contact("Mamma", "+393331234567"), Contact("Anna Rossi", "335"))), true); pip.settle() }; shot(v, "q-pannello")
        fun all(g: View): List<View> = listOf(g) + ((g as? android.view.ViewGroup)?.let { x -> (0 until x.childCount).flatMap { all(x.getChildAt(it)) } } ?: emptyList())
        assertEquals(1, all(v).count { it.contentDescription == "Chiama Mamma" }); all(v).first { it.contentDescription == "Chiama Mamma" }.performClick()
        assertEquals(android.content.Intent.ACTION_DIAL, started?.action); assertEquals("3331234567", started?.data?.schemeSpecificPart)
        // La chiamata diretta richiede sia la scelta sia il permesso.
        Quick.setDirect(act, true); assertEquals(false, Quick.direct(act)); org.robolectric.Shadows.shadowOf(act.application).grantPermissions(android.Manifest.permission.CALL_PHONE); assertEquals(android.content.Intent.ACTION_CALL, Quick.intent(act, Contact("a", "112")).action)
        // "Chiama mamma" funziona senza il permesso Contatti, e la parola chiave apre la configurazione.
        val w = panel(act); val save = PanelView::class.java.getDeclaredField("save").apply { isAccessible = true }
        w.input.setText("chiama mamma"); (save.get(w) as View).performClick(); assertEquals("3331234567", started?.data?.schemeSpecificPart)
        val z = panel(act); z.input.setText("numeri rapidi"); (save.get(z) as View).performClick(); assertEquals(QuickActivity::class.java.name, started?.component?.className)
    }

    /** Interruttore acceso, batteria da liberare e app trovata nonostante l'errore. */
    @Test fun acceso() {
        val app = RuntimeEnvironment.getApplication(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        app.getSharedPreferences("pip", 0).edit().putBoolean("on", true).commit()
        val m = Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); shot(m.findViewById(android.R.id.content), "z-acceso")
        val v = panel(m); v.input.setText("qhatsap"); v.pip.settle(); shot(v, "z-refuso"); go(v); assertEquals("WhatsApp", launched)
    }


    /** Senza alcun permesso il pannello si apre comunque e ricorda le app aperte da lì. */
    @Test fun senzaPermessi() {
        val c = Robolectric.buildActivity(PanelActivity::class.java).setup()
        Apps.remember(c.get(), "p.gmail"); Apps.remember(c.get(), "p.foto"); Apps.remember(c.get(), "p.gmail")
        assertEquals(listOf("p.gmail", "p.foto"), Apps.opened(c.get()))
        c.get().closed(); org.junit.Assert.assertTrue(c.get().isFinishing)
    }

    @Test fun chiaro() = screens("chiaro")
    @Test fun scuro() { RuntimeEnvironment.setQualifiers("+night"); screens("scuro") }
}

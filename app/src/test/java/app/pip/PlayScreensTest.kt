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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "it-w411dp-h891dp-xhdpi")
class PlayScreensTest : Screens() {
    /** Quattro momenti di ogni scenetta, uno accanto all'altro. */
    @Test fun scenette() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val w = 256; val h = 240; val gap = 120
        val out = Bitmap.createBitmap(4 * (w + gap), (PipView.Act.entries.size + 1) / 2 * (h + 130), Bitmap.Config.ARGB_8888); val wide = Bitmap.createBitmap(out.width * 2, out.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(wide).apply { drawColor(0xFF46525A.toInt()) }; val edge = android.graphics.Paint().apply { color = -1 }
        val acting = PipView::class.java.getDeclaredField("act").apply { isAccessible = true }
        for (x in PipView.Act.entries) {
            val v = PipView(a, true, Skin.entries[x.ordinal % 4], null).apply { val e = { n: Int -> View.MeasureSpec.makeMeasureSpec(n, View.MeasureSpec.EXACTLY) }; measure(e(w), e(h)); layout(0, 0, w, h); settle() }
            v.act(x); assertEquals(x, acting.get(v)); var t = 0f
            for (k in 0..3) {
                val at = x.seconds * listOf(.16f, .4f, .62f, .84f)[k]; while (t < at) { v.advance(.016f); t += .016f }
                c.save(); c.translate(((x.ordinal % 2) * 4 + k) * (w + gap) + gap / 2f, x.ordinal / 2 * (h + 130) + 110f); c.clipRect(-gap / 2f, -110f, w + gap / 2f, h + 20f)
                c.drawRect(-gap / 2f, h * .856f, w + gap / 2f, h + 20f, edge); v.draw(c); c.restore()
            }
            // Finisce da sola e torna al suo posto; se si scrive si interrompe subito.
            repeat(600) { v.advance(.016f) }; assertEquals(null, acting.get(v)); assertEquals(0f, PipView::class.java.getDeclaredField("ax").apply { isAccessible = true }.getFloat(v), .01f)
            v.act(x); v.advance(.3f); v.mood(PipView.Mood.READING); assertEquals(null, acting.get(v))
        }
        File("build/screens/s-scenette.png").apply { parentFile!!.mkdirs() }.outputStream().use { wide.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // A riposo e mentre dorme non parte nulla di vivace.
        val z = PipView(a, true).apply { mood(PipView.Mood.SLEEPY) }; z.act(); assertEquals(null, acting.get(z)); val q = PipView(a, false); q.act(PipView.Act.HOP); assertEquals(null, acting.get(q))
    }

    @Test fun fame() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); MunchBook(a).learned = true; val g = MunchView(a) {}; shot(GameMenu(a) {}, "n-menu"); shot(MunchHome(a) {}, "m-home0"); shot(g, "m-inizio")
        fun ev(t: Int, x: Float, y: Float) = g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, t, x, y, 0))
        @Suppress("UNCHECKED_CAST") fun <T> f(n: String): T = MunchView::class.java.getDeclaredField(n).apply { isAccessible = true }.get(g) as T
        val cell = f<Float>("cell")
        val l = f<Float>("left0")
        val t = f<Float>("top0")
        fun x(i: Int) = l + (i % 5 + .5f) * cell
        fun y(i: Int) = t + (i / 5 + .5f) * cell
        assertEquals(Stage.Phase.PLAY, g.phase)
        repeat(13) { n ->
            val m = f<Munch>("game"); val h = m.hint; ev(0, x(h[0]), y(h[0])); for (i in h.drop(1)) ev(2, x(i), y(i))
            if (n == 12) { g.advance(.016f); shot(g, "m-partita") }
            val eaten = m.eaten; ev(1, x(h.last()), y(h.last())); assertEquals(eaten + 1, m.eaten)
            if (n == 3) { repeat(12) { g.advance(.016f) }; shot(g, "m-boccone") }
            repeat(150) { g.advance(.016f) }
        }
        repeat(6000) { g.advance(.05f) }; assertEquals(Stage.Phase.OVER, g.phase); shot(g, "m-fine"); org.junit.Assert.assertTrue(a.getSharedPreferences("pip", 0).getInt("bestMunch", 0) > 0); assertEquals(Game.MUNCH, Game.asked("matematica"))
        assertEquals(13, MunchBook(a).dishes); org.junit.Assert.assertTrue(MunchBook(a).has(Goal.FIRST)); shot(MunchHome(a) {}, "m-home")
    }

    private fun solve(g: MunchView) {
        @Suppress("UNCHECKED_CAST") fun <T> f(n: String): T = MunchView::class.java.getDeclaredField(n).apply { isAccessible = true }.get(g) as T
        val m = f<Munch>("game"); val cell = f<Float>("cell"); val l = f<Float>("left0"); val t = f<Float>("top0")
        m.hint.forEachIndexed { n, i -> g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, if (n == 0) 0 else 2, l + (i % 5 + .5f) * cell, t + (i / 5 + .5f) * cell, 0)) }
        g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, 1, 0f, 0f, 0)); repeat(70) { g.advance(.016f) }
    }
    private fun game(g: MunchView) = MunchView::class.java.getDeclaredField("game").apply { isAccessible = true }.get(g) as Munch

    /** Le prime mosse sono guidate e senza orologio; poi la sfida del giorno e la partita che si riprende. */
    @Test fun fameModi() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val book = MunchBook(a)
        val g = MunchView(a) {}; shot(g, "m-guida0"); repeat(130) { g.advance(.016f) }; shot(g, "m-guida"); assertEquals(Munch.START, game(g).time, .001f)
        solve(g); solve(g); org.junit.Assert.assertFalse(book.learned); solve(g); org.junit.Assert.assertTrue(book.learned); val before = game(g).time; g.advance(1f); org.junit.Assert.assertTrue(game(g).time < before)
        g.pause(); shot(g, "m-pausa"); val still = game(g).score; g.onTouchEvent(android.view.MotionEvent.obtain(0, 0, 0, 400f, 300f, 0)); assertEquals(Stage.Phase.PLAY, g.phase); assertEquals(still, game(g).score)

        var left = 0; val d = MunchView(a, Munch.Mode.DAILY) { left++ }; shot(d, "m-x"); var special = false
        assertEquals("La sfida è la stessa per tutti", game(d).grid.map { it!!.n }, game(MunchView(a, Munch.Mode.DAILY) {}).grid.map { it!!.n })
        repeat(15) { if (!special && game(d).wish != Munch.Wish.NONE) { special = true; shot(d, "m-speciale") }; solve(d) }
        assertEquals(Stage.Phase.OVER, d.phase); org.junit.Assert.assertTrue(book.played(MunchBook.today()) && book.dayScore == game(d).score); shot(d, "m-sfida-fine")
        d.advance(1f); d.onTouchEvent(android.view.MotionEvent.obtain(0, 0, 0, 400f, 300f, 0)); assertEquals("Una sola al giorno", 1, left)

        val k = MunchView(a, Munch.Mode.CALM) {}; shot(k, "m-x"); repeat(12) { solve(k) }; repeat(400) { k.advance(1f) }; assertEquals(Stage.Phase.PLAY, k.phase); shot(k, "m-calma")
        val again = MunchView(a, Munch.Mode.CALM) {}; assertEquals(game(k).score, game(again).score); assertEquals(game(k).target, game(again).target); assertEquals(game(k).grid.map { it!!.n }, game(again).grid.map { it!!.n })
        shot(MunchHome(a) {}, "m-home2")
        // Serie di giorni: si allunga solo se consecutivi.
        val t = MunchBook.today(); book.daily(t + 1, 5); assertEquals(2, book.streak(t + 1)); assertEquals(2, book.streak(t + 2)); assertEquals(0, book.streak(t + 3)); book.daily(t + 4, 5); assertEquals(1, book.streak(t + 4))
        // Dal gioco si torna alla sua schermata, poi al menu, poi si esce.
        val act = Robolectric.buildActivity(GameActivity::class.java).setup().get(); val go = GameActivity::class.java.getDeclaredMethod("play", Game::class.java).apply { isAccessible = true }
        fun top() = (act.findViewById<android.view.ViewGroup>(android.R.id.content)).getChildAt(0)
        @Suppress("DEPRECATION") fun back() = act.onBackPressed()
        go.invoke(act, Game.MUNCH); org.junit.Assert.assertTrue(top() is MunchHome)
        fun find(v: View, s: String): View? = if (v is android.widget.TextView && v.text.toString() == s) v else (v as? android.view.ViewGroup)?.let { x -> (0 until x.childCount).firstNotNullOfOrNull { find(x.getChildAt(it), s) } }
        var c = find(top(), "Classica")!!; while (!c.hasOnClickListeners()) c = c.parent as View; c.performClick(); org.junit.Assert.assertTrue(top() is MunchView)
        back(); org.junit.Assert.assertTrue(top() is MunchHome); back(); org.junit.Assert.assertTrue(top() is GameMenu); back(); org.junit.Assert.assertTrue(act.isFinishing)
    }

    /** Informazioni e schermate principali nelle due lingue; ogni testo esiste in entrambe con gli stessi segnaposto. */
    @Test fun informazioni() { val a = Robolectric.buildActivity(AboutActivity::class.java).setup().get(); shot(a.findViewById(android.R.id.content), "i-info") }
    @Test @Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp-xhdpi") fun inglese() {
        org.junit.Assert.assertTrue(Brain.english); val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = panel(a); shot(v, "e-home")
        v.input.setText("remind me tomorrow at 9:30 to call Anna"); v.pip.settle(); shot(v, "e-promemoria"); go(v); assertEquals("Call Anna", Reminders.all(a).single().text)
        v.input.setText("what can you do"); go(v); shot(v, "e-aiuto")
        // Ogni esempio dell'elenco deve essere capito davvero.
        for (q in a.resources.getStringArray(R.array.help).map { it.substringBefore('|') }) org.junit.Assert.assertTrue(q, Brain.answer(q, java.time.LocalDateTime.now()) != null || Brain.command(q) != null || Contacts.isCall(q) || Game.known(q))
        shot(Robolectric.buildActivity(SettingsActivity::class.java).setup().get().findViewById(android.R.id.content), "e-setup"); shot(Robolectric.buildActivity(AboutActivity::class.java).setup().get().findViewById(android.R.id.content), "e-info")
        MunchBook(a).learned = true; val g = MunchView(a) {}; shot(g, "m-x"); solve(g); shot(g, "e-gioco"); shot(MunchHome(a) {}, "e-gioco-home"); shot(GameMenu(a) {}, "e-giochi")
    }
    /** Nessuna frase di Pip deve finire tagliata nel fumetto, in nessuna lingua. */
    @Test fun fumetti() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val says = PanelView::class.java.getDeclaredField("says").apply { isAccessible = true }; val bad = ArrayList<String>()
        for (l in listOf("it", "en", "es")) {
            val c = android.view.ContextThemeWrapper(a, 0).apply { applyOverrideConfiguration(android.content.res.Configuration(a.resources.configuration).apply { setLocale(java.util.Locale(l)) }) }
            val v = PanelView(c, host(a)).apply { setData(apps, Usage(emptyList(), emptyMap()), true); pip.settle() }; val say = says.get(v) as android.widget.TextView
            val feasts = listOf(R.string.day_eve, R.string.day_xmas, R.string.day_last, R.string.day_new, R.string.day_love, R.string.day_aug, R.string.day_witch, R.string.day_easter).map { c.getString(R.string.hello_feast, c.getString(it)) }
            val all = feasts + c.getString(R.string.hello_hungry, 12) + listOf(R.string.all_done, R.string.not_done, R.string.go_on, R.string.result, R.string.no_results, R.string.hello_asleep, R.string.hello_charging, R.string.hello_morning, R.string.hello_day, R.string.hello_evening, R.string.found_some,
                R.string.voice_how, R.string.mic_denied, R.string.lang_download, R.string.not_understood, R.string.lang_missing, R.string.voice_net, R.string.voice_mic, R.string.torch_none, R.string.camera_busy, R.string.torch_error, R.string.ask_note, R.string.ask_remind_too, R.string.help_intro).map { c.getString(it) }
            for (s in all) { say.text = s; v.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1782, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 822, 1782); val y = say.layout; if (y.lineCount > 3 || (0 until y.lineCount).any { y.getEllipsisCount(it) > 0 }) bad += "$s (${y.lineCount})" }
        }
        assertEquals(emptyList<String>(), bad)
    }
    @Test fun testiCompleti() {
        val app = RuntimeEnvironment.getApplication(); fun lang(l: String) = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(l)) })
        val it = lang("it"); val en = lang("en"); val es = lang("es"); val other = lang("fr"); val holes = Regex("%\\d\\$[ds]"); val same = ArrayList<String>()
        for (f in R.string::class.java.fields) { val id = f.getInt(null); if (it.resources.getResourcePackageName(id) != app.packageName) continue; val x = it.getString(id); val y = en.getString(id)
            assertEquals(f.name, holes.findAll(x).map { m -> m.value }.sorted().toList(), holes.findAll(y).map { m -> m.value }.sorted().toList()); assertEquals("es ${f.name}", holes.findAll(x).map { m -> m.value }.sorted().toList(), holes.findAll(es.getString(id)).map { m -> m.value }.sorted().toList()); if (es.getString(id) == y && y.contains(' ')) assertEquals("Non tradotto: ${f.name}", x, y); assertEquals("Lingua sconosciuta: inglese", y, other.getString(id)); if (x == y) same += "${f.name}=$x" }
        println("UGUALI $same")
        for (f in R.array::class.java.fields) { val id = f.getInt(null); if (it.resources.getResourcePackageName(id) == app.packageName) for (c in listOf(it, es)) assertEquals(f.name, en.resources.getStringArray(id).size, c.resources.getStringArray(id).size) }
        for (f in R.plurals::class.java.fields) { val id = f.getInt(null); if (it.resources.getResourcePackageName(id) == app.packageName) for (n in listOf(1, 2, 1_000_000)) org.junit.Assert.assertNotEquals(f.name, en.resources.getQuantityString(id, n, n), es.resources.getQuantityString(id, n, n)) }
        for (q in it.resources.getStringArray(R.array.help).map { q -> q.substringBefore('|') }) org.junit.Assert.assertTrue(q, Brain.answer(q, java.time.LocalDateTime.now()) != null || Brain.command(q) != null || Contacts.isCall(q) || Game.known(q))
        Brain.lang = "es"; try { for (q in es.resources.getStringArray(R.array.help).map { q -> q.substringBefore('|') }) org.junit.Assert.assertTrue(q, Brain.answer(q, java.time.LocalDateTime.now()) != null || Brain.command(q) != null || Contacts.isCall(q) || Game.known(q)) } finally { Brain.lang = "it" }
    }

    /** Il servizio vero: aggancio ai bordi, trascinamento e posizione ricordata. */
    @Test fun trascina() {
        val app = RuntimeEnvironment.getApplication(); org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        val c = Robolectric.buildService(PipService::class.java).create().startCommand(0, 1); val s = c.get()
        fun field(n: String) = PipService::class.java.getDeclaredField(n).apply { isAccessible = true }
        val h = field("handle").get(s) as HandleView
        var down = 0L; fun ev(t: Int, x: Float, y: Float): Boolean { val now = android.os.SystemClock.uptimeMillis(); if (t == 0) down = now; return h.onTouchEvent(android.view.MotionEvent.obtain(down, now, t, x, y, 0)) }
        fun carry(x: Float, y: Float) {
            ev(0, 810f, 800f); org.robolectric.shadows.ShadowLooper.idleMainLooper(450, java.util.concurrent.TimeUnit.MILLISECONDS); ev(2, x, y); ev(1, x, y)
        }
        assertEquals(1, h.side); carry(400f, 900f); assertEquals(0, h.side)
        val lp = field("spot").get(s) as android.view.WindowManager.LayoutParams
        assertEquals(400f, lp.x + lp.width / 2f, 3f); assertEquals(900f, lp.y + lp.height / 2f, 3f)
        carry(20f, 500f); assertEquals(-1, h.side); assertEquals(-1, app.getSharedPreferences("pip", 0).getInt("side", 9))
        carry(815f, 500f); assertEquals(1, h.side)
        org.junit.Assert.assertNull(field("panel").get(s)); ev(0, 810f, 800f); ev(1, 810f, 800f); org.junit.Assert.assertNotNull(field("panel").get(s))
        // Il secondo tocco, dato mentre il pannello compare, non lo richiude; dopo sì. E mentre sfuma si può già riaprire.
        fun wait(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)
        val one = field("panel").get(s) as PanelView; one.performClick(); assertEquals(false, one.closing); wait(600); one.performClick(); assertEquals(true, one.closing)
        org.junit.Assert.assertTrue((one.layoutParams as android.view.WindowManager.LayoutParams).flags and android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0)
        h.performClick(); val two = field("panel").get(s) as PanelView; org.junit.Assert.assertNotSame(one, two); wait(900); org.junit.Assert.assertSame(two, field("panel").get(s))
        fun shut() { (field("panel").get(s) as PanelView).close(); wait(600); org.junit.Assert.assertNull(field("panel").get(s)) }; shut()
        // Pollice impreciso: scivola un po', o resta giù mezzo secondo. Pip si apre e non si sposta.
        val d = app.resources.displayMetrics.density; val y = lp.y
        ev(0, 810f, 800f); ev(2, 810f, 800f + 15 * d); ev(1, 810f, 800f + 15 * d); org.junit.Assert.assertNotNull(field("panel").get(s)); shut()
        ev(0, 810f, 800f); wait(500); ev(2, 810f, 803f); ev(1, 810f, 803f); org.junit.Assert.assertNotNull(field("panel").get(s)); shut(); assertEquals(1, h.side); assertEquals(y, lp.y)
        ev(0, 810f, 800f); ev(2, 810f, 800f + 60 * d); ev(1, 810f, 800f + 60 * d); org.junit.Assert.assertNull("Uno scorrimento non è un tocco", field("panel").get(s))
        c.destroy()
    }

}

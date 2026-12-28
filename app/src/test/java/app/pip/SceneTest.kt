package app.pip

import android.graphics.Bitmap
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.media.ImageReader
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Gli sfondi, disegnati con lo stesso motore del telefono. */
class SceneTest : Screens() {
    private fun render(w: Int, h: Int, draw: (android.graphics.Canvas) -> Unit): Bitmap {
        val ir = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 1); val hw = HardwareRenderer(); val n = RenderNode("sfondo"); n.setPosition(0, 0, w, h); draw(n.beginRecording()); n.endRecording()
        hw.setSurface(ir.surface); hw.setContentRoot(n); hw.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val pl = ir.acquireNextImage().planes[0]; val b = Bitmap.createBitmap(pl.rowStride / 4, h, Bitmap.Config.ARGB_8888); b.copyPixelsFromBuffer(pl.buffer); hw.destroy(); ir.close(); return Bitmap.createBitmap(b, 0, 0, w, h)
    }
    private fun save(b: Bitmap, n: String) = File("build/screens").apply { mkdirs() }.let { d -> File(d, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun scene() {
        val c = org.robolectric.RuntimeEnvironment.getApplication()
        for (s in Scene.entries.filter { it.moves }) for ((k, h) in (if (s == Scene.HILLS) listOf(6.6f, 13f, 18.4f, 23f) else listOf(13f)).withIndex()) {
            val a = Backdrop(c, s); a.hour = { h }; val b = render(411, 914) { a.draw(it, 411f, 914f, 63f) }; save(b, "s-${s.name.lowercase()}$k")
            val seen = HashSet<Int>(); for (y in 0 until 914 step 40) for (x in 0 until 411 step 40) seen += b.getPixel(x, y); assertTrue("$s non si disegna: ${seen.size}", seen.size > 120)
        }
    }

    private fun look(v: android.view.View, name: String) { val w = 822; val h = 1782; v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h); save(render(w, h) { it.drawColor(-0x604b3c); v.draw(it) }, name) }
    private fun calm(ms: Long = 900) = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))

    @Test fun pannello() {
        val a = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        assertTrue(listOf("sfondi", "sfondo", "cambia sfondo", "Wallpaper", "gli sfondi", "backgrounds").all(Scene::asked)); assertTrue(!Scene.asked("sfondrini"))
        for (s in Scene.entries - Scene.PHOTO) { Scene.choose(a, Scene.PANEL, s); val v = panel(a); a.setContentView(v); v.enter(); calm(); v.pip.settle(); look(v, "s-pannello-${s.name.lowercase()}") }
        val v = panel(a); a.setContentView(v); v.enter(); calm(); v.input.setText("sfondi"); calm(); v.pip.settle(); look(v, "s-cerca"); go(v); org.junit.Assert.assertEquals(SceneActivity::class.java.name, started?.component?.className)
        // Riquadro con lo sfondo e telefono visibile dietro.
        fun scenes(g: android.view.ViewGroup) = (0 until g.childCount).count { g.getChildAt(it) is SceneView }
        Scene.choose(a, Scene.PANEL, Scene.AURORA); org.junit.Assert.assertEquals(1, scenes(panel(a))); Scene.setBehind(a, false); val w = panel(a); org.junit.Assert.assertEquals(0, scenes(w)); a.setContentView(w); w.enter(); calm(); w.pip.settle(); look(w, "s-trasparente"); Scene.setBehind(a, true)
        Scene.choose(a, Scene.PANEL, null); org.junit.Assert.assertNull(Scene.of(a, Scene.PANEL))
    }

    @Test fun galleria() {
        val c = org.robolectric.Robolectric.buildActivity(SceneActivity::class.java).setup(); val a = c.get(); val root = a.findViewById<android.view.ViewGroup>(android.R.id.content); val stage = root.getChildAt(0) as android.view.ViewGroup
        fun find(g: android.view.View, s: String): android.view.View? = if (g is android.widget.TextView && g.text.toString() == s || g.contentDescription == s) g else if (g is android.view.ViewGroup) (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), s) } else null
        fun has(s: String) = assertTrue("Manca: $s", find(root, s) != null)
        fun tap(s: String) = (find(root, s) ?: error("Manca: $s")).performClick()
        var t = 0L
        fun touch(k: Int, x: Float) { t += 16; stage.dispatchTouchEvent(android.view.MotionEvent.obtain(1, t, k, x, 500f, 0)) }
        calm(); look(root, "s-galleria"); has("Aurora")
        // Col dito: si vede arrivare la prossima, e lasciando resta.
        touch(0, 700f); for (i in 1..12) touch(2, 700f - i * 45); look(root, "s-scorre"); touch(1, 160f); calm(); has("Galassia"); org.junit.Assert.assertEquals("Resta una scena sola", 1, (0 until stage.childCount).count { stage.getChildAt(it) is SceneView })
        // Un accenno torna indietro; un tocco fa un'onda.
        touch(0, 400f); touch(2, 370f); touch(2, 350f); for (i in 1..9) touch(2, 350f); touch(1, 350f); calm(); has("Galassia"); touch(0, 300f); touch(1, 300f)
        // "Tutto Pip" vale anche per il pannello; il pannello può poi essere diverso.
        fun at(app: Scene?, panel: Scene?) { org.junit.Assert.assertEquals(app, Scene.of(a, Scene.APP)); org.junit.Assert.assertEquals(panel, Scene.of(a, Scene.PANEL)) }
        val none = { org.junit.Assert.assertTrue(find(root, "Tutto Pip: Rimuovi") == null && find(root, "Solo il pannello: Rimuovi") == null && find(root, "Dietro al pannello: Sfondo") == null) }; none()
        tap("Tutto Pip: Usa"); at(Scene.GALAXY, Scene.GALAXY); has("In uso"); look(root, "s-inuso"); tap("Neon"); calm(); has("Un tramonto anni Ottanta")
        tap("Solo il pannello: Usa"); at(Scene.GALAXY, Scene.NEON); tap("Dietro al pannello: Trasparente"); assertTrue(!Scene.behind(a)); look(root, "s-altro"); tap("Dietro al pannello: Sfondo"); assertTrue(Scene.behind(a)); tap("Tutto Pip: Rimuovi"); at(null, Scene.NEON); tap("Solo il pannello: Rimuovi"); at(null, null); none()
        tap("Tutto Pip: Usa"); tap("Tutto Pip: Rimuovi"); at(null, null); none(); tap("Tutto Pip: Usa"); tap("Solo il pannello: Rimuovi"); at(Scene.NEON, null); has("Tutto Pip: Usa"); tap("Tutto Pip: Rimuovi"); at(null, null); tap("Galassia"); calm(); has("Una spirale che ruota lentamente")
        // Chi arriva dalla 0.21 con lo sfondo solo sulle schermate lo ritrova nel pannello, una volta sola.
        val pr = a.getSharedPreferences("pip", 0); pr.edit().remove("sceneAll").putString(Scene.APP, "SEA").apply(); Scene.spread(a); at(Scene.SEA, Scene.SEA); Scene.choose(a, Scene.PANEL, null); Scene.spread(a); at(Scene.SEA, null); Scene.choose(a, Scene.APP, null); at(null, null)
        tap("Sfondo precedente"); calm(); has(a.getString(R.string.scene_aurora_how)); tap("Sfondo precedente"); calm(); has("Resta solo su questo telefono"); has("Scegli una foto"); assertTrue(find(root, "Tutto Pip: Usa") == null); look(root, "s-foto")
        // Un file che non si apre si dice, senza perdere quello che c'era.
        SceneActivity::class.java.getDeclaredMethod("take", android.net.Uri::class.java).apply { isAccessible = true }.invoke(a, android.net.Uri.fromFile(File(a.cacheDir, "manca.jpg"))); Thread.sleep(400); calm()
        org.junit.Assert.assertEquals("Impossibile aprire questa foto.", org.robolectric.shadows.ShadowToast.getTextOfLatestToast()); has("Scegli una foto")
        // Una foto larga riempie lo schermo senza deformarsi.
        val b = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888); android.graphics.Canvas(b).apply { drawColor(-0xff6634); drawCircle(800f, 300f, 160f, android.graphics.Paint().apply { color = -0x3400 }) }; Scene.file(a).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; c.pause().resume(); calm()
        has("Cambia foto"); has("Tutto Pip: Usa"); look(root, "s-foto2"); c.pause().stop().destroy()
    }

    /** Le altre schermate di Pip con lo sfondo: si leggono, e dalle impostazioni si toglie. */
    @Test fun schermate() {
        val app = org.robolectric.RuntimeEnvironment.getApplication(); Scene.choose(app, Scene.APP, Scene.SEA); fun root(a: android.app.Activity) = a.findViewById<android.view.ViewGroup>(android.R.id.content)
        fun open(k: Class<out android.app.Activity>, n: String): android.app.Activity { val a = org.robolectric.Robolectric.buildActivity(k).setup().get(); calm(); look(root(a), n); return a }
        val a = open(SettingsActivity::class.java, "s-imp"); val sc = (root(a).getChildAt(0) as android.view.ViewGroup).getChildAt(1) as android.widget.ScrollView; sc.scrollTo(0, 900); look(root(a), "s-imp2")
        Scene.choose(app, Scene.APP, Scene.PETALS); open(GameActivity::class.java, "s-giochi"); open(AboutActivity::class.java, "s-info"); open(HabitsActivity::class.java, "s-abit"); open(QuickActivity::class.java, "s-num")
        Scene.choose(app, Scene.APP, null); val b = org.robolectric.Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); assertTrue(root(b).getChildAt(0) is android.widget.ScrollView)
    }

    /** L'icona si disegna una volta; poi arriva dal disco finché l'app non si aggiorna o si toglie. */
    @Test fun icone() {
        val d = File(org.robolectric.RuntimeEnvironment.getApplication().cacheDir, "prova"); d.deleteRecursively(); val s = IconStore(d); var made = 0
        val make = { made++; Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(-0xff6634) } }
        s.get("a/M", "1", make); val b = s.get("a/M", "1", make); org.junit.Assert.assertEquals(1, made); org.junit.Assert.assertEquals(96, b.width); org.junit.Assert.assertEquals(-0xff6634, b.getPixel(40, 40))
        s.get("a/M", "2", make); org.junit.Assert.assertEquals(2, made); org.junit.Assert.assertEquals("La versione vecchia non resta", 1, d.listFiles()!!.size); s.get("b/M", "1", make); s.keep(setOf("b/M")); org.junit.Assert.assertEquals(1, d.listFiles()!!.size); s.get("b/M", "1", make); org.junit.Assert.assertEquals(3, made)
        d.listFiles()!!.forEach { it.writeText("rotta") }; org.junit.Assert.assertEquals("Un file rovinato si rifà", 96, s.get("b/M", "1", make).width)
    }
}

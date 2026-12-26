package app.pip

import android.os.Looper
import android.view.MotionEvent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** Il movimento: molle che si interrompono, tocco che risponde, scheda che segue il contenuto. */
class MotionTest : Screens() {
    /** Un fotogramma ogni 16 millisecondi, come sullo schermo. */
    private fun idle(ms: Long) = repeat((ms / 16).toInt().coerceAtLeast(1)) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
    @org.junit.Before fun frames() { org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)) }

    @Test fun molla() {
        var x = 0f; val g = Glide(.3f, 1f) { x = it }; g.to(1f); idle(112); val mid = x; assertTrue("In viaggio: $mid", mid > .05f && mid < 1f && g.running)
        // Cambia idea a metà: riparte da dove è, senza salti.
        g.to(0f); assertEquals(mid, x); idle(16); assertTrue("$x da $mid", kotlin.math.abs(x - mid) < .25f); idle(1500); assertEquals(0f, x); assertTrue(!g.running)
        // La velocità del dito la porta oltre, poi torna.
        val h = Glide(.34f, .76f) { x = maxOf(x, it) }; x = 0f; h.to(1f, 14f); idle(1500); assertTrue("Oltre: $x", x > 1.01f && x < 1.6f); assertEquals(1f, h.value)
        assertTrue(Motion.rubber(500f, 1000f) < 160f && Motion.rubber(100f, 1000f) > 30f)
    }

    @Test fun tocco() {
        val a = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get(); var hits = 0
        val v = View(a).apply { background = tappable(0x22000000, 20f, round(-1, 20f)); setOnClickListener { hits++ } }; a.setContentView(v, android.view.ViewGroup.LayoutParams(300, 120)); idle(100)
        v.dispatchTouchEvent(MotionEvent.obtain(0, 0, 0, 50f, 50f, 0)); idle(160); val s = v.scaleX; assertTrue("Si abbassa: $s", s < .99f && s > .9f)
        v.dispatchTouchEvent(MotionEvent.obtain(0, 200, 1, 50f, 50f, 0)); idle(900); assertEquals(1f, v.scaleX, .001f); assertEquals(1, hits)
    }

    @Test fun altezza() {
        val a = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get(); val v = panel(a); a.setContentView(v); v.enter(); idle(900)
        fun <T> get(n: String): T { val f = PanelView::class.java.getDeclaredField(n); f.isAccessible = true; @Suppress("UNCHECKED_CAST") return f.get(v) as T }
        val card = get<View>("card"); val slab = get<Slab>("slab"); val head = get<View>("head"); val tall = card.height; assertEquals(0f, slab.cut)
        v.input.setText("spot"); idle(17); val d = card.height - tall; assertTrue("Più bassa: $d", d < -50); assertTrue("Il bordo non salta: ${slab.cut} di $d", slab.cut < d * .6f); assertEquals(slab.cut, head.translationY)
        idle(1200); assertEquals(0f, slab.cut); assertEquals(0f, head.translationY)
        // Tornando indietro cresce; a metà ricomincio a scrivere e non resta niente fuori posto.
        v.input.setText(""); idle(60); assertTrue(slab.cut > 0); v.input.setText("gm"); idle(1200); assertEquals(0f, slab.cut); assertEquals(null, get<View>("deck").clipBounds)
    }
}

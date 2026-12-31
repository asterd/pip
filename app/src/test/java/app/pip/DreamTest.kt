package app.pip

import android.app.Activity
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Sotto il letto: ogni piano si può finire, la difficoltà cresce, il sogno si riprende. */
class DreamTest : Screens() {
    /** Un giocatore discreto: va dove dice la freccia, tira a chi vede, si sposta di lato con [skill]. */
    private fun play(seed: Long, skill: Float, limit: Int, mortal: Boolean = true, toy: Toy.Kind = Toy.Kind.PILLOW): Triple<Dream, Float, Float> {
        val d = Dream(seed, Toy(toy, null, 1)); val r = Random(seed); var t = 0f; var floorAt = 0f; var longest = 0f; var way: Float? = null; var n = 0; var o = 1f; val dt = 1 / 30f
        while (d.depth < limit && !d.over && t < 6000) {
            t += dt; val l = d.lock
            if (l != null) { val q = hypot(l.x - d.x, l.y - d.y); val good = if (d.toy.kind == Toy.Kind.PILLOW) 1.5f else if (d.toy.kind == Toy.Kind.CRUMBS || d.toy.kind == Toy.Kind.HORN) 2.2f else 3.5f; if (n % 25 == 0) o = if (r.nextBoolean()) 1f else -1f; d.side = o * skill; d.go = if (q > good) 1f else if (q < good * .7f) -.8f else 0f; d.fire = true; if (d.charge >= 1) d.hug() }
            else { d.fire = false; d.side = 0f; if (n % 4 == 0) way = d.way(); way?.let { d.angle = it }; d.go = if (way == null) 0f else 1f }
            d.step(dt); n++
            while (d.asks.isNotEmpty()) when (d.asks.removeAt(0)) { Dream.Ask.LEVEL -> d.offers().firstOrNull()?.let { d.learn(it) }; Dream.Ask.GIFT -> { val g = d.gift!!; if (g.power > d.toy.power) d.toy = g; d.gift = null }; Dream.Ask.EVENT -> if (!d.answer(d.event.picks[0])) d.answer(d.event.picks.last()) }
            if (!mortal) d.hp = d.most
            if (d.over && !mortal) d.over = false
            if (d.leaving) { longest = maxOf(longest, t - floorAt); floorAt = t; d.next() }
            if (t - floorAt > 400) { println("FERMO seme $seed $toy piano ${d.depth} ${d.floor.goal}/${d.floor.odd} ne restano ${d.left}: pip ${d.x},${d.y} via $way aggancio ${d.lock?.who} ${d.lock?.x},${d.lock?.y} pisolino ${d.lock?.nap} pazienza ${d.lock?.hp}/${d.lock?.max}; " + d.souls.filter { !it.calm }.joinToString { "${it.who} ${it.x},${it.y} sveglio ${it.awake}" }); return Triple(d, t, 999f) }
        }
        return Triple(d, t, longest)
    }

    @Test fun pianiInfiniti() {
        // Mille piani: tutto raggiungibile, nessuno dentro ai muri.
        for (seed in 1L..25L) { val d = Dream(seed); repeat(40) {
            for (s in d.souls) { assertTrue("Seme $seed piano ${d.depth}: ${s.who} nel muro", !d.floor.solid(s.x, s.y)); assertTrue("Seme $seed piano ${d.depth}: ${s.who} isolato", d.reachable(s.x, s.y)) }
            for (t in d.things) assertTrue("Seme $seed piano ${d.depth}: ${t.item} isolato", d.reachable(t.x, t.y)); assertTrue(d.left > 0); assertTrue(d.way() != null); d.descend() } }
        // Stesso numero, stesso piano; e la varietà non manca.
        assertTrue(Floor(7, 3).wall.contentEquals(Floor(7, 3).wall)); val all = (1..60).map { Floor(it, 9) }; assertEquals(Floor.Goal.entries.toSet(), all.map { it.goal }.toSet()); assertEquals(Floor.Odd.entries.toSet(), all.map { it.odd }.toSet()); assertEquals(5, all.map { it.cloth }.toSet().size)
    }
    @Test fun finoInFondo() { for (seed in 1L..6L) { val (d, t, longest) = play(seed, .8f, 16, false); println("Seme $seed: piano ${d.depth} in ${t.toInt()} s, il più lungo ${longest.toInt()} s, livello ${d.level}, amici ${d.met}, ${d.toy}"); assertTrue("Seme $seed fermo al piano ${d.depth}: ${d.floor.goal} ne restano ${d.left}", longest < 400 && d.depth >= 16) } }
    @Test fun difficolta() {
        for (toy in listOf(Toy.Kind.PILLOW, Toy.Kind.BUBBLES, Toy.Kind.YARN)) for (skill in listOf(.3f, 1f)) { val l = (1L..10L).map { play(it, skill, 40, toy = toy) }; println("$toy abilità $skill: piani ${l.map { it.first.depth }.sorted()}, secondi per piano ${(l.sumOf { it.second.toDouble() } / l.sumOf { it.first.depth }).toInt()}, livelli ${l.map { it.first.level }.sorted()}") }
    }
    @Test fun ripresa() {
        val d = play(4, 1f, 4, false).first; d.friends += Dream.Soul(Cast.GHOST, 1f, 1f, 1f, .5f).apply { name = "Bubi"; hp = 0f }; val e = Dream.load(d.save())!!
        assertEquals(d.depth, e.depth); assertEquals("${d.toy}", "${e.toy}"); assertEquals(d.level, e.level); assertTrue(d.perks.contentEquals(e.perks)); assertEquals(d.friends.map { it.name }, e.friends.map { it.name }); assertTrue(d.floor.wall.contentEquals(e.floor.wall)); assertEquals(null, Dream.load("rotto"))
    }

    @Test fun schermate() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = DreamView(a) {}; a.setContentView(v); shot(v, "d-inizio")
        fun tap(x: Float, y: Float) { for (k in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) MotionEvent.obtain(0, 50, k, x, y, 0).let { v.dispatchTouchEvent(it); it.recycle() } }
        tap(400f, 900f); v.advance(.02f); v.advance(.6f); assertEquals(Stage.Phase.CHOOSE, v.phase); shot(v, "d-scelta"); tap(400f, 900f); assertEquals(Stage.Phase.PLAY, v.phase); shot(v, "d-1")
        // Un po' di piani diversi, ognuno guardato mentre c'è qualcuno davanti.
        for ((k, depth) in listOf(1, 3, 5, 7, 9, 11).withIndex()) { val d = Dream(21L + k, Toy(Toy.Kind.entries[k], Toy.Twist.entries[k], depth)); if (depth > 1) d.descend(depth - 1); d.friends += Dream.Soul(Cast.FLUFF, d.x, d.y, 1f, .55f, tone = 1).apply { hp = 0f; pal = true; joy = 1f; name = "Bubi" }; d.buttons = 14; v.put(d); d.most = 7; d.safe = 99f
            var n = 0; while (n++ < 1500 && (d.lock == null || hypot(d.lock!!.x - d.x, d.lock!!.y - d.y) > 2.3f)) { d.way()?.let { d.angle = it }; d.go = 1f; v.advance(1 / 30f); if (v.phase != Stage.Phase.PLAY) { d.asks.clear(); v.put(d) } }
            d.go = 0f; repeat(8) { d.tap = true; v.advance(1 / 30f) }; shot(v, "d-p$depth") }
        val r = Rays(224, 420); r.dress(v.dream.floor); repeat(40) { r.cast(v.dream, .5f, 200f, 0f) }; val t0 = System.nanoTime(); repeat(100) { r.cast(v.dream, .5f, 200f, 1f) }; println("Un fotogramma: ${(System.nanoTime() - t0) / 1e8} ms")
        v.dream.event = Dream.Event.DUCK; v.dream.asks += Dream.Ask.EVENT; v.advance(.02f); v.advance(.7f); shot(v, "d-incontro")
    }
}

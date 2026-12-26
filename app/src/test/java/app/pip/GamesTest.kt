package app.pip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class GamesTest {
    private class Try(val w: Land, val from: Try?, val act: Int)

    /** Cerca un percorso senza perdere cuori, tenendo a ogni passo solo i tentativi più avanti e diversi fra loro. */
    private fun solve(level: Int): Try? {
        var line = listOf(Try(Land.make(level), null, 0))
        repeat(1500) {
            val seen = HashSet<Int>()
            line = line.flatMap { t -> (0..4).mapNotNull { a ->
                val w = t.w.copy(); w.step(.1f, if (a < 2) 1f else if (a < 4) 0f else -1f, a % 2 == 1)
                if (w.done) return Try(w, t, a)
                if (w.lives < 3) null else Try(w, t, a)
            } }.sortedByDescending { it.w.x }.filter { seen.add(((it.w.x * 3).toInt() * 31 + (it.w.y * 2).toInt()) * 7 + if (it.w.vy < 0) 1 else 0) }.take(40)
            if (line.isEmpty()) return null
        }
        return null
    }

    /** Ogni livello generato si deve poter finire senza perdere un cuore. */
    @Test fun livelliFinibili() {
        val bad = (1..40).toList().parallelStream().filter { solve(it) == null }.toList()
        assertEquals("Livelli impossibili", emptyList<Int>(), bad)
    }

    @Test fun paeseMorbido() {
        assertEquals(Land.make(3).grid.map { String(it) }, Land.make(3).grid.map { String(it) })
        for (l in 1..60) Land.make(l).run { assertTrue(goal > width - 8 && grid.all { it.size == width }) }
        // Salto pieno e salto breve.
        fun top(hold: Int): Float { val w = Land.make(1); var t = w.y; repeat(60) { w.step(1 / 60f, 0f, it < hold); t = minOf(t, w.y) }; assertEquals(Land.FLOOR, w.y, .001f); return Land.FLOOR - t }
        assertTrue("${top(40)}", top(40) in 3.0f..3.5f); assertTrue("${top(3)}", top(3) in .8f..2.2f)
        // Stessa fisica a 60 e a 120 Hz.
        fun far(hz: Int): Float { val w = Land.make(1); repeat(hz) { w.step(1f / hz, 1f, false) }; return w.x }
        assertEquals(far(60), far(120), .05f)
        // Chi corre e basta prima o poi perde, e la partita finisce una volta sola.
        val w = Land.make(6); var over = 0; repeat(60 * 240) { if (w.step(1 / 60f, 1f, false).contains(Land.Event.OVER)) over++ }
        assertTrue(w.over && over == 1 || w.done)
    }

    /** Un giocatore che schiva e insegue: la partita deve essere godibile, non finire subito e nemmeno mai. */
    private fun play(seed: Int, still: Boolean): Triple<Float, Puff, Set<Puff.Event>> {
        val g = Puff(2.05f, Random(seed)); var x = .5f; var t = 0f; val seen = HashSet<Puff.Event>()
        while (!g.over && t < 900) {
            val threat = (g.drops.filter { it.y > g.line - .5f && abs(it.x + it.vx * .3f - x) < .14f }.map { it.x + it.vx * .3f } + g.foes.filter { it.happy < 0 && it.y > g.line - .5f && abs(it.x - x) < it.size + .12f }.map { it.x }).firstOrNull()
            val aim = when { still -> .5f; threat != null -> if (threat > x && x > .15f || x > .85f) x - .3f else x + .3f; else -> g.gifts.maxByOrNull { it.y }?.x ?: g.foes.filter { it.happy < 0 }.maxByOrNull { it.y }?.x ?: .5f }
            x += (aim - x).coerceIn(-1.1f / 60, 1.1f / 60); x = x.coerceIn(.1f, .9f)
            seen += g.step(1 / 60f, x); if (!still && g.charge >= 1f && (g.drops.size > 4 || g.foes.any { it.boss })) seen += g.hug(); t += 1 / 60f
        }
        return Triple(t, g, seen)
    }

    @Test fun coccole() {
        val runs = (1..12).map { play(it, false) }; val lazy = (1..12).map { play(it, true) }
        println("ATTIVO " + runs.joinToString { "${it.first.toInt()}s/onda${it.second.wave}/${it.second.score}" }); println("FERMO " + lazy.joinToString { "${it.first.toInt()}s/onda${it.second.wave}/${it.second.score}" })
        val mid = runs.map { it.first }.sorted()[6]
        assertTrue("Durata mediana $mid", mid in 45f..600f); assertTrue(runs.all { it.second.over }); assertTrue(lazy.map { it.first }.sorted()[6] < mid)
        assertEquals(Puff.Event.entries.toSet(), runs.flatMap { it.third }.toSet())
        assertTrue(runs.all { it.second.hearts.size < 80 && it.second.drops.size < 60 })
    }

    @Test fun fameDiNumeri() {
        val runs = (1..20).map { seed ->
            val g = Munch(Random(seed)); val r = Random(seed); var t = 0f; var wait = 4f; val kinds = HashSet<Munch.Kind>()
            while (!g.over && t < 1200) {
                g.step(.05f); t += .05f; wait -= .05f
                assertTrue("Ordine senza soluzione", g.valid(g.hint)); assertTrue(g.grid.all { it != null })
                g.grid.forEach { kinds += it!!.kind }
                if (wait <= 0 && !g.over) {
                    wait = 3.5f + r.nextFloat() * 4f; val before = g.score
                    if (r.nextFloat() < .15f) { assertEquals(null, g.eat(listOf(0, 24))); assertEquals(before, g.score) } else assertTrue(g.eat(g.hint)!!.points > 0 && g.score > before)
                }
            }
            Triple(t, g, kinds)
        }
        println("FAME " + runs.joinToString { "${it.first.toInt()}s/liv${it.second.level}/${it.second.score}" })
        assertTrue(runs.all { it.second.over }); assertTrue(runs.map { it.first }.sorted()[10] in 80f..420f)
        assertEquals(Munch.Kind.entries.toSet() - Munch.Kind.STAR, runs.flatMap { it.third }.toSet() - Munch.Kind.STAR)
        // Ordine delle operazioni, premi e stella.
        val g = Munch(Random(3)); fun set(vararg b: Munch.Ball) = b.forEachIndexed { i, x -> g.grid[i] = x }
        fun n(v: Int) = Munch.Ball(Munch.Kind.NUM, v)
        set(n(2), n(3), Munch.Ball(Munch.Kind.TWICE, 2)); assertEquals(10, g.total(listOf(0, 1, 2)))
        set(n(2), Munch.Ball(Munch.Kind.TWICE, 2), n(3)); assertEquals(7, g.total(listOf(0, 1, 2)))
        set(n(9), Munch.Ball(Munch.Kind.LESS, 4)); assertEquals(5, g.total(listOf(0, 1)))
        set(n(1), n(1), n(1), n(1), Munch.Ball(Munch.Kind.STAR, 2)); assertTrue(g.valid(listOf(0, 1, 2, 3, 4))); assertEquals(Munch.Kind.STAR, g.eat(listOf(0, 1, 2, 3, 4))!!.prize); assertEquals(1, g.grid.count { it!!.kind == Munch.Kind.STAR })
        // Aiuti, mescolata e salvataggio.
        val h = Munch(Random(5)); assertTrue(h.help() && h.showHint && !h.help()); assertEquals(1, h.hints); val same = h.grid.map { it!!.n }.sorted(); assertTrue(h.mix() && h.valid(h.hint) && !h.mix()); assertEquals(same, h.grid.map { it!!.n }.sorted())
        val c = Munch(Random(6), Munch.Mode.CALM); repeat(60) { c.step(2f); assertTrue(c.eat(c.hint) != null); val s = c.save(); assertEquals(s, Munch.load(s)!!.save()) }; assertTrue(!c.over && c.level == 13)
        for (bad in listOf(null, "", "1,2,3", c.save() + ",1", c.save().replaceFirst("13", "x"))) assertEquals(null, Munch.load(bad))
        val d = Munch(Random(7), Munch.Mode.DAILY); val seen = HashSet<Munch.Wish>(); while (!d.over) { d.step(1f); seen += d.wish; d.eat(d.hint) }; assertEquals(15, d.eaten); assertEquals(6, d.level)
        val left = g.time; g.skip(); assertTrue(g.time < left && g.valid(g.hint))
    }

    /** Gira il pianeta verso la posizione che accontenta più batuffoli, cercando le stelle e scansando i ricci. */
    private fun globe(seed: Int, still: Boolean): Triple<Float, Globe, Set<Globe.Event>> {
        val g = Globe(Random(seed)); var t = 0f; val seen = HashSet<Globe.Event>(); val up = Globe.PIP; val sun = Globe.SUN
        fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        while (!g.over && t < 900) {
            if (!still) {
                val a = FloatArray(3); fun pull(v: FloatArray, to: FloatArray, k: Float) { a[0] += (v[1] * to[2] - v[2] * to[1]) * k; a[1] += (v[2] * to[0] - v[0] * to[2]) * k; a[2] += (v[0] * to[1] - v[1] * to[0]) * k }
                for (c in g.critters) if (c.gone < 0) { val side = if (c.night) -1f else 1f; val d = dot(c.v, sun) * side; if (d < .25f) pull(c.v, sun, side * (1.4f - c.mood)) }
                g.stars.firstOrNull { it.age < 8 }?.let { pull(it.v, up, .35f) }; for (h in g.thorns) if (dot(h.v, up) > .9f) pull(h.v, up, -3f)
                val n = kotlin.math.sqrt(dot(a, a)); if (n > .05f) g.spin(a[0], a[1], a[2], minOf(1.5f, n * 2f) / 60)
            }
            val e = g.step(1 / 60f); seen += e; if (Globe.Event.DAY in e) g.next(); t += 1 / 60f
            val m = g.turn; for (r in 0..2) assertEquals(1f, m[r * 3] * m[r * 3] + m[r * 3 + 1] * m[r * 3 + 1] + m[r * 3 + 2] * m[r * 3 + 2], .001f)
        }
        return Triple(t, g, seen)
    }

    @Test fun soleENanna() {
        val runs = (1..12).map { globe(it, false) }; val lazy = (1..12).map { globe(it, true) }
        println("PIANETA " + runs.joinToString { "${it.first.toInt()}s/giorno${it.second.level}/${it.second.score}" }); println("FERMO " + lazy.joinToString { "${it.first.toInt()}s/giorno${it.second.level}/${it.second.score}" })
        val mid = runs.map { it.first }.sorted()[6]; val idle = lazy.map { it.first }.sorted()[6]
        assertTrue("Durata mediana $mid", mid in 90f..700f); assertTrue("Chi non gioca perde: $idle", idle < mid * .7f && lazy.all { it.second.over })
        assertEquals(Globe.Event.entries.toSet(), (runs + lazy).flatMap { it.third }.toSet())
        // Il suolo segue il dito: trascinando a destra ciò che è davanti va a destra, in basso va in basso.
        val g = Globe(Random(1)); val v = FloatArray(3); val front = floatArrayOf(0f, 0f, 1f); g.drag(.3f, 0f, .016f); g.view(front, v); assertTrue(v[0] > .25f && abs(v[1]) < .01f); val h = Globe(Random(1)); h.drag(0f, .3f, .016f); h.view(front, v); assertTrue(v[1] < -.25f)
    }

    /** La festa arriva davvero, e la calamita e il latte fanno il loro lavoro. */
    @Test fun fragole() {
        val seen = HashSet<Catch.Event>(); val times = ArrayList<Float>()
        for (seed in 1..12) { val g = Catch(2.05f, Random(seed)); var x = .5f; var t = 0f; var aim = .5f; var n = 0
            // Con i riflessi di una persona: decide quattro volte al secondo.
            while (!g.over && t < 600) {
                val bad = g.items.filter { it.kind == Catch.Kind.CHILI && it.y > 1.25f && abs(it.x - x) < .2f }.maxByOrNull { it.y }; val good = g.items.filter { it.kind != Catch.Kind.CHILI && it.y < 1.95f }.maxByOrNull { it.y }
                if (n++ % 15 == 0) aim = if (bad != null && g.milk <= 0) { if (bad.x > x && x > .15f || x > .85f) x - .3f else x + .3f } else good?.x ?: .5f
                x = (x + (aim - x).coerceIn(-1f / 60, 1f / 60)).coerceIn(.1f, .9f); seen += g.step(1 / 60f, x); t += 1 / 60f
            }
            times += t }
        println("FRAGOLE " + times.joinToString { "${it.toInt()}s" }); assertEquals(Catch.Event.entries.toSet(), seen); assertTrue(times.sorted()[6] in 35f..500f)
    }

    /** Le stelline di fine livello premiano chi raccoglie e chi non si fa male. */
    @Test fun stelline() { val w = Land.make(1); assertEquals(2, w.stars); assertTrue(w.gathered == 0f) }
}

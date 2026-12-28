package app.pip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class GamesTest {
    private class Try(val w: Land, val from: Try?, val act: Int)

    /** Cerca un percorso senza perdere cuori, tenendo a ogni passo solo i tentativi più avanti e diversi fra loro. Con [medal] conta prima la medaglia. */
    private fun solve(first: Land, medal: Boolean = false, wide: Int = 48): Try? {
        var line = listOf(Try(first, null, 0)); val goal = if (medal) first.grid.indices.firstNotNullOf { y -> first.grid[y].indexOf('S').takeIf { it >= 0 }?.let { it + .5f to y + .5f } } else null
        repeat(if (medal) 160 else 1500) {
            val seen = HashSet<Int>()
            line = line.flatMap { t -> (0..4).mapNotNull { a ->
                val w = t.w.copy(); w.step(.1f, if (a < 2) 1f else if (a < 4) 0f else -1f, a % 2 == 1)
                if (w.done && (!medal || w.medals != 0)) return Try(w, t, a)
                if (w.hits > 0 || w.done) null else Try(w, t, a)
            } }.sortedByDescending { q -> if (goal == null || q.w.medals != 0) 100 + q.w.x else -abs(q.w.x - goal.first) - abs(q.w.y - goal.second) }.filter { seen.add((((it.w.x * 3).toInt() * 31 + (it.w.y * 2).toInt()) * 7 + if (it.w.vy < 0) 1 else 0) * 2 + if (it.w.flip) 1 else 0) }.take(wide)
            if (line.isEmpty()) return null
        }
        return null
    }

    /** Ogni livello si deve poter finire senza perdere un cuore, e ogni pezzo con una medaglia deve permettere di prenderla e uscirne. */
    @Test fun livelliFinibili() {
        val parts = Land.pieces.withIndex().toList(); val stuck = parts.parallelStream().filter { solve(Land.trial(it.value), wide = 120) == null }.map { it.value.joinToString("/") }.toList(); assertEquals("Pezzi impossibili", emptyList<String>(), stuck)
        val shy = parts.parallelStream().filter { q -> q.value.any { 'S' in it } && solve(Land.trial(q.value), true, 500) == null }.map { it.value.joinToString("/") }.toList(); assertEquals("Medaglie irraggiungibili", emptyList<String>(), shy)
        val bad = (1..44).toList().parallelStream().filter { solve(Land.make(it)) == null }.toList(); assertEquals("Livelli impossibili", emptyList<Int>(), bad)
        for (l in 1..44) assertEquals("Medaglie del livello $l", 3, Land.make(l).hidden)
    }

    /** La capriola funziona una volta per salto, il biscotto cade e torna, la corrente solleva. */
    @Test fun meccaniche() {
        val w = Land.make(1); w.step(.02f, 0f, true); var top = w.y; repeat(18) { w.step(1 / 60f, 0f, true) }; w.step(1 / 60f, 0f, false); assertTrue(w.flip); w.step(1 / 60f, 0f, true); assertTrue(!w.flip && w.flipAge < .1f); repeat(30) { w.step(1 / 60f, 0f, true); top = minOf(top, w.y) }; assertTrue("$top", Land.FLOOR - top > 4.2f)
        w.step(1 / 60f, 0f, false); val before = w.vy; w.step(1 / 60f, 0f, true); assertTrue("Una sola capriola", w.vy >= before); repeat(80) { w.step(1 / 60f, 0f, false) }; assertTrue(w.flip && w.ground)
        val c = Land.trial(listOf("cccccccc", "........", "........", "........")); assertTrue(c.crumbs.isEmpty())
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

    /** Un giocatore che schiva e insegue, e sceglie a caso i potenziamenti. */
    private fun play(seed: Int, still: Boolean, rank: Int): Triple<Float, Puff, Set<Puff.Event>> {
        val hand = Random(seed); val g = Puff(2.05f, Random(seed), Puff.Perk.entries.take(rank + 5)); var x = .5f; var t = 0f; var aim = .5f; var n = 0; val seen = HashSet<Puff.Event>()
        while (!g.over && t < 900) {
            if (g.choosing) { assertTrue(g.offers.size in 1..3 && g.offers.toSet().size == g.offers.size); g.pick(g.offers.random(hand)); continue }
            fun danger(at: Float) = g.drops.count { d -> val k = (g.line - d.y) / d.vy.coerceAtLeast(.05f); k in -.1f..(.7f) && abs(d.x + d.vx * k - at) < .1f } + g.foes.count { it.happy < 0 && it.y > g.line - .55f && abs(it.x - at) < it.size + .1f } * 2
            val want = g.gifts.maxByOrNull { it.y }?.x ?: g.foes.filter { it.happy < 0 && !it.shut }.maxByOrNull { it.y }?.x ?: .5f
            // Decide cinque volte al secondo e ogni tanto sbaglia, come una persona.
            if (n++ % 12 == 0) aim = if (still) .5f else if (hand.nextFloat() < .12f) want else (1..9).map { it / 10f }.minByOrNull { danger(it) * 10 + abs(it - want) + abs(it - x) * .5f }!!
            x = (x + (aim - x).coerceIn(-1.1f / 60, 1.1f / 60)).coerceIn(.1f, .9f)
            seen += g.step(1 / 60f, x); if (!still && g.charge >= 1f && (g.drops.size > 4 || g.foes.any { it.boss })) seen += g.hug(); t += 1 / 60f
            assertTrue(g.hearts.size < 260 && g.drops.size < 90)
        }
        return Triple(t, g, seen)
    }

    @Test fun coccole() {
        val runs = (1..16).toList().parallelStream().map { play(it, false, 1) }.toList(); val lazy = (1..16).toList().parallelStream().map { play(it, true, 1) }.toList(); val high = (1..16).toList().parallelStream().map { play(it, false, 9) }.toList()
        for ((n, r) in listOf("ATTIVO" to runs, "FERMO" to lazy, "GRADO 9" to high)) println("$n " + r.joinToString { "${it.first.toInt()}s/onda${it.second.wave}/${it.second.score}/sf${it.second.grazes}" })
        fun mid(r: List<Triple<Float, Puff, Set<Puff.Event>>>) = r.map { it.second.wave }.sorted()[8]
        assertTrue("Ondata mediana ${mid(runs)}", mid(runs) in 8..45); assertTrue(mid(lazy) < 5); assertTrue(mid(high) > mid(runs)); assertTrue(runs.count { it.second.over } >= 12)
        assertEquals(Puff.Event.entries.toSet(), (runs + high).flatMap { it.third }.toSet())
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

    /** Un castello lasciato a sé stesso non deve crollare né scivolare, altrimenti si vincerebbe da soli. */
    @Test fun castelliInPiedi() {
        val bad = ArrayList<String>()
        for (level in 1..Castles.COUNT) {
            val g = Sling(level); val all = g.solid.bodies; val was = all.associateWith { floatArrayOf(it.x, it.y, it.z) }; all.remove(g.pip); g.solid.awake = true; repeat(240) { g.solid.step(1 / 60f) }
            fun gone(b: Body): Float { val o = was.getValue(b); return kotlin.math.sqrt((b.x - o[0]) * (b.x - o[0]) + (b.y - o[1]) * (b.y - o[1]) + (b.z - o[2]) * (b.z - o[2])) }
            val worst = was.keys.filter { it !== g.pip }.maxByOrNull { gone(it) }!!; if (!(gone(worst) < .12f) || was.keys.any { it !== g.pip && it !in all }) bad += "$level: ${worst.kind} ${"%.2f %.2f %.2f".format(was.getValue(worst)[0], was.getValue(worst)[1], was.getValue(worst)[2])} si sposta di ${gone(worst)}"
        }
        assertEquals("Castelli che cedono da soli", emptyList<String>(), bad)
    }

    /** Tira verso un batuffolo scegliendo la forza dalla traccia, con la mano che trema di [shaky]; usa il potere in volo. */
    private fun sling(level: Int, seed: Int, shaky: Float): Pair<Sling, Set<Sling.Event>> {
        val g = Sling(level, Random(seed)); val hand = Random(seed * 31 + level); val seen = HashSet<Sling.Event>(); var t = 0f; val p = FloatArray(300); var fire = 9f
        while (g.state != Sling.State.OVER && g.state != Sling.State.WON && t < 900 && g.level < 30) {
            if (g.state == Sling.State.AIM) {
                val f = (g.fluffs + g.solid.bodies.filter { it.kind == Body.Kind.CORN || it.kind == Body.Kind.BALLOON }).random(hand); val a = kotlin.math.atan2(f.x - g.spotX, f.z - g.spotZ); var yaw = g.angle + Math.PI.toFloat() - a; while (yaw > 3.1416f) yaw -= 6.2832f; while (yaw < -3.1416f) yaw += 6.2832f
                val pull = (0..30).map { it / 30f }.minByOrNull { k -> val n = g.path(yaw, k, p); (0 until n).minOf { i -> val dx = p[i * 3] - f.x; val dy = p[i * 3 + 1] - f.y; val dz = p[i * 3 + 2] - f.z; dx * dx + (if (g.queue[0] == Power.SLAM) 0f else dy * dy) + dz * dz } }!!
                g.launch(yaw + (hand.nextFloat() - .5f) * shaky, (pull + (hand.nextFloat() - .5f) * shaky).coerceIn(0f, 1f)); fire = if (g.power == Power.SLAM) 9f else .15f + hand.nextFloat() * 1.1f
            } else if (g.state == Sling.State.FLY && !g.spent && (g.time > fire || g.power == Power.SLAM && g.fluffs.any { val dx = it.x - g.pip.x; val dz = it.z - g.pip.z; dx * dx + dz * dz < .12f })) g.act()
            seen += g.step(1 / 60f).map { it.what }; t += 1 / 60f
            for (b in g.solid.bodies) assertTrue("Fisica impazzita al castello $level: ${b.kind} ${b.speed}", b.speed < 60f && b.x.isFinite())
        }
        return g to seen
    }

    /** Ogni castello si vince coi tiri dati, e le tre stelle sono alla portata; intanto si vede quanto è difficile. */
    @Test fun lanciaPip() {
        val seen = java.util.Collections.synchronizedSet(HashSet<Sling.Event>()); val n = Integer.getInteger("prove", 24)
        val rows = (1..Castles.COUNT).toList().parallelStream().map { l -> val r = (1..n).map { sling(l, it, .1f).also { q -> seen += q.second }.first }; val won = r.filter { it.state == Sling.State.WON }; Triple(l, won.size * 100 / n, won.minOfOrNull { it.used } ?: 99) }.toList()
        println("CASTELLI " + rows.joinToString { "${it.first}: ${it.second}% in ${it.third}/${Castles.plan(it.first).par}" })
        assertEquals("Impossibili o troppo severi", emptyList<Int>(), rows.filter { it.second < 5 || it.third > Castles.plan(it.first).par }.map { it.first })
        val good = (1..12).toList().parallelStream().map { sling(0, it, .08f).also { q -> seen += q.second }.first.level }.toList().sorted(); val rough = (1..12).toList().parallelStream().map { sling(0, it, .7f).first.level }.toList().sorted()
        println("INFINITO bravo $good scarso $rough"); assertTrue(good[6] > rough[6]); assertEquals(Sling.Event.entries.toSet(), seen.toSet())
        // Le sfide: stesso castello ruotato, coi gusci. Devono essere più dure ma possibili.
        val hard = (1..Castles.COUNT).toList().parallelStream().map { l -> val r = (1..n).map { sling(Sling.HARD + l, it, .08f).first }; l to r.count { it.state == Sling.State.WON } * 100 / n }.toList()
        println("SFIDE " + hard.joinToString { "${it.first}: ${it.second}%" }); assertEquals("Sfide impossibili", emptyList<Int>(), hard.filter { it.second == 0 }.map { it.first })
        // Si sceglie l'ordine dei tiri, ma solo da fermi.
        val o = Sling(8); val was = o.queue.toList(); assertTrue(o.swap(1) && !o.swap(0) && !o.swap(9)); assertEquals(was[1], o.queue[0]); assertEquals(was.sorted(), o.queue.sorted()); o.launch(0f, .5f); assertTrue(!o.swap(1))
        // La fionda è fedele: Pip segue la traccia mostrata, e tirando a sinistra si va a destra.
        val g = Sling(1); val p = FloatArray(300); val k = g.path(.5f, .6f, p); g.launch(.5f, .6f); assertTrue(k > 6 && p[(k - 1) * 3] > 1f)
        repeat(k - 1) { i -> repeat(3) { g.step(1 / 60f) }; assertEquals(p[i * 3], g.pip.x, .03f); assertEquals(p[i * 3 + 1], g.pip.y, .03f) }
        var w = 0; while (g.state != Sling.State.AIM && w++ < 1200) g.step(1 / 60f); assertEquals(Sling.State.AIM, g.state); assertTrue("Il tiro dopo parte da dove è atterrato: ${g.angle}", abs(g.angle) > .3f)
    }

    /** Chi consegna spesso deve andare più avanti di chi non consegna mai, e la quota deve essere raggiungibile. */
    private fun pick(seed: Int, greedy: Boolean, never: Boolean = false): Pair<Catch, Set<Catch.Event>> {
        val g = Catch(2.05f, Random(seed), Catch.Perk.entries.take(if (seed % 2 == 0) 10 else 6)); val hand = Random(seed); val seen = HashSet<Catch.Event>(); var t = 0f; var aim = .5f; var n = 0
        // Con i riflessi di una persona: decide sei volte al secondo.
        while (!g.over && t < 1500) {
            if (g.choosing) { seen += g.pick(g.offers.random(hand)); continue }
            if (n++ % 10 == 0) {
                val chilies = g.items.filter { it.kind == Catch.Kind.CHILI && it.y > g.top - .75f && it.y < g.head + .1f }
                fun danger(at: Float) = if (g.milk > 0) 0 else chilies.count { abs(it.x - at) < .15f }
                val go = !never && g.load.size >= (if (greedy) g.cap else 4) || g.left < 3f && g.load.size >= 3
                val want = if (go) g.nest else g.items.filter { it.kind != Catch.Kind.CHILI && it.y < g.top - .05f && abs(it.x - g.x) < (g.top - it.y) / it.speed * 2f }.maxByOrNull { it.y }?.x ?: .5f
                aim = (2..18).map { it / 20f }.minByOrNull { danger(it) * 3 + abs(it - want) }!!
            }
            seen += g.step(1 / 60f, aim); t += 1 / 60f; assertTrue(g.load.size <= g.cap && g.items.size < 60)
        }
        return g to seen
    }
    @Test fun fragole() {
        val small = (1..16).toList().parallelStream().map { pick(it, false) }.toList(); val big = (1..16).toList().parallelStream().map { pick(it, true) }.toList(); val none = (1..16).map { pick(it, false, true) }
        for ((n, r) in listOf("PRUDENTE" to small, "INGORDO" to big, "MAI" to none)) println("$n " + r.joinToString { "giorno${it.first.day}/${it.first.score}/${it.first.total}" })
        fun mid(r: List<Pair<Catch, Set<Catch.Event>>>) = r.map { it.first.day }.sorted()[8]
        assertEquals(Catch.Event.entries.toSet(), (small + big).flatMap { it.second }.toSet()); assertTrue(mid(big) in 4..20); assertTrue(mid(none) <= 4)
        // Consegnare la pila piena rende più che consegnare subito.
        assertTrue(big.sumOf { it.first.score.toDouble() / it.first.total } > small.sumOf { it.first.score.toDouble() / it.first.total })
    }

    /** Ogni rompicapo ha una soluzione, ma non troppe; seguendo gli aiuti si finisce, e tornando indietro si ritrova tutto. */
    @Test fun rompicapi() {
        for (n in 1..Puzzle.COUNT) {
            val z = Puzzle(n); val ways = z.ways(300); assertTrue("Rompicapo $n: $ways", ways in 1..150); assertTrue(z.orders.size in 3..8 && z.orders.all { it >= 2 }); assertEquals(3, z.stars)
            var k = 0; while (!z.done && k++ < 12) { val h = z.hint(); assertTrue("$n", h.isNotEmpty() && z.eat(h) >= 0) }; assertTrue(z.done && z.served.all { it } && z.stars == 1); repeat(k) { assertTrue(z.undo()) }; assertTrue(!z.undo() && z.served.none { it } && z.ways(300) == ways)
            assertEquals(-1, z.eat(listOf(0))); assertEquals(-1, z.eat(listOf(0, 0))); assertEquals(-1, z.eat(listOf(0, z.cells.size - 1)))
        }
        assertEquals(Puzzle.COUNT, Puzzle.SEEDS.toSet().size)
    }

    /** Le missioni si compiono in una partita, e finite tutte e tre si sale di grado. */
    @Test fun missioni() { for (q in Quests.entries) for (r in 1..30) { val l = q.at(r); assertEquals(3, l.size); assertEquals("${q.name} $r", 3, l.map { it[0] }.toSet().size); assertTrue(l.all { it[1] > 0 }) } }

    /** Le stelline premiano le medaglie e chi non si fa male. */
    @Test fun stelline() { val w = Land.make(1); assertEquals(3, w.hidden); assertEquals(2, w.stars); assertTrue(w.gathered == 0f) }
}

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

    /** Una costruzione lasciata a sé stessa non deve crollare né scivolare, altrimenti si vincerebbe da soli. */
    @Test fun castelliInPiedi() {
        val bad = ArrayList<String>()
        for (level in 1..Castles.COUNT) {
            val g = Sling(level); val all = g.flat.bodies; val was = all.associateWith { floatArrayOf(it.x, it.y) }; g.flat.wake(); repeat(300) { g.step(1 / 60f) }
            fun gone(b: Body): Float { val o = was.getValue(b); return kotlin.math.hypot(b.x - o[0], if (b.who == Cast.GHOST) 0f else b.y - o[1]) }
            val worst = was.keys.maxByOrNull { gone(it) }!!; if (gone(worst) > .15f || was.keys.any { it !in all }) bad += "$level: ${worst.kind} ${worst.who} ${was.getValue(worst).toList()} si sposta di ${gone(worst)}, spariti ${was.keys.count { it !in all }}"
            if (g.flat.awake) bad += "$level: non si addormenta"
        }
        assertEquals("Costruzioni che cedono da sole", "", bad.joinToString("\n"))
    }

    /** Tira verso un personaggio, con la mano che trema di [shaky]; usa il potere quando serve. */
    private fun sling(level: Int, seed: Int, shaky: Float): Pair<Sling, Set<Sling.Event>> {
        val g = Sling(level, Random(seed)); val hand = Random(seed * 31 + level); val seen = HashSet<Sling.Event>(); var t = 0f; val p = FloatArray(160); var fire = 9f
        while (g.state != Sling.State.OVER && g.state != Sling.State.WON && t < 900 && g.level < 30) {
            if (g.state == Sling.State.AIM) {
                val f = (g.foes + g.foes + g.flat.bodies.filter { it.kind == Body.Kind.CORN || it.kind == Body.Kind.BALLOON }).random(hand); val high = hand.nextInt(3) == 0; var best = 9e9f; var ba = .5f; var bk = .5f
                for (i in 0..16) for (j in 0..8) { val a = if (high) .8f + i * .04f else -.1f + i * .055f; val k = .2f + j * .1f; val n = g.path(a, k, p); val m = (0 until n).minOf { q -> kotlin.math.hypot(p[q * 2] - f.x, if (g.queue[0] == Power.SLAM) minOf(0f, p[q * 2 + 1] - f.y) else p[q * 2 + 1] - f.y) } - k * .1f; if (m < best) { best = m; ba = a; bk = k } }
                if (seed % 3 == 0 && level == 0) g.boost(Boost.entries[hand.nextInt(3)]); if (g.state == Sling.State.AIM) g.launch(ba + (hand.nextFloat() - .5f) * shaky, bk + (hand.nextFloat() - .5f) * shaky); fire = .35f + hand.nextFloat() * .9f
            } else if (g.state == Sling.State.FLY && !g.spent) { val near = g.foes.minOfOrNull { kotlin.math.hypot(it.x - g.pip.x, it.y - g.pip.y) } ?: 9f; if (if (g.power == Power.SLAM) g.foes.any { abs(it.x - g.pip.x) < .4f && it.y < g.pip.y } else if (g.power == Power.BOOM || g.power == Power.PUFF) near < 1.6f || g.time > 2f else g.time > fire) g.act() }
            seen += g.step(1 / 60f).map { it.what }; t += 1 / 60f
            for (b in g.flat.bodies) assertTrue("Fisica impazzita al castello $level: ${b.kind} ${b.speed}", b.speed < 60f && b.x.isFinite())
        }
        return g to seen
    }

    /** Ogni castello si vince coi tiri dati, e le tre stelle sono alla portata; intanto si vede quanto è difficile. */
    @Test fun lanciaPip() {
        val seen = java.util.Collections.synchronizedSet(HashSet<Sling.Event>()); val n = Integer.getInteger("prove", 24)!!
        val rows = (1..Castles.COUNT).toList().parallelStream().map { l -> val r = (1..n).map { sling(l, it, .06f).also { q -> seen += q.second }.first }; val won = r.filter { it.state == Sling.State.WON }; Triple(l, won.size * 100 / n, won.minOfOrNull { it.used } ?: 99) }.toList()
        println("CASTELLI " + rows.joinToString { "${it.first}: ${it.second}% in ${it.third}/${Castles.plan(it.first).par}/${Castles.plan(it.first).powers.length}" })
        val good = (1..12).toList().parallelStream().map { sling(0, it, .05f).also { q -> seen += q.second }.first.level }.toList().sorted(); val rough = (1..12).toList().parallelStream().map { sling(0, it, .5f).first.level }.toList().sorted()
        println("INFINITO bravo $good scarso $rough")
        val hard = (1..Castles.COUNT).toList().parallelStream().map { l -> val r = (1..n * 2).map { sling(Sling.HARD + l, it, .04f).first }; l to r.count { it.state == Sling.State.WON } * 100 / r.size }.toList()
        println("SFIDE " + hard.joinToString { "${it.first}: ${it.second}%" })
        assertEquals("Impossibili o troppo severi", emptyList<Int>(), rows.filter { it.second < 5 || it.third > Castles.plan(it.first).par }.map { it.first })
        assertTrue(good[6] > rough[6]); assertEquals(Sling.Event.entries.toSet(), seen.toSet()); assertEquals("Sfide impossibili", emptyList<Int>(), hard.filter { it.second == 0 }.map { it.first })
    }

    /** Comandi della fionda: traccia fedele, ordine dei tiri, potenziamenti, gioia contagiosa. */
    @Test fun fionda() {
        val o = Sling(8); val was = o.queue.toList(); assertTrue(o.swap(1) && !o.swap(0) && !o.swap(9)); assertEquals(was[1], o.queue[0]); assertEquals(was.sorted(), o.queue.sorted()); o.launch(0f, .5f); assertTrue(!o.swap(1) && !o.boost(Boost.GIANT))
        val g = Sling(1); val p = FloatArray(160); val k = g.path(.6f, .7f, p); g.launch(.6f, .7f); assertTrue(k > 8); repeat(k - 2) { i -> repeat(3) { g.step(1 / 60f) }; assertEquals(p[i * 2], g.pip.x, .12f); assertEquals(p[i * 2 + 1], g.pip.y, .12f) }
        val b = Sling(2); assertTrue(b.boost(Boost.SIGHT) && !b.boost(Boost.SIGHT) && b.boost(Boost.GIANT)); b.launch(.4f, .5f); assertTrue(b.pip.hx > Sling.PIP * 1.5f && !b.giant && !b.sight); assertTrue(!Sling(Sling.HARD + 2).boost(Boost.QUAKE))
        val q = Sling(1); assertTrue(q.boost(Boost.QUAKE)); assertEquals(3, q.queue.size); var w = 0; while (q.state == Sling.State.FLY && w++ < 900) q.step(1 / 60f); assertTrue(q.state != Sling.State.FLY)
        for (l in 1..Castles.COUNT) assertTrue(Sling(Sling.HARD + l).let { it.queue.size == minOf(Castles.plan(l).par + 1, Castles.plan(l).powers.length - 1) && it.foes.any { f -> f.shell > 0 } })
    }

    /** Posa dove l'equilibrio torna, con la mano che trema di [shaky]; [blind] posa a caso. */
    private fun weigh(level: Int, seed: Int, shaky: Float, blind: Boolean = false): Pair<Weights, Set<Weights.Event>> {
        val g = Weights(level, Random(seed)); val hand = Random(seed * 17 + level); val seen = HashSet<Weights.Event>(); var t = 0f; var think = .6f; val used = HashMap<Int, Float>()
        while (g.state != Weights.State.WON && g.state != Weights.State.LOST && t < 900) {
            think -= 1 / 60f
            if (g.ready && think <= 0) {
                val m = g.current!!.mass; val now = g.torque(); val size = g.plan.size - .1f
                // Vicino a dove serve, ma non sopra agli altri: un buon giocatore evita le pile.
                val u = if (blind) hand.nextFloat() * 2 - 1 else (-20..20).map { it / 20f * size }.minByOrNull { x -> abs(now + m * (x - g.pivot)) + if (g.items.any { abs(it.u - x) < it.kind.half + g.current!!.half }) .25f else 0f }!! + (hand.nextFloat() - .5f) * shaky
                g.drop(u); think = .9f + hand.nextFloat() * .7f
            }
            seen += g.step(1 / 60f); t += 1 / 60f; assertTrue(g.angle.isFinite() && g.items.all { it.u.isFinite() && it.base < 3f })
        }
        return g to seen
    }
    /** Ogni livello si completa e le tre stelle sono raggiungibili; posando a caso si crolla. */
    @Test fun weights() {
        val seen = java.util.Collections.synchronizedSet(HashSet<Weights.Event>()); val rows = (1..Weights.COUNT).toList().parallelStream().map { l -> val r = (1..40).map { weigh(l, it, .08f).also { q -> seen += q.second }.first }; val bad = (1..40).map { weigh(l, it, 0f, true).first }; listOf(l, r.count { it.stars > 0 } * 100 / 40, r.count { it.stars == 3 } * 100 / 40, bad.count { it.stars > 0 } * 100 / 40) }.toList()
        println("PESI " + rows.joinToString { "${it[0]}: ${it[1]}% ★${it[2]}% caso ${it[3]}%" })
        val long = (1..16).toList().parallelStream().map { weigh(0, it, .08f).also { q -> seen += q.second }.first.placed }.toList().sorted(); val rnd = (1..16).map { weigh(0, it, 0f, true).first.placed }.sorted(); println("PESI resistenza $long a caso $rnd")
        assertEquals("Troppo severi", emptyList<Int>(), rows.filter { it[1] < 40 || it[2] == 0 }.map { it[0] }); assertEquals("Troppo facili", emptyList<Int>(), rows.filter { it[0] > 6 && it[3] > 50 }.map { it[0] })
        assertEquals(Weights.Event.entries.toSet(), seen.toSet()); assertTrue(long[8] > rnd[8] * 2 && long[8] in 15..400)
    }

    /** Chi consegna spesso deve andare più avanti di chi non consegna mai, e la quota deve essere raggiungibile. */
    private fun pick(seed: Int, greedy: Boolean, never: Boolean = false): Pair<Catch, Set<Catch.Event>> {
        val g = Catch(2.05f, Random(seed), Catch.Perk.entries.take(if (seed % 2 == 0) 10 else 6)); val hand = Random(seed); val seen = HashSet<Catch.Event>(); var t = 0f; var aim = .5f; var n = 0
        // Con i riflessi di una persona: decide sei volte al secondo.
        while (!g.over && t < 1500) {
            if (g.choosing) { seen += g.pick(g.offers.random(hand)); continue }
            if (n++ % 10 == 0) {
                val chilies = g.items.filter { (it.kind == Catch.Kind.CHILI || it.kind == Catch.Kind.ONION) && it.y > g.top - .75f && it.y < g.head + .1f }
                fun danger(at: Float) = if (g.milk > 0) 0 else chilies.count { abs(it.x - at) < .15f }
                val go = !never && g.load.size >= (if (greedy) g.cap else 4) || g.left < 3f && g.load.size >= 3
                val want = if (go) g.nest else g.items.filter { it.kind != Catch.Kind.CHILI && it.kind != Catch.Kind.ONION && it.y < g.top - .05f && abs(it.x - g.x) < (g.top - it.y) / it.speed * 2f }.maxByOrNull { it.y }?.x ?: .5f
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

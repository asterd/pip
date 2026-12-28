package app.pip

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Regole di "Acchiappa le fragole". La frutta presa si impila sulla testa di Pip e vale solo quando arriva al cesto:
 * più la pila è alta più rende, ma Pip rallenta e un peperoncino può buttarla giù. Ogni giorno chiede una quota.
 * Le misure sono in larghezze di schermo, così vale per ogni telefono.
 */
class Catch(private val tall: Float, private val rnd: Random = Random.Default, private val pool: List<Perk> = Perk.entries) {
    enum class Kind { BERRY, STAR, CHILI, ONION, MAGNET, MILK }
    enum class Event { YUM, CRY, SHINE, FULL, BANK, KNOCK, OUCH, OVER, MAGNET, MILK, COOL, CLOSE, QUOTA, DAY, MISSED, CHOOSE }
    enum class Sky { CLEAR, WIND, STORM }
    /** Potenziamenti fra cui scegliere a fine giornata; i primi sei ci sono sempre, gli altri si sbloccano coi gradi. */
    enum class Perk(val title: Int, val how: Int, val max: Int) {
        BASKET(R.string.pc_basket, R.string.pc_basket_how, 4), REACH(R.string.pc_reach, R.string.pc_reach_how, 3), LEGS(R.string.pc_legs, R.string.pc_legs_how, 3),
        STARS(R.string.pc_stars, R.string.pc_stars_how, 3), HEART(R.string.pc_heart, R.string.pc_heart_how, 99), VALUE(R.string.pc_value, R.string.pc_value_how, 5),
        LATE(R.string.pc_late, R.string.pc_late_how, 3), HELMET(R.string.pc_helmet, R.string.pc_helmet_how, 1), MAGNET(R.string.pc_magnet, R.string.pc_magnet_how, 3), BUBBLE(R.string.pc_bubble, R.string.pc_bubble_how, 1)
    }
    class Item(val kind: Kind, var x: Float, var y: Float, val speed: Float, val spin: Float) { var near = false }
    private class Cue(val wait: Float, val kind: Kind, val x: Float)

    val items = ArrayList<Item>()
    /** La pila, dal basso in alto. */
    val load = ArrayList<Kind>()
    val perks = HashMap<Perk, Int>()
    var x = .5f; private set
    var score = 0; private set
    var lives = 3; private set
    var day = 0; private set
    var left = 0f; private set
    var got = 0; private set
    var quota = 0; private set
    /** Consegne piene di fila: moltiplicano i punti fino a x4. */
    var combo = 1; private set
    var side = 1; private set
    var time = 0f; private set
    var magnet = 0f; private set
    var milk = 0f; private set
    var feast = 0f; private set
    /** Con le lacrime agli occhi Pip va a metà velocità. */
    var cry = 0f; private set
    var choosing = false; private set
    var offers = emptyList<Perk>(); private set
    /** Ultima consegna, e conteggi della partita per le missioni. */
    var banked = 0; private set
    var worth = 0; private set
    var total = 0; private set
    var tallest = 0; private set
    var closes = 0; private set
    var shiny = 0; private set
    var clean = 0; private set
    private var burnt = false; private var helmet = false; private var rest = .8f; private var gift = 9f; private var pace = .7f; private val cues = java.util.ArrayDeque<Cue>()

    fun has(p: Perk) = perks[p] ?: 0
    val over get() = lives <= 0
    val sky get() = if (day % 4 == 3) Sky.WIND else if (day % 4 == 0 && day > 0) Sky.STORM else Sky.CLEAR
    val cap get() = 6 + 2 * has(Perk.BASKET)
    val length get() = 25f + 4 * has(Perk.LATE)
    val nest get() = if (side > 0) .87f else .13f
    val head get() = tall - .285f
    val top get() = head - load.size * LAYER
    val wind get() = if (sky == Sky.WIND) sin(time * .9f) * .16f else 0f
    private val reach get() = .13f + .02f * has(Perk.REACH)
    private val speed get() = (3.2f - (.17f - .045f * has(Perk.LEGS)) * load.size).coerceAtLeast(1.1f) * if (cry > 0) .5f else 1f

    fun step(dt: Float, aim: Float): List<Event> {
        if (over || choosing) return emptyList()
        val out = ArrayList<Event>(); time += dt; magnet = maxOf(0f, magnet - dt); milk = maxOf(0f, milk - dt); cry = maxOf(0f, cry - dt); feast = maxOf(0f, feast - dt); gift -= dt
        x += ((aim - x) * minOf(1f, dt * 16f)).coerceIn(-speed * dt, speed * dt)
        if (left > 0) { left -= dt; spawn(dt); if (left <= 0) { cues.clear(); left = 0f; rest = 0f } }
        else if (items.isEmpty()) { rest -= dt; if (rest <= 0) { if (day > 0 && !dusk(out)) return out; if (day == 0) dawn(out) } }
        fall(dt, out); if (!over) deliver(out)
        return out
    }

    private fun dawn(out: ArrayList<Event>) {
        day++; left = length; got = 0; quota = 10 + minOf(day, 10) * 6 + maxOf(0, day - 10) * 3; feast = 0f; burnt = false; helmet = has(Perk.HELMET) > 0; if (has(Perk.BUBBLE) > 0) milk = maxOf(milk, 6f); pace = (.66f + day * .055f).coerceAtMost(1.5f); out += Event.DAY
    }
    /** Fine giornata: se la quota manca si perde un cuore, poi si sceglie un potenziamento. Falso se la partita è finita. */
    private fun dusk(out: ArrayList<Event>): Boolean {
        load.clear()
        if (got < quota) { lives--; combo = 1; out += if (over) Event.OVER else Event.MISSED; clean = 0; if (over) return false } else if (burnt) clean = 0 else clean++
        offers = pool.filter { has(it) < it.max && (it != Perk.HEART || lives < 3) }.shuffled(rnd).take(3)
        if (offers.isEmpty()) dawn(out) else { choosing = true; out += Event.CHOOSE }
        return true
    }
    fun pick(p: Perk): List<Event> { if (!choosing || p !in offers) return emptyList(); choosing = false; if (p == Perk.HEART) lives = minOf(3, lives + 1) else perks[p] = has(p) + 1; return ArrayList<Event>().also(::dawn) }

    /** La frutta arriva a frasi: file, scale, colonne, muri di peperoncini con un varco. Si leggono e si imparano. */
    private fun spawn(dt: Float) {
        if (feast > 0) { rest -= dt; if (rest <= 0) { rest = .14f; items += Item(if (rnd.nextFloat() < .12f) Kind.STAR else Kind.BERRY, .1f + rnd.nextFloat() * .8f, -.1f, 1.25f, rnd.nextFloat() * 2 - 1) }; return }
        if (cues.isEmpty()) phrase()
        rest -= dt
        while (rest <= 0 && cues.isNotEmpty()) { val q = cues.poll()!!; items += Item(q.kind, q.x, -.1f, pace, rnd.nextFloat() * 2 - 1); cues.peek()?.let { rest += it.wait } ?: run { rest = .35f } }
    }
    private fun phrase() {
        val storm = sky == Sky.STORM; val gap = (.56f - day * .022f).coerceAtLeast(.3f); val hot = (.1f + day * .025f).coerceAtMost(.3f) * if (storm) 1.6f else 1f; val shine = (.05f + .05f * has(Perk.STARS)) * if (storm) 2.5f else 1f
        fun good() = if (rnd.nextFloat() < shine) Kind.STAR else Kind.BERRY
        /** Un peperoncino cade di fianco alla fila, mai sopra al suo percorso. */
        fun beside(x: Float) { if (rnd.nextFloat() < hot * 1.6f) cues += Cue(gap * .5f, if (day > 1 && rnd.nextInt(3) == 0) Kind.ONION else Kind.CHILI, if (x > .5f) x - .32f - rnd.nextFloat() * .1f else x + .32f + rnd.nextFloat() * .1f) }
        if (gift <= 0) { gift = 15f + rnd.nextFloat() * 8; cues += Cue(gap, if (rnd.nextBoolean()) Kind.MAGNET else Kind.MILK, .15f + rnd.nextFloat() * .7f) }
        when (rnd.nextInt(if (day < 2) 3 else 5)) {
            0 -> repeat(5) { val at = .1f + rnd.nextFloat() * .8f; cues += Cue(gap, good(), at); beside(at) }
            1 -> { val dir = if (rnd.nextBoolean()) 1 else -1; repeat(6) { val at = .5f + dir * (it - 2.5f) * .15f; cues += Cue(gap * .7f, good(), at); if (it % 3 == 2) beside(at) } }
            2 -> { val at = .14f + rnd.nextFloat() * .72f; repeat(4) { cues += Cue(gap * .5f, good(), at) }; beside(at) }
            // Un muro: si passa solo dal varco, e nel varco c'è qualcosa di buono.
            3 -> { val hole = rnd.nextInt(5); for (i in 0..4) if (i != hole) cues += Cue(if (i == (if (hole == 0) 1 else 0)) gap * 1.6f else 0f, Kind.CHILI, .1f + i * .2f); cues += Cue(gap * .4f, if (rnd.nextFloat() < .5f) Kind.STAR else Kind.BERRY, .1f + hole * .2f) }
            else -> repeat(6) { val at = if (it % 2 == 0) .2f + rnd.nextFloat() * .1f else .7f + rnd.nextFloat() * .1f; cues += Cue(gap * 1.1f, if (it % 2 == 1 && rnd.nextFloat() < hot) Kind.CHILI else good(), at) }
        }
    }

    private fun fall(dt: Float, out: ArrayList<Event>) {
        val pull = if (magnet > 0) 5f else .55f * has(Perk.MAGNET); val it = items.iterator()
        while (it.hasNext()) {
            val i = it.next(); i.y += i.speed * dt; i.x = (i.x + wind * dt).coerceIn(.05f, .95f)
            if (pull > 0 && i.kind != Kind.CHILI && i.kind != Kind.ONION && i.y > tall * .3f) i.x += (x - i.x) * minOf(1f, dt * pull)
            val gap = abs(i.x - x)
            if (i.kind == Kind.ONION) {
                if (i.y in top..head + .16f && gap < .1f) { it.remove(); if (milk > 0) { score += 3; out += Event.COOL } else { cry = 3f; out += Event.CRY }; continue }
            } else if (i.kind == Kind.CHILI) {
                val onPile = load.isNotEmpty() && i.y in top..head && gap < .07f
                if (onPile || i.y in head..head + .16f && gap < .105f) {
                    it.remove()
                    if (milk > 0) { score += 3; out += Event.COOL }
                    else if (onPile) { repeat(minOf(3, load.size)) { load.removeAt(load.size - 1) }; combo = 1; out += Event.KNOCK }
                    else { lives--; combo = 1; burnt = true; if (helmet) helmet = false else load.clear(); out += if (over) Event.OVER else Event.OUCH; if (over) return }
                } else if (i.y in top..head + .16f && gap < .165f) i.near = true
                else if (i.near && i.y > head + .16f) { i.near = false; closes++; score += 2 * combo; out += Event.CLOSE }
            } else if (i.y > top - .02f && i.y < head + .15f && gap < reach && (load.size < cap || i.kind == Kind.MAGNET || i.kind == Kind.MILK)) {
                it.remove()
                when (i.kind) { Kind.MAGNET -> { magnet = 6f; out += Event.MAGNET }; Kind.MILK -> { milk = 8f; out += Event.MILK }
                    else -> { load += i.kind; out += if (load.size == cap) Event.FULL else if (i.kind == Kind.STAR) Event.SHINE else Event.YUM } }
                continue
            }
            if (i.y > tall + .1f) it.remove()
        }
    }

    /** Il cesto accetta almeno tre frutti, poi passa dall'altra parte: attraversare lo schermo carichi è il rischio. */
    private fun deliver(out: ArrayList<Event>) {
        val n = load.size; if (n < LEAST || abs(x - nest) > .1f) return
        val stars = load.count { it == Kind.STAR }; val full = n >= cap; banked = n; worth = ((n + stars * 3) * (1 + n / 3) * combo * (1 + .2f * has(Perk.VALUE))).toInt(); score += worth
        total += n; shiny += stars; tallest = maxOf(tallest, n); load.clear(); side = -side; out += Event.BANK
        combo = if (full) minOf(4, combo + 1) else combo
        val was = got; got += n + stars; if (was < quota && got >= quota && left > 0) { feast = 4f; rest = .3f; cues.clear(); items.removeAll { it.kind == Kind.CHILI || it.kind == Kind.ONION }; out += Event.QUOTA }
    }
    companion object { const val LAYER = .05f; const val LEAST = 3 }
}

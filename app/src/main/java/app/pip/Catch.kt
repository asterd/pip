package app.pip

import kotlin.math.abs
import kotlin.random.Random

/** Regole del gioco. Le misure sono in larghezze di schermo, così vale per ogni telefono. */
class Catch(private val tall: Float, private val rnd: Random = Random.Default) {
    enum class Kind { BERRY, STAR, CHILI, MAGNET, MILK }
    enum class Event { YUM, SHINE, OUCH, OVER, MAGNET, MILK, COOL, CLOSE, FEAST }
    class Item(val kind: Kind, var x: Float, var y: Float, val speed: Float, val spin: Float) { var near = false }

    val items = ArrayList<Item>()
    var score = 0; private set
    var lives = 3; private set
    var streak = 0; private set
    var time = 0f; private set
    /** Secondi rimasti: la calamita attira la frutta, il latte protegge dal piccante, nella festa piovono solo cose buone. */
    var magnet = 0f; private set
    var milk = 0f; private set
    var feast = 0f; private set
    private var wait = .6f; private var gift = 9f
    val over get() = lives <= 0
    /** Ogni 10 prese di fila i punti aumentano, fino a x4. */
    val bonus get() = 1 + minOf(streak / 10, 3)
    /** Quanto manca alla prossima festa, da 0 a 1. */
    val fill get() = streak % PARTY / PARTY.toFloat()

    fun step(dt: Float, pip: Float): List<Event> {
        if (over) return emptyList()
        time += dt; wait -= dt; gift -= dt; magnet = maxOf(0f, magnet - dt); milk = maxOf(0f, milk - dt); feast = maxOf(0f, feast - dt)
        if (wait <= 0f) {
            wait = if (feast > 0) .13f else (.85f - time * .008f).coerceAtLeast(.28f)
            val k = rnd.nextFloat(); val chili = if (feast > .8f) 0f else (.14f + time * .003f).coerceAtMost(.42f)
            val kind = if (gift <= 0f && feast <= 0f) { gift = 11f + rnd.nextFloat() * 6; if (rnd.nextBoolean()) Kind.MAGNET else Kind.MILK } else if (k < chili) Kind.CHILI else if (k > .95f) Kind.STAR else Kind.BERRY
            items += Item(kind, .09f + rnd.nextFloat() * .82f, -.1f, (.62f + time * .011f).coerceAtMost(1.8f) * (.85f + rnd.nextFloat() * .3f), rnd.nextFloat() * 2 - 1)
        }
        val out = ArrayList<Event>(); val line = tall - .30f
        val it = items.iterator()
        while (it.hasNext()) {
            val i = it.next(); i.y += i.speed * dt; val gap = abs(i.x - pip)
            if (magnet > 0 && i.kind != Kind.CHILI && i.y > tall * .25f) i.x += (pip - i.x) * minOf(1f, dt * 5f)
            if (i.y > line && i.y < line + .16f && gap < if (i.kind == Kind.CHILI) .115f else .16f) {
                it.remove()
                when (i.kind) {
                    Kind.BERRY -> { score += bonus; take(out); out += Event.YUM }
                    Kind.STAR -> { score += 5 * bonus; take(out); out += Event.SHINE }
                    Kind.MAGNET -> { magnet = 7f; out += Event.MAGNET }
                    Kind.MILK -> { milk = 8f; out += Event.MILK }
                    Kind.CHILI -> if (milk > 0) { score += 3; out += Event.COOL } else { lives--; streak = 0; out += if (over) Event.OVER else Event.OUCH }
                }
                if (over) break
            } else if (i.kind == Kind.CHILI && i.y in line..line + .16f && gap < .165f) i.near = true
            else if (i.near && i.y > line + .16f) { i.near = false; score += 2; out += Event.CLOSE }
            else if (i.y > tall + .1f) { it.remove(); if ((i.kind == Kind.BERRY || i.kind == Kind.STAR) && feast <= 0f) streak = 0 }
        }
        return out
    }
    private fun take(out: ArrayList<Event>) { streak++; if (streak % PARTY == 0) { feast = 5f; out += Event.FEAST } }
    companion object { const val PARTY = 20 }
}

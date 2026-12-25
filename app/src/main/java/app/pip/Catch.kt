package app.pip

/** Regole del gioco. Le misure sono in larghezze di schermo, così vale per ogni telefono. */
class Catch(private val tall: Float, private val rnd: kotlin.random.Random = kotlin.random.Random.Default) {
    enum class Kind { BERRY, STAR, CHILI }
    enum class Event { YUM, SHINE, OUCH, OVER }
    class Item(val kind: Kind, val x: Float, var y: Float, val speed: Float, val spin: Float)

    val items = ArrayList<Item>()
    var score = 0; private set
    var lives = 3; private set
    var streak = 0; private set
    var time = 0f; private set
    private var wait = .6f
    val over get() = lives <= 0
    /** Ogni 10 prese di fila i punti aumentano, fino a x4. */
    val bonus get() = 1 + minOf(streak / 10, 3)

    fun step(dt: Float, pip: Float): List<Event> {
        if (over) return emptyList()
        time += dt; wait -= dt
        if (wait <= 0f) {
            wait = (.85f - time * .008f).coerceAtLeast(.32f)
            val k = rnd.nextFloat(); val chili = (.14f + time * .003f).coerceAtMost(.38f)
            items += Item(if (k < chili) Kind.CHILI else if (k > .95f) Kind.STAR else Kind.BERRY,
                .09f + rnd.nextFloat() * .82f, -.1f, (.62f + time * .011f).coerceAtMost(1.5f) * (.85f + rnd.nextFloat() * .3f), rnd.nextFloat() * 2 - 1)
        }
        val out = ArrayList<Event>(); val line = tall - .30f
        val it = items.iterator()
        while (it.hasNext()) {
            val i = it.next(); i.y += i.speed * dt
            if (i.y > line && i.y < line + .16f && kotlin.math.abs(i.x - pip) < if (i.kind == Kind.CHILI) .115f else .16f) {
                it.remove()
                when (i.kind) {
                    Kind.BERRY -> { score += bonus; streak++; out += Event.YUM }
                    Kind.STAR -> { score += 5 * bonus; streak++; out += Event.SHINE }
                    Kind.CHILI -> { lives--; streak = 0; out += if (over) Event.OVER else Event.OUCH }
                }
                if (over) break
            } else if (i.y > tall + .1f) { it.remove(); if (i.kind != Kind.CHILI) streak = 0 }
        }
        return out
    }
}

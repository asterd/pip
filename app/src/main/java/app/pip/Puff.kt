package app.pip

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Regole di "Pioggia di coccole": Pip lancia cuori ai batuffoli imbronciati finché tornano felici.
 * Le misure sono in larghezze di schermo; [tall] è l'altezza utile.
 */
class Puff(private val tall: Float, private val rnd: Random = Random.Default) {
    enum class Event { SOFT, CALMED, GIFT, POP, OUCH, WAVE, BOSS, HUG, OVER }
    enum class Gift { TRIPLE, FAST, BUBBLE, HEART }
    class Foe(val size: Float, val color: Int, val hp0: Int, val home: Float, val sway: Float, var y: Float, val speed: Float, val boss: Boolean = false, val twins: Boolean = false) {
        var x = home; var hp = hp0; var age = 0f; var hit = 9f; var happy = -1f; var wait = 1.2f
    }
    class Shot(var x: Float, var y: Float, val vx: Float, val vy: Float)
    class Bonus(val kind: Gift, val x: Float, var y: Float)

    val foes = ArrayList<Foe>(); val hearts = ArrayList<Shot>(); val drops = ArrayList<Shot>(); val gifts = ArrayList<Bonus>()
    var score = 0; private set
    var lives = 3; private set
    var streak = 0; private set
    var wave = 0; private set
    var triple = 0f; private set
    var fast = 0f; private set
    var bubble = false; private set
    var safe = 0f; private set
    /** Dove è successo l'ultimo evento, per le scritte a schermo. */
    var atX = 0f; private set
    var atY = 0f; private set
    /** L'abbraccione si carica facendo pace: a 1 è pronto. */
    var charge = 0f; private set
    private var fire = 0f; private var pause = .8f; private var turn = 0f
    val line get() = tall - .2f
    val over get() = lives <= 0
    /** Ogni 8 batuffoli felici di fila i punti aumentano, fino a x4. */
    val bonus get() = 1 + minOf(streak / 8, 3)

    private fun next(out: ArrayList<Event>) {
        wave++
        if (wave % 5 == 0) { foes += Foe(.2f, 3, 26 + wave * 2, .5f, .24f, -.25f, .3f, true); out += Event.BOSS; return }
        val speed = (.15f + wave * .009f).coerceAtMost(.36f); val color = wave % 3
        when ((wave - 1) % 4) {
            0 -> repeat(5) { foes += Foe(.066f, color, 1 + wave / 8, .16f + it * .17f, .05f, -.1f - (it % 2) * .13f, speed) }
            1 -> if (wave > 5) { for (i in 0..2) foes += Foe(.098f, color, 3 + wave / 6, .2f + i * .3f, .1f, -.15f - i % 2 * .25f, speed * .85f, twins = true) } else repeat(7) { foes += Foe(.062f, color, 1 + wave / 8, .5f, .36f, -.1f - it * .15f, speed * 1.1f) }
            2 -> { foes += Foe(.115f, (color + 1) % 3, 6 + wave / 2, .5f, .16f, -.2f, speed * .7f); for (i in 0..3) foes += Foe(.062f, color, 1 + wave / 8, if (i % 2 == 0) .15f else .85f, .04f, -.1f - i / 2 * .22f, speed) }
            else -> repeat(7) { foes += Foe(.064f, color, 1 + wave / 8, .5f + (it - 3) * .125f, .03f, -.1f - abs(it - 3) * .11f, speed) }
        }
        out += Event.WAVE
    }

    private fun calm(f: Foe, out: ArrayList<Event>) {
        f.happy = 0f; streak++; score += bonus * if (f.boss) 200 else if (f.hp0 > 4) 30 else 10; out += Event.CALMED; charge = minOf(1f, charge + if (f.boss) .5f else .07f)
        if (f.boss) { drops.clear(); gifts += Bonus(if (lives < 3) Gift.HEART else Gift.BUBBLE, f.x - .1f, f.y); gifts += Bonus(Gift.TRIPLE, f.x + .1f, f.y) }
        // I gemelli dormivano abbracciati: consolato il grande, ne spuntano due piccoli.
        else if (f.twins) for (s in -1..1 step 2) foes += Foe(.056f, (f.color + 1) % 3, 1 + wave / 8, (f.x + s * .09f).coerceIn(.1f, .9f), .05f, f.y, f.speed * 1.15f)
        else if (rnd.nextFloat() < if (f.hp0 > 4) .8f else .09f) gifts += Bonus(Gift.entries[rnd.nextInt(if (lives < 3) 4 else 3)], f.x, f.y)
    }

    /** Un abbraccio grande come lo schermo: asciuga le lacrime e consola chi c'è. */
    fun hug(): List<Event> {
        if (over || charge < 1f) return emptyList()
        charge = 0f; drops.clear(); safe = maxOf(safe, 1f); val out = arrayListOf(Event.HUG)
        for (f in foes.filter { it.happy < 0 && it.y > -it.size }) { f.hp -= if (f.boss) 14 else 6; f.hit = 0f; mark(f.x, f.y); if (f.hp <= 0) calm(f, out) }
        return out
    }

    private fun mark(x: Float, y: Float) { atX = x; atY = y }

    fun step(dt: Float, pip: Float): List<Event> {
        if (over) return emptyList()
        val out = ArrayList<Event>()
        triple = maxOf(0f, triple - dt); fast = maxOf(0f, fast - dt); safe = maxOf(0f, safe - dt)
        if (foes.none { it.happy < 0 }) { pause -= dt; if (pause <= 0f) { pause = 1.1f; next(out) } }

        fire -= dt
        if (fire <= 0f && foes.any { it.happy < 0 && it.y > -.1f }) {
            fire = if (fast > 0) .12f else .22f
            hearts += Shot(pip, line - .11f, 0f, -1.7f)
            if (triple > 0) for (s in intArrayOf(-1, 1)) hearts += Shot(pip + s * .03f, line - .1f, s * .34f, -1.65f)
        }
        for (list in listOf(hearts, drops)) { list.forEach { it.x += it.vx * dt; it.y += it.vy * dt }; list.removeAll { it.y < -.1f || it.y > tall + .1f || it.x < -.1f || it.x > 1.1f } }

        for (f in foes) {
            f.age += dt; f.hit += dt
            if (f.happy >= 0) { f.happy += dt; f.y -= dt * .35f; continue }
            f.y = if (f.boss) minOf(f.y + f.speed * dt, .46f) else f.y + f.speed * dt
            f.x = (f.home + sin(f.age * (if (f.boss) .9f else 1.5f)) * f.sway).coerceIn(f.size, 1 - f.size)
            f.wait -= dt
            if (f.wait <= 0f && f.y > 0f) {
                if (f.boss) {
                    f.wait = (1.7f - wave * .02f).coerceAtLeast(1f)
                    if (wave % 10 == 0) { turn += .3f; f.wait *= .8f; for (i in 0..8) { val a = turn + i * .698f; drops += Shot(f.x, f.y, cos(a) * .4f, sin(a) * .4f) } }
                    else for (i in -2..2) { val a = PI.toFloat() / 2 + i * .32f; drops += Shot(f.x, f.y + .12f, cos(a) * .5f, sin(a) * .5f) }
                } else {
                    f.wait = .8f + rnd.nextFloat() * 1.4f
                    // Vicino a Pip non sparano: ci deve essere sempre il tempo di spostarsi.
                    if (f.y < tall * .5f && rnd.nextFloat() < (.13f + wave * .012f).coerceAtMost(.4f)) drops += Shot(f.x, f.y + f.size, 0f, (.5f + wave * .014f).coerceAtMost(.85f))
                }
            }
        }

        val flying = hearts.iterator()
        while (flying.hasNext()) {
            val h = flying.next()
            val f = foes.firstOrNull { it.happy < 0 && it.y > -it.size && hypot(it.x - h.x, it.y - h.y) < it.size + .02f } ?: continue
            flying.remove(); f.hp--; f.hit = 0f; mark(f.x, f.y)
            if (f.hp > 0) { if (out.lastOrNull() != Event.SOFT) out += Event.SOFT; continue }
            calm(f, out)
        }
        foes.removeAll { it.happy > 1.3f }
        // Chi scappa in fondo non toglie cuori, ma interrompe la serie.
        if (foes.removeAll { it.happy < 0 && it.y > tall + it.size }) streak = 0

        val falling = gifts.iterator()
        while (falling.hasNext()) {
            val g = falling.next(); g.y += dt * .42f
            if (abs(g.x - pip) < .15f && abs(g.y - line) < .13f) {
                falling.remove(); mark(g.x, line - .1f); out += Event.GIFT; score += 5
                when (g.kind) { Gift.TRIPLE -> triple = 9f; Gift.FAST -> fast = 9f; Gift.BUBBLE -> bubble = true; Gift.HEART -> lives = minOf(3, lives + 1) }
            } else if (g.y > tall + .1f) falling.remove()
        }

        if (safe <= 0f) {
            val drop = drops.firstOrNull { hypot(it.x - pip, it.y - line) < .092f }
            val foe = foes.firstOrNull { it.happy < 0 && hypot(it.x - pip, it.y - line) < it.size + .07f }
            if (drop != null || foe != null) {
                drops.remove(drop); safe = 1.6f; mark(pip, line - .1f)
                if (bubble) { bubble = false; out += Event.POP } else { lives--; streak = 0; out += if (over) Event.OVER else Event.OUCH }
            }
        }
        return out
    }
}

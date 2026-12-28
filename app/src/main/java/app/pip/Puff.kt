package app.pip

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Regole di "Pioggia di coccole": Pip lancia cuori ai batuffoli imbronciati finché tornano felici.
 * Venti ondate disegnate a mano, un capo ogni cinque; sfiorare le lacrime carica l'abbraccione, e fra un'ondata e l'altra si sceglie un potenziamento.
 * Le misure sono in larghezze di schermo; [tall] è l'altezza utile.
 */
class Puff(private val tall: Float, private val rnd: Random = Random.Default, private val pool: List<Perk> = Perk.entries) {
    enum class Event { SOFT, BLOCK, CALMED, GIFT, POP, OUCH, WAVE, BOSS, ANGRY, HUG, GRAZE, DIVE, CHOOSE, OVER }
    enum class Gift { TRIPLE, FAST, BUBBLE, HEART }
    /** PLAIN scende e basta; DIVER prende la mira e si tuffa; AIMER lancia verso Pip; COVER si ripara con l'ombrello; TWINS si sdoppia; BIG è lento e resistente. */
    enum class Kind { PLAIN, DIVER, AIMER, COVER, TWINS, BIG, BOSS }
    enum class Perk(val title: Int, val how: Int, val max: Int) {
        FAN(R.string.pp_fan, R.string.pp_fan_how, 2), RATE(R.string.pp_rate, R.string.pp_rate_how, 4), LOVE(R.string.pp_love, R.string.pp_love_how, 3), HUG(R.string.pp_hug, R.string.pp_hug_how, 2),
        HEART(R.string.pp_heart, R.string.pp_heart_how, 99), SMALL(R.string.pp_small, R.string.pp_small_how, 2), PIERCE(R.string.pp_pierce, R.string.pp_pierce_how, 2), BUDDY(R.string.pp_buddy, R.string.pp_buddy_how, 2),
        SEEK(R.string.pp_seek, R.string.pp_seek_how, 2), SLOW(R.string.pp_slow, R.string.pp_slow_how, 2), SHELL(R.string.pp_shell, R.string.pp_shell_how, 1)
    }
    class Foe(val kind: Kind, val size: Float, val color: Int, val hp0: Int, var home: Float, val sway: Float, var y: Float, var speed: Float) {
        var x = home; var hp = hp0; var age = 0f; var hit = 9f; var happy = -1f; var wait = 1.2f
        /** Per chi si tuffa: 0 scende, sopra zero prende la mira, sotto zero è in picchiata. */
        var aim = 0f
        val boss get() = kind == Kind.BOSS
        val twins get() = kind == Kind.TWINS
        /** L'ombrello si chiude a intervalli regolari: è allora che si può consolarlo. */
        val shut get() = kind == Kind.COVER && age % 3.1f < 1.7f
    }
    class Shot(var x: Float, var y: Float, var vx: Float, var vy: Float) { var pass = 0; var last: Foe? = null; var near = false }
    class Bonus(val kind: Gift, val x: Float, var y: Float)

    val foes = ArrayList<Foe>(); val hearts = ArrayList<Shot>(); val drops = ArrayList<Shot>(); val gifts = ArrayList<Bonus>(); val perks = HashMap<Perk, Int>()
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
    /** L'abbraccione si carica facendo pace e sfiorando le lacrime: a 1 è pronto. */
    var charge = 0f; private set
    var choosing = false; private set
    var offers = emptyList<Perk>(); private set
    /** Conteggi della partita, per le missioni. */
    var calmed = 0; private set
    var grazes = 0; private set
    var bosses = 0; private set
    var hugs = 0; private set
    var longest = 0; private set
    var time = 0f; private set
    private var fire = 0f; private var pause = .8f; private var turn = 0f; private var angry = false; private var mates = 0f
    fun has(p: Perk) = perks[p] ?: 0
    val line get() = tall - .2f
    val over get() = lives <= 0
    val body get() = .068f - .012f * has(Perk.SMALL)
    /** Ogni 8 batuffoli felici di fila i punti aumentano, fino a x4. */
    val bonus get() = 1 + minOf(streak / 8, 3)
    fun buddy(i: Int, pip: Float) = pip + (if (i == 0) -1 else 1) * .15f

    private fun next(out: ArrayList<Event>) {
        wave++; angry = false; if (has(Perk.SHELL) > 0 && wave % 2 == 1) bubble = true
        if (wave % 5 == 0) { foes += Foe(Kind.BOSS, .2f, 3, ((30 + wave * 6) * growth()).toInt(), .5f, .24f, -.25f, .3f); out += Event.BOSS; return }
        val w = WAVES[(wave - 1) % WAVES.size]; val speed = (.13f + wave * .005f).coerceAtMost(.34f); val color = wave % 3; val tough = wave / 5; val hard = growth()
        for ((r, row) in w.rows.withIndex()) for ((i, ch) in row.withIndex()) {
            val at = .11f + i * .13f; val y = -.1f - r * .17f
            fun add(k: Kind, size: Float, tone: Int, hp: Int, go: Float = speed) { foes += Foe(k, size, tone, (hp * hard).toInt(), at, w.sway, y, go) }
            when (ch) { 'p' -> add(Kind.PLAIN, .062f, color, 1 + tough / 2); 'd' -> add(Kind.DIVER, .064f, (color + 1) % 3, 2 + tough); 'a' -> add(Kind.AIMER, .066f, (color + 2) % 3, 3 + tough); 'c' -> add(Kind.COVER, .07f, color, 3 + tough); 't' -> add(Kind.TWINS, .092f, color, 5 + tough * 2, speed * .85f); 'B' -> add(Kind.BIG, .115f, (color + 1) % 3, 11 + tough * 4, speed * .7f) }
        }
        out += Event.WAVE
    }

    /** Dopo la decima ondata la resistenza cresce più in fretta dei potenziamenti: ogni partita ha una fine. */
    private fun growth() = Math.pow(1.075, maxOf(0, wave - 10).toDouble()).toFloat()

    private fun calm(f: Foe, out: ArrayList<Event>) {
        f.happy = 0f; streak++; calmed++; longest = maxOf(longest, streak); score += bonus * if (f.boss) 300 + wave * 20 else when (f.kind) { Kind.PLAIN -> 10; Kind.BIG -> 40; else -> 20 }; mark(f.x, f.y); out += Event.CALMED; charge = min(1f, charge + (if (f.boss) .5f else .035f) * (1 + .5f * has(Perk.HUG)))
        if (f.boss) { bosses++; drops.clear(); gifts += Bonus(if (lives < 3) Gift.HEART else Gift.BUBBLE, f.x - .1f, f.y); gifts += Bonus(Gift.TRIPLE, f.x + .1f, f.y); foes.filter { it.happy < 0 && it !== f }.forEach { it.happy = 0f } }
        // I gemelli dormivano abbracciati: consolato il grande, ne spuntano due piccoli.
        else if (f.twins) for (s in -1..1 step 2) foes += Foe(Kind.PLAIN, .056f, (f.color + 1) % 3, 1 + wave / 10, (f.x + s * .09f).coerceIn(.1f, .9f), .05f, f.y, f.speed * 1.15f)
        else if (rnd.nextFloat() < if (f.kind == Kind.BIG) .8f else .05f) gifts += Bonus(Gift.entries[rnd.nextInt(if (lives < 3) 4 else 3)], f.x, f.y)
    }

    /** Un abbraccio grande come lo schermo: asciuga le lacrime e consola chi c'è. */
    fun hug(): List<Event> {
        if (over || charge < 1f) return emptyList()
        charge = 0f; hugs++; drops.clear(); safe = maxOf(safe, 1f); val out = arrayListOf(Event.HUG)
        for (f in foes.filter { it.happy < 0 && it.y > -it.size }) { f.hp -= if (f.boss) 16 + wave else 8; f.hit = 0f; if (f.hp <= 0) calm(f, out) }
        return out
    }
    fun pick(p: Perk) { if (!choosing || p !in offers) return; choosing = false; pause = .5f; if (p == Perk.HEART) lives = min(3, lives + 1) else perks[p] = has(p) + 1 }

    private fun mark(x: Float, y: Float) { atX = x; atY = y }

    fun step(dt: Float, pip: Float): List<Event> {
        if (over || choosing) return emptyList()
        val out = ArrayList<Event>(); time += dt
        triple = maxOf(0f, triple - dt); fast = maxOf(0f, fast - dt); safe = maxOf(0f, safe - dt)
        if (foes.isEmpty() && gifts.isEmpty()) {
            val due = wave > 0 && pause > .9f && (wave % 5 == 1 || wave % 5 == 3 || wave % 5 == 0)
            if (due) { pause = .85f; drops.clear(); offers = pool.filter { has(it) < it.max && (it != Perk.HEART || lives < 3) }.shuffled(rnd).take(3); if (offers.isNotEmpty()) { choosing = true; out += Event.CHOOSE; return out } }
            pause -= dt; if (pause <= 0f) { pause = 1f; next(out) }
        }
        shoot(dt, pip); fly(dt); for (f in foes.toList()) move(f, dt, pip, out)
        land(out)
        foes.removeAll { it.happy > 1.3f }
        // Chi scappa in fondo rientra dall'alto, più veloce: l'ondata va finita.
        for (f in foes) if (f.happy < 0 && f.y > tall + f.size) { f.y = -.12f; f.home = f.x; f.aim = 0f; f.age = 0f; f.speed = min(.5f, f.speed * 1.25f); streak = 0 }
        val falling = gifts.iterator()
        while (falling.hasNext()) {
            val g = falling.next(); g.y += dt * .5f
            if (abs(g.x - pip) < .15f && abs(g.y - line) < .13f) {
                falling.remove(); mark(g.x, line - .1f); out += Event.GIFT; score += 5
                when (g.kind) { Gift.TRIPLE -> triple = 9f; Gift.FAST -> fast = 9f; Gift.BUBBLE -> bubble = true; Gift.HEART -> lives = minOf(3, lives + 1) }
            } else if (g.y > tall + .1f) falling.remove()
        }
        suffer(pip, out)
        return out
    }

    private fun shoot(dt: Float, pip: Float) {
        fire -= dt; mates -= dt; if (foes.none { it.happy < 0 && it.y > -.1f }) return
        if (fire <= 0f) {
            fire = .24f * (1f - .13f * has(Perk.RATE)) * if (fast > 0) .6f else 1f; val fan = has(Perk.FAN) + if (triple > 0) 1 else 0
            fun shot(x: Float, vx: Float) { hearts += Shot(x, line - .11f, vx, -1.7f).also { it.pass = has(Perk.PIERCE) } }
            shot(pip, 0f); for (k in 1..fan) for (s in intArrayOf(-1, 1)) shot(pip + s * .03f * k, s * .2f * k)
        }
        if (mates <= 0f) { mates = .55f; for (i in 0 until has(Perk.BUDDY)) hearts += Shot(buddy(i, pip), line - .03f, 0f, -1.5f) }
    }
    private fun fly(dt: Float) {
        val seek = has(Perk.SEEK)
        for (h in hearts) { if (seek > 0) foes.filter { it.happy < 0 && it !== h.last && it.y < h.y && it.y > -.05f && abs(it.x - h.x) < .22f }.minByOrNull { h.y - it.y }?.let { h.vx += ((it.x - h.x) * 5f - h.vx) * min(1f, dt * 3f * seek) }; h.x += h.vx * dt; h.y += h.vy * dt }
        val slow = 1f - .15f * has(Perk.SLOW); for (d in drops) { d.x += d.vx * dt * slow; d.y += d.vy * dt * slow }
        for (list in listOf(hearts, drops)) list.removeAll { it.y < -.1f || it.y > tall + .1f || it.x < -.1f || it.x > 1.1f }
    }
    private fun throwAt(f: Foe, a: Float, v: Float) { drops += Shot(f.x + cos(a) * f.size * .6f, f.y + sin(a) * f.size * .6f, cos(a) * v, sin(a) * v) }

    private fun move(f: Foe, dt: Float, pip: Float, out: ArrayList<Event>) {
        f.age += dt; f.hit += dt
        if (f.happy >= 0) { f.happy += dt; f.y -= dt * .35f; return }
        if (f.boss) { f.y = min(f.y + f.speed * dt, .46f); f.x = (f.home + sin(f.age * if (angry) 1.3f else .9f) * f.sway).coerceIn(f.size, 1 - f.size); f.wait -= dt; if (f.wait <= 0 && f.y > .2f) boss(f, pip, out); return }
        if (f.kind == Kind.DIVER && (f.aim != 0f || f.y > tall * .16f && f.y < tall * .5f && f.age > 1.5f)) {
            // Si ferma e trema: è il segnale per spostarsi. Poi va dritto dove Pip era.
            if (f.aim == 0f) { f.aim = .75f; mark(f.x, f.y); out += Event.DIVE }
            if (f.aim > 0) { f.aim -= dt; if (f.aim <= 0) { f.aim = -1f; f.home = pip - f.x } } else { f.y += dt * (1.15f + wave * .01f); f.x = (f.x + f.home * dt * .8f).coerceIn(f.size, 1 - f.size) }
            return
        }
        f.y += f.speed * dt * if (f.y < .1f) 2.2f else 1f; f.x = (f.home + sin(f.age * 1.5f) * f.sway).coerceIn(f.size, 1 - f.size); f.wait -= dt
        // Vicino a Pip non lanciano: ci deve essere sempre il tempo di spostarsi.
        if (f.wait > 0f || f.y < 0f || f.y > tall * .5f) return
        val v = (.46f + wave * .015f).coerceAtMost(1.15f)
        when (f.kind) {
            Kind.AIMER -> { f.wait = 2.2f - min(1.3f, wave * .045f); throwAt(f, atan2(line - f.y, pip - f.x), v * 1.05f) }
            Kind.BIG -> { f.wait = 2.4f; for (i in -1..1) throwAt(f, PI.toFloat() / 2 + i * .35f, v) }
            Kind.COVER -> { f.wait = .5f; if (!f.shut) { f.wait = 1.4f; throwAt(f, PI.toFloat() / 2, v) } }
            else -> { f.wait = .9f + rnd.nextFloat() * 1.4f; if (rnd.nextFloat() < (.14f + wave * .014f).coerceAtMost(.6f)) throwAt(f, PI.toFloat() / 2, v) }
        }
    }

    /** Tre capi che si alternano; sotto metà vita cambiano ritmo. */
    private fun boss(f: Foe, pip: Float, out: ArrayList<Event>) {
        val mad = f.hp * 2 < f.hp0; if (mad && !angry) { angry = true; mark(f.x, f.y); out += Event.ANGRY; f.wait = 1f; return }
        val v = (.42f + wave * .009f).coerceAtMost(.85f); val down = PI.toFloat() / 2
        when (wave / 5 % 3) {
            // La nuvola: ventagli con un varco, che da arrabbiata si sfalsano.
            1 -> { turn = 1 - turn; f.wait = if (mad) 1.05f else 1.5f; val n = if (mad) 3 else 2; for (i in -n..n) throwAt(f, down + (i + if (mad) turn * .5f - .25f else 0f) * .33f, v) }
            // La girandola: una spirale da percorrere.
            2 -> { turn += if (mad) .41f else .5f; f.wait = if (mad) .2f else .3f; for (k in 0 until if (mad) 3 else 2) throwAt(f, turn + k * 2 * PI.toFloat() / if (mad) 3 else 2, v * .8f) }
            // La chioccia: chiama i piccoli e intanto mira a Pip.
            else -> { f.wait = if (mad) 1.5f else 2f; val a = atan2(line - f.y, pip - f.x); for (i in -1..1) throwAt(f, a + i * .16f, v * 1.15f); if (foes.count { it.happy < 0 } < if (mad) 5 else 3) for (s in -1..1 step 2) foes += Foe(if (mad) Kind.DIVER else Kind.PLAIN, .06f, (wave + s + 3) % 3, 2, (f.x + s * .28f).coerceIn(.1f, .9f), .06f, f.y - .1f, .2f) }
        }
    }

    private fun land(out: ArrayList<Event>) {
        val flying = hearts.iterator(); val force = 1 + has(Perk.LOVE)
        while (flying.hasNext()) {
            val h = flying.next(); val f = foes.firstOrNull { it.happy < 0 && it !== h.last && it.y > -it.size && hypot(it.x - h.x, it.y - h.y) < it.size + .02f + .004f * force } ?: continue
            if (f.shut && h.y > f.y) { flying.remove(); mark(h.x, h.y); if (out.lastOrNull() != Event.BLOCK) out += Event.BLOCK; continue }
            h.last = f; if (h.pass-- <= 0) flying.remove(); f.hp -= force; f.hit = 0f
            if (f.hp > 0) { mark(f.x, f.y); if (out.lastOrNull() != Event.SOFT) out += Event.SOFT } else calm(f, out)
        }
    }

    private fun suffer(pip: Float, out: ArrayList<Event>) {
        // Sfiorare una lacrima è un rischio che paga: carica l'abbraccione.
        for (d in drops) if (!d.near && safe <= 0 && abs(d.y - line) < .05f && abs(d.x - pip) in body + .02f..body + .1f) { d.near = true; grazes++; score += 5 * bonus; charge = min(1f, charge + .05f * (1 + .5f * has(Perk.HUG))); mark(d.x, d.y); out += Event.GRAZE }
        if (safe > 0f) return
        val drop = drops.firstOrNull { hypot(it.x - pip, it.y - line) < body + .015f }; val foe = foes.firstOrNull { it.happy < 0 && hypot(it.x - pip, it.y - line) < it.size + body }
        if (drop == null && foe == null) return
        drops.remove(drop); safe = 1.6f; mark(pip, line - .1f)
        if (bubble) { bubble = false; out += Event.POP } else { lives--; streak = 0; out += if (over) Event.OVER else Event.OUCH }
    }

    private class Wave(val sway: Float, vararg val rows: String)
    private companion object {
        /** Le ondate, sette posti per riga: la prima riga arriva per prima. Ogni cinque c'è un capo, quindi la quinta non si usa. */
        val WAVES = listOf(
            Wave(.05f, "p.p.p.p", ".p.p.p."), Wave(.10f, "..ppp..", ".p...p.", "p.....p"), Wave(.04f, "p..d..p", ".p...p.", "d.....d"), Wave(.06f, "pp...pp", "...a...", "pp...pp"), Wave(0f, ""),
            Wave(.05f, "..c.c..", "p.....p", "..p.p.."), Wave(.09f, "p.t.t.p", "...p..."), Wave(.05f, "d..p..d", ".a...a.", "p..p..p"), Wave(.03f, "...B...", "pp...pp", "c.....c"), Wave(0f, ""),
            Wave(.08f, "d.d.d.d", "..p.p..", "a.....a"), Wave(.04f, "c.c.c.c", ".a...a."), Wave(.10f, "t..B..t", "p.p.p.p"), Wave(.05f, "ppppppp", "d.a.a.d", "..c.c.."), Wave(0f, ""),
            Wave(.07f, ".B...B.", "...a...", "d.....d"), Wave(.05f, "c.d.d.c", "a.t.t.a"), Wave(.12f, "p.p.p.p", "d.d.d.d", "p.p.p.p", "...B..."), Wave(.04f, "c..B..c", "a.a.a.a", "d.t.t.d"), Wave(0f, ""))
    }
}

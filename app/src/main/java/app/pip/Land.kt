package app.pip

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Regole di "Paese Morbido", il gioco a piattaforme. Le misure sono in caselle; y cresce verso il basso.
 * Quattro mondi da otto livelli. Ogni mondo ha una sua meccanica: prima la si prova al sicuro, poi la si sviluppa, infine la si combina con il resto.
 * I livelli uniscono pezzi disegnati a mano e dipendono solo dal numero; dopo l'ultimo mondo si continua mescolando tutto.
 *
 * Legenda: # terreno, b cuscino, ? regalo con fragole, ! regalo con bolla, = nuvola (si sale da sotto), T trampolino,
 * ^ spine, c biscotto che si sbriciola, i ghiaccio, u corrente che solleva, S medaglia, o fragola, * stella, g batuffolo, r riccio, f batuffolo volante, M nuvola mobile, F arrivo.
 */
class Land private constructor(val level: Int, val grid: Array<CharArray>, val foes: ArrayList<Foe>, val movers: List<Mover>, val goal: Float, private val spots: List<Int>) {
    enum class Event { BERRY, STAR, GIFT, BUBBLE, SPRING, STOMP, FLIP, MEDAL, CRUMB, POP, OUCH, FALL, HEAL, DONE, OVER }
    enum class Kind { PUFF, HOG, FLY }
    data class Foe(val kind: Kind, var x: Float, var y: Float, val y0: Float, var dir: Float = -1f, var age: Float = 0f, var happy: Float = -1f)
    data class Mover(val x0: Float, val y: Float, var x: Float = x0)

    val width = grid[0].size
    var x = 1.5f; private set
    /** Altezza dei piedi. */
    var y = FLOOR; private set
    var vx = 0f; private set
    var vy = 0f; private set
    var ground = true; private set
    var time = 0f; private set
    var score = 0; private set
    var berries = 0; private set
    var lives = 3; private set
    var bubble = false; private set
    var star = 0f; private set
    var safe = 0f; private set
    var done = false; private set
    var bumpX = -1; private set; var bumpY = -1; private set; var bumpAge = 9f; private set
    var springX = -1; private set; var springAge = 9f; private set
    val over get() = lives <= 0
    /** Fragole del livello e quante ne sono state prese: servono per le stelline finali. */
    val treats = grid.sumOf { r -> r.count { it == 'o' } + 3 * r.count { it == '?' } }
    var got = 0; private set
    var hits = 0; private set
    /** Medaglie nascoste: quante ce ne sono e quali sono state prese, in ordine da sinistra. */
    val hidden = spots.size
    var medals = 0; private set
    fun medal(i: Int) = medals shr i and 1 == 1
    /** Una stellina per l'arrivo, una per le tre medaglie, una per chi non perde cuori. */
    val stars get() = 1 + (if (Integer.bitCount(medals) == hidden) 1 else 0) + (if (hits == 0) 1 else 0)
    /** Biscotti calpestati: colonna, riga e tempo passato. */
    class Crumb(val x: Int, val y: Int, var age: Float = 0f)
    val crumbs = ArrayList<Crumb>()
    /** La capriola: un secondo salto in aria, che torna disponibile toccando terra. */
    var flip = true; private set
    var flipAge = 9f; private set
    val gathered get() = if (treats == 0) 1f else got / treats.toFloat()
    private var coyote = 0f; private var wish = 0f; private var held = false; private var sprung = false
    private var home = 1.5f; private var combo = 0

    fun solid(cx: Int, cy: Int) = cx < 0 || cy in 0 until H && cx < width && grid[cy][cx] in "#b?!xi"
    private fun cell(cx: Int, cy: Int) = if (cx in 0 until width && cy in 0 until H) grid[cy][cx] else '.'

    /** Fa avanzare il mondo; [go] va da -1 a 1, [jump] è il tasto tenuto premuto. */
    fun step(dt: Float, go: Float, jump: Boolean): List<Event> {
        val out = ArrayList<Event>(2)
        // Passi brevi, così a qualunque frequenza dello schermo non si attraversano i muri.
        val n = maxOf(1, Math.ceil(dt * 120.0 - .01).toInt())
        repeat(n) { if (!over && !done) tick(dt / n, go, jump, out) }
        return out
    }

    private fun tick(dt: Float, go: Float, jump: Boolean, out: ArrayList<Event>) {
        time += dt; bumpAge += dt; springAge += dt; flipAge += dt; crumble(dt, out); safe = maxOf(0f, safe - dt); star = maxOf(0f, star - dt)
        if (jump && !held) wish = .13f
        held = jump
        val want = go * SPEED; val slip = ground && cell(floor(x).toInt(), floor(y + .1f).toInt()) == 'i'; val push = (if (slip) 9f else if (ground) 42f else 30f) * dt
        vx += (want - vx).coerceIn(-push, push)

        // Un attimo di tolleranza dopo il bordo e prima di toccare terra: il salto risponde sempre.
        coyote = if (ground) .1f else coyote - dt; wish -= dt
        if (wish > 0 && coyote > 0) { vy = -JUMP; wish = 0f; coyote = 0f; ground = false; sprung = false }
        // In aria: capriola, a meno che il terreno sia così vicino che si voleva solo saltare appena atterrati.
        else if (wish > 0 && !ground && flip && !(vy > 0 && (floor(x - HALF).toInt()..floor(x + HALF).toInt()).any { c -> val under = floor(y + .7f).toInt(); solid(c, under) || cell(c, under) in "=c" })) { vy = -JUMP * .82f; wish = 0f; flip = false; flipAge = 0f; sprung = false; out += Event.FLIP }
        if (cell(floor(x).toInt(), floor(y - .4f).toInt()) == 'u') { vy = maxOf(vy - 74f * dt, -6.8f); flip = true; if (vy < 0) sprung = true }
        vy = minOf(vy + (if (vy < 0 && !held && !sprung) GRAVITY * 2.1f else GRAVITY) * dt, 17f)

        var ride = 0f
        for (m in movers) { val before = m.x; m.x = m.x0 + sin(time * 1.1f) * 1.5f; if (ground && abs(y - m.y) < .01f && abs(x - m.x) < 1f + HALF) ride = m.x - before }

        // Orizzontale
        var nx = x + vx * dt + ride
        val rows = floor(y - TALL + .02f).toInt()..floor(y - .02f).toInt()
        val right = floor(nx + HALF).toInt(); val left = floor(nx - HALF).toInt()
        if (nx > x && rows.any { solid(right, it) }) { nx = maxOf(x, right - HALF - .001f); vx = 0f }
        else if (nx < x && rows.any { solid(left, it) }) { nx = minOf(x, left + 1 + HALF + .001f); vx = 0f }
        x = nx.coerceAtLeast(HALF)

        // Verticale
        val old = y; var ny = y + vy * dt; ground = false
        val cols = floor(x - HALF + .02f).toInt()..floor(x + HALF - .02f).toInt()
        if (vy >= 0) {
            val row = floor(ny).toInt()
            val top = row.toFloat()
            if (cols.any { solid(it, row) } && old <= top + .3f || old <= top + .001f && cols.any { cell(it, row) in "=c" }) { ny = top; land(); for (k in cols) if (cell(k, row) == 'c' && crumbs.none { q -> q.x == k && q.y == row }) { crumbs += Crumb(k, row); out += Event.CRUMB } }
            for (m in movers) if (old <= m.y + .001f && ny >= m.y && abs(x - m.x) < 1f + HALF - .05f) { ny = m.y; land() }
        } else {
            val row = floor(ny - TALL).toInt()
            val hit = cols.filter { solid(it, row) }.minByOrNull { abs(it + .5f - x) }
            if (hit != null) { ny = row + 1 + TALL + .001f; vy = 1f; bump(hit, row, out) }
        }
        y = ny
        touch(out); meet(dt, out)
        if (y > H + 1.2f && !over) {
            lives--; combo = 0; hits++
            if (over) out += Event.OVER else { out += Event.FALL; x = home; y = FLOOR; vx = 0f; vy = 0f; flip = true; safe = 2.2f; bubble = false }
        }
        // Si riparte dall'inizio dell'ultimo pezzo raggiunto, che è sempre terreno sicuro.
        val piece = floor(x / PIECE) * PIECE + .5f
        if (ground && y == FLOOR && piece > home) home = piece
        if (x >= goal && !done) { done = true; score += 200 + lives * 100; out += Event.DONE }
    }

    private fun land() { vy = 0f; ground = true; sprung = false; combo = 0; flip = true }

    /** Il biscotto regge mezzo secondo, poi cade; dopo un po' torna, se non c'è nessuno al suo posto. */
    private fun crumble(dt: Float, out: ArrayList<Event>) {
        for (q in crumbs) { q.age += dt; if (q.age >= HOLD && grid[q.y][q.x] == 'c') grid[q.y][q.x] = '.'
            if (q.age > 3f && (abs(x - q.x - .5f) > .5f + HALF || y < q.y || y - TALL > q.y + 1)) { grid[q.y][q.x] = 'c'; q.age = -1f } }
        crumbs.removeAll { it.age < 0 }
    }

    private fun bump(cx: Int, cy: Int, out: ArrayList<Event>) {
        bumpX = cx; bumpY = cy; bumpAge = 0f
        when (grid[cy][cx]) {
            '?' -> { grid[cy][cx] = 'x'; berries(3); out += Event.GIFT }
            '!' -> { grid[cy][cx] = 'x'; if (lives < 3) { lives++; out += Event.HEAL } else { bubble = true; out += Event.BUBBLE } }
        }
        // Chi passeggia sopra il blocco colpito viene coccolato dal contraccolpo.
        foes.filter { it.happy < 0 && abs(it.x - cx - .5f) < .8f && abs(it.y - cy) < .1f }.forEach { calm(it, out) }
    }

    private fun berries(n: Int) { berries += n; got += n; score += n * 10 }

    private fun touch(out: ArrayList<Event>) {
        for (cy in floor(y - TALL).toInt()..floor(y - .01f).toInt()) for (cx in floor(x - HALF).toInt()..floor(x + HALF).toInt()) when (cell(cx, cy)) {
            'o' -> { grid[cy][cx] = '.'; berries(1); out += Event.BERRY }
            '*' -> { grid[cy][cx] = '.'; star = 7f; score += 50; out += Event.STAR }
            'S' -> { grid[cy][cx] = '.'; medals = medals or (1 shl spots.indexOf(cx)); score += 100; out += Event.MEDAL }
            'T' -> if (vy >= 0 && abs(x - cx - .5f) < .6f && y > cy + .5f) { vy = -SPRING; ground = false; sprung = true; flip = true; coyote = 0f; springX = cx; springAge = 0f; out += Event.SPRING }
            '^' -> if (abs(x - cx - .5f) < .55f && y > cy + .45f) hurt(out)
        }
    }

    private fun calm(f: Foe, out: ArrayList<Event>) { f.happy = 0f; combo++; score += 50 * minOf(combo, 8); out += Event.STOMP }

    private fun meet(dt: Float, out: ArrayList<Event>) {
        for (f in foes) {
            if (f.happy >= 0) { f.happy += dt; f.y -= dt * 1.6f; continue }
            // Si muovono solo quando stanno per entrare nello schermo.
            if (abs(f.x - x) > 12f) continue
            f.age += dt
            if (f.kind == Kind.FLY) f.y = f.y0 + sin(f.age * 2f) * .9f
            else {
                val nx = f.x + f.dir * dt * if (f.kind == Kind.HOG) .8f else 1.2f
                val ahead = floor(nx + f.dir * .4f).toInt(); val row = f.y.toInt()
                if (solid(ahead, row - 1) || cell(ahead, row - 1) in "^T" || !solid(ahead, row) && cell(ahead, row) !in "=c") f.dir = -f.dir else f.x = nx
            }
            if (abs(f.x - x) > .66f || y < f.y - .78f || y - TALL > f.y - .1f) continue
            when {
                star > 0 -> calm(f, out)
                f.kind != Kind.HOG && vy > 0 && y < f.y - .3f -> { calm(f, out); vy = if (held) -13f else -9f; sprung = true; flip = true }
                else -> hurt(out)
            }
        }
        foes.removeAll { it.happy > 1.2f }
    }

    private fun hurt(out: ArrayList<Event>) {
        if (safe > 0 || star > 0 || over) return
        safe = 1.8f
        if (bubble) { bubble = false; out += Event.POP; return }
        lives--; hits++; combo = 0; vy = -8f; ground = false; out += if (over) Event.OVER else Event.OUCH
    }

    /** I punti passano al livello dopo; i cuori ripartono da tre. */
    fun next() = make(level + 1).also { it.score = score; it.bubble = bubble; it.berries = berries }

    /** Copia indipendente: serve al giocatore automatico che prova i livelli. */
    fun copy(): Land = Land(level, Array(H) { grid[it].copyOf() }, ArrayList(foes.map { it.copy() }), movers.map { it.copy() }, goal, spots).also {
        it.x = x; it.y = y; it.vx = vx; it.vy = vy; it.ground = ground; it.time = time; it.score = score; it.berries = berries; it.lives = lives; it.bubble = bubble; it.star = star; it.safe = safe
        it.coyote = coyote; it.wish = wish; it.held = held; it.sprung = sprung; it.got = got; it.hits = hits; it.home = home; it.combo = combo; it.done = done; it.medals = medals; it.flip = flip; it.flipAge = flipAge; crumbs.forEach { q -> it.crumbs += Crumb(q.x, q.y, q.age) }
    }

    companion object {
        const val H = 10; const val FLOOR = 8f; const val HALF = .36f; const val TALL = .84f; private const val PIECE = 8; const val HOLD = .5f
        const val SPEED = 5.4f; private const val GRAVITY = 36f; private const val JUMP = 15.4f; private const val SPRING = 21.5f
        const val WORLDS = 4; const val WORLD = 8; const val COUNT = WORLDS * WORLD
        /** Mondo di un livello, da 0; oltre l'ultimo si continua a girare. */
        fun world(level: Int) = if (level <= COUNT) (level - 1) / WORLD else (level - 1) % WORLDS

        private const val G = "########"; private const val I = "iiiiiiii"
        // Ogni pezzo è largo 8 e comincia e finisce sul terreno; le righe mancanti in alto sono cielo.
        private val easy = listOf(
            listOf("...oo...", "..o..o..", "........", G, G),
            listOf("...oo...", "..o..o..", "........", "###..###", "###..###"),
            listOf("..b?b...", "........", "........", "......g.", G, G),
            listOf(".....o..", "....##..", "..####..", G, G),
            listOf("...oo...", "...==...", "........", "........", "...g....", G, G),
            listOf("..oooo..", "........", "........", "..g..g..", G, G))
        private val medium = listOf(
            listOf("...oo...", "........", "........", "...==...", "##....##", "##....##"),
            listOf("..ooo*..", "..====..", "........", "........", "........", ".T......", G, G),
            listOf("...oo...", "........", "........", "...^^...", G, G),
            listOf("...oo...", "........", "...##...", "#..##..#", "#..##..#"),
            listOf("....f...", "........", "........", "###..###", "###..###"),
            listOf("..oo.oo.", "..==.==.", "........", "........", "....g.g.", G, G),
            listOf("...oo...", "..o..o..", "........", "........", "#......#", "#......#"),
            listOf("..?.?...", "........", "........", ".....r..", G, G))
        private val hard = listOf(
            listOf("...oo...", "...==...", "........", "........", "..^..^..", G, G),
            listOf("..b?bb..", "........", "........", "...r..g.", G, G),
            listOf("...f....", "........", "........", "...##...", "##.##.##", "##.##.##"),
            listOf("......o.", ".....==.", "..==....", "........", "#......#", "#......#"),
            listOf("..o..o..", "........", "..f..f..", "........", "#......#", "#......#"),
            listOf("....oo..", "...###..", "...###..", "..^###^.", G, G),
            listOf(".....oo.", ".....##.", "..##.##.", "..##.##.", "#.##.###", "#.##.###"))
        /** La meccanica di ogni mondo, in tre passi: al sicuro, sviluppata, combinata. */
        private val craft = listOf(
            listOf(easy, medium, hard),
            listOf( // Colline di Zucchero: biscotti che si sbriciolano e nuvole che si spostano
                listOf(listOf("..oooo..", "..cccc..", "........", "........", G, G), listOf("..oooo..", "........", ".cccccc.", "#......#", "#......#")),
                listOf(listOf("...oo...", "........", ".cc..cc.", "#......#", "#......#"), listOf("...oo...", "........", "...M....", "#......#", "#......#"), listOf("....oo..", "....cc..", "..cc....", "........", "#......#", "#......#")),
                listOf(listOf("....f...", "........", ".cc.cc..", "#......#", "#......#"), listOf(".....oo.", ".....cc.", "...cc...", ".cc.....", "#......#", "#......#"), listOf("...oo...", "c......c", "...M....", "........", "........"), listOf("..cc.cc.", "........", "..^..^..", "#.####.#", "#.####.#"))),
            listOf( // Notte di Lana: correnti d'aria e batuffoli volanti
                listOf(listOf("...oo...", "...oo...", "..uuu...", "..uuu...", "#.uuu.##", "#.uuu.##"), listOf(".....oo.", "....###.", "..uu###.", "..uu###.", "..uu###.", "..uu###.", G, G)),
                listOf(listOf("...o....", "...o....", "..uuu...", "..uuu.f.", "..uuu...", "#.uuu..#", "#.uuu..#"), listOf(".oo..oo.", ".uu..uu.", ".uu..uu.", ".uu..uu.", "#uu..uu#", "#uu..uu#")),
                listOf(listOf("......o.", ".uu..==.", ".uu.....", ".uu..f..", ".uu.....", "#uu....#", "#uu....#"), listOf("...##...", "...##...", ".uu##uu.", ".uu##uu.", ".uu^^uu.", "#uu##uu#", "#uu##uu#"), listOf("...f....", ".uu..uu.", ".uu..uu.", "........", "#......#", "#......#"))),
            listOf( // Neve di Panna: ghiaccio, spine e ricci
                listOf(listOf("..oooo..", "........", I, G), listOf("...oo...", "........", "iii..iii", "iii..iii")),
                listOf(listOf("...oo...", "........", "....^...", I, G), listOf("..?.b...", "........", "........", "....r...", I, G), listOf("...oo...", "........", "........", "ii....ii", "ii....ii")),
                listOf(listOf("...oo...", "........", "..^..^..", I, G), listOf("....f...", "...ii...", "........", "ii....ii", "ii....ii"), listOf("..o..o..", "........", "..ii.ii.", "i.ii.ii.", "i.ii.ii#"), listOf("...oo...", "...M....", "........", "i......i", "i......i"))))
        /** Pezzi con una medaglia: le prime tre righe valgono ovunque, le altre solo nel loro mondo. */
        private val prizes = listOf(
            listOf("...S....", "........", "........", "........", "...==...", "........", "........", G, G),
            listOf("....S...", "........", "........", "........", "........", ".T......", G, G),
            listOf("...S....", "..b.b...", "........", "........", G, G),
            listOf("....o...", "........", "###..###", "###.S###"),
            listOf("......S.", "........", "...##...", "..^##^..", G, G))
        private val gems = listOf(
            listOf(listOf(".....S..", "........", "........", ".b.b....", "........", "........", G, G)),
            listOf(listOf("......S.", "........", ".....cc.", "...cc...", ".cc.....", "#......#", "#......#"), listOf("....S...", "........", "........", "...M....", "#......#", "#......#")),
            listOf(listOf("...S....", "........", "..uuu...", "..uuu...", "..uuu...", "#.uuu.##", "#.uuu.##"), listOf(".....S..", ".uu.....", ".uu.....", ".uu.....", "#uu....#", "#uu....#")),
            listOf(listOf(".....S..", "........", "...^....", I, G), listOf("...S....", "........", "........", "........", "ii....ii", "ii....ii")))
        private val start = listOf("....o...", "........", G, G)
        private val treat = listOf("...!....", "........", "........", "........", G, G)
        private val end = listOf(".....F..", G, G)

        /** Tutti i pezzi, per provarli uno a uno. */
        val pieces get() = (easy + medium + hard + craft.drop(1).flatten().flatten() + prizes + gems.flatten()).distinct()

        fun make(level: Int): Land {
            val rnd = Random(level * 7919L); val world = world(level); val step = if (level <= COUNT) (level - 1) % WORLD else WORLD - 1; val size = 9 + step / 2 + world
            val list = arrayListOf(start); var last: List<String>? = null; val medals = (prizes + gems[world] + gems[world]).shuffled(rnd).distinct().take(3)
            for (i in 0 until size) {
                if (i == size / 2) list += treat
                // Le medaglie stanno una per terzo di livello.
                if (i % (size / 3) == 1 && i / (size / 3) < 3) list += medals[i / (size / 3)]
                // Dentro al livello la difficoltà sale; i primi livelli del mondo restano sui primi due passi.
                val rise = i / size.toFloat() * 1.6f + step * .16f + rnd.nextFloat() * .7f - .2f; val tier = if (rise < .8f) 0 else if (rise < 1.75f || step == 0) 1 else 2
                val own = if (level > COUNT) craft[rnd.nextInt(WORLDS)][tier] else craft[world][tier]; val pool = if (i == 0 || rnd.nextFloat() < .62f) own else listOf(easy, medium, hard)[tier]
                val p = (pool.filter { it !== last }.ifEmpty { easy }).random(rnd); last = p; list += p
            }
            return of(level, list + listOf(end))
        }
        fun trial(piece: List<String>) = of(1, listOf(start, piece, end))
        private fun of(level: Int, list: List<List<String>>): Land {
            val rows = Array(H) { StringBuilder() }; for (p in list) rows.forEachIndexed { i, r -> r.append(p.getOrNull(i - (H - p.size)) ?: "........") }
            val grid = Array(H) { rows[it].toString().toCharArray() }
            val foes = ArrayList<Foe>(); val movers = ArrayList<Mover>(); var goal = 0f
            for (y in 0 until H) for (x in grid[y].indices) {
                val c = grid[y][x]; val mid = x + .5f
                when (c) {
                    'g' -> foes += Foe(Kind.PUFF, mid, y + 1f, y + 1f); 'r' -> foes += Foe(Kind.HOG, mid, y + 1f, y + 1f); 'f' -> foes += Foe(Kind.FLY, mid, y + 1f, y + 1f)
                    'M' -> movers += Mover(mid + .5f, y.toFloat()); 'F' -> goal = mid
                }
                if (c in "grfMF") grid[y][x] = '.'
            }
            return Land(level, grid, foes, movers, goal, grid[0].indices.filter { x -> grid.any { it[x] == 'S' } })
        }
    }
}

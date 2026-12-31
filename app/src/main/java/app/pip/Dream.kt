package app.pip

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Quello che Pip lancia. Con [Twist] e livello diventa ogni volta un giocattolo diverso. */
class Toy(val kind: Kind, val twist: Twist?, val level: Int) {
    enum class Kind(val title: Int, val how: Int, val rate: Float, val harm: Float, val speed: Float, val count: Int, val spread: Float, val size: Float, val life: Float, val push: Float) {
        PILLOW(R.string.toy_pillow, R.string.toy_pillow_how, 2.4f, 2.1f, 9f, 1, 0f, .5f, .24f, 4f), BUBBLES(R.string.toy_bubbles, R.string.toy_bubbles_how, 6f, .62f, 5.5f, 1, .14f, .2f, 1.5f, .3f),
        CRUMBS(R.string.toy_crumbs, R.string.toy_crumbs_how, 1.25f, .85f, 9f, 5, .3f, .16f, .55f, 1f), YARN(R.string.toy_yarn, R.string.toy_yarn_how, 1.5f, 2.1f, 7.5f, 1, 0f, .26f, 2.2f, 1f),
        KISS(R.string.toy_kiss, R.string.toy_kiss_how, .95f, 3.4f, 5.5f, 1, 0f, .3f, 1.8f, 2f), HORN(R.string.toy_horn, R.string.toy_horn_how, 1.1f, 1.9f, 6f, 3, .42f, .45f, .55f, 7f)
    }
    /** Il complemento del nome: "del gigante", "al caramello". */
    enum class Twist(val title: Int, val how: Int) { GIANT(R.string.tw_giant, R.string.tw_giant_how), SEEK(R.string.tw_seek, R.string.tw_seek_how), ECHO(R.string.tw_echo, R.string.tw_echo_how), STICKY(R.string.tw_sticky, R.string.tw_sticky_how),
        GRANNY(R.string.tw_granny, R.string.tw_granny_how), FIZZ(R.string.tw_fizz, R.string.tw_fizz_how), CHAIN(R.string.tw_chain, R.string.tw_chain_how), NAP(R.string.tw_nap, R.string.tw_nap_how) }
    val harm get() = kind.harm * (1 + .22f * (level - 1)) * if (twist == Twist.GIANT) 1.2f else 1f
    val rate get() = kind.rate * if (twist == Twist.FIZZ) 1.35f else 1f
    /** Un numero solo per confrontarli. */
    val power get() = (harm * rate * kind.count * (if (twist == Twist.ECHO) 1.5f else 1f) * 4).toInt()
    override fun toString() = "${kind.name},${twist?.name},$level"
    companion object {
        fun of(s: String) = s.split(',').let { Toy(Kind.valueOf(it[0]), Twist.entries.firstOrNull { t -> t.name == it[1] }, it[2].toInt()) }
        fun any(r: Random, level: Int, not: Kind? = null) = Toy(Kind.entries.filter { it != not }.random(r), Twist.entries.random(r), maxOf(1, level))
    }
}

/** Un piano del sogno: nasce tutto da un numero, quindi i piani non finiscono mai e non occupano spazio. */
class Floor(val depth: Int, seed: Long) {
    enum class Goal(val title: Int) { CALM(R.string.goal_calm), SOCKS(R.string.goal_socks), CLOCKS(R.string.goal_clocks), THIEF(R.string.goal_thief), BOSS(R.string.goal_boss) }
    /** Le stranezze: ogni piano può averne una. */
    enum class Odd(val title: Int, val how: Int) { PLAIN(0, 0), BREATH(R.string.odd_breath, R.string.odd_breath_how), MOON(R.string.odd_moon, R.string.odd_moon_how), PUDDING(R.string.odd_pudding, R.string.odd_pudding_how), DARK(R.string.odd_dark, R.string.odd_dark_how),
        PARTY(R.string.odd_party, R.string.odd_party_how), COOKIES(R.string.odd_cookies, R.string.odd_cookies_how), TINY(R.string.odd_tiny, R.string.odd_tiny_how) }
    class Room(val x: Int, val y: Int, val w: Int, val h: Int) { val cx get() = x + w / 2; val cy get() = y + h / 2 }

    val r = Random(seed * 1_000_003 + depth * 7919)
    val goal = if (depth % 5 == 0) Goal.BOSS else if (depth == 1) Goal.CALM else Goal.entries.filter { it != Goal.BOSS }.let { it[(depth + (seed and 3).toInt()) % it.size] }
    val odd = if (depth < 2 || depth % 5 == 0) Odd.PLAIN else if (r.nextFloat() < .3f) Odd.PLAIN else Odd.entries.drop(1).random(r)
    /** Arredo: cinque stoffe, e a ogni giro colori nuovi. */
    val cloth = (depth - 1) / 2 % 5; val hue = (cloth * 67 + 335 + (depth - 1) / 10 * 41) % 360f
    val n = if (goal == Goal.BOSS) 17 else min(15 + depth / 2 * 2, 27)
    /** 0 libero, 1 e 2 le due stoffe, 3 un cuscino che dorme. */
    val wall = ByteArray(n * n) { 1 }
    val rooms = ArrayList<Room>()
    init {
        if (goal == Goal.BOSS) { rooms += Room(7, 1, 3, 3); rooms += Room(3, 6, 11, 9) }
        else { var tries = 0; val want = min(4 + depth / 2, 9)
            while (rooms.size < want && tries++ < 300) { val w = r.nextInt(3, 6); val h = r.nextInt(3, 6); val a = Room(r.nextInt(1, n - w), r.nextInt(1, n - h), w, h)
                if (a.x + w < n && a.y + h < n && rooms.none { a.x <= it.x + it.w && it.x <= a.x + a.w && a.y <= it.y + it.h && it.y <= a.y + a.h }) rooms += a } }
        for (a in rooms) for (y in a.y until a.y + a.h) for (x in a.x until a.x + a.w) wall[y * n + x] = 0
        for (i in 1 until rooms.size) join(rooms[i - 1], rooms[i])
        if (rooms.size > 4) join(rooms[0], rooms.last())
        if (goal == Goal.BOSS) for ((x, y) in listOf(5 to 8, 11 to 8, 5 to 12, 11 to 12)) wall[y * n + x] = 2
        else for (a in rooms.drop(1)) if (a.w == 5 && a.h == 5 && r.nextBoolean()) wall[(a.cy) * n + a.cx] = 2
        for (i in wall.indices) if (wall[i] > 0) { val k = r.nextInt(100); if (k < 9) wall[i] = 3 else if (k < 34 || (i % n / 3 + i / n / 3) % 3 == 0) wall[i] = 2 }
    }
    private fun join(a: Room, b: Room) { val turn = r.nextBoolean()
        fun dig(x: Int, y: Int) { for (dx in 0..1) for (dy in 0..1) { val i = x + dx; val j = y + dy; if (i in 1 until n - 1 && j in 1 until n - 1) wall[j * n + i] = 0 } }
        for (x in min(a.cx, b.cx)..maxOf(a.cx, b.cx)) dig(x, if (turn) a.cy else b.cy); for (y in min(a.cy, b.cy)..maxOf(a.cy, b.cy)) dig(if (turn) b.cx else a.cx, y) }
    fun solid(x: Float, y: Float): Boolean { val i = x.toInt(); val j = y.toInt(); return x < 0 || y < 0 || i >= n || j >= n || wall[j * n + i] > 0 }
    /** Un punto libero di una stanza, lontano dai pilastri. */
    fun spot(a: Room): Pair<Float, Float> { repeat(20) { val x = a.x + r.nextInt(a.w); val y = a.y + r.nextInt(a.h); if (wall[y * n + x] == 0.toByte()) return x + .5f to y + .5f }; return a.x + .5f to a.y + .5f }
}

/**
 * Sotto il letto: si scende di piano in piano in un sogno, calmando chi ha la luna storta. Solo regole, niente disegno.
 * Le misure sono in caselle e in secondi.
 */
class Dream(val seed: Long, toy: Toy = Toy(Toy.Kind.PILLOW, null, 1)) {
    enum class Perk(val title: Int, val how: Int, val max: Int) { HEART(R.string.dp_heart, R.string.dp_heart_how, 4), SOFT(R.string.dp_soft, R.string.dp_soft_how, 9), QUICK(R.string.dp_quick, R.string.dp_quick_how, 5), LEGS(R.string.dp_legs, R.string.dp_legs_how, 3), MAGNET(R.string.dp_magnet, R.string.dp_magnet_how, 2),
        SLEEPY(R.string.dp_sleepy, R.string.dp_sleepy_how, 3), COMPANY(R.string.dp_company, R.string.dp_company_how, 3), SWEET(R.string.dp_sweet, R.string.dp_sweet_how, 3), BLANKET(R.string.dp_blanket, R.string.dp_blanket_how, 3), HUG(R.string.dp_hug, R.string.dp_hug_how, 3), TWIN(R.string.dp_twin, R.string.dp_twin_how, 2) }
    enum class Fx { SHOT, HIT, CALM, HURT, BLOCK, PICK, HEAL, GOAL, FRIEND, SNOOZE, STOLEN, HUG, BOSS, SPLIT }
    enum class Ask { LEVEL, GIFT, EVENT }
    enum class Item { HEART, BUTTON, GIFT, SOCK, CLOCK, KEY, BED, GUEST }

    /** Un abitante del sogno. [hp] a zero vuol dire che ha fatto pace; [pal] che ha deciso di venire con noi. */
    class Soul(val who: Cast, var x: Float, var y: Float, val max: Float, val size: Float, val boss: Boolean = false, val tone: Int = 0, val small: Boolean = false, val gold: Boolean = false) {
        var hp = max; var awake = false; var wait = 1.4f; var act = 0f; var vx = 0f; var vy = 0f; var hit = 0f; var nap = 0f; var slow = 0f; var loot = 0; var pal = false; var name = ""; var touch = 0f; var step = 0; var joy = 0f; var seen = false
        val calm get() = hp <= 0; val r get() = size * .42f
        /** La chiocciola si affaccia solo per tirare. */
        val shut get() = who == Cast.SNAIL && !calm && act <= 0
    }
    class Shot(var x: Float, var y: Float, var vx: Float, var vy: Float, val harm: Float, var life: Float, val size: Float, val mine: Boolean, val kind: Toy.Kind?, val twist: Toy.Twist? = null, var bounce: Int = 0, val pierce: Boolean = false, val pal: Boolean = false) { val met = HashSet<Soul>(2); val born = life }
    class Thing(val item: Item, var x: Float, var y: Float, val n: Int = 1) { var hold = 0f; var age = 0f }

    var depth = 0; private set
    lateinit var floor: Floor; private set
    var x = 0f; var y = 0f; var angle = 0f
    var most = 5; var hp = 5; var buttons = 0; var level = 1; var xp = 0f; var toy = toy; var calmed = 0; var bosses = 0; var hugs = 0; var met = 0; var untouched = 0
    val perks = IntArray(Perk.entries.size); val friends = ArrayList<Soul>()
    val souls = ArrayList<Soul>(); val shots = ArrayList<Shot>(); val things = ArrayList<Thing>()
    var asks = ArrayList<Ask>(); var gift: Toy? = null; var event = Event.TOAST; private var guest: Thing? = null
    var charge = 0f; var safe = 0f; var time = 0f; var over = false; var won = false; var leaving = false; var blanket = 0f
    var on: (Fx, Float, Float, Int) -> Unit = { _, _, _, _ -> }
    // Comandi: avanti, di lato, sguardo, lancio.
    var go = 0f; var side = 0f; var turn = 0f; var fire = false; var tap = false; private var free = 0f; private var ready = 0f; private var echo = -1f; private var streak = 0
    var lock: Soul? = null; private set
    var walk = 0f; private set; var kick = 0f; private set
    private var near = IntArray(0); private var cell = -1; private var map = BooleanArray(0); private var dice = Random(seed)
    private var vx = 0f; private var vy = 0f

    init { descend() }
    fun has(p: Perk) = perks[p.ordinal]
    val need get() = 9f + level * 7f
    val left get() = when (floor.goal) { Floor.Goal.CALM, Floor.Goal.BOSS -> souls.count { !it.calm && (it.boss || floor.goal != Floor.Goal.BOSS) }; Floor.Goal.SOCKS -> things.count { it.item == Item.SOCK }; Floor.Goal.CLOCKS -> things.count { it.item == Item.CLOCK }; Floor.Goal.THIEF -> souls.count { it.gold && !it.calm } + things.count { it.item == Item.KEY } }
    fun seen(i: Int) = map[i]
    fun reveal() = map.fill(true)

    // ---- Piani ----

    fun descend(by: Int = 1) {
        depth += by; val f = Floor(depth, seed); floor = f; dice = Random(seed xor depth * 77_777L); val r = f.r
        souls.clear(); shots.clear(); things.clear(); map = BooleanArray(f.n * f.n); near = IntArray(f.n * f.n); cell = -1; lock = null; won = false; leaving = false; safe = 1.5f; vx = 0f; vy = 0f; go = 0f; side = 0f; turn = 0f; streak = 0
        val home = f.rooms[0]; x = home.cx + .5f; y = home.cy + .5f; scan()
        val far = f.rooms.drop(1).sortedByDescending { near[it.cy * f.n + it.cx] }
        far[0].let { things += Thing(Item.BED, it.cx + .5f, it.cy + .5f) }
        if (f.wall[far[0].cy * f.n + far[0].cx] > 0) f.wall[far[0].cy * f.n + far[0].cx] = 0
        // Si parte guardando verso l'uscita dalla stanza.
        angle = atan2(f.rooms[1].cy - home.cy + .01f, (f.rooms[1].cx - home.cx).toFloat())
        val rooms = f.rooms.drop(1); val pool = CAST.take(2 + depth).let { all -> (if (depth < 9) listOf(all.last()) else emptyList()) + all.shuffled(r).take(3) }.distinct()
        if (f.goal == Floor.Goal.BOSS) { val a = f.rooms[1]; souls += soul(CAST.random(r), a.cx + .5f, a.cy + .5f, true).apply { awake = true }; things[0].let { it.x = a.cx + .5f; it.y = a.y + a.h - .5f } }
        else repeat(min(4 + (depth * .8f).toInt(), 17)) { i -> val a = rooms[i % rooms.size]; val (sx, sy) = f.spot(a); souls += soul(if (i == 0) pool[0] else pool.random(r), sx, sy) }
        when (f.goal) {
            Floor.Goal.SOCKS -> repeat(3) { i -> f.spot(far[i % far.size]).let { things += Thing(Item.SOCK, it.first, it.second, i) } }
            Floor.Goal.CLOCKS -> { repeat(3) { i -> f.spot(far[i % far.size]).let { things += Thing(Item.CLOCK, it.first, it.second) } }; souls.forEach { it.awake = true } }
            Floor.Goal.THIEF -> f.spot(far[0]).let { souls += Soul(Cast.SOCK, it.first, it.second, 5f * hard(), .7f, gold = true).apply { awake = true } }
            else -> {}
        }
        if (f.goal != Floor.Goal.BOSS) { f.spot(far[min(1, far.size - 1)]).let { things += Thing(Item.GIFT, it.first, it.second) }; if (depth > 1 && r.nextFloat() < .85f) f.spot(rooms.random(r)).let { things += Thing(Item.GUEST, it.first, it.second, r.nextInt(Event.entries.size)) } }
        repeat(3) { f.spot(rooms.random(r)).let { things += Thing(Item.BUTTON, it.first, it.second, 1 + depth / 4) } }
        friends.forEachIndexed { i, p -> p.x = x - .3f * (i + 1); p.y = y }
        cell = -1; scan()
    }
    private fun hard() = 1f + .2f * (depth - 1) + .03f * (depth - 1) * (depth - 1)
    private fun soul(who: Cast, sx: Float, sy: Float, boss: Boolean = false, small: Boolean = false): Soul { val big = (if (boss) 1.75f else if (small) .48f else if (who == Cast.PUDDING) 1f else .8f) * if (floor.odd == Floor.Odd.TINY) 1.45f else 1f
        return Soul(who, sx, sy, BODY[who]!!.hp * hard() * if (boss) 4.6f + depth * .45f else if (small) .4f else 1f, big, boss, dice.nextInt(3), small).apply { wait = 1f + dice.nextFloat() * 1.6f } }

    /** Distanze dalla casella di Pip: servono a chi insegue, a chi scappa e alla freccia. */
    private fun scan() {
        val n = floor.n; val at = y.toInt() * n + x.toInt(); if (at == cell) return; cell = at; near.fill(9999); near[at] = 0; val q = IntArray(n * n); var a = 0; var b = 1; q[0] = at
        while (a < b) { val i = q[a++]; for (d in intArrayOf(1, -1, n, -n)) { val j = i + d; if (j in near.indices && floor.wall[j] == 0.toByte() && near[j] == 9999) { near[j] = near[i] + 1; q[b++] = j } } }
        for (dy in -4..4) for (dx in -4..4) { val i = x.toInt() + dx; val j = y.toInt() + dy; if (i in 0 until n && j in 0 until n && dx * dx + dy * dy < 18 && (abs(dx) < 2 && abs(dy) < 2 || clear(x, y, i + .5f, j + .5f, true))) map[j * n + i] = true }
    }
    fun reachable(px: Float, py: Float) = near[py.toInt() * floor.n + px.toInt()] < 9999
    /** La vista è libera fra due punti? Con [last] l'ultima casella può essere un muro. */
    fun clear(ax: Float, ay: Float, bx: Float, by: Float, last: Boolean = false): Boolean { val d = hypot(bx - ax, by - ay); val k = (d * 5).toInt() + 1; for (i in 1 until k) { val px = ax + (bx - ax) * i / k; val py = ay + (by - ay) * i / k; if (floor.solid(px, py) && !(last && px.toInt() == bx.toInt() && py.toInt() == by.toInt())) return false }; return true }

    /** Dove andare adesso: l'angolo del prossimo passo verso l'obiettivo più vicino. */
    fun way(): Float? {
        val n = floor.n; var best = 9998; var tx = 0f; var ty = 0f
        fun see(px: Float, py: Float) { val k = near[(py.toInt() * n + px.toInt()).coerceIn(near.indices)]; if (k < best) { best = k; tx = px; ty = py } }
        if (won) things.filter { it.item == Item.BED }.forEach { see(it.x, it.y) } else when (floor.goal) { Floor.Goal.CALM, Floor.Goal.BOSS, Floor.Goal.THIEF -> { souls.forEach { if (!it.calm && (floor.goal != Floor.Goal.THIEF || it.gold)) see(it.x, it.y) }; things.forEach { if (it.item == Item.KEY) see(it.x, it.y) } }; Floor.Goal.SOCKS -> things.forEach { if (it.item == Item.SOCK) see(it.x, it.y) }; Floor.Goal.CLOCKS -> things.forEach { if (it.item == Item.CLOCK) see(it.x, it.y) } }
        if (best == 9998) return null
        if (!clear(x, y, tx, ty)) { var i = ty.toInt() * n + tx.toInt(); while (near[i] > 2) i = intArrayOf(i + 1, i - 1, i + n, i - n).minBy { near.getOrElse(it) { 9999 } }; tx = i % n + .5f; ty = i / n + .5f }
        return atan2(ty - y, tx - x)
    }

    // ---- Un passo ----

    fun step(dt: Float) {
        if (over || leaving || asks.isNotEmpty()) return
        time += dt; safe = maxOf(0f, safe - dt); free = maxOf(0f, free - dt); ready -= dt; kick = maxOf(0f, kick - dt * 5); if (has(Perk.BLANKET) > 0 && blanket > 0) blanket -= dt
        player(dt); scan(); for (i in souls.indices.reversed()) souls[i].let { if (!it.calm) grump(it, dt) else { it.joy = min(1f, it.joy + dt * 2) } }
        pals(dt); fly(dt); collect(dt)
        if (floor.odd == Floor.Odd.COOKIES && dice.nextFloat() < dt * .05f && things.count { it.item == Item.HEART } < 3) floor.spot(floor.rooms.random(dice)).let { things += Thing(Item.HEART, it.first, it.second) }
        if (!won && left == 0) { won = true; on(Fx.GOAL, x, y, 0) }
    }
    private fun wrap(a: Float): Float { var b = a; while (b > PI) b -= 2 * PI.toFloat(); while (b < -PI) b += 2 * PI.toFloat(); return b }

    private fun player(dt: Float) {
        if (turn != 0f) { angle = wrap(angle + turn); turn = 0f; free = 1.1f }
        // Aggancio: chi è vicino e in vista resta al centro, e la leva di lato diventa uno spostamento per schivare.
        val old = lock; lock = if (free > 0) null else souls.filter { !it.calm && it.awake }.minByOrNull { val d = hypot(it.x - x, it.y - y); val off = abs(wrap(atan2(it.y - y, it.x - x) - angle)); if (d > 6.5f || off > 1.15f || !clear(x, y, it.x, it.y)) 99f else d + off * 2 - if (it === old) 1.2f else 0f }?.takeIf { hypot(it.x - x, it.y - y) <= 6.5f && abs(wrap(atan2(it.y - y, it.x - x) - angle)) < 1.15f && clear(x, y, it.x, it.y) }
        val t = lock; if (t != null) { val off = wrap(atan2(t.y - y, t.x - x) - angle); angle = wrap(angle + (off * 7 * dt).coerceIn(-3.4f * dt, 3.4f * dt)) } else angle = wrap(angle + side * abs(side) * 2.9f * dt)
        val v = 2.9f * (1 + .1f * has(Perk.LEGS)) * if (floor.odd == Floor.Odd.PUDDING) .74f else 1f; val s = if (t != null) side * .9f else 0f; val c = cos(angle); val z = sin(angle)
        val wx = (c * go - z * s) * v; val wy = (z * go + c * s) * v; val k = min(1f, dt * if (floor.odd == Floor.Odd.MOON) 2.2f else 11f); vx += (wx - vx) * k; vy += (wy - vy) * k
        val a = x; val b = y; slide(vx * dt, vy * dt); walk += hypot(x - a, y - b)
        if (echo > 0) { echo -= dt; if (echo <= 0) toss(.7f) }
        if ((fire || tap) && ready <= 0) { ready = 1 / (toy.rate * (1 + .14f * has(Perk.QUICK))); toss(1f); if (toy.twist == Toy.Twist.ECHO) echo = .14f; kick = 1f; on(Fx.SHOT, x, y, 0) }; tap = false
    }
    /** Contro uno spigolo si scivola di lato invece di incastrarsi. */
    private fun slide(dx: Float, dy: Float) {
        val r = .24f; val sx = x + dx + if (dx > 0) r else -r; val a = floor.solid(sx, y - r); val b = floor.solid(sx, y + r)
        if (!a && !b) x += dx else if (a != b) { val k = abs(dx) * if (a) .8f else -.8f; if (!floor.solid(x - r, y + k + if (k > 0) r else -r) && !floor.solid(x + r, y + k + if (k > 0) r else -r)) y += k }
        val sy = y + dy + if (dy > 0) r else -r; val c = floor.solid(x - r, sy); val d = floor.solid(x + r, sy)
        if (!c && !d) y += dy else if (c != d) { val k = abs(dy) * if (c) .8f else -.8f; if (!floor.solid(x + k + if (k > 0) r else -r, y - r) && !floor.solid(x + k + if (k > 0) r else -r, y + r)) x += k }
    }

    private fun toss(k: Float) {
        val m = toy.kind; val n = m.count + has(Perk.TWIN) * if (m.count > 1) 2 else 1; val wide = if (m.count > 1) m.spread else .16f; val big = m.size * if (toy.twist == Toy.Twist.GIANT) 1.7f else 1f; val harm = toy.harm * k * (1 + .16f * has(Perk.SOFT)) * if (m.count == 1 && n > 1) .72f else 1f
        for (i in 0 until n) { val a = angle + (if (n > 1) (i - (n - 1) / 2f) * wide * 2 / n else 0f) + if (m == Toy.Kind.BUBBLES) (dice.nextFloat() - .5f) * m.spread else 0f; shots += Shot(x + cos(a) * .25f, y + sin(a) * .25f, cos(a) * m.speed, sin(a) * m.speed, harm, m.life, big, true, m, toy.twist, if (m == Toy.Kind.YARN) 3 else 0, m == Toy.Kind.YARN || m == Toy.Kind.PILLOW || m == Toy.Kind.HORN) }
    }

    /** Chi ha la luna storta: insegue, tira, scatta o scappa, secondo il carattere. */
    private fun grump(s: Soul, dt: Float) {
        val b = BODY[s.who]!!; s.hit = maxOf(0f, s.hit - dt * 4); s.slow = maxOf(0f, s.slow - dt); s.touch -= dt; val dx = x - s.x; val dy = y - s.y; val d = hypot(dx, dy); val sees = d < 9 && clear(s.x, s.y, x, y)
        if (!s.awake) { if (sees && d < 6.5f) s.awake = true; return }
        if (s.nap > 0) { s.nap -= dt; return }
        // Alla festa tutti ballano, e per un attimo si dimenticano di essere arrabbiati.
        if (floor.odd == Floor.Odd.PARTY && time % 5f > 3.6f) return
        s.act -= dt; val gold = s.gold || s.who == Cast.SOCK && s.loot > 0; var v = b.speed * (1 + min(.4f, depth * .015f)) * (if (s.slow > 0) .5f else 1f) * (if (floor.odd == Floor.Odd.TINY) .75f else 1f) * if (s.boss) .8f else 1f
        var gx: Float; var gy: Float; val n = floor.n; val i = (s.y.toInt() * n + s.x.toInt()).coerceIn(near.indices)
        if (s.who == Cast.GHOST || sees && !gold) { gx = dx / (d + .01f); gy = dy / (d + .01f) } else { val j = intArrayOf(i + 1, i - 1, i + n, i - n).filter { it in near.indices && near[it] < 9999 }.let { l -> if (gold) l.maxByOrNull { near[it] * 4 + (s.tone + it) % 3 } else l.minByOrNull { near[it] } } ?: i; val a = atan2(j / n + .5f - s.y, j % n + .5f - s.x); gx = cos(a); gy = sin(a) }
        if (b.keep > 0 && sees && !s.boss) { if (d < b.keep) { gx = -gx; gy = -gy } else if (d < b.keep + 1) { val o = if (s.tone % 2 == 0) 1 else -1; val q = gx; gx = -gy * o; gy = q * o } }
        // Il ladro ogni tanto si ferma a riprendere fiato, sempre più a lungo.
        if (s.gold) { s.touch += dt * 2; v = if (time % 5f > 4f - min(2.2f, s.touch * .02f)) 0f else 2.25f }
        s.wait -= dt
        if (s.wait <= 0 && sees && (b.every > 0 || s.boss)) {
            s.wait = (if (s.boss) 1.9f else b.every) * (.85f + dice.nextFloat() * .3f); s.act = if (s.who == Cast.SNAIL) 1.4f else .55f
            if (s.boss) when (s.step++ % 4) { 0 -> ring(s, 9 + min(6, depth / 5)); 1 -> fan(s, 5, .2f); 2 -> { s.vx = gx * 6.5f; s.vy = gy * 6.5f }; else -> if (souls.count { !it.calm } < 6) repeat(2) { souls += soul(CAST.take(3).random(dice), s.x + dice.nextFloat() - .5f, s.y + dice.nextFloat() - .5f, small = true).apply { awake = true }; on(Fx.SPLIT, s.x, s.y, 0) } else ring(s, 8) }
            else when (s.who) { Cast.CLOCK, Cast.PUDDING -> { s.vx = gx * if (s.who == Cast.CLOCK) 6.5f else 4.5f; s.vy = gy * if (s.who == Cast.CLOCK) 6.5f else 4.5f }; Cast.CACTUS -> fan(s, if (depth > 7) 3 else 1, .22f); Cast.CLOUD -> ring(s, 6); Cast.ONION -> fan(s, 2, .3f); else -> fan(s, 1, 0f) }
        }
        val dash = min(1f, hypot(s.vx, s.vy) / 2); val mx = (gx * v * (1 - dash) + s.vx) * dt; val my = (gy * v * (1 - dash) + s.vy) * dt; s.vx *= 1 - dt * 2.6f; s.vy *= 1 - dt * 2.6f
        val r = min(.4f, s.r * .7f); if (d > r + .45f || gold || dash > 0) { if (s.who == Cast.GHOST) { s.x = (s.x + mx).coerceIn(1.1f, n - 1.1f); s.y = (s.y + my).coerceIn(1.1f, n - 1.1f) } else { if (!floor.solid(s.x + mx + if (mx > 0) r else -r, s.y)) s.x += mx; if (!floor.solid(s.x, s.y + my + if (my > 0) r else -r)) s.y += my } }
        for (o in souls) if (o !== s && !o.calm) { val ax = s.x - o.x; val ay = s.y - o.y; val q = hypot(ax, ay); val m = (s.r + o.r) * .8f; if (q < m && q > .01f && !floor.solid(s.x + ax / q * .02f + if (ax > 0) .2f else -.2f, s.y) && !floor.solid(s.x, s.y + ay / q * .02f + if (ay > 0) .2f else -.2f)) { s.x += ax / q * .02f; s.y += ay / q * .02f } }
        if (d < s.r + .38f && s.touch <= 0 && !s.gold) { s.touch = 1.1f; if (s.who == Cast.SOCK && !s.boss && buttons > 0 && s.loot == 0) { s.loot = min(buttons, 3 + depth / 3); buttons -= s.loot; on(Fx.STOLEN, s.x, s.y, s.loot) } else hurt() }
    }
    private fun speed() = 3.1f + min(1.8f, depth * .06f)
    private fun fan(s: Soul, n: Int, wide: Float) { val a = atan2(y - s.y, x - s.x); for (i in 0 until n) spit(s, a + (i - (n - 1) / 2f) * wide) }
    private fun ring(s: Soul, n: Int) { val o = dice.nextFloat() * 6.28f; for (i in 0 until n) spit(s, o + i * 2 * PI.toFloat() / n) }
    private fun spit(s: Soul, a: Float) { shots += Shot(s.x + cos(a) * s.r, s.y + sin(a) * s.r, cos(a) * speed(), sin(a) * speed(), 1f, 3.2f, if (s.boss) .24f else .19f, false, null) }

    private fun pals(dt: Float) { for ((i, p) in friends.withIndex()) {
        val a = angle + PI.toFloat() + (i - (friends.size - 1) / 2f) * .8f; val tx = x + cos(a) * .9f; val ty = y + sin(a) * .9f; p.x += (tx - p.x) * min(1f, dt * 3); p.y += (ty - p.y) * min(1f, dt * 3); p.wait -= dt; p.act -= dt
        if (p.wait <= 0) souls.filter { !it.calm && it.awake && hypot(it.x - p.x, it.y - p.y) < 6 && clear(p.x, p.y, it.x, it.y) }.minByOrNull { hypot(it.x - p.x, it.y - p.y) }?.let { t -> val b = atan2(t.y - p.y, t.x - p.x); p.wait = 1.5f; p.act = .4f; shots += Shot(p.x, p.y, cos(b) * 6, sin(b) * 6, 1.1f * hard() * .75f, 1.4f, .16f, true, null, pal = true) }
    } }

    private fun fly(dt: Float) {
        for (i in shots.indices.reversed()) {
            val s = shots[i]; s.life -= dt
            if (s.twist == Toy.Twist.SEEK || s.mine && s.kind == Toy.Kind.BUBBLES) souls.filter { !it.calm && it !in s.met }.minByOrNull { hypot(it.x - s.x, it.y - s.y) }?.let { t -> val d = hypot(t.x - s.x, t.y - s.y); if (d < 4) { val v = hypot(s.vx, s.vy); val k = dt * if (s.twist == Toy.Twist.SEEK) 7 else 2; s.vx += ((t.x - s.x) / d * v - s.vx) * k; s.vy += ((t.y - s.y) / d * v - s.vy) * k } }
            val nx = s.x + s.vx * dt; val ny = s.y + s.vy * dt
            if (floor.solid(nx, ny)) { if (s.bounce > 0) { s.bounce--; s.met.clear(); if (floor.solid(nx, s.y)) s.vx = -s.vx else if (floor.solid(s.x, ny)) s.vy = -s.vy else { s.vx = -s.vx; s.vy = -s.vy } } else { if (s.kind == Toy.Kind.KISS) splash(s); s.life = 0f } } else { s.x = nx; s.y = ny }
            if (s.life > 0) if (s.mine) { souls.firstOrNull { !it.calm && it !in s.met && hypot(it.x - s.x, it.y - s.y) < it.r + s.size }?.let { t -> s.met += t; if (s.kind == Toy.Kind.KISS) splash(s) else strike(t, s); if (!s.pierce) s.life = 0f } } else if (hypot(x - s.x, y - s.y) < s.size + .2f) { s.life = 0f; hurt() }
            if (s.life <= 0) shots.removeAt(i)
        }
    }
    private fun splash(s: Shot) { on(Fx.HUG, s.x, s.y, 1); val r = if (s.twist == Toy.Twist.GIANT) 2.3f else 1.6f; for (t in souls.toList()) if (!t.calm && hypot(t.x - s.x, t.y - s.y) < r + t.r) strike(t, s, true) }
    private fun strike(t: Soul, s: Shot, through: Boolean = false) {
        t.awake = true; val push = (s.kind?.push ?: .4f) / if (t.boss) 12 else if (t.who == Cast.PUDDING) 3 else 1; val v = hypot(s.vx, s.vy) + .01f; if (t.who != Cast.CACTUS) { t.vx += s.vx / v * push; t.vy += s.vy / v * push }
        if (s.twist == Toy.Twist.STICKY) t.slow = 2.5f; if (!t.boss && dice.nextFloat() < (if (s.twist == Toy.Twist.NAP) .22f else 0f) + .07f * has(Perk.SLEEPY)) t.nap = 1.8f
        val shell = t.shut && !through && s.kind != Toy.Kind.HORN; on(if (shell) Fx.BLOCK else Fx.HIT, t.x, t.y, 0); harm(t, s.harm * if (shell) .2f else 1f, s.twist == Toy.Twist.GRANNY)
        if (s.twist == Toy.Twist.CHAIN && !s.pal) souls.filter { !it.calm && it !in s.met && hypot(it.x - t.x, it.y - t.y) < 2.6f }.minByOrNull { hypot(it.x - t.x, it.y - t.y) }?.let { o -> s.met += o; on(Fx.HIT, o.x, o.y, 0); harm(o, s.harm * .5f, false) }
    }
    private fun harm(t: Soul, k: Float, granny: Boolean) {
        t.hp -= k; t.hit = 1f; charge = min(1f, charge + .008f * (1 + .4f * has(Perk.HUG))); if (t.hp > 0) return
        t.hp = 0f; calmed++; streak++; charge = min(1f, charge + .07f * (1 + .4f * has(Perk.HUG))); on(if (t.boss) Fx.BOSS else Fx.CALM, t.x, t.y, streak); if (t.boss) bosses++
        gain(BODY[t.who]!!.hp * (if (t.boss) 6 else if (t.small) .4f.toInt() + 1 else 1).toFloat())
        if (t.who == Cast.SHROOM && !t.small && !t.boss) { repeat(2) { souls += soul(Cast.SHROOM, t.x + it * .3f - .15f, t.y, small = true).apply { awake = true; vx = if (it == 0) -3f else 3f } }; on(Fx.SPLIT, t.x, t.y, 0) }
        if (t.gold) things += Thing(Item.KEY, t.x, t.y); if (t.loot > 0) things += Thing(Item.BUTTON, t.x, t.y, t.loot * 3)
        val luck = dice.nextFloat(); if (t.boss) { repeat(5) { drop(Item.BUTTON, t, 2 + depth / 5) }; repeat(2) { drop(Item.HEART, t) }; drop(Item.GIFT, t) } else if (granny && luck < .22f || luck < .09f + .05f * has(Perk.SWEET)) drop(Item.HEART, t) else if (luck < .55f) drop(Item.BUTTON, t, 1 + depth / 4)
        if (!t.small && !t.boss && !t.gold && friends.size < 1 + has(Perk.COMPANY) && dice.nextFloat() < .1f + .08f * has(Perk.COMPANY)) join(t)
    }
    private fun drop(i: Item, t: Soul, n: Int = 1) { val a = dice.nextFloat() * 6.28f; val px = t.x + cos(a) * .4f; val py = t.y + sin(a) * .4f; things += if (floor.solid(px, py)) Thing(i, t.x.coerceIn(1.2f, floor.n - 1.2f), t.y.coerceIn(1.2f, floor.n - 1.2f), n) else Thing(i, px, py, n) }
    private fun join(t: Soul) { souls.remove(t); friends += Soul(t.who, t.x, t.y, 1f, .55f, tone = t.tone).apply { hp = 0f; pal = true; joy = 1f; name = name(dice) }; met++; on(Fx.FRIEND, t.x, t.y, friends.size - 1) }
    fun gain(k: Float) { xp += k; while (xp >= need) { xp -= need; level++; asks += Ask.LEVEL } }
    fun heal(n: Int) { hp = min(most, hp + n); on(Fx.HEAL, x, y, n) }
    fun hurt(n: Int = 1 + depth / 16) { if (safe > 0 || over) return; if (has(Perk.BLANKET) > 0 && blanket <= 0) { blanket = 19f - 5 * has(Perk.BLANKET); safe = .8f; on(Fx.BLOCK, x, y, 1); return }; hp -= n; streak = 0; safe = 1.1f; on(Fx.HURT, x, y, 0); if (hp <= 0) { hp = 0; over = true } }
    /** L'abbraccione: tutti quelli intorno, e le lacrime in volo spariscono. */
    fun hug(): Boolean { if (charge < 1 || over) return false; charge = 0f; hugs++; shots.removeAll { !it.mine }; on(Fx.HUG, x, y, 0); for (t in souls.toList()) if (!t.calm && hypot(t.x - x, t.y - y) < 4.5f && clear(x, y, t.x, t.y)) { t.awake = true; t.nap = if (t.boss) .6f else 1.6f; harm(t, 6f * hard() * if (t.boss) 1.2f else 1f, false) }; return true }

    private fun collect(dt: Float) {
        for (i in things.indices.reversed()) {
            val t = things[i]; t.age += dt; val d = hypot(t.x - x, t.y - y); val pull = 1.1f + has(Perk.MAGNET) * 1.6f
            if ((t.item == Item.BUTTON || t.item == Item.HEART && hp < most || t.item == Item.KEY) && d < pull && d > .05f && clear(x, y, t.x, t.y)) { t.x += (x - t.x) / d * 5 * dt; t.y += (y - t.y) / d * 5 * dt }
            when (t.item) {
                Item.BUTTON -> if (d < .45f) { buttons += t.n; things.removeAt(i); on(Fx.PICK, t.x, t.y, t.n) }
                Item.HEART -> if (d < .45f && hp < most) { things.removeAt(i); heal(1) }
                Item.SOCK, Item.KEY -> if (d < .55f) { things.removeAt(i); on(Fx.SNOOZE, t.x, t.y, 0) }
                Item.CLOCK -> { t.hold = if (d < .95f) t.hold + dt else maxOf(0f, t.hold - dt); if (t.hold > 1f) { things.removeAt(i); on(Fx.SNOOZE, t.x, t.y, 0) } }
                Item.GIFT -> if (d < .6f) { things.removeAt(i); gift = Toy.any(dice, depth + dice.nextInt(-1, 2), toy.kind); asks += Ask.GIFT }
                Item.GUEST -> if (d < .75f && t.hold == 0f) { t.hold = 1f; guest = t; event = Event.entries[t.n % Event.entries.size]; asks += Ask.EVENT }
                Item.BED -> if (won && d < .7f) leaving = true
            }
        }
    }

    // ---- Scelte ----

    /** Tre doti fra cui scegliere quando si sale di livello. */
    fun offers(): List<Perk> = Perk.entries.filter { has(it) < it.max }.shuffled(Random(seed + level * 31L)).take(3)
    fun learn(p: Perk) { perks[p.ordinal]++; if (p == Perk.HEART) { most++; hp = min(most, hp + 2) } }

    /** Incontri: una domanda strana e due o tre risposte, ciascuna con il suo effetto. */
    enum class Event(val text: Int, val face: Int, vararg val picks: Pick) {
        TOAST(R.string.ev_toast, 0, Pick(R.string.ev_toast_a, R.string.ef_xp, Gift.XP), Pick(R.string.ev_toast_b, R.string.ef_heal2, Gift.HEAL)),
        DUCK(R.string.ev_duck, 1, Pick(R.string.ev_duck_a, R.string.ef_toy, Gift.TOY, 10), Pick(R.string.ev_duck_b, R.string.ef_full, Gift.FULL, 6), Pick(R.string.ev_duck_c, R.string.ef_none, Gift.NONE)),
        LAMP(R.string.ev_lamp, 2, Pick(R.string.ev_lamp_a, R.string.ef_map, Gift.MAP), Pick(R.string.ev_lamp_b, R.string.ef_xp, Gift.XP)),
        QUEUE(R.string.ev_queue, 3, Pick(R.string.ev_queue_a, R.string.ef_full, Gift.FULL), Pick(R.string.ev_queue_b, R.string.ef_toy_hurt, Gift.TOY_HURT)),
        ORPHAN(R.string.ev_orphan, 4, Pick(R.string.ev_orphan_a, R.string.ef_friend, Gift.FRIEND), Pick(R.string.ev_orphan_b, R.string.ef_buttons, Gift.BUTTONS)),
        TEAPOT(R.string.ev_teapot, 5, Pick(R.string.ev_teapot_a, R.string.ef_tea, Gift.TEA), Pick(R.string.ev_teapot_b, R.string.ef_heal2, Gift.HEAL)),
        MIRROR(R.string.ev_mirror, 6, Pick(R.string.ev_mirror_a, R.string.ef_swap, Gift.SWAP), Pick(R.string.ev_mirror_b, R.string.ef_charge, Gift.CHARGE)),
        BED(R.string.ev_bed, 7, Pick(R.string.ev_bed_a, R.string.ef_skip, Gift.SKIP), Pick(R.string.ev_bed_b, R.string.ef_buttons, Gift.BUTTONS))
    }
    class Pick(val text: Int, val effect: Int, val gift: Gift, val cost: Int = 0)
    enum class Gift { NONE, XP, HEAL, FULL, TOY, TOY_HURT, MAP, FRIEND, BUTTONS, TEA, SWAP, CHARGE, SKIP }
    var skip = 0; private set
    /** Risponde all'incontro; falso se non bastano i bottoni. */
    fun answer(p: Pick): Boolean {
        if (buttons < p.cost) return false; buttons -= p.cost; guest?.let { things.remove(it) }; guest = null
        when (p.gift) {
            Gift.NONE -> {}; Gift.XP -> gain(need * .6f); Gift.HEAL -> heal(2); Gift.FULL -> heal(most); Gift.MAP -> reveal(); Gift.BUTTONS -> { buttons += 6 + depth; on(Fx.PICK, x, y, 6 + depth) }; Gift.CHARGE -> charge = 1f
            Gift.TOY -> { gift = Toy.any(dice, depth + 2, toy.kind); asks += Ask.GIFT }; Gift.TOY_HURT -> { gift = Toy.any(dice, depth + 2, toy.kind); asks += Ask.GIFT; if (hp > 1) hp--; on(Fx.HURT, x, y, 0) }
            Gift.FRIEND -> { if (friends.size > has(Perk.COMPANY)) friends.removeAt(0); join(Soul(Cast.SOCK, x, y, 1f, .5f, tone = dice.nextInt(3))) }
            Gift.TEA -> if (dice.nextFloat() < .65f) { most++; heal(1) } else { if (hp > 1) hp--; on(Fx.HURT, x, y, 1) }
            Gift.SWAP -> toy = Toy.any(dice, maxOf(toy.level, depth) + 1, toy.kind); Gift.SKIP -> { skip = 1; leaving = true }
        }
        return true
    }
    fun next() { val k = 1 + skip; skip = 0; if (hp < most) hp++; descend(k) }

    fun save(): String = JSONObject().put("seed", seed).put("depth", depth).put("most", most).put("hp", hp).put("buttons", buttons).put("level", level).put("xp", xp.toDouble()).put("toy", "$toy").put("calmed", calmed).put("bosses", bosses).put("hugs", hugs).put("met", met).put("charge", charge.toDouble()).put("perks", JSONArray(perks.toList()))
        .put("friends", JSONArray(friends.map { "${it.who.name},${it.tone},${it.name}" })).toString()

    /** Quanto corre, quanta pazienza ci vuole, ogni quanto agisce, a che distanza sta. */
    class Body(val speed: Float, val hp: Float, val every: Float = 0f, val keep: Float = 0f)
    companion object {
        /** In quest'ordine compaiono, uno nuovo per piano. */
        val CAST = listOf(Cast.FLUFF, Cast.SHROOM, Cast.CACTUS, Cast.SOCK, Cast.GHOST, Cast.ONION, Cast.CLOCK, Cast.SNAIL, Cast.PUDDING, Cast.CLOUD)
        val BODY = mapOf(Cast.FLUFF to Body(1.6f, 3f), Cast.SHROOM to Body(1.35f, 3f), Cast.CACTUS to Body(0f, 4.5f, 2.1f), Cast.SOCK to Body(2.3f, 3f), Cast.GHOST to Body(1.15f, 3f), Cast.ONION to Body(1.2f, 3.5f, 2.5f, 3.2f), Cast.CLOCK to Body(1.2f, 4f, 2.6f), Cast.SNAIL to Body(.75f, 4f, 2.6f), Cast.PUDDING to Body(.9f, 8f, 2.8f), Cast.CLOUD to Body(1.1f, 4.5f, 3.2f, 3f))
        private val HEAD = listOf("Bu", "Mo", "Pà", "Zi", "Tu", "Lo", "Gi", "Ne", "Po", "Fru"); private val TAIL = listOf("lino", "bi", "ffo", "ciù", "spi", "lla", "mbo", "tto", "ppi", "gù")
        fun name(r: Random) = HEAD.random(r) + TAIL.random(r)
        fun load(s: String): Dream? = try { val o = JSONObject(s); Dream(o.getLong("seed"), Toy.of(o.getString("toy"))).apply {
            most = o.getInt("most"); hp = o.getInt("hp"); buttons = o.getInt("buttons"); level = o.getInt("level"); xp = o.getDouble("xp").toFloat(); calmed = o.getInt("calmed"); bosses = o.getInt("bosses"); hugs = o.getInt("hugs"); met = o.getInt("met"); charge = o.getDouble("charge").toFloat()
            o.getJSONArray("perks").let { a -> for (i in 0 until min(a.length(), perks.size)) perks[i] = a.getInt(i) }
            o.getJSONArray("friends").let { a -> for (i in 0 until a.length()) a.getString(i).split(',').let { f -> friends += Soul(Cast.valueOf(f[0]), 0f, 0f, 1f, .55f, tone = f[1].toInt()).apply { hp = 0f; pal = true; joy = 1f; name = f[2] } } }
            descend(o.getInt("depth") - depth) } } catch (e: Exception) { android.util.Log.w("Pip", "Sogno salvato non leggibile", e); null }
    }
}

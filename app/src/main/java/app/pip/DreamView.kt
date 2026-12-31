package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Sotto il letto, in prima persona: a sinistra ci si muove, a destra si guarda e si lancia. In basso, la faccia di Pip dice come va. */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class DreamView(ctx: Context, quit: () -> Unit) : Stage(ctx, Game.DREAM.key, quit) {
    override val quests = QuestLog(ctx, Quests.DREAM)
    var dream = Dream(7L); private set
    private val troupe = Troupe(art); private val props = Props(art); private var rays: Rays? = null; private val box = RectF(); private val sky = Paint(); private val glass = Paint(Paint.FILTER_BITMAP_FLAG); private val crisp = Paint().apply { isFilterBitmap = false }
    private var chart: Bitmap? = null; private var chartInk = IntArray(0); private var chartAge = 9f; private var way: Float? = null
    private var asked = false; private var banner = 9f; private var fall = -1f; private var pain = 0f; private var glow = 0f; private var shown = 1
    /** Misure della schermata: larghezza utile per proiettare, orizzonte, barra in basso. */
    private var proj = 1f; private var line = 0f; private var bar = 0f; private val eye get() = (if (dream.floor.odd == Floor.Odd.TINY) .34f else .5f) + sin(dream.walk * 5.5f) * .018f + if (dream.floor.odd == Floor.Odd.MOON) sin(clock * 1.6f) * .05f + .05f else 0f
    private var stick = -1; private var sx = 0f; private var sy = 0f; private var tx = 0f; private var ty = 0f; private var look = -1; private var lx = 0f; private var throwing = -1; private var downAt = 0L; private var moved = 0f
    override val text = 0xFFFBF6FF.toInt(); override val lives = -1; override val skipTouch = true
    override val score get() = shown
    override val headline get() = tr(R.string.d_floor, dream.depth)

    init { mount() }

    override fun begin() { asked = false; dream = Dream(kotlin.random.Random.nextLong() ushr 20); shown = 1; mount() }
    /** Prepara il piano: stoffe, cielo, mappa. */
    private fun mount() {
        shown = dream.depth; dream.on = ::fx; rays?.dress(dream.floor); chart = Bitmap.createBitmap(dream.floor.n, dream.floor.n, Bitmap.Config.ARGB_8888); chartInk = IntArray(dream.floor.n * dream.floor.n); chartAge = 9f; banner = 0f; heaven(); fingers()
    }
    private fun heaven() { val r = rays ?: return; sky.shader = LinearGradient(0f, 0f, 0f, line, r.sky, r.fog, Shader.TileMode.CLAMP) }
    private fun fingers() { stick = -1; look = -1; throwing = -1; dream.go = 0f; dream.side = 0f; dream.fire = false }
    override fun changed() { if (phase != Phase.PLAY) fingers() }

    override fun arrange(w: Int, h: Int) {
        if (w == 0 || h == 0) return; bar = context.dp(104f) + safeBottom; line = h * .43f; proj = w / 2f / Rays.HALF; val s = context.dp(96); seat(s); pip.translationX = (w - s) / 2f; pip.translationY = h - bar - s * .12f
        val rw = 288; val rh = (rw * (h - bar + context.dp(24f)) / w).toInt(); if (rays?.h != rh) { rays = Rays(rw, rh); rays!!.dress(dream.floor) }; heaven(); troupe.comb(context.dp(70f))
    }

    // ---- Comandi ----

    private fun fireAt(x: Float, y: Float) = hypot(x - fx(), y - fy()) < context.dp(54f)
    private fun hugAt(x: Float, y: Float) = hypot(x - hx(), y - hy()) < context.dp(40f)
    private fun fx() = width - context.dp(66f) - safeRight; private fun fy() = height - bar - context.dp(72f); private fun hx() = width - context.dp(48f) - safeRight; private fun hy() = fy() - context.dp(98f)
    override fun touch(e: MotionEvent) {
        val i = e.actionIndex; val id = e.getPointerId(i); val x = e.getX(i); val y = e.getY(i)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> if (hugAt(x, y)) { if (dream.hug()) buzz(HapticFeedbackConstants.LONG_PRESS) } else if (throwing < 0 && fireAt(x, y)) { throwing = id; look = id; lx = x; dream.fire = true }
                else if (stick < 0 && x < width * .6f) { stick = id; sx = x; sy = y; tx = x; ty = y; downAt = e.eventTime; moved = 0f } else if (look < 0) { look = id; lx = x; downAt = e.eventTime; moved = 0f }
            MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) when (e.getPointerId(k)) {
                stick -> { tx = e.getX(k); ty = e.getY(k); moved = maxOf(moved, hypot(tx - sx, ty - sy)); val r = context.dp(56f); val d = hypot(tx - sx, ty - sy); if (d > r) { sx = tx - (tx - sx) / d * r; sy = ty - (ty - sy) / d * r }; val dead = .14f; fun soft(v: Float) = if (abs(v) < dead) 0f else (v - dead * if (v > 0) 1 else -1) / (1 - dead)
                    dream.side = soft((tx - sx) / r); dream.go = soft((sy - ty) / r) }
                look -> { val dx = e.getX(k) - lx; lx = e.getX(k); moved += abs(dx); if (abs(dx) > .5f && (throwing != look || moved > context.dp(14f))) dream.turn += dx / width * 3.6f }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                if (id == stick || id == look && id != throwing) if (e.eventTime - downAt < 220 && moved < context.dp(10f)) dream.tap = true
                if (id == stick) { stick = -1; dream.go = 0f; dream.side = 0f }; if (id == throwing) { throwing = -1; dream.fire = false }; if (id == look) look = -1; if (e.actionMasked == MotionEvent.ACTION_CANCEL) fingers()
            }
        }
    }

    // ---- Passi ----

    override fun update(dt: Float) {
        val d = dream; banner += dt; pain = maxOf(0f, pain - dt * 2); glow = maxOf(0f, glow - dt * 1.6f); chartAge += dt
        if (!asked) { asked = true; start(); return }
        if (fall >= 0) { fall += dt * 1.6f; if (fall >= 1) { fall = -1f; d.next(); mount(); keep(); reach(0, d.depth); chime?.win() }; return }
        d.step(dt); if (chartAge > .12f) { chartAge = 0f; way = d.way(); draft() }
        if (d.over) { prefs.edit().remove("dream").apply(); d.fire = false; end(); return }
        if (d.leaving) { fall = 0f; chime?.hop(); return }
        if (d.asks.isNotEmpty()) question(d.asks.removeAt(0))
        // Come in un certo gioco: la faccia racconta quanta energia resta.
        pip.mood(if (pain > .3f) PipView.Mood.WORRIED else if (glow > .2f) PipView.Mood.HAPPY else if (d.hp <= 1) PipView.Mood.WORRIED else if (d.lock != null) PipView.Mood.READING else PipView.Mood.CALM); pip.lookAt(d.side)
    }
    private fun keep() = prefs.edit().putString("dream", dream.save()).apply()
    override fun rows() = listOf(tr(R.string.d_row_calm) to "${dream.calmed}", tr(R.string.d_row_level) to "${dream.level}", tr(R.string.d_row_boss) to "${dream.bosses}", tr(R.string.d_row_friends) to "${dream.met}")
    override fun prize(rank: Int) = Toy.Kind.entries.getOrNull(rank)?.let { tr(R.string.d_prize, tr(it.title)) }
    override fun words(over: Boolean, record: Boolean) = if (over) listOf(tr(R.string.d_over), if (record) tr(R.string.d_record, dream.depth) else tr(R.string.d_reached, dream.depth, best)) else listOf(tr(R.string.g_dream), tr(R.string.d_line1), tr(R.string.d_line2), if (best > 0) tr(R.string.d_best, best) else tr(R.string.d_start))
    override fun titleY() = height * .27f

    private fun card(t: Toy, level: Int = 0) = Card(name(t), (t.twist?.let { tr(it.how) } ?: tr(t.kind.how)), level, 0) { c, r -> props.toy(c, t.kind, r) }
    private fun name(t: Toy) = tr(t.kind.title) + (t.twist?.let { " " + tr(it.title) } ?: "")
    /** All'inizio: riprendere il sogno lasciato a metà, o sceglierne uno nuovo e con che cosa partire. */
    private fun start() {
        val old = prefs.getString("dream", null)?.let { Dream.load(it) }; if (old == null) { arm(); return }
        choose(tr(R.string.d_back), listOf(Card(tr(R.string.d_continue), tr(R.string.d_continue_how, old.depth, old.level), 0, 0) { c, r -> props.bed(c, r, true, clock) }, Card(tr(R.string.d_new), tr(R.string.d_new_how), 0, 0) { c, r -> props.toy(c, Toy.Kind.PILLOW, r) })) { if (it == 0) { dream = old; mount() } else post { arm() } }
    }
    private fun arm() { val list = Toy.Kind.entries.take(1 + quests.rank).shuffled(kotlin.random.Random(dream.seed)).take(3).map { Toy(it, null, 1) }; choose(tr(R.string.d_arm), list.map { card(it) }) { dream.toy = list[it] } }
    private fun question(a: Dream.Ask) { val d = dream; when (a) {
        Dream.Ask.LEVEL -> { val l = d.offers(); if (l.isEmpty()) return; choose(tr(R.string.d_level, d.level), l.map { q -> Card(tr(q.title), tr(q.how), d.has(q) + 1, q.max) { c, r -> perk(c, q, r) } }) { d.learn(l[it]); reach(5, d.level) } }
        Dream.Ask.GIFT -> { val g = d.gift ?: return; choose(tr(R.string.d_gift), listOf(g, d.toy).mapIndexed { i, t -> Card(name(t), tr(if (i == 0) R.string.d_power else R.string.d_keep, t.power) + " · " + tr(t.twist?.how ?: t.kind.how), 0, 0) { c, r -> props.toy(c, t.kind, r) } }) { if (it == 0) d.toy = g; d.gift = null } }
        Dream.Ask.EVENT -> { val v = d.event; choose(tr(v.text), v.picks.map { k -> Card(tr(k.text), tr(k.effect) + if (k.cost > 0) " · " + tr(R.string.d_cost, k.cost) else "", 0, 0) { c, r -> props.guest(c, v.face, r * .9f, clock) } }) { i -> if (!d.answer(v.picks[i])) { chime?.nope(); say(tr(R.string.d_poor)) } } }
    } }
    private fun say(s: String) = pop(s, width / 2f, height * .3f)
    private fun perk(c: Canvas, q: Dream.Perk, r: Float) { when (q) {
        Dream.Perk.HEART -> art.heart(c, 0f, 0f, r, 0xFFFF4F78.toInt()); Dream.Perk.SOFT -> props.toy(c, Toy.Kind.PILLOW, r); Dream.Perk.QUICK -> art.chili(c, r * .8f); Dream.Perk.LEGS -> troupe.draw(c, Cast.SOCK, r * .85f, 1f); Dream.Perk.MAGNET -> art.magnet(c, r); Dream.Perk.SLEEPY -> props.bed(c, r * .85f, false, clock)
        Dream.Perk.COMPANY -> troupe.draw(c, Cast.FLUFF, r, 1f, 0f, clock); Dream.Perk.SWEET -> art.berry(c, r * .8f); Dream.Perk.BLANKET -> art.bubble(c, r); Dream.Perk.HUG -> { art.heart(c, -r * .4f, 0f, r * .6f, 0xFFFF8FAB.toInt()); art.heart(c, r * .4f, r * .1f, r * .7f, 0xFFFF4F78.toInt()) }; Dream.Perk.TWIN -> { c.save(); c.translate(-r * .35f, -r * .3f); props.toy(c, Toy.Kind.CRUMBS, r * .6f); c.translate(r * .8f, r * .6f); props.toy(c, Toy.Kind.CRUMBS, r * .6f); c.restore() }
    } }

    /** Dove cade sullo schermo un punto del sogno, all'altezza [up] dal pavimento. */
    private fun spot(x: Float, y: Float, up: Float): Triple<Float, Float, Float>? { val dx = x - dream.x; val dy = y - dream.y; val c = cos(dream.angle); val s = sin(dream.angle); val z = dx * c + dy * s; if (z < .12f) return null; val side = -dx * s + dy * c; return Triple(width / 2f + side / z * proj, line + (eye - up) / z * proj, proj / z) }
    private fun fx(f: Dream.Fx, x: Float, y: Float, n: Int) {
        val at = spot(x, y, .4f); val px = at?.first ?: (width / 2f); val py = at?.second ?: (height * .5f)
        when (f) {
            Dream.Fx.SHOT -> chime?.pop()
            Dream.Fx.HIT -> burst(px, py, 4, 0xFFFFE3EC.toInt(), Bit.HEART, .3f, .013f, .3f)
            Dream.Fx.CALM -> { burst(px, py, 14, 0xFFFF7FA6.toInt(), Bit.HEART, .5f, .02f, .2f); burst(px, py, 6, 0, Bit.STAR, .45f, .018f, .5f); chime?.link(n); buzz(HapticFeedbackConstants.CLOCK_TICK); glow = .6f; reach(1, dream.calmed) }
            Dream.Fx.BOSS -> { party(); burst(px, py, 40, 0xFFFFC233.toInt(), Bit.HEART, .9f, .03f, .3f); shake(.9f, .5f); chime?.win(); glow = 2f; reach(3, dream.bosses) }
            Dream.Fx.HURT -> { pain = 1f; shake(.6f); buzz(HapticFeedbackConstants.LONG_PRESS); chime?.nope() }
            Dream.Fx.BLOCK -> { burst(px, py, 6, 0xFFBFE6FF.toInt(), Bit.DOT, .4f); if (n == 1) say(tr(R.string.d_blanket)); chime?.hop() }
            Dream.Fx.PICK -> { pop("+$n", width * .5f, height * .62f, 0xFFFFD28A.toInt()); chime?.link(6); reach(6, dream.buttons) }
            Dream.Fx.HEAL -> { burst(width / 2f, height - bar, 10, 0xFFFF7FA6.toInt(), Bit.HEART, .5f, .02f, -.1f); glow = 1f; chime?.yum() }
            Dream.Fx.GOAL -> { say(tr(R.string.d_open)); party(); glow = 1.5f; chime?.win(); buzz(HapticFeedbackConstants.CONFIRM) }
            Dream.Fx.FRIEND -> { say(tr(R.string.d_friend, dream.friends[n].name)); glow = 1.5f; chime?.yum(); reach(2, dream.met) }
            Dream.Fx.SNOOZE -> { burst(px, py, 12, 0xFFFFE9A8.toInt(), Bit.STAR, .5f); say(if (dream.left > 0) tr(R.string.d_left, dream.left) else tr(R.string.d_all)); chime?.yum() }
            Dream.Fx.STOLEN -> { say(tr(R.string.d_stolen, n)); chime?.burp() }
            Dream.Fx.HUG -> { if (n == 0) { shake(.7f, .35f); burst(width / 2f, height * .5f, 60, 0xFFFF6F98.toInt(), Bit.HEART, 1.1f, .035f, 0f); glow = 1f; reach(4, dream.hugs) } else burst(px, py, 16, 0xFFFF4F86.toInt(), Bit.HEART, .6f, .022f, 0f); chime?.win() }
            Dream.Fx.SPLIT -> { burst(px, py, 8, 0xFFFFF0DC.toInt()); chime?.hop() }
        }
    }

    // ---- Disegno ----

    override fun world(c: Canvas) {
        val r = rays ?: return; val d = dream; val w = width.toFloat(); val h = height - bar + context.dp(24f); val dark = d.floor.odd == Floor.Odd.DARK
        c.drawRect(0f, 0f, w, h, sky); heaven(c, w)
        r.cast(d, eye, line * r.h / h, if (d.floor.odd == Floor.Odd.BREATH) clock + .01f else 0f); box.set(0f, 0f, w, h); c.drawBitmap(r.image, null, box, glass)
        c.save(); c.clipRect(0f, 0f, w, h); folk(c); c.restore()
        if (d.floor.odd == Floor.Odd.PARTY) c.drawColor((0x26 shl 24) or (Rays.hsv(clock * 90, .8f, 1f) and 0xFFFFFF))
        if (dark) { crisp.shader = android.graphics.RadialGradient(w / 2, h * .55f, h * .62f, intArrayOf(0x14FFE2A0, 0, 0x99050310.toInt()), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, h, crisp); crisp.shader = null }
        if (phase == Phase.READY) return dash(c, w)
        paws(c, w, h)
        if (pain > 0) c.drawColor(((90 * pain).toInt() shl 24) or 0xFF5A7A)
        dash(c, w)
        if (fall >= 0) { val k = fall; art.fill.color = 0xFF120F2C.toInt(); val q = hypot(w, height.toFloat()) * .6f; art.line.color = 0xFF120F2C.toInt(); art.line.strokeWidth = q * k * 1.1f; c.drawCircle(w / 2, height * .45f, q - q * k * .5f, art.line) }
    }
    /** Il cielo gira con lo sguardo: stelle, una luna che russa e cose che non dovrebbero volare. */
    private fun heaven(c: Canvas, w: Float) {
        val d = dream; val turn = -d.angle * proj; val wide = 6.2832f * proj
        art.fill.color = 0xB3FFFFFF.toInt(); for (i in 0 until 46) { val x = ((i * .6180339f % 1f * wide + turn) % wide + wide) % wide; if (x < w) c.drawCircle(x, line * (.04f + (i * 37 % 61) / 80f), w * (.0018f + i % 3 * .0012f + if (i % 7 == 0) sin(clock * 3 + i) * .001f else 0f), art.fill) }
        fun at(a: Float, y: Float, draw: () -> Unit) { val x = ((a * proj + turn) % wide + wide) % wide; val q = if (x > wide / 2) x - wide else x; if (q > -w * .3f && q < w * 1.3f) { c.save(); c.translate(q, line * y); draw(); c.restore() } }
        at(1.1f, .54f) { val r = w * .13f; art.fill.color = 0xFFFFF1C9.toInt(); c.drawCircle(0f, 0f, r, art.fill); art.fill.color = 0x26A06A20; c.drawCircle(r * .4f, -r * .4f, r * .2f, art.fill); c.drawCircle(-r * .5f, r * .5f, r * .13f, art.fill); art.line.color = 0xFF6A4A3A.toInt(); art.line.strokeWidth = r * .07f; for (k in -1..1 step 2) c.drawArc(k * r * .34f - r * .16f, -r * .12f, k * r * .34f + r * .16f, r * .12f, 20f, 140f, false, art.line); c.drawCircle(0f, r * .36f, r * (.09f + sin(clock * 1.7f) * .03f), art.line) }
        at(2.7f, .62f + sin(clock * .5f) * .03f) { c.rotate(sin(clock * .6f) * 12); props.guest(c, 5, w * .07f, clock) }; at(4.1f, .66f + sin(clock * .7f) * .03f) { c.rotate(180f + sin(clock * .5f) * 8); props.bed(c, w * .08f, true, clock) }; at(5.3f, .56f + sin(clock * .4f) * .04f) { props.toy(c, Toy.Kind.CRUMBS, w * .055f) }
    }

    private class Seen(val z: Float, val draw: (Canvas) -> Unit, val x: Float, val half: Float)
    private val crowd = ArrayList<Seen>()
    /** Personaggi e oggetti, dal più lontano: nitidi, e nascosti dalle pareti colonna per colonna. */
    private fun folk(c: Canvas) {
        val d = dream; crowd.clear()
        fun add(x: Float, y: Float, half: Float, up: Float, draw: (Canvas, Float, Float) -> Unit) { val (px, py, k) = spot(x, y, up) ?: return; val r = half * k; if (px < -r * 1.6f || px > width + r * 1.6f) return; crowd += Seen(proj / k, { q -> q.translate(px, py); draw(q, r, k) }, px, r * 1.6f) }
        fun shade(q: Canvas, r: Float, low: Float) { art.fill.color = 0x40180A28; q.drawOval(-r * .85f, low - r * .14f, r * .85f, low + r * .14f, art.fill) }
        for (s in d.souls + d.friends) { val fly = s.who == Cast.CLOUD || s.who == Cast.GHOST; val half = s.size / 2; val lift = half * .98f + if (fly) .16f + sin(clock * 2.4f + s.x) * .05f else abs(sin(clock * (if (s.calm) 5f else 7f) + s.x * 3)) * if (s.nap > 0) 0f else if (s.calm) .06f else .035f
            add(s.x, s.y, half, lift) { q, r, k -> shade(q, r, lift * k)
                val sq = s.hit * .16f; q.scale(1 + sq, 1 - sq); if (s.calm && !s.pal) q.rotate(sin(clock * 3f + s.x * 5) * 7)
                // Prima di tirare o scattare ci si gonfia: è l'avviso per schivare.
                if (!s.calm && s.awake && s.wait < .45f && Dream.BODY[s.who]!!.every > 0) { val g = 1 + (.45f - s.wait) * .35f; q.scale(g, g) }
                if (s.gold) { art.fill.color = 0x59FFD54F; q.drawCircle(0f, 0f, r * 1.3f, art.fill) }
                troupe.draw(q, s.who, r, if (s.calm) 1f else 0f, if (s.awake || s.calm) 0f else .7f, clock + s.x, s.tone, !s.calm)
                if (s.shut) { art.line.color = 0x66FFFFFF; art.line.strokeWidth = r * .06f; q.drawCircle(0f, 0f, r * 1.2f, art.line) }
                if (s.boss && !s.calm) { q.save(); q.translate(0f, -r * 1.25f); art.crown(q, r * .4f); q.restore() }
                if (s.nap > 0 || !s.awake && !s.calm) zed(q, r)
                if (!s.calm && !s.boss && s.hp < s.max) { art.fill.color = 0x66000000; q.drawRoundRect(-r * .6f, -r * 1.42f, r * .6f, -r * 1.28f, r * .07f, r * .07f, art.fill); art.fill.color = 0xFFFF7FA6.toInt(); q.drawRoundRect(-r * .6f, -r * 1.42f, -r * .6f + r * 1.2f * (1 - s.hp / s.max), -r * 1.28f, r * .07f, r * .07f, art.fill) } } }
        for (t in d.things) { val big = when (t.item) { Dream.Item.BED -> .52f; Dream.Item.GUEST -> .36f; Dream.Item.CLOCK, Dream.Item.GIFT -> .24f; Dream.Item.SOCK, Dream.Item.KEY -> .22f; else -> .13f }; val lift = big + if (t.item == Dream.Item.BED || t.item == Dream.Item.GUEST) 0f else .06f + sin(clock * 3 + t.x * 4) * .04f
            add(t.x, t.y, big, lift) { q, r, k -> shade(q, r, lift * k); when (t.item) {
                Dream.Item.HEART -> art.heart(q, 0f, 0f, r, 0xFFFF4F78.toInt()); Dream.Item.BUTTON -> { q.scale(abs(cos(clock * 2.4f + t.x)).coerceAtLeast(.2f), 1f); props.button(q, r) }; Dream.Item.GIFT -> { art.fill.color = 0x33FFF0A8; q.drawCircle(0f, 0f, r * 1.5f, art.fill); props.gift(q, r) }
                Dream.Item.SOCK -> { art.fill.color = 0x40FFF0A8; q.drawCircle(0f, 0f, r * 1.5f, art.fill); troupe.draw(q, Cast.SOCK, r, 1f, 0f, clock, t.n) }; Dream.Item.CLOCK -> { q.rotate(sin(clock * 38) * 7); troupe.draw(q, Cast.CLOCK, r, 0f, 0f, clock); if (t.hold > 0) { art.line.color = ACCENT; art.line.strokeWidth = r * .22f; q.drawArc(-r * 1.4f, -r * 1.4f, r * 1.4f, r * 1.4f, -90f, 360 * min(1f, t.hold), false, art.line) } }
                Dream.Item.KEY -> props.key(q, r); Dream.Item.BED -> props.bed(q, r, d.won, clock); Dream.Item.GUEST -> { props.guest(q, Dream.Event.entries[t.n % Dream.Event.entries.size].face, r, clock); if (t.hold == 0f) { type.color = -1; type.textSize = r * .7f; q.drawText("?", 0f, -r * 1.35f + sin(clock * 4) * r * .08f, type) } } } } }
        for (s in d.shots) add(s.x, s.y, s.size, .42f) { q, wide, _ -> val r = min(wide, width * .13f); if (!s.mine) art.drop(q, r * .8f) else if (s.kind == null) art.heart(q, 0f, 0f, r, 0xFFFFC7D6.toInt()) else when (s.kind) { Toy.Kind.BUBBLES -> art.bubble(q, r); Toy.Kind.CRUMBS -> { art.fill.color = 0xFFDDA25F.toInt(); q.drawCircle(0f, 0f, r * .8f, art.fill); art.fill.color = 0xFF6B3F2A.toInt(); q.drawCircle(r * .2f, 0f, r * .24f, art.fill) }
            Toy.Kind.HORN -> { art.line.color = ((200 * (s.life / s.born)).toInt() shl 24) or 0xFFE9A8; art.line.strokeWidth = r * .16f; for (i in 0..2) q.drawCircle(0f, 0f, r * (.4f + i * .3f), art.line) }; else -> { q.rotate(clock * if (s.kind == Toy.Kind.KISS) 0f else 500f); props.toy(q, s.kind, r) } } }
        crowd.sortByDescending { it.z }; val r = rays!!; val step = width.toFloat() / r.w
        for (s in crowd) {
            val a = ((s.x - s.half) / step).toInt().coerceIn(0, r.w); val b = ((s.x + s.half) / step).toInt().coerceIn(0, r.w); var i = a
            while (i < b) { while (i < b && r.deep[i] < s.z) i++; val from = i; while (i < b && r.deep[i] >= s.z) i++; if (i > from) { c.save(); c.clipRect(from * step, 0f, i * step, height.toFloat())
                val far = ((s.z - 5f) / 6f).coerceIn(0f, .8f); if (far > .05f) c.saveLayerAlpha(from * step, 0f, i * step, height.toFloat(), (255 * (1 - far)).toInt()); s.draw(c); if (far > .05f) c.restore(); c.restore() } }
        }
    }
    private fun zed(c: Canvas, r: Float) { art.line.color = 0xE6FFFFFF.toInt(); art.line.strokeWidth = r * .08f; for (i in 0..1) { val k = r * (.12f + i * .06f); val x = r * (.6f + i * .3f); val y = -r * (.9f + i * .35f) + sin(clock * 2 + i) * r * .06f; c.drawLine(x - k, y - k, x + k, y - k, art.line); c.drawLine(x + k, y - k, x - k, y + k, art.line); c.drawLine(x - k, y + k, x + k, y + k, art.line) } }

    /** Le zampe di Pip con il giocattolo in mano. */
    private fun paws(c: Canvas, w: Float, h: Float) {
        val d = dream; val s = context.dp(54f); val x = w / 2 + sin(d.walk * 2.75f) * context.dp(9f) + d.side * context.dp(10f); val y = h - context.dp(112f) + abs(cos(d.walk * 2.75f)) * context.dp(7f) - d.kick * context.dp(if (d.toy.kind == Toy.Kind.PILLOW) 58f else 22f)
        c.save(); c.translate(x, y); c.rotate(d.kick * if (d.toy.kind == Toy.Kind.PILLOW) -28f else 6f); c.save(); if (d.toy.twist == Toy.Twist.GIANT) c.scale(1.25f, 1.25f); props.toy(c, d.toy.kind, s); c.restore()
        for (k in -1..1 step 2) { art.fill.color = pip.skin.bottom; c.drawCircle(k * s * .82f, s * .72f, s * .48f, art.fill); art.fill.color = pip.skin.top; c.drawCircle(k * s * .8f, s * .64f, s * .4f, art.fill); art.fill.color = pip.skin.paw; for (i in -1..1) c.drawCircle(k * s * .8f + i * s * .19f, s * .42f, s * .085f, art.fill) }
        c.restore()
    }

    /** La barra in basso: cuori, bottoni, livello. In mezzo resta il posto per la faccia di Pip. */
    private fun dash(c: Canvas, w: Float) {
        val d = dream; val y = height - bar; val f = art.fill; val u = context.dp(1f); f.color = 0xFF2A2145.toInt(); c.drawRoundRect(-u, y, w + u, height + u * 40, u * 30, u * 30, f); f.color = 0xFF3A2F5C.toInt(); c.drawCircle(w / 2, y + u * 34, u * 56, f); c.drawRoundRect(-u, y, w + u, height + u * 40, u * 30, u * 30, art.line.apply { color = 0x26FFFFFF; strokeWidth = u })
        for (i in 0 until d.most) { val col = i % 5; art.heart(c, u * (26 + col * 21f), y + u * (if (d.most > 5) 22 + i / 5 * 19f else 30f), u * 7.5f, if (i < d.hp) 0xFFFF5A82.toInt() else 0x33FFFFFF) }
        c.save(); c.translate(u * 28, y + u * 66); props.button(c, u * 10); c.restore(); type.textAlign = Paint.Align.LEFT; type.color = text; type.textSize = context.dp(17f); c.drawText("${d.buttons}", u * 46, y + u * 72, type)
        type.textAlign = Paint.Align.RIGHT; type.textSize = context.dp(16f); c.drawText(tr(R.string.d_lv, d.level), w - u * 22, y + u * 36, type); type.textAlign = Paint.Align.CENTER
        f.color = 0x33FFFFFF; c.drawRoundRect(w - u * 122, y + u * 50, w - u * 22, y + u * 60, u * 5, u * 5, f); f.color = 0xFFFFC94F.toInt(); c.drawRoundRect(w - u * 122, y + u * 50, w - u * 122 + u * 100 * (d.xp / d.need).coerceIn(.06f, 1f), y + u * 60, u * 5, u * 5, f)
        if (d.friends.isNotEmpty()) for ((i, p) in d.friends.withIndex()) { c.save(); c.translate(w - u * (32 + i * 25), y + u * 78); troupe.draw(c, p.who, u * 9, 1f, 0f, clock + i, p.tone); c.restore() }
    }

    /** Aggiorna la mappa: solo dove si è già stati. */
    private fun draft() { val d = dream; val n = d.floor.n; for (i in chartInk.indices) chartInk[i] = if (!d.seen(i)) 0 else if (d.floor.wall[i] > 0) 0x99FFFFFF.toInt() else 0x4DB9A8FF; chart?.setPixels(chartInk, 0, n, 0, 0, n, n) }

    override fun hud(c: Canvas) {
        if (phase != Phase.PLAY || fall >= 0) return; val d = dream; val u = context.dp(1f); val w = width.toFloat(); val f = art.fill
        chart?.let { b -> val s = u * 88; val l = u * 14; val t = safeTop + u * 14; f.color = 0x59120F2C; c.drawRoundRect(l - u * 4, t - u * 4, l + s + u * 4, t + s + u * 4, u * 14, u * 14, f); box.set(l, t, l + s, t + s); c.drawBitmap(b, null, box, crisp); val k = s / d.floor.n
            fun dot(x: Float, y: Float, r: Float, ink: Int) { f.color = ink; c.drawCircle(l + x * k, t + y * k, r, f) }
            for (q in d.things) if (d.seen(q.y.toInt() * d.floor.n + q.x.toInt())) dot(q.x, q.y, u * 2.6f, when (q.item) { Dream.Item.BED -> 0xFFFFE28A.toInt(); Dream.Item.GIFT, Dream.Item.GUEST -> 0xFF8FC7FF.toInt(); Dream.Item.HEART -> 0xFFFF5A82.toInt(); Dream.Item.BUTTON -> 0; else -> ACCENT })
            for (q in d.souls) if (!q.calm && q.awake) dot(q.x, q.y, u * 2.2f, 0xFFFF7FA6.toInt())
            c.save(); c.translate(l + d.x * k, t + d.y * k); c.rotate(Math.toDegrees(d.angle.toDouble()).toFloat()); arrow(c, u * 5, -1); c.restore() }
        type.color = text; type.textSize = context.dp(14f); val goal = if (d.won) tr(R.string.d_down) else tr(d.floor.goal.title, d.left); val mid = w / 2 + u * 4; c.drawText(goal, mid, safeTop + u * 74, type)
        way?.let { a -> c.save(); c.translate(mid, safeTop + u * 94); c.rotate(Math.toDegrees((a - d.angle).toDouble()).toFloat() - 90); arrow(c, u * 10, if (d.won) 0xFFFFE28A.toInt() else ACCENT); c.restore() }
        d.souls.firstOrNull { it.boss && !it.calm }?.let { b -> f.color = 0x66120F2C; c.drawRoundRect(u * 40, safeTop + u * 112, w - u * 40, safeTop + u * 122, u * 5, u * 5, f); f.color = 0xFFFF7FA6.toInt(); c.drawRoundRect(u * 40, safeTop + u * 112, u * 40 + (w - u * 80) * (b.hp / b.max), safeTop + u * 122, u * 5, u * 5, f) }
        val o = d.floor.odd; if (banner < 3.6f && (o != Floor.Odd.PLAIN || d.depth == 1)) { val k = min(1f, min(banner * 4, (3.6f - banner) * 3)); val y = safeTop + u * 120; val lines = if (o == Floor.Odd.PLAIN) listOf(tr(R.string.d_tip1), tr(R.string.d_tip2)) else listOf(tr(o.title), tr(o.how)); type.textSize = context.dp(19f); val a = type.measureText(lines[0]); type.textSize = context.dp(15f); val half = maxOf(a, type.measureText(lines[1])) / 2 + u * 22; f.color = ((200 * k).toInt() shl 24) or 0x1D1738; c.drawRoundRect(mid - half, y, mid + half, y + u * 74, u * 24, u * 24, f)
            type.color = text; type.alpha = (255 * k).toInt(); type.textSize = context.dp(19f); c.drawText(lines[0], mid, y + u * 32, type); type.textSize = context.dp(15f); type.alpha = (205 * k).toInt(); c.drawText(lines[1], mid, y + u * 56, type); type.alpha = 255 }
        // Pulsanti: lancio, e l'abbraccione che si riempie.
        f.color = if (d.fire) 0xF2FF7440.toInt() else 0xBFFF7440.toInt(); val q = if (d.fire) u * 37 else u * 40; c.drawCircle(fx(), fy(), q, f); c.save(); c.translate(fx(), fy()); props.toy(c, d.toy.kind, u * 19); c.restore()
        val full = d.charge >= 1; f.color = if (full) 0xE6FF5A82.toInt() else 0x66120F2C; c.drawCircle(hx(), hy(), u * if (full) 28 + sin(clock * 6) * 2 else 26f, f); art.line.color = 0xFFFF9AB5.toInt(); art.line.strokeWidth = u * 3.5f; c.drawArc(hx() - u * 26, hy() - u * 26, hx() + u * 26, hy() + u * 26, -90f, 360 * d.charge, false, art.line); art.heart(c, hx(), hy() - u, u * 10, if (full) -1 else 0x99FFFFFF.toInt())
        if (stick >= 0 && moved > u * 6) { f.color = 0x26FFFFFF; c.drawCircle(sx, sy, u * 56, f); f.color = 0x8CFFFFFF.toInt(); c.drawCircle(tx, ty, u * 24, f) }
    }
    private val tip = android.graphics.Path()
    /** Freccina verso destra; la mappa e la guida la girano. */
    private fun arrow(c: Canvas, r: Float, ink: Int) { tip.rewind(); tip.moveTo(r, 0f); tip.lineTo(-r * .8f, r * .75f); tip.lineTo(-r * .4f, 0f); tip.lineTo(-r * .8f, -r * .75f); tip.close(); art.fill.color = ink; c.drawPath(tip, art.fill) }

    /** Solo per le prove. */
    internal fun put(d: Dream) { dream = d; asked = true; mount(); play() }
}

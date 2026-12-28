package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** Acchiappa le fragole: si trascina Pip, si impila la frutta e la si porta al cesto prima di sera. */
@SuppressLint("ViewConstructor")
class CatchView(ctx: Context, quit: () -> Unit) : Stage(ctx, Game.CATCH.key, quit) {
    override val quests = QuestLog(ctx, Quests.CATCH)
    private var game = Catch(2f)
    private var aim = .5f; private var hop = 9f; private var banner = 9f; private var tone = -1; private var glow = 0f; private var lean = 0f; private var dusk = 0f; private var full = 9f
    private class Fly(val kind: Catch.Kind, val x: Float, val y: Float, val to: Float, val wait: Float, var age: Float = 0f)
    private val flies = ArrayList<Fly>()
    private val sky = Paint(); private val shape = android.graphics.Path()
    override val text = if (p.dark) 0xFFFFF1E4.toInt() else 0xFF5A2F22.toInt()
    override val score get() = game.score
    override val lives get() = game.lives
    init { contentDescription = tr(R.string.catch_cd) }

    /** Altezza utile in larghezze di schermo. */
    private fun tall() = (height - safeBottom) / width.toFloat()
    private fun pool(rank: Int) = Catch.Perk.entries.take(5 + rank)

    override fun arrange(w: Int, h: Int) { seat((w * .30f).toInt()); tone = -1; place() }
    private fun place() {
        val up = if (hop < .3f) sin(hop / .3f * 3.14f) * width * .03f else 0f
        pip.pivotY = pip.height * .84f; pip.pivotX = pip.width / 2f
        pip.translationX = game.x * width - pip.width / 2f; pip.translationY = height - safeBottom - pip.height - width * .02f - up
    }
    override fun begin() { game = Catch(tall(), pool = pool(quests.rank)); aim = .5f; hop = 9f; banner = 9f; glow = 0f; lean = 0f; flies.clear() }
    override fun touch(e: MotionEvent) { if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) aim = (e.x / width).coerceIn(.08f, .92f) }

    override fun update(dt: Float) {
        val before = game.x; val pile = game.load.toList(); val top = game.head; val from = game.nest; hop += dt; banner += dt; full += dt
        flies.forEach { it.age += dt }; flies.removeAll { it.age > it.wait + .45f }
        val events = game.step(dt, aim); val go = game.x - before
        glow += ((if (game.feast > 0) 1f else 0f) - glow) * min(1f, dt * 4f); lean += (go * -14f - lean) * min(1f, dt * 9f)
        dusk += ((if (game.day == 0) 0f else 1f - game.left / game.length) - dusk) * min(1f, dt * 3f)
        pip.lookAt(go * 40f); pip.rotation = (go * 500f).coerceIn(-12f, 12f)
        val w = width.toFloat(); val px = game.x * w; val py = (tall() - .34f) * w; val high = (game.top - .05f) * w
        for (e in events) when (e) {
            Catch.Event.YUM -> { hop = 0f; burst(px, high, 4, 0xFFF0405A.toInt(), size = .009f, push = .35f); chime?.link(game.load.size); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Catch.Event.SHINE -> { hop = 0f; burst(px, high, 9, 0xFFFFC233.toInt(), Bit.STAR, .5f); chime?.link(game.load.size); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Catch.Event.FULL -> { hop = 0f; full = 0f; pop(tr(R.string.c_full), px, high); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Catch.Event.BANK -> {
                pile.forEachIndexed { i, k -> flies += Fly(k, game.x, top - (i + .5f) * Catch.LAYER, from, i * .03f) }
                pip.react(PipView.Mood.HAPPY, .6f); pop("+${game.worth}", from.coerceIn(.16f, .84f) * w, py - w * .12f, p.accentText); burst(from * w, (tall() - .16f) * w, 5 + game.banked, 0xFFFFC233.toInt(), Bit.STAR, .55f); if (game.banked >= 8) shake(.3f); chime?.win(); buzz(HapticFeedbackConstants.CONFIRM)
                reach(0, game.total); reach(1, game.banked); reach(3, game.score); reach(5, game.shiny)
            }
            Catch.Event.KNOCK -> { for (i in game.load.size until pile.size) burst(px, (top - i * Catch.LAYER) * w, 5, 0xFFF0405A.toInt(), push = .7f); shake(.5f, .12f); pop(tr(R.string.c_knock), px, high, p.accentText); chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }
            Catch.Event.MAGNET -> { pop(tr(R.string.magnet), px, high); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Catch.Event.MILK -> { pop(tr(R.string.milk), px, high); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Catch.Event.CRY -> { pip.react(PipView.Mood.WORRIED, 3f); pop(tr(R.string.c_cry), px, high); repeat(2) { burst(px + (it * 2 - 1) * w * .05f, py + w * .05f, 6, 0xFF5AA9F5.toInt(), push = .4f) }; chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }
            Catch.Event.COOL -> { pop(tr(R.string.cool), px, py); burst(px, py + w * .06f, 8, -1); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Catch.Event.CLOSE -> { pop(tr(R.string.phew), px, high); chime?.pop(); reach(4, game.closes) }
            Catch.Event.QUOTA -> { shake(.4f); pop(tr(R.string.c_quota_ok), w / 2, height * .34f); burst(w / 2, height * .34f, 20, 0xFFFF4F86.toInt(), Bit.HEART, .9f, .016f, .3f); chime?.win(); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Catch.Event.DAY -> day()
            Catch.Event.MISSED -> { pip.react(PipView.Mood.WORRIED, 1.4f); chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }
            Catch.Event.CHOOSE -> {
                reach(6, game.clean); val list = game.offers
                choose(tr(if (game.got >= game.quota) R.string.c_choose else R.string.c_missed), list.map { k -> Card(tr(k.title), tr(k.how), game.has(k), k.max) { c, r -> icon(c, k, r) } }) { i -> game.pick(list[i]); hop = 0f; day() }
            }
            Catch.Event.OUCH -> { pip.react(PipView.Mood.WORRIED, 1f); pop(tr(R.string.hot), px, py, p.accentText); hurt(px, py) }
            Catch.Event.OVER -> { hurt(px, py); end() }
        }
        place()
    }
    private fun day() { banner = 0f; dusk = 0f; reach(2, game.day) }
    private fun hurt(px: Float, py: Float) { burst(px, py + width * .06f, 14, 0xFFFF7A1A.toInt(), push = .8f); shake(.8f, .25f); chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }

    /** Disegno di un potenziamento, centrato in (0, 0). */
    private fun icon(c: Canvas, k: Catch.Perk, r: Float) {
        val f = art.fill
        when (k) {
            Catch.Perk.BASKET -> for (i in 0..2) { c.save(); c.translate(0f, r * (.75f - i * .72f)); art.berry(c, r * .46f); c.restore() }
            Catch.Perk.REACH -> { art.berry(c, r * .5f); art.line.color = ACCENT; art.line.strokeWidth = r * .16f; for (s in -1..1 step 2) { c.drawLine(s * r * .75f, 0f, s * r * 1.3f, 0f, art.line); c.drawLine(s * r * 1.3f, 0f, s * r * 1.05f, -r * .24f, art.line); c.drawLine(s * r * 1.3f, 0f, s * r * 1.05f, r * .24f, art.line) } }
            Catch.Perk.LEGS -> { art.line.color = ACCENT; art.line.strokeWidth = r * .2f; for (i in 0..2) { val x = r * (-.7f + i * .55f); c.drawLine(x, -r * .5f, x + r * .45f, 0f, art.line); c.drawLine(x + r * .45f, 0f, x, r * .5f, art.line) } }
            Catch.Perk.STARS -> art.star(c, r * .95f)
            Catch.Perk.HEART -> art.heart(c, 0f, 0f, r * .85f, 0xFFFF4F78.toInt())
            Catch.Perk.VALUE -> { art.berry(c, r * .75f); type.color = -1; type.textSize = r * .8f; c.drawText("+", 0f, r * .32f, type) }
            Catch.Perk.LATE -> { f.color = 0xFFFFC233.toInt(); c.drawCircle(0f, 0f, r * .5f, f); art.line.color = 0xFFFFC233.toInt(); art.line.strokeWidth = r * .16f; for (i in 0..7) { val a = i * .785f; c.drawLine(sin(a) * r * .72f, kotlin.math.cos(a) * r * .72f, sin(a) * r, kotlin.math.cos(a) * r, art.line) } }
            Catch.Perk.HELMET -> { f.color = 0xFF7CA8FF.toInt(); c.drawArc(-r * .85f, -r * .75f, r * .85f, r * .95f, 180f, 180f, true, f); c.drawRoundRect(-r * 1.05f, 0f, r * 1.05f, r * .26f, r * .13f, r * .13f, f); f.color = 0x66FFFFFF; c.drawCircle(-r * .35f, -r * .3f, r * .16f, f) }
            Catch.Perk.MAGNET -> art.magnet(c, r * .85f)
            Catch.Perk.BUBBLE -> { art.milk(c, r * .6f); art.bubble(c, r * 1.05f) }
        }
    }

    private val times = if (p.dark) listOf(0xFF2B1D2E to 0xFF6B3A4A, 0xFF1B1B3D to 0xFF4B3A72, 0xFF0F1A33 to 0xFF2D5068) else listOf(0xFFFFF0CF to 0xFFFFC9AE, 0xFFC9E9FF to 0xFFFFF3D6, 0xFFFFD3DE to 0xFFFFE2B8)
    private fun mix(a: Int, b: Int, t: Float): Int { fun ch(s: Int): Int { val u = a shr s and 255; return (u + ((b shr s and 255) - u) * t).toInt() shl s }; return (255 shl 24) or ch(16) or ch(8) or ch(0) }

    override fun world(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val f = art.fill; val floor = h - safeBottom - w * .075f; val storm = game.sky == Catch.Sky.STORM
        // La giornata si legge dal cielo: mattina, pieno giorno, tramonto. Il colore si ricalcola solo quando cambia davvero.
        val now = (dusk * 40).toInt() * 2 + if (storm) 1 else 0
        if (now != tone) { tone = now; val hour = (dusk * 2).coerceAtMost(1.999f); val a = times[(hour.toInt() + 1) % 3]; val b = times[(hour.toInt() + 2) % 3]; val t = hour % 1f; val grey = if (p.dark) 0xFF10141F.toInt() else 0xFFA9B4C6.toInt(); val g = if (storm) .55f else 0f
            sky.shader = LinearGradient(0f, 0f, 0f, h, mix(mix(a.first.toInt(), b.first.toInt(), t), grey, g), mix(mix(a.second.toInt(), b.second.toInt(), t), grey, g * .7f), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w, h, sky)
        if (p.dark) art.stars(c, w, h * .7f, 40, 0x80FFFFFF.toInt())
        // Il sole attraversa il cielo: è l'orologio della giornata.
        val arc = 3.14f * (.12f + .76f * dusk); val sx = w * (.5f - .42f * kotlin.math.cos(arc)); val sy = floor - h * .56f * sin(arc)
        f.color = if (p.dark) 0x26FFF3C9 else 0x59FFFFFF; c.drawCircle(sx, sy, w * .13f, f); f.color = if (p.dark) 0xCCFFF3C9.toInt() else mix(0xFFFFE07A.toInt(), 0xFFFF9A5C.toInt(), dusk); if (!storm) c.drawCircle(sx, sy, w * .085f, f)
        val blow = game.wind
        for (i in 0..4) { val s = w * (.11f + i % 3 * .04f); val span = w + 3 * s; art.cloud(c, (i * .29f * w + clock * w * (.008f + i % 3 * .005f)) % span - s, h * (.13f + (i * 3 % 5) * .1f), s, if (storm) (if (p.dark) 0x40101522 else 0x8C7F8BA3.toInt()) else if (p.dark) 0x14FFFFFF else 0x73FFFFFF) }
        for (k in 0..1) { f.color = if (p.dark) (if (k == 0) 0xFF2F4A4B else 0xFF274040).toInt() else (if (k == 0) 0xFFBCE3B0 else 0xFF9AD494).toInt(); for (i in 0..2) { val r = w * (.5f - k * .12f); c.drawCircle(w * (i * .5f + k * .2f - .05f), floor + r * (.72f + k * .12f), r, f) } }
        f.color = (if (p.dark) 0xFF1E3434 else 0xFF7CC47C).toInt(); c.drawRect(0f, floor, w, h, f)
        for (i in 0..5) { val bx = w * (.04f + i * .185f); f.color = (if (p.dark) 0xFF2C5145 else 0xFF5FAE68).toInt(); val sway = sin(clock * 1.4f + i) * w * .004f + blow * w * .05f
            for (s in -1..1) c.drawCircle(bx + s * w * .032f + sway, floor + w * (.004f - if (s == 0) .02f else 0f), w * .032f, f)
            c.save(); c.translate(bx + sway + w * (if (i % 2 == 0) .02f else -.022f), floor); art.berry(c, w * .013f); c.restore() }
        if (glow > .02f) { f.color = ((60 * glow).toInt() shl 24) or 0xFF4F86; c.drawRect(0f, 0f, w, h, f) }
        if (abs(blow) > .02f && phase == Phase.PLAY) { art.line.strokeWidth = w * .004f; for (i in 0..7) { val t = (clock * .5f + i * .37f) % 1f; val y = h * (.18f + i * .075f); val dir = if (blow > 0) 1 else -1; val x = if (dir > 0) t * 1.3f - .2f else 1.1f - t * 1.3f; art.line.color = ((110 * abs(blow) / .16f * (1 - abs(t * 2 - 1))).toInt() shl 24) or if (p.dark) 0xFFFFFF else 0x7A8CA8; c.drawLine(x * w, y, (x + dir * .13f) * w, y, art.line) } }
        if (storm && phase == Phase.PLAY) { c.save(); c.translate(w * (.5f + .36f * sin(clock * .5f)), safeTop + w * .42f); troupe.draw(c, Cast.CLOUD, w * .1f, 0f, 0f, clock); c.restore() }
        if (phase != Phase.READY) basket(c, game.nest * w, h - safeBottom - w * .03f, w * .105f)

        f.color = 0x22000000; val near = 1f - if (hop < .3f) sin(hop / .3f * 3.14f) * .25f else 0f; val x = game.x
        c.drawOval(x * w - w * .12f * near, h - safeBottom - w * .065f, x * w + w * .12f * near, h - safeBottom - w * .03f, f)
        if (game.magnet > 0) for (i in 0..2) { val t = (clock * .9f + i / 3f) % 1f; art.line.color = ((130 * (1 - abs(t * 2 - 1))).toInt() shl 24) or 0xFF5C7A; art.line.strokeWidth = w * .006f; c.drawCircle(x * w, h - safeBottom - w * .17f, w * (.34f - .2f * t), art.line) }
        for (i in game.items) {
            c.save(); c.translate(i.x * w, i.y * w)
            val r = w * .05f
            // Un'ombra a terra dice in anticipo dove cadrà.
            val k = ((i.y - tall() * .45f) / (tall() * .5f)).coerceIn(0f, 1f); if (k > 0) { f.color = ((46 * k).toInt() shl 24); val y = floor + w * .03f - i.y * w; c.drawOval(-r * k, y - r * .2f, r * k, y + r * .2f, f) }
            c.rotate(i.spin * 25f + sin(i.y * 5f) * 8f); draw(c, i.kind, r); c.restore()
        }
    }
    private val troupe = Troupe(art)
    private fun draw(c: Canvas, k: Catch.Kind, r: Float) = when (k) { Catch.Kind.BERRY -> art.berry(c, r); Catch.Kind.STAR -> art.star(c, r * (1 + sin(clock * 8f) * .07f)); Catch.Kind.CHILI -> art.chili(c, r); Catch.Kind.ONION -> troupe.draw(c, Cast.ONION, r * 1.05f, 0f, 0f, clock); Catch.Kind.MAGNET -> art.magnet(c, r); Catch.Kind.MILK -> art.milk(c, r) }

    /** Il cesto: si illumina quando c'è abbastanza frutta da consegnare. */
    private fun basket(c: Canvas, x: Float, y: Float, r: Float) {
        val f = art.fill; val ready = game.load.size >= Catch.LEAST; val hot = game.load.size >= game.cap; val k = 1f + if (ready) sin(clock * if (hot) 11f else 6f) * .04f else 0f
        if (ready) { f.color = ((70 + 40 * sin(clock * 6f)).toInt() shl 24) or 0xFFC233; c.drawCircle(x, y - r * .5f, r * 1.35f, f) }
        c.save(); c.translate(x, y); c.scale(k, k)
        art.line.color = 0xFF9C6A3C.toInt(); art.line.strokeWidth = r * .13f; c.drawArc(-r * .72f, -r * 1.75f, r * .72f, -r * .1f, 180f, 180f, false, art.line)
        val fill = min(3, game.got * 3 / maxOf(1, game.quota)); for (i in 0 until fill) { c.save(); c.translate((i - 1) * r * .5f, -r * .98f); art.berry(c, r * .32f); c.restore() }
        f.color = 0xFFC98A50.toInt(); shape.rewind(); shape.moveTo(-r, -r * .9f); shape.lineTo(r, -r * .9f); shape.lineTo(r * .76f, 0f); shape.lineTo(-r * .76f, 0f); shape.close(); c.drawPath(shape, f)
        art.line.color = 0xFFB37640.toInt(); art.line.strokeWidth = r * .07f; for (i in -2..2) c.drawLine(i * r * .36f, -r * .8f, i * r * .28f, -r * .06f, art.line); c.drawLine(-r * .86f, -r * .42f, r * .86f, -r * .42f, art.line)
        f.color = 0xFFE0A768.toInt(); c.drawRoundRect(-r * 1.1f, -r * 1.02f, r * 1.1f, -r * .72f, r * .15f, r * .15f, f); c.restore()
        if (hot) { val y2 = y - r * 2.4f + sin(clock * 9f) * r * .14f; art.line.color = ACCENT; art.line.strokeWidth = r * .2f; c.drawLine(x - r * .4f, y2, x, y2 + r * .36f, art.line); c.drawLine(x, y2 + r * .36f, x + r * .4f, y2, art.line) }
    }

    override fun hud(c: Canvas) {
        val w = width.toFloat(); val f = art.fill
        if (phase != Phase.PLAY && phase != Phase.CHOOSE) return
        // La pila ondeggia più in alto che in basso, e i frutti consegnati volano nel cesto.
        val up = if (hop < .3f) sin(hop / .3f * 3.14f) * w * .03f else 0f
        game.load.forEachIndexed { i, k -> val bend = lean * (i + 1f) * (i + 1f) * w * .0016f; c.save(); c.translate(game.x * w + bend, (game.head - (i + .5f) * Catch.LAYER) * w - up); c.rotate(lean * i * 1.6f + if (i % 2 == 0) 5f else -5f); draw(c, k, w * .036f * if (i == game.load.size - 1 && hop < .15f) 1.25f else 1f); c.restore() }
        for (q in flies) { val t = ((q.age - q.wait) / .42f).coerceIn(0f, 1f); c.save(); c.translate((q.x + (q.to - q.x) * t) * w, (q.y + (tall() - .14f - q.y) * t - sin(t * 3.14f) * .16f) * w); c.rotate(t * 260f); draw(c, q.kind, w * .034f); c.restore() }
        if (phase != Phase.PLAY) return
        if (game.milk > 0 && (game.milk > 1.5f || (game.milk * 8).toInt() % 2 == 0)) { c.save(); c.translate(game.x * w, pip.translationY + pip.height * .56f); art.bubble(c, w * .16f); c.restore() }
        // Quota del giorno e tempo che resta
        val bw = context.dp(62f); val y = safeTop + context.dp(68f); val th = context.dp(4f); val k = (game.got / maxOf(1, game.quota).toFloat()).coerceIn(0f, 1f); val done = k >= 1f; val tint = if (done) 0xFF43B97F.toInt() else 0xFFFF4F86.toInt()
        f.color = (text and 0xFFFFFF) or 0x26000000; c.drawRoundRect(w / 2 - bw, y - th, w / 2 + bw, y + th, th, th, f)
        if (k > 0) { f.color = tint; c.drawRoundRect(w / 2 - bw, y - th, w / 2 - bw + maxOf(th * 2, 2 * bw * k), y + th, th, th, f) }
        type.color = text; type.textSize = context.dp(15f); c.drawText(tr(R.string.c_status, game.day, game.got, game.quota), w / 2, y + context.dp(24f), type)
        if (game.left in .01f..6f && !done) { type.color = p.accentText; type.textSize = context.dp(20f); c.drawText("${game.left.toInt() + 1}", w / 2, y + context.dp(52f), type) }
        else if (game.combo > 1) { type.color = p.accentText; type.textSize = context.dp(18f); c.drawText("x${game.combo}", w / 2, y + context.dp(50f), type) }
        if (banner < 2.2f) {
            type.color = text; type.alpha = (255 * min(1f, (2.2f - banner) * 2.5f)).toInt(); type.textSize = context.dp(30f); c.drawText(tr(R.string.c_day, game.day), w / 2, height * .36f, type)
            type.textSize = context.dp(17f); c.drawText(when (game.sky) { Catch.Sky.WIND -> tr(R.string.c_wind); Catch.Sky.STORM -> tr(R.string.c_storm); else -> tr(R.string.c_quota, game.quota) }, w / 2, height * .36f + context.dp(30f), type); type.alpha = 255
        }
    }

    override fun prize(rank: Int) = Catch.Perk.entries.getOrNull(4 + rank)?.let { tr(R.string.q_unlock, tr(it.title)) }
    override fun rows() = listOf(tr(R.string.r_day) to "${game.day}", tr(R.string.r_fruit) to "${game.total}", tr(R.string.r_tower) to "${game.tallest}")
    override fun titleY() = if (phase == Phase.OVER) height * .27f else height * .28f
    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.tap_again) else tr(R.string.best, best) + "  ·  " + tr(R.string.tap_again))
        else listOf(tr(R.string.g_catch), tr(R.string.catch_1), tr(R.string.catch_2), tr(R.string.catch_3), tr(R.string.tap_play))
}

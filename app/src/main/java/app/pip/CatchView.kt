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

/** Acchiappa le fragole: si trascina Pip con un dito, e il cielo cambia mentre si gioca. */
@SuppressLint("ViewConstructor")
class CatchView(ctx: Context, quit: () -> Unit) : Stage(ctx, Game.CATCH.key, quit) {
    private var game = Catch(2f)
    private var x = .5f; private var aim = .5f; private var hop = 9f; private var banner = 9f; private var tone = -1; private var glow = 0f
    private val sky = Paint()
    override val text = if (p.dark) 0xFFFFF1E4.toInt() else 0xFF5A2F22.toInt()
    override val score get() = game.score
    override val lives get() = game.lives
    init { contentDescription = tr(R.string.catch_cd) }

    /** Altezza utile in larghezze di schermo. */
    private fun tall() = (height - safeBottom) / width.toFloat()

    override fun arrange(w: Int, h: Int) { seat((w * .30f).toInt()); tone = -1; place() }
    private fun place() {
        val up = if (hop < .3f) sin(hop / .3f * 3.14f) * width * .045f else 0f
        pip.pivotY = pip.height * .84f; pip.pivotX = pip.width / 2f
        pip.translationX = x * width - pip.width / 2f; pip.translationY = height - safeBottom - pip.height - width * .02f - up
    }
    override fun begin() { game = Catch(tall()); hop = 9f; banner = 9f; glow = 0f }
    override fun touch(e: MotionEvent) { if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) aim = (e.x / width).coerceIn(.1f, .9f) }

    override fun update(dt: Float) {
        val before = x; val w = width.toFloat(); hop += dt; banner += dt
        x += (aim - x) * min(1f, dt * 16f); glow += ((if (game.feast > 0) 1f else 0f) - glow) * min(1f, dt * 4f)
        pip.lookAt((x - before) * 40f); pip.rotation = ((x - before) * 500f).coerceIn(-14f, 14f)
        val px = x * w; val py = (tall() - .34f) * w
        for (e in game.step(dt, x)) when (e) {
            Catch.Event.YUM -> { hop = 0f; pip.react(PipView.Mood.HAPPY, .35f); pop("+${game.bonus}", px, py); burst(px, py + w * .06f, 6, 0xFFF0405A.toInt()); chime?.link(1 + game.streak % 8); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Catch.Event.SHINE -> { hop = 0f; pip.cuddle(); pop("+${5 * game.bonus}", px, py, p.accentText); burst(px, py + w * .06f, 10, 0xFFFFC233.toInt(), Bit.STAR, .6f); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Catch.Event.MAGNET -> { pop(tr(R.string.magnet), px, py); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Catch.Event.MILK -> { pop(tr(R.string.milk), px, py); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
            Catch.Event.COOL -> { pop(tr(R.string.cool), px, py); burst(px, py + w * .06f, 8, -1); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Catch.Event.CLOSE -> { pop(tr(R.string.phew), px, py); chime?.pop() }
            Catch.Event.FEAST -> { banner = 0f; shake(.4f); burst(px, py, 20, 0xFFFF4F86.toInt(), Bit.HEART, .9f, .016f, .3f); chime?.win(); buzz(HapticFeedbackConstants.LONG_PRESS) }
            Catch.Event.OUCH -> { pip.react(PipView.Mood.WORRIED, 1f); pop(tr(R.string.hot), px, py, p.accentText); hurt(px, py) }
            Catch.Event.OVER -> { hurt(px, py); end() }
        }
        place()
    }
    private fun hurt(px: Float, py: Float) { burst(px, py + width * .06f, 14, 0xFFFF7A1A.toInt(), push = .8f); shake(.8f, .25f); chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }

    private val times = if (p.dark) listOf(0xFF2B1D2E to 0xFF6B3A4A, 0xFF1B1B3D to 0xFF4B3A72, 0xFF0F1A33 to 0xFF2D5068) else listOf(0xFFFFF0CF to 0xFFFFC9AE, 0xFFC9E9FF to 0xFFFFF3D6, 0xFFFFD3DE to 0xFFFFE2B8)
    private fun mix(a: Int, b: Int, t: Float): Int { fun ch(s: Int): Int { val u = a shr s and 255; return (u + ((b shr s and 255) - u) * t).toInt() shl s }; return (255 shl 24) or ch(16) or ch(8) or ch(0) }

    override fun world(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val f = art.fill; val floor = h - safeBottom - w * .075f
        // Il giorno passa piano: il cielo si ricalcola solo quando il colore cambia davvero.
        val hour = game.time / 26f; val now = (hour * 40).toInt()
        if (now != tone) { tone = now; val a = times[hour.toInt() % 3]; val b = times[(hour.toInt() + 1) % 3]; val t = ((hour % 1f - .6f) / .4f).coerceIn(0f, 1f); sky.shader = LinearGradient(0f, 0f, 0f, h, mix(a.first.toInt(), b.first.toInt(), t), mix(a.second.toInt(), b.second.toInt(), t), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w, h, sky)
        if (p.dark) art.stars(c, w, h * .7f, 40, 0x80FFFFFF.toInt())
        f.color = if (p.dark) 0x33FFF3C9 else 0x66FFFFFF; c.drawCircle(w * .78f, h * .2f, w * .12f, f)
        for (i in 0..4) { val s = w * (.11f + i % 3 * .04f); val span = w + 3 * s; art.cloud(c, (i * .29f * w + clock * w * (.008f + i % 3 * .005f)) % span - s, h * (.13f + (i * 3 % 5) * .1f), s, if (p.dark) 0x14FFFFFF else 0x73FFFFFF) }
        // Colline con i cespugli di fragole
        for (k in 0..1) { f.color = if (p.dark) (if (k == 0) 0xFF2F4A4B else 0xFF274040).toInt() else (if (k == 0) 0xFFBCE3B0 else 0xFF9AD494).toInt(); for (i in 0..2) { val r = w * (.5f - k * .12f); c.drawCircle(w * (i * .5f + k * .2f - .05f), floor + r * (.72f + k * .12f), r, f) } }
        f.color = (if (p.dark) 0xFF1E3434 else 0xFF7CC47C).toInt(); c.drawRect(0f, floor, w, h, f)
        for (i in 0..5) { val bx = w * (.04f + i * .185f); f.color = (if (p.dark) 0xFF2C5145 else 0xFF5FAE68).toInt(); val sway = sin(clock * 1.4f + i) * w * .004f
            for (s in -1..1) c.drawCircle(bx + s * w * .032f + sway, floor + w * (.004f - if (s == 0) .02f else 0f), w * .032f, f)
            c.save(); c.translate(bx + sway + w * (if (i % 2 == 0) .02f else -.022f), floor); art.berry(c, w * .013f); c.restore() }
        if (glow > .02f) { f.color = ((60 * glow).toInt() shl 24) or 0xFF4F86; c.drawRect(0f, 0f, w, h, f) }

        f.color = 0x22000000; val near = 1f - if (hop < .3f) sin(hop / .3f * 3.14f) * .25f else 0f
        c.drawOval(x * w - w * .12f * near, h - safeBottom - w * .065f, x * w + w * .12f * near, h - safeBottom - w * .03f, f)
        if (game.magnet > 0) for (i in 0..2) { val t = (clock * .9f + i / 3f) % 1f; art.line.color = ((130 * (1 - abs(t * 2 - 1))).toInt() shl 24) or 0xFF5C7A; art.line.strokeWidth = w * .006f; c.drawCircle(x * w, h - safeBottom - w * .17f, w * (.34f - .2f * t), art.line) }
        for (i in game.items) {
            c.save(); c.translate(i.x * w, i.y * w)
            val r = w * .055f
            // Un'ombra a terra dice in anticipo dove cadrà.
            val k = ((i.y - tall() * .45f) / (tall() * .5f)).coerceIn(0f, 1f); if (k > 0) { f.color = ((46 * k).toInt() shl 24); val y = floor + w * .03f - i.y * w; c.drawOval(-r * k, y - r * .2f, r * k, y + r * .2f, f) }
            c.rotate(i.spin * 25f + sin(i.y * 5f) * 8f)
            when (i.kind) { Catch.Kind.BERRY -> art.berry(c, r); Catch.Kind.STAR -> art.star(c, r * (1 + sin(clock * 8f) * .07f)); Catch.Kind.CHILI -> art.chili(c, r); Catch.Kind.MAGNET -> art.magnet(c, r); Catch.Kind.MILK -> art.milk(c, r) }
            c.restore()
        }
    }

    override fun hud(c: Canvas) {
        val w = width.toFloat(); val f = art.fill
        if (phase == Phase.READY) {
            val y = titleY() + context.dp(216f); val r = w * .06f
            c.save(); c.translate(w * .2f, y); art.berry(c, r); c.translate(w * .15f, 0f); art.star(c, r); c.translate(w * .15f, 0f); art.magnet(c, r); c.translate(w * .15f, 0f); art.milk(c, r); c.translate(w * .15f, 0f); art.chili(c, r); c.restore()
        }
        if (phase != Phase.PLAY) return
        if (game.milk > 0 && (game.milk > 1.5f || (game.milk * 8).toInt() % 2 == 0)) { c.save(); c.translate(x * w, pip.translationY + pip.height * .56f); art.bubble(c, w * .16f); c.restore() }
        // La barra della festa
        val bw = context.dp(56f); val y = safeTop + context.dp(66f); val th = context.dp(3f); val k = if (game.feast > 0) game.feast / 5f else game.fill
        f.color = (text and 0xFFFFFF) or 0x26000000; c.drawRoundRect(w / 2 - bw, y - th, w / 2 + bw, y + th, th, th, f)
        if (k > 0) { f.color = 0xFFFF4F86.toInt(); c.drawRoundRect(w / 2 - bw, y - th, w / 2 - bw + maxOf(th * 2, 2 * bw * k), y + th, th, th, f) }
        art.heart(c, w / 2 + bw + context.dp(11f), y, context.dp(5f) * (1 + if (game.feast > 0) sin(clock * 12f) * .2f else 0f), 0xFFFF4F86.toInt())
        if (game.bonus > 1) { type.color = p.accentText; type.textSize = context.dp(16f); c.drawText("x${game.bonus}", w / 2, y + context.dp(24f), type) }
        if (banner < 1.6f) { type.color = text; type.textSize = context.dp(30f); type.alpha = (255 * min(1f, (1.6f - banner) * 2.5f)).toInt(); c.drawText(tr(R.string.feast), w / 2, height * .36f, type); type.alpha = 255 }
    }

    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.your_best) else tr(R.string.best, best), tr(R.string.tap_again))
        else listOf(tr(R.string.g_catch), tr(R.string.catch_1), tr(R.string.catch_2), tr(R.string.catch_3), if (best > 0) tr(R.string.best, best) else "", tr(R.string.tap_play))
}

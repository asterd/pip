package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.min
import kotlin.math.sin

/** tr(R.string.g_puff): si trascina Pip, i cuori partono da soli. */
@SuppressLint("ViewConstructor")
class PuffView(ctx: Context, quit: () -> Unit) : Stage(ctx, Game.PUFF.key, quit) {
    private var game = Puff(2f)
    private var x = .5f; private var aim = .5f; private var grab = 0f; private var banner = ""; private var bannerAge = 9f
    private val sky = Paint(); private var coats = emptyList<Bitmap>()
    override val text = if (p.dark) 0xFFF4F1FF.toInt() else 0xFF3A2F5C.toInt()
    override val score get() = game.score
    override val lives get() = game.lives
    private fun tall() = (height - safeBottom) / width.toFloat()
    init { contentDescription = tr(R.string.puff_cd) }

    override fun arrange(w: Int, h: Int) {
        seat((w * .24f).toInt())
        sky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), if (p.dark) intArrayOf(0xFF17163A.toInt(), 0xFF3B2B63.toInt(), 0xFF6B3F77.toInt()) else intArrayOf(0xFFBFD9FF.toInt(), 0xFFE3D6FF.toInt(), 0xFFFFDCE3.toInt()), null, Shader.TileMode.CLAMP)
        if (coats.isEmpty() || coats[3].width != (w * .2f * 2.6f).toInt().coerceIn(8, 700)) coats = List(4) { Art.coat(it, w * if (it == 3) .2f else .115f) }
        place()
    }
    private fun place() { pip.translationX = x * width - pip.width / 2f; pip.translationY = (tall() - .2f) * width - pip.height / 2f }

    override fun begin() { game = Puff(tall()); x = .5f; aim = .5f; bannerAge = 9f }

    /** Il trascinamento è relativo: Pip non salta sotto il dito e resta visibile. */
    override fun touch(e: MotionEvent) {
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> grab = e.x / width - aim; MotionEvent.ACTION_MOVE -> { aim = e.x / width - grab; val k = aim.coerceIn(.08f, .92f); grab += aim - k; aim = k } }
    }

    override fun update(dt: Float) {
        bannerAge += dt
        val before = x; x += (aim - x) * min(1f, dt * 18f)
        pip.lookAt((x - before) * 40f); pip.rotation = ((x - before) * 450f).coerceIn(-13f, 13f)
        val w = width.toFloat()
        for (e in game.step(dt, x)) { val px = game.atX * w; val py = game.atY * w
            when (e) {
                Puff.Event.SOFT -> {}
                Puff.Event.CALMED -> { pop("+${10 * game.bonus}", px, py - w * .06f); buzz(HapticFeedbackConstants.CLOCK_TICK) }
                Puff.Event.GIFT -> { pip.react(PipView.Mood.HAPPY, .8f); pop(when { game.triple > 8.9f -> tr(R.string.triple); game.fast > 8.9f -> tr(R.string.fast); game.bubble -> tr(R.string.bubble); else -> tr(R.string.extra_heart) }, px, py - w * .06f); buzz(HapticFeedbackConstants.CONFIRM) }
                Puff.Event.POP -> { pop(tr(R.string.pop), px, py - w * .06f); buzz(HapticFeedbackConstants.REJECT) }
                Puff.Event.OUCH -> { pip.react(PipView.Mood.WORRIED, 1f); pop(tr(R.string.ouch), px, py - w * .06f); buzz(HapticFeedbackConstants.REJECT) }
                Puff.Event.WAVE -> { banner = tr(R.string.wave, game.wave); bannerAge = 0f }
                Puff.Event.BOSS -> { banner = tr(R.string.boss); bannerAge = 0f; buzz(HapticFeedbackConstants.LONG_PRESS) }
                Puff.Event.OVER -> { buzz(HapticFeedbackConstants.REJECT); end() }
            }
        }
        place(); if (phase == Phase.PLAY) pip.alpha = if (game.safe > 0 && (game.safe * 9).toInt() % 2 == 0) .45f else 1f
    }

    override fun world(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawRect(0f, 0f, w, h, sky)
        if (p.dark) art.stars(c, w, h, 40, 0x80FFFFFF.toInt(), clock * w * .02f)
        for (i in 0..5) { val s = w * (.13f + i % 3 * .05f); art.cloud(c, ((i * 37 + 12) % 100) / 100f * w, ((i * .19f * h) + clock * w * (.03f + i % 3 * .015f)) % (h + 2 * s) - s, s, if (p.dark) 0x12FFFFFF else 0x59FFFFFF) }

        for (s in game.hearts) { c.save(); c.translate(s.x * w, s.y * w); c.rotate(s.vx * 40f); art.heart(c, 0f, 0f, w * .021f, 0xFFFF4F86.toInt()); c.restore() }
        if (coats.isNotEmpty()) for (f in game.foes) {
            val r = f.size * w; val gone = f.happy >= 0
            c.save(); c.translate(f.x * w, f.y * w + sin(f.age * 3f) * r * .06f)
            val kick = if (f.hit < .14f) 1f + (.14f - f.hit) * 1.1f else 1f
            val k = if (gone) (1f + f.happy * .25f) * min(1f, (1.3f - f.happy) * 3f) else 1f
            c.scale(k * kick, k / kick); c.rotate(sin(f.age * 2f) * 5f)
            art.fluff(c, coats[f.color], r, if (gone) 1f else 0f, ((x - f.x) * 2f).coerceIn(-1f, 1f), (f.age + f.home * 7) % 3.4f > 3.26f)
            c.restore()
            if (gone) for (i in 0..2) art.heart(c, f.x * w + (i - 1) * r * .8f + sin(f.happy * 7 + i) * r * .15f, f.y * w - r * (1f + f.happy * 1.1f), r * .2f, ((255 * (1 - f.happy / 1.3f)).toInt().coerceIn(0, 255) shl 24) or 0xFF4F86)
            else if (f.hp0 > 4) {
                val bw = r * .8f; val by = f.y * w - r * 1.32f; val bh = w * .008f
                art.fill.color = 0x33000000; c.drawRoundRect(f.x * w - bw, by - bh, f.x * w + bw, by + bh, bh, bh, art.fill)
                art.fill.color = 0xFFFF4F86.toInt(); c.drawRoundRect(f.x * w - bw, by - bh, f.x * w - bw + 2 * bw * (1 - f.hp / f.hp0.toFloat()).coerceAtLeast(.04f), by + bh, bh, bh, art.fill)
            }
        }
        for (d in game.drops) { c.save(); c.translate(d.x * w, d.y * w); c.rotate(-d.vx * 90f); art.drop(c, w * .02f); c.restore() }
        for (g in game.gifts) { c.save(); c.translate(g.x * w, g.y * w); gift(c, g.kind, w * .052f); c.restore() }
    }

    private fun gift(c: Canvas, k: Puff.Gift, r: Float) {
        art.fill.color = 0xF2FFFFFF.toInt(); c.drawCircle(0f, 0f, r, art.fill)
        when (k) {
            Puff.Gift.HEART -> art.heart(c, 0f, 0f, r * .5f, 0xFFFF4F78.toInt())
            Puff.Gift.TRIPLE -> for (i in -1..1) art.heart(c, i * r * .46f, if (i == 0) -r * .18f else r * .16f, r * .26f, 0xFFFF4F86.toInt())
            Puff.Gift.FAST -> art.star(c, r * .5f)
            Puff.Gift.BUBBLE -> { art.fill.color = 0xFF9FDDFB.toInt(); c.drawCircle(0f, 0f, r * .6f, art.fill); art.fill.color = 0xCCFFFFFF.toInt(); c.drawCircle(-r * .2f, -r * .2f, r * .14f, art.fill) }
        }
    }

    override fun hud(c: Canvas) {
        val w = width.toFloat()
        if (game.bubble && phase == Phase.PLAY) { c.save(); c.translate(x * w, game.line * w); art.bubble(c, w * .125f); c.restore() }
        if (phase != Phase.PLAY) return
        if (game.bonus > 1) { type.color = text; type.textSize = context.dp(16f); c.drawText("x${game.bonus}", w / 2, safeTop + context.dp(72f), type) }
        if (bannerAge < 1.6f) { type.color = text; type.textSize = context.dp(26f); type.alpha = (255 * min(1f, (1.6f - bannerAge) * 2.5f)).toInt(); c.drawText(banner, w / 2, height * .4f, type) }
    }

    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.wave_reached, game.wave) else tr(R.string.wave_best, game.wave, best), tr(R.string.tap_again))
        else listOf(tr(R.string.g_puff), tr(R.string.puff_1), tr(R.string.puff_2), tr(R.string.puff_3), if (best > 0) tr(R.string.best, best) else "", tr(R.string.tap_play))
}

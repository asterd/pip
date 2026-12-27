package app.pip

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Moneta, dado, numero e scelta. Il caso viene dal sistema, così non si ripete da un avvio all'altro di Pip. */
class Toss(val kind: Answer.Kind, val values: List<Int>, val words: List<String> = emptyList()) {
    fun text(c: Context) = when (kind) {
        Answer.Kind.COIN -> c.tr(if (values[0] == 0) R.string.heads else R.string.tails)
        Answer.Kind.CHOOSE -> words[values[0]]
        Answer.Kind.DICE -> if (values.size == 1) values[0].toString() else values.joinToString(" + ") + " = " + values.sum()
        else -> Brain.show(values[0].toDouble()) ?: values[0].toString()
    }

    companion object {
        val kinds = setOf(Answer.Kind.COIN, Answer.Kind.DICE, Answer.Kind.NUMBER, Answer.Kind.CHOOSE)
        private val chance = SecureRandom()
        fun of(a: Answer.Do): Toss = when (a.kind) {
            Answer.Kind.COIN -> Toss(a.kind, listOf(chance.nextInt(2)))
            Answer.Kind.DICE -> Toss(a.kind, List((a.arg.toIntOrNull() ?: 1).coerceIn(1, 6)) { 1 + chance.nextInt(6) })
            Answer.Kind.NUMBER -> a.arg.split('-').map { it.toInt() }.let { (x, y) -> Toss(a.kind, listOf(minOf(x, y) + chance.nextInt(abs(y - x) + 1))) }
            else -> a.arg.split('\n').let { Toss(a.kind, listOf(chance.nextInt(it.size)), it) }
        }
    }
}

/** La moneta che gira o il dado che rotola. Testa ha il muso di Pip, croce una stella. */
class TossView(ctx: Context, private val toss: Toss, roll: Boolean, private val ended: () -> Unit) : View(ctx) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val star = Path()
    private var t = 1f
    private val spin = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 720; interpolator = android.view.animation.DecelerateInterpolator(1.6f)
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
        addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { t = 1f; invalidate(); ended() } })
    }
    private val rolling = roll && Motion.on
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; if (rolling) t = 0f }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (rolling && t == 0f) spin.start() else ended() }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); spin.removeAllListeners(); spin.cancel() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val r = w * .44f; val lift = 4 * t * (1 - t) * w * .1f
        c.save(); c.translate(w / 2, height / 2f - lift)
        if (toss.kind == Answer.Kind.COIN) coin(c, r) else { c.rotate((1 - t) * -200f); die(c, r * .88f) }
        c.restore()
    }

    private fun coin(c: Canvas, r: Float) {
        // Mezzi giri: all'ultimo si ferma sulla faccia uscita.
        val a = (1 - t) * 5 * PI; val flat = abs(cos(a)).toFloat().coerceAtLeast(.06f)
        val heads = (toss.values[0] == 0) == (cos(a) >= 0)
        c.scale(1f, flat)
        fill.color = 0xFFE09A1F.toInt(); c.drawCircle(0f, 0f, r, fill); fill.color = 0xFFFFC94D.toInt(); c.drawCircle(0f, 0f, r * .84f, fill)
        fill.color = 0xFF8A5200.toInt()
        if (heads) {
            c.drawCircle(-r * .48f, -r * .42f, r * .19f, fill); c.drawCircle(r * .48f, -r * .42f, r * .19f, fill); c.drawCircle(0f, r * .06f, r * .56f, fill)
            fill.color = 0xFFFFE3A0.toInt(); c.drawCircle(-r * .2f, 0f, r * .09f, fill); c.drawCircle(r * .2f, 0f, r * .09f, fill); c.drawOval(-r * .1f, r * .2f, r * .1f, r * .32f, fill)
        } else {
            star.rewind()
            for (i in 0 until 10) { val q = i * PI / 5 - PI / 2; val d = r * if (i % 2 == 0) .6f else .27f; val x = (cos(q) * d).toFloat(); val y = (sin(q) * d).toFloat(); if (i == 0) star.moveTo(x, y) else star.lineTo(x, y) }
            star.close(); c.drawPath(star, fill)
        }
    }

    private fun die(c: Canvas, r: Float) {
        fill.color = ACCENT; c.drawRoundRect(-r, -r, r, r, r * .42f, r * .42f, fill); fill.color = 0xFF2A1712.toInt()
        fun dot(x: Int, y: Int) = c.drawCircle(x * r * .5f, y * r * .5f, r * .16f, fill)
        val n = if (t < .8f) 1 + (t * 14).toInt() % 6 else toss.values[0]
        if (n % 2 == 1) dot(0, 0)
        if (n > 1) { dot(-1, -1); dot(1, 1) }
        if (n > 3) { dot(1, -1); dot(-1, 1) }
        if (n == 6) { dot(-1, 0); dot(1, 0) }
    }
}

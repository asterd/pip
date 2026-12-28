package app.pip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** I personaggi imbronciati dei giochi. Si calmano, non si sconfiggono: a pace fatta sorridono. */
enum class Cast(val title: Int) {
    FLUFF(R.string.w_fluff), SHROOM(R.string.w_shroom), PUDDING(R.string.w_pudding), SNAIL(R.string.w_snail), GHOST(R.string.w_ghost), CLOCK(R.string.w_clock), CACTUS(R.string.w_cactus), SOCK(R.string.w_sock), ONION(R.string.w_onion), CLOUD(R.string.w_cloud)
}

/** Disegna i personaggi, centrati in (0, 0) e larghi circa due volte [r]. Il pelo dei batuffoli è già pettinato in [coats]. */
class Troupe(private val art: Art) {
    var coats = emptyList<Bitmap>()
    private val f = art.fill; private val l = art.line; private val s = Path(); private val box = RectF()
    fun comb(r: Float, n: Int = 3) { if (coats.size < n || abs(coats[0].width - (r * 2.6f).toInt().coerceIn(8, 700)) > 1) coats = List(n) { Art.coat(it, r) } }

    /** [joy] da 0 a 1, [look] da -1 a 1, [t] un orologio per i piccoli movimenti, [tone] la variante di colore. */
    fun draw(c: Canvas, who: Cast, r: Float, joy: Float = 0f, look: Float = 0f, t: Float = 0f, tone: Int = 0, shell: Boolean = true) {
        val blink = (t + tone * .9f) % 3.3f > 3.18f
        when (who) {
            Cast.FLUFF -> if (coats.isNotEmpty()) art.fluff(c, coats[tone % coats.size], r, joy, look, blink)
            Cast.SHROOM -> shroom(c, r, joy, look, blink, tone)
            Cast.PUDDING -> pudding(c, r, joy, look, blink, t)
            Cast.SNAIL -> snail(c, r, joy, look, blink, t, shell, tone)
            Cast.GHOST -> ghost(c, r, joy, look, blink, t)
            Cast.CLOCK -> clock(c, r, joy, look, blink, t)
            Cast.CACTUS -> cactus(c, r, joy, look, blink)
            Cast.SOCK -> sock(c, r, joy, look, blink, tone)
            Cast.ONION -> onion(c, r, joy, look, blink, t)
            Cast.CLOUD -> cloud(c, r, joy, look, blink, t)
        }
    }

    /** Il viso è uguale per tutti: occhi, sopracciglia da broncio, guance e bocca. */
    private fun face(c: Canvas, r: Float, y: Float, joy: Float, look: Float, blink: Boolean, wide: Float = .34f) {
        val ox = look * r * .14f
        for (k in -1..1 step 2) {
            val x = ox + k * r * wide
            f.color = 0x70FF4F7D; c.drawOval(x + k * r * .2f - r * .13f, y + r * .2f, x + k * r * .2f + r * .13f, y + r * .36f, f); l.color = Art.INK; l.strokeWidth = r * .09f
            if (joy > .5f) c.drawArc(x - r * .15f, y - r * .12f, x + r * .15f, y + r * .2f, 200f, 140f, false, l)
            else if (blink) c.drawLine(x - r * .13f, y, x + r * .13f, y, l)
            else { f.color = Art.INK; c.drawOval(x - r * .12f, y - r * .18f, x + r * .12f, y + r * .18f, f); f.color = -1; c.drawCircle(x + r * .04f, y - r * .08f, r * .05f, f) }
            if (joy <= .5f) c.drawLine(x - k * r * .17f, y - r * .24f, x + k * r * .17f, y - r * .37f, l)
        }
        l.strokeWidth = r * .075f; if (joy > .5f) c.drawArc(ox - r * .14f, y + r * .08f, ox + r * .14f, y + r * .36f, 15f, 150f, false, l) else c.drawArc(ox - r * .11f, y + r * .28f, ox + r * .11f, y + r * .48f, 205f, 130f, false, l)
    }
    private fun oval(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int) { f.color = color; c.drawOval(x - rx, y - ry, x + rx, y + ry, f) }

    private fun shroom(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, tone: Int) {
        f.color = 0xFFFFF0DC.toInt(); box.set(-r * .66f, -r * .3f, r * .66f, r * .98f); c.drawRoundRect(box, r * .48f, r * .48f, f); oval(c, 0f, r * .8f, r * .5f, r * .16f, 0x18A0522D)
        s.rewind(); s.moveTo(-r * 1.08f, -r * .06f); s.cubicTo(-r * 1.12f, -r * 1.35f, r * 1.12f, -r * 1.35f, r * 1.08f, -r * .06f); s.quadTo(0f, r * .2f, -r * 1.08f, -r * .06f); s.close(); f.color = intArrayOf(0xFFF0637A.toInt(), 0xFF8E7BE8.toInt(), 0xFFF59B4B.toInt())[tone % 3]; c.drawPath(s, f)
        oval(c, -r * .5f, -r * .52f, r * .19f, r * .16f, 0xE6FFFFFF.toInt()); oval(c, r * .16f, -r * .76f, r * .23f, r * .16f, 0xE6FFFFFF.toInt()); oval(c, r * .7f, -r * .36f, r * .14f, r * .14f, 0xE6FFFFFF.toInt())
        c.save(); c.scale(.86f, .86f); face(c, r, r * .36f, joy, look, blink); c.restore()
    }
    private fun pudding(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, t: Float) {
        val q = sin(t * 5f) * .03f; c.save(); c.translate(0f, r * .95f); c.scale(1 + q, 1 - q); c.translate(0f, -r * .95f); oval(c, 0f, r * .88f, r * 1.12f, r * .14f, 0xFFE9EEF7.toInt())
        s.rewind(); s.moveTo(-r * .62f, -r * .8f); s.lineTo(r * .62f, -r * .8f); s.cubicTo(r * .78f, -r * .8f, r * .95f, r * .6f, r * .96f, r * .72f); s.cubicTo(r * .9f, r * .95f, -r * .9f, r * .95f, -r * .96f, r * .72f); s.cubicTo(-r * .95f, r * .6f, -r * .78f, -r * .8f, -r * .62f, -r * .8f); s.close(); f.color = 0xFFFFD98A.toInt(); c.drawPath(s, f)
        s.rewind(); s.moveTo(-r * .66f, -r * .82f); s.quadTo(0f, -r * 1.02f, r * .66f, -r * .82f); s.lineTo(r * .8f, -r * .3f); s.quadTo(r * .62f, -r * .1f, r * .48f, -r * .36f); s.quadTo(r * .26f, -r * .2f, r * .1f, -r * .4f); s.quadTo(-r * .16f, -r * .02f, -r * .36f, -r * .38f); s.quadTo(-r * .6f, -r * .16f, -r * .8f, -r * .32f); s.close(); f.color = 0xFFB9652F.toInt(); c.drawPath(s, f)
        oval(c, -r * .3f, -r * .74f, r * .24f, r * .06f, 0x66FFFFFF); f.color = 0xFFE83E58.toInt(); c.drawCircle(0f, -r * 1.04f, r * .18f, f); l.color = 0xFF4FAE5A.toInt(); l.strokeWidth = r * .06f; c.drawLine(0f, -r * 1.2f, r * .12f, -r * 1.42f, l); face(c, r, r * .2f, joy, look, blink); c.restore()
    }
    private fun snail(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, t: Float, shell: Boolean, tone: Int) {
        val skin = 0xFFFFD3A8.toInt(); f.color = skin; box.set(-r * 1.02f, r * .46f, r * 1.05f, r * .98f); c.drawRoundRect(box, r * .26f, r * .26f, f)
        l.color = skin; l.strokeWidth = r * .1f; for (k in -1..1 step 2) { val x = -r * .42f + k * r * .24f; val y = -r * .74f + sin(t * 3f + k) * r * .05f; c.drawLine(x, -r * .2f, x + k * r * .08f, y, l); f.color = skin; c.drawCircle(x + k * r * .08f, y, r * .1f, f) }
        if (shell) { val hue = intArrayOf(0xFF7CA8FF.toInt(), 0xFFFF8FAB.toInt(), 0xFF5CC9A7.toInt())[tone % 3]; f.color = hue; c.drawCircle(r * .36f, r * .02f, r * .74f, f); l.color = 0x80FFFFFF.toInt(); l.strokeWidth = r * .13f; c.drawArc(-r * .1f, -r * .44f, r * .82f, r * .48f, 0f, 300f, false, l); c.drawArc(r * .14f, -r * .2f, r * .58f, r * .24f, 80f, 260f, false, l) }
        f.color = skin; c.drawCircle(-r * .42f, r * .2f, r * .56f, f); c.save(); c.translate(-r * .42f, 0f); c.scale(.76f, .76f); face(c, r, r * .2f, joy, look, blink, .3f); c.restore()
    }
    private fun ghost(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, t: Float) {
        s.rewind(); s.moveTo(-r * .86f, r * .8f); s.cubicTo(-r * 1.0f, -r * 1.4f, r * 1.0f, -r * 1.4f, r * .86f, r * .8f)
        for (i in 0 until 4) { val x1 = r * (.86f - (i + 1) * .43f); val mid = x1 + r * .215f; s.quadTo(mid, r * (if (i % 2 == 0) 1.15f else .72f) + sin(t * 5f + i) * r * .07f, x1, r * .8f) }
        s.close(); f.color = 0xF2F3F0FF.toInt(); c.drawPath(s, f); l.color = 0x668E7BE8; l.strokeWidth = r * .05f; c.drawPath(s, l); oval(c, -r * .34f, -r * .52f, r * .2f, r * .12f, 0x80FFFFFF.toInt()); face(c, r, r * .02f, joy, look, blink)
    }
    private fun clock(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, t: Float) {
        val ring = if (joy > .5f) sin(t * 40f) * 6f else 0f; c.save(); c.rotate(ring); l.color = 0xFF3F7F95.toInt(); l.strokeWidth = r * .13f; for (k in -1..1 step 2) c.drawLine(k * r * .5f, r * .6f, k * r * .72f, r * .96f, l)
        for (k in -1..1 step 2) { c.save(); c.translate(k * r * .56f, -r * .72f); c.rotate(k * 36f); f.color = 0xFFFFC233.toInt(); c.drawArc(-r * .36f, -r * .3f, r * .36f, r * .34f, 180f, 180f, true, f); c.restore() }
        f.color = 0xFF55B9DD.toInt(); c.drawCircle(0f, 0f, r * .88f, f); f.color = 0xFFFFFDF4.toInt(); c.drawCircle(0f, 0f, r * .7f, f); f.color = 0x553A2350; for (i in 0..11) { val a = i * PI.toFloat() / 6; c.drawCircle(cos(a) * r * .6f, sin(a) * r * .6f, r * if (i % 3 == 0) .045f else .025f, f) }
        c.scale(.8f, .8f); face(c, r, 0f, joy, look, blink, .3f); c.restore()
    }
    private fun cactus(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean) {
        val g = 0xFF62BE83.toInt(); l.color = g; l.strokeWidth = r * .34f; for (k in -1..1 step 2) { val y = if (k < 0) r * .12f else -r * .12f; c.drawLine(k * r * .5f, y, k * r * .9f, y, l); c.drawLine(k * r * .9f, y, k * r * .9f, y - r * .36f, l) }
        f.color = g; box.set(-r * .62f, -r * .98f, r * .62f, r * .8f); c.drawRoundRect(box, r * .6f, r * .6f, f); l.color = 0xCCF5FFE9.toInt(); l.strokeWidth = r * .045f
        for (i in SPINES.indices step 2) { val x = SPINES[i] * r; val y = SPINES[i + 1] * r; c.drawLine(x - r * .05f, y - r * .06f, x + r * .05f, y + r * .06f, l); c.drawLine(x + r * .05f, y - r * .06f, x - r * .05f, y + r * .06f, l) }
        f.color = 0xFFDD8458.toInt(); s.rewind(); s.moveTo(-r * .66f, r * .52f); s.lineTo(r * .66f, r * .52f); s.lineTo(r * .5f, r * 1f); s.lineTo(-r * .5f, r * 1f); s.close(); c.drawPath(s, f); f.color = 0xFFF0A077.toInt(); box.set(-r * .74f, r * .46f, r * .74f, r * .64f); c.drawRoundRect(box, r * .08f, r * .08f, f)
        // Quando fa pace, fiorisce.
        if (joy > .5f) { f.color = 0xFFFF7FA6.toInt(); for (i in 0..4) { val a = i * 1.2566f; c.drawCircle(cos(a) * r * .15f, -r * 1.02f + sin(a) * r * .15f, r * .12f, f) }; f.color = 0xFFFFD54F.toInt(); c.drawCircle(0f, -r * 1.02f, r * .09f, f) }
        c.save(); c.scale(.86f, .86f); face(c, r, -r * .22f, joy, look, blink, .31f); c.restore()
    }
    private fun sock(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, tone: Int) {
        val hue = intArrayOf(0xFFFF9A6B.toInt(), 0xFF7CA8FF.toInt(), 0xFFB08CF5.toInt())[tone % 3]; val sole = intArrayOf(0xFFFFE07A.toInt(), 0xFFFF8FAB.toInt(), 0xFF7ED6B7.toInt())[tone % 3]
        s.rewind(); s.moveTo(-r * .62f, -r * .7f); s.lineTo(r * .52f, -r * .7f); s.lineTo(r * .52f, r * .1f); s.cubicTo(r * .6f, r * .34f, r * 1.2f, r * .24f, r * 1.12f, r * .7f); s.cubicTo(r * 1.06f, r * 1.02f, r * .4f, r * .98f, -r * .1f, r * .98f); s.cubicTo(-r * .9f, r * .98f, -r * .62f, r * .2f, -r * .62f, -r * .7f); s.close(); f.color = hue; c.drawPath(s, f)
        c.save(); c.clipPath(s); oval(c, r * 1.08f, r * .74f, r * .42f, r * .42f, sole); oval(c, -r * .52f, r * .86f, r * .4f, r * .36f, sole); f.color = 0x59FFFFFF; c.drawRect(-r, -r * .46f, r, -r * .34f, f); c.restore()
        f.color = 0xFFFFFBF2.toInt(); box.set(-r * .7f, -r * 1.0f, r * .6f, -r * .62f); c.drawRoundRect(box, r * .14f, r * .14f, f); l.color = 0x33A0785A; l.strokeWidth = r * .04f; for (i in 0..4) c.drawLine(-r * .5f + i * r * .225f, -r * .92f, -r * .5f + i * r * .225f, -r * .7f, l)
        c.save(); c.translate(-r * .05f, 0f); c.scale(.84f, .84f); face(c, r, r * .06f, joy, look, blink, .3f); c.restore()
    }
    private fun onion(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, t: Float) {
        l.color = 0xFF7CC47C.toInt(); l.strokeWidth = r * .13f; for (k in -1..1) { s.rewind(); s.moveTo(0f, -r * .8f); s.quadTo(k * r * .1f, -r * 1.2f, k * r * .34f + sin(t * 2 + k) * r * .05f, -r * 1.42f); c.drawPath(s, l) }
        s.rewind(); s.moveTo(0f, -r * 1.06f); s.cubicTo(r * .16f, -r * .74f, r * 1.02f, -r * .68f, r * .98f, r * .18f); s.cubicTo(r * .94f, r * .86f, r * .3f, r * .98f, 0f, r * .98f); s.cubicTo(-r * .3f, r * .98f, -r * .94f, r * .86f, -r * .98f, r * .18f); s.cubicTo(-r * 1.02f, -r * .68f, -r * .16f, -r * .74f, 0f, -r * 1.06f); s.close(); f.color = 0xFFD9A7E8.toInt(); c.drawPath(s, f)
        l.color = 0x73FFFFFF; l.strokeWidth = r * .055f; for (k in -1..1 step 2) { s.rewind(); s.moveTo(k * r * .08f, -r * .74f); s.cubicTo(k * r * .78f, -r * .5f, k * r * .86f, r * .5f, k * r * .34f, r * .88f); c.drawPath(s, l) }
        if (joy <= .5f) for (k in -1..1 step 2) { val q = (t * .8f + if (k > 0) .5f else 0f) % 1f; oval(c, k * r * .44f, r * (.3f + q * .5f), r * .07f, r * .1f, ((230 * (1 - q)).toInt() shl 24) or 0x5AA9F5) }
        face(c, r, r * .08f, joy, look, blink)
    }
    private fun cloud(c: Canvas, r: Float, joy: Float, look: Float, blink: Boolean, t: Float) {
        val k = 1 + sin(t * 2.4f) * .02f; c.save(); c.scale(k, 1 / k); if (joy <= .5f) { l.color = 0xFFFFC233.toInt(); l.strokeWidth = r * .1f; for (q in -1..1 step 2) { val x = q * r * .5f; c.drawLine(x, r * .62f, x - r * .13f, r * .84f, l); c.drawLine(x - r * .13f, r * .84f, x + r * .07f, r * .86f, l); c.drawLine(x + r * .07f, r * .86f, x - r * .07f, r * 1.1f, l) } }
        val tint = if (joy > .5f) 0xFFFFFFFF.toInt() else 0xFFA5B2CE.toInt(); f.color = tint; c.drawCircle(-r * .62f, r * .14f, r * .48f, f); c.drawCircle(r * .64f, r * .16f, r * .46f, f); c.drawCircle(-r * .16f, -r * .3f, r * .62f, f); c.drawCircle(r * .42f, -r * .22f, r * .46f, f); box.set(-r * .8f, r * .0f, r * .8f, r * .62f); c.drawRoundRect(box, r * .3f, r * .3f, f)
        oval(c, -r * .3f, -r * .62f, r * .24f, r * .12f, 0x59FFFFFF); face(c, r, r * .04f, joy, look, blink); c.restore()
    }
    private companion object { val SPINES = floatArrayOf(-.4f, -.62f, .4f, -.6f, 0f, -.82f, -.46f, .34f, .46f, .34f, .9f, -.24f, -.9f, 0f) }
}

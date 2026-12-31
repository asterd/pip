package app.pip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * I corridoi di "Sotto il letto": un raggio per colonna, come nei giochi di una volta, ma con pareti di cuscini gonfi.
 * L'immagine è piccola e viene ingrandita morbida; il cielo resta trasparente e lo disegna chi la usa.
 * La nebbia è già dentro alle stoffe, a gradini: per ogni punto basta una lettura.
 */
class Rays(val w: Int, val h: Int) {
    val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    /** Distanza della parete in ogni colonna: chi sta dietro non si vede. */
    val deep = FloatArray(w)
    private val px = IntArray(w * h); private val foot = IntArray(w)
    private var cloths = emptyArray<IntArray>()
    var fog = 0; private set; var sky = 0; private set
    private val tall = FloatArray(SIZE) { 1.12f + .24f * sqrt(sin((it + .5f) / SIZE * PI.toFloat())) }

    /** Cuce le stoffe del piano: due pareti, un cuscino che dorme e il pavimento. */
    fun dress(f: Floor) {
        val dark = f.odd == Floor.Odd.DARK; val tint = 285 + sin(f.hue * PI.toFloat() / 180) * 38; fog = hsv(tint + 14, .42f, if (dark) .13f else .56f); sky = hsv(tint - 28, .66f, if (dark) .07f else .27f); val t = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        cloths = Array(4) { k -> t.eraseColor(0); val c = Canvas(t); if (k == 3) rug(c, f) else wall(c, f.cloth, f.hue + if (k == 1) 38 else 0, k == 2)
            val flat = IntArray(SIZE * SIZE); t.getPixels(flat, 0, SIZE, 0, 0, SIZE, SIZE); val out = IntArray(SIZE * SIZE * STEPS)
            val fr = fog shr 16 and 255; val fg = fog shr 8 and 255; val fb = fog and 255
            for (s in 0 until STEPS) { val m = (256 * min(1f, s / (STEPS - 1f)).let { it * (2 - it) }).toInt(); val q = 256 - m; for (i in flat.indices) { val p = flat[i]; out[s * SIZE * SIZE + i] = (255 shl 24) or (((p shr 16 and 255) * q + fr * m) shr 8 shl 16) or (((p shr 8 and 255) * q + fg * m) shr 8 shl 8) or (((p and 255) * q + fb * m) shr 8) } }
            out }
        t.recycle()
    }

    /** [horizon] è l'altezza dello sguardo in punti dell'immagine, [eye] quella degli occhi in caselle. */
    fun cast(d: Dream, eye: Float, horizon: Float, breath: Float) {
        val f = d.floor; val n = f.n; val grid = f.wall; val ca = cos(d.angle); val sa = sin(d.angle); val proj = w / 2f / HALF; val near = if (f.odd == Floor.Odd.DARK) 3.1f else 1.75f
        for (i in 0 until w) {
            val k = (2f * (i + .5f) / w - 1) * HALF; val dx = ca - sa * k; val dy = sa + ca * k; var mx = d.x.toInt(); var my = d.y.toInt()
            val ex = if (dx == 0f) 1e9f else kotlin.math.abs(1 / dx); val ey = if (dy == 0f) 1e9f else kotlin.math.abs(1 / dy); val gx = if (dx < 0) -1 else 1; val gy = if (dy < 0) -1 else 1
            var tx = (if (dx < 0) d.x - mx else mx + 1 - d.x) * ex; var ty = (if (dy < 0) d.y - my else my + 1 - d.y) * ey; var side = 0; var hit = 0
            while (hit == 0) { if (tx < ty) { tx += ex; mx += gx; side = 0 } else { ty += ey; my += gy; side = 1 }; hit = if (mx < 0 || my < 0 || mx >= n || my >= n) 1 else grid[my * n + mx].toInt() }
            val z = maxOf(.06f, if (side == 0) tx - ex else ty - ey); deep[i] = z; val at = if (side == 0) d.y + z * dy else d.x + z * dx; val u = ((at - at.toInt()) * SIZE).toInt().coerceIn(0, SIZE - 1)
            val unit = proj / z; val low = horizon + eye * unit; val high = low - tall[u] * (if (breath > 0) 1 + .13f * sin(breath * 2.2f + mx * 1.7f + my) else 1f) * unit
            val a = high.toInt().coerceIn(0, h); val b = low.toInt().coerceIn(0, h); foot[i] = b; val cloth = cloths[hit - 1]; val base = min(STEPS - 1, (z * near + side).toInt()) * SIZE * SIZE + u; val soft = min(STEPS - 1, (z * near + side + .5f).toInt()) * SIZE * SIZE + u
            var j = i; for (y in 0 until a) { px[j] = 0; j += w }
            // L'altezza sulla stoffa si conta dal pavimento, a virgola fissa.
            val v = (SIZE * 65536 / unit).toInt(); var q = ((low - a) * SIZE / unit * 65536).toLong().coerceAtMost(Int.MAX_VALUE.toLong()).toInt(); for (y in a until b) { px[j] = cloth[(if ((y + i) and 1 == 0) base else soft) + ((SIZE - 1 - (q shr 16 and SIZE - 1)) shl BITS)]; q -= v; j += w }
        }
        val rug = cloths[3]; val lx = ca + sa * HALF; val ly = sa - ca * HALF; val wx = -2 * sa * HALF / w; val wy = 2 * ca * HALF / w
        for (y in maxOf(0, horizon.toInt() + 1) until h) {
            val z = eye * proj / (y + .5f - horizon); val fogged = min(STEPS - 1, (z * near).toInt()) * SIZE * SIZE; val soft = min(STEPS - 1, (z * near + .5f).toInt()) * SIZE * SIZE; var u = ((d.x + lx * z) * SIZE * 512).toInt(); var v = ((d.y + ly * z) * SIZE * 512).toInt(); val su = (wx * z * SIZE * 512).toInt(); val sv = (wy * z * SIZE * 512).toInt(); var j = y * w
            for (i in 0 until w) { if (y >= foot[i]) px[j] = rug[(if ((y + i) and 1 == 0) fogged else soft) + ((v shr 10 and SIZE - 1) shl BITS) + (u shr 10 and SIZE - 1)]; j++; u += su; v += sv }
        }
        image.setPixels(px, 0, w, 0, 0, w, h)
    }

    companion object {
        /** Metà apertura dello sguardo: tangente. */
        const val HALF = .64f
        private const val BITS = 7; private const val SIZE = 1 shl BITS; private const val STEPS = 22
        fun hsv(hue: Float, s: Float, v: Float) = Color.HSVToColor(floatArrayOf((hue + 720) % 360, s, v))

        /** Cinque stoffe: imbottito, biscotto, lana, carta da parati, gelatina. Il resto lo fanno i colori. */
        fun wall(c: Canvas, cloth: Int, hue: Float, asleep: Boolean) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val s = SIZE.toFloat(); val base = hsv(hue, .44f, .96f); val deep = hsv(hue + 8, .56f, .68f); val pale = hsv(hue - 8, .2f, 1f); p.color = base; c.drawRect(0f, 0f, s, s, p); val l = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
            fun puff(x: Float, y: Float, r: Float) { p.shader = RadialGradient(x - r * .15f, y - r * .3f, r * 1.35f, intArrayOf(pale, base, deep), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); c.drawRect(x - r, y - r, x + r, y + r, p); p.shader = null }
            when (cloth) {
                0 -> { for (i in 0..1) for (j in 0..1) if (!asleep) puff(s * (.25f + i * .5f), s * (.25f + j * .5f), s * .25f); if (!asleep) for (i in 0..1) for (j in 0..1) { p.color = deep; c.drawCircle(s * (.25f + i * .5f), s * (.25f + j * .5f), s * .035f, p) } }
                1 -> { val tan = hsv(34f + hue * .04f, .48f, .93f); val brown = hsv(24f, .62f, .5f); p.shader = RadialGradient(s / 2, s * .4f, s * .75f, hsv(38f, .38f, 1f), tan, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = null; l.color = hsv(28f, .55f, .74f); l.strokeWidth = s * .03f; c.drawRoundRect(s * .06f, s * .06f, s * .94f, s * .94f, s * .12f, s * .12f, l)
                    p.color = brown; for ((x, y) in listOf(.24f to .25f, .7f to .2f, .45f to .48f, .82f to .55f, .2f to .7f, .6f to .78f)) if (!asleep || y > .6f || y < .22f) { c.drawCircle(s * x, s * y, s * .06f, p) }; p.color = base; for (i in 0..5) c.drawRect(s * (.1f + i * .15f), s * .92f, s * (.17f + i * .15f), s, p) }
                2 -> { l.strokeWidth = s * .055f; for (j in 0..8) for (i in 0..7) { val x = s * (i + .5f) / 8; val y = s * j / 8; l.color = if ((i + j * 3) % 5 == 0) pale else if (j % 4 == 2) hsv(hue + 60, .4f, .95f) else hsv(hue, .46f, .86f + (i % 2) * .08f); c.drawLine(x - s * .045f, y - s * .05f, x, y + s * .04f, l); c.drawLine(x + s * .045f, y - s * .05f, x, y + s * .04f, l) } }
                3 -> { p.color = hsv(hue, .3f, .98f); for (i in 0..3) c.drawRect(s * i / 4, 0f, s * (i + .5f) / 4, s, p); val art = Art(); if (!asleep) { art.cloud(c, s * .3f, s * .3f, s * .16f, 0xE6FFFFFF.toInt()); art.heart(c, s * .76f, s * .22f, s * .06f, hsv(hue + 150, .5f, 1f)); art.cloud(c, s * .74f, s * .74f, s * .15f, 0xE6FFFFFF.toInt()); art.heart(c, s * .24f, s * .74f, s * .06f, hsv(hue + 150, .5f, 1f)) } }
                else -> { p.shader = RadialGradient(s * .4f, s * .3f, s * .9f, intArrayOf(pale, base, hsv(hue + 14, .7f, .74f)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = null; if (!asleep) for ((x, y, r) in listOf(Triple(.25f, .3f, .1f), Triple(.7f, .22f, .06f), Triple(.62f, .62f, .13f), Triple(.2f, .76f, .06f), Triple(.86f, .84f, .05f))) { p.color = 0x40FFFFFF; c.drawCircle(s * x, s * y, s * r, p); p.color = 0xB3FFFFFF.toInt(); c.drawCircle(s * (x - r * .35f), s * (y - r * .35f), s * r * .22f, p) } }
            }
            if (asleep) { if (cloth == 0) puff(s / 2, s / 2, s / 2); val ink = 0xFF4A2A3A.toInt(); l.color = ink; l.strokeWidth = s * .035f; for (k in -1..1 step 2) { c.drawArc(s * (.5f + k * .2f) - s * .09f, s * .36f, s * (.5f + k * .2f) + s * .09f, s * .5f, 20f, 140f, false, l); p.color = 0x66FF4F7D; c.drawOval(s * (.5f + k * .3f) - s * .08f, s * .54f, s * (.5f + k * .3f) + s * .08f, s * .63f, p) }; l.strokeWidth = s * .03f; c.drawArc(s * .44f, s * .52f, s * .56f, s * .64f, 20f, 140f, false, l) }
            // Ombra dove il cuscino tocca terra e il vicino.
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, s, intArrayOf(0x33000000, 0, 0, 0x66201030), floatArrayOf(0f, .12f, .72f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = android.graphics.LinearGradient(0f, 0f, s, 0f, intArrayOf(0x4D201030, 0, 0, 0x4D201030), floatArrayOf(0f, .1f, .9f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = null
        }
        /** Il tappeto: quattro toppe cucite. */
        fun rug(c: Canvas, f: Floor) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val s = SIZE.toFloat(); val l = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = s * .018f; strokeCap = Paint.Cap.ROUND; pathEffect = android.graphics.DashPathEffect(floatArrayOf(s * .05f, s * .045f), 0f) }
            for (i in 0..1) for (j in 0..1) { val x = i * s / 2; val y = j * s / 2; p.color = hsv(f.hue + 165 + (i xor j) * 26, .3f, .8f - (i xor j) * .1f); c.drawRect(x, y, x + s / 2, y + s / 2, p); p.color = 0x1FFFFFFF; if ((i xor j) == 0) for (k in 0..8) c.drawCircle(x + s * (.09f + k % 3 * .16f), y + s * (.09f + k / 3 * .16f), s * .032f, p) else for (k in 0..3) c.drawRect(x, y + s * (.03f + k * .125f), x + s / 2, y + s * (.075f + k * .125f), p)
                l.color = 0x80FFFFFF.toInt(); c.drawRect(x + s * .03f, y + s * .03f, x + s * .47f, y + s * .47f, l) }
        }
    }
}

/** I giocattoli e gli oggetti del sogno, centrati in (0, 0) e larghi circa due volte [r]. */
class Props(private val art: Art) {
    private val f = art.fill; private val l = art.line; private val s = Path()
    private fun oval(c: Canvas, x: Float, y: Float, a: Float, b: Float, k: Int) { f.color = k; c.drawOval(x - a, y - b, x + a, y + b, f) }
    private fun slab(c: Canvas, x: Float, y: Float, a: Float, b: Float, q: Float, k: Int) { f.color = k; c.drawRoundRect(x - a, y - b, x + a, y + b, q, q, f) }

    fun toy(c: Canvas, k: Toy.Kind, r: Float) { when (k) {
        Toy.Kind.PILLOW -> { s.rewind(); s.moveTo(-r, -r * .7f); s.quadTo(0f, -r * .45f, r, -r * .7f); s.quadTo(r * .78f, 0f, r, r * .7f); s.quadTo(0f, r * .45f, -r, r * .7f); s.quadTo(-r * .78f, 0f, -r, -r * .7f); s.close(); f.color = 0xFFFFF4E8.toInt(); c.drawPath(s, f); l.color = 0xFFFFB3C4.toInt(); l.strokeWidth = r * .08f; c.drawPath(s, l); art.heart(c, 0f, 0f, r * .26f, 0xFFFF8FAB.toInt()) }
        Toy.Kind.BUBBLES -> { l.color = 0xFFB079F0.toInt(); l.strokeWidth = r * .17f; c.drawLine(-r * .1f, r * .1f, -r * .6f, r * .95f, l); l.color = 0xFF7CD5F5.toInt(); l.strokeWidth = r * .15f; c.drawCircle(r * .16f, -r * .32f, r * .48f, l); f.color = 0x4DBDF0FF; c.drawCircle(r * .16f, -r * .32f, r * .42f, f); c.save(); c.translate(r * .8f, r * .35f); art.bubble(c, r * .24f); c.restore() }
        Toy.Kind.CRUMBS -> { f.color = 0xFFDDA25F.toInt(); c.drawCircle(0f, 0f, r * .9f, f); f.color = 0xFFF0C081.toInt(); c.drawCircle(-r * .06f, -r * .08f, r * .76f, f); f.color = 0xFF6B3F2A.toInt(); for ((x, y) in listOf(-.4f to -.3f, .25f to -.42f, .45f to .16f, -.1f to .1f, -.42f to .4f, .14f to .52f)) c.drawCircle(x * r, y * r, r * .12f, f); f.color = 0xFFDDA25F.toInt(); c.drawCircle(r * .98f, -r * .62f, r * .13f, f); c.drawCircle(r * 1.08f, -r * .24f, r * .08f, f) }
        Toy.Kind.YARN -> { f.color = 0xFFFF8A5C.toInt(); c.drawCircle(0f, 0f, r * .86f, f); l.color = 0x99FFFFFF.toInt(); l.strokeWidth = r * .07f; for (i in 0..3) c.drawArc(-r * (.8f - i * .1f), -r * (.75f - i * .32f), r * (.8f - i * .1f), r * (.95f - i * .1f), 205f, 125f, false, l); l.color = 0xFFFF8A5C.toInt(); l.strokeWidth = r * .1f; s.rewind(); s.moveTo(r * .6f, r * .6f); s.quadTo(r * 1.2f, r * .8f, r * .95f, r * 1.1f); c.drawPath(s, l) }
        Toy.Kind.KISS -> { f.color = 0xFFF0466E.toInt(); s.rewind(); s.moveTo(-r, 0f); s.cubicTo(-r * .6f, -r * .85f, -r * .2f, -r * .75f, 0f, -r * .42f); s.cubicTo(r * .2f, -r * .75f, r * .6f, -r * .85f, r, 0f); s.cubicTo(r * .5f, r * .9f, -r * .5f, r * .9f, -r, 0f); s.close(); c.drawPath(s, f); l.color = 0xFFB92549.toInt(); l.strokeWidth = r * .09f; s.rewind(); s.moveTo(-r * .82f, 0f); s.quadTo(-r * .3f, r * .12f, 0f, -r * .04f); s.quadTo(r * .3f, r * .12f, r * .82f, 0f); c.drawPath(s, l); oval(c, -r * .34f, r * .36f, r * .2f, r * .08f, 0x80FFFFFF.toInt()) }
        Toy.Kind.HORN -> { f.color = 0xFFFFC94F.toInt(); s.rewind(); s.moveTo(-r * .9f, r * .16f); s.quadTo(r * .1f, r * .1f, r * .7f, r * .75f); s.lineTo(r * .7f, -r * .75f); s.quadTo(r * .1f, -r * .1f, -r * .9f, -r * .16f); s.close(); c.drawPath(s, f); oval(c, r * .7f, 0f, r * .2f, r * .76f, 0xFFE59A1C.toInt()); l.color = 0xFFE59A1C.toInt(); l.strokeWidth = r * .14f; c.drawLine(-r * .95f, -r * .16f, -r * .95f, r * .16f, l); l.color = 0xFFFF7FA6.toInt(); l.strokeWidth = r * .09f; c.drawLine(-r * .3f, r * .12f, -r * .36f, r * .6f, l) }
    } }
    fun button(c: Canvas, r: Float) { f.color = 0xFFE07B45.toInt(); c.drawCircle(0f, 0f, r, f); f.color = 0xFFFFB07C.toInt(); c.drawCircle(0f, 0f, r * .8f, f); f.color = 0xFF8A3F1C.toInt(); for (i in 0..3) c.drawCircle((i % 2 - .5f) * r * .5f, (i / 2 - .5f) * r * .5f, r * .11f, f) }
    fun gift(c: Canvas, r: Float) { slab(c, 0f, r * .25f, r * .85f, r * .7f, r * .14f, 0xFF7CA8FF.toInt()); slab(c, 0f, -r * .4f, r * .95f, r * .2f, r * .1f, 0xFF5C86E8.toInt()); f.color = 0xFFFFC94F.toInt(); c.drawRect(-r * .13f, -r * .6f, r * .13f, r * .95f, f); oval(c, -r * .3f, -r * .76f, r * .28f, r * .18f, 0xFFFFC94F.toInt()); oval(c, r * .3f, -r * .76f, r * .28f, r * .18f, 0xFFFFC94F.toInt()) }
    fun key(c: Canvas, r: Float) { l.color = 0xFFFFC233.toInt(); l.strokeWidth = r * .22f; c.drawCircle(0f, -r * .45f, r * .36f, l); c.drawLine(0f, -r * .1f, 0f, r * .85f, l); c.drawLine(0f, r * .82f, r * .34f, r * .82f, l); c.drawLine(0f, r * .5f, r * .26f, r * .5f, l) }
    /** Il letto che porta al piano di sotto: si illumina quando si può scendere. */
    fun bed(c: Canvas, r: Float, on: Boolean, t: Float) {
        if (on) { f.color = 0x33FFF0A8; for (i in 0..2) c.drawCircle(0f, 0f, r * (1.1f + i * .22f + sin(t * 3 + i) * .05f), f) }
        slab(c, 0f, r * .1f, r * 1.02f, r * .78f, r * .3f, 0xFFB97748.toInt()); slab(c, 0f, r * .5f, r * 1.0f, r * .34f, r * .2f, 0xFFFFF4E8.toInt()); slab(c, 0f, r * .1f, r * .56f, r * .28f, r * .2f, -1); slab(c, 0f, r * .62f, r * 1.0f, r * .34f, r * .2f, 0xFFB79BFF.toInt()); for (i in -1..1) { c.save(); c.translate(i * r * .56f, r * .62f); art.star(c, r * .11f); c.restore() }
        if (!on) { l.color = 0xFFFFFFFF.toInt(); l.strokeWidth = r * .09f; for (i in 0..1) { val k = r * (.16f + i * .1f); val x = r * (.3f + i * .34f); val y = -r * (.62f + i * .34f) + sin(t * 2 + i) * r * .05f; c.drawLine(x - k, y - k, x + k, y - k, l); c.drawLine(x + k, y - k, x - k, y + k, l); c.drawLine(x - k, y + k, x + k, y + k, l) } }
    }
    private fun eyes(c: Canvas, y: Float, r: Float, gap: Float = .26f) { for (k in -1..1 step 2) { oval(c, k * r * gap, y, r * .09f, r * .13f, Art.INK); f.color = -1; c.drawCircle(k * r * gap + r * .03f, y - r * .05f, r * .035f, f); oval(c, k * r * (gap + .17f), y + r * .18f, r * .1f, r * .06f, 0x70FF4F7D) }; l.color = Art.INK; l.strokeWidth = r * .055f; c.drawArc(-r * .1f, y + r * .06f, r * .1f, y + r * .24f, 15f, 150f, false, l) }
    /** Chi si incontra per strada, nell'ordine di [Dream.Event]. */
    fun guest(c: Canvas, i: Int, r: Float, t: Float) { val sway = sin(t * 2f) * 4f; c.save(); c.rotate(sway, 0f, r); when (i) {
        0 -> { slab(c, 0f, r * .2f, r * .72f, r * .78f, r * .16f, 0xFFC98544.toInt()); oval(c, -r * .32f, -r * .5f, r * .5f, r * .4f, 0xFFC98544.toInt()); oval(c, r * .32f, -r * .5f, r * .5f, r * .4f, 0xFFC98544.toInt()); slab(c, 0f, r * .16f, r * .58f, r * .68f, r * .14f, 0xFFFFDFA6.toInt()); oval(c, -r * .28f, -r * .48f, r * .38f, r * .28f, 0xFFFFDFA6.toInt()); oval(c, r * .28f, -r * .48f, r * .38f, r * .28f, 0xFFFFDFA6.toInt()); slab(c, r * .2f, -r * .34f, r * .2f, r * .14f, r * .04f, 0xFFFFF27A.toInt()); eyes(c, r * .1f, r) }
        1 -> { oval(c, 0f, r * .5f, r * .8f, r * .5f, 0xFF7A5BE0.toInt()); oval(c, 0f, r * .42f, r * .62f, r * .44f, 0xFFFFD84F.toInt()); f.color = 0xFFFFD84F.toInt(); c.drawCircle(0f, -r * .3f, r * .52f, f); oval(c, 0f, -r * .1f, r * .3f, r * .12f, 0xFFFF8A3C.toInt()); for (k in -1..1 step 2) oval(c, k * r * .24f, -r * .4f, r * .08f, r * .12f, Art.INK); s.rewind(); s.moveTo(-r * .4f, -r * .7f); s.lineTo(r * .4f, -r * .7f); s.lineTo(r * .1f, -r * 1.5f); s.close(); f.color = 0xFF7A5BE0.toInt(); c.drawPath(s, f); c.save(); c.translate(r * .02f, -r * .95f); art.star(c, r * .13f); c.restore() }
        2 -> { l.color = 0xFF8D6BE8.toInt(); l.strokeWidth = r * .12f; c.drawLine(0f, -r * .2f, 0f, r * .85f, l); oval(c, 0f, r * .9f, r * .5f, r * .12f, 0xFF6B4CC8.toInt()); f.color = 0x40FFF2A8; c.drawCircle(0f, -r * .1f, r * 1.1f, f); s.rewind(); s.moveTo(-r * .42f, -r); s.lineTo(r * .42f, -r); s.lineTo(r * .76f, r * .1f); s.lineTo(-r * .76f, r * .1f); s.close(); f.color = 0xFFFFE28A.toInt(); c.drawPath(s, f); eyes(c, -r * .4f, r) }
        3 -> for (k in 2 downTo 0) { c.save(); c.translate((k - 1) * r * .5f, r * (.3f - k * .1f)); c.scale(.62f, .62f); slab(c, 0f, 0f, r * .8f, r * .62f, r * .34f, intArrayOf(0xFFFFB3C4.toInt(), 0xFFB9D4FF.toInt(), 0xFFC7F0D2.toInt())[k]); eyes(c, -r * .05f, r); c.restore() }
        4 -> { Troupe(art).draw(c, Cast.SOCK, r * .82f, 1f, 0f, t, 1) }
        5 -> { oval(c, 0f, r * .25f, r * .74f, r * .66f, 0xFF7ED6B7.toInt()); l.color = 0xFF7ED6B7.toInt(); l.strokeWidth = r * .15f; c.drawArc(r * .5f, -r * .1f, r * 1.1f, r * .6f, 270f, 190f, false, l); s.rewind(); s.moveTo(-r * .6f, r * .3f); s.quadTo(-r * .95f, r * .2f, -r * 1.02f, -r * .25f); c.drawPath(s, l); oval(c, 0f, -r * .38f, r * .42f, r * .13f, 0xFF58B896.toInt()); f.color = 0xFFFF8FAB.toInt(); c.drawCircle(0f, -r * .56f, r * .12f, f); l.color = 0x99FFFFFF.toInt(); l.strokeWidth = r * .07f; for (k in 0..1) c.drawArc(-r * (1.2f - k * .1f), -r * (.75f + k * .3f), -r * (.9f - k * .1f), -r * (.4f + k * .3f), 90f + k * 180, 180f, false, l); eyes(c, r * .2f, r) }
        6 -> { oval(c, 0f, 0f, r * .72f, r * 1.0f, 0xFFFFC94F.toInt()); oval(c, 0f, 0f, r * .58f, r * .85f, 0xFFCDEBFF.toInt()); oval(c, r * .02f, r * .24f, r * .42f, r * .4f, 0xFFFF9A6B.toInt()); f.color = 0xFFFF9A6B.toInt(); for (k in -1..1 step 2) c.drawCircle(k * r * .28f, -r * .12f, r * .13f, f); eyes(c, r * .18f, r, .17f); l.color = 0xB3FFFFFF.toInt(); l.strokeWidth = r * .06f; c.drawLine(-r * .34f, -r * .3f, -r * .1f, -r * .62f, l) }
        else -> { bed(c, r * .8f, true, t); eyes(c, r * .1f, r) }
    }; c.restore() }
}

package app.pip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Disegni condivisi dai giochi. Tutto parte dal centro e da un raggio [r]. */
class Art {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val shape = Path()

    fun berry(c: Canvas, r: Float) {
        fill.color = 0xFFF0405A.toInt()
        shape.rewind(); shape.moveTo(0f, r * 1.1f); shape.cubicTo(-r * 1.5f, r * .1f, -r * 1.0f, -r * .9f, 0f, -r * .6f); shape.cubicTo(r * 1.0f, -r * .9f, r * 1.5f, r * .1f, 0f, r * 1.1f)
        c.drawPath(shape, fill)
        fill.color = 0xFFFFD9A0.toInt()
        for (i in seeds.indices step 2) c.drawOval(seeds[i] * r - r * .05f, seeds[i + 1] * r - r * .09f, seeds[i] * r + r * .05f, seeds[i + 1] * r + r * .09f, fill)
        line.color = 0xFF4FAE5A.toInt(); line.strokeWidth = r * .24f
        for (a in leaves) c.drawLine(0f, -r * .72f, a * r, -r * .5f, line)
        c.drawLine(0f, -r * .72f, 0f, -r * 1.05f, line)
    }

    fun star(c: Canvas, r: Float) {
        shape.rewind()
        for (i in 0 until 10) { val a = (-PI / 2 + i * PI / 5).toFloat(); val k = if (i % 2 == 0) r * 1.1f else r * .56f; if (i == 0) shape.moveTo(cos(a) * k, sin(a) * k) else shape.lineTo(cos(a) * k, sin(a) * k) }
        shape.close(); fill.color = 0xFFFFC233.toInt(); c.drawPath(shape, fill)
        line.color = 0xFFFFC233.toInt(); line.strokeWidth = r * .24f; c.drawPath(shape, line)
    }

    fun chili(c: Canvas, r: Float) {
        fill.color = 0xFFC01F2E.toInt()
        shape.rewind(); shape.moveTo(-r * .45f, -r * .75f); shape.cubicTo(-r * .5f, r * .3f, -r * .1f, r * 1.0f, r * .95f, r * 1.15f)
        shape.cubicTo(r * .45f, r * .5f, r * .55f, -r * .1f, r * .4f, -r * .75f); shape.close(); c.drawPath(shape, fill)
        line.color = 0xFF3C8F48.toInt(); line.strokeWidth = r * .26f; c.drawLine(-r * .38f, -r * .8f, r * .32f, -r * .8f, line); c.drawLine(0f, -r * .8f, -r * .12f, -r * 1.2f, line)
    }

    fun heart(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        fill.color = color
        shape.rewind(); shape.moveTo(x, y + s); shape.cubicTo(x - s * 1.7f, y - s * .1f, x - s * .8f, y - s * 1.3f, x, y - s * .4f)
        shape.cubicTo(x + s * .8f, y - s * 1.3f, x + s * 1.7f, y - s * .1f, x, y + s); c.drawPath(shape, fill)
    }

    fun drop(c: Canvas, r: Float) {
        fill.color = 0xFF5AA9F5.toInt()
        shape.rewind(); shape.moveTo(0f, -r * 1.5f); shape.cubicTo(r * .3f, -r * .7f, r, -r * .2f, r, r * .25f); shape.cubicTo(r, r * 1.2f, -r, r * 1.2f, -r, r * .25f); shape.cubicTo(-r, -r * .2f, -r * .3f, -r * .7f, 0f, -r * 1.5f)
        c.drawPath(shape, fill); fill.color = 0x99FFFFFF.toInt(); c.drawOval(-r * .55f, -r * .1f, -r * .2f, r * .5f, fill)
    }

    fun bubble(c: Canvas, r: Float) {
        fill.color = 0x3A8FE3FF; c.drawCircle(0f, 0f, r, fill)
        line.color = 0xCCFFFFFF.toInt(); line.strokeWidth = r * .07f; c.drawCircle(0f, 0f, r, line)
        line.strokeWidth = r * .11f; c.drawArc(-r * .74f, -r * .74f, r * .74f, r * .74f, 195f, 50f, false, line)
    }

    fun cloud(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        fill.color = color; c.save(); c.translate(x, y); c.scale(s, s); c.drawPath(puff, fill); c.restore()
    }
    fun magnet(c: Canvas, r: Float) {
        line.strokeCap = Paint.Cap.BUTT; line.strokeWidth = r * .5f; line.color = 0xFFE8465E.toInt()
        shape.rewind(); shape.moveTo(-r * .6f, r * .55f); shape.lineTo(-r * .6f, -r * .1f); shape.arcTo(-r * .6f, -r * .75f, r * .6f, r * .45f, 180f, 180f, false); shape.lineTo(r * .6f, r * .55f); c.drawPath(shape, line)
        line.color = 0xFFF4F6FA.toInt(); for (s in -1..1 step 2) c.drawLine(s * r * .6f, r * .5f, s * r * .6f, r * .95f, line)
        line.strokeCap = Paint.Cap.ROUND
    }
    fun milk(c: Canvas, r: Float) {
        fill.color = 0xFF9CC7F2.toInt(); c.drawRoundRect(-r * .62f, -r * .75f, r * .62f, r * 1.05f, r * .26f, r * .26f, fill)
        fill.color = -1; c.drawRoundRect(-r * .5f, -r * .4f, r * .5f, r * .93f, r * .2f, r * .2f, fill)
        heart(c, 0f, r * .28f, r * .26f, 0xFFFF7FA6.toInt()); line.color = 0xFFFF7440.toInt(); line.strokeWidth = r * .16f; c.drawLine(r * .1f, -r * .45f, r * .38f, -r * 1.2f, line)
    }
    fun moon(c: Canvas, x: Float, y: Float, r: Float) {
        crescent.rewind(); crescent.addCircle(x, y, r, Path.Direction.CW); bite.rewind(); bite.addCircle(x - r * .5f, y - r * .25f, r * .85f, Path.Direction.CW); crescent.op(bite, Path.Op.DIFFERENCE)
        fill.color = 0xFFFFF0C2.toInt(); c.drawPath(crescent, fill)
    }
    private val crescent = Path(); private val bite = Path()
    /** Corolla di girasole dietro a un batuffolo. */
    fun petals(c: Canvas, r: Float, color: Int = 0xFFFFB52E.toInt()) {
        fill.color = color
        for (i in 0 until 12) { c.save(); c.rotate(i * 30f); c.drawOval(-r * .24f, -r * 1.55f, r * .24f, -r * .7f, fill); c.restore() }
    }
    /** Berretto da notte col pompon. */
    fun nightcap(c: Canvas, r: Float) {
        fill.color = 0xFF5B7BE0.toInt(); shape.rewind(); shape.moveTo(-r * .72f, -r * .62f); shape.quadTo(-r * .2f, -r * 1.9f, r * 1.05f, -r * 1.05f); shape.quadTo(r * .5f, -r * 1.1f, r * .66f, -r * .66f); shape.close(); c.drawPath(shape, fill)
        line.color = -1; line.strokeWidth = r * .24f; c.drawLine(-r * .68f, -r * .64f, r * .66f, -r * .66f, line); fill.color = -1; c.drawCircle(r * 1.06f, -r * .98f, r * .2f, fill)
    }

    /** Sagoma unica: con cerchi separati, in trasparenza si vedrebbero le sovrapposizioni. */
    private val puff = Path().apply {
        addRoundRect(-1f, -.1f, 1f, .36f, .23f, .23f, Path.Direction.CW)
        for ((x, y, r) in listOf(Triple(-.42f, -.02f, .3f), Triple(.08f, -.16f, .42f), Triple(.56f, .02f, .26f))) op(Path().apply { addCircle(x, y, r, Path.Direction.CW) }, Path.Op.UNION)
    }
    /** Stelle sparse, sempre negli stessi punti; [shift] le fa scorrere. */
    fun stars(c: Canvas, w: Float, h: Float, n: Int, color: Int, shift: Float = 0f) {
        fill.color = color; val rnd = Random(4)
        for (i in 0 until n) { val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h; c.drawCircle(x, (y + shift * (1 + i % 3)) % h, w * (.002f + i % 3 * .0011f), fill) }
    }

    /** Batuffolo: pelo già pettinato in [coat] e faccia sopra. [joy] da 0 (imbronciato) a 1 (felice). */
    fun fluff(c: Canvas, coat: Bitmap, r: Float, joy: Float, look: Float, blink: Boolean, spikes: Boolean = false) {
        if (spikes) {
            fill.color = 0xFF6A4B3E.toInt()
            for (i in 0..8) {
                val a = (PI + PI * (i + .5) / 9).toFloat(); val b = .17f
                shape.rewind(); shape.moveTo(cos(a - b) * r * .9f, sin(a - b) * r * .9f); shape.lineTo(cos(a) * r * 1.42f, sin(a) * r * 1.42f); shape.lineTo(cos(a + b) * r * .9f, sin(a + b) * r * .9f); shape.close(); c.drawPath(shape, fill)
            }
        }
        val h = r * 1.3f; box.set(-h, -h, h, h); c.drawBitmap(coat, null, box, smooth)
        val ox = look * r * .14f; val ey = r * .02f
        for (s in -1..1 step 2) {
            val x = ox + s * r * .34f
            fill.color = 0x70FF4F7D; c.drawOval(x + s * r * .2f - r * .14f, ey + r * .2f, x + s * r * .2f + r * .14f, ey + r * .38f, fill)
            line.color = INK
            if (joy > .5f || blink) { line.strokeWidth = r * .09f; if (joy > .5f) c.drawArc(x - r * .15f, ey - r * .12f, x + r * .15f, ey + r * .2f, 200f, 140f, false, line) else c.drawLine(x - r * .13f, ey, x + r * .13f, ey, line) }
            else { fill.color = INK; c.drawOval(x - r * .13f, ey - r * .19f, x + r * .13f, ey + r * .19f, fill); fill.color = -1; c.drawCircle(x + r * .04f, ey - r * .08f, r * .052f, fill) }
            if (joy <= .5f) { line.strokeWidth = r * .09f; c.drawLine(x - s * r * .17f, ey - r * .24f, x + s * r * .17f, ey - r * .38f, line) }
        }
        line.strokeWidth = r * .075f
        if (joy > .5f) c.drawArc(ox - r * .14f, ey + r * .08f, ox + r * .14f, ey + r * .36f, 15f, 150f, false, line)
        else c.drawArc(ox - r * .11f, ey + r * .3f, ox + r * .11f, ey + r * .5f, 205f, 130f, false, line)
    }
    private val box = android.graphics.RectF()

    companion object {
        const val INK = 0xFF2A1712.toInt()
        private val seeds = floatArrayOf(-.45f, -.15f, .1f, -.2f, .55f, -.05f, -.2f, .25f, .3f, .3f, 0f, .65f)
        private val leaves = floatArrayOf(-.55f, -.28f, .28f, .55f)
        /** Chiaro e scuro del pelo: menta, lilla, pesca, nuvolone, riccio, oro. */
        private val tones = arrayOf(0xFFD6FFF0 to 0xFF5CC9A7, 0xFFEBDDFF to 0xFF9C7FE6, 0xFFFFE3D0 to 0xFFF58A6B, 0xFFE4ECFA to 0xFF7C8FBC, 0xFFE9CBB2 to 0xFFA8775C, 0xFFFFF3B8 to 0xFFF2B632)

        /** Pettina un batuffolo una volta sola in un'immagine; a ogni fotogramma si copia e basta. */
        fun coat(tone: Int, radius: Float): Bitmap {
            val (light, dark) = tones[tone]; val size = (radius * 2.6f).toInt().coerceIn(8, 700); val r = size / 2.6f
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.translate(size / 2f, size / 2f)
            val rnd = Random(tone + 11); val hair = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }; val lock = Path()
            fun mix(t: Float): Int { fun ch(s: Int): Int { val a = (dark shr s and 255).toInt(); val b = (light shr s and 255).toInt(); return (a + (b - a) * t.coerceIn(0f, 1f)).toInt() shl s }; return (255 shl 24) or ch(16) or ch(8) or ch(0) }
            c.drawCircle(0f, 0f, r * .9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mix(.4f) })
            // Dal bordo al centro, così ogni ciocca copre la radice di quella più esterna.
            for ((a, k) in List(900) { rnd.nextFloat() * 2 * PI.toFloat() to sqrt(rnd.nextFloat()) }.sortedByDescending { it.second }) {
                val dx = cos(a); val dy = sin(a); val x = dx * k * r * .95f; val y = dy * k * r * .92f
                val len = r * (.13f + rnd.nextFloat() * .13f); val bend = (rnd.nextFloat() - .5f) * .9f
                lock.rewind(); lock.moveTo(x, y); lock.quadTo(x + dx * len * .6f, y + dy * len * .6f, x + (dx - dy * bend) * len, y + (dy + dx * bend) * len + len * .22f)
                hair.color = mix(.58f - y / r * .42f - x / r * .12f + (rnd.nextFloat() - .5f) * .34f); hair.strokeWidth = r * (.04f + rnd.nextFloat() * .04f); c.drawPath(lock, hair)
            }
            c.drawCircle(-r * .3f, -r * .45f, r * .6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(-r * .3f, -r * .45f, r * .6f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP) })
            return out
        }
    }
}

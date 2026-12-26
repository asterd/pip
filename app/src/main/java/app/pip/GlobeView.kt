package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * "Sole e nanna". Il pianeta è una sfera vera, proiettata e illuminata a ogni fotogramma; alberi, fiori e casette sono fatti di palline,
 * che da qualunque lato si guardino restano cerchi: tridimensionali, morbide e leggere. Nessun modello né immagine nell'app.
 */
@SuppressLint("ViewConstructor")
class GlobeView(ctx: Context, quit: () -> Unit) : Stage(ctx, Game.GLOBE.key, quit) {
    /** Colori di un pianeta: due toni di suolo, acqua, chiome, fiori. */
    private class Look(val name: Int, val a: Int, val b: Int, val water: Int, val leaf: Int, val bloom: Int)
    private val looks = listOf(
        Look(R.string.globe_meadow, 0xFF9BE08F.toInt(), 0xFF6FCB86.toInt(), 0xFF79D3F2.toInt(), 0xFF3FA76A.toInt(), 0xFFFF8FB3.toInt()),
        Look(R.string.globe_biscuit, 0xFFFFD9A0.toInt(), 0xFFF3B97C.toInt(), 0xFFFFF3DC.toInt(), 0xFFB9794A.toInt(), 0xFFF0405A.toInt()),
        Look(R.string.globe_sugar, 0xFFFFC3D9.toInt(), 0xFFF79CC2.toInt(), 0xFFC9F0FF.toInt(), 0xFFB48CF0.toInt(), 0xFFFFFFFF.toInt()),
        Look(R.string.globe_snow, 0xFFF7FBFF.toInt(), 0xFFD3E5FA.toInt(), 0xFF8EC5F0.toInt(), 0xFF5FA39A.toInt(), 0xFFFFC44D.toInt()))
    private class Prop(at: FloatArray, val kind: Int, val size: Float) : Globe.Spot(at)

    private var game = Globe()
    private val look get() = looks[(game.level - 1) % looks.size]
    override val text = 0xFFF6F2FF.toInt()
    override val score get() = game.score
    override val lives get() = game.lives
    init { contentDescription = tr(R.string.globe_cd) }

    private var cx = 0f; private var cy = 0f; private var r0 = 1f; private var zoom = 1f; private var trip = -1f; private var intro = 9f; private var stepped = 0f; private var dusk = 0f
    private var px = 0f; private var py = 0f; private var pt = 0L; private var taught = 0
    private val sky = Paint(); private val glow = Paint(); private val halo = Paint(Paint.ANTI_ALIAS_FLAG); private val skin = Paint(); private val beads = HashMap<Int, Bitmap>(); private var coats = emptyList<Bitmap>()
    private val day = Paint(Paint.FILTER_BITMAP_FLAG); private val nightly = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = PorterDuffColorFilter(0xFF5560B8.toInt(), PorterDuff.Mode.MULTIPLY) }
    private val box = RectF(); private var props = emptyList<Prop>(); private val scene = ArrayList<Globe.Spot>(); private val q = FloatArray(3)

    override fun arrange(w: Int, h: Int) {
        r0 = min(w * .372f, (h - safeTop - safeBottom) * .24f); cx = w / 2f; cy = h - safeBottom - r0 * 1.66f - context.dp(26f)
        seat((r0 * .66f).toInt())
        sky.shader = LinearGradient(0f, 0f, w.toFloat(), h * .8f, intArrayOf(0xFF6B4A93.toInt(), 0xFF2E2A6B.toInt(), 0xFF14143A.toInt()), floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP)
        glow.shader = RadialGradient(sx(), sy(), w * .75f, intArrayOf(0x99FFD98A.toInt(), 0x33FFB36B, 0), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
        halo.shader = RadialGradient(cx, cy, r0 * 1.4f, intArrayOf(0, 0x8CA9C8FF.toInt(), 0, 0), floatArrayOf(.697f, .736f, .871f, 1f), Shader.TileMode.CLAMP)
        val size = (r0 * .12f * 2.6f).toInt().coerceIn(8, 700); if (coats.isEmpty() || coats[0].width != size) coats = listOf(5, 1, 0, 4).map { Art.coat(it, r0 * .12f) }
        if (props.isEmpty()) furnish(); place()
    }
    private fun sx() = width * .13f
    private fun sy() = height * .345f

    private fun place() {
        Globe.PIP.copyInto(q); val x = X(q); val y = Y(q)
        val hop = abs(sin(stepped * 7f)) * min(1f, game.speed) * r0 * .035f + if (trip >= 0) sin(min(1f, trip / 1.8f) * PI.toFloat()) * r0 * .5f else 0f
        pip.pivotX = pip.width / 2f; pip.pivotY = pip.height * .84f; pip.translationX = x - pip.width / 2f; pip.translationY = y - pip.height * .87f - hop
        pip.rotation = (-game.sideways * 5f).coerceIn(-15f, 15f)
    }

    // ---- Mondo ----

    /** Suolo a macchie, con qualche laghetto: una somma di onde, diversa per ogni pianeta. */
    private fun ground(x: Float, y: Float, z: Float): Float { val s = game.level * 1.7f; return sin(x * 3.1f + s) * cos(y * 2.7f - s) + sin(z * 3.7f + y * 2f + s * 2) * .6f + sin((x - z) * 6f + s) * .25f }

    private fun furnish() {
        val rnd = Random(game.level * 97); val out = ArrayList<Prop>()
        repeat(900) {
            if (out.size >= 74) return@repeat
            val z = rnd.nextFloat() * 2 - 1; val a = rnd.nextFloat() * 2 * PI.toFloat(); val k = sqrt(1 - z * z); val p = floatArrayOf(k * cos(a), k * sin(a), z)
            if (ground(p[0], p[1], p[2]) < -.6f) return@repeat
            val tree = out.count { it.kind < 2 } < 20; val gap = if (tree) .93f else .975f
            if (out.all { it.at[0] * p[0] + it.at[1] * p[1] + it.at[2] * p[2] < gap }) out += Prop(p, if (tree) rnd.nextInt(2) else 2 + rnd.nextInt(2), .8f + rnd.nextFloat() * .45f)
        }
        props = out; val l = look
        for (i in 0 until N) { val g = ground(mesh[i * 3], mesh[i * 3 + 1], mesh[i * 3 + 2]); val land = mix(l.a, l.b, (sin(g * 5f) + 1) / 2); soil[i] = if (g > -.68f) land else if (g > -.84f) mix(0xFFFFEFC4.toInt(), land, (g + .84f) / .16f) else mix(l.water, 0xFFFFEFC4.toInt(), (g + 1f) / .16f) }
        warm.fill(0f)
    }
    private val soil = IntArray(N); private val warm = FloatArray(N); private val xy = FloatArray(N * 2); private val ink = IntArray(N); private val deep = FloatArray(N); private val order = ShortArray(FACES.size)
    /** La luce della finestra di una casetta scalda il suolo attorno, di notte. */
    private fun light(p: FloatArray) { for (i in 0 until N) { val d = mesh[i * 3] * p[0] + mesh[i * 3 + 1] * p[1] + mesh[i * 3 + 2] * p[2]; if (d > .955f) warm[i] = min(1f, warm[i] + (d - .955f) / .045f * .8f) } }

    private fun mix(a: Int, b: Int, t: Float): Int { val k = (t.coerceIn(0f, 1f) * 256).toInt(); val rb = (a and 0xFF00FF) + (((b and 0xFF00FF) - (a and 0xFF00FF)) * k shr 8) and 0xFF00FF; val g = (a and 0xFF00) + (((b and 0xFF00) - (a and 0xFF00)) * k shr 8) and 0xFF00; return (255 shl 24) or rb or g }
    private fun near(z: Float) = EYE / (EYE - z)
    private fun X(v: FloatArray, h: Float = 1f) = cx + v[0] * h * r0 * zoom * near(v[2] * h)
    private fun Y(v: FloatArray, h: Float = 1f) = cy - v[1] * h * r0 * zoom * near(v[2] * h)
    /** Quanta luce arriva, da 0 a 1, con un crepuscolo morbido. */
    private fun lit(v: FloatArray): Float { val d = v[0] * Globe.SUN[0] + v[1] * Globe.SUN[1] + v[2] * Globe.SUN[2]; val t = ((d + .1f) / .22f).coerceIn(0f, 1f); return t * t * (3 - 2 * t) * (1 - dusk) }

    override fun begin() { game = Globe(); trip = -1f; zoom = 1f; intro = 0f; taught = 0; dusk = 0f; furnish(); place() }

    override fun touch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { px = e.x; py = e.y; pt = e.eventTime }
            MotionEvent.ACTION_MOVE -> { game.drag((e.x - px) / r0, (e.y - py) / r0, (e.eventTime - pt) / 1000f); px = e.x; py = e.y; pt = e.eventTime }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> game.release()
        }
    }

    override fun update(dt: Float) {
        intro += dt; stepped += game.speed * dt; dusk += ((if (game.eclipse > 0) 1f else 0f) - dusk) * min(1f, dt * 3f)
        if (trip >= 0) {
            val was = trip; trip += dt; game.spin(.3f, 1f, 0f, dt * 5f)
            if (was < .9f && trip >= .9f) { game.next(); furnish(); intro = 0f; pip.mood(PipView.Mood.CALM) }
            zoom = if (trip < .9f) 1f - (trip / .9f).let { it * it * it } else ((trip - .9f) / .9f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
            zoom = zoom.coerceAtLeast(.001f); if (trip > 1.8f) { trip = -1f; zoom = 1f }
            place(); return
        }
        for (e in game.step(dt)) {
            val s = game.last; val x = if (s != null) X(s.v, 1.2f) else cx; val y = if (s != null) Y(s.v, 1.2f) else cy; val seen = s != null && s.v[2] > .1f
            when (e) {
                Globe.Event.HAPPY -> { light(s!!.at); if ((s as Globe.Critter).night) taught = taught or 2 else taught = taught or 1; pop("+${10 * game.harmony}", x, y - r0 * .15f); if (seen) burst(x, y, 10, 0xFFFF7FA6.toInt(), Bit.HEART, .5f, .013f, .1f); chime?.link(2 + game.fed % 7); pip.react(PipView.Mood.HAPPY, .7f); buzz(HapticFeedbackConstants.CONFIRM) }
                Globe.Event.TURN -> { pop(tr(R.string.globe_yawn), x, y - r0 * .15f); chime?.pop(); buzz(HapticFeedbackConstants.CLOCK_TICK) }
                Globe.Event.STAR -> { pip.cuddle(); pop("+${15 * game.harmony}", x, y - r0 * .6f); burst(x, y, 12, 0xFFFFC233.toInt(), Bit.STAR, .6f); chime?.yum(); buzz(HapticFeedbackConstants.CONFIRM) }
                Globe.Event.HARMONY -> { pop(tr(R.string.globe_harmony, game.harmony), cx, cy - r0 * 1.85f, 0xFFFFE08A.toInt()); for (i in 0..11) burst(cx + cos(i * .5236f) * r0 * 1.05f, cy + sin(i * .5236f) * r0 * 1.05f, 2, 0xFFFFE9A8.toInt(), push = .2f, size = .007f, fall = 0f); chime?.link(3 + game.harmony * 1); buzz(HapticFeedbackConstants.CLOCK_TICK) }
                Globe.Event.SAD -> { pip.react(PipView.Mood.WORRIED, 1f); pop(tr(R.string.globe_sad), if (seen) x else cx, if (seen) y else cy); shake(.6f); chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }
                Globe.Event.OUCH -> { pip.react(PipView.Mood.WORRIED, 1f); pop(tr(R.string.ouch), x, y - r0 * .6f); burst(x, y, 10, 0xFFB98A6A.toInt()); shake(.8f, .25f); chime?.nope(); buzz(HapticFeedbackConstants.REJECT) }
                Globe.Event.ECLIPSE -> { pop(tr(R.string.globe_eclipse), cx, cy - r0 * 1.85f, 0xFFFFE08A.toInt()); chime?.burp(); buzz(HapticFeedbackConstants.LONG_PRESS) }
                Globe.Event.DAY -> { trip = 0f; pip.cuddle(); pip.mood(PipView.Mood.HAPPY); party(); chime?.win(); buzz(HapticFeedbackConstants.CONFIRM) }
                Globe.Event.OVER -> { shake(.8f); buzz(HapticFeedbackConstants.REJECT); end() }
            }
        }
        if (phase == Phase.PLAY) pip.alpha = if (game.safe > 0 && (game.safe * 9).toInt() % 2 == 0) .5f else 1f
        pip.lookAt((-game.sideways * .6f).coerceIn(-1f, 1f)); place()
    }

    // ---- Disegno ----

    override fun world(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val f = art.fill
        c.drawRect(0f, 0f, w, h, sky); art.stars(c, w, h, 90, 0xA6FFFFFF.toInt())
        glow.alpha = (255 * (1 - dusk * .8f)).toInt(); c.drawRect(0f, 0f, w, h, glow)
        sun(c, w); art.moon(c, w * .87f, sy() + h * .015f, w * .055f)

        scene.clear(); scene += props; scene += game.homes; scene += game.critters; scene += game.stars; scene += game.thorns
        for (s in scene) game.view(s.at, s.v)
        // I batuffoli contano un po' più vicini: un albero non deve nasconderli.
        scene.sortBy { if (it is Globe.Critter) it.v[2] + .22f else it.v[2] }
        val edge = 1f / EYE
        // Chi sta oltre l'orizzonte si disegna prima: il pianeta lo copre fino a dove deve.
        for (s in scene) if (s.v[2] in -.45f..edge) thing(c, s)
        // La sfumatura finisce prima del cerchio e va oltre: se i due bordi coincidono, la scheda grafica può lasciare puntini bianchi.
        if (zoom > .98f) c.drawCircle(cx, cy, r0 * 1.25f, halo)
        ball(c)
        for (s in scene) if (s.v[2] > edge) thing(c, s)
        if (game.harmony > 1 && phase == Phase.PLAY) { art.line.strokeWidth = r0 * .012f * game.harmony; art.line.color = ((70 + 40 * sin(clock * 4f)).toInt() shl 24) or 0xFFE08A; c.drawCircle(cx, cy, r0 * 1.1f * zoom, art.line) }
        if (phase == Phase.PLAY && trip < 0) for (s in game.critters) if (s.v[2] < -.2f && s.gone < 0) scout(c, s)

        // Piedini di Pip, che camminano mentre il mondo gira.
        f.color = pip.skin.paw; f.alpha = (pip.alpha * 255).toInt(); val fy = pip.translationY + pip.height * .885f; val go = min(1f, game.speed)
        for (s in -1..1 step 2) { val up = maxOf(0f, sin(stepped * 7f + if (s > 0) PI.toFloat() else 0f)) * go * r0 * .04f; val x = cx + s * r0 * .1f; c.drawOval(x - r0 * .075f, fy - r0 * .075f - up, x + r0 * .075f, fy + r0 * .01f - up, f) }
        f.alpha = 255
    }

    private fun sun(c: Canvas, w: Float) {
        val f = art.fill; val r = w * .1f; val x = sx(); val y = sy()
        f.color = 0x59FFD257; for (i in 0 until 10) { c.save(); c.translate(x, y); c.rotate(i * 36f + clock * 6f); c.drawRoundRect(r * 1.18f, -r * .09f, r * (1.5f + sin(clock * 2f + i * 2.5f) * .08f), r * .09f, r * .09f, r * .09f, f); c.restore() }
        f.color = 0xFFFFD257.toInt(); c.drawCircle(x, y, r, f); f.color = 0x66FFF3C2; c.drawCircle(x - r * .2f, y - r * .25f, r * .62f, f)
        // Un faccino che guarda il pianeta
        f.color = 0x70FF7A4D; for (s in -1..1 step 2) c.drawOval(x + r * .18f + s * r * .46f - r * .14f, y + r * .2f, x + r * .18f + s * r * .46f + r * .14f, y + r * .38f, f)
        art.line.color = 0xFF7A4A12.toInt(); art.line.strokeWidth = r * .09f; for (s in -1..1 step 2) c.drawArc(x + r * .18f + s * r * .3f - r * .12f, y - r * .06f, x + r * .18f + s * r * .3f + r * .12f, y + r * .2f, 200f, 140f, false, art.line)
        c.drawArc(x + r * .02f, y + r * .12f, x + r * .34f, y + r * .42f, 20f, 140f, false, art.line)
        if (dusk > .01f) { f.color = 0xFF1A1840.toInt(); c.drawCircle(x + (1 - dusk) * r * 2.6f, y - (1 - dusk) * r * 1.2f, r * 1.05f * min(1f, dusk * 3f), f) }
    }

    private fun ball(c: Canvas) {
        val t = game.turn; val k = r0 * zoom; val base = NIGHT; val l0 = Globe.SUN[0]; val l1 = Globe.SUN[1]; val l2 = Globe.SUN[2]; val sun = 1 - dusk
        for (i in 0 until N) {
            val a = mesh[i * 3]; val b = mesh[i * 3 + 1]; val d = mesh[i * 3 + 2]; val z = t[6] * a + t[7] * b + t[8] * d; deep[i] = z
            if (z < 0f) continue
            val x = t[0] * a + t[1] * b + t[2] * d; val y = t[3] * a + t[4] * b + t[5] * d; val s = near(z) * k; xy[i * 2] = cx + x * s; xy[i * 2 + 1] = cy - y * s
            val n = x * l0 + y * l1 + z * l2; var j = ((n + .1f) / .22f).coerceIn(0f, 1f); j = j * j * (3 - 2 * j) * sun
            var o = mix(soil[i], base, .8f)
            if (warm[i] > 0) o = mix(o, 0xFFFFC76B.toInt(), warm[i] * .62f)
            if (j > 0) o = mix(o, mix(mix(soil[i], 0xFF5B4B8A.toInt(), .30f * (1 - n).coerceIn(0f, 1f)), 0xFFFFF6D8.toInt(), .26f * maxOf(0f, n)), j)
            // Una striscia rosata al tramonto e un velo d'aria verso il bordo.
            val pink = 1 - abs(n - .02f) / .13f; if (pink > 0) o = mix(o, 0xFFFF9A8A.toInt(), pink * .34f * sun)
            ink[i] = mix(o, 0xFFA9C8FF.toInt(), (.62f - z).coerceAtLeast(0f) * .75f)
        }
        var n = 0; var i = 0
        while (i < FACES.size) { val a = FACES[i].toInt(); val b = FACES[i + 1].toInt(); val d = FACES[i + 2].toInt(); if (deep[a] >= 0 && deep[b] >= 0 && deep[d] >= 0 && deep[a] + deep[b] + deep[d] > 3f / EYE) { order[n++] = a.toShort(); order[n++] = b.toShort(); order[n++] = d.toShort() }; i += 3 }
        // Bordo liscio sotto alle facce, poi la sfera in una sola passata.
        val rim = k * EYE / sqrt(EYE * EYE - 1); art.line.strokeWidth = k * .03f; art.line.color = 0xFF8FA9E8.toInt(); c.drawCircle(cx, cy, rim - k * .012f, art.line)
        c.drawVertices(Canvas.VertexMode.TRIANGLES, N * 2, xy, 0, null, 0, ink, 0, order, 0, n, skin)
        art.line.strokeWidth = k * .014f; art.line.color = 0xB3BFD4FF.toInt(); c.drawCircle(cx, cy, rim - k * .004f, art.line)
    }

    /** Una pallina già ombreggiata: la luce arriva sempre dal sole, quindi basta un'immagine per colore. */
    private fun bead(color: Int) = beads.getOrPut(color) {
        val s = 72; Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { b -> val r = s / 2f - 1
            Canvas(b).drawCircle(s / 2f, s / 2f, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(s * .3f, s * .3f, s * .82f, intArrayOf(mix(color, -1, .5f), color, mix(color, 0xFF3A2C6E.toInt(), .55f)), floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP) }) }
    }
    private fun dab(c: Canvas, color: Int, v: FloatArray, h: Float, r: Float, l: Float, dx: Float = 0f, dy: Float = 0f) {
        val s = near(v[2] * h) * r0 * zoom; val x = X(v, h) + dx * s; val y = Y(v, h) + dy * s; box.set(x - r * s, y - r * s, x + r * s, y + r * s); val b = bead(color)
        if (l > .02f) { day.alpha = 255; c.drawBitmap(b, null, box, day) }; if (l < .98f) { nightly.alpha = (255 * (1 - l)).toInt(); c.drawBitmap(b, null, box, nightly) }
    }
    private fun shade(c: Canvas, v: FloatArray, r: Float) {
        val s = near(v[2]) * r0 * zoom; c.save(); c.translate(X(v) + r * s * .3f, Y(v) + r * s * .15f); c.rotate(Math.toDegrees(atan2(-v[1], v[0]).toDouble()).toFloat()); art.fill.color = 0x2E1A1440
        val k = v[2].coerceIn(.12f, 1f); c.drawOval(-r * s * k, -r * s, r * s * k, r * s, art.fill); c.restore()
    }
    /** Inclinazione di chi sta in piedi sulla sfera; al centro del disco si resta dritti. */
    private fun lean(v: FloatArray) = Math.toDegrees(atan2(v[0], v[1] + .55f * maxOf(0f, v[2])).toDouble()).toFloat()

    private fun thing(c: Canvas, s: Globe.Spot) {
        val v = s.v; val l = lit(v); val look = look
        when {
            s is Prop -> { val k = s.size
                when (s.kind) {
                    0 -> { shade(c, v, .075f * k); dab(c, 0xFFA9714B.toInt(), v, 1.02f, .022f * k, l); dab(c, 0xFFA9714B.toInt(), v, 1.05f, .02f * k, l); dab(c, look.leaf, v, 1.10f, .066f * k, l); dab(c, look.leaf, v, 1.10f + .055f * k, .05f * k, l); dab(c, mix(look.leaf, -1, .2f), v, 1.10f + .1f * k, .032f * k, l) }
                    1 -> { shade(c, v, .08f * k); dab(c, 0xFFA9714B.toInt(), v, 1.03f, .024f * k, l); dab(c, look.leaf, v, 1.09f, .052f * k, l, -.035f, .008f); dab(c, look.leaf, v, 1.09f, .052f * k, l, .035f, .01f); dab(c, mix(look.leaf, -1, .14f), v, 1.12f + .02f * k, .056f * k, l) }
                    2 -> { for (i in 0..4) { val a = i * 1.257f; dab(c, look.bloom, v, 1.012f, .0135f * k, l, cos(a) * .017f * k, sin(a) * .017f * k * v[2].coerceIn(.4f, 1f)) }; dab(c, 0xFFFFD257.toInt(), v, 1.02f, .011f * k, l) }
                    else -> dab(c, mix(look.b, look.leaf, .35f), v, 1.004f, .03f * k, l)
                }
            }
            s is Globe.Critter -> critter(c, s)
            s in game.stars -> { val b = (sin(clock * 4f + s.at[0] * 9) * .5f + .5f) * .02f; shade(c, v, .05f); val k = near(v[2]) * r0 * zoom; val x = X(v, 1.1f + b); val y = Y(v, 1.1f + b)
                art.fill.color = 0x33FFE08A; c.drawCircle(x, y, k * (.13f + b), art.fill); c.save(); c.translate(x, y); c.rotate(sin(clock * 2.6f) * 14f); val a = if (s.age > 13f && (s.age * 6).toInt() % 2 == 0) .7f else min(1f, s.age * 3); art.star(c, k * .068f * a); c.restore() }
            s in game.thorns -> stand(c, v, .078f * min(1f, s.age * 2)) { r -> art.fluff(c, coats[3], r, 0f, (-v[0]).coerceIn(-1f, 1f), (clock + s.at[1] * 5) % 3f > 2.86f, true) }
            // Casetta a fungo con la finestrella accesa di notte
            else -> { val l = maxOf(l, .55f); shade(c, v, .06f); val g = s.at[0] > 0; dab(c, 0xFFFFF1DC.toInt(), v, 1.035f, .042f, l); val k = near(v[2]) * r0 * zoom; val x = X(v, 1.045f); val y = Y(v, 1.045f)
                dab(c, (if (g) 0xFFF0637A else 0xFF7CA0F0).toInt(), v, 1.085f, .058f, l); art.fill.color = mix(0xFF8A6A52.toInt(), 0xFFFFE07A.toInt(), (1 - l) * 2.2f); c.drawCircle(x, y + k * .02f, k * .017f, art.fill)
                art.fill.color = 0xD9FFFFFF.toInt(); val tx = X(v, 1.1f); val ty = Y(v, 1.1f); c.drawCircle(tx - k * .02f, ty, k * .009f, art.fill); c.drawCircle(tx + k * .018f, ty + k * .008f, k * .007f, art.fill) }
        }
    }
    private inline fun stand(c: Canvas, v: FloatArray, size: Float, draw: (Float) -> Unit) { shade(c, v, size * .9f); val r = size * near(v[2]) * r0 * zoom; c.save(); c.translate(X(v, 1f + size * .85f), Y(v, 1f + size * .85f)); c.rotate(lean(v)); draw(r); c.restore() }

    private fun critter(c: Canvas, s: Globe.Critter) {
        val pop = min(1f, s.age * 3f).let { it * (1 + (1 - it) * .6f) }; val out = if (s.gone >= 0) min(1f, (1.1f - s.gone) * 2.5f) else 1f; val happy = s.gone >= 0 && s.glad || s.gone < 0 && s.right
        if (pop * out <= .02f) return
        stand(c, s.v, .118f * pop * out) { r ->
            val low = s.gone < 0 && s.mood < .3f; if (low) c.rotate(sin(clock * 22f) * 4f) else if (happy) c.rotate(sin(clock * 3f + s.at[0] * 7) * 6f)
            if (!s.night) art.petals(c, r * if (s.right) 1f + sin(clock * 5f) * .03f else .84f, if (s.right) 0xFFFFB52E.toInt() else 0xFFB98C4A.toInt())
            art.fluff(c, coats[when (s.kind) { Globe.Kind.SUN -> 0; Globe.Kind.MOON -> 1; else -> 2 }], r, if (happy) 1f else 0f, (-s.v[0]).coerceIn(-1f, 1f), (clock + s.at[1] * 5) % 3.2f > 3.06f)
            if (s.night) { art.nightcap(c, r); if (happy) { type.color = 0xFFE4DBFF.toInt(); for (i in 0..1) { val t = (clock * .6f + i * .5f) % 1f; type.alpha = (255 * (1 - t)).toInt(); type.textSize = r * (.5f + t * .4f); c.drawText("z", r * (1f + t * .5f), -r * (.9f + t * .9f), type) }; type.alpha = 255 } }
            if (s.gone < 0) meter(c, r * 1.62f, s)
        }
    }
    /** Anello dell'umore: rosso quando sta per arrabbiarsi, verde quando manca poco. */
    private fun meter(c: Canvas, r: Float, s: Globe.Critter) {
        val m = s.mood.coerceIn(0f, 1f); box.set(-r, -r, r, r); art.line.strokeWidth = r * .13f; art.line.color = 0x40FFFFFF; c.drawArc(box, 0f, 360f, false, art.line)
        art.line.color = if (m < .5f) mix(0xFFFF4F5E.toInt(), 0xFFFFC44D.toInt(), m * 2) else mix(0xFFFFC44D.toInt(), 0xFF6FE39A.toInt(), m * 2 - 1); if (m < .3f && (clock * 6).toInt() % 2 == 0) art.line.color = -1
        c.drawArc(box, -90f, 360 * m, false, art.line)
    }
    /** Chi è dall'altra parte si affaccia dal bordo, così si sa da che lato girare. */
    private fun scout(c: Canvas, s: Globe.Critter) {
        val n = hypot(s.v[0], s.v[1]).coerceAtLeast(.05f); val k = r0 * 1.2f; val x = (cx + s.v[0] / n * k).coerceIn(r0 * .13f, width - r0 * .13f); val y = cy - s.v[1] / n * k; val r = r0 * .062f
        c.save(); c.translate(x, y); art.fill.color = 0x80201C50.toInt(); c.drawCircle(0f, 0f, r * 1.5f, art.fill)
        if (s.night) art.moon(c, 0f, 0f, r * .8f) else { art.petals(c, r * .62f); art.fill.color = 0xFFFFF0B8.toInt(); c.drawCircle(0f, 0f, r * .5f, art.fill) }
        meter(c, r * 1.5f, s); c.restore()
    }

    override fun hud(c: Canvas) {
        if (phase != Phase.PLAY) return
        val w = width.toFloat(); val f = art.fill; val bw = context.dp(56f); val y = safeTop + context.dp(66f); val th = context.dp(3f); val k = min(1f, game.fed / game.goal.toFloat())
        f.color = 0x33FFFFFF; c.drawRoundRect(w / 2 - bw, y - th, w / 2 + bw, y + th, th, th, f)
        if (k > 0) { f.color = 0xFFFFD257.toInt(); c.drawRoundRect(w / 2 - bw, y - th, w / 2 - bw + 2 * bw * k, y + th, th, th, f) }
        type.color = text; type.textSize = context.dp(15f); c.drawText(if (game.harmony > 1) tr(R.string.globe_day_x, game.level, game.harmony) else tr(R.string.globe_day, game.level), w / 2, y + context.dp(23f), type)
        if (intro < 2.2f) { type.textSize = context.dp(28f); type.alpha = (255 * min(1f, (2.2f - intro) * 2f)).toInt(); c.drawText(tr(look.name), w / 2, titleY(), type); type.alpha = 255 }
        else if (game.level == 1 && taught != 3) { type.textSize = context.dp(18f); c.drawText(tr(if (taught and 1 == 0) R.string.globe_learn_1 else R.string.globe_learn_2), w / 2, titleY(), type) }
    }

    override fun titleY() = safeTop + context.dp(if (phase == Phase.PLAY) 128f else 124f)
    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.globe_reached, game.level) else tr(R.string.globe_best, game.level, best), tr(R.string.tap_again))
        else listOf(tr(R.string.g_globe), tr(R.string.globe_1), tr(R.string.globe_2), tr(R.string.globe_3), if (best > 0) tr(R.string.best, best) else "", tr(R.string.tap_play))

    private companion object {
        const val EYE = 4.4f; const val NIGHT = 0xFF1C2166.toInt()
        val mesh: FloatArray; val FACES: ShortArray; val N: Int
        /** Icosaedro suddiviso quattro volte: 2562 punti, 5120 facce quasi uguali. */
        init {
            val g = (1 + sqrt(5f)) / 2; val p = ArrayList<FloatArray>(); fun add(x: Float, y: Float, z: Float): Int { val n = sqrt(x * x + y * y + z * z); p += floatArrayOf(x / n, y / n, z / n); return p.size - 1 }
            for ((x, y, z) in listOf(Triple(-1f, g, 0f), Triple(1f, g, 0f), Triple(-1f, -g, 0f), Triple(1f, -g, 0f), Triple(0f, -1f, g), Triple(0f, 1f, g), Triple(0f, -1f, -g), Triple(0f, 1f, -g), Triple(g, 0f, -1f), Triple(g, 0f, 1f), Triple(-g, 0f, -1f), Triple(-g, 0f, 1f))) add(x, y, z)
            var t = intArrayOf(0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8, 3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1)
            repeat(4) {
                val seen = HashMap<Int, Int>(); fun mid(a: Int, b: Int) = seen.getOrPut(minOf(a, b) * 10000 + maxOf(a, b)) { val u = p[a]; val v = p[b]; add(u[0] + v[0], u[1] + v[1], u[2] + v[2]) }
                val o = IntArray(t.size * 4); var n = 0
                for (i in t.indices step 3) { val a = t[i]; val b = t[i + 1]; val c = t[i + 2]; val x = mid(a, b); val y = mid(b, c); val z = mid(c, a); for (k in intArrayOf(a, x, z, b, y, x, c, z, y, x, y, z)) o[n++] = k }
                t = o
            }
            N = p.size; mesh = FloatArray(N * 3) { p[it / 3][it % 3] }; FACES = ShortArray(t.size) { t[it].toShort() }
        }
    }
}

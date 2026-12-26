package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Paese Morbido: frecce a sinistra, salto a destra. */
@SuppressLint("ViewConstructor")
class LandView(ctx: Context, quit: () -> Unit) : Stage(ctx, Game.LAND.key, quit) {
    /** Colori di un mondo: cielo, colline, terra, glassa. */
    private class Look(val name: Int, val sky: Int, val low: Int, val far: Int, val near: Int, val soil: Int, val turf: Int, val text: Int, val night: Boolean = false)
    private val looks = listOf(
        Look(R.string.land_mint, 0xFFB5E3FF.toInt(), 0xFFF2FBEF.toInt(), 0xFFBFE8D2.toInt(), 0xFF97D9B4.toInt(), 0xFFE9B98F.toInt(), 0xFF6CCB8C.toInt(), 0xFF24483A.toInt()),
        Look(R.string.land_sugar, 0xFFFFC2C7.toInt(), 0xFFFFF0D9.toInt(), 0xFFFFCFC0.toInt(), 0xFFFFB3B0.toInt(), 0xFFC98B6B.toInt(), 0xFFFF93AF.toInt(), 0xFF5C2A3C.toInt()),
        Look(R.string.land_wool, 0xFF1E1C4B.toInt(), 0xFF5A4590.toInt(), 0xFF3A3277.toInt(), 0xFF4A3D8C.toInt(), 0xFF6F5AA8.toInt(), 0xFFB79BFF.toInt(), 0xFFF3EFFF.toInt(), true),
        Look(R.string.land_cream, 0xFFA9CDF5.toInt(), 0xFFEFF6FF.toInt(), 0xFFCFE0F7.toInt(), 0xFFB9D0F0.toInt(), 0xFF8FB0DC.toInt(), 0xFFFFFFFF.toInt(), 0xFF22395E.toInt()))
    private var land = Land.make(prefs.getInt("landLevel", 1))
    private val look get() = looks[(land.level - 1) % looks.size]
    override val text get() = look.text
    override val score get() = land.score
    override val lives get() = land.lives

    private var tile = 1f; private var lift = 0f; private var cam = 0f; private var ahead = 0f; private var face = 1f; private var step = 0f
    private var go = 0f; private var jump = false; private var won = -1f; private var squash = 0f; private var wasGround = true; private var intro = 9f
    private val sky = Paint(); private val path = Path(); private var coats = emptyList<Bitmap>()
    init { contentDescription = tr(R.string.land_cd) }

    // ---- Comandi ----
    private val r get() = context.dp(36f)
    private fun by() = height - safeBottom - context.dp(66f)
    private fun lx() = context.dp(54f)
    private fun rx() = context.dp(140f)
    private fun jx() = width - context.dp(64f)

    override fun touch(e: MotionEvent) {
        var left = false; var right = false; var up = false
        if (e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL) for (i in 0 until e.pointerCount) {
            if (e.actionMasked == MotionEvent.ACTION_POINTER_UP && i == e.actionIndex) continue
            // Metà sinistra: frecce. Metà destra: salto. Non serve guardare i tasti.
            val x = e.getX(i); if (x > width / 2f) up = true else if (x < (lx() + rx()) / 2) left = true else right = true
        }
        go = if (left == right) 0f else if (left) -1f else 1f; jump = up
    }

    override fun arrange(w: Int, h: Int) {
        val pad = context.dp(136f)
        tile = min(w / 8.4f, (h - safeTop - safeBottom - pad) / 9.2f)
        lift = h - safeBottom - pad - Land.FLOOR * tile
        seat((tile * 1.28f).toInt()); paint()
        val size = (tile * .46f * 2.6f).toInt().coerceIn(8, 700)
        if (coats.isEmpty() || coats[0].width != size) coats = listOf(0, 1, 2, 4).map { Art.coat(it, tile * .46f) }
        place()
    }
    private fun paint() { sky.shader = LinearGradient(0f, 0f, 0f, lift + Land.FLOOR * tile, look.sky, look.low, Shader.TileMode.CLAMP) }

    private fun place() {
        val view = width / tile
        cam = (land.x - view * .4f + ahead).coerceIn(0f, maxOf(0f, land.width - view))
        pip.pivotY = pip.height * .84f; pip.pivotX = pip.width / 2f
        pip.translationX = (land.x - cam) * tile - pip.width / 2f
        val hop = if (won >= 0) abs(sin(won * 7f)) * .5f else 0f
        pip.translationY = lift + (land.y - hop) * tile - pip.height * .84f - tile * .07f
        val stretch = if (land.ground) -squash else (abs(land.vy) * .010f).coerceAtMost(.13f)
        pip.scaleY = 1 + stretch; pip.scaleX = 1 - stretch
    }

    override fun begin() { land = Land.make(prefs.getInt("landLevel", 1)); fresh() }
    private fun fresh() { won = -1f; intro = 0f; ahead = 0f; face = 1f; paint(); pip.alpha = 1f; invalidate() }

    override fun update(dt: Float) {
        intro += dt
        if (won >= 0) {
            val was = won; won += dt; for (i in 0 until land.stars) if (was < .5f + i * .4f && won >= .5f + i * .4f) { chime?.link(3 + i * 2); buzz(HapticFeedbackConstants.CLOCK_TICK); burst(width / 2f + (i - 1) * context.dp(54f), titleY() + context.dp(44f), 9, 0xFFFFC233.toInt(), Bit.STAR) }
            if (won > 2.6f) { prefs.edit().putInt("landLevel", land.level + 1).apply(); land = land.next(); pip.mood(PipView.Mood.CALM); fresh() }
            place(); return
        }
        val fell = land.vy; val events = land.step(dt, go, jump)
        val px = (land.x - cam) * tile; val py = lift + (land.y - 1.3f) * tile
        for (e in events) when (e) {
            Land.Event.BERRY -> { run = if (clock - bite < 1.2f) run + 1 else 1; bite = clock; chime?.link(run); burst(px, py + tile * .5f, 4, 0xFFF0405A.toInt(), size = .008f, push = .3f); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Land.Event.GIFT -> { chime?.yum(); burst(px, py - tile, 9, 0xFFFFC44D.toInt()); pop(tr(R.string.three_berries), px, py - tile); buzz(HapticFeedbackConstants.CONFIRM) }
            Land.Event.STAR -> { chime?.win(); burst(px, py, 14, 0xFFFFC233.toInt(), Bit.STAR, .7f); pip.react(PipView.Mood.HAPPY, 2f); pop(tr(R.string.super_cuddle), px, py); buzz(HapticFeedbackConstants.CONFIRM) }
            Land.Event.BUBBLE -> { chime?.yum(); pop(tr(R.string.bubble), px, py - tile); buzz(HapticFeedbackConstants.CONFIRM) }
            Land.Event.HEAL -> { chime?.yum(); burst(px, py, 8, 0xFFFF4F86.toInt(), Bit.HEART); pop(tr(R.string.extra_heart), px, py - tile); buzz(HapticFeedbackConstants.CONFIRM) }
            Land.Event.SPRING -> { chime?.hop(); burst(px, py + tile * 1.2f, 8, -1, size = .009f); buzz(HapticFeedbackConstants.CONFIRM) }
            Land.Event.STOMP -> { chime?.pop(); shake(.25f); burst(px, py + tile * 1.2f, 8, 0xFFFF7FA6.toInt(), Bit.HEART, .4f); pip.react(PipView.Mood.HAPPY, .5f); pop(tr(R.string.cuddle), px, py); buzz(HapticFeedbackConstants.CLOCK_TICK) }
            Land.Event.POP -> { chime?.pop(); shake(.4f); burst(px, py + tile * .5f, 12, 0xFF9FDDFB.toInt()); pop(tr(R.string.pop), px, py); buzz(HapticFeedbackConstants.REJECT) }
            Land.Event.OUCH, Land.Event.FALL -> { chime?.nope(); shake(.75f, if (e == Land.Event.OUCH) .2f else 0f); pip.react(PipView.Mood.WORRIED, 1f); pop(if (e == Land.Event.FALL) tr(R.string.retry) else tr(R.string.ouch), px, minOf(py, height * .6f)); buzz(HapticFeedbackConstants.REJECT) }
            Land.Event.DONE -> { won = 0f; party(); chime?.win(); burst(X(land.goal), Y(4.1f), 16, 0xFFFF4F86.toInt(), Bit.HEART, .6f, .016f, .2f); keepStars(); pip.cuddle(); pip.mood(PipView.Mood.HAPPY); buzz(HapticFeedbackConstants.CONFIRM) }
            Land.Event.OVER -> { buzz(HapticFeedbackConstants.REJECT); end() }
        }
        val feet = lift + land.y * tile
        if (land.ground && !wasGround) { squash = .16f; if (fell > 9f) burst(px, feet, 6, dust(), size = .010f, push = .28f, fall = .1f) }
        if (!land.ground && wasGround && land.vy < -5f) { if (Land.Event.SPRING !in events) chime?.hop(); burst(px, feet, 4, dust(), size = .008f, push = .22f, fall = .1f) }
        // Sbuffi di polvere quando si inverte la corsa.
        if (land.ground && go != 0f && land.vx * go < -1.5f && (clock * 30).toInt() % 3 == 0) burst(px, feet, 1, dust(), size = .008f, push = .15f, fall = .05f)
        wasGround = land.ground; squash += (0f - squash) * min(1f, dt * 11f)
        if (go != 0f) face = go
        ahead += (face * .8f - ahead) * min(1f, dt * 2.2f); step += abs(land.vx) * dt
        pip.lookAt(if (abs(land.vx) > .3f) face else face * .4f)
        pip.rotation = land.vx * 1.3f
        if (phase == Phase.PLAY) pip.alpha = if (land.safe > 0 && (land.safe * 9).toInt() % 2 == 0) .45f else 1f
        place()
    }

    private var run = 0; private var bite = -9f
    private fun dust() = if (look.night) 0xFFD9CCFF.toInt() else -1
    /** Le stelline migliori di ogni livello, una cifra per livello. */
    private fun keepStars() {
        val all = prefs.getString("landStars", "")!!.padEnd(land.level, '0').toCharArray(); if (land.stars > all[land.level - 1] - '0') { all[land.level - 1] = '0' + land.stars; prefs.edit().putString("landStars", String(all)).apply() }
    }

    // ---- Disegno ----
    private fun X(v: Float) = (v - cam) * tile
    private fun Y(v: Float) = lift + v * tile

    override fun world(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val f = art.fill; val floor = Y(Land.FLOOR)
        c.drawRect(0f, 0f, w, h, sky)
        if (look.night) art.stars(c, w, floor * .8f, 46, 0xB3FFFFFF.toInt())
        f.color = if (look.night) 0xFFFFF3C9.toInt() else 0x8CFFFFFF.toInt(); c.drawCircle(w * .74f, floor * .3f, w * .09f, f)
        for (i in 0..4) { val s = w * (.12f + i % 3 * .04f); val span = w + 3 * s; art.cloud(c, ((i * .27f * w - cam * tile * .12f + clock * w * .006f) % span + span) % span - s, floor * (.2f + (i * 3 % 5) * .11f), s, if (look.night) 0x1AFFFFFF else 0xB3FFFFFF.toInt()) }
        for ((k, n) in listOf(.22f to look.far, .42f to look.near).withIndex()) {
            f.color = n.second; val gap = w * (.62f - k * .12f); val from = (cam * tile * n.first / gap).toInt() - 1
            for (i in from..from + 4) { val rr = gap * (.62f + (i * 7 % 3) * .1f); c.drawCircle(i * gap - cam * tile * n.first + gap * .5f, floor + rr * (.42f + k * .12f), rr, f) }
        }

        // Sotto il livello del terreno è più scuro: i burroni si riconoscono al volo.
        f.color = shade(look.near, .6f); c.drawRect(0f, floor + tile * .3f, w, h, f)

        val a = cam.toInt(); val b = min(land.width - 1, a + (w / tile).toInt() + 1)
        // Arrivo
        val gx = X(land.goal)
        art.line.color = if (look.night) 0xFFE9DEFF.toInt() else 0xFFFFFFFF.toInt(); art.line.strokeWidth = tile * .13f; c.drawLine(gx, floor, gx, Y(4.4f), art.line)
        val beat = 1f + sin(clock * 5f) * .06f + if (won >= 0) .25f else 0f; art.heart(c, gx, Y(4.1f), tile * .55f * beat, 0xFFFF4F78.toInt())

        for (y in 0 until Land.H) for (x in a..b) {
            val t = land.grid[y][x]; if (t == '.') continue
            val cx = X(x + .5f); val cy = Y(y + .5f)
            when (t) {
                '#' -> soil(c, x, y)
                'o' -> { c.save(); c.translate(cx, cy + sin(clock * 3f + x) * tile * .05f); art.berry(c, tile * .24f); c.restore() }
                '*' -> { c.save(); c.translate(cx, cy); c.rotate(sin(clock * 3f) * 12f); art.star(c, tile * .34f); c.restore() }
                'b', '?', '!', 'x' -> block(c, x, y, t)
                'T' -> spring(c, cx, Y(y + 1f), if (land.springX == x) land.springAge else 9f)
                '^' -> thorn(c, cx, Y(y + 1f))
            }
        }
        for (y in 0 until Land.H) for (x in a..b) if (land.grid[y][x] == '=') puffs(c, X(x.toFloat()), Y(y.toFloat()), 1, land.grid[y].getOrNull(x - 1) != '=', land.grid[y].getOrNull(x + 1) != '=')
        for (m in land.movers) puffs(c, X(m.x - 1f), Y(m.y), 2, true, true)

        if (coats.isNotEmpty()) for (e in land.foes) {
            if (abs(X(e.x) - w / 2) > w) continue
            val gone = e.happy >= 0; val rr = tile * .42f
            val i = if (e.kind == Land.Kind.HOG) 3 else if (e.kind == Land.Kind.FLY) 1 else (e.y0 + land.level).toInt() % 2 * 2
            val yy = Y(e.y) - rr - tile * .05f
            if (e.kind == Land.Kind.FLY && !gone) { f.color = 0xE6FFFFFF.toInt(); val flap = sin(e.age * 16f) * 22f; for (s in -1..1 step 2) { c.save(); c.translate(X(e.x) + s * rr * .8f, yy - rr * .2f); c.rotate(s * (-28f + flap)); c.drawOval(if (s < 0) -rr * .95f else 0f, -rr * .28f, if (s < 0) 0f else rr * .95f, rr * .28f, f); c.restore() } }
            else if (!gone) { f.color = 0xFF5A3D33.toInt(); for (s in -1..1 step 2) { val lift = maxOf(0f, sin(e.age * 9f + s * 1.57f)) * tile * .06f; c.drawOval(X(e.x) + s * rr * .45f - rr * .26f, Y(e.y) - tile * .13f - lift, X(e.x) + s * rr * .45f + rr * .26f, Y(e.y) - lift, f) } }
            c.save(); c.translate(X(e.x), yy)
            if (gone) { val k = min(1f, (1.2f - e.happy) * 3f); c.scale(k, k * (.75f + min(.25f, e.happy))) } else c.rotate(sin(e.age * 9f) * 3f)
            art.fluff(c, coats[i], rr, if (gone) 1f else 0f, e.dir * .8f, (e.age + e.y0) % 3f > 2.87f, e.kind == Land.Kind.HOG); c.restore()
            if (gone) art.heart(c, X(e.x), yy - rr * (1.2f + e.happy), rr * .3f, ((255 * (1 - e.happy / 1.2f)).toInt().coerceIn(0, 255) shl 24) or 0xFF4F86)
        }

        // Piedini di Pip
        f.color = pip.skin.paw; val fy = pip.translationY + pip.height * .84f + tile * .07f
        for (s in -1..1 step 2) { val swing = if (land.ground) sin(step * 5f) * s else .6f * s; val up = if (land.ground) maxOf(0f, cos(step * 5f) * s) * min(1f, abs(land.vx) / 2) * tile * .09f else 0f
            val fx = X(land.x) + s * tile * .17f + swing * tile * .09f * if (land.ground) min(1f, abs(land.vx)) else 1f
            f.alpha = (pip.alpha * 255).toInt(); c.drawOval(fx - tile * .15f, fy - tile * .17f - up, fx + tile * .15f, fy - up, f) }
        f.alpha = 255
    }

    /** Terreno: angoli morbidi dove finisce, glassa colorata in cima. */
    private fun soil(c: Canvas, x: Int, y: Int) {
        fun has(cx: Int, cy: Int) = cy >= Land.H || cx < 0 || cx >= land.width || cy >= 0 && land.grid[cy][cx] == '#'
        val f = art.fill; val l = X(x.toFloat()) - .6f; val r = X(x + 1f) + .6f; val t = Y(y.toFloat()) - .6f; val deep = y == Land.H - 1; val b = if (deep) height.toFloat() + tile else Y(y + 1f) + .6f
        val q = tile * .3f; val mx = (l + r) / 2; val up = has(x, y - 1); val left = has(x - 1, y); val right = has(x + 1, y)
        f.color = look.soil; c.drawRoundRect(l, t, r, b, q, q, f)
        if (up || left) c.drawRect(l, t, mx, t + q, f); if (up || right) c.drawRect(mx, t, r, t + q, f)
        val down = has(x, y + 1); if (down || left) c.drawRect(l, b - q, mx, b, f); if (down || right) c.drawRect(mx, b - q, r, b, f)
        if ((x * 7 + y * 3) % 4 == 0) { f.color = 0x24FFFFFF; c.drawCircle(mx, t + tile * .66f, tile * .09f, f); c.drawCircle(mx + tile * .22f, t + tile * .8f, tile * .05f, f) }
        if (!up) {
            f.color = look.turf; val e = tile * .07f; val h = tile * .2f
            c.drawRoundRect(l - if (left) 0f else e, t, r + if (right) 0f else e, t + h * 1.35f, h * .67f, h * .67f, f)
            if (left) c.drawRect(l, t, mx, t + h * 1.35f, f); if (right) c.drawRect(mx, t, r, t + h * 1.35f, f)
            for (i in 0..2) c.drawCircle(l + (i + .5f) * tile / 3, t + h * 1.25f, tile * (.155f + (x + i) % 2 * .03f), f)
            f.color = 0x4DFFFFFF; c.drawRoundRect(l + if (left) 0f else tile * .1f, t + tile * .05f, r - if (right) 0f else tile * .1f, t + tile * .1f, tile * .025f, tile * .025f, f)
        }
    }

    private fun block(c: Canvas, x: Int, y: Int, t: Char) {
        val f = art.fill; val hop = if (land.bumpX == x && land.bumpY == y && land.bumpAge < .22f) sin(land.bumpAge / .22f * PI.toFloat()) * tile * .28f else 0f
        val l = X(x.toFloat()) + tile * .03f; val r = l + tile * .94f; val safeTop = Y(y.toFloat()) + tile * .03f - hop; val b = safeTop + tile * .94f; val q = tile * .27f; val mx = (l + r) / 2; val my = (safeTop + b) / 2
        val gift = t == '?' || t == '!'
        val base = when (t) { '?' -> 0xFFFFC44D; '!' -> 0xFF7CCBF7; 'x' -> 0xFFE2D5C8; else -> 0xFFFFA9B8 }.toInt()
        f.color = shade(base, .84f); c.drawRoundRect(l, safeTop, r, b, q, q, f)
        f.color = base; c.drawRoundRect(l, safeTop, r, b - tile * .09f, q, q, f)
        f.color = 0x59FFFFFF; c.drawRoundRect(l + tile * .14f, safeTop + tile * .09f, r - tile * .3f, safeTop + tile * .19f, tile * .05f, tile * .05f, f)
        if (gift) {
            val k = 1f + sin(clock * 4f) * .05f
            if (t == '?') art.heart(c, mx, my, tile * .22f * k, -1) else { art.line.color = -1; art.line.strokeWidth = tile * .07f; c.drawCircle(mx, my, tile * .19f * k, art.line); f.color = -1; c.drawCircle(mx - tile * .06f, my - tile * .06f, tile * .035f, f) }
        } else { f.color = shade(base, .84f); c.drawCircle(mx, my, tile * .075f, f) }
    }
    private fun shade(c: Int, k: Float) = (255 shl 24) or (((c shr 16 and 255) * k).toInt() shl 16) or (((c shr 8 and 255) * k).toInt() shl 8) or ((c and 255) * k).toInt()

    /** Cuscino a molla. */
    private fun spring(c: Canvas, x: Float, y: Float, age: Float) {
        val k = if (age < .5f) 1f + sin(age * 24f) * .35f * (1 - age * 2) else 1f; val h = tile * .5f * k; val f = art.fill
        f.color = 0xFF8D6BE0.toInt(); c.drawRoundRect(x - tile * .34f, y - h * .6f, x + tile * .34f, y, tile * .12f, tile * .12f, f)
        f.color = 0xFFFF7FA6.toInt(); c.drawRoundRect(x - tile * .48f, y - h, x + tile * .48f, y - h * .42f, tile * .16f, tile * .16f, f)
        f.color = 0x73FFFFFF; c.drawRoundRect(x - tile * .32f, y - h * .92f, x + tile * .16f, y - h * .78f, tile * .04f, tile * .04f, f)
    }

    private fun thorn(c: Canvas, x: Float, y: Float) {
        val f = art.fill; f.color = 0xFF8A4FA8.toInt()
        for (i in -1..1) { val h = tile * if (i == 0) .62f else .44f; val cx = x + i * tile * .29f; path.rewind(); path.moveTo(cx - tile * .2f, y); path.quadTo(cx - tile * .05f, y - h * .5f, cx, y - h); path.quadTo(cx + tile * .05f, y - h * .5f, cx + tile * .2f, y); path.close(); c.drawPath(path, f) }
        f.color = 0x4DFFFFFF; c.drawCircle(x - tile * .05f, y - tile * .3f, tile * .04f, f)
    }

    private fun puffs(c: Canvas, x: Float, y: Float, n: Int, first: Boolean, last: Boolean) {
        val f = art.fill
        for (k in 0..1) {
            f.color = if (k == 0) 0xFFD5DDF2.toInt() else -1; val dy = if (k == 0) tile * .08f else 0f
            c.drawRoundRect(x - if (first) tile * .1f else 1f, y + dy, x + n * tile + if (last) tile * .1f else 1f, y + tile * .32f + dy, if (first || last) tile * .16f else 0f, if (first || last) tile * .16f else 0f, f)
            for (i in 0 until n * 2) c.drawCircle(x + (i + .5f) * tile / 2, y + tile * .26f + dy, tile * (.2f + i % 2 * .05f), f)
            if (!(first && last)) c.drawRect(x + if (first) tile * .2f else -1f, y + dy, x + n * tile + if (last) -tile * .2f else 1f, y + tile * .3f + dy, f)
        }
    }

    override fun hud(c: Canvas) {
        val w = width.toFloat(); val f = art.fill
        if (land.bubble && phase == Phase.PLAY) { c.save(); c.translate(X(land.x), Y(land.y) - tile * .5f); art.bubble(c, tile * .74f); c.restore() }
        if (land.star > 0 && phase == Phase.PLAY && (land.star > 1.5f || (land.star * 8).toInt() % 2 == 0)) for (i in 0..4) { val a = clock * 4f + i * 1.257f; c.save(); c.translate(X(land.x) + cos(a) * tile * .78f, Y(land.y) - tile * .45f + sin(a) * tile * .62f); art.star(c, tile * .1f); c.restore() }
        if (phase == Phase.PLAY || phase == Phase.READY) {
            fun key(x: Float, on: Boolean, big: Float, dx: Float, dy: Float) {
                f.color = if (on) 0x8CFFFFFF.toInt() else 0x4DFFFFFF; c.drawCircle(x, by(), r * big, f)
                art.line.color = if (on) shade(look.soil, .5f) else -1; art.line.strokeWidth = context.dp(4.5f); val s = context.dp(9f)
                path.rewind(); path.moveTo(x - dx * s * .5f - dy * s, by() - dy * s * .5f - dx * s); path.lineTo(x + dx * s * .5f, by() + dy * s * .5f); path.lineTo(x - dx * s * .5f + dy * s, by() - dy * s * .5f + dx * s); c.drawPath(path, art.line)
            }
            key(lx(), go < 0, 1f, -1f, 0f); key(rx(), go > 0, 1f, 1f, 0f); key(jx(), jump, 1.18f, 0f, -1f)
        }
        if (phase == Phase.PLAY) {
            // Quanta strada manca al cuore
            val bw = context.dp(56f); val y = safeTop + context.dp(88f); val th = context.dp(2.5f); val k = (land.x / land.goal).coerceIn(0f, 1f)
            f.color = (text and 0xFFFFFF) or 0x26000000; c.drawRoundRect(w / 2 - bw, y - th, w / 2 + bw, y + th, th, th, f); f.color = 0xFFFF4F78.toInt(); c.drawRoundRect(w / 2 - bw, y - th, w / 2 - bw + maxOf(th * 2, 2 * bw * k), y + th, th, th, f)
            art.heart(c, w / 2 + bw + context.dp(10f), y, context.dp(5f), 0xFFFF4F78.toInt())
        }
        if (won >= 0) for (i in 0..2) {
            val at = won - .5f - i * .4f; val on = i < land.stars && at > 0; c.save(); c.translate(w / 2 + (i - 1) * context.dp(54f), titleY() + context.dp(44f))
            val s = context.dp(17f) * if (on) 1f + maxOf(0f, .35f - at) * 1.6f else .8f
            if (on) { c.rotate(maxOf(0f, .35f - at) * 160f); art.star(c, s) } else { f.color = (text and 0xFFFFFF) or 0x33000000; c.drawCircle(0f, 0f, s * .6f, f) }; c.restore()
        }
        type.color = text
        if (phase != Phase.READY) { type.textSize = context.dp(15f); c.drawText(tr(R.string.level, land.level), w / 2, safeTop + context.dp(72f), type) }
        if (phase == Phase.PLAY && (intro < 2f || won >= 0)) {
            type.textSize = context.dp(28f); type.alpha = if (won >= 0) 255 else (255 * min(1f, (2f - intro) * 2f)).toInt()
            c.drawText(if (won >= 0) tr(R.string.level_done) else tr(look.name), w / 2, titleY(), type); type.alpha = 255
        }
    }

    override fun titleY() = safeTop + context.dp(130f)
    override fun words(over: Boolean, record: Boolean) =
        if (over) listOf(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.land_result, land.level, land.berries) else tr(R.string.best, best), tr(R.string.land_again))
        else listOf(tr(R.string.g_land), tr(R.string.land_level, land.level, tr(look.name)), tr(R.string.land_tip), tr(R.string.tap_play))
}

package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import kotlin.math.sin

/** Scelta del gioco: in cima quello da riprendere, grande e in movimento; sotto tutti gli altri, col genere e a che punto si è. */
@SuppressLint("ViewConstructor")
class GameMenu(ctx: Context, pick: (Game) -> Unit) : android.widget.ScrollView(ctx) {
    /** A che punto si è: [part] da 0 a 1 se il gioco ha una fine. */
    private class State(val text: String, val part: Float?, val fresh: Boolean)
    private val prefs = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE); private val p = Palette.app(ctx)
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT; private val match = ViewGroup.LayoutParams.MATCH_PARENT

    private fun state(g: Game): State {
        val best = prefs.getInt(g.key, 0); fun stars(n: Int, all: Int) = State("$n/$all", n / all.toFloat(), n == 0 && best == 0)
        return when (g) { Game.SLING -> stars(SlingBook(context).total, Castles.COUNT * 3); Game.LAND -> stars(LandBook(context).total, Land.COUNT * 3); Game.WEIGHTS -> stars(WeightsBook(context).total, Weights.COUNT * 3)
            Game.DREAM -> State(if (best > 0) tr(R.string.d_best, best) else "", null, best == 0); else -> State(if (best > 0) tr(R.string.best, best) else "", null, best == 0) }
    }
    init {
        setBackgroundColor(p.card); clipToPadding = false; isFillViewport = true
        setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; pad(16, 20)
            val book = MunchBook(ctx)
            addView(LinearLayout(ctx).apply {
                gravity = Gravity.CENTER_VERTICAL; addView(ctx.label(tr(R.string.games), 30f, p.text, true).apply { isAccessibilityHeading = true; pad(4, 0) }, LinearLayout.LayoutParams(0, wrap, 1f))
                // I suoni valgono per tutti i giochi, e tacciono comunque se il telefono è silenzioso.
                addView(ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER; background = tappable(p.ripple, ctx.dp(24f), round(p.field, ctx.dp(24f)))
                    fun show() { swap(if (book.sound) R.drawable.ic_volume else R.drawable.ic_mute); setColorFilter(if (book.sound) p.accentText else p.muted); contentDescription = tr(R.string.m_sound) + ": " + tr(if (book.sound) R.string.m_on else R.string.m_off) }
                    show(); setOnClickListener { book.sound = !book.sound; show() } }, LinearLayout.LayoutParams(ctx.dp(48), ctx.dp(48)))
            })
            val hero = Game.entries.firstOrNull { it.name == prefs.getString("lastGame", null) } ?: Game.DREAM
            addView(big(hero, pick), LinearLayout.LayoutParams(match, wrap).apply { topMargin = ctx.dp(16) })
            // Prima quelli mai provati, poi gli altri.
            val rest = ORDER.filter { it != hero }.sortedBy { if (state(it).fresh) 0 else 1 }; val wide = if (ctx.resources.configuration.screenWidthDp > 640) 3 else 2
            for (row in rest.chunked(wide)) addView(LinearLayout(ctx).apply {
                for (i in 0 until wide) { val g = row.getOrNull(i); addView(if (g != null) tile(g, pick) else View(ctx), LinearLayout.LayoutParams(0, match, 1f).apply { if (i > 0) marginStart = ctx.dp(12) }) }
            }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = ctx.dp(12) })
        })
    }

    private fun big(g: Game, pick: (Game) -> Unit) = LinearLayout(context).apply {
        val s = state(g); orientation = LinearLayout.VERTICAL; background = tappable(p.ripple, context.dp(24f), round(p.field, context.dp(24f))); setOnClickListener { pick(g) }
        addView(Cover(context, g, true), LinearLayout.LayoutParams(match, context.dp(184)))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; pad(18, 14)
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(tag(g, s)); addView(context.label(tr(g.title), 22f, p.text, true), LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = context.dp(3) })
                addView(if (s.part != null && !s.fresh) meter(s, p.text, p.muted and 0xFFFFFF or 0x33000000) else context.label(if (s.fresh) tr(g.how) else s.text, 14f, p.muted), LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(5) }) }, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(context.label(tr(if (g == Game.DREAM && prefs.contains("dream")) R.string.d_continue else R.string.play_now), 16f, 0xFF1B1310.toInt(), true).apply { gravity = Gravity.CENTER; background = round(ACCENT, context.dp(24f)); pad(22, 0); minHeight = context.dp(48) }, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = context.dp(14) })
        })
    }
    private fun tag(g: Game, s: State) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; addView(context.label(tr(g.tag), 12.5f, p.accentText, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, wrap, 1f))
        // A chi non ha ancora giocato a niente, "Nuovo" su ogni gioco non direbbe nulla.
        if (s.fresh && (g == Game.DREAM || Game.entries.any { it != g && !state(it).fresh })) addView(context.label(tr(R.string.fresh), 11.5f, 0xFF1B1310.toInt(), true).apply { background = round(0xFFFFD36B.toInt(), context.dp(9f)); maxLines = 1; pad(7, 2) }, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = context.dp(8) })
    }

    private fun tile(g: Game, pick: (Game) -> Unit) = LinearLayout(context).apply {
        val s = state(g); orientation = LinearLayout.VERTICAL; background = tappable(p.ripple, context.dp(24f), round(p.field, context.dp(24f))); setOnClickListener { pick(g) }
        addView(Cover(context, g, false), LinearLayout.LayoutParams(match, context.dp(112)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; pad(14, 12); addView(tag(g, s)); addView(context.label(tr(g.title), 17f, p.text, true), LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = context.dp(3) })
            addView(context.label(tr(g.how), 13f, p.muted).apply { setLineSpacing(context.dp(2f), 1f) }, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = context.dp(4) }); addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            if (!s.fresh) addView(if (s.part != null) meter(s, p.text, p.muted and 0xFFFFFF or 0x33000000) else context.label(s.text, 13f, p.text, true), LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(8) })
        }, LinearLayout.LayoutParams(match, 0, 1f))
    }
    /** Stelle raccolte su quelle che ci sono. */
    private fun meter(s: State, ink: Int, rail: Int) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; contentDescription = tr(R.string.stars_of, s.text.substringBefore('/'), s.text.substringAfter('/'))
        addView(object : View(context) { private val art = Art(); override fun onDraw(c: Canvas) { c.translate(width / 2f, height / 2f); art.star(c, width * .38f) } }, LinearLayout.LayoutParams(context.dp(16), context.dp(16))); addView(context.label(s.text, 13f, ink, true), LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = context.dp(6); marginEnd = context.dp(10) })
        addView(object : View(context) { private val f = Paint(Paint.ANTI_ALIAS_FLAG); override fun onDraw(c: Canvas) { val h = height.toFloat(); f.color = rail; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, f); f.color = 0xFFFFC233.toInt(); if (s.part!! > 0) c.drawRoundRect(0f, 0f, maxOf(h, width * s.part), h, h / 2, h / 2, f) } }, LinearLayout.LayoutParams(0, context.dp(6), 1f))
    }
    private companion object { val ORDER = listOf(Game.DREAM, Game.SLING, Game.WEIGHTS, Game.LAND, Game.PUFF, Game.MUNCH, Game.CATCH) }

    /** La copertina disegnata di un gioco; [alive] la fa muovere piano, finché si vede. */
    private class Cover(ctx: Context, private val g: Game, private val alive: Boolean) : FrameLayout(ctx) {
        private var t = 0f; private var last = 0L; private val dream = if (g == Game.DREAM) Dream(12) else null; private var rays: Rays? = null; private val glass = Paint(Paint.FILTER_BITMAP_FLAG); private val whole = android.graphics.RectF()
        private val art = Art(); private val pip = PipView(ctx, false, still = !alive); private val sky = Paint(); private val troupe = Troupe(art); private val pieces = Pieces(art); private val props = Props(art); private val home = dream?.angle ?: 0f; private var coats = emptyList<android.graphics.Bitmap>()
        init {
            setWillNotDraw(false); addView(pip); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (g != Game.CATCH) pip.mood(PipView.Mood.HAPPY)
            clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height + ctx.dp(24), ctx.dp(24f)) }
        }
        override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val w = r - l; val h = b - t; val s = (h * if (g == Game.LAND) .5f else if (g == Game.SLING) .42f else if (g == Game.WEIGHTS) .56f else .68f).toInt(); val e = MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY); pip.measure(e, e)
            val x = if (g == Game.LAND) (w * .3f).toInt() else if (g == Game.SLING) (w * .36f).toInt() else (w - s) / 2; val y = if (g == Game.LAND) (h * .74f - s * .84f).toInt() else if (g == Game.SLING) (h * .2f).toInt() else h - s + s / 12
            pip.layout(x, y, x + s, y + s)
            val (a, z) = when (g) { Game.CATCH -> 0xFFFFE3B8 to 0xFFFFB9A3; Game.PUFF -> 0xFFC9D8FF to 0xFFF3C6E6; Game.LAND -> 0xFFB5E3FF to 0xFFE9FAEC; Game.MUNCH -> 0xFFFFEFC2 to 0xFFFFC9BD; Game.SLING -> 0xFF8FCFFF to 0xFFFFF1DC; Game.WEIGHTS -> 0xFFD9CCFA to 0xFFFFEAF3; Game.DREAM -> 0xFF2C2458 to 0xFF9C6BB8 }
            sky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), a.toInt(), z.toInt(), Shader.TileMode.CLAMP)
            if (g == Game.MUNCH && coats.isEmpty()) coats = listOf(0, 1, 2, 5).map { Art.coat(it, h * .17f) }
            troupe.comb(h * .16f)
            dream?.let { d -> whole.set(0f, 0f, w.toFloat(), h.toFloat()); if (w > 0 && h > 0) rays = Rays(200, 200 * h / w).apply { dress(d.floor); this@Cover.sky.shader = LinearGradient(0f, 0f, 0f, h * .6f, this.sky, fog, Shader.TileMode.CLAMP) } }
        }
        override fun onDraw(c: Canvas) {
            if (alive && Motion.on && isShown) { val now = System.nanoTime(); if (last != 0L) t += ((now - last) / 1e9f).coerceAtMost(.1f); last = now; postInvalidateDelayed(24) }
            val w = width.toFloat(); val h = height.toFloat(); c.drawRect(0f, 0f, w, h, sky)
            fun at(x: Float, y: Float, turn: Float = 0f, draw: () -> Unit) { c.save(); c.translate(w * x, h * (y + sin(t * 1.7f + x * 9) * .014f)); c.rotate(turn + sin(t * 1.3f + x * 7) * 3); draw(); c.restore() }
            when (g) {
                Game.CATCH -> { at(.2f, .3f, -14f) { art.berry(c, h * .12f) }; at(.8f, .26f, 12f) { art.berry(c, h * .12f) }; at(.34f, .66f, 10f) { art.star(c, h * .09f) }; at(.68f, .64f, -12f) { art.chili(c, h * .09f) }; at(.1f, .74f, 16f) { art.berry(c, h * .08f) }; at(.9f, .72f, -8f) { art.star(c, h * .08f) } }
                Game.PUFF -> { at(.15f, .36f) { troupe.draw(c, Cast.GHOST, h * .2f, 0f, .7f, t) }; at(.85f, .34f) { troupe.draw(c, Cast.ONION, h * .19f, 0f, -.7f, t) }; at(.7f, .74f) { troupe.draw(c, Cast.FLUFF, h * .15f, 1f, 0f, t, 1) }
                    for ((x, y) in listOf(.33f to .5f, .5f to .16f, .3f to .82f)) art.heart(c, w * x, h * y, h * .06f, 0xFFFF4F86.toInt()) }
                Game.MUNCH -> {
                    val at = listOf(.12f to .34f, .25f to .62f, .75f to .62f, .88f to .34f)
                    art.line.color = ACCENT; art.line.strokeWidth = h * .06f; c.drawLine(w * .12f, h * .34f, w * .25f, h * .62f, art.line); c.drawLine(w * .75f, h * .62f, w * .88f, h * .34f, art.line)
                    val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); color = Art.INK; textSize = h * .18f }
                    at.forEachIndexed { i, (x, y) -> at(x, y) { val q = h * .221f; c.drawBitmap(coats[i], null, android.graphics.RectF(-q, -q, q, q), null); art.fill.color = 0x8CFFFFFF.toInt(); c.drawCircle(0f, 0f, h * .11f, art.fill); c.drawText(listOf("3", "5", "7", "×2")[i], 0f, h * .065f, t) } }
                }
                Game.SLING -> {
                    art.cloud(c, w * .2f, h * .3f, h * .17f, 0xCCFFFFFF.toInt()); art.cloud(c, w * .55f, h * .16f, h * .13f, 0xB3FFFFFF.toInt())
                    art.fill.color = 0xFF8AD68F.toInt(); c.drawOval(-w * .1f, h * .74f, w * 1.1f, h * 1.5f, art.fill)
                    // Una costruzione di cuscini e biscotti, che Pip sta per centrare.
                    val u = h * .2f; val tones = intArrayOf(0xFFFF8FAB.toInt(), 0xFF7ED6B7.toInt(), 0xFFB79BFF.toInt(), 0xFFFFCB57.toInt())
                    fun cushion(x: Float, y: Float, k: Int) { art.fill.color = tones[k]; val l = w * .74f + (x - .46f) * u; val b = h * .85f - y * u; c.drawRoundRect(l, b - u * .94f, l + u * .92f, b, u * .26f, u * .26f, art.fill); art.fill.color = 0x33000000; c.drawCircle(l + u * .46f, b - u * .47f, u * .07f, art.fill) }
                    cushion(-1f, 0f, 1); cushion(-1f, .96f, 0); cushion(1f, 0f, 3); cushion(1f, .96f, 2)
                    art.fill.color = 0xFFD79A5C.toInt(); c.drawRoundRect(w * .74f - u * 1.7f, h * .85f - u * 2.22f, w * .74f + u * 1.7f, h * .85f - u * 1.92f, u * .1f, u * .1f, art.fill)
                    at(.74f, .27f) { troupe.draw(c, Cast.PUDDING, h * .13f, 0f, -.8f, 0f) }; at(.74f, .75f) { troupe.draw(c, Cast.SNAIL, h * .12f, 0f, -.8f, 0f, 0, true) }; at(.92f, .75f) { troupe.draw(c, Cast.CACTUS, h * .11f, 0f, -.8f, 0f) }
                    art.fill.color = 0xE6FFFFFF.toInt(); for (i in 0..5) c.drawCircle(w * (.06f + i * .055f), h * (.8f - .09f * i + .006f * i * i), h * (.018f + i * .004f), art.fill)
                }
                Game.WEIGHTS -> {
                    art.cloud(c, w * .12f, h * .3f, h * .16f, 0xB3FFFFFF.toInt()); art.cloud(c, w * .9f, h * .22f, h * .14f, 0xB3FFFFFF.toInt())
                    at(.5f, .5f, 5f) { val u = w * .36f; art.fill.color = 0xFFA66C45.toInt(); c.drawRoundRect(-u, -h * .05f, u, h * .03f, h * .03f, h * .03f, art.fill); art.fill.color = 0xFFD39A6A.toInt(); c.drawRoundRect(-u, -h * .05f, u, h * .005f, h * .025f, h * .025f, art.fill)
                        for ((k, x) in listOf(Weights.Kind.MELON to -.62f, Weights.Kind.BISCUIT to -.2f, Weights.Kind.EGG to .16f, Weights.Kind.SNAIL to .5f, Weights.Kind.BALLOON to .86f)) { c.save(); c.translate(x * u, -h * .05f); pieces.draw(c, k, h * if (k == Weights.Kind.BALLOON) .95f else 1.15f, null, 0f, 5f); c.restore() } }
                }
                Game.DREAM -> { val d = dream!!; val r = rays ?: return; val a = Motion.on.let { sin(t * .35f) * .32f }; art.stars(c, w, h * .5f, 26, 0xB3FFFFFF.toInt()); d.x = d.floor.rooms[0].cx + .5f; d.y = d.floor.rooms[0].cy + .5f; d.angle = home + a; r.cast(d, .5f, r.h * .56f, 0f); c.drawBitmap(r.image, null, whole, glass)
                    at(.17f - a * .3f, .56f) { troupe.draw(c, Cast.GHOST, h * .15f, 0f, .7f, t) }; at(.84f - a * .3f, .6f) { troupe.draw(c, Cast.FLUFF, h * .16f, 0f, -.7f, t, 1) }; at(.3f - a * .5f, .22f) { props.guest(c, 5, h * .1f, t) }; at(.7f - a * .5f, .2f, 14f) { props.toy(c, Toy.Kind.CRUMBS, h * .08f) } }
                Game.LAND -> {
                    art.cloud(c, w * .2f, h * .26f, h * .2f, 0xCCFFFFFF.toInt()); art.cloud(c, w * .62f, h * .18f, h * .15f, 0xCCFFFFFF.toInt())
                    art.fill.color = 0xFFBFE8D2.toInt(); c.drawCircle(w * .22f, h * 1.2f, h * .72f, art.fill); c.drawCircle(w * .8f, h * 1.3f, h * .78f, art.fill)
                    art.fill.color = 0xFFE9B98F.toInt(); c.drawRect(0f, h * .78f, w, h, art.fill)
                    art.fill.color = 0xFF6CCB8C.toInt(); c.drawRect(0f, h * .74f, w, h * .82f, art.fill); var x = 0f; while (x < w + h * .1f) { c.drawCircle(x, h * .82f, h * .055f, art.fill); x += h * .095f }
                    art.fill.color = pip.skin.paw; for (s in 0..1) { val fx = pip.left + pip.width * (.38f + s * .26f); c.drawOval(fx - h * .06f, h * .69f, fx + h * .06f, h * .755f, art.fill) }
                    at(.66f, .59f) { troupe.draw(c, Cast.CACTUS, h * .15f, 0f, -.8f, 0f) }
                    for (i in 0..2) at(.45f + i * .06f, .36f) { art.berry(c, h * .06f) }
                    art.line.color = -1; art.line.strokeWidth = h * .035f; c.drawLine(w * .87f, h * .74f, w * .87f, h * .36f, art.line); art.heart(c, w * .87f, h * .3f, h * .13f, 0xFFFF4F78.toInt())
                }
            }
        }
    }
}

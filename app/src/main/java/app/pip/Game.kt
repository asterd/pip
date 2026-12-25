package app.pip

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import kotlin.math.min
import kotlin.math.sin

class GameActivity : Activity() {
    private var game: Playable? = null
    private var direct = false; private var home = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val asked = Game.entries.firstOrNull { it.name == intent.getStringExtra("game") }
        direct = asked != null
        if (asked != null) play(asked) else menu()
    }
    override fun onPause() { super.onPause(); game?.pause() }

    private fun bars(light: Boolean) {
        val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (light) both else 0, both)
    }
    private fun play(g: Game) {
        if (g == Game.MUNCH) return home()
        stage(g.view(this) { leave() }, !Palette(this).dark || g == Game.LAND)
    }
    /** "Fame di numeri" ha una schermata propria, con modalità e traguardi. */
    private fun home() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); game = null; home = true
        setContentView(MunchHome(this) { stage(MunchView(this, it) { leave() }, !Palette(this).dark) }); bars(!Palette(this).dark)
    }
    private fun stage(v: Playable, light: Boolean) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = v; setContentView(v); v.requestApplyInsets(); bars(light)
    }
    private fun menu() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = null; home = false; setContentView(GameMenu(this, ::play)); bars(!Palette(this).dark)
    }
    /** Da un gioco si torna al menu, se è da lì che si è partiti. */
    private fun leave() { if (game != null && home) home() else if ((game != null || home) && !direct) menu() else finish() }

    @Suppress("DEPRECATION") @Deprecated("Il gesto indietro porta prima al menu")
    override fun onBackPressed() = leave()
}

/** Scelta del gioco: una copertina disegnata per ciascuno. */
@SuppressLint("ViewConstructor")
class GameMenu(ctx: Context, pick: (Game) -> Unit) : android.widget.ScrollView(ctx) {
    init {
        val p = Palette(ctx); setBackgroundColor(p.card); clipToPadding = false; isFillViewport = true
        setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; pad(20, 24)
            addView(ctx.label(tr(R.string.games), 30f, p.text, true).apply { isAccessibilityHeading = true })
            for (g in Game.entries) addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; background = tappable(p.ripple, ctx.dp(26f), round(p.field, ctx.dp(26f))); setOnClickListener { pick(g) }
                addView(Cover(ctx, g), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(132)))
                val best = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE).getInt(g.key, 0)
                addView(LinearLayout(ctx).apply {
                    pad(18, 14); gravity = android.view.Gravity.CENTER_VERTICAL
                    addView(LinearLayout(ctx).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(ctx.label(ctx.tr(g.title), 19f, p.text, true)); addView(ctx.label(ctx.tr(g.how), 14f, p.muted), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(4) })
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    if (best > 0) addView(ctx.label("$best", 18f, p.accentText, true).apply { contentDescription = tr(R.string.best, best) })
                })
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(18) })
        })
    }

    private class Cover(ctx: Context, private val g: Game) : FrameLayout(ctx) {
        private val art = Art(); private val pip = PipView(ctx, false, still = true); private val sky = Paint(); private var coats = emptyList<android.graphics.Bitmap>()
        init {
            setWillNotDraw(false); addView(pip); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (g != Game.CATCH) pip.mood(PipView.Mood.HAPPY)
            clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height + ctx.dp(26), ctx.dp(26f)) }
        }
        override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val w = r - l; val h = b - t; val s = (h * if (g == Game.LAND) .5f else .68f).toInt(); val e = MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY); pip.measure(e, e)
            val x = if (g == Game.LAND) (w * .3f).toInt() else (w - s) / 2; val y = if (g == Game.LAND) (h * .74f - s * .84f).toInt() else h - s + s / 12
            pip.layout(x, y, x + s, y + s)
            val (a, z) = when (g) { Game.CATCH -> 0xFFFFE3B8 to 0xFFFFB9A3; Game.PUFF -> 0xFFC9D8FF to 0xFFF3C6E6; Game.LAND -> 0xFFB5E3FF to 0xFFE9FAEC; Game.MUNCH -> 0xFFFFEFC2 to 0xFFFFC9BD }
            sky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), a.toInt(), z.toInt(), Shader.TileMode.CLAMP)
            if (coats.isEmpty()) coats = when (g) { Game.CATCH -> emptyList(); Game.PUFF -> listOf(0, 1, 2).map { Art.coat(it, h * .2f) }; Game.LAND -> listOf(Art.coat(1, h * .15f)); Game.MUNCH -> listOf(0, 1, 2, 5).map { Art.coat(it, h * .17f) } }
        }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); c.drawRect(0f, 0f, w, h, sky)
            fun at(x: Float, y: Float, turn: Float = 0f, draw: () -> Unit) { c.save(); c.translate(w * x, h * y); c.rotate(turn); draw(); c.restore() }
            when (g) {
                Game.CATCH -> { at(.2f, .3f, -14f) { art.berry(c, h * .12f) }; at(.8f, .26f, 12f) { art.berry(c, h * .12f) }; at(.34f, .66f, 10f) { art.star(c, h * .09f) }; at(.68f, .64f, -12f) { art.chili(c, h * .09f) }; at(.1f, .74f, 16f) { art.berry(c, h * .08f) }; at(.9f, .72f, -8f) { art.star(c, h * .08f) } }
                Game.PUFF -> { at(.16f, .36f) { art.fluff(c, coats[0], h * .2f, 0f, .7f, false) }; at(.84f, .34f) { art.fluff(c, coats[2], h * .2f, 0f, -.7f, false) }; at(.68f, .72f) { art.fluff(c, coats[1], h * .15f, 1f, 0f, false) }
                    for ((x, y) in listOf(.33f to .5f, .5f to .16f, .3f to .82f)) art.heart(c, w * x, h * y, h * .06f, 0xFFFF4F86.toInt()) }
                Game.MUNCH -> {
                    val at = listOf(.12f to .34f, .25f to .62f, .75f to .62f, .88f to .34f)
                    art.line.color = ACCENT; art.line.strokeWidth = h * .06f; c.drawLine(w * .12f, h * .34f, w * .25f, h * .62f, art.line); c.drawLine(w * .75f, h * .62f, w * .88f, h * .34f, art.line)
                    val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); color = Art.INK; textSize = h * .18f }
                    at.forEachIndexed { i, (x, y) -> at(x, y) { val q = h * .221f; c.drawBitmap(coats[i], null, android.graphics.RectF(-q, -q, q, q), null); art.fill.color = 0x8CFFFFFF.toInt(); c.drawCircle(0f, 0f, h * .11f, art.fill); c.drawText(listOf("3", "5", "7", "×2")[i], 0f, h * .065f, t) } }
                }
                Game.LAND -> {
                    art.cloud(c, w * .2f, h * .26f, h * .2f, 0xCCFFFFFF.toInt()); art.cloud(c, w * .62f, h * .18f, h * .15f, 0xCCFFFFFF.toInt())
                    art.fill.color = 0xFFBFE8D2.toInt(); c.drawCircle(w * .22f, h * 1.2f, h * .72f, art.fill); c.drawCircle(w * .8f, h * 1.3f, h * .78f, art.fill)
                    art.fill.color = 0xFFE9B98F.toInt(); c.drawRect(0f, h * .78f, w, h, art.fill)
                    art.fill.color = 0xFF6CCB8C.toInt(); c.drawRect(0f, h * .74f, w, h * .82f, art.fill); var x = 0f; while (x < w + h * .1f) { c.drawCircle(x, h * .82f, h * .055f, art.fill); x += h * .095f }
                    art.fill.color = pip.skin.paw; for (s in 0..1) { val fx = pip.left + pip.width * (.38f + s * .26f); c.drawOval(fx - h * .06f, h * .69f, fx + h * .06f, h * .755f, art.fill) }
                    at(.66f, .59f) { art.fluff(c, coats[0], h * .15f, 0f, -.8f, false) }
                    for (i in 0..2) at(.45f + i * .06f, .36f) { art.berry(c, h * .06f) }
                    art.line.color = -1; art.line.strokeWidth = h * .035f; c.drawLine(w * .87f, h * .74f, w * .87f, h * .36f, art.line); art.heart(c, w * .87f, h * .3f, h * .13f, 0xFFFF4F78.toInt())
                }
            }
        }
    }
}

/** Acchiappa le fragole: si trascina Pip con un dito. */
@SuppressLint("ViewConstructor")
class GameView(ctx: Context, quit: () -> Unit) : Playable(ctx) {
    private enum class Phase { READY, PLAY, PAUSED, OVER }
    private class Pop(val text: String, val x: Float, val y: Float, val color: Int, var age: Float = 0f)

    private val p = Palette(ctx)
    private val prefs = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE)
    private val pip = PipView(ctx, false)
    private val close = ImageView(ctx)
    private var phase = Phase.READY
    private var game = Catch(2f)
    private var x = .5f; private var aim = .5f; private var last = 0L
    private var best = prefs.getInt("best", 0); private var record = false
    private var top = 0; private var bottom = 0; private var calm = 0f
    private val pops = ArrayList<Pop>()

    private val sky = Paint()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val art = Art()
    private val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }

    init {
        setWillNotDraw(false)
        addView(pip)
        close.apply {
            setImageResource(R.drawable.ic_close); scaleType = ImageView.ScaleType.CENTER; setColorFilter(p.text)
            background = tappable(p.ripple, ctx.dp(24f)); contentDescription = tr(R.string.close_game); setOnClickListener { quit() }
        }
        addView(close, LayoutParams(ctx.dp(48), ctx.dp(48)))
        contentDescription = tr(R.string.catch_cd)
    }

    /** Altezza utile in larghezze di schermo. */
    private fun tall() = (height - bottom) / width.toFloat()

    override fun onApplyWindowInsets(i: WindowInsets): WindowInsets {
        val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); top = s.top; bottom = s.bottom
        requestLayout(); return WindowInsets.CONSUMED
    }

    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val size = ((r - l) * .32f).toInt()
        val exact = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY); pip.measure(exact, exact)
        val y = b - t - bottom - size - context.dp(8)
        pip.layout(0, y, size, y + size)
        close.layout(r - l - context.dp(58), top + context.dp(10), r - l - context.dp(10), top + context.dp(58))
        sky.shader = LinearGradient(0f, 0f, 0f, (b - t).toFloat(), if (p.dark) 0xFF17171A.toInt() else 0xFFEAF4FF.toInt(), if (p.dark) 0xFF2B2436.toInt() else 0xFFFFE6DA.toInt(), Shader.TileMode.CLAMP)
        place()
    }
    private fun place() { pip.translationX = x * width - pip.width / 2f }

    override fun pause() { if (phase == Phase.PLAY) { phase = Phase.PAUSED; invalidate() } }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Un attimo di attesa a fine partita, per non ripartire per sbaglio.
                if (phase == Phase.OVER && calm < .6f) return true
                if (phase == Phase.READY || phase == Phase.OVER) { game = Catch(tall()); pops.clear(); record = false; pip.mood(PipView.Mood.CALM) }
                if (phase != Phase.PLAY) { phase = Phase.PLAY; last = 0; invalidate() }
                aim = e.x / width
            }
            MotionEvent.ACTION_MOVE -> aim = e.x / width
        }
        aim = aim.coerceIn(.1f, .9f)
        return true
    }

    override fun onInterceptTouchEvent(e: MotionEvent) = false

    /** Un passo di gioco; separato dal disegno per poterlo provare. */
    fun advance(dt: Float) {
        calm += dt
        pops.forEach { it.age += dt }; pops.removeAll { it.age > .8f }
        if (phase != Phase.PLAY) return
        val before = x
        x += (aim - x) * min(1f, dt * 16f); place()
        pip.lookAt((x - before) * 40f); pip.rotation = ((x - before) * 500f).coerceIn(-14f, 14f)
        val y = tall() - .36f
        for (e in game.step(dt, x)) when (e) {
            Catch.Event.YUM -> { pip.react(PipView.Mood.HAPPY, .35f); pops += Pop("+${game.bonus}", x, y, p.text); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            Catch.Event.SHINE -> { pip.cuddle(); pops += Pop("+${5 * game.bonus}", x, y, p.accentText); performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
            Catch.Event.OUCH -> { pip.react(PipView.Mood.WORRIED, 1f); pops += Pop(tr(R.string.hot), x, y, p.accentText); performHapticFeedback(HapticFeedbackConstants.REJECT) }
            Catch.Event.OVER -> {
                phase = Phase.OVER; calm = 0f; pip.rotation = 0f; performHapticFeedback(HapticFeedbackConstants.REJECT)
                record = game.score > best
                if (record) { best = game.score; prefs.edit().putInt("best", best).apply(); pip.mood(PipView.Mood.HAPPY) } else pip.mood(PipView.Mood.WORRIED)
            }
        }
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); if (last != 0L) advance(min((now - last) / 1e9f, .05f)); last = now
        val w = width.toFloat()
        c.drawRect(0f, 0f, w, height.toFloat(), sky)
        fill.color = if (p.dark) 0x14FFFFFF else 0x14000000
        c.drawOval(x * w - w * .13f, pip.bottom - w * .035f, x * w + w * .13f, pip.bottom + w * .005f, fill)
        for (i in game.items) {
            c.save(); c.translate(i.x * w, i.y * w); c.rotate(i.spin * 25f + sin(i.y * 5f) * 8f)
            val r = w * .055f
            when (i.kind) { Catch.Kind.BERRY -> art.berry(c, r); Catch.Kind.STAR -> art.star(c, r); Catch.Kind.CHILI -> art.chili(c, r) }
            c.restore()
        }
        for (q in pops) { type.color = q.color; type.alpha = (255 * (1 - q.age / .8f)).toInt(); type.textSize = context.dp(20f); c.drawText(q.text, q.x * w, q.y * w - q.age * w * .12f, type) }

        // Vite e punteggio
        for (i in 0..2) { art.heart(c, context.dp(30f + i * 26f), top + context.dp(34f), context.dp(9f), if (i < game.lives) 0xFFFF5C7A.toInt() else if (p.dark) 0x26FFFFFF else 0x1F000000) }
        if (phase != Phase.READY) {
            type.color = p.text; type.textSize = context.dp(44f); c.drawText("${game.score}", w / 2, top + context.dp(50f), type)
            if (game.bonus > 1 && phase == Phase.PLAY) { type.color = p.accentText; type.textSize = context.dp(16f); c.drawText("x${game.bonus}", w / 2, top + context.dp(74f), type) }
        }
        val mid = height * .36f
        fun lines(title: String, vararg rest: String) {
            type.color = p.text; type.textSize = context.dp(30f); c.drawText(title, w / 2, mid, type)
            type.color = p.muted; type.textSize = context.dp(16f); rest.forEachIndexed { i, s -> c.drawText(s, w / 2, mid + context.dp(36f + i * 26f), type) }
        }
        when (phase) {
            Phase.READY -> {
                lines(tr(R.string.g_catch), tr(R.string.catch_1), tr(R.string.catch_2), if (best > 0) tr(R.string.best, best) else "")
                val y = mid + context.dp(130f); val r = w * .06f
                c.save(); c.translate(w * .32f, y); art.berry(c, r); c.translate(w * .18f, 0f); art.star(c, r); c.translate(w * .18f, 0f); art.chili(c, r); c.restore()
                type.color = p.accentText; type.textSize = context.dp(18f); c.drawText(tr(R.string.tap_play), w / 2, y + context.dp(76f), type)
            }
            Phase.PAUSED -> lines(tr(R.string.paused), tr(R.string.resume))
            Phase.OVER -> lines(if (record) tr(R.string.new_best) else tr(R.string.game_over), if (record) tr(R.string.your_best) else tr(R.string.best, best), tr(R.string.tap_again))
            Phase.PLAY -> {}
        }
        if (phase == Phase.PLAY || phase == Phase.OVER) postInvalidateOnAnimation()
    }
}

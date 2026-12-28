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
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout

class GameActivity : Activity() {
    private var game: Playable? = null; set(v) { field = v; PipService.playing = v != null }
    private var direct = false; private var home: Game? = null; private var maze = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val asked = Game.entries.firstOrNull { it.name == intent.getStringExtra("game") }
        direct = asked != null
        if (asked != null) play(asked) else menu()
    }
    override fun onPause() { super.onPause(); game?.pause() }
    override fun onStart() { super.onStart(); front = java.lang.ref.WeakReference(this); PipService.playing = game != null }
    /** Se nel frattempo si è aperto un altro gioco, chi si chiude non deve far ricomparire Pip al bordo. */
    override fun onStop() { super.onStop(); if (front?.get() === this) PipService.playing = false }
    private companion object { var front: java.lang.ref.WeakReference<GameActivity>? = null }

    private fun bars(light: Boolean) {
        val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (light) both else 0, both)
    }
    private fun play(g: Game) {
        if (g != Game.CATCH && g != Game.PUFF) return home(g)
        stage(g.view(this) { leave() }, !Palette(this).dark)
    }
    /** I giochi a livelli o con più modalità hanno una schermata propria, da cui si sceglie cosa giocare. */
    private fun home(g: Game) {
        turn(false); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); game = null; home = g; val light = !Palette(this).dark
        setContentView(backed(when (g) { Game.MUNCH -> MunchHome(this, ::puzzles) { stage(MunchView(this, it) { leave() }, light) }; Game.LAND -> LandHome(this) { stage(LandView(this, it) { leave() }, true) }; Game.WEIGHTS -> WeightsHome(this) { stage(WeightsView(this, it) { leave() }, true) }; else -> SlingHome(this) { stage(SlingView(this, it) { leave() }, true) } })); bars(!Palette.app(this).dark)
    }
    /** La mappa dei rompicapo sta un passo dentro a "Fame di numeri". */
    private fun puzzles() { turn(false); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); game = null; maze = true; setContentView(backed(PuzzleHome(this) { stage(PuzzleView(this, it) { leave() }, !Palette(this).dark) })); bars(!Palette.app(this).dark) }
    /** La fionda si gioca col telefono in orizzontale; tutto il resto in verticale. */
    private fun turn(wide: Boolean) { requestedOrientation = if (wide) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    private fun stage(v: Playable, light: Boolean) {
        turn(v is SlingView)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = v; setContentView(v); v.requestApplyInsets(); bars(light)
    }
    private fun menu() {
        turn(false); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = null; home = null; setContentView(backed(GameMenu(this, ::play))); bars(!Palette.app(this).dark)
    }
    /** Da un gioco si torna al menu, se è da lì che si è partiti. */
    private fun leave() { val h = home; if (maze) { if (game != null) puzzles() else { maze = false; home(Game.MUNCH) }; return }
        if (game != null && h != null) home(h) else if ((game != null || h != null) && !direct) menu() else finish() }

    @Suppress("DEPRECATION") @Deprecated("Il gesto indietro porta prima al menu")
    override fun onBackPressed() = leave()
}

/** Scelta del gioco: una copertina disegnata per ciascuno. */
@SuppressLint("ViewConstructor")
class GameMenu(ctx: Context, pick: (Game) -> Unit) : android.widget.ScrollView(ctx) {
    init {
        val p = Palette.app(ctx); setBackgroundColor(p.card); clipToPadding = false; isFillViewport = true
        setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; pad(20, 24)
            addView(ctx.label(tr(R.string.games), 30f, p.text, true).apply { isAccessibilityHeading = true })
            for (g in Game.entries.sortedByDescending { if (it == Game.SLING) 2 else if (it == Game.WEIGHTS) 1 else 0 }) addView(LinearLayout(ctx).apply {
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
            // I suoni valgono per tutti i giochi, e tacciono comunque se il telefono è silenzioso.
            val book = MunchBook(ctx); val state = ctx.label(tr(if (book.sound) R.string.m_on else R.string.m_off), 16f, p.accentText, true)
            addView(LinearLayout(ctx).apply {
                gravity = android.view.Gravity.CENTER_VERTICAL; minimumHeight = ctx.dp(56); background = tappable(p.ripple, ctx.dp(18f))
                addView(ctx.label(tr(R.string.m_sound), 16f, p.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); addView(state)
                setOnClickListener { book.sound = !book.sound; state.text = tr(if (book.sound) R.string.m_on else R.string.m_off) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(12) })
        })
    }

    private class Cover(ctx: Context, private val g: Game) : FrameLayout(ctx) {
        private val art = Art(); private val pip = PipView(ctx, false, still = true); private val sky = Paint(); private val troupe = Troupe(art); private val pieces = Pieces(art); private var coats = emptyList<android.graphics.Bitmap>()
        init {
            setWillNotDraw(false); addView(pip); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (g != Game.CATCH) pip.mood(PipView.Mood.HAPPY)
            clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height + ctx.dp(26), ctx.dp(26f)) }
        }
        override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val w = r - l; val h = b - t; val s = (h * if (g == Game.LAND) .5f else if (g == Game.SLING) .42f else if (g == Game.WEIGHTS) .56f else .68f).toInt(); val e = MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY); pip.measure(e, e)
            val x = if (g == Game.LAND) (w * .3f).toInt() else if (g == Game.SLING) (w * .36f).toInt() else (w - s) / 2; val y = if (g == Game.LAND) (h * .74f - s * .84f).toInt() else if (g == Game.SLING) (h * .2f).toInt() else h - s + s / 12
            pip.layout(x, y, x + s, y + s)
            val (a, z) = when (g) { Game.CATCH -> 0xFFFFE3B8 to 0xFFFFB9A3; Game.PUFF -> 0xFFC9D8FF to 0xFFF3C6E6; Game.LAND -> 0xFFB5E3FF to 0xFFE9FAEC; Game.MUNCH -> 0xFFFFEFC2 to 0xFFFFC9BD; Game.SLING -> 0xFF8FCFFF to 0xFFFFF1DC; Game.WEIGHTS -> 0xFFD9CCFA to 0xFFFFEAF3 }
            sky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), a.toInt(), z.toInt(), Shader.TileMode.CLAMP)
            if (g == Game.MUNCH && coats.isEmpty()) coats = listOf(0, 1, 2, 5).map { Art.coat(it, h * .17f) }
            troupe.comb(h * .16f)
        }
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat(); c.drawRect(0f, 0f, w, h, sky)
            fun at(x: Float, y: Float, turn: Float = 0f, draw: () -> Unit) { c.save(); c.translate(w * x, h * y); c.rotate(turn); draw(); c.restore() }
            when (g) {
                Game.CATCH -> { at(.2f, .3f, -14f) { art.berry(c, h * .12f) }; at(.8f, .26f, 12f) { art.berry(c, h * .12f) }; at(.34f, .66f, 10f) { art.star(c, h * .09f) }; at(.68f, .64f, -12f) { art.chili(c, h * .09f) }; at(.1f, .74f, 16f) { art.berry(c, h * .08f) }; at(.9f, .72f, -8f) { art.star(c, h * .08f) } }
                Game.PUFF -> { at(.15f, .36f) { troupe.draw(c, Cast.GHOST, h * .2f, 0f, .7f, 0f) }; at(.85f, .34f) { troupe.draw(c, Cast.ONION, h * .19f, 0f, -.7f, 0f) }; at(.7f, .74f) { troupe.draw(c, Cast.FLUFF, h * .15f, 1f, 0f, 0f, 1) }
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

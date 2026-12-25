package app.pip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.min

/** Vista di gioco col tasto chiudi, la pausa e gli spazi di sistema. */
@SuppressLint("ViewConstructor")
abstract class Playable(ctx: Context) : FrameLayout(ctx) {
    abstract fun pause()
}

/** Base dei giochi: ciclo, fasi, punteggio e scritte. Chi la estende mette regole e disegni. */
abstract class Stage(ctx: Context, private val key: String, private val quit: () -> Unit) : Playable(ctx) {
    enum class Phase { READY, PLAY, PAUSED, OVER }
    private class Pop(val text: String, var x: Float, var y: Float, val color: Int, var age: Float = 0f)

    protected val p = Palette(ctx)
    protected val prefs = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE)!!
    protected val art = Art()
    protected val pip = PipView(ctx, false)
    protected val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val close = ImageView(ctx)
    private val pops = ArrayList<Pop>()
    var phase = Phase.READY; protected set
    protected var safeTop = 0; protected var safeBottom = 0
    protected var clock = 0f; private var calm = 0f; private var last = 0L
    protected var best = prefs.getInt(key, 0); private set
    private var record = false

    init {
        setWillNotDraw(false); clipChildren = false
        addView(pip)
        close.apply { setImageResource(R.drawable.ic_close); scaleType = ImageView.ScaleType.CENTER; background = tappable(0x22000000, ctx.dp(24f), round(0x33FFFFFF, ctx.dp(24f))); contentDescription = tr(R.string.close_game); setOnClickListener { quit() } }
        addView(close, LayoutParams(ctx.dp(48), ctx.dp(48)))
    }

    /** Colore delle scritte sullo sfondo del gioco. */
    protected abstract val text: Int
    protected abstract val score: Int
    protected abstract val lives: Int
    protected abstract fun begin()
    protected abstract fun update(dt: Float)
    protected abstract fun world(c: Canvas)
    /** Titolo e righe per l'inizio e per la fine. */
    protected abstract fun words(over: Boolean, record: Boolean): List<String>
    protected abstract fun touch(e: MotionEvent)
    protected abstract fun arrange(w: Int, h: Int)
    protected open fun hud(c: Canvas) {}

    protected fun play() { phase = Phase.PLAY; last = 0; changed(); invalidate() }
    /** Il tocco che fa partire o riprendere non vale come mossa. */
    /** Finita la partita si esce, invece di ricominciare. */
    protected open val once = false
    protected open val skipTouch = false
    /** La fase è cambiata: chi ha tasti propri li mostra o li nasconde. */
    protected open fun changed() {}
    protected fun pop(s: String, x: Float, y: Float, color: Int = text) { pops += Pop(s, x, y, color) }
    protected fun buzz(kind: Int) = performHapticFeedback(kind)
    protected fun end() {
        phase = Phase.OVER; calm = 0f; record = score > best; pip.rotation = 0f; pip.alpha = 1f
        if (record) { best = score; prefs.edit().putInt(key, best).apply() }
        pip.mood(if (record) PipView.Mood.HAPPY else PipView.Mood.WORRIED); changed()
    }

    override fun pause() { if (phase == Phase.PLAY) { phase = Phase.PAUSED; changed(); invalidate() } }

    override fun onApplyWindowInsets(i: WindowInsets): WindowInsets {
        val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); safeTop = s.top; safeBottom = s.bottom
        requestLayout(); return WindowInsets.CONSUMED
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        close.setColorFilter(text)
        close.layout(r - l - context.dp(58), safeTop + context.dp(10), r - l - context.dp(10), safeTop + context.dp(58))
        arrange(r - l, b - t)
    }
    protected fun seat(size: Int) { val e = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY); pip.measure(e, e); pip.layout(0, 0, size, size) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN && phase != Phase.PLAY) {
            // Un attimo di attesa a fine partita, per non ripartire per sbaglio.
            if (phase == Phase.OVER && calm < .7f) return true
            if (phase == Phase.OVER && once) { quit(); return true }
            if (phase != Phase.PAUSED) { pops.clear(); pip.mood(PipView.Mood.CALM); begin() }
            play(); if (skipTouch) return true
        }
        touch(e); return true
    }

    /** Un passo di gioco; separato dal disegno per poterlo provare. */
    fun advance(dt: Float) {
        clock += dt; calm += dt
        pops.forEach { it.age += dt }; pops.removeAll { it.age > .9f }
        if (phase == Phase.PLAY) update(dt)
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); if (last != 0L) advance(min((now - last) / 1e9f, .05f)); last = now
        world(c)
        if (phase == Phase.PLAY || phase == Phase.OVER) postInvalidateOnAnimation() else last = 0
    }

    /** Punteggio e scritte stanno sopra a Pip. */
    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        val w = width.toFloat()
        // Un velo leggero, così le scritte si leggono anche sopra ai personaggi.
        if (phase == Phase.OVER || phase == Phase.PAUSED) c.drawColor(if (text ushr 16 and 255 > 150) 0x99120F2C.toInt() else 0x99FFFFFF.toInt())
        hud(c)
        for (q in pops) { type.color = q.color; type.alpha = (255 * min(1f, (1 - q.age / .9f) * 2)).toInt(); type.textSize = context.dp(19f); c.drawText(q.text, q.x, q.y - q.age * context.dp(46f), type) }
        if (lives >= 0) for (i in 0..2) art.heart(c, context.dp(30f + i * 26f), safeTop + context.dp(34f), context.dp(9f), if (i < lives) 0xFFFF4F78.toInt() else (text and 0xFFFFFF) or 0x33000000)
        if (phase != Phase.READY) { type.color = text; type.textSize = context.dp(40f); c.drawText("$score", w / 2, safeTop + context.dp(48f), type) }
        if (phase == Phase.PLAY) return
        val s = if (phase == Phase.PAUSED) listOf(tr(R.string.paused), tr(R.string.resume)) else words(phase == Phase.OVER, record)
        val y = titleY()
        type.color = text; type.textSize = context.dp(30f); c.drawText(s[0], w / 2, y, type)
        type.textSize = context.dp(16f); type.alpha = 215; for (i in 1 until s.size) c.drawText(s[i], w / 2, y + context.dp(8f + i * 27f), type)
    }
    protected open fun titleY() = height * .36f
}

/** I giochi. */
enum class Game(val title: Int, val how: Int, val key: String) {
    CATCH(R.string.g_catch, R.string.g_catch_how, "best"),
    PUFF(R.string.g_puff, R.string.g_puff_how, "bestPuff"),
    LAND(R.string.g_land, R.string.g_land_how, "bestLand"),
    MUNCH(R.string.g_munch, R.string.g_munch_how, "bestMunch");

    fun view(c: Context, quit: () -> Unit): Playable = when (this) { CATCH -> GameView(c, quit); PUFF -> PuffView(c, quit); LAND -> LandView(c, quit); MUNCH -> MunchView(c, quit = quit) }

    companion object {
        private val words = mapOf("fragole" to CATCH, "acchiappa le fragole" to CATCH, "gioca fragole" to CATCH, "sparatutto" to PUFF, "coccole" to PUFF, "pioggia di coccole" to PUFF, "batuffoli" to PUFF,
            "paese morbido" to LAND, "piattaforme" to LAND, "gioco piattaforme" to LAND, "avventura" to LAND,
            "fame di numeri" to MUNCH, "matematica" to MUNCH, "gioco matematico" to MUNCH, "somme" to MUNCH, "sfida del giorno" to MUNCH, "sfida" to MUNCH,
            "strawberries" to CATCH, "strawberry catch" to CATCH, "cuddles" to PUFF, "cuddle rain" to PUFF, "shooter" to PUFF, "adventure" to LAND, "softland" to LAND, "platformer" to LAND,
            "maths" to MUNCH, "math" to MUNCH, "math game" to MUNCH, "maths game" to MUNCH, "number munch" to MUNCH, "daily challenge" to MUNCH)
        private val any = setOf("gioca", "gioco", "giochi", "giochiamo", "giochiamo?", "play", "game", "games", "let's play")
        /** Il gioco chiesto a parole; [known] dice se è una richiesta di gioco, anche senza sceglierne uno. */
        fun asked(q: String): Game? = AppSearch.normalize(q).removePrefix("gioca a ").removePrefix("gioca al ").removePrefix("play ").let { words[it] }
        fun known(q: String) = asked(q) != null || AppSearch.normalize(q) in any
    }
}

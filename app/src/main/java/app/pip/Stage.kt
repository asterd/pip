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
    enum class Phase { READY, PLAY, PAUSED, CHOOSE, OVER }
    /** Una carta fra cui scegliere: [level] pallini pieni su [max]. */
    protected class Card(val title: String, val how: String, val level: Int, val max: Int, val draw: (Canvas, Float) -> Unit)
    private class Pop(val text: String, var x: Float, var y: Float, val color: Int, var age: Float = 0f)

    protected val p = Palette(ctx)
    protected val prefs = ctx.getSharedPreferences("pip", Context.MODE_PRIVATE)!!
    protected val art = Art()
    protected val pip = PipView(ctx, false)
    protected val type = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val close = ImageView(ctx); private val hold = ImageView(ctx)
    /** Chi ha disattivato le animazioni del telefono non vede scosse né rallentatori. */
    private val still = !android.animation.ValueAnimator.areAnimatorsEnabled()
    protected var chime: Chime? = null; private set
    /** Schizzi, cuoricini e coriandoli: volano, rallentano e svaniscono. */
    protected enum class Bit { DOT, HEART, STAR, PAPER }
    private class Speck(val kind: Bit, var x: Float, var y: Float, var vx: Float, var vy: Float, val size: Float, val color: Int, val life: Float, val spin: Float, val fall: Float, var age: Float = 0f)
    private val specks = ArrayList<Speck>(); private val dice = kotlin.random.Random(5)
    private var jolt = 0f; private var slow = 0f
    private val pops = ArrayList<Pop>()
    var phase = Phase.READY; protected set
    protected var safeTop = 0; protected var safeBottom = 0; protected var safeLeft = 0; protected var safeRight = 0
    protected var clock = 0f; private var calm = 0f; private var last = 0L
    protected var best = prefs.getInt(key, 0); private set
    private var record = false

    init {
        setWillNotDraw(false); clipChildren = false
        addView(pip)
        for ((v, icon, name) in listOf(Triple(close, R.drawable.ic_close, R.string.close_game), Triple(hold, R.drawable.ic_pause, R.string.pause))) {
            v.setImageResource(icon); v.scaleType = ImageView.ScaleType.CENTER; v.background = tappable(0x22000000, ctx.dp(24f), round(0x33FFFFFF, ctx.dp(24f))); v.contentDescription = tr(name); addView(v, LayoutParams(ctx.dp(48), ctx.dp(48)))
        }
        close.setOnClickListener { quit() }; hold.setOnClickListener { pause() }; hold.visibility = INVISIBLE
    }

    /** Colore delle scritte sullo sfondo del gioco. */
    protected abstract val text: Int
    protected abstract val score: Int
    protected abstract val lives: Int
    /** La scritta grande in alto: di solito i punti. */
    protected open val headline get() = "$score"
    protected abstract fun begin()
    protected abstract fun update(dt: Float)
    protected abstract fun world(c: Canvas)
    /** Titolo e righe per l'inizio e per la fine. */
    protected abstract fun words(over: Boolean, record: Boolean): List<String>
    protected abstract fun touch(e: MotionEvent)
    protected abstract fun arrange(w: Int, h: Int)
    protected open fun hud(c: Canvas) {}

    protected fun play() { phase = Phase.PLAY; last = 0; shift(); invalidate() }
    private fun shift() { hold.visibility = if (phase == Phase.PLAY && pausable) VISIBLE else INVISIBLE; changed() }
    protected open val pausable = true
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (MunchBook(context).sound) chime = Chime(context) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); chime?.release(); chime = null }

    /** Uno spruzzo di [n] pezzetti da un punto; [push] è la velocità in larghezze di schermo al secondo. */
    protected fun burst(x: Float, y: Float, n: Int, color: Int, kind: Bit = Bit.DOT, push: Float = .5f, size: Float = .012f, fall: Float = .9f) {
        val w = width.toFloat()
        repeat(minOf(n, 260 - specks.size)) {
            val a = dice.nextFloat() * 6.283f; val v = w * push * (.35f + dice.nextFloat() * .65f)
            specks += Speck(kind, x, y, kotlin.math.cos(a) * v, kotlin.math.sin(a) * v - v * .35f, w * size * (.6f + dice.nextFloat() * .8f), color, .45f + dice.nextFloat() * .5f, dice.nextFloat() * 720 - 360, w * fall)
        }
    }
    /** Pioggia di coriandoli dall'alto. */
    protected fun party() {
        val w = width.toFloat(); val c = intArrayOf(0xFFFF7440.toInt(), 0xFFFFC233.toInt(), 0xFFFF4F86.toInt(), 0xFF5CC9A7.toInt(), 0xFF7CA8FF.toInt(), 0xFFB79BFF.toInt())
        repeat(90) { specks += Speck(Bit.PAPER, dice.nextFloat() * w, -dice.nextFloat() * w * .5f, (dice.nextFloat() - .5f) * w * .2f, w * (.35f + dice.nextFloat() * .3f), w * (.012f + dice.nextFloat() * .01f), c[it % c.size], 3f + dice.nextFloat(), dice.nextFloat() * 700 - 350, w * .12f) }
        invalidate()
    }
    /** Scossa dello schermo e, per i colpi forti, un attimo al rallentatore. */
    protected fun shake(k: Float, slowly: Float = 0f) { if (!still) { jolt = maxOf(jolt, k); slow = maxOf(slow, slowly) } }
    /** Il tocco che fa partire o riprendere non vale come mossa. */
    /** Finita la partita si esce, invece di ricominciare. */
    protected open val once = false
    protected open val skipTouch = false
    /** La fase è cambiata: chi ha tasti propri li mostra o li nasconde. */
    protected open fun changed() {}
    protected fun pop(s: String, x: Float, y: Float, color: Int = text) { pops += Pop(s, x, y, color) }
    // ---- Scelta di un potenziamento ----
    private var cards = emptyList<Card>(); private var asked = ""; private var chosen: (Int) -> Unit = {}; private var pressed = -1
    /** Ferma il gioco e propone delle carte; [then] riceve quella toccata e la partita riprende. */
    protected fun choose(title: String, list: List<Card>, then: (Int) -> Unit) { asked = title; cards = list; chosen = then; pressed = -1; calm = 0f; phase = Phase.CHOOSE; pip.rotation = 0f; pip.alpha = 1f; shift(); invalidate() }
    private fun cardTop(i: Int): Float { val h = context.dp(104f); val gap = context.dp(12f); return height * .5f - (cards.size * (h + gap)) / 2f + i * (h + gap) + context.dp(20f) }
    private fun cardAt(x: Float, y: Float) = if (x < context.dp(20f) || x > width - context.dp(20f)) -1 else cards.indices.firstOrNull { y >= cardTop(it) && y <= cardTop(it) + context.dp(104f) } ?: -1
    private fun pickCard(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> pressed = if (calm < .45f) -1 else cardAt(e.x, e.y)
            MotionEvent.ACTION_CANCEL -> pressed = -1
            MotionEvent.ACTION_UP -> { val i = pressed; pressed = -1; if (i >= 0 && cardAt(e.x, e.y) == i) { buzz(android.view.HapticFeedbackConstants.CONFIRM); chime?.yum(); play(); chosen(i) } }
        }
        invalidate()
    }
    /** La scritta più lunga del suo posto si stringe un po'. */
    private fun fit(s: String, size: Float, room: Float) { type.textSize = context.dp(size); val m = type.measureText(s); if (m > room) type.textSize *= room / m }
    private fun deck(c: Canvas) {
        val w = width.toFloat(); val f = art.fill; val dark = text ushr 16 and 255 > 150; type.color = text; val say = asked.split('\n'); say.forEachIndexed { i, s -> fit(s, if (say.size > 1) 19f else 24f, w - context.dp(40f)); c.drawText(s, w / 2, cardTop(0) - context.dp(24f + (say.size - 1 - i) * 26f), type) }
        for ((i, k) in cards.withIndex()) {
            val t = ((calm - i * .07f) / .28f).coerceIn(0f, 1f); val slide = (1 - t) * (1 - t) * context.dp(60f); val y = cardTop(i) + slide; val l = context.dp(20f); val h = context.dp(104f); val r = context.dp(26f); val a = (255 * t).toInt()
            c.save(); if (pressed == i) c.scale(.97f, .97f, w / 2, y + h / 2)
            f.color = (if (dark) 0x2E2747 else 0xFFFFFF) or (a shl 24); c.drawRoundRect(l, y, w - l, y + h, r, r, f)
            if (t > .3f) {
                f.color = if (dark) 0x33FFFFFF else 0x14000000; c.drawCircle(l + context.dp(52f), y + h / 2, context.dp(34f), f); c.save(); c.translate(l + context.dp(52f), y + h / 2); k.draw(c, context.dp(20f)); c.restore()
                type.textAlign = Paint.Align.LEFT; val x = l + context.dp(102f); type.color = text; fit(k.title, 18f, w - l - x - context.dp(14f)); c.drawText(k.title, x, y + context.dp(40f), type); type.alpha = 200; fit(k.how, 14f, w - l - x - context.dp(14f)); c.drawText(k.how, x, y + context.dp(63f), type); type.alpha = 255; type.textAlign = Paint.Align.CENTER
                if (k.max in 2..9) for (d in 0 until k.max) { f.color = if (d < k.level) ACCENT else (text and 0xFFFFFF) or 0x33000000; c.drawCircle(x + context.dp(4f + d * 13f), y + context.dp(82f), context.dp(4f), f) }
            }
            c.restore()
        }
    }

    // ---- Missioni e riepilogo ----
    protected open val quests: QuestLog? = null
    private var climbed = false; private var toast = ""; private var toastAge = 9f
    /** Righe di fine partita: nome e valore. */
    protected open fun rows(): List<Pair<String, String>> = emptyList()
    /** Cosa si è sbloccato salendo di grado. */
    protected open fun prize(rank: Int): String? = null
    protected fun reach(metric: Int, value: Int) { quests?.reach(metric, value)?.let { toast = it; toastAge = 0f; chime?.yum(); buzz(android.view.HapticFeedbackConstants.CONFIRM) } }
    /** Le missioni del grado, con la spunta su quelle fatte. */
    private fun board(c: Canvas, top: Float) {
        val q = quests ?: return; val w = width.toFloat(); val f = art.fill; val l = context.dp(28f); val dark = text ushr 16 and 255 > 150; val h = context.dp(142f)
        f.color = if (dark) 0xCC2E2747.toInt() else 0xD9FFFFFF.toInt(); c.drawRoundRect(l, top, w - l, top + h, context.dp(24f), context.dp(24f), f)
        type.textAlign = Paint.Align.LEFT; type.color = text; type.textSize = context.dp(16f); c.drawText(if (climbed) tr(R.string.q_up, q.rank) else tr(R.string.q_rank, q.rank), l + context.dp(20f), top + context.dp(32f), type)
        for ((i, m) in q.list.withIndex()) {
            val y = top + context.dp(62f + i * 28f); val on = q.done(i); val x = l + context.dp(28f); val r = context.dp(8f)
            if (on) { f.color = ACCENT; c.drawCircle(x, y - context.dp(5f), r, f); art.line.color = 0xFF1B1310.toInt(); art.line.strokeWidth = context.dp(2f); c.drawLine(x - r * .4f, y - context.dp(5f), x - r * .05f, y - context.dp(5f) + r * .38f, art.line); c.drawLine(x - r * .05f, y - context.dp(5f) + r * .38f, x + r * .45f, y - context.dp(5f) - r * .35f, art.line) }
            else { art.line.color = (text and 0xFFFFFF) or 0x66000000; art.line.strokeWidth = context.dp(1.5f); c.drawCircle(x, y - context.dp(5f), r, art.line) }
            type.textSize = context.dp(14.5f); type.alpha = if (on) 150 else 235; c.drawText(q.of.text(context, m), l + context.dp(48f), y, type)
        }
        type.alpha = 255; type.textAlign = Paint.Align.CENTER
    }
    private fun table(c: Canvas, top: Float, rows: List<Pair<String, String>>) {
        val l = context.dp(48f); type.textSize = context.dp(16f); type.color = text
        for ((i, r) in rows.withIndex()) { val y = top + i * context.dp(28f); type.alpha = 200; type.textAlign = Paint.Align.LEFT; c.drawText(r.first, l, y, type); type.alpha = 255; type.textAlign = Paint.Align.RIGHT; c.drawText(r.second, width - l, y, type) }
        type.textAlign = Paint.Align.CENTER
    }

    protected fun buzz(kind: Int) = performHapticFeedback(kind)
    protected fun end() {
        phase = Phase.OVER; calm = 0f; climbed = quests?.close() == true; record = score > best && score > 0; if (record) Wit.cheer(context); pip.rotation = 0f; pip.alpha = 1f
        if (record) { best = score; prefs.edit().putInt(key, best).apply() }
        pip.mood(if (record) PipView.Mood.HAPPY else PipView.Mood.WORRIED); if (record || climbed) { party(); chime?.win() } else chime?.nope(); shift()
    }

    override fun pause() { if (phase == Phase.PLAY) { phase = Phase.PAUSED; shift(); invalidate() } }

    override fun onApplyWindowInsets(i: WindowInsets): WindowInsets {
        val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); safeTop = s.top; safeBottom = s.bottom; safeLeft = s.left; safeRight = s.right
        requestLayout(); return WindowInsets.CONSUMED
    }
    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        close.setColorFilter(text)
        val e = r - l - safeRight
        close.layout(e - context.dp(58), safeTop + context.dp(10), e - context.dp(10), safeTop + context.dp(58))
        hold.setColorFilter(text); hold.layout(e - context.dp(112), safeTop + context.dp(10), e - context.dp(64), safeTop + context.dp(58))
        arrange(r - l, b - t)
    }
    protected fun seat(size: Int) { val e = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY); pip.measure(e, e); pip.layout(0, 0, size, size) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (phase == Phase.CHOOSE) { pickCard(e); return true }
        if (e.actionMasked == MotionEvent.ACTION_DOWN && phase != Phase.PLAY) {
            // Un attimo di attesa a fine partita, per non ripartire per sbaglio.
            if (phase == Phase.OVER && calm < .7f) return true
            if (phase == Phase.OVER && once) { quit(); return true }
            if (phase != Phase.PAUSED) { pops.clear(); climbed = false; toastAge = 9f; pip.mood(PipView.Mood.CALM); begin(); specks.clear() }
            play(); if (skipTouch) return true
        }
        touch(e); return true
    }

    /** Un passo di gioco; separato dal disegno per poterlo provare. */
    fun advance(dt: Float) {
        clock += dt; calm += dt; toastAge += dt
        pops.forEach { it.age += dt }; pops.removeAll { it.age > .9f }
        for (s in specks) { s.age += dt; s.x += s.vx * dt; s.y += s.vy * dt; s.vy += s.fall * dt; if (s.kind != Bit.PAPER) { s.vx *= 1 - dt * 1.8f; s.vy *= 1 - dt * 1.8f } }; specks.removeAll { it.age > it.life }
        jolt = maxOf(0f, jolt - dt * 3.2f)
        if (phase == Phase.PLAY) update(dt)
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); if (last != 0L) { val dt = min((now - last) / 1e9f, .05f); slow = maxOf(0f, slow - dt); advance(if (slow > 0) dt * .3f else dt) }; last = now
        world(c)
        if (phase == Phase.PLAY || phase == Phase.OVER || phase == Phase.CHOOSE) postInvalidateOnAnimation() else { last = 0; slow = 0f }
    }

    override fun draw(c: Canvas) {
        if (jolt <= 0f) return super.draw(c)
        val k = jolt * jolt * context.dp(12f); c.save(); c.scale(1.03f, 1.03f, width / 2f, height / 2f); c.translate(kotlin.math.sin(clock * 71f) * k, kotlin.math.cos(clock * 57f) * k); super.draw(c); c.restore()
    }

    private fun specks(c: Canvas) {
        for (s in specks) {
            val k = min(1f, (1 - s.age / s.life) * 2.2f); val ink = ((255 * k).toInt() shl 24) or (s.color and 0xFFFFFF)
            when (s.kind) {
                Bit.DOT -> { art.fill.color = ink; c.drawCircle(s.x, s.y, s.size * (.5f + k * .5f), art.fill) }
                Bit.HEART -> art.heart(c, s.x, s.y, s.size * 1.2f, ink)
                Bit.STAR -> { c.save(); c.translate(s.x, s.y); c.rotate(s.age * s.spin); art.star(c, s.size * k); c.restore() }
                Bit.PAPER -> { art.fill.color = ink; c.save(); c.translate(s.x, s.y); c.rotate(s.age * s.spin); c.scale(1f, kotlin.math.cos(s.age * 7f + s.size)); c.drawRect(-s.size, -s.size * .6f, s.size, s.size * .6f, art.fill); c.restore() }
            }
        }
    }

    /** Punteggio e scritte stanno sopra a Pip. */
    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        val w = width.toFloat()
        // Un velo leggero, così le scritte si leggono anche sopra ai personaggi.
        if (phase == Phase.OVER || phase == Phase.PAUSED || phase == Phase.CHOOSE) c.drawColor(((if (phase == Phase.OVER) 0xD0 else 0x99) shl 24) or if (text ushr 16 and 255 > 150) 0x120F2C else 0xFFFFFF)
        specks(c); hud(c)
        if (phase == Phase.PLAY || phase == Phase.PAUSED) for (q in pops) { type.color = q.color; type.alpha = (255 * min(1f, (1 - q.age / .9f) * 2)).toInt(); type.textSize = context.dp(19f); c.drawText(q.text, q.x, q.y - q.age * context.dp(46f), type) }
        if (lives >= 0) for (i in 0..2) art.heart(c, context.dp(30f + i * 26f), safeTop + context.dp(34f), context.dp(9f), if (i < lives) 0xFFFF4F78.toInt() else (text and 0xFFFFFF) or 0x33000000)
        if (phase != Phase.READY) { type.color = text; type.textSize = context.dp(40f); c.drawText(headline, w / 2, safeTop + context.dp(48f), type) }
        if (phase == Phase.PLAY && toastAge < 2.6f) {
            val k = min(1f, min(toastAge * 6f, (2.6f - toastAge) * 4f)); type.textSize = context.dp(14.5f); val half = type.measureText(toast) / 2 + context.dp(34f); val y = safeTop + context.dp(92f) + k * context.dp(34f)
            art.fill.color = ((235 * k).toInt() shl 24) or 0x2B1B14; c.drawRoundRect(w / 2 - half, y, w / 2 + half, y + context.dp(40f), context.dp(20f), context.dp(20f), art.fill)
            c.save(); c.translate(w / 2 - half + context.dp(22f), y + context.dp(20f)); art.star(c, context.dp(8f) * k); c.restore(); type.color = -1; type.alpha = (255 * k).toInt(); c.drawText(toast, w / 2 + context.dp(10f), y + context.dp(25f), type); type.alpha = 255
        }
        if (phase == Phase.PLAY) return
        if (phase == Phase.CHOOSE) return deck(c)
        val s = if (phase == Phase.PAUSED) listOf(tr(R.string.paused), tr(R.string.resume)) else words(phase == Phase.OVER, record)
        val y = titleY()
        type.color = text; type.textSize = context.dp(30f); c.drawText(s[0], w / 2, y, type)
        type.textSize = context.dp(16f); type.alpha = 215; for (i in 1 until s.size) c.drawText(s[i], w / 2, y + context.dp(8f + i * 27f), type)
        type.alpha = 255; var low = y + context.dp(8f + s.size * 27f)
        if (phase == Phase.OVER) { val rows = rows(); if (rows.isNotEmpty()) { table(c, low + context.dp(14f), rows); low += context.dp(14f + rows.size * 28f) }; if (climbed) prize(quests!!.rank)?.let { type.textSize = context.dp(16f); type.color = text; c.drawText(it, w / 2, low + context.dp(8f), type); low += context.dp(28f) } }
        board(c, low)
    }
    protected open fun titleY() = height * .36f
}

/** I giochi. */
enum class Game(val title: Int, val how: Int, val key: String, val tag: Int) {
    CATCH(R.string.g_catch, R.string.g_catch_how, "best", R.string.tag_catch),
    PUFF(R.string.g_puff, R.string.g_puff_how, "bestPuff", R.string.tag_puff),
    LAND(R.string.g_land, R.string.g_land_how, "bestLand", R.string.tag_land),
    MUNCH(R.string.g_munch, R.string.g_munch_how, "bestMunch", R.string.tag_munch),
    SLING(R.string.g_sling, R.string.g_sling_how, "bestFling", R.string.tag_sling),
    WEIGHTS(R.string.g_weights, R.string.g_weights_how, "bestWeights", R.string.tag_weights),
    DREAM(R.string.g_dream, R.string.g_dream_how, "bestDream", R.string.tag_dream);

    fun view(c: Context, quit: () -> Unit): Playable = when (this) { CATCH -> CatchView(c, quit); PUFF -> PuffView(c, quit); LAND -> LandView(c, quit = quit); MUNCH -> MunchView(c, quit = quit); SLING -> SlingView(c, 0, quit); WEIGHTS -> WeightsView(c, 0, quit); DREAM -> DreamView(c, quit) }

    companion object {
        private val words = mapOf("fragole" to CATCH, "acchiappa le fragole" to CATCH, "gioca fragole" to CATCH, "sparatutto" to PUFF, "coccole" to PUFF, "pioggia di coccole" to PUFF, "batuffoli" to PUFF,
            "paese morbido" to LAND, "piattaforme" to LAND, "gioco piattaforme" to LAND, "avventura" to LAND,
            "fame di numeri" to MUNCH, "matematica" to MUNCH, "gioco matematico" to MUNCH, "somme" to MUNCH, "sfida del giorno" to MUNCH, "sfida" to MUNCH,
            "strawberries" to CATCH, "strawberry catch" to CATCH, "cuddles" to PUFF, "cuddle rain" to PUFF, "shooter" to PUFF, "adventure" to LAND, "softland" to LAND, "platformer" to LAND,
            "maths" to MUNCH, "math" to MUNCH, "math game" to MUNCH, "maths game" to MUNCH, "number munch" to MUNCH, "daily challenge" to MUNCH,
            "lancia pip" to SLING, "fionda" to SLING, "castelli" to SLING, "angry birds" to SLING, "fling pip" to SLING, "slingshot" to SLING, "castles" to SLING,
            "weights" to WEIGHTS, "pesi" to WEIGHTS, "bilancia" to WEIGHTS, "equilibrio" to WEIGHTS, "balance" to WEIGHTS,
            "sotto il letto" to DREAM, "sogno" to DREAM, "under the bed" to DREAM, "dream" to DREAM, "doom" to DREAM, "rpg" to DREAM, "debajo de la cama" to DREAM, "sueño" to DREAM, "sueno" to DREAM,
            "fresas" to CATCH, "atrapa las fresas" to CATCH, "mimos" to PUFF, "lluvia de mimos" to PUFF, "pompones" to PUFF, "aventura" to LAND, "pais blandito" to LAND, "plataformas" to LAND, "juego de plataformas" to LAND,
            "matematicas" to MUNCH, "hambre de numeros" to MUNCH, "sumas" to MUNCH, "reto" to MUNCH, "reto del dia" to MUNCH, "lanza a pip" to SLING, "tirachinas" to SLING, "resortera" to SLING, "castillos" to SLING, "pesas" to WEIGHTS, "balanza" to WEIGHTS)
        private val any = setOf("gioca", "gioco", "giochi", "giochiamo", "giochiamo?", "play", "game", "games", "let's play", "jugar", "juega", "juego", "juegos", "juguemos", "jugamos", "jugamos?", "quiero jugar", "vamos a jugar")
        /** Il gioco chiesto a parole; [known] dice se è una richiesta di gioco, anche senza sceglierne uno. */
        fun asked(q: String): Game? = AppSearch.normalize(q).removePrefix("gioca a ").removePrefix("gioca al ").removePrefix("play ").removePrefix("jugar a ").removePrefix("juega a ").let { words[it] }
        fun known(q: String) = asked(q) != null || AppSearch.normalize(q) in any
    }
}

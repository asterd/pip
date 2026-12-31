package app.pip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/** Mini Pip: un tocco apre, uno swipe verso l'interno apre con la tastiera, uno verso l'alto detta, una pressione lunga permette di portarlo ovunque. */
class HandleView(ctx: Context, private val open: () -> Unit, private val drag: (Float, Float, Boolean) -> Unit) : View(ctx) {
    var search = open; var talk = open
    /** Il dito è appena sceso: c'è un decimo di secondo per preparare il pannello. */
    var ready = {}
    /** -1 bordo sinistro, 1 bordo destro, 0 libero. */
    var side = 1
        set(v) { if (field != v) { field = v; dress(); invalidate() } }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private var face: Bitmap? = null
    private var worn: Any? = null
    private var x0 = 0f; private var y0 = 0f
    private var moving = false; private var fired = false; private var carried = false
    private val grab = Runnable { moving = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); invalidate() }

    init { contentDescription = tr(R.string.handle); setOnClickListener { open() } }

    override fun onLayout(ch: Boolean, l: Int, t: Int, r: Int, b: Int) {
        // Evita che lo swipe venga preso dal gesto "indietro" del sistema.
        systemGestureExclusionRects = if (side == 0) emptyList() else listOf(Rect(0, 0, width, height))
    }

    /** Ridisegna il mini Pip se è cambiato qualcosa: aspetto, lato o ora di dormire. */
    fun dress() {
        val skin = Skin.current(context); val asleep = Vibe.asleep(java.time.LocalTime.now().hour)
        val outfit = Outfit.current(context)
        val key = listOf(skin, asleep, side == 0, outfit)
        if (key == worn) return
        worn = key
        face = portrait(if (asleep) PipView.Mood.SLEEPY else PipView.Mood.CALM)
        invalidate()
    }

    private fun portrait(m: PipView.Mood): Bitmap {
        val size = context.dp(if (side == 0) 56 else 47)
        val v = PipView(context, false, still = true).apply { if (side != 0) peek = .3f; mood(m); settle() }
        val exact = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY)
        v.measure(exact, exact); v.layout(0, 0, size, size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }

    private var smile: Bitmap? = null; private var phase = 0f; private var gesture = 0
    private var motion: android.animation.ValueAnimator? = null

    /** Mini-movimento di un paio di secondi: saltello, cenno, dondolio, sbirciata, doppio balzo o stiracchiata. Poi torna immobile. */
    fun stir() {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled() || moving || motion != null) return
        gesture = (gesture + 1 + kotlin.random.Random.nextInt(GESTURES - 1)) % GESTURES; smile = portrait(PipView.Mood.HAPPY)
        motion = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (gesture > 2) 2000 else 1500; interpolator = null
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { motion = null; smile = null; phase = 0f; invalidate() }
            })
            start()
        }
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); motion?.cancel(); dent.snap(0f) }

    override fun onDraw(c: Canvas) {
        // È un'immagine ferma: non consuma batteria.
        if (face == null) dress()
        val b = smile?.takeIf { phase in 0.15f..0.8f } ?: face ?: return
        if (side < 0) c.scale(-1f, 1f, width / 2f, 0f)
        val cx = if (side == 0) width / 2f else width - context.dp(1f); val cy = height / 2f
        c.drawCircle(cx, cy + context.dp(1f), b.width * .36f, shade)
        if (motion != null) {
            val fade = kotlin.math.sin(phase * Math.PI).toFloat(); val wave = kotlin.math.sin(phase * Math.PI * 4).toFloat()
            when (gesture) {
                0 -> c.translate(0f, -abs(wave) * fade * context.dp(if (side == 0) 4f else 9f))
                1 -> c.rotate(-14f * fade, cx, cy + b.height * .3f)
                2 -> c.rotate(wave * fade * 9f, cx, cy + b.height * .3f)
                // Si sporge, si guarda intorno e torna al suo posto.
                3 -> { val out = (fade * 1.6f).coerceAtMost(1f); c.translate(-out * context.dp(if (side == 0) 3f else 9f), 0f); c.rotate(wave * 7f * out, cx, cy + b.height * .3f) }
                4 -> { val hop = abs(kotlin.math.sin(phase * Math.PI * 2)).toFloat(); c.translate(0f, -hop * context.dp(if (side == 0) 4f else 13f)); c.scale(1.08f - .13f * hop, .92f + .13f * hop, cx, cy + b.height * .36f) }
                else -> { val up = kotlin.math.sin(phase * Math.PI * 2).toFloat() * fade; c.scale(1f - .12f * up, 1f + .12f * up, cx, cy + b.height * .36f) }
            }
        }
        if (press > 0f) (1f - .14f * press).let { c.scale(it, it, cx, cy) }
        c.drawBitmap(b, cx - b.width / 2f, cy - b.height / 2f, picture)
    }

    /** Si schiaccia appena lo tocchi: si capisce subito che ha sentito il dito. */
    private var press = 0f
    private val dent = Glide(.18f, .7f, .01f) { press = it; invalidate() }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        // Il pollice sul bordo scivola sempre un po': finché non trascina davvero, resta un tocco.
        val far = maxOf(abs(e.rawX - x0), abs(e.rawY - y0)); val slack = context.dp(24f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; moving = false; fired = false; carried = false; dent.to(1f); postDelayed(grab, HOLD); ready() }
            MotionEvent.ACTION_MOVE -> {
                val dx = (x0 - e.rawX) * if (side < 0) -1 else 1; val dy = e.rawY - y0
                // Con il telefono sotto sforzo la pressione lunga può scattare prima che arrivi lo swipe: conta quanto è durato davvero il gesto.
                if (moving && !carried && far > context.dp(12f) && e.eventTime - e.downTime < HOLD) moving = false
                if (moving) { if (carried || far > context.dp(8f)) { carried = true; drag(e.rawX, e.rawY, false) } }
                else {
                    if (far > context.dp(12f)) removeCallbacks(grab)
                    if (side != 0 && !fired && dx > context.dp(18f) && dx > abs(dy)) go(search)
                    else if (!fired && -dy > context.dp(44f) && -dy > abs(dx) * 1.5f && e.eventTime - e.downTime < HOLD) go(talk)
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(grab); dent.to(0f)
                if (carried) drag(e.rawX, e.rawY, true)
                else if (!fired && far < slack) { fired = true; performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); performClick() }
                moving = false
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(grab); dent.to(0f)
                if (carried) drag(e.rawX, e.rawY, true)
                moving = false
            }
        }
        return true
    }
    private fun go(act: () -> Unit) { fired = true; removeCallbacks(grab); performHapticFeedback(HapticFeedbackConstants.GESTURE_START); act() }

    private companion object { const val HOLD = 400L; const val GESTURES = 6 }
}

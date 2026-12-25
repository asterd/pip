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

/** Mini Pip: un tocco (o uno swipe verso l'interno) apre, una pressione lunga permette di portarlo ovunque. */
class HandleView(ctx: Context, private val open: () -> Unit, private val drag: (Float, Float, Boolean) -> Unit) : View(ctx) {
    /** -1 bordo sinistro, 1 bordo destro, 0 libero. */
    var side = 1
        set(v) { if (field != v) { field = v; dress(); invalidate() } }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private var face: Bitmap? = null
    private var worn: Any? = null
    private var x0 = 0f; private var y0 = 0f
    private var moving = false; private var fired = false
    private val grab = Runnable { moving = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); drag(x0, y0, false); invalidate() }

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

    /** Mini-movimento di un secondo e mezzo: un saltello, un cenno o un dondolio con sorriso. Poi torna immobile. */
    fun stir() {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled() || moving || motion != null) return
        gesture = kotlin.random.Random.nextInt(3); smile = portrait(PipView.Mood.HAPPY)
        motion = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1500; interpolator = null
            addUpdateListener { phase = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) { motion = null; smile = null; phase = 0f; invalidate() }
            })
            start()
        }
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); motion?.cancel() }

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
                else -> c.rotate(wave * fade * 9f, cx, cy + b.height * .3f)
            }
        }
        c.drawBitmap(b, cx - b.width / 2f, cy - b.height / 2f, picture)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; moving = false; fired = false; postDelayed(grab, 320) }
            MotionEvent.ACTION_MOVE -> {
                val dx = (x0 - e.rawX) * if (side < 0) -1 else 1; val dy = e.rawY - y0
                if (moving) drag(e.rawX, e.rawY, false)
                else {
                    if (abs(dx) > context.dp(8f) || abs(dy) > context.dp(8f)) removeCallbacks(grab)
                    if (side != 0 && !fired && dx > context.dp(22f) && dx > abs(dy)) {
                        fired = true; performHapticFeedback(HapticFeedbackConstants.GESTURE_START); open()
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(grab)
                if (moving) drag(e.rawX, e.rawY, true)
                else if (!fired && abs(e.rawX - x0) < context.dp(8f) && abs(e.rawY - y0) < context.dp(8f)) performClick()
                moving = false
            }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(grab); if (moving) drag(e.rawX, e.rawY, true); moving = false }
        }
        return true
    }
}

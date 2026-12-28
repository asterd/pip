package app.pip

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.view.Choreographer
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.ImageView
import kotlin.math.PI
import kotlin.math.abs

/*
 * Le regole del movimento in Pip:
 *  - risponde il dito, subito: ciò che si tocca si abbassa al contatto, non al rilascio;
 *  - tutto si può interrompere: le molle ripartono da dove sono, con la velocità che hanno;
 *  - quello che si fa spesso si muove poco, e mentre si scrive i risultati non si animano;
 *  - chi ha tolto le animazioni nelle impostazioni di Android vede subito il risultato.
 */
object Motion {
    /** Parte veloce e si posa piano. */
    val out = PathInterpolator(.23f, 1f, .32f, 1f)
    val on get() = ValueAnimator.areAnimatorsEnabled()
    /** Resistenza oltre il limite: più si tira, meno segue. */
    fun rubber(over: Float, size: Float) = over * size * .35f / (size + .35f * abs(over))
    /** Dove si fermerebbe un gesto lasciato a questa velocità, in pixel al secondo. */
    fun glide(v: Float) = v * .099f
}

/** Una molla. [response] in secondi, [damping] 1 = senza rimbalzo. Cambiare destinazione non azzera la velocità. */
class Glide(private val response: Float, private val damping: Float, private val rest: Float = .001f, private val step: (Float) -> Unit) : Choreographer.FrameCallback {
    var value = 0f; private set
    var velocity = 0f; private set
    var target = 0f; private set
    var running = false; private set
    private var last = 0L; private var end: (() -> Unit)? = null

    fun snap(v: Float) { stop(); value = v; target = v; velocity = 0f; step(v) }
    /** Il dito la tiene: si ferma dov'è. */
    fun stop() { if (running) Choreographer.getInstance().removeFrameCallback(this); running = false; end = null }
    fun to(t: Float, v: Float = velocity, end: (() -> Unit)? = null) {
        if (!Motion.on) { snap(t); end?.invoke(); return }
        target = t; velocity = v; this.end = end; if (!running) { running = true; last = 0L; Choreographer.getInstance().postFrameCallback(this) }
    }
    override fun doFrame(now: Long) {
        if (!running) return; var dt = if (last == 0L) .008f else ((now - last) / 1e9f).coerceIn(0f, .05f); last = now
        val w = (2 * PI / response).toFloat()
        while (dt > 0) { val h = minOf(dt, .004f); velocity += (-w * w * (value - target) - 2 * damping * w * velocity) * h; value += velocity * h; dt -= h }
        if (abs(value - target) < rest && abs(velocity) < rest * 20) { value = target; velocity = 0f; running = false; step(value); val e = end; end = null; e?.invoke() } else { step(value); if (running) Choreographer.getInstance().postFrameCallback(this) }
    }
}

/** L'onda di Android più un piccolo affondo sotto al dito. Quello che è grande si muove meno, così i bordi si spostano della stessa misura. */
class Press(ripple: Int, content: Drawable?, mask: Drawable) : RippleDrawable(ColorStateList.valueOf(ripple), content, mask) {
    private var down = false
    private val spring = Glide(.24f, .72f, .0005f) { s -> (callback as? View)?.let { it.scaleX = s; it.scaleY = s } }.apply { snap(1f) }
    override fun onStateChange(state: IntArray): Boolean {
        val now = android.R.attr.state_pressed in state && android.R.attr.state_enabled in state; val v = callback as? View
        if (now != down && v != null && v.isClickable) { down = now; if (Motion.on && v.isAttachedToWindow) spring.to(if (now) 1f - (v.context.dp(5f) / maxOf(v.width, v.height, 1)).coerceAtMost(.07f) else 1f) else spring.snap(1f) }
        return super.onStateChange(state)
    }
}

/** Fondo della scheda: [cut] è quanto del bordo superiore manca ancora mentre l'altezza cambia. */
open class Slab(color: Int, protected val radius: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    var cut = 0f
        set(v) { if (v != field) { field = v; invalidateSelf() } }
    override fun draw(c: Canvas) = c.drawRoundRect(bounds.left.toFloat(), bounds.top + cut, bounds.right.toFloat(), bounds.bottom.toFloat(), radius, radius, paint)
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Lista che scorre. Il contenuto si misura una volta sola, non a ogni passo mentre il pannello cambia altezza. */
class Roll(ctx: android.content.Context, private val solid: Int) : android.widget.ScrollView(ctx) {
    override fun measureChildWithMargins(child: View, pw: Int, wu: Int, ph: Int, hu: Int) {
        val lp = child.layoutParams as MarginLayoutParams
        child.measure(getChildMeasureSpec(pw, paddingLeft + paddingRight + lp.leftMargin + lp.rightMargin + wu, lp.width), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
    }
    /** Su fondo pieno i bordi sfumano senza un livello in più. */
    override fun getSolidColor() = solid
    val range get() = ((getChildAt(0)?.height ?: 0) - (height - paddingTop - paddingBottom)).coerceAtLeast(0)
}

/** Cambia icona: la nuova cresce dal centro. La prima volta è già al suo posto. */
fun ImageView.swap(icon: Int) {
    if (tag == icon) return; val first = tag == null; tag = icon; setImageResource(icon)
    if (first || !Motion.on || !isAttachedToWindow) return
    animate().cancel(); alpha = 0f; scaleX = .6f; scaleY = .6f; animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(Motion.out).start()
}

/** Contenuto nuovo dopo una scelta: avanti arriva da destra, indietro da sinistra. */
fun View.turn(way: Int) {
    if (!Motion.on || !isAttachedToWindow) return
    animate().cancel(); alpha = 0f; translationX = way * context.dp(20f); animate().alpha(1f).translationX(0f).setDuration(220).setInterpolator(Motion.out).start()
}

/** Una schermata che si apre: i primi elementi salgono uno dopo l'altro. Si può toccare subito. */
fun ViewGroup.arrive() {
    if (!Motion.on) return
    viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            viewTreeObserver.removeOnPreDrawListener(this)
            for (i in 0 until minOf(childCount, 9)) getChildAt(i).apply { alpha = 0f; translationY = context.dp(14f); animate().alpha(1f).translationY(0f).setStartDelay(i * 35L).setDuration(300).setInterpolator(Motion.out).withEndAction { animate().startDelay = 0 }.start() }
            return true
        }
    })
}

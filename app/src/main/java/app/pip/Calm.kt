package app.pip

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Il ritmo del respiro: quattro secondi dentro, due fermo, sei fuori. */
object Breath {
    const val IN = 4f; const val HOLD = 2f; const val OUT = 6f; const val ROUND = IN + HOLD + OUT
    private fun ease(x: Float) = (1 - cos(x * PI.toFloat())) / 2
    /** Quanto è pieno il petto, da 0 a 1. */
    fun full(t: Float): Float { val s = t % ROUND; return if (s < IN) ease(s / IN) else if (s < IN + HOLD) 1f else ease(1 - (s - IN - HOLD) / OUT) }
    fun phase(t: Float) = (t % ROUND).let { if (it < IN) 0 else if (it < IN + HOLD) 1 else 2 }
}

/** Un paio di minuti per respirare insieme: Pip si gonfia e si sgonfia, e una vibrazione leggera segna il ritmo anche a occhi chiusi. */
class CalmActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); setContentView(CalmView(this) { finish() }); window.insetsController?.hide(WindowInsets.Type.statusBars())
        window.insetsController?.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

@SuppressLint("ViewConstructor")
class CalmView(ctx: Context, private val leave: () -> Unit) : FrameLayout(ctx) {
    private val pip = PipView(ctx, false); private val word = ctx.label("", 30f, Color.WHITE, true); private val under = ctx.label("", 16f, 0xFFD9D3F0.toInt())
    private val row = LinearLayout(ctx); private val f = Paint(Paint.ANTI_ALIAS_FLAG); private val sky = Paint()
    internal var t = -2.5f; private var last = 0L; private var minutes = 2; private var phase = -1; private var over = false
    init {
        setWillNotDraw(false); val wrap = LayoutParams.WRAP_CONTENT
        addView(pip, LayoutParams(ctx.dp(190), ctx.dp(190), Gravity.CENTER)); word.gravity = Gravity.CENTER; under.gravity = Gravity.CENTER; word.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
        addView(LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; addView(word); addView(under, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = ctx.dp(10) }) }, LayoutParams(LayoutParams.MATCH_PARENT, wrap, Gravity.TOP).apply { topMargin = ctx.dp(116) })
        addView(row, LayoutParams(wrap, wrap, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = ctx.dp(52) })
        addView(ctx.label("×", 30f, Color.WHITE).apply { gravity = Gravity.CENTER; contentDescription = tr(R.string.close); background = tappable(0x33FFFFFF, ctx.dp(24f), round(0x26FFFFFF, ctx.dp(24f))); setOnClickListener { leave() } }, LayoutParams(ctx.dp(48), ctx.dp(48), Gravity.TOP or Gravity.END).apply { topMargin = ctx.dp(44); marginEnd = ctx.dp(20) })
        pip.setOnClickListener { pip.cuddle() }; keys()
    }
    private fun keys() {
        row.removeAllViews(); fun key(s: String, on: Boolean, act: () -> Unit) = row.addView(context.label(s, 16f, if (on) 0xFF1B1310.toInt() else Color.WHITE, true).apply { gravity = Gravity.CENTER; minimumHeight = context.dp(48); pad(20, 0); isSelected = on; background = tappable(0x33FFFFFF, context.dp(24f), round(if (on) ACCENT else 0x26FFFFFF, context.dp(24f))); setOnClickListener { act() } }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { if (row.childCount > 0) marginStart = context.dp(10) })
        if (over) { key(tr(R.string.calm_again), false) { over = false; t = -2.5f; phase = -1; last = 0L; keys(); invalidate() }; key(tr(R.string.done), true) { leave() } }
        else for (n in intArrayOf(1, 2, 5)) key(tr(R.string.calm_min, n), n == minutes) { minutes = n; if (t > n * 60) t = 0f; keys() }
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { sky.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF1B1D45.toInt(), 0xFF3B3474.toInt(), 0xFF8A5A8C.toInt()), null, Shader.TileMode.CLAMP) }
    internal fun step(dt: Float) {
        if (over) return; t += dt; val ph = if (t < 0) -1 else Breath.phase(t)
        // Si finisce sempre a respiro completo.
        if (t >= minutes * 60 && t % Breath.ROUND < .5f) { over = true; Bond.gain(context, Bond.Gain.DONE); word.text = tr(R.string.calm_end); under.text = tr(R.string.calm_end_how); pip.react(PipView.Mood.HAPPY, 4f); keys(); performHapticFeedback(HapticFeedbackConstants.CONFIRM); return }
        if (ph != phase || word.text.isEmpty()) { phase = ph; word.text = tr(when (ph) { 0 -> R.string.calm_in; 1 -> R.string.calm_hold; 2 -> R.string.calm_out; else -> R.string.calm_ready }); if (ph >= 0) performHapticFeedback(if (ph == 0) HapticFeedbackConstants.GESTURE_START else HapticFeedbackConstants.CLOCK_TICK)
            if (Motion.on) { word.alpha = .3f; word.animate().alpha(1f).setDuration(400).start() } }
        val s = if (t < 0) tr(R.string.calm_how) else Brain.left(((minutes * 60 - t).coerceAtLeast(0f) * 1000).toLong()); if (under.text.toString() != s) under.text = s
    }
    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); if (last != 0L) step(((now - last) / 1e9f).coerceAtMost(.1f)); last = now
        val w = width.toFloat(); val h = height.toFloat(); c.drawRect(0f, 0f, w, h, sky); val full = if (t < 0 || over) .25f else Breath.full(t); val r = w * (.24f + full * .2f)
        // Petali che si aprono con il respiro.
        for (i in 0 until 8) { val a = i * PI.toFloat() / 4 + t * .06f; f.color = Color.HSVToColor(40, floatArrayOf((250 + i * 13) % 360f, .38f, 1f)); c.drawCircle(w / 2 + cos(a) * r * .52f, h / 2 + sin(a) * r * .52f, r * .62f, f) }
        f.color = 0x24FFFFFF; c.drawCircle(w / 2, h / 2, r * .78f, f)
        for (i in 0 until 26) { val x = (i * .618f % 1f) * w; val y = ((i * .377f - t * .006f * (1 + i % 3)) % 1f + 1f) % 1f * h; f.color = 0x59FFFFFF; c.drawCircle(x, y, context.dp(1f + i % 3 * .5f), f) }
        val s = .82f + full * .36f; pip.scaleX = s; pip.scaleY = s; if (!over && isShown) postInvalidateOnAnimation()
    }
}

/** Tu e Pip: livello, giorni passati insieme e accessori che arrivano. */
class BondActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val p = Palette.app(this); val match = ViewGroup.LayoutParams.MATCH_PARENT; val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        fun space(top: Int) = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(top) }
        val hearts = Bond.hearts(this); val level = Bond.level(hearts)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; pad(20, 16)
            addView(PipView(context, false).apply { react(PipView.Mood.HAPPY, 3f); setOnClickListener { cuddle(); Bond.gain(context, Bond.Gain.CUDDLE) } }, LinearLayout.LayoutParams(dp(180), dp(180)).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(label(tr(R.string.bond_level, level), 30f, p.text, true).apply { gravity = Gravity.CENTER; isAccessibilityHeading = true }, space(4))
            addView(label(tr(R.string.bond_days, Bond.days(context).coerceAtLeast(1)), 16f, p.muted).apply { gravity = Gravity.CENTER }, space(8))
            val from = Bond.need(level); val to = if (level < Bond.TOP) Bond.need(level + 1) else hearts.coerceAtLeast(1)
            addView(Bar(context, p.field, if (level < Bond.TOP) (hearts - from) / (to - from).toFloat() else 1f), LinearLayout.LayoutParams(match, dp(14)).apply { topMargin = dp(22) })
            addView(label(if (level < Bond.TOP) tr(R.string.bond_next, to - hearts, level + 1) else tr(R.string.bond_top), 14f, p.muted).apply { gravity = Gravity.CENTER }, space(10))
            addView(label(tr(R.string.bond_gifts), 16f, p.text, true).apply { isAccessibilityHeading = true }, space(28))
            Outfit.entries.filter { it.level > 1 }.chunked(3).forEachIndexed { r, l -> addView(LinearLayout(context).apply { for ((i, o) in l.withIndex()) addView(LinearLayout(context).apply {
                val open = level >= o.level; orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(8), 0, dp(12)); background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)).apply { if (Outfit.choice(context) == o.name) setStroke(dp(2), ACCENT) })
                addView(PipView(context, false, outfit = o, still = true).apply { alpha = if (open) 1f else .35f }, LinearLayout.LayoutParams(dp(78), dp(78))); addView(label(if (open) tr(o.title) else tr(R.string.bond_level, o.level), 13f, if (open) p.text else p.muted, open).apply { gravity = Gravity.CENTER; maxLines = 1 })
                if (open) setOnClickListener { Outfit.choose(context, if (Outfit.choice(context) == o.name) Outfit.AUTO else o.name); if (PipService.running) startService(Intent(context, PipService::class.java)); Widget.refresh(context); recreate() } else isClickable = false
            }, LinearLayout.LayoutParams(0, wrap, 1f).apply { if (i > 0) marginStart = dp(8) }) }, space(if (r == 0) 10 else 8)) }
            addView(label(tr(R.string.bond_how), 16f, p.text, true).apply { isAccessibilityHeading = true }, space(28)); addView(label(tr(R.string.bond_how_text), 15f, p.muted).apply { setLineSpacing(dp(5f), 1f) }, space(10))
        }
        setContentView(backed(ScrollView(this).apply { setBackgroundColor(p.card); clipToPadding = false; addView(column); setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED } }))
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; window.insetsController?.setSystemBarsAppearance(if (p.dark) 0 else light, light)
    }
    @SuppressLint("ViewConstructor")
    private class Bar(c: Context, private val rail: Int, private val part: Float) : View(c) {
        private val f = Paint(Paint.ANTI_ALIAS_FLAG); private val spring = Glide(.7f, .8f, .002f) { shown = it; invalidate() }; private var shown = 0f
        override fun onAttachedToWindow() { super.onAttachedToWindow(); spring.to(part) }
        override fun onDraw(c: Canvas) { val h = height.toFloat(); f.color = rail; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, f); f.color = 0xFFFF5C7A.toInt(); if (shown > 0) c.drawRoundRect(0f, 0f, maxOf(h, width * shown.coerceAtMost(1f)), h, h / 2, h / 2, f) }
    }
}

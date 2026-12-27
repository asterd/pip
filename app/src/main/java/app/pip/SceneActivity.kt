package app.pip

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.abs

/** Galleria degli sfondi: a tutto schermo e in movimento, si scorre come un album. */
class SceneActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var stage: FrameLayout
    private lateinit var pip: PipView
    private lateinit var title: TextView; private lateinit var how: TextView
    private lateinit var strip: LinearLayout; private lateinit var reel: android.widget.HorizontalScrollView; private lateinit var buttons: LinearLayout; private lateinit var card: View
    private lateinit var now: SceneView; private var side: SceneView? = null
    private var at = 0; private var slide: ValueAnimator? = null
    private val all = Scene.entries

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); p = Palette(this, Palette.Look.GLASS); window.setDecorFitsSystemWindows(false)
        at = (b?.getInt("at") ?: (Scene.of(this, intent.getStringExtra("place") ?: Scene.APP) ?: Scene.of(this, Scene.APP) ?: Scene.of(this, Scene.PANEL))?.ordinal ?: 0).coerceIn(all.indices)
        now = SceneView(this, all[at]); stage = Stage(); stage.addView(now)
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        pip = PipView(this).apply { setOnClickListener { cuddle() } }; pip.translationZ = 1f
        foot.addView(pip, LinearLayout.LayoutParams(dp(128), dp(120)).apply { marginStart = dp(22) })
        title = label("", 24f, p.text, true).apply { isAccessibilityHeading = true; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; how = label("", 15f, p.muted)
        strip = LinearLayout(this); all.forEachIndexed { i, x -> strip.addView(android.widget.ImageView(this).apply {
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(12f)) }
            contentDescription = tr(x.title); setOnClickListener { if (slide == null && i != at) { val way = if (i > at) 1 else -1; bring(way, i); go(way) } }
        }, LinearLayout.LayoutParams(dp(46), dp(64)).apply { if (i > 0) marginStart = dp(8) }) }
        reel = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false; setPadding(dp(20), 0, dp(20), 0); addView(strip); contentDescription = tr(R.string.bg_all) }
        buttons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = round(p.card, dp(28f)); isClickable = true; setPadding(0, dp(20), 0, dp(16))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), 0, dp(12), 0)
                addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(how, wide(5)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                arrow(this, R.string.scene_prev, -1); arrow(this, R.string.scene_next, 1)
            })
            addView(reel, wide(14)); addView(buttons, wide(12))
        }
        foot.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = -dp(17.3f).toInt() })
        stage.addView(foot, FrameLayout.LayoutParams(minOf(resources.displayMetrics.widthPixels - dp(20), dp(480)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        stage.setOnApplyWindowInsetsListener { _, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); (foot.layoutParams as FrameLayout.LayoutParams).bottomMargin = s.bottom + dp(10); foot.requestLayout(); WindowInsets.CONSUMED }
        setContentView(stage); window.insetsController?.setSystemBarsAppearance(0, -1); fill()
    }
    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("at", at) }
    override fun onStart() { super.onStart(); now.running = true }
    override fun onStop() { super.onStop(); now.running = false }
    override fun onResume() { super.onResume(); fill() }

    private fun wide(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    private fun arrow(box: LinearLayout, name: Int, way: Int) = box.addView(android.widget.ImageView(this).apply {
        setImageResource(R.drawable.ic_back); if (way > 0) rotation = 180f; imageTintList = android.content.res.ColorStateList.valueOf(p.text); scaleType = android.widget.ImageView.ScaleType.CENTER
        background = tappable(p.ripple, dp(24f)); contentDescription = tr(name); setOnClickListener { if (slide == null) { bring(way); go(way) } }
    }, LinearLayout.LayoutParams(dp(48), dp(48)))

    private fun button(text: String, main: Boolean, act: () -> Unit) = label(text, 16f, if (main) 0xFF1B1310.toInt() else p.text, true).apply {
        gravity = Gravity.CENTER; minimumHeight = dp(54); pad(8, 6); background = tappable(0x33000000, dp(20f), round(if (main) ACCENT else p.field, dp(20f))); setOnClickListener { act() }
    }
    private fun fill() {
        val s = all[at]; title.text = tr(s.title); how.text = tr(s.how); val has = s != Scene.PHOTO || Scene.hasPhoto(this)
        for (i in all.indices) (strip.getChildAt(i) as android.widget.ImageView).apply { isSelected = i == at; foreground = if (i == at) android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(12f); setStroke(dp(3), ACCENT) } else null; if (drawable == null || all[i] == Scene.PHOTO && fresh) thumb(this, i) }
        fresh = false; reel.post { val v = strip.getChildAt(at); reel.smoothScrollTo(v.left + v.width / 2 - reel.width / 2 + dp(20), 0) }
        buttons.removeAllViews(); buttons.setPadding(dp(12), 0, dp(12), 0)
        // Ogni posto ha la sua riga: si vede cosa c'è adesso, e si toglie da lì senza doverlo cercare.
        if (has) for ((n, place) in listOf(Scene.APP, Scene.PANEL).withIndex()) { val used = Scene.used(this, place, s)
            buttons.addView(placeRow(p, place, tr(if (used) R.string.bg_used else R.string.bg_use), !used, { Scene.choose(this, place, null); fill() }) { Scene.choose(this, place, s); pip.react(PipView.Mood.HAPPY, 2f); fill() }, wide(if (n == 0) 0 else 8)) }
        if (has && Scene.of(this, Scene.PANEL) != null) buttons.addView(behindRow(p, ::fill), wide(8))
        if (s == Scene.PHOTO) buttons.addView(button(tr(if (has) R.string.scene_change else R.string.scene_pick), !has) { pick() }, wide(if (has) 8 else 0))
    }
    private var fresh = false
    /** Miniature già pronte: disegnare tutte le scene insieme rallenterebbe l'apertura. */
    private fun thumb(v: android.widget.ImageView, i: Int) {
        v.setImageDrawable(null); v.background = round(p.field, 0f); v.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; v.imageTintList = null
        if (all[i] != Scene.PHOTO) { v.setImageResource(thumbs[i]); return }
        val b = if (!Scene.hasPhoto(this)) null else android.graphics.BitmapFactory.decodeFile(Scene.file(this).path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })
        if (b != null) v.setImageBitmap(b) else { v.scaleType = android.widget.ImageView.ScaleType.CENTER; v.setImageResource(R.drawable.ic_plus); v.imageTintList = android.content.res.ColorStateList.valueOf(p.text) }
    }
    private val thumbs = intArrayOf(R.drawable.th_aurora, R.drawable.th_galaxy, R.drawable.th_hills, R.drawable.th_deep, R.drawable.th_silk, R.drawable.th_rain, R.drawable.th_sea, R.drawable.th_snow, R.drawable.th_petals, R.drawable.th_clouds, R.drawable.th_lava, R.drawable.th_neon, R.drawable.th_woods, R.drawable.th_paper)

    // ---- Foto ----

    /** Il selettore di sistema consegna solo la foto scelta: non serve il permesso di vedere le altre. */
    @Suppress("DEPRECATION")
    private fun pick() {
        val i = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*") else Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        try { startActivityForResult(i, 7) } catch (e: RuntimeException) { android.util.Log.w("Pip", "Selettore foto assente", e); Toast.makeText(this, tr(R.string.scene_bad_photo), Toast.LENGTH_LONG).show() }
    }
    @Deprecated("Deprecated in Java") override fun onActivityResult(c: Int, r: Int, d: Intent?) { val u = d?.data; if (c == 7 && r == RESULT_OK && u != null) take(u) }
    private fun take(u: Uri) {
        val app = applicationContext; val edge = resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) }
        thread(name = "foto") {
            val ok = try {
                val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, u)) { d, i, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val k = edge * 1.15f / minOf(i.size.width, i.size.height).let { m -> maxOf(m, maxOf(i.size.width, i.size.height) / 2) }; if (k < 1f) d.setTargetSize((i.size.width * k).toInt().coerceAtLeast(1), (i.size.height * k).toInt().coerceAtLeast(1)) }
                val f = File(app.filesDir, "sfondo.tmp"); f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }; b.recycle(); f.renameTo(Scene.file(app))
            } catch (e: Exception) { android.util.Log.w("Pip", "Foto non leggibile", e); false } catch (e: OutOfMemoryError) { false }
            runOnUiThread { if (!isDestroyed) { if (ok) { now.art.forget(); now.invalidate(); fresh = true; fill(); pip.cuddle() } else Toast.makeText(this, tr(R.string.scene_bad_photo), Toast.LENGTH_LONG).show() } }
        }
    }

    // ---- Scorrimento ----

    private fun next(way: Int) = (at + way + all.size) % all.size
    private fun bring(way: Int, to: Int = next(way)) {
        val s = all[to]; if (side?.art?.scene == s && side?.tag == way) return
        side?.let(stage::removeView); side = SceneView(this, s).also { it.tag = way; stage.addView(it, 1) }; place(0f)
    }
    /** Quella che arriva passa sopra; l'altra si sposta più piano, come se fosse più lontana. */
    private fun place(dx: Float) { val w = stage.width.toFloat(); now.translationX = dx * .35f; side?.translationX = dx + (side?.tag as Int) * w }
    private fun go(way: Int) {
        val from = (side?.translationX ?: 0f) - (side?.tag as? Int ?: 0) * stage.width; val to = -way * stage.width.toFloat()
        slide = ValueAnimator.ofFloat(from, to).apply {
            duration = 380; interpolator = PathInterpolator(.2f, .8f, .2f, 1f); addUpdateListener { place(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) {
                slide = null; val s = side ?: return
                if (way != 0) { stage.removeView(now); now = s; now.translationX = 0f; at = now.art.scene.ordinal; fill() } else { stage.removeView(s); now.translationX = 0f }
                side = null
            } })
            start()
        }
    }

    private inner class Stage : FrameLayout(this@SceneActivity) {
        private var x0 = 0f; private var y0 = 0f; private var drag = false; private var low = false; private var speed: VelocityTracker? = null; private val slop = ViewConfiguration.get(context).scaledTouchSlop
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { x0 = e.x; y0 = e.y; drag = false; low = e.y > (card.parent as View).top + card.top; speed?.recycle(); speed = VelocityTracker.obtain() }
            speed?.addMovement(e)
            if (e.actionMasked == MotionEvent.ACTION_MOVE && abs(e.x - x0) > slop && abs(e.x - x0) > abs(e.y - y0) && slide == null && !low) { drag = true; return true }
            return false
        }
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            speed?.addMovement(e); val dx = e.x - x0
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> { if (!drag && abs(dx) > slop && slide == null) drag = true; if (drag && dx != 0f) { bring(if (dx < 0) 1 else -1); place(dx) } }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (drag && side != null) { speed?.computeCurrentVelocity(1000); val v = speed?.xVelocity ?: 0f; val far = abs(dx) > width * .3f && v * dx > -1f || abs(v) > dp(450f) && v * dx > 0; go(if (far && e.actionMasked == MotionEvent.ACTION_UP) (if (dx < 0) 1 else -1) else 0) }
                    else if (e.actionMasked == MotionEvent.ACTION_UP && slide == null) now.ripple(e.x / width, e.y / height)
                    drag = false; speed?.recycle(); speed = null
                }
            }
            return true
        }
    }
}

/** Una riga per ogni posto: nome, sfondo attuale, "Rimuovi" se ce n'è uno, e l'azione principale. */
fun Activity.placeRow(p: Palette, place: String, verb: String, able: Boolean, remove: () -> Unit, main: Boolean = true, act: () -> Unit) = LinearLayout(this).apply {
    val now = Scene.of(context, place); val name = tr(if (place == Scene.PANEL) R.string.bg_panel else R.string.bg_app)
    gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(60); setPadding(dp(14), dp(6), dp(6), dp(6)); background = round(p.field, dp(20f))
    addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(label(name, 15f, p.text, true)); addView(label(tr(now?.title ?: R.string.bg_none), 13f, p.muted), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) }) }, LinearLayout.LayoutParams(0, -2, 1f))
    fun key(s: String, color: Int, back: Int?, on: () -> Unit) = addView(label(s, 14f, color, true).apply { gravity = Gravity.CENTER; minimumHeight = dp(48); minimumWidth = dp(64); pad(12, 0); background = tappable(p.ripple, dp(14f), back?.let { round(it, dp(14f)) }); contentDescription = "$name: $s"; setOnClickListener { on() } })
    if (now != null) key(tr(R.string.bg_remove), if (main) p.accentText else p.muted, null, remove)
    if (able) key(verb, if (main) 0xFF1B1310.toInt() else p.text, if (main) ACCENT else p.ripple, act) else addView(label(verb, 14f, p.muted, true).apply { gravity = Gravity.CENTER; minimumHeight = dp(48); minimumWidth = dp(64); pad(12, 0) })
}

/** Cosa si vede dietro al riquadro del pannello: il telefono o lo sfondo. */
fun Activity.behindRow(p: Palette, done: () -> Unit) = LinearLayout(this).apply {
    val name = tr(R.string.bg_behind); val on = Scene.behind(context)
    gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(60); setPadding(dp(14), dp(6), dp(6), dp(6)); background = round(p.field, dp(20f))
    addView(label(name, 15f, p.text, true), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
    for ((s, v) in listOf(R.string.bg_clear to false, R.string.bg_scene to true)) addView(label(tr(s), 14f, if (v == on) p.text else p.muted, true).apply {
        gravity = Gravity.CENTER; minimumHeight = dp(48); pad(12, 0); background = tappable(p.ripple, dp(14f), if (v == on) round(p.ripple, dp(14f)) else null)
        isSelected = v == on; contentDescription = "$name: ${tr(s)}"; setOnClickListener { if (v != on) { Scene.setBehind(context, v); done() } }
    })
}

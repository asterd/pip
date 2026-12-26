package app.pip

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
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
    private lateinit var dots: LinearLayout; private lateinit var buttons: LinearLayout
    private lateinit var now: SceneView; private var side: SceneView? = null
    private var at = 0; private var slide: ValueAnimator? = null
    private val all = Scene.entries

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); p = Palette(this, true); window.setDecorFitsSystemWindows(false)
        at = (b?.getInt("at") ?: (Scene.of(this, Scene.PANEL) ?: Scene.of(this, Scene.WALL))?.ordinal ?: 0).coerceIn(all.indices)
        now = SceneView(this, all[at]); stage = Stage(); stage.addView(now)
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        pip = PipView(this).apply { setOnClickListener { cuddle() } }; pip.translationZ = 1f
        foot.addView(pip, LinearLayout.LayoutParams(dp(128), dp(120)).apply { marginStart = dp(22) })
        title = label("", 24f, p.text, true).apply { isAccessibilityHeading = true; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }; how = label("", 15f, p.muted)
        dots = LinearLayout(this).apply { gravity = Gravity.CENTER; all.forEach { _ -> addView(View(context), LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginStart = dp(4); marginEnd = dp(4) }) } }
        buttons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        foot.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = round(p.card, dp(28f)); isClickable = true; setPadding(dp(20), dp(22), dp(20), dp(16))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(how, wide(5)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                arrow(this, R.string.scene_prev, -1); arrow(this, R.string.scene_next, 1)
            })
            addView(buttons, wide(16)); addView(dots, wide(14))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = -dp(17.3f).toInt() })
        stage.addView(foot, FrameLayout.LayoutParams(minOf(resources.displayMetrics.widthPixels - dp(20), dp(480)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        stage.setOnApplyWindowInsetsListener { _, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); (foot.layoutParams as FrameLayout.LayoutParams).bottomMargin = s.bottom + dp(10); foot.requestLayout(); WindowInsets.CONSUMED }
        setContentView(stage); window.insetsController?.setSystemBarsAppearance(0, -1); fill()
        if (b == null) Toast.makeText(this, tr(R.string.scenes_hint), Toast.LENGTH_SHORT).show()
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
        val s = all[at]; title.text = tr(s.title); how.text = tr(s.how); val used = Scene.of(this, Scene.PANEL) == s; val has = s != Scene.PHOTO || Scene.file(this).exists()
        for (i in all.indices) dots.getChildAt(i).background = round(if (i == at) ACCENT else p.muted and 0xFFFFFF or (0x55 shl 24), dp(4f))
        buttons.removeAllViews()
        if (has) buttons.addView(LinearLayout(this).apply {
            addView(button(tr(if (used) R.string.scene_panel_off else R.string.scene_panel), !used) { Scene.choose(context, Scene.PANEL, if (used) null else s); tell(if (used) R.string.scene_out else R.string.scene_in_panel); fill() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            addView(button(tr(R.string.scene_wall), false) { wall(s) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(8) })
        })
        if (s == Scene.PHOTO) buttons.addView(button(tr(if (has) R.string.scene_change else R.string.scene_pick), !has) { pick() }, wide(if (has) 8 else 0))
    }
    private fun tell(id: Int) { pip.react(PipView.Mood.HAPPY, 2f); Toast.makeText(this, tr(id), Toast.LENGTH_SHORT).show() }

    /** Se lo sfondo animato di Pip è già attivo basta cambiare scena; altrimenti Android mostra la sua anteprima e chiede conferma. */
    private fun wall(s: Scene) {
        Scene.choose(this, Scene.WALL, s); val me = ComponentName(this, PipWallpaper::class.java)
        if (WallpaperManager.getInstance(this).wallpaperInfo?.component == me) { tell(R.string.scene_on_wall); return }
        for (i in listOf(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, me), Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)))
            try { startActivity(i); return } catch (e: RuntimeException) { android.util.Log.w("Pip", "Anteprima sfondi assente", e) }
        Toast.makeText(this, tr(R.string.scene_no_wall), Toast.LENGTH_LONG).show()
    }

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
            if (ok) Scene.touch(app)
            runOnUiThread { if (!isDestroyed) { if (ok) { now.art.forget(); now.invalidate(); fill(); pip.cuddle() } else Toast.makeText(this, tr(R.string.scene_bad_photo), Toast.LENGTH_LONG).show() } }
        }
    }

    // ---- Scorrimento ----

    private fun next(way: Int) = (at + way + all.size) % all.size
    private fun bring(way: Int) {
        val s = all[next(way)]; if (side?.art?.scene == s && side?.tag == way) return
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
                if (way != 0) { stage.removeView(now); now = s; now.translationX = 0f; at = now.art.scene.ordinal; fill(); pip.react(PipView.Mood.HAPPY, .8f) } else { stage.removeView(s); now.translationX = 0f }
                side = null
            } })
            start()
        }
    }

    private inner class Stage : FrameLayout(this@SceneActivity) {
        private var x0 = 0f; private var y0 = 0f; private var drag = false; private var speed: VelocityTracker? = null; private val slop = ViewConfiguration.get(context).scaledTouchSlop
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { x0 = e.x; y0 = e.y; drag = false; speed?.recycle(); speed = VelocityTracker.obtain() }
            speed?.addMovement(e)
            if (e.actionMasked == MotionEvent.ACTION_MOVE && abs(e.x - x0) > slop && abs(e.x - x0) > abs(e.y - y0) && slide == null) { drag = true; return true }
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

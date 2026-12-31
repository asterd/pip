package app.pip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.View
import java.io.File
import java.time.LocalTime

/**
 * Gli sfondi. Le scene non sono immagini: le calcola la scheda grafica, punto per punto, quindi pesano pochi byte e si muovono.
 * I tre colori servono dove gli shader non ci sono (Android 12).
 */
enum class Scene(val title: Int, val how: Int, val top: Int, val mid: Int, val low: Int) {
    AURORA(R.string.scene_aurora, R.string.scene_aurora_how, 0xFF081230.toInt(), 0xFF1F8F7F.toInt(), 0xFF101B33.toInt()),
    GALAXY(R.string.scene_galaxy, R.string.scene_galaxy_how, 0xFF0B0A24.toInt(), 0xFF7A4BB0.toInt(), 0xFF120C2C.toInt()),
    HILLS(R.string.scene_hills, R.string.scene_hills_how, 0xFF4E7FC4.toInt(), 0xFFF2A97E.toInt(), 0xFF2E5A55.toInt()),
    DEEP(R.string.scene_deep, R.string.scene_deep_how, 0xFF1C86A8.toInt(), 0xFF0B4A78.toInt(), 0xFF041530.toInt()),
    SILK(R.string.scene_silk, R.string.scene_silk_how, 0xFFFF9A6E.toInt(), 0xFFE0607E.toInt(), 0xFF5B3A8C.toInt()),
    RAIN(R.string.scene_rain, R.string.scene_rain_how, 0xFF141B33.toInt(), 0xFF8A4A5C.toInt(), 0xFF23182E.toInt()),
    SEA(R.string.scene_sea, R.string.scene_sea_how, 0xFF4A2F70.toInt(), 0xFFF58F5E.toInt(), 0xFF2B2450.toInt()),
    SNOW(R.string.scene_snow, R.string.scene_snow_how, 0xFF0E1838.toInt(), 0xFF4D6A9E.toInt(), 0xFFB9CBE8.toInt()),
    PETALS(R.string.scene_petals, R.string.scene_petals_how, 0xFFA5C0EA.toInt(), 0xFFF9D3D9.toInt(), 0xFFE0A9BC.toInt()),
    CLOUDS(R.string.scene_clouds, R.string.scene_clouds_how, 0xFF46559F.toInt(), 0xFFF9C0B0.toInt(), 0xFF8278BE.toInt()),
    LAVA(R.string.scene_lava, R.string.scene_lava_how, 0xFF2E1246.toInt(), 0xFFFF6B63.toInt(), 0xFF5E1A48.toInt()),
    NEON(R.string.scene_neon, R.string.scene_neon_how, 0xFF0C0622.toInt(), 0xFFE0408A.toInt(), 0xFF1C0838.toInt()),
    WOODS(R.string.scene_woods, R.string.scene_woods_how, 0xFF1C4238.toInt(), 0xFF7FA86A.toInt(), 0xFF08201F.toInt()),
    PAPER(R.string.scene_paper, R.string.scene_paper_how, 0xFFFFE9D2.toInt(), 0xFFF0785F.toInt(), 0xFF3A3468.toInt()),
    PHOTO(R.string.scene_photo, R.string.scene_photo_how, 0xFF5A4A78.toInt(), 0xFFB26A7C.toInt(), 0xFF2A2440.toInt());

    val moves get() = this != PHOTO
    /** Quanto scurirlo sotto alle icone del pannello perché le scritte bianche si leggano anche sui cieli chiari. */
    val veil get() = when (this) { PETALS -> 0x4DFFFFFF; PAPER -> 0x80000000.toInt(); CLOUDS, PHOTO, HILLS, SNOW, SILK, SEA, LAVA, NEON -> 0x73000000; else -> 0x4D000000 }

    /** Chiaro dappertutto: sul pannello si scrive in scuro. */
    val bright get() = this == PETALS

    companion object {
        /** Dove si usa uno sfondo: tutto Pip, cioè schermate e pannello, oppure solo il pannello. */
        const val PANEL = "scene"; const val APP = "sceneApp"
        private fun prefs(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
        fun of(c: Context, place: String): Scene? = prefs(c).getString(place, null)?.let { n -> entries.firstOrNull { it.name == n } }
        /** Quello di tutto Pip vale anche per il pannello. Togliendolo, resta solo un pannello scelto diverso. */
        fun choose(c: Context, place: String, s: Scene?) {
            val e = prefs(c).edit().putString(place, s?.name).putBoolean("sceneAll", true)
            if (place == APP && (s != null || of(c, PANEL) == of(c, APP))) e.putString(PANEL, s?.name)
            e.apply()
        }
        /** Dietro al riquadro del pannello: lo stesso sfondo, oppure niente, e si continua a vedere il telefono. */
        fun behind(c: Context) = prefs(c).getBoolean("sceneBehind", true)
        fun setBehind(c: Context, on: Boolean) = prefs(c).edit().putBoolean("sceneBehind", on).apply()
        /** Già in uso qui, pannello compreso. */
        fun used(c: Context, place: String, s: Scene) = of(c, place) == s && of(c, PANEL) == s
        /** Prima della 0.22 lo sfondo delle schermate non arrivava al pannello: si porta una volta sola. */
        fun spread(c: Context) { if (!prefs(c).getBoolean("sceneAll", false)) prefs(c).edit().putBoolean("sceneAll", true).apply { if (of(c, PANEL) == null) of(c, APP)?.let { putString(PANEL, it.name) } }.apply() }
        fun file(c: Context) = File(c.filesDir, "sfondo.jpg")
        fun hasPhoto(c: Context) = file(c).length() > 0
        private val fondos = Regex("^(?:(?:el|los|un|cambia(?:r)?(?: el| los)?|pon(?: un)?) )?fondos?(?: de pantalla| animados?)?$")
        fun asked(q: String) = Brain.spanish && fondos.matches(q.trim().lowercase()) || Regex("^(gli |the |cambia |change |set )?(sfond[oi]|wallpapers?|backgrounds?)( .*)?$").matches(q.trim().lowercase())
    }
}

/** Il tempo di uno sfondo. Mentre si scorre si ferma: la scheda grafica lavora solo per lo scorrimento, e dopo riparte da dov'era. */
class Drift {
    private var t = 40f + (System.currentTimeMillis() / 1000 % 400); private var last = 0L; private var until = 0L
    val held get() = android.os.SystemClock.uptimeMillis() < until
    fun hold() { until = android.os.SystemClock.uptimeMillis() + 140 }
    fun now(): Float { val n = android.os.SystemClock.uptimeMillis(); if (last > 0 && !held) t += (n - last).coerceAtMost(100) / 1000f; last = n; return t }
}

/** Mette lo sfondo scelto dietro a una schermata di Pip. Senza sfondo la schermata resta com'è. */
fun android.app.Activity.backed(v: View): View {
    ((v as? android.widget.ScrollView)?.getChildAt(0) as? android.view.ViewGroup)?.arrive()
    val s = Scene.of(this, Scene.APP) ?: return v; window.setDecorFitsSystemWindows(false)
    val back = SceneView(this, s, if (s.moves) 0x8C000000.toInt() else 0xA6000000.toInt()); v.setOnScrollChangeListener { _, _, _, _, _ -> back.drift.hold() }
    return android.widget.FrameLayout(this).apply { addView(back); addView(v, android.widget.FrameLayout.LayoutParams(-1, -1)) }
}

/** Disegna uno sfondo su qualunque tela: pannello, galleria, schermate. */
class Backdrop(private val ctx: Context, scene: Scene) {
    var scene = scene
        set(v) { if (v != field) { field = v; shader = null; photo = null; photoAt = -1L } }
    private var shader: Any? = null; private var photo: Bitmap? = null; private var photoAt = -1L
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG); private val src = Rect(); private val dst = RectF()
    /** Ora del giorno, da 0 a 24. Nei test si fissa. */
    var hour: () -> Float = { LocalTime.now().toSecondOfDay() / 3600f }

    /** [t] secondi, [tx] [ty] ultimo tocco da 0 a 1, [age] secondi dal tocco. */
    fun draw(c: Canvas, w: Float, h: Float, t: Float, tx: Float = .5f, ty: Float = .5f, age: Float = 99f) {
        if (scene == Scene.PHOTO && picture(c, w, h)) return
        paint.shader = if (scene.moves && Build.VERSION.SDK_INT >= 33 && c.isHardwareAccelerated) live(w, h, t, tx, ty, age) else null
        if (paint.shader == null) paint.shader = LinearGradient(0f, 0f, w * .3f, h, intArrayOf(scene.top, scene.mid, scene.low), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
    }

    @android.annotation.TargetApi(33)
    private fun live(w: Float, h: Float, t: Float, tx: Float, ty: Float, age: Float): Shader? {
        val s = shader as? RuntimeShader ?: try { RuntimeShader(Shaders.of(scene)).also { shader = it } } catch (e: RuntimeException) { android.util.Log.w("Pip", "Sfondo non disegnabile", e); return null }
        s.setFloatUniform("r", w, h); s.setFloatUniform("t", t); s.setFloatUniform("hour", hour()); s.setFloatUniform("tap", tx, ty, age);
        return s
    }

    /** La foto riempie lo schermo senza deformarsi. */
    private fun picture(c: Canvas, w: Float, h: Float): Boolean {
        val f = Scene.file(ctx); val at = f.lastModified(); if (at == 0L) return false
        if (at != photoAt) { photoAt = at; photo = try { BitmapFactory.decodeFile(f.path) } catch (e: OutOfMemoryError) { null } }
        val b = photo ?: return false; val k = maxOf(w / b.width, h / b.height); val vw = (w / k).toInt().coerceAtMost(b.width); val vh = (h / k).toInt().coerceAtMost(b.height)
        val x = (b.width - vw) / 2; val y = (b.height - vh) / 2
        src.set(x, y, x + vw, y + vh); dst.set(0f, 0f, w, h); paint.shader = null; c.drawBitmap(b, src, dst, paint); return true
    }
    fun forget() { photo = null; photoAt = -1L; shader = null }
}

/**
 * Uno sfondo come vista. Le scene sono grandi metà e si ingrandiscono sullo schermo: sono morbide, non si nota,
 * e la scheda grafica lavora un quarto. Le foto restano intere. Se è fermo o nascosto non consuma nulla.
 */
class SceneView(ctx: Context, scene: Scene, private val dim: Int = 0, private val cut: Int = if (scene.moves) 2 else 1) : View(ctx) {
    val art = Backdrop(ctx, scene)
    val drift = Drift(); private val again = object : Runnable { override fun run() { if (drift.held) postDelayed(this, 60) else invalidate() } }
    private var tapAt = 0L; private var tx = .5f; private var ty = .5f
    /** Molto rimpicciolito fa da atmosfera: si sfoca qui dentro, una volta sola, e il risultato resta nel livello della vista. */
    private val mist = if (cut > 2) android.graphics.RenderNode("atmosfera").apply { setRenderEffect(android.graphics.RenderEffect.createBlurEffect(5f, 5f, Shader.TileMode.CLAMP)) } else null
    var running = true; set(v) { field = v; if (v) invalidate() }
    private val animated = android.animation.ValueAnimator.areAnimatorsEnabled()
    init { setLayerType(LAYER_TYPE_HARDWARE, null); pivotX = 0f; pivotY = 0f; scaleX = cut.toFloat(); scaleY = cut.toFloat(); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(part(MeasureSpec.getSize(w)), part(MeasureSpec.getSize(h)))
    private fun part(n: Int) = (n + cut - 1) / cut
    fun fill(w: Int, h: Int) = layout(0, 0, part(w), part(h))
    fun ripple(x: Float, y: Float) { tapAt = android.os.SystemClock.uptimeMillis(); tx = x; ty = y; invalidate() }
    override fun hasOverlappingRendering() = false
    override fun onDraw(c: Canvas) {
        val now = android.os.SystemClock.uptimeMillis()
        val t = drift.now(); val w = width.toFloat(); val h = height.toFloat()
        val m = mist; if (m != null && c.isHardwareAccelerated) { m.setPosition(0, 0, width, height); art.draw(m.beginRecording(), w, h, t); m.endRecording(); c.drawRenderNode(m) }
        else art.draw(c, w, h, t, tx, ty, if (tapAt == 0L) 99f else (now - tapAt) / 1000f)
        if (dim != 0) c.drawColor(dim)
        if (running && animated && art.scene.moves && Build.VERSION.SDK_INT >= 33) { removeCallbacks(again); postDelayed(again, 30) }
    }
}

/**
 * La scheda del pannello fatta di sfondo: la scena sta tutta dentro al riquadro, sotto alle icone, e lo segue quando si alza o si abbassa.
 * Si disegna a metà grandezza come [SceneView]. Quando il pannello non si vede più, si ferma da sola.
 */
class SceneSlab(ctx: Context, private val scene: Scene, radius: Float) : Slab(0, radius) {
    private val art = Backdrop(ctx, scene); private val cutBy = if (scene.moves) 2 else 1
    private val node = android.graphics.RenderNode("sfondo").apply { setUseCompositingLayer(true, null) }
    val drift = Drift()
    private val shape = android.graphics.Path(); private val box = RectF(); private val again: Runnable = object : Runnable { override fun run() { if (drift.held) scheduleSelf(this, android.os.SystemClock.uptimeMillis() + 60) else invalidateSelf() } }
    private val line = ctx.dp(1f); private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = line; color = 0x40FFFFFF }
    override fun draw(c: Canvas) {
        box.set(bounds); box.top += cut; if (box.height() <= 0) return
        shape.rewind(); shape.addRoundRect(box, radius, radius, android.graphics.Path.Direction.CW)
        // Se la scheda è bassa la scena non si schiaccia: se ne vede la parte alta.
        val w = box.width() / cutBy; val h = maxOf(box.height(), box.width() * 1.1f) / cutBy; val t = drift.now()
        c.save(); c.clipPath(shape); c.translate(box.left, box.top); c.scale(cutBy.toFloat(), cutBy.toFloat())
        if (cutBy > 1 && c.isHardwareAccelerated) {
            // Il livello cresce a scatti larghi: trascinando non se ne crea uno a ogni fotogramma.
            node.setPosition(0, 0, w.toInt() + 1, (h.toInt() / 128 + 1) * 128)
            art.draw(node.beginRecording(), w, h, t); node.endRecording(); c.drawRenderNode(node)
        } else art.draw(c, w, h, t)
        c.drawColor(scene.veil); c.restore()
        box.inset(line / 2, line / 2); c.drawRoundRect(box, radius, radius, edge)
        unscheduleSelf(again); if (scene.moves && Motion.on && Build.VERSION.SDK_INT >= 33) scheduleSelf(again, android.os.SystemClock.uptimeMillis() + 30)
    }
}

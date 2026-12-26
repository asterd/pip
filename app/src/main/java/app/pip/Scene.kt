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
 * I tre colori servono dove gli shader non ci sono (Android 12) e per intonare i colori del telefono allo sfondo.
 */
enum class Scene(val title: Int, val how: Int, val top: Int, val mid: Int, val low: Int) {
    AURORA(R.string.scene_aurora, R.string.scene_aurora_how, 0xFF081230.toInt(), 0xFF1F8F7F.toInt(), 0xFF101B33.toInt()),
    GALAXY(R.string.scene_galaxy, R.string.scene_galaxy_how, 0xFF0B0A24.toInt(), 0xFF7A4BB0.toInt(), 0xFF120C2C.toInt()),
    HILLS(R.string.scene_hills, R.string.scene_hills_how, 0xFF4E7FC4.toInt(), 0xFFF2A97E.toInt(), 0xFF2E5A55.toInt()),
    DEEP(R.string.scene_deep, R.string.scene_deep_how, 0xFF1C86A8.toInt(), 0xFF0B4A78.toInt(), 0xFF041530.toInt()),
    SILK(R.string.scene_silk, R.string.scene_silk_how, 0xFFFF9A6E.toInt(), 0xFFE0607E.toInt(), 0xFF5B3A8C.toInt()),
    RAIN(R.string.scene_rain, R.string.scene_rain_how, 0xFF141B33.toInt(), 0xFF8A4A5C.toInt(), 0xFF23182E.toInt()),
    PHOTO(R.string.scene_photo, R.string.scene_photo_how, 0xFF5A4A78.toInt(), 0xFFB26A7C.toInt(), 0xFF2A2440.toInt());

    val moves get() = this != PHOTO

    companion object {
        /** Dove si usa uno sfondo: dietro al pannello o come sfondo del telefono. */
        const val PANEL = "scene"; const val WALL = "wall"; const val TAKEN = "photoAt"
        private fun prefs(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
        fun of(c: Context, place: String): Scene? = prefs(c).getString(place, null)?.let { n -> entries.firstOrNull { it.name == n } }
        fun choose(c: Context, place: String, s: Scene?) = prefs(c).edit().putString(place, s?.name).apply()
        fun file(c: Context) = File(c.filesDir, "sfondo.jpg")
        /** La foto è cambiata: chi la mostra la ricarica. */
        fun touch(c: Context) = prefs(c).edit().putLong(TAKEN, System.currentTimeMillis()).apply()
        fun asked(q: String) = Regex("^(gli |the |cambia |change |set )?(sfond[oi]|wallpapers?|backgrounds?)( .*)?$").matches(q.trim().lowercase())
    }
}

/** Disegna uno sfondo su qualunque tela: pannello, galleria, sfondo del telefono. */
class Backdrop(private val ctx: Context, scene: Scene) {
    var scene = scene
        set(v) { if (v != field) { field = v; shader = null; photo = null; photoAt = -1L } }
    private var shader: Any? = null; private var photo: Bitmap? = null; private var photoAt = -1L
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG); private val src = Rect(); private val dst = RectF()
    /** Ora del giorno, da 0 a 24. Nei test si fissa. */
    var hour: () -> Float = { LocalTime.now().toSecondOfDay() / 3600f }

    /** [t] secondi, [tx] [ty] ultimo tocco da 0 a 1, [age] secondi dal tocco, [slide] quanto è scorsa la schermata Home. */
    fun draw(c: Canvas, w: Float, h: Float, t: Float, tx: Float = .5f, ty: Float = .5f, age: Float = 99f, slide: Float = 0f) {
        if (scene == Scene.PHOTO && picture(c, w, h, slide)) return
        paint.shader = if (scene.moves && Build.VERSION.SDK_INT >= 33 && c.isHardwareAccelerated) live(w, h, t, tx, ty, age, slide) else null
        if (paint.shader == null) paint.shader = LinearGradient(0f, 0f, w * .3f, h, intArrayOf(scene.top, scene.mid, scene.low), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, paint)
    }

    @android.annotation.TargetApi(33)
    private fun live(w: Float, h: Float, t: Float, tx: Float, ty: Float, age: Float, slide: Float): Shader? {
        val s = shader as? RuntimeShader ?: try { RuntimeShader(Shaders.of(scene)).also { shader = it } } catch (e: RuntimeException) { android.util.Log.w("Pip", "Sfondo non disegnabile", e); return null }
        s.setFloatUniform("r", w, h); s.setFloatUniform("t", t); s.setFloatUniform("hour", hour()); s.setFloatUniform("tap", tx, ty, age); s.setFloatUniform("slide", slide)
        return s
    }

    /** La foto riempie lo schermo senza deformarsi; scorrendo la Home si sposta appena. */
    private fun picture(c: Canvas, w: Float, h: Float, slide: Float): Boolean {
        val f = Scene.file(ctx); val at = f.lastModified(); if (at == 0L) return false
        if (at != photoAt) { photoAt = at; photo = try { BitmapFactory.decodeFile(f.path) } catch (e: OutOfMemoryError) { null } }
        val b = photo ?: return false; val k = maxOf(w / b.width, h / b.height); val vw = (w / k).toInt().coerceAtMost(b.width); val vh = (h / k).toInt().coerceAtMost(b.height)
        val x = ((b.width - vw) * (.5f + slide * .5f)).toInt().coerceIn(0, b.width - vw); val y = (b.height - vh) / 2
        src.set(x, y, x + vw, y + vh); dst.set(0f, 0f, w, h); paint.shader = null; c.drawBitmap(b, src, dst, paint); return true
    }
    fun forget() { photo = null; photoAt = -1L; shader = null }
}

/**
 * Uno sfondo come vista. Le scene sono grandi metà e si ingrandiscono sullo schermo: sono morbide, non si nota,
 * e la scheda grafica lavora un quarto. Le foto restano intere. Se è fermo o nascosto non consuma nulla.
 */
class SceneView(ctx: Context, scene: Scene, private val dim: Int = 0) : View(ctx) {
    val art = Backdrop(ctx, scene)
    private val cut = if (scene.moves) 2 else 1
    private val born = android.os.SystemClock.uptimeMillis(); private val from = 40f + (System.currentTimeMillis() / 1000 % 400)
    private var tapAt = 0L; private var tx = .5f; private var ty = .5f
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
        art.draw(c, width.toFloat(), height.toFloat(), from + (now - born) / 1000f, tx, ty, if (tapAt == 0L) 99f else (now - tapAt) / 1000f)
        if (dim != 0) c.drawColor(dim)
        if (running && animated && art.scene.moves && Build.VERSION.SDK_INT >= 33) postInvalidateDelayed(30)
    }
}

package app.pip

import android.app.WallpaperColors
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.RenderNode
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder

/** Lo sfondo animato del telefono. Si muove solo mentre la schermata Home è in vista, e sta fermo con il risparmio energetico. */
class PipWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Motor()

    private inner class Motor : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private val prefs = getSharedPreferences("pip", Context.MODE_PRIVATE); private val main = Handler(Looper.getMainLooper()); private val power = getSystemService(PowerManager::class.java)
        private fun picked() = Scene.of(this@PipWallpaper, Scene.WALL) ?: Scene.AURORA
        private val art = Backdrop(this@PipWallpaper, picked())
        private val born = SystemClock.uptimeMillis(); private val from = 40f + System.currentTimeMillis() / 1000 % 400
        private var w = 0; private var h = 0; private var shown = false; private var slide = 0f; private var tapAt = 0L; private var tx = .5f; private var ty = .5f; private var lost = 0
        /** La scena si disegna a metà grandezza e si ingrandisce: è morbida, non si nota, e la batteria ringrazia. */
        private val node = RenderNode("sfondo").apply { setUseCompositingLayer(true, null) }
        private val tick = Runnable { paint() }

        override fun onCreate(s: SurfaceHolder) { super.onCreate(s); setTouchEventsEnabled(true); prefs.registerOnSharedPreferenceChangeListener(this) }
        override fun onDestroy() { super.onDestroy(); shown = false; main.removeCallbacks(tick); prefs.unregisterOnSharedPreferenceChangeListener(this); node.discardDisplayList() }
        override fun onSharedPreferenceChanged(p: SharedPreferences?, k: String?) { if (k == Scene.WALL || k == Scene.TAKEN) { art.scene = picked(); if (k == Scene.TAKEN) art.forget(); paint(); notifyColorsChanged() } }
        override fun onSurfaceChanged(s: SurfaceHolder, f: Int, nw: Int, nh: Int) { super.onSurfaceChanged(s, f, nw, nh); w = nw; h = nh; paint() }
        override fun onSurfaceRedrawNeeded(s: SurfaceHolder) { super.onSurfaceRedrawNeeded(s); paint() }
        override fun onSurfaceDestroyed(s: SurfaceHolder) { super.onSurfaceDestroyed(s); w = 0; main.removeCallbacks(tick) }
        override fun onVisibilityChanged(v: Boolean) { shown = v; lost = 0; if (v) paint() else main.removeCallbacks(tick) }
        override fun onOffsetsChanged(x: Float, y: Float, sx: Float, sy: Float, px: Int, py: Int) { val n = if (sx in .001f..1f) x * 2 - 1 else 0f; if (n != slide) { slide = n; if (!moving()) paint() } }
        override fun onTouchEvent(e: MotionEvent) { if (e.actionMasked == MotionEvent.ACTION_DOWN && w > 0) { tapAt = SystemClock.uptimeMillis(); tx = e.x / w; ty = e.y / h } }
        override fun onComputeColors() = art.scene.let { WallpaperColors(Color.valueOf(it.mid), Color.valueOf(it.top), Color.valueOf(it.low)) }

        private fun moving() = art.scene.moves && !power.isPowerSaveMode
        private fun paint() {
            main.removeCallbacks(tick); if (w == 0) return; val s = surfaceHolder; val start = SystemClock.uptimeMillis()
            val c = try { s.lockHardwareCanvas() } catch (e: RuntimeException) { null }
            if (c != null) try {
                val hw = (w + 1) / 2; val hh = (h + 1) / 2
                if (art.scene.moves) { node.setPosition(0, 0, hw, hh); try { art.draw(node.beginRecording(), hw.toFloat(), hh.toFloat(), from + (start - born) / 1000f, tx, ty, if (tapAt == 0L) 99f else (start - tapAt) / 1000f, slide) } finally { node.endRecording() }; c.scale(2f, 2f); c.drawRenderNode(node) }
                else art.draw(c, w.toFloat(), h.toFloat(), 0f, slide = slide)
                lost = 0
            } finally { try { s.unlockCanvasAndPost(c) } catch (e: RuntimeException) { android.util.Log.w("Pip", "Sfondo non mostrato", e) } }
            else lost++
            if (shown && (moving() || lost in 1..5)) main.postDelayed(tick, maxOf(8L, 33 - (SystemClock.uptimeMillis() - start)))
        }
    }
}

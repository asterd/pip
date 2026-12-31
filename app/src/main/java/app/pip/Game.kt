package app.pip

import android.app.Activity
import android.os.Bundle
import android.view.WindowInsetsController
import android.view.WindowManager

class GameActivity : Activity() {
    private var game: Playable? = null; set(v) { field = v; PipService.playing = v != null }
    private var direct = false; private var home: Game? = null; private var maze = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val asked = Game.entries.firstOrNull { it.name == intent.getStringExtra("game") }
        direct = asked != null
        if (asked != null) play(asked) else menu()
    }
    override fun onPause() { super.onPause(); game?.pause() }
    override fun onStart() { super.onStart(); front = java.lang.ref.WeakReference(this); PipService.playing = game != null }
    /** Se nel frattempo si è aperto un altro gioco, chi si chiude non deve far ricomparire Pip al bordo. */
    override fun onStop() { super.onStop(); if (front?.get() === this) PipService.playing = false }
    private companion object { var front: java.lang.ref.WeakReference<GameActivity>? = null }

    private fun bars(light: Boolean) {
        val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (light) both else 0, both)
    }
    private fun play(g: Game) {
        getSharedPreferences("pip", MODE_PRIVATE).edit().putString("lastGame", g.name).apply(); Bond.gain(this, Bond.Gain.PLAY)
        if (g != Game.CATCH && g != Game.PUFF && g != Game.DREAM) return home(g)
        stage(g.view(this) { leave() }, !Palette(this).dark)
    }
    /** I giochi a livelli o con più modalità hanno una schermata propria, da cui si sceglie cosa giocare. */
    private fun home(g: Game) {
        turn(false); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); game = null; home = g; val light = !Palette(this).dark
        setContentView(backed(when (g) { Game.MUNCH -> MunchHome(this, ::puzzles) { stage(MunchView(this, it) { leave() }, light) }; Game.LAND -> LandHome(this) { stage(LandView(this, it) { leave() }, true) }; Game.WEIGHTS -> WeightsHome(this) { stage(WeightsView(this, it) { leave() }, true) }; else -> SlingHome(this) { stage(SlingView(this, it) { leave() }, true) } })); bars(!Palette.app(this).dark)
    }
    /** La mappa dei rompicapo sta un passo dentro a "Fame di numeri". */
    private fun puzzles() { turn(false); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); game = null; maze = true; setContentView(backed(PuzzleHome(this) { stage(PuzzleView(this, it) { leave() }, !Palette(this).dark) })); bars(!Palette.app(this).dark) }
    /** La fionda si gioca col telefono in orizzontale; tutto il resto in verticale. */
    private fun turn(wide: Boolean) { requestedOrientation = if (wide) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    private fun stage(v: Playable, light: Boolean) {
        turn(v is SlingView)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = v; setContentView(v); v.requestApplyInsets(); bars(light)
    }
    private fun menu() {
        turn(false); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = null; home = null; setContentView(backed(GameMenu(this, ::play))); bars(!Palette.app(this).dark)
    }
    /** Da un gioco si torna al menu, se è da lì che si è partiti. */
    private fun leave() { val h = home; if (maze) { if (game != null) puzzles() else { maze = false; home(Game.MUNCH) }; return }
        if (game != null && h != null) home(h) else if ((game != null || h != null) && !direct) menu() else finish() }

    @Suppress("DEPRECATION") @Deprecated("Il gesto indietro porta prima al menu")
    override fun onBackPressed() = leave()
}

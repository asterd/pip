package app.pip

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Suoni del gioco, calcolati al volo: nessun file audio nell'app. Tacciono se il telefono è silenzioso. */
class Chime(c: Context) {
    private val audio = c.getSystemService(AudioManager::class.java)
    private val io = Executors.newSingleThreadExecutor()
    private var tracks = emptyList<AudioTrack>()

    init { io.execute { try { tracks = (NOTES.map { note(it) } + listOf(yumWave(), nopeWave(), burpWave(), hopWave(), popWave(), winWave())).map { track(it) } } catch (e: RuntimeException) { Log.w("Pip", "Suoni non disponibili", e) } } }

    /** Una nota più alta per ogni batuffolo unito. */
    fun link(n: Int) = play((n - 1).coerceIn(NOTES.indices))
    fun yum() { play(NOTES.size) }
    fun nope() { play(NOTES.size + 1) }
    fun burp() { play(NOTES.size + 2) }
    fun hop() { play(NOTES.size + 3) }
    fun pop() { play(NOTES.size + 4) }
    fun win() { play(NOTES.size + 5) }
    private fun play(i: Int) {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || io.isShutdown) return
        io.execute { try { tracks.getOrNull(i)?.run { if (playState == AudioTrack.PLAYSTATE_PLAYING) stop(); reloadStaticData(); play() } } catch (e: IllegalStateException) { Log.w("Pip", "Suono saltato", e) } }
    }
    fun release() { if (!io.isShutdown) { io.execute { tracks.forEach { it.release() }; tracks = emptyList() }; io.shutdown() } }

    private fun track(s: ShortArray) = AudioTrack.Builder().setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.size * 2)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).build().also { it.write(s, 0, s.size) }

    companion object {
        const val RATE = 22050
        /** Scala pentatonica: qualunque sequenza suona bene. */
        private val NOTES = listOf(0, 2, 4, 7, 9, 12, 14, 16).map { 523.25 * 2.0.pow(it / 12.0) }
        fun wave(seconds: Double, f: (Double) -> Double) = ShortArray((seconds * RATE).toInt()) { i ->
            val t = i / RATE.toDouble(); val edge = minOf(1.0, t / .004, (seconds - t) / .02)
            (f(t).coerceIn(-1.0, 1.0) * edge * .32 * Short.MAX_VALUE).toInt().toShort()
        }
        private fun bell(hz: Double, t: Double, fade: Double) = if (t < 0) 0.0 else (sin(2 * PI * hz * t) * .75 + sin(4 * PI * hz * t) * .2 * exp(-t * 18)) * exp(-t * fade)
        fun note(hz: Double) = wave(.28) { bell(hz, it, 11.0) }
        fun yumWave() = wave(.5) { (bell(783.99, it, 8.0) + bell(1046.5, it - .09, 7.0)) * .8 }
        fun nopeWave() = wave(.26) { bell(233.08, it, 12.0) * .8 + bell(220.0, it - .08, 12.0) * .5 }
        /** Una molla: la nota sale in fretta. */
        fun hopWave() = wave(.16) { t -> sin(2 * PI * (300 + 1500 * t) * t) * exp(-t * 14) * .7 }
        fun popWave() = wave(.09) { t -> sin(2 * PI * (900 - 4200 * t) * t) * exp(-t * 26) * .8 }
        fun winWave() = wave(.95) { t -> (bell(523.25, t, 6.0) + bell(659.25, t - .11, 6.0) + bell(783.99, t - .22, 6.0) + bell(1046.5, t - .33, 4.0)) * .6 }
        /** Un piccolo rutto: una nota bassa che scivola e trema. */
        fun burpWave() = wave(.42) { t -> val hz = 165 - 130 * t; val x = 2 * PI * hz * t; (sin(x) * .6 + sin(2 * x) * .25 + sin(3 * x) * .15) * (.72 + .28 * sin(2 * PI * 27 * t)) }
    }
}

package app.pip

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * Ascolto a richiesta. Preferisce il riconoscimento sul dispositivo; il servizio vocale del telefono,
 * che può inviare l'audio in rete, si usa solo dopo un consenso esplicito.
 */
class Voice(private val act: Activity, private val ui: PanelView) : RecognitionListener {
    private var rec: SpeechRecognizer? = null
    private val prefs = act.getSharedPreferences("pip", Context.MODE_PRIVATE)
    private val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Brain.tag()).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, act.packageName)

    fun start() {
        if (act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            act.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST); return
        }
        stop()
        if (prefs.getBoolean("voiceService", false)) return listen(SpeechRecognizer.createSpeechRecognizer(act))
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(act)) return ui.askVoice(false)
        val local = SpeechRecognizer.createOnDeviceSpeechRecognizer(act)
        if (Build.VERSION.SDK_INT < 33) return listen(local)
        rec = local
        local.checkRecognitionSupport(ask, act.mainExecutor, object : RecognitionSupportCallback {
            private fun List<String>.mine() = any { it.startsWith(Brain.tag().take(2), true) }
            override fun onSupportResult(s: RecognitionSupport) {
                if (rec !== local) return
                if (s.installedOnDeviceLanguages.mine()) listen(local)
                else { stop(); ui.askVoice(s.supportedOnDeviceLanguages.mine() || s.pendingOnDeviceLanguages.mine()) }
            }
            override fun onError(e: Int) { if (rec === local) { stop(); ui.askVoice(false) } }
        })
    }

    fun permission(granted: Boolean) = if (granted) start() else ui.voiceEnded(act.tr(R.string.mic_denied))

    fun useService() { prefs.edit().putBoolean("voiceService", true).apply(); start() }

    fun download() {
        if (Build.VERSION.SDK_INT < 33) return
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(act)
        r.triggerModelDownload(ask)
        act.window.decorView.postDelayed({ r.destroy() }, 3000)
        ui.voiceEnded(act.tr(R.string.lang_download))
    }

    private fun listen(r: SpeechRecognizer) { rec = r; r.setRecognitionListener(this); ui.listening(); r.startListening(ask) }

    fun stop() { rec?.let { rec = null; it.destroy() } }

    override fun onReadyForSpeech(b: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(v: Float) = ui.pip.hear(v)
    override fun onBufferReceived(b: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(t: Int, b: Bundle?) {}
    private fun text(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
    override fun onPartialResults(b: Bundle?) { text(b).let { if (it.isNotBlank() && rec != null) ui.heard(clean(it), false) } }
    override fun onResults(b: Bundle?) {
        if (rec == null) return
        stop()
        // Il telefono propone più versioni della frase: vale la prima che è un comando.
        val t = ui.best(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().map(::clean)); if (t.isEmpty()) ui.voiceEnded(act.tr(R.string.not_understood)) else ui.heard(t, true)
    }
    override fun onError(e: Int) {
        if (rec == null) return
        stop(); Log.i("Pip", "Ascolto interrotto: $e")
        when (e) {
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                if (prefs.getBoolean("voiceService", false)) ui.voiceEnded(act.tr(R.string.lang_missing)) else ui.askVoice(false)
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> ui.voiceEnded(act.tr(R.string.voice_net))
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> ui.voiceEnded(act.tr(R.string.voice_mic))
            else -> ui.voiceEnded(act.tr(R.string.not_understood))
        }
    }

    companion object {
        const val REQUEST = 7
        fun possible(c: Context) = SpeechRecognizer.isRecognitionAvailable(c) || SpeechRecognizer.isOnDeviceRecognitionAvailable(c)

        private val hours = listOf("zero", "una", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove", "dieci", "undici", "dodici", "tredici", "quattordici",
            "quindici", "sedici", "diciassette", "diciotto", "diciannove", "venti", "ventuno", "ventidue", "ventitre")
        private val spoken = Regex("\\b(alle|le ore|ore) (${hours.sortedByDescending { it.length }.joinToString("|")})(?![\\p{L}])", RegexOption.IGNORE_CASE)

        /** Dal parlato allo scritto: "alle nove" → "alle 9", "18 per cento" → "18%". */
        fun clean(s: String) = if (Brain.english) BrainEn.clean(s) else if (Brain.spanish) BrainEs.clean(s) else s.trim().trimEnd('.', '?', '!').replace("ventitré", "ventitre")
            .replace(Regex("(\\d) ?per ?cento", RegexOption.IGNORE_CASE), "$1%")
            .replace(spoken) { "${it.groupValues[1]} ${hours.indexOf(it.groupValues[2].lowercase())}" }
    }
}

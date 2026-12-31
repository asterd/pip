package app.pip

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Comandi per il telefono, scritti o detti. Solo regole: nessun modello da scaricare.
 * Quello che Android lascia fare a un'app si fa subito; per il resto si apre la schermata giusta.
 */
object Orders {
    enum class Act(val icon: Int, val title: Int, val screen: String? = null) {
        UP(R.drawable.ic_volume, R.string.o_up), DOWN(R.drawable.ic_volume, R.string.o_down), SET(R.drawable.ic_volume, R.string.o_set), MUTE(R.drawable.ic_volume, R.string.o_mute),
        VIBRATE(R.drawable.ic_volume, R.string.o_vibrate), RING(R.drawable.ic_volume, R.string.o_ring),
        PLAY(R.drawable.ic_go, R.string.o_play), PAUSE(R.drawable.ic_pause, R.string.o_pause), NEXT(R.drawable.ic_go, R.string.o_next), PREVIOUS(R.drawable.ic_go, R.string.o_previous),
        VOLUME(R.drawable.ic_volume, R.string.volume, Settings.Panel.ACTION_VOLUME), NET(R.drawable.ic_net, R.string.o_net, Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
        BLUETOOTH(R.drawable.ic_net, R.string.o_bluetooth, Settings.ACTION_BLUETOOTH_SETTINGS), PLANE(R.drawable.ic_net, R.string.o_plane, Settings.ACTION_AIRPLANE_MODE_SETTINGS),
        HOTSPOT(R.drawable.ic_net, R.string.o_hotspot, Settings.ACTION_WIRELESS_SETTINGS), DISTURB(R.drawable.ic_bell, R.string.o_disturb, "android.settings.ZEN_MODE_SETTINGS"),
        SCREEN(R.drawable.ic_tune, R.string.o_screen, Settings.ACTION_DISPLAY_SETTINGS), PLACE(R.drawable.ic_place, R.string.o_place, Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        SAVER(R.drawable.ic_tune, R.string.o_saver, Settings.ACTION_BATTERY_SAVER_SETTINGS), PHONE(R.drawable.ic_tune, R.string.o_phone, Settings.ACTION_SETTINGS),
        PHOTO(R.drawable.ic_go, R.string.o_photo, MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), VIDEO(R.drawable.ic_go, R.string.o_video, MediaStore.INTENT_ACTION_VIDEO_CAMERA),
        EVENT(R.drawable.ic_bell, R.string.o_event), STOP(R.drawable.ic_timer, R.string.o_stop), MORE(R.drawable.ic_timer, R.string.o_more)
    }

    private fun act(a: Act, v: String = "") = Answer.Do(Answer.Kind.PHONE, a.name + "|" + v)
    fun of(a: Answer.Do) = Act.valueOf(a.arg.substringBefore('|')) to a.arg.substringAfter('|')

    // ---- Capire ----

    private const val ON = "(?:attiva|accendi|abilita|metti|apri|imposta)"; private const val OFF = "(?:disattiva|spegni|disabilita|togli|stacca|chiudi)"; private const val THE = "(?:il |lo |la |l'|le |i )?"
    private val it = listOf(
        Regex("(?:(?:alza|aumenta) $THE(?:volume|musica|audio)|volume (?:piu alto|su)|piu (?:forte|volume)|alza)") to Act.UP,
        Regex("(?:(?:abbassa|riduci|diminuisci) $THE(?:volume|musica|audio)|volume (?:piu basso|giu)|(?:piu piano|meno volume)|abbassa)") to Act.DOWN,
        Regex("(?:(?:togli|azzera|disattiva|spegni) $THE(?:audio|volume)|muto|volume (?:a )?zero)") to Act.MUTE,
        Regex("(?:$ON )?$THE(?:modalita )?(?:vibrazione|silenzios[oa]|silenzio)") to Act.VIBRATE,
        Regex("(?:$ON |riattiva )$THE(?:suoneria|suoni)|$OFF $THE(?:modalita )?(?:vibrazione|silenzios[oa]|silenzio)") to Act.RING,
        Regex("(?:metti in |vai in )?pausa(?: $THE(?:musica|canzone|video))?|(?:ferma|stoppa|interrompi) $THE(?:musica|canzone|video|podcast)") to Act.PAUSE,
        Regex("(?:riprendi|metti|avvia|fai partire|riproduci|play|continua)(?: $THE(?:musica|canzone|podcast))|play|riprendi|musica") to Act.PLAY,
        Regex("(?:(?:metti |vai alla? )?$THE(?:prossima|successiva)(?: canzone| traccia)?|(?:prossimo|successivo)(?: brano)?|(?:canzone|traccia|brano) (?:successiv[ao]|dopo)|(?:salta|cambia) (?:la |questa |il )?(?:canzone|traccia|brano)|avanti)") to Act.NEXT,
        Regex("(?:(?:metti |torna alla? )?$THE(?:canzone |traccia |brano )?precedente(?: canzone| traccia| brano)?)") to Act.PREVIOUS,
        Regex("volume|(?:apri|regola) il volume") to Act.VOLUME,
        Regex("(?:(?:$ON|$OFF) )?$THE(?:wi-?fi|wi fi|internet|dati(?: mobili)?|rete|connessione)") to Act.NET,
        Regex("(?:(?:$ON|$OFF) )?$THE(?:bluetooth|blutooth|blue tooth)") to Act.BLUETOOTH,
        Regex("(?:(?:$ON|$OFF) )?$THE(?:modalita )?aereo") to Act.PLANE,
        Regex("(?:(?:$ON|$OFF) )?(?:l')?(?:hotspot|hot spot|tethering)") to Act.HOTSPOT,
        Regex("(?:(?:$ON|$OFF) )?$THE(?:modalita )?non disturbare") to Act.DISTURB,
        Regex("(?:(?:alza|abbassa|regola|aumenta|riduci|$ON) )?$THE(?:luminosita|tema scuro|modalita scura|schermo)") to Act.SCREEN,
        Regex("(?:(?:$ON|$OFF) )?$THE(?:gps|posizione|geolocalizzazione)") to Act.PLACE,
        Regex("(?:(?:$ON|$OFF) )?$THE(?:risparmio (?:energetico|batteria|energia))") to Act.SAVER,
        Regex("(?:apri )?$THE(?:impostazioni|opzioni) (?:del )?(?:telefono|android|sistema)") to Act.PHONE,
        Regex("(?:scatta|fai|fammi) (?:una |un )?(?:foto|selfie|fotografia)") to Act.PHOTO, Regex("(?:registra|fai|gira) (?:un )?(?:video|filmato)") to Act.VIDEO,
        Regex("(?:ferma|annulla|cancella|stoppa|elimina|togli|spegni) (?:il |i |tutti i )?timer") to Act.STOP)
    private const val EON = "(?:turn on|switch on|enable|open|set)"; private const val EOFF = "(?:turn off|switch off|disable|close)"
    private val en = listOf(
        Regex("(?:turn|volume) (?:it )?up|(?:turn up|raise|increase) (?:the )?(?:volume|music|sound)|(?:turn )?(?:the )?volume up|louder") to Act.UP,
        Regex("(?:turn|volume) (?:it )?down|(?:turn down|lower|decrease|reduce) (?:the )?(?:volume|music|sound)|(?:turn )?(?:the )?volume down|quieter|softer") to Act.DOWN,
        Regex("mute(?: (?:the )?(?:volume|sound|phone|music))?") to Act.MUTE,
        Regex("(?:$EON |set (?:the )?phone to )?(?:the )?(?:vibrate|vibration|silent)(?: mode)?") to Act.VIBRATE,
        Regex("(?:$EON )(?:the )?(?:ringer|ringtone|sounds?)|$EOFF (?:the )?(?:vibrate|vibration|silent)(?: mode)?|unmute") to Act.RING,
        Regex("(?:pause|stop)(?: (?:the )?(?:music|song|video|podcast))|pause") to Act.PAUSE,
        Regex("(?:play|resume|continue|start)(?: (?:the |some )?(?:music|song|podcast))|resume|music") to Act.PLAY,
        Regex("(?:play )?(?:the )?next(?: (?:song|track))?|skip(?: (?:this |the )?(?:song|track))?") to Act.NEXT, Regex("(?:play )?(?:the )?previous(?: (?:song|track))?") to Act.PREVIOUS,
        Regex("(?:the |open the )?volume") to Act.VOLUME,
        Regex("(?:(?:$EON|$EOFF) )?(?:the )?(?:wi-?fi|wi fi|internet|mobile data|data|network)") to Act.NET, Regex("(?:(?:$EON|$EOFF) )?(?:the )?(?:bluetooth|blue tooth)") to Act.BLUETOOTH,
        Regex("(?:(?:$EON|$EOFF) )?(?:the )?(?:airplane|aeroplane|flight)(?: mode)?") to Act.PLANE, Regex("(?:(?:$EON|$EOFF) )?(?:the )?(?:hotspot|hot spot|tethering)") to Act.HOTSPOT,
        Regex("(?:(?:$EON|$EOFF) )?(?:the )?do not disturb") to Act.DISTURB, Regex("(?:(?:raise|lower|adjust|increase|reduce|turn up|turn down|$EON) )?(?:the )?(?:(?:screen )?brightness|dark mode|dark theme|display)") to Act.SCREEN,
        Regex("(?:(?:$EON|$EOFF) )?(?:the )?(?:gps|location)") to Act.PLACE, Regex("(?:(?:$EON|$EOFF) )?(?:the )?(?:battery saver|power saving)(?: mode)?") to Act.SAVER,
        Regex("(?:open )?(?:the )?(?:phone|android|system) settings") to Act.PHONE,
        Regex("(?:take|snap) (?:a |an )?(?:photo|picture|selfie)") to Act.PHOTO, Regex("(?:record|take|shoot) (?:a )?video") to Act.VIDEO,
        Regex("(?:stop|cancel|delete|clear) (?:the |my |all |all the )?timers?") to Act.STOP)

    private const val SON = "(?:activa|activar|enciende|encender|prende|pon|abre|conecta|habilita)"; private const val SOFF = "(?:desactiva|desactivar|apaga|apagar|quita|desconecta|deshabilita|cierra)"; private const val EL = "(?:el |la |los |las |mi )?"
    private const val TRACK = "(?:cancion|pista|tema)"; private const val HUSH = "(?:vibracion|vibrar|vibrador|silencio|silencioso)"
    private val es = listOf(
        Regex("(?:sube|subir|aumenta|subele)(?: (?:el |la |al |a la )?(?:volumen|musica|sonido|audio))?|volumen (?:mas alto|arriba)|mas (?:alto|fuerte|volumen)") to Act.UP,
        Regex("(?:baja|bajar|reduce|disminuye|bajale)(?: (?:el |la |al |a la )?(?:volumen|musica|sonido|audio))?|volumen (?:mas bajo|abajo)|mas bajo|menos volumen") to Act.DOWN,
        Regex("$SOFF $EL(?:volumen|sonido|audio)|(?:silencia|silenciar)(?: $EL(?:volumen|sonido|audio|telefono|movil|celular|musica))?|mudo|sin sonido|volumen (?:a |en )?cero") to Act.MUTE,
        Regex("(?:$SON |pon(?:lo)? en |pon $EL(?:telefono|movil|celular) en )?$EL(?:modo )?$HUSH") to Act.VIBRATE,
        Regex("$SON $EL(?:timbre|tono(?: de llamada)?|sonido)|(?:$SOFF|quita) $EL(?:modo )?$HUSH|modo sonido") to Act.RING,
        Regex("(?:pon en )?pausa(?: $EL(?:musica|cancion|video|podcast))?|(?:para|deten|pon en pausa) $EL(?:musica|cancion|video|podcast)") to Act.PAUSE,
        Regex("(?:pon|reproduce|reanuda|continua|sigue con) $EL(?:musica|cancion|podcast)|reproduce|reproducir|reanuda|reanudar|continua|musica") to Act.PLAY,
        Regex("(?:pon |pasa a )?$EL(?:siguiente|proxima)(?: $TRACK)?|(?:pon )?$EL$TRACK siguiente|(?:salta|cambia|pasa|cambia de)(?: la| esta| el| este)? $TRACK") to Act.NEXT,
        Regex("(?:pon |vuelve a )?$EL(?:anterior(?: $TRACK)?|$TRACK anterior)") to Act.PREVIOUS,
        Regex("(?:(?:abre|ajusta) )?(?:el )?volumen") to Act.VOLUME,
        Regex("(?:(?:$SON|$SOFF) )?$EL(?:wi-?fi|wi fi|internet|datos(?: moviles)?|red|conexion)") to Act.NET, Regex("(?:(?:$SON|$SOFF) )?$EL(?:bluetooth|blutooth|blue tooth)") to Act.BLUETOOTH,
        Regex("(?:(?:$SON|$SOFF) )?$EL(?:modo )?avion") to Act.PLANE, Regex("(?:(?:$SON|$SOFF) )?$EL(?:hotspot|hot spot|punto de acceso|zona wi-?fi)|(?:comparte|compartir) (?:internet|datos)") to Act.HOTSPOT,
        Regex("(?:(?:$SON|$SOFF) )?$EL(?:modo )?no molestar") to Act.DISTURB, Regex("(?:(?:sube|baja|ajusta|aumenta|reduce|$SON|$SOFF) )?$EL(?:brillo(?: de la pantalla)?|modo oscuro|tema oscuro|pantalla)") to Act.SCREEN,
        Regex("(?:(?:$SON|$SOFF) )?$EL(?:gps|ubicacion|localizacion)") to Act.PLACE, Regex("(?:(?:$SON|$SOFF) )?$EL(?:modo )?ahorro(?: de (?:bateria|energia))?") to Act.SAVER,
        Regex("(?:abre )?$EL(?:ajustes|configuracion|opciones) (?:del |de )?(?:telefono|movil|celular|sistema|android)") to Act.PHONE,
        Regex("(?:haz(?:me)?|hacer|toma(?:me)?|tomar|saca(?:me)?|sacar) (?:una |un )?(?:foto|selfie|fotografia)") to Act.PHOTO, Regex("(?:graba|grabar|haz|toma) (?:un )?video") to Act.VIDEO,
        Regex("(?:para|deten|cancela|cancelar|borra|elimina|quita|apaga) (?:el |los |mi |mis |todos los )?(?:temporizador(?:es)?|timers?)") to Act.STOP)

    private val nivel = Regex("(?:(?:pon|sube|baja|ajusta|cambia) )?(?:el )?volumen (?:al |a la |a |en )?(?:(\\d{1,3}) ?%?|(maximo|max|tope)|(mitad|medio)|(minimo))")
    private val mas = Regex("(?:(?:anade|agrega|suma|pon) )?(\\d{1,3}|[a-z]+(?: y [a-z]+)?) ?(?:minutos?|min)(?: mas)? (?:al|a mi|en el) (?:temporizador|timer)|(?:otros|dame) (\\d{1,3}|[a-z]+) minutos(?: mas)?")
    private val level = Regex("(?:(?:metti|imposta|set|turn) )?(?:il |the )?volume (?:al |a |to |at )?(?:(\\d{1,3}) ?%?|(massimo|max|maximum|full)|(meta|half)|(minimo|minimum))")
    private val more = Regex("(?:(?:aggiungi|add) )?(\\d{1,3}|un|a|one) ?(?:minut[oi]|minutes?|min)(?: (?:al|to the|to) ?(?:my )?timer)|(?:altri|another) (\\d{1,3}) (?:minuti|minutes)")
    private val battery = setOf("batteria", "quanta batteria ho", "quanta batteria mi resta", "quanta batteria rimane", "livello batteria", "a quanto e la batteria", "battery", "battery level", "how much battery do i have", "how much battery is left", "how much battery")

    private val bateria = setOf("bateria", "nivel de bateria", "cuanta bateria tengo", "cuanta bateria queda", "cuanta bateria me queda", "cuanta carga tengo", "cuanta carga me queda", "como esta la bateria")

    /** [s] è già senza maiuscole e accenti. */
    fun find(s0: String): Answer.Do? {
        val s = s0.trimEnd('.', '!', '?', ' '); if (s in battery) return Answer.Do(Answer.Kind.BATTERY)
        if (Brain.spanish) { if (s in bateria) return Answer.Do(Answer.Kind.BATTERY); mas.matchEntire(s)?.let { m -> BrainEs.value(m.groupValues[1] + m.groupValues[2])?.let { return act(Act.MORE, "$it") } } }
        (if (Brain.spanish) nivel else level).matchEntire(s)?.groupValues?.let { g -> val n = g[1].toIntOrNull(); if (n == null || n <= 100) return act(Act.SET, "${n ?: if (g[2].isNotEmpty()) 100 else if (g[3].isNotEmpty()) 50 else 10}") }
        more.matchEntire(s)?.groupValues?.let { g -> return act(Act.MORE, "${(g[1] + g[2]).toIntOrNull() ?: 1}") }
        return (if (Brain.english) en else if (Brain.spanish) es else it).firstOrNull { (r, _) -> r.matches(s) }?.let { act(it.second) }
    }

    private val message = Regex("^(?:(?:scrivi|manda|invia|mandare)(?: (?:un|una))?(?: (?:messaggio|sms|whatsapp))?( su whatsapp)?|messaggio|whatsapp) (?:a |ad |al |alla |all')(.+)$|^(?:(?:write|send)(?: an?)? (?:message|text|whatsapp)(?: to)?|write to|text|message|whatsapp(?: to)?)( on whatsapp)? (.+)$")
    private val event = Regex("^(?:(?:aggiungi|metti|inserisci|crea) (?:(?:al|in|nel|sul) calendario|un evento|un appuntamento|evento)|evento|(?:add|create|schedule|put) (?:to (?:my |the )?calendar|an? event|an? appointment|an? meeting)|event)[ :,]+(.+)$")
    private val mensaje = Regex("^(?:(?:(?:escribe|manda|envia)(?:le|r)?|escribir|dile)(?: (?:un|una))?(?: (?:mensaje|sms|whatsapp|wasap))?((?: por| en)(?: whatsapp| wasap))?|mensaje|whatsapp|wasap) (?:para |al |a (?:la |el )?)(.+?)( (?:por|en) (?:whatsapp|wasap))?$")
    private val evento = Regex("^(?:(?:anade|agrega|pon|crea|mete|apunta|programa) (?:(?:al|en el|en mi|a mi) calendario|(?:un )?evento|una (?=cita |reunion ))|evento[ :,])[ :,]*(.+)$|^(?:anade|agrega|pon|apunta) (.+) (?:al|en el|en mi|a mi) calendario$")
    /** Frasi con un testo dentro: qui servono le maiuscole di chi scrive. */
    fun phrase(q: String, now: LocalDateTime): Answer.Do? {
        val s = AppSearch.normalize(q.replace('’', '\'')); if (s.length != q.length) return null
        if (Brain.spanish) mensaje.find(s)?.let { m -> return Answer.Do(Answer.Kind.MESSAGE, (if (Regex("whatsapp|wasap").containsMatchIn(s.removeRange(m.groups[2]!!.range))) "wa" else "sms") + "|" + q.substring(m.groups[2]!!.range)) }
        else message.find(s)?.let { m -> val g = (m.groups[2] ?: m.groups[4])!!; if (Brain.english == (m.groups[4] != null)) return Answer.Do(Answer.Kind.MESSAGE, (if (s.substring(0, g.range.first).contains("whatsapp") || s.endsWith(" su whatsapp") || s.endsWith(" on whatsapp")) "wa" else "sms") + "|" + q.substring(g.range).replace(Regex(" (?:su|on) whatsapp$", RegexOption.IGNORE_CASE), "")) }
        (if (Brain.spanish) evento else event).find(s)?.let { m -> val t = q.substring((m.groups[1] ?: m.groups[2])!!.range)
            val r = Brain.answer((if (Brain.english) "remind me to " else if (Brain.spanish) "recuérdame " else "ricordami ") + t, now) as? Answer.Remind
            return act(Act.EVENT, if (r == null) "|" + t.replaceFirstChar { it.uppercase() } else "${r.at}|${r.text}") }
        return null
    }

    /** "anna rossi che arrivo tardi": il nome è la parte più lunga che si trova in rubrica, il resto è il messaggio. */
    fun split(rest: String, people: List<Contact>): Pair<List<Contact>, String> {
        val w = rest.trim().split(Regex("\\s+")); val call = if (Brain.english) "call " else if (Brain.spanish) "llama a " else "chiama "
        val joint = Regex(if (Brain.spanish) "^(?:(?:que|diciendo(?: que)?)\\s+|[:,]\\s*)" else "^(?:(?:che|dicendo(?: che)?|di|that|saying(?: that)?)\\s+|[:,]\\s*)", RegexOption.IGNORE_CASE)
        for (n in minOf(3, w.size) downTo 1) {
            val name = w.take(n).joinToString(" ").trimEnd(':', ',', '.'); if (AppSearch.words(name).isEmpty()) continue
            val who = Contacts.search(call + name, people); if (who.isEmpty()) continue
            return who to w.drop(n).joinToString(" ").replace(joint, "").replaceFirstChar { it.uppercase() }
        }
        return emptyList<Contact>() to ""
    }

    // ---- Fare ----

    /** Cosa è successo, da mostrare nella scheda; oppure la schermata da aprire. */
    class Out(val head: String = "", val sub: String? = null, val go: Intent? = null, val ok: Boolean = true)

    fun title(c: Context, a: Act, v: String) = when (a) { Act.SET -> c.tr(a.title, v.toInt()); Act.MORE -> c.tr(a.title, v.toInt()); else -> c.tr(a.title) }
    fun sub(a: Act, v: String, now: LocalDateTime) = if (a != Act.EVENT) null else v.substringBefore('|').let { at -> listOfNotNull(v.substringAfter('|'), if (at.isEmpty()) null else Brain.describe(LocalDateTime.parse(at), now)).joinToString(" · ") }

    fun run(c: Context, a: Act, v: String): Out {
        a.screen?.let { return Out(go = Intent(it)) }
        val am = c.getSystemService(AudioManager::class.java); val top = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        fun percent() = c.tr(R.string.o_level, (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / top.coerceAtLeast(1)).toInt())
        fun key(k: Int) { val t = SystemClock.uptimeMillis(); for (e in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) am.dispatchMediaKeyEvent(KeyEvent(t, t, e, k, 0)) }
        fun media(k: Int, s: Int): Out { key(k); return Out(c.tr(s)) }
        return try { when (a) {
            Act.UP, Act.DOWN -> { repeat((top / 8).coerceAtLeast(1)) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (a == Act.UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0) }; Out(percent()) }
            Act.SET -> { am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v.toInt() * top / 100f), 0); Out(c.tr(R.string.o_level, v.toInt())) }
            Act.MUTE -> { am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0); Out(percent()) }
            Act.VIBRATE -> { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE; Out(c.tr(R.string.o_vibrating)) }
            Act.RING -> { am.ringerMode = AudioManager.RINGER_MODE_NORMAL; Out(c.tr(R.string.o_ringing)) }
            Act.PLAY -> media(KeyEvent.KEYCODE_MEDIA_PLAY, R.string.o_playing); Act.PAUSE -> media(KeyEvent.KEYCODE_MEDIA_PAUSE, R.string.o_paused)
            Act.NEXT -> media(KeyEvent.KEYCODE_MEDIA_NEXT, R.string.o_next); Act.PREVIOUS -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS, R.string.o_previous)
            Act.EVENT -> Out(go = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, v.substringAfter('|')).apply {
                v.substringBefore('|').takeIf { it.isNotEmpty() }?.let { val at = LocalDateTime.parse(it).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, at); putExtra(CalendarContract.EXTRA_EVENT_END_TIME, at + 3_600_000) } })
            Act.STOP -> { val t = timers(c); t.forEach { Reminders.remove(c, it.id) }; if (t.isEmpty()) Out(c.tr(R.string.o_no_timer), ok = false) else Out(c.tr(R.string.o_stopped)) }
            Act.MORE -> { val t = timers(c).minByOrNull { it.at }; if (t == null) Out(c.tr(R.string.o_no_timer), ok = false) else { Reminders.plus(c, t.id, v.toInt()); Out(c.tr(R.string.o_added, v.toInt()), Brain.named(t.text)) } }
            else -> error(a)
        } } catch (e: SecurityException) {
            // Con "Non disturbare" attivo Android non lascia cambiare i suoni.
            Log.i("Pip", "Suoni bloccati", e); Out(go = Intent(Act.DISTURB.screen))
        }
    }
    private fun timers(c: Context) = Reminders.all(c).filter { it.timer && !it.fired }
}

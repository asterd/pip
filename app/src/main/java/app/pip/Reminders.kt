package app.pip

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Come avvisa: ognuno ha un canale di notifica proprio, perché Android lega lì suono e vibrazione. */
enum class Ring(val title: Int, val how: Int) {
    ALARM(R.string.ring_alarm, R.string.ring_alarm_how), SOUND(R.string.ring_sound, R.string.ring_sound_how), VIBRATE(R.string.ring_vibrate, R.string.ring_vibrate_how), SILENT(R.string.ring_silent, R.string.ring_silent_how);
    val heard get() = this == ALARM || this == SOUND
    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
        fun of(s: String?, loud: Boolean) = entries.firstOrNull { it.name == s } ?: if (loud) ALARM else SOUND
        /** L'avviso dei promemoria nuovi, se non si dice altro. */
        fun usual(c: Context) = of(prefs(c).getString("ring", null), false)
        fun usualTone(c: Context) = prefs(c).getString("tone", null).orEmpty()
        fun setUsual(c: Context, r: Ring, tone: String) = prefs(c).edit().putString("ring", r.name).putString("tone", tone).apply()
        fun name(c: Context, tone: String): String = if (tone.isEmpty()) c.tr(R.string.rem_tone_usual) else try { RingtoneManager.getRingtone(c, Uri.parse(tone))?.getTitle(c) } catch (e: RuntimeException) { null } ?: c.tr(R.string.rem_tone_usual)
    }
}

/** Ogni quanto si ripete. */
enum class Every(val title: Int, val gap: Int = 0) {
    ONCE(R.string.every_once), HOUR(R.string.every_hour, 1), HOURS2(R.string.every_2h, 2), HOURS3(R.string.every_3h, 3), HOURS4(R.string.every_4h, 4), DAY(R.string.every_day), WORKDAYS(R.string.every_workdays), WEEK(R.string.every_week), MONTH(R.string.every_month);
    /** La prima volta dopo [now], contando da [first]: così il 31 del mese resta il 31 anche dopo febbraio. */
    fun next(first: LocalDateTime, now: LocalDateTime): LocalDateTime {
        if (this == ONCE) return first
        // Ogni tot ore, ma solo di giorno: dalle 8 alle 22.
        if (gap > 0) { var n = (ChronoUnit.HOURS.between(first, now) / gap).coerceAtLeast(0); while (true) { val at = first.plusHours(n++ * gap); if (at > now && (at.hour in 8..21 || at.hour == 22 && at.minute == 0)) return at } }
        val unit = if (this == WEEK) ChronoUnit.WEEKS else if (this == MONTH) ChronoUnit.MONTHS else ChronoUnit.DAYS
        var n = unit.between(first, now).coerceAtLeast(0); while (true) { val at = first.plus(n++, unit); if (at > now && (this != WORKDAYS || at.dayOfWeek.value < 6)) return at }
    }
}

/** [start] è l'avvio di un timer, o la prima volta di un promemoria che si ripete; [late] conta i rinvii, [left] è il tempo che resta a un timer in pausa; [series] lega fra loro le volte di una ripetizione. */
data class Reminder(val id: Int, val at: Long, val text: String, val timer: Boolean, val fired: Boolean = false, val start: Long = 0, val ring: Ring = if (timer) Ring.ALARM else Ring.SOUND, val tone: String = "", val every: Every = Every.ONCE, val left: Long = 0, val series: Int = 0, val phase: Int = 0, val late: Int = 0) {
    val loud get() = ring == Ring.ALARM
    val waiting get() = !fired && left == 0L
    fun local(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
    fun rest() = if (left > 0) left else at - System.currentTimeMillis()
    /** Quando, ogni quanto e, se non è il solito suono, come. */
    fun line(c: Context, now: LocalDateTime = LocalDateTime.now()) = listOfNotNull(Brain.describe(local(), now), c.tr(every.title).takeIf { every != Every.ONCE }, c.tr(ring.title).takeIf { ring != Ring.SOUND && !fired && !timer }).joinToString(" · ")
}

/** Promemoria e timer: salvati sul telefono, svegliati da AlarmManager anche a schermo spento. */
object Reminders {
    private const val FIRE = "app.pip.FIRE"; private const val HUSH = "app.pip.HUSH"; private const val AGAIN = "app.pip.AGAIN"; const val DONE = "app.pip.DONE"; const val SNOOZE = "app.pip.SNOOZE"; const val PLUS = "app.pip.PLUS"
    const val LATER = "app.pip.LATER"; const val TOMORROW = "app.pip.TOMORROW"; const val EDIT = "app.pip.EDIT"; private const val PAUSE = "app.pip.PAUSE"; const val NEXT = "app.pip.NEXT"
    private fun prefs(c: Context) = c.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    fun all(c: Context): List<Reminder> = prefs(c).items { it.run {
        Reminder(getInt("id"), getLong("at"), getString("text"), getBoolean("timer"), getBoolean("fired"), optLong("start"), Ring.of(optString("ring"), optBoolean("loud", getBoolean("timer"))), optString("tone"), Every.entries.firstOrNull { e -> e.name == optString("every") } ?: Every.ONCE, optLong("left"), optInt("series"), optInt("phase"), optInt("late")) } }.sortedBy { it.at }
    fun find(c: Context, id: Int) = all(c).firstOrNull { it.id == id }

    private fun save(c: Context, l: List<Reminder>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("at", it.at).put("text", it.text).put("timer", it.timer).put("fired", it.fired).put("start", it.start).put("ring", it.ring.name).put("tone", it.tone).put("every", it.every.name).put("left", it.left).put("series", it.series).put("phase", it.phase).put("late", it.late)) }
        // commit: subito dopo il processo potrebbe essere chiuso.
        prefs(c).edit().putString("items", a.toString()).putString("zone", ZoneId.systemDefault().id).commit()
        PipService.timersChanged(); Widget.refresh(c)
    }

    // ---- Concentrazione ----

    /** Un periodo di concentrazione, o la pausa che lo segue: sono timer che sanno cosa proporre dopo. */
    fun focus(c: Context, minutes: Int, rest: Boolean = false): Reminder {
        all(c).filter { it.phase > 0 }.forEach { remove(c, it.id); PipService.dismissAlert(it.id) }
        val now = System.currentTimeMillis(); if (!rest) prefs(c).edit().putInt("focus", minutes).apply()
        return Reminder(number(c), now + minutes * 60_000L, c.tr(if (rest) R.string.focus_rest else R.string.focus), true, start = now, ring = if (rest) Ring.ALARM else Ring.SOUND, phase = if (rest) 2 else 1).also { save(c, all(c) + it); schedule(c, it) }
    }
    /** Dopo la concentrazione la pausa, dopo la pausa un altro giro. */
    fun after(c: Context, id: Int) { val r = find(c, id) ?: return; remove(c, id); val n = prefs(c).getInt("focus", 25); focus(c, if (r.phase == 1) rest(n) else n, r.phase == 1) }
    private fun rest(n: Int) = if (n >= 45) 10 else 5
    fun next(c: Context, r: Reminder) = prefs(c).getInt("focus", 25).let { if (r.phase == 1) c.tr(R.string.focus_pause, rest(it)) else c.tr(R.string.focus_go, it) }
    /** Quanti periodi portati a termine oggi. */
    fun focused(c: Context) = prefs(c).let { if (it.getLong("focusDay", 0) == java.time.LocalDate.now().toEpochDay()) it.getInt("focused", 0) else 0 }

    private fun number(c: Context): Int { val id = prefs(c).getInt("next", 100); prefs(c).edit().putInt("next", id + 1).apply(); return id }
    /** Senza [ring] le sveglie e i timer suonano, gli altri usano l'avviso scelto nelle impostazioni. */
    fun add(c: Context, at: Long, text: String, timer: Boolean, loud: Boolean = timer, ring: Ring? = null, tone: String = "", every: Every = Every.ONCE, late: Int = 0): Reminder {
        val id = number(c); val how = ring ?: if (loud) Ring.ALARM else Ring.usual(c); val sound = if (ring == null && !loud) Ring.usualTone(c) else tone
        return Reminder(id, at, text, timer, false, if (timer) System.currentTimeMillis() else at, how, sound, every, series = if (every == Every.ONCE) 0 else id, late = late).also { save(c, all(c) + it); schedule(c, it) }
    }
    /** Un promemoria che vale adesso: compare subito, e si può posticipare come gli altri. */
    fun now(c: Context, text: String) = fire(c, add(c, System.currentTimeMillis(), text, false).id)
    /** Cambia un promemoria senza toccarne il posto: la sveglia di prima viene sostituita. */
    fun update(c: Context, r: Reminder) {
        if (find(c, r.id) == null) return; quiet(c, r.id)
        save(c, all(c).map { if (it.id == r.id) r else it }); if (!r.fired) schedule(c, r)
    }
    /** Durata di un timer in minuti, almeno uno. */
    fun length(r: Reminder) = ((r.at - r.start + 30_000) / 60_000).toInt().coerceAtLeast(1)
    /** Ferma un timer, o lo fa ripartire da dov'era. */
    fun pause(c: Context, id: Int) {
        val r = find(c, id)?.takeIf { it.timer && !it.fired } ?: return; val now = System.currentTimeMillis()
        if (r.left > 0) update(c, r.copy(at = now + r.left, start = r.start + now + r.left - r.at, left = 0)) else if (r.at > now) update(c, r.copy(left = r.at - now))
    }
    fun restore(c: Context, r: Reminder) { save(c, all(c) + r); if (!r.fired) schedule(c, r) }
    fun remove(c: Context, id: Int) {
        save(c, all(c).filter { it.id != id }); quiet(c, id)
    }
    private fun quiet(c: Context, id: Int) {
        c.getSystemService(AlarmManager::class.java).run { cancel(intent(c, FIRE, id)); cancel(intent(c, HUSH, id)); cancel(intent(c, AGAIN, id)) }; prefs(c).edit().remove("again$id").apply()
        c.getSystemService(NotificationManager::class.java).cancel(id)
    }
    /** Lo ripropone più tardi; con [minutes] a zero, domani alla stessa ora. */
    fun snooze(c: Context, id: Int, minutes: Int = 10) {
        val r = find(c, id) ?: return; remove(c, id); val now = System.currentTimeMillis()
        add(c, if (minutes > 0) now + minutes * 60_000L else Every.DAY.next(r.local(), LocalDateTime.now()).let { if (it.toLocalDate() == LocalDateTime.now().toLocalDate()) it.plusDays(1) else it }.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), r.text, r.timer && minutes > 0, ring = r.ring, tone = r.tone, late = r.late + 1)
    }
    /** Minuti in più a un timer in corso. */
    fun plus(c: Context, id: Int, minutes: Int = 1) {
        val r = find(c, id)?.takeIf { !it.fired } ?: return; val n = r.copy(at = r.at + minutes * 60_000L, left = if (r.left > 0) r.left + minutes * 60_000L else 0)
        save(c, all(c).map { if (it.id == id) n else it }); schedule(c, n)
    }
    /** In viaggio "alle 9" resta alle 9 di dove si è; i timer e quello che manca meno di un'ora contano il tempo che passa e non cambiano. */
    fun moved(c: Context, now: Long = System.currentTimeMillis()) {
        val to = ZoneId.systemDefault(); val from = try { ZoneId.of(prefs(c).getString("zone", null) ?: to.id) } catch (e: java.time.DateTimeException) { to }
        if (from != to) { fun shift(ms: Long) = Instant.ofEpochMilli(ms).atZone(from).toLocalDateTime().atZone(to).toInstant().toEpochMilli()
            save(c, all(c).map { r -> if (r.timer || r.fired || r.at - now < 3_600_000) r else r.copy(at = shift(r.at), start = shift(r.start)) }) }
        rescheduleAll(c)
    }
    fun rescheduleAll(c: Context) = all(c).filter { !it.fired }.forEach { schedule(c, it) }

    private fun intent(c: Context, action: String, id: Int) = PendingIntent.getBroadcast(c, id,
        Intent(c, ReminderReceiver::class.java).setAction(action).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun schedule(c: Context, r: Reminder) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (r.timer) running(c, r)
        if (r.left > 0) return
        // Timer e sveglie usano la sveglia di sistema: puntuale anche col telefono in riposo profondo.
        if ((r.loud || r.timer) && am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(r.at, panel(c)), intent(c, FIRE, r.id))
        else if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, intent(c, FIRE, r.id))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, intent(c, FIRE, r.id))
    }

    private fun panel(c: Context) = PendingIntent.getActivity(c, 2, Intent(c, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
    private fun action(c: Context, s: String, a: String, id: Int) = Notification.Action.Builder(null, s, intent(c, a, id)).build()

    /** Conto alla rovescia nelle notifiche: i secondi li disegna il sistema, senza consumo per Pip. */
    private fun running(c: Context, r: Reminder) {
        if (!canNotify(c) || r.rest() <= 0) return; val still = r.left > 0
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("running", c.tr(R.string.ch_running), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        nm.notify(r.id, Notification.Builder(c, "running").setSmallIcon(R.drawable.ic_stat).setContentTitle(r.text).setContentText(if (still) c.tr(R.string.rem_paused_at, Brain.left(r.left)) else c.tr(R.string.time_left))
            .setWhen(r.at).setShowWhen(!still).setUsesChronometer(!still).setChronometerCountDown(!still).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(panel(c)).addAction(action(c, c.tr(R.string.plus_minute), PLUS, r.id)).addAction(action(c, c.tr(if (still) R.string.rem_resume else R.string.pause), PAUSE, r.id)).addAction(action(c, c.tr(R.string.cancel), DONE, r.id)).build())
    }

    fun canNotify(c: Context) = (android.os.Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) && c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun fire(c: Context, id: Int) {
        val r = find(c, id) ?: return
        // In pausa, o spostato più avanti mentre l'avviso stava già arrivando.
        if (!r.waiting) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (r.every != Every.ONCE) {
            // La volta di adesso diventa un avviso a sé, quella dopo è già in calendario. Di una serie ne resta aperta una sola.
            all(c).filter { it.fired && it.series == r.series }.forEach { remove(c, it.id); PipService.dismissAlert(it.id) }
            val first = LocalDateTime.ofInstant(Instant.ofEpochMilli(r.start), ZoneId.systemDefault()); val now = maxOf(LocalDateTime.now(), r.local())
            val n = r.copy(id = number(c), at = r.every.next(first, now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
            save(c, all(c).map { if (it.id == id) it.copy(fired = true, every = Every.ONCE) else it } + n); schedule(c, n)
        } else save(c, all(c).map { if (it.id == id) it.copy(fired = true) else it })
        if (r.phase == 1) prefs(c).edit().putInt("focused", focused(c) + 1).putLong("focusDay", java.time.LocalDate.now().toEpochDay()).apply()
        alert(c, r)
        // Se Pip è attivo sbuca anche di persona.
        if (Guard.wanted(c)) Guard.start(c, Intent(c, PipService::class.java).setAction(PipService.ALERT).putExtra("id", id))
    }
    fun sub(c: Context, r: Reminder) = when { r.phase == 1 -> c.tr(R.string.focus_end, focused(c)); r.phase == 2 -> c.tr(R.string.focus_rest_end); r.timer -> c.tr(R.string.time_up); else -> c.tr(R.string.reminder) }
    private fun exact(c: Context, at: Long, i: PendingIntent) = c.getSystemService(AlarmManager::class.java).let { if (it.canScheduleExactAlarms()) it.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, i) else it.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, i) }

    private fun alert(c: Context, r: Reminder) {
        val id = r.id; val nm = c.getSystemService(NotificationManager::class.java); val channel = channel(c, nm, r)
        if (canNotify(c)) nm.notify(id, Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(r.text).setContentText(sub(c, r)).setCategory(if (r.loud) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
            .setContentIntent(panel(c)).setAutoCancel(true).apply { if (r.phase > 0) addAction(action(c, next(c, r), NEXT, id)) }.addAction(action(c, c.tr(R.string.done), DONE, id)).apply { if (r.phase == 0) addAction(action(c, c.tr(R.string.snooze), SNOOZE, id)).addAction(action(c, c.tr(R.string.rem_hour), LATER, id)) }.build().apply {
                // Timer e sveglie suonano finché non rispondi, al massimo un minuto.
                if (r.loud) flags = flags or Notification.FLAG_INSISTENT
            })
        if (r.loud) exact(c, System.currentTimeMillis() + 60_000, intent(c, HUSH, id))
    }

    /** Il canale giusto per [r]. Quelli con un suono scelto nascono quando servono e spariscono quando nessun promemoria li usa più. */
    private fun channel(c: Context, nm: NotificationManager, r: Reminder): String {
        fun make(id: String, name: String, sound: Uri?) = nm.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(r.ring != Ring.SILENT)
            setSound(sound, if (sound == null) null else AudioAttributes.Builder().setUsage(if (r.loud) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        })
        val used = all(c).filter { it.tone.isNotEmpty() }.map { own(it) }.toSet(); nm.notificationChannels.filter { it.id.startsWith("tone") && it.id !in used }.forEach { nm.deleteNotificationChannel(it.id) }
        // Un suono cancellato dal telefono o non più leggibile non deve far perdere l'avviso: si usa quello solito.
        if (r.ring.heard && r.tone.isNotEmpty()) try { make(own(r), c.tr(r.ring.title) + ": " + Ring.name(c, r.tone), Uri.parse(r.tone)); return own(r) } catch (e: RuntimeException) { Log.w("Pip", "Suono non disponibile", e) }
        return when (r.ring) {
            Ring.ALARM -> "timers".also { make(it, c.tr(R.string.ch_timers), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)) }
            Ring.SOUND -> "reminders".also { make(it, c.tr(R.string.ch_reminders), Settings.System.DEFAULT_NOTIFICATION_URI) }
            Ring.VIBRATE -> "vibrate".also { make(it, c.tr(R.string.ch_vibrate), null) }
            Ring.SILENT -> "silent".also { make(it, c.tr(R.string.ch_silent), null) }
        }
    }
    private fun own(r: Reminder) = "tone-" + r.ring.name + "-" + Integer.toHexString(r.tone.hashCode())

    /** Dopo un minuto smette di suonare, ma l'avviso resta. */
    private fun hush(c: Context, id: Int) {
        val r = find(c, id)?.takeIf { it.fired } ?: return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.activeNotifications.none { it.id == id }) return
        // Aggiornare l'avviso non ferma la suoneria: va tolto, e rimesso su un canale muto.
        nm.cancel(id); val times = prefs(c).getInt("again$id", 0)
        nm.notify(id, Notification.Builder(c, channel(c, nm, r.copy(ring = Ring.SILENT, tone = ""))).setSmallIcon(R.drawable.ic_stat).setContentTitle(r.text).setContentText(if (r.timer) c.tr(R.string.time_up) else c.tr(R.string.rang))
            .setAutoCancel(true).setContentIntent(panel(c)).addAction(action(c, c.tr(R.string.done), DONE, id)).addAction(action(c, c.tr(R.string.snooze), SNOOZE, id)).build())
        // Una sveglia senza risposta riprova altre due volte, a cinque minuti di distanza.
        if (!r.timer && times < 2) { prefs(c).edit().putInt("again$id", times + 1).apply(); exact(c, System.currentTimeMillis() + 5 * 60_000, intent(c, AGAIN, id)) }
    }

    fun handle(c: Context, i: Intent) {
        val id = i.getIntExtra("id", -1)
        when (i.action) {
            FIRE -> fire(c, id)
            PLUS -> plus(c, id)
            HUSH -> hush(c, id)
            AGAIN -> { val nm = c.getSystemService(NotificationManager::class.java); if (nm.activeNotifications.any { it.id == id }) find(c, id)?.takeIf { it.fired }?.let { nm.cancel(id); alert(c, it) } }
            NEXT -> { after(c, id); PipService.dismissAlert(id) }
            DONE -> { if (find(c, id)?.fired == true) Bond.gain(c, Bond.Gain.DONE); remove(c, id); PipService.dismissAlert(id) }
            SNOOZE -> { snooze(c, id); PipService.dismissAlert(id) }
            LATER -> { snooze(c, id, 60); PipService.dismissAlert(id) }
            PAUSE -> pause(c, id)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Reminders.handle(c, i)
}

/** Pip che sbuca in basso per avvisarti. */
class AlertView(ctx: Context, val reminder: Reminder, private val act: (String) -> Unit) : FrameLayout(ctx) {
    val pip = PipView(ctx)
    init {
        val p = Palette(ctx); val match = ViewGroup.LayoutParams.MATCH_PARENT; val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; background = round(p.card, dp(28f)); setPadding(dp(20), dp(28), dp(20), dp(16))
            addView(ctx.label(Reminders.sub(ctx, reminder), 14f, p.muted, true))
            addView(ctx.label(reminder.text, 20f, p.text, true).apply { maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(dp(2f), 1f) }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
            addView(LinearLayout(ctx).apply {
                fun button(s: String, a: String, main: Boolean) = addView(ctx.label(s, 16f, if (main) 0xFF1B1310.toInt() else p.text, true).apply {
                    gravity = Gravity.CENTER; minimumHeight = dp(50); background = tappable(0x33000000, dp(18f), round(if (main) ACCENT else p.field, dp(18f)))
                    setOnClickListener { performHapticFeedback(HapticFeedbackConstants.CONFIRM); act(a) }
                }, LinearLayout.LayoutParams(0, wrap, 1f).apply { if (!main) marginEnd = dp(8) })
                if (reminder.phase > 0) { button(ctx.tr(R.string.done), Reminders.DONE, false); button(Reminders.next(ctx, reminder), Reminders.NEXT, true) } else { button(ctx.tr(R.string.snooze), Reminders.SNOOZE, false); button(ctx.tr(R.string.done), Reminders.DONE, true) }
            }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(18) })
            if (reminder.phase == 0) addView(LinearLayout(ctx).apply {
                for ((s, a) in listOfNotNull(R.string.rem_hour to Reminders.LATER, (R.string.rem_tomorrow to Reminders.TOMORROW).takeIf { !reminder.timer }, R.string.edit to Reminders.EDIT)) addView(ctx.label(ctx.tr(s), 15f, p.accentText, true).apply {
                    gravity = Gravity.CENTER; minimumHeight = dp(48); background = tappable(p.ripple, dp(16f)); setOnClickListener { performHapticFeedback(HapticFeedbackConstants.CONFIRM); act(a) }
                }, LinearLayout.LayoutParams(0, wrap, 1f))
            }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        }
        addView(card, LayoutParams(match, wrap).apply { topMargin = dp(120) - dp(17) })
        addView(pip, LayoutParams(dp(128), dp(120), Gravity.TOP or Gravity.START).apply { marginStart = dp(16) })
        clipChildren = false
        pip.setOnClickListener { pip.cuddle() }
        pip.wave()
    }
    private fun dp(v: Int) = context.dp(v)
    private fun dp(v: Float) = context.dp(v)
}

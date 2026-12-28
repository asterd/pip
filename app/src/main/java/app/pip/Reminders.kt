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

data class Reminder(val id: Int, val at: Long, val text: String, val timer: Boolean, val fired: Boolean = false, val start: Long = 0, val loud: Boolean = timer) {
    fun local(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault())
}

/** Promemoria e timer: salvati sul telefono, svegliati da AlarmManager anche a schermo spento. */
object Reminders {
    private const val FIRE = "app.pip.FIRE"; private const val HUSH = "app.pip.HUSH"; const val DONE = "app.pip.DONE"; const val SNOOZE = "app.pip.SNOOZE"; const val PLUS = "app.pip.PLUS"
    private fun prefs(c: Context) = c.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    fun all(c: Context): List<Reminder> = prefs(c).items { it.run {
        Reminder(getInt("id"), getLong("at"), getString("text"), getBoolean("timer"), getBoolean("fired"), optLong("start"), optBoolean("loud", getBoolean("timer"))) } }.sortedBy { it.at }
    fun find(c: Context, id: Int) = all(c).firstOrNull { it.id == id }

    private fun save(c: Context, l: List<Reminder>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("at", it.at).put("text", it.text).put("timer", it.timer).put("fired", it.fired).put("start", it.start).put("loud", it.loud)) }
        // commit: subito dopo il processo potrebbe essere chiuso.
        prefs(c).edit().putString("items", a.toString()).commit()
        PipService.timersChanged()
    }

    fun add(c: Context, at: Long, text: String, timer: Boolean, loud: Boolean = timer): Reminder {
        val id = prefs(c).getInt("next", 100); prefs(c).edit().putInt("next", id + 1).apply()
        return Reminder(id, at, text, timer, false, System.currentTimeMillis(), loud).also { save(c, all(c) + it); schedule(c, it) }
    }
    fun restore(c: Context, r: Reminder) { save(c, all(c) + r); if (!r.fired) schedule(c, r) }
    fun remove(c: Context, id: Int) {
        save(c, all(c).filter { it.id != id })
        c.getSystemService(AlarmManager::class.java).run { cancel(intent(c, FIRE, id)); cancel(intent(c, HUSH, id)) }
        c.getSystemService(NotificationManager::class.java).cancel(id)
    }
    fun snooze(c: Context, id: Int) { val r = find(c, id) ?: return; remove(c, id); add(c, System.currentTimeMillis() + 600_000, r.text, r.timer, r.loud) }
    /** Minuti in più a un timer in corso. */
    fun plus(c: Context, id: Int, minutes: Int = 1) {
        val r = find(c, id)?.takeIf { !it.fired } ?: return; val n = r.copy(at = r.at + minutes * 60_000L)
        save(c, all(c).map { if (it.id == id) n else it }); schedule(c, n)
    }
    fun rescheduleAll(c: Context) = all(c).filter { !it.fired }.forEach { schedule(c, it) }

    private fun intent(c: Context, action: String, id: Int) = PendingIntent.getBroadcast(c, id,
        Intent(c, ReminderReceiver::class.java).setAction(action).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun schedule(c: Context, r: Reminder) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (r.timer) running(c, r)
        // Timer e sveglie usano la sveglia di sistema: puntuale anche col telefono in riposo profondo.
        if (r.loud && am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(r.at, panel(c)), intent(c, FIRE, r.id))
        else if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, intent(c, FIRE, r.id))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, intent(c, FIRE, r.id))
    }

    private fun panel(c: Context) = PendingIntent.getActivity(c, 2, Intent(c, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
    private fun action(c: Context, s: String, a: String, id: Int) = Notification.Action.Builder(null, s, intent(c, a, id)).build()

    /** Conto alla rovescia nelle notifiche: i secondi li disegna il sistema, senza consumo per Pip. */
    private fun running(c: Context, r: Reminder) {
        if (!canNotify(c) || r.at <= System.currentTimeMillis()) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("running", c.tr(R.string.ch_running), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        nm.notify(r.id, Notification.Builder(c, "running").setSmallIcon(R.drawable.ic_stat).setContentTitle(r.text).setContentText(c.tr(R.string.time_left))
            .setWhen(r.at).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(panel(c)).addAction(action(c, c.tr(R.string.plus_minute), PLUS, r.id)).addAction(action(c, c.tr(R.string.cancel), DONE, r.id)).build())
    }

    fun canNotify(c: Context) = android.os.Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun fire(c: Context, id: Int) {
        val r = find(c, id) ?: return
        if (r.fired) return
        save(c, all(c).map { if (it.id == id) it.copy(fired = true) else it })
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("reminders", c.tr(R.string.ch_reminders), NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        nm.createNotificationChannel(NotificationChannel("timers", c.tr(R.string.ch_timers), NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        })
        if (canNotify(c)) nm.notify(id, Notification.Builder(c, if (r.loud) "timers" else "reminders").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(r.text).setContentText(if (r.timer) c.tr(R.string.time_up) else c.tr(R.string.reminder)).setCategory(if (r.loud) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
            .setContentIntent(panel(c)).setAutoCancel(true).addAction(action(c, c.tr(R.string.done), DONE, id)).addAction(action(c, c.tr(R.string.snooze), SNOOZE, id)).build().apply {
                // Timer e sveglie suonano finché non rispondi, al massimo un minuto.
                if (r.loud) flags = flags or Notification.FLAG_INSISTENT
            })
        if (r.loud) c.getSystemService(AlarmManager::class.java).let { if (it.canScheduleExactAlarms()) it.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000, intent(c, HUSH, id)) }
        // Se Pip è attivo sbuca anche di persona.
        if (Guard.wanted(c)) Guard.start(c, Intent(c, PipService::class.java).setAction(PipService.ALERT).putExtra("id", id))
    }

    /** Dopo un minuto smette di suonare, ma l'avviso resta. */
    private fun hush(c: Context, id: Int) {
        val r = find(c, id)?.takeIf { it.fired } ?: return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.activeNotifications.none { it.id == id }) return
        nm.notify(id, Notification.Builder(c, "timers").setSmallIcon(R.drawable.ic_stat).setContentTitle(r.text).setContentText(if (r.timer) c.tr(R.string.time_up) else c.tr(R.string.rang))
            .setOnlyAlertOnce(true).setAutoCancel(true).setContentIntent(panel(c)).addAction(action(c, c.tr(R.string.done), DONE, id)).addAction(action(c, c.tr(R.string.snooze), SNOOZE, id)).build())
    }

    fun handle(c: Context, i: Intent) {
        val id = i.getIntExtra("id", -1)
        when (i.action) {
            FIRE -> fire(c, id)
            PLUS -> plus(c, id)
            HUSH -> hush(c, id)
            DONE -> { remove(c, id); PipService.dismissAlert(id) }
            SNOOZE -> { snooze(c, id); PipService.dismissAlert(id) }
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
            addView(ctx.label(if (reminder.timer) ctx.tr(R.string.time_up) else ctx.tr(R.string.reminder), 14f, p.muted, true))
            addView(ctx.label(reminder.text, 20f, p.text, true).apply { maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(dp(2f), 1f) }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
            addView(LinearLayout(ctx).apply {
                fun button(s: String, a: String, main: Boolean) = addView(ctx.label(s, 16f, if (main) 0xFF1B1310.toInt() else p.text, true).apply {
                    gravity = Gravity.CENTER; minimumHeight = dp(50); background = tappable(0x33000000, dp(18f), round(if (main) ACCENT else p.field, dp(18f)))
                    setOnClickListener { performHapticFeedback(HapticFeedbackConstants.CONFIRM); act(a) }
                }, LinearLayout.LayoutParams(0, wrap, 1f).apply { if (!main) marginEnd = dp(8) })
                button(ctx.tr(R.string.snooze), Reminders.SNOOZE, false); button(ctx.tr(R.string.done), Reminders.DONE, true)
            }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(18) })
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

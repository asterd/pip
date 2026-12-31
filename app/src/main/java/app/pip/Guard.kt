package app.pip

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.ApplicationExitInfo
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Log

/**
 * Tiene Pip acceso. Android può chiudere qualunque app: qui si ricorda che Pip deve esserci,
 * lo si fa ripartire e si conserva il motivo dell'ultima chiusura.
 */
object Guard {
    private const val EVERY = 5 * 60_000L
    private const val NOTICE = 2
    private const val STACK = "stack"
    private const val LONG = 2 * 60_000L; private const val DAY = 24 * 3_600_000L
    private fun prefs(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE)

    fun wanted(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE).getBoolean("on", false) && Settings.canDrawOverlays(c)

    /** Da sfondo Android può rifiutare l'avvio: non è un errore, si riprova più tardi. */
    fun start(c: Context, i: Intent = Intent(c, PipService::class.java)): Boolean = try {
        c.startForegroundService(i); true
    } catch (e: IllegalStateException) { Log.w("Pip", "Avvio rimandato", e); false }

    private fun check(c: Context) = PendingIntent.getBroadcast(c, 0, Intent(c, GuardReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)

    /** Controllo periodico che non sveglia il telefono: se dorme, aspetta che si riaccenda. */
    fun watch(c: Context, wait: Long = EVERY) {
        val am = c.getSystemService(AlarmManager::class.java); val at = SystemClock.elapsedRealtime() + wait
        // La sveglia esatta è una di quelle da cui Android permette di riavviare il servizio.
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, at, check(c))
        else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, at, check(c))
    }
    fun rest(c: Context) = c.getSystemService(AlarmManager::class.java).cancel(check(c))

    fun ensure(c: Context) {
        if (!wanted(c)) return rest(c)
        watch(c)
        if (PipService.running) PipService.heal() else start(c)
        tell(c)
    }

    /** "Limitata" nelle impostazioni del telefono: Android toglie a Pip il primo piano senza dirlo. */
    fun restricted(c: Context) = c.getSystemService(ActivityManager::class.java).isBackgroundRestricted

    /** Avvisi facoltativi: le stesse informazioni sono sempre nelle impostazioni di Pip. */
    fun warns(c: Context) = prefs(c).getBoolean("warn", false)
    fun setWarns(c: Context, on: Boolean) { prefs(c).edit().putBoolean("warn", on).apply(); if (!on) c.getSystemService(NotificationManager::class.java).cancel(NOTICE) }
    /** La notifica fissa è obbligatoria per restare attivi, ma si può nascondere: allora Android non la mostra e Pip continua. */
    fun hidden(c: Context) = c.getSystemService(NotificationManager::class.java).getNotificationChannel(PipService.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE

    /** Avvisa quando il telefono limita Pip o lo ha tenuto chiuso a lungo: al massimo una volta al giorno. */
    private fun tell(c: Context) {
        if (!warns(c)) return
        val p = prefs(c); val now = System.currentTimeMillis(); val nm = c.getSystemService(NotificationManager::class.java)
        val exit = exits(c).firstOrNull()?.takeIf { it.timestamp > p.getLong("seen", 0) }
        if (exit != null) p.edit().putLong("seen", exit.timestamp).apply()
        val text = when {
            restricted(c) -> c.tr(R.string.limited_why)
            exit != null && now - exit.timestamp < DAY && (gap(c, exit.timestamp) ?: (now - exit.timestamp)) >= LONG -> c.tr(R.string.stop_line, time(c, exit.timestamp), c.tr(why(exit)!!)) + (maker()?.takeIf { saver(exit) }?.let { "\n" + c.tr(it.how) } ?: "")
            else -> { if (p.getBoolean("limited", false)) { nm.cancel(NOTICE); p.edit().remove("limited").apply() }; return }
        }
        val key = if (restricted(c)) "toldLimit" else "told"
        if (now - p.getLong(key, 0) < DAY || !Reminders.canNotify(c)) return
        p.edit().putLong(key, now).putBoolean("limited", restricted(c)).apply()
        nm.createNotificationChannel(NotificationChannel("guard", c.tr(R.string.ch_guard), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        nm.notify(NOTICE, Notification.Builder(c, "guard").setSmallIcon(R.drawable.ic_stat).setContentTitle(c.tr(if (restricted(c)) R.string.limited else R.string.was_closed)).setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, 4, Intent(c, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).build())
    }

    // ---- Risparmio energetico dei produttori ----

    /** Molti telefoni hanno un proprio elenco di app da chiudere, oltre a quello di Android. */
    class Maker(val how: Int, vararg val screens: String)
    fun maker(name: String = Build.MANUFACTURER): Maker? = when (name.lowercase()) {
        // Elenco separato da "Senza restrizioni": da solo quel permesso non basta.
        "motorola" -> Maker(R.string.maker_motorola)
        "samsung" -> Maker(R.string.maker_samsung, "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity", "com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity")
        "xiaomi", "redmi", "poco" -> Maker(R.string.maker_auto, "com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity")
        "oppo", "realme", "oneplus" -> Maker(R.string.maker_auto, "com.coloros.safecenter/com.coloros.safecenter.startupapp.StartupAppListActivity", "com.oneplus.security/com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")
        "vivo", "iqoo" -> Maker(R.string.maker_auto, "com.vivo.permissionmanager/com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
        "huawei" -> Maker(R.string.maker_auto, "com.huawei.systemmanager/com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
        "honor" -> Maker(R.string.maker_auto, "com.hihonor.systemmanager/com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
        else -> null
    }

    fun unrestricted(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    // ---- Perché si è chiuso ----

    /** Conserva solo il tipo di errore e i punti del codice: mai i messaggi, che potrebbero contenere testo scritto dall'utente. */
    fun record(c: Context) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val p = prefs(c); val now = System.currentTimeMillis(); val again = now - p.getLong("crash", 0) < 60_000
                p.edit().putString(STACK, describe(e)).putLong("crash", now).commit()
                // Torna subito; se però l'errore si ripete, aspetta il controllo normale invece di insistere.
                if (wanted(c)) watch(c, if (again) EVERY else 2_000)
            } catch (x: Exception) { Log.w("Pip", "Errore non salvato", x) }
            before?.uncaughtException(t, e)
        }
    }
    fun describe(e: Throwable) = generateSequence(e) { it.cause }.take(4).joinToString("\n") { x -> x.javaClass.name + x.stackTrace.take(14).joinToString("") { "\n  $it" } }

    private fun exits(c: Context): List<ApplicationExitInfo> = try {
        c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 10).filter { why(it) != null }
    } catch (e: RuntimeException) { emptyList() }

    /** Chiusura voluta dal risparmio energetico del produttore: l'ordine colpisce tutta l'app, anche se in primo piano. */
    private fun saver(e: ApplicationExitInfo) = e.reason == ApplicationExitInfo.REASON_OTHER && "KILL UID" in e.description.orEmpty()
    fun why(e: ApplicationExitInfo) = if (saver(e)) R.string.stop_saver else why(e.reason)
    /** Quante volte negli ultimi due giorni. */
    fun saved(c: Context) = exits(c).count { saver(it) && System.currentTimeMillis() - it.timestamp < 2 * DAY }

    /** Aggiornamenti e cambi di permesso non sono interruzioni da segnalare. */
    fun why(reason: Int): Int? = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> R.string.stop_memory
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> R.string.stop_error
        ApplicationExitInfo.REASON_ANR -> R.string.stop_stuck
        ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> R.string.stop_user
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE, ApplicationExitInfo.REASON_SIGNALED, ApplicationExitInfo.REASON_FREEZER, ApplicationExitInfo.REASON_OTHER -> R.string.stop_system
        else -> null
    }

    /** Ricorda gli ultimi avvii, per sapere quanto Pip è rimasto spento dopo ogni chiusura. */
    fun born(c: Context, at: Long = System.currentTimeMillis()) { prefs(c).edit().putString("born", (births(c) + at).takeLast(20).joinToString(",")).apply() }
    private fun births(c: Context) = prefs(c).getString("born", null).orEmpty().split(",").mapNotNull { it.toLongOrNull() }
    /** Millisecondi fino al ritorno; null se non si sa, perché non è ancora tornato o la chiusura è troppo vecchia. */
    fun gap(c: Context, exit: Long): Long? = births(c).let { b -> if (b.none { it <= exit }) null else b.firstOrNull { it > exit }?.minus(exit) }

    private fun time(c: Context, at: Long) = DateUtils.formatDateTime(c, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
    fun last(c: Context): String? = exits(c).firstOrNull()?.let { c.tr(R.string.stop_line, time(c, it.timestamp), c.tr(why(it)!!)) }

    fun report(c: Context): String = buildString {
        append("Pip ${c.packageManager.getPackageInfo(c.packageName, 0).versionName} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n")
        append("battery unrestricted: ${unrestricted(c)} · restricted: ${restricted(c)} · running: ${PipService.running}\n")
        exits(c).forEach { append("${time(c, it.timestamp)} · reason ${it.reason} · importance ${it.importance} · status ${it.status} · ${it.pss / 1024} MB · ${it.description.orEmpty().take(120)} · back after ${gap(c, it.timestamp)?.let { g -> "${g / 1000} s" } ?: "?"}\n") }
        prefs(c).getString(STACK, null)?.let { append("\n$it\n") }
    }
}

class GuardReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Guard.ensure(c)
}

/** Dopo un riavvio del telefono, un aggiornamento di Pip o un cambio d'ora o di fuso. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED)) return
        Reminders.moved(c)
        Guard.ensure(c)
    }
}

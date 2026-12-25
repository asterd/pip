package app.pip

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.ApplicationExitInfo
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
    private const val EVERY = 15 * 60_000L
    private const val STACK = "stack"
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
    }

    fun unrestricted(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    // ---- Perché si è chiuso ----

    /** Conserva solo il tipo di errore e i punti del codice: mai i messaggi, che potrebbero contenere testo scritto dall'utente. */
    fun record(c: Context) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { prefs(c).edit().putString(STACK, describe(e)).commit() } catch (x: Exception) { Log.w("Pip", "Errore non salvato", x) }
            before?.uncaughtException(t, e)
        }
    }
    fun describe(e: Throwable) = generateSequence(e) { it.cause }.take(4).joinToString("\n") { x -> x.javaClass.name + x.stackTrace.take(14).joinToString("") { "\n  $it" } }

    private fun exits(c: Context): List<ApplicationExitInfo> = try {
        c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 10).filter { why(it.reason) != null }
    } catch (e: RuntimeException) { emptyList() }

    /** Aggiornamenti e cambi di permesso non sono interruzioni da segnalare. */
    fun why(reason: Int): Int? = when (reason) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> R.string.stop_memory
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> R.string.stop_error
        ApplicationExitInfo.REASON_ANR -> R.string.stop_stuck
        ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> R.string.stop_user
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE, ApplicationExitInfo.REASON_SIGNALED, ApplicationExitInfo.REASON_OTHER -> R.string.stop_system
        else -> null
    }

    private fun time(c: Context, at: Long) = DateUtils.formatDateTime(c, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
    fun last(c: Context): String? = exits(c).firstOrNull()?.let { c.tr(R.string.stop_line, time(c, it.timestamp), c.tr(why(it.reason)!!)) }

    fun report(c: Context): String = buildString {
        append("Pip ${c.packageManager.getPackageInfo(c.packageName, 0).versionName} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n")
        append("battery unrestricted: ${unrestricted(c)}\n")
        exits(c).forEach { append("${time(c, it.timestamp)} · reason ${it.reason} · importance ${it.importance} · status ${it.status} · ${it.pss / 1024} MB\n") }
        prefs(c).getString(STACK, null)?.let { append("\n$it\n") }
    }
}

class GuardReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Guard.ensure(c)
}

/** Dopo un riavvio del telefono o un aggiornamento di Pip. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Reminders.rescheduleAll(c)
        Guard.ensure(c)
    }
}

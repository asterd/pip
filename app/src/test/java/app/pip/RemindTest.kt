package app.pip

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.time.LocalDateTime
import java.time.ZoneId

/** Promemoria e timer: si cambiano, si ripetono, suonano come si vuole. */
class RemindTest : Screens() {
    private val now = LocalDateTime.parse("2026-01-14T10:00") // mercoledì
    private fun ms(at: LocalDateTime) = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun texts(v: View): List<String> = if (v is TextView) listOf(v.text.toString()) else if (v is ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) } else emptyList()
    private fun find(v: View, s: String): View? = if (v is TextView && v.text.toString() == s) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), s) } else null
    private fun tap(v: View, s: String) { var x: View? = find(v, s); assertNotNull("Manca «$s» in ${texts(v)}", x); while (x != null && !x.isClickable) x = x.parent as? View; x!!.performClick() }
    private fun root(a: Activity) = a.findViewById<View>(android.R.id.content)
    private fun open(id: Int) = Robolectric.buildActivity(RemindActivity::class.java, Intent().putExtra(RemindActivity.ID, id)).setup().get()
    private fun setup(): Activity { val a = Robolectric.buildActivity(Activity::class.java).setup().get(); shadowOf(a.application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS); return a }

    @Test fun ripetizioni() {
        fun check(q: String, at: String, text: String, e: Every, loud: Boolean = false) { val r = Brain.answer(q, now) as? Answer.Remind; assertNotNull(q, r); assertEquals(q, LocalDateTime.parse(at), r!!.at); assertEquals(q, text, r.text); assertEquals(q, e, r.every); assertEquals(q, loud, r.loud); assertTrue(q, r.asked) }
        check("ricordami ogni giorno alle 8 di prendere la pillola", "2026-01-15T08:00", "Prendere la pillola", Every.DAY); check("ricordami ogni giorno alle 18 di uscire", "2026-01-14T18:00", "Uscire", Every.DAY)
        check("ricordami tutte le sere alle 9 di chiudere il gas", "2026-01-14T21:00", "Chiudere il gas", Every.DAY); check("ricordami ogni lunedì alle 9 di buttare la plastica", "2026-01-19T09:00", "Buttare la plastica", Every.WEEK)
        check("sveglia ogni giorno alle 7", "2026-01-15T07:00", "Sveglia", Every.DAY, true); check("sveglia dal lunedì al venerdì alle 6:30", "2026-01-15T06:30", "Sveglia", Every.WORKDAYS, true); check("ricordami nei giorni feriali alle 13 di mangiare", "2026-01-14T13:00", "Mangiare", Every.WORKDAYS)
        check("ricordami ogni mese il 5 alle 10 l'affitto", "2026-02-05T10:00", "L'affitto", Every.MONTH); check("ricordami il 31 di ogni mese di fare i conti", "2026-01-31T09:00", "Fare i conti", Every.MONTH); check("ricordami ogni settimana di chiamare Anna", "2026-01-15T09:00", "Chiamare Anna", Every.WEEK)
        check("ricordami domani alle 9 di chiamare Anna", "2026-01-15T09:00", "Chiamare Anna", Every.ONCE)
        Brain.english = true; Brain.h24 = false
        try {
            check("remind me every day at 8 am to take my pill", "2026-01-15T08:00", "Take my pill", Every.DAY); check("remind me every Monday at 9 to take the bins out", "2026-01-19T09:00", "Take the bins out", Every.WEEK); check("alarm every weekday at 7", "2026-01-15T07:00", "Alarm", Every.WORKDAYS, true)
            check("remind me every evening at 9 to lock the door", "2026-01-14T21:00", "Lock the door", Every.DAY); check("remind me every month on the 5th to pay the rent", "2026-02-05T09:00", "Pay the rent", Every.MONTH)
        } finally { Brain.english = false; Brain.h24 = true }
        // Il 31 torna il 31 anche dopo i mesi corti, i feriali saltano il fine settimana.
        val end = LocalDateTime.parse("2026-01-31T09:00"); assertEquals("2026-02-28T09:00", Every.MONTH.next(end, end).toString()); assertEquals("2026-03-31T09:00", Every.MONTH.next(end, end.plusMonths(1)).toString())
        assertEquals("2026-01-19T07:00", Every.WORKDAYS.next(LocalDateTime.parse("2026-01-14T07:00"), LocalDateTime.parse("2026-01-16T07:00")).toString()); assertEquals("2026-01-28T10:00", Every.WEEK.next(now, now.plusDays(8)).toString())
    }

    @Test fun modifica() {
        val a = setup(); val at = LocalDateTime.now().plusDays(2).withHour(9).withMinute(0).withSecond(0).withNano(0); val r = Reminders.add(a, ms(at), "Dentista", false); val alarms = shadowOf(a.getSystemService(AlarmManager::class.java))
        val e = open(r.id); shot(root(e), "y-modifica"); val box = generateSequence(listOf(root(e))) { l -> l.flatMap { v -> if (v is ViewGroup) (0 until v.childCount).map { v.getChildAt(it) } else emptyList() }.takeIf { it.isNotEmpty() } }.flatten().filterIsInstance<EditText>().first()
        assertEquals("Dentista", box.text.toString()); box.setText("Dentista, via Roma"); tap(root(e), "Domani mattina"); tap(root(e), "Ogni settimana"); tap(root(e), "Vibrazione"); assertNull(find(root(e), "Suoneria")); assertEquals("Dentista, via Roma", box.text.toString()); shot(root(e), "y-cambiato"); tap(root(e), "Salva"); assertTrue(e.isFinishing)
        val n = Reminders.all(a).single(); assertEquals(r.id, n.id); assertEquals("Dentista, via Roma", n.text); assertEquals(LocalDateTime.now().toLocalDate().plusDays(1).atTime(9, 0), n.local()); assertEquals(Ring.VIBRATE, n.ring); assertEquals(Every.WEEK, n.every); assertEquals("Una sola sveglia, all'ora nuova", n.at, alarms.scheduledAlarms.single().triggerAtTime)
        // Un'ora passata non si salva; uno già suonato torna attivo.
        val old = Reminders.add(a, System.currentTimeMillis() + 1000, "Pane", false); Reminders.fire(a, old.id); val f = open(old.id); tap(root(f), "Tra 1 ora"); tap(root(f), "Salva"); assertFalse(Reminders.find(a, old.id)!!.fired); assertEquals(0, shadowOf(a.getSystemService(NotificationManager::class.java)).size())
        val g = open(0); assertNull(find(root(g), "Elimina")); RemindActivity::class.java.getDeclaredField("date").apply { isAccessible = true }.set(g, java.time.LocalDate.now().minusDays(1)); val c = Reminders.all(a).size; tap(root(g), "Salva"); assertFalse(g.isFinishing); assertEquals(c, Reminders.all(a).size); tap(root(g), "Domani mattina"); shot(root(g), "y-nuovo"); tap(root(g), "Salva"); assertEquals(c + 1, Reminders.all(a).size)
        val d = open(old.id); tap(root(d), "Elimina"); assertNull(Reminders.find(a, old.id)); assertTrue(open(old.id).isFinishing); assertTrue(open(9999).isFinishing)
    }

    @Test fun suoni() {
        val a = setup(); val nm = a.getSystemService(NotificationManager::class.java); val all = shadowOf(nm)
        for (ring in Ring.entries) {
            val r = Reminders.add(a, System.currentTimeMillis() + 1000, ring.name, false, ring = ring); Reminders.fire(a, r.id); val n = all.getNotification(r.id); val c = nm.getNotificationChannel(n.channelId)
            assertEquals(ring.name, ring.heard, c.sound != null); assertEquals(ring.name, ring != Ring.SILENT, c.shouldVibrate()); assertEquals("Solo la sveglia insiste", ring == Ring.ALARM, n.flags and android.app.Notification.FLAG_INSISTENT != 0); assertEquals(3, n.actions.size); Reminders.remove(a, r.id)
        }
        // Suoneria scelta: canale proprio, tolto quando non serve più.
        val tone = "content://media/internal/audio/media/42"; val r = Reminders.add(a, System.currentTimeMillis() + 1000, "Bis", false, ring = Ring.SOUND, tone = tone); Reminders.fire(a, r.id); val own = all.getNotification(r.id).channelId; assertTrue(own.startsWith("tone")); assertEquals(Uri.parse(tone), nm.getNotificationChannel(own).sound)
        Reminders.snooze(a, r.id, 0); val s = Reminders.all(a).single(); assertEquals(tone, s.tone); assertEquals("Domani alla stessa ora", r.local().toLocalDate().plusDays(1), s.local().toLocalDate()); Reminders.remove(a, s.id); val z = Reminders.add(a, System.currentTimeMillis() + 1000, "Altro", false); Reminders.fire(a, z.id); assertTrue(nm.notificationChannels.none { it.id == own })
        // L'avviso scelto per tutti vale per i promemoria nuovi, non per le sveglie.
        val u = Robolectric.buildActivity(RemindActivity::class.java, Intent().putExtra(RemindActivity.USUAL, true)).setup().get(); tap(root(u), "Silenzioso"); shot(root(u), "y-avviso"); tap(root(u), "Salva")
        assertEquals(Ring.SILENT, Reminders.add(a, System.currentTimeMillis() + 60_000, "A", false).ring); assertEquals(Ring.ALARM, Reminders.add(a, System.currentTimeMillis() + 60_000, "B", false, true).ring); assertEquals(Ring.ALARM, Reminders.add(a, System.currentTimeMillis() + 60_000, "C", true).ring)
    }

    @Test fun serie() {
        val a = setup(); val at = LocalDateTime.now().plusMinutes(1).withSecond(0).withNano(0); val r = Reminders.add(a, ms(at), "Pillola", false, every = Every.DAY); Reminders.fire(a, r.id)
        val (first, next) = Reminders.all(a).let { l -> l.single { it.fired } to l.single { !it.fired } }; assertEquals(r.id, first.id); assertEquals(at.plusDays(1), next.local()); assertEquals(Every.DAY, next.every)
        // Ignorato per giorni, non si accumula; chiuso, la serie continua; eliminata, non torna.
        Reminders.fire(a, next.id); assertEquals(2, Reminders.all(a).size); assertEquals(1, Reminders.all(a).count { it.fired }); Reminders.remove(a, Reminders.all(a).single { it.fired }.id); val last = Reminders.all(a).single(); assertEquals(at.plusDays(2), last.local()); Reminders.remove(a, last.id); assertTrue(Reminders.all(a).isEmpty())
        // Nella copia restano ripetizione e avviso; le copie vecchie si leggono ancora.
        Reminders.add(a, ms(at.plusDays(1)), "Affitto", false, ring = Ring.VIBRATE, every = Every.MONTH); val o = Backup.read(Backup.make(a))!!; Reminders.all(a).forEach { Reminders.remove(a, it.id) }; Backup.restore(a, o); assertEquals(listOf(Every.MONTH to Ring.VIBRATE), Reminders.all(a).map { it.every to it.ring })
        Reminders.all(a).forEach { Reminders.remove(a, it.id) }; Backup.restore(a, o, ms(at.plusDays(3))); assertEquals("Ripartita dal mese dopo", at.plusDays(1).plusMonths(1), Reminders.all(a).single().local())
        a.getSharedPreferences("reminders", 0).edit().putString("items", """[{"id":7,"at":${ms(at)},"text":"Vecchio","timer":false,"fired":false,"start":1,"loud":true}]""").commit(); assertEquals(Ring.ALARM, Reminders.find(a, 7)!!.ring); assertEquals(Every.ONCE, Reminders.find(a, 7)!!.every)
    }

    @Test fun timer() {
        val a = setup(); val t = Reminders.add(a, System.currentTimeMillis() + 300_000, "Pasta", true); val alarms = shadowOf(a.getSystemService(AlarmManager::class.java)); Reminders.pause(a, t.id); val s = Reminders.find(a, t.id)!!
        assertTrue(s.left in 290_000..300_000 && !s.waiting); assertTrue(alarms.scheduledAlarms.isEmpty()); Reminders.rescheduleAll(a); assertTrue("In pausa non suona", alarms.scheduledAlarms.isEmpty()); Reminders.fire(a, t.id); assertFalse(Reminders.find(a, t.id)!!.fired)
        Reminders.plus(a, t.id); assertEquals(s.left + 60_000, Reminders.find(a, t.id)!!.left); val v = panel(a); assertTrue(texts(v).toString(), texts(v).any { it == "Pasta · In pausa" }); Reminders.add(a, ms(LocalDateTime.now().plusDays(1)), "Chiamare Anna", false, every = Every.DAY, ring = Ring.SILENT); val w = panel(a); shot(w, "y-pannello"); assertTrue(texts(w).any { it.endsWith("Ogni giorno · Silenzioso") })
        started = null; tap(w, "Chiamare Anna"); assertEquals(RemindActivity::class.java.name, started!!.component!!.className); assertTrue(started!!.getIntExtra(RemindActivity.ID, 0) > 0)
        Reminders.pause(a, t.id); val g = Reminders.find(a, t.id)!!; assertTrue(g.waiting && g.rest() in 340_000..360_000); assertEquals(1, alarms.scheduledAlarms.count { it.triggerAtTime == g.at }); assertEquals(6, Reminders.length(g))
        val e = open(t.id); shot(root(e), "y-timer"); RemindActivity::class.java.getDeclaredField("minutes").apply { isAccessible = true }.set(e, 20); tap(root(e), "Suono"); tap(root(e), "Salva e fai partire"); val n = Reminders.find(a, t.id)!!; assertTrue(n.rest() in 1_190_000..1_200_000); assertEquals(Ring.SOUND, n.ring)
    }
}

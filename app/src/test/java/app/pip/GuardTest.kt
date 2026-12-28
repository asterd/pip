package app.pip

import android.app.AlarmManager
import android.app.ApplicationExitInfo
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowService
import org.robolectric.shadows.ShadowSettings
import java.util.concurrent.TimeUnit

/** Un sistema che nega il primo piano, come Android 15 da sfondo. */
@Implements(Service::class)
class Stubborn : ShadowService() {
    companion object { var no = false }
    @Implementation public override fun startForeground(id: Int, n: Notification, type: Int) { if (no) throw ForegroundServiceStartNotAllowedException("no") }
}

/** Pip deve restare acceso, qualunque cosa faccia il sistema. */
/** Come il servizio vero: sa dire se è in primo piano, e conta quante volte la notifica viene pubblicata. */
@Implements(android.app.Service::class)
class Honest : org.robolectric.shadows.ShadowService() {
    @Implementation public override fun getForegroundServiceType() = if (isForegroundStopped) 0 else kind
    @Implementation public override fun startForeground(id: Int, n: Notification, type: Int) { super.startForeground(id, n, type); kind = type; posts++ }
    companion object { var posts = 0; var kind = 0 }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GuardTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private fun PipService.field(n: String) = PipService::class.java.getDeclaredField(n).apply { isAccessible = true }.get(this)
    private fun on(v: Boolean) = app.getSharedPreferences("pip", Context.MODE_PRIVATE).edit().putBoolean("on", v).commit()
    private fun started() = generateSequence { shadowOf(app).nextStartedService }.count { it.component?.className == PipService::class.java.name }

    @Before fun acceso() { ShadowSettings.setCanDrawOverlays(true); on(true); started() }

    /** Android ricrea il servizio ma nega il primo piano: prima Pip andava in errore qui. */
    @Test @Config(shadows = [Stubborn::class]) fun ripartenzaNegata() {
        val c = Robolectric.buildService(PipService::class.java).create(); val s = c.get()
        Stubborn.no = true
        s.onStartCommand(null, 0, 1)
        assertNotNull("Pip è comunque a schermo", s.field("handle")); assertEquals(0, started())
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS); assertEquals("Riprova da solo", 1, started())
        Stubborn.no = false; s.onStartCommand(Intent(), 0, 2)
        ShadowLooper.idleMainLooper(20, TimeUnit.SECONDS); assertEquals("Riuscito, smette", 0, started())
        c.destroy()
    }

    @Test fun controlloPeriodico() {
        assertFalse(PipService.running); GuardReceiver().onReceive(app, Intent())
        assertEquals(1, started()); assertEquals("Il controllo si rinnova", 1, alarms.size)
        on(false); GuardReceiver().onReceive(app, Intent()); assertEquals("Spento resta spento", 0, started()); assertEquals(0, alarms.size)
        on(true); ShadowSettings.setCanDrawOverlays(false); GuardReceiver().onReceive(app, Intent()); assertEquals(0, started())
    }

    @Test fun chiusoDalSistema() {
        val c = Robolectric.buildService(PipService::class.java).create().startCommand(0, 1); c.destroy()
        assertTrue("Torna entro pochi secondi", alarms.any { it.triggerAtMs - android.os.SystemClock.elapsedRealtime() <= 3_000 })
    }

    /** Il pannello si chiude se cambia lo schermo, non per una tastiera collegata. */
    @Test fun cambiDiConfigurazione() {
        val c = Robolectric.buildService(PipService::class.java).create(); val s = c.get(); s.onStartCommand(Intent().setAction(PipService.OPEN), 0, 1)
        assertNotNull(s.field("panel"))
        s.onConfigurationChanged(Configuration(app.resources.configuration).apply { keyboard = Configuration.KEYBOARD_QWERTY; mcc = 222 }); assertNotNull(s.field("panel"))
        s.onConfigurationChanged(Configuration(app.resources.configuration).apply { orientation = Configuration.ORIENTATION_LANDSCAPE; screenWidthDp = 900 }); assertNull(s.field("panel"))
        assertNotNull(s.field("handle")); c.destroy()
    }

    @Test fun datiRovinati() {
        fun spoil(file: String, vararg keys: String) = app.getSharedPreferences(file, 0).edit().apply { keys.forEach { putString(it, "[{rotto") } }.commit()
        spoil("reminders", "items"); spoil("notes", "items"); spoil("quick", "items"); spoil("habits", "apps", "timers")
        assertEquals(0, Reminders.all(app).size); assertEquals(0, NoteStore(app).all().size); assertEquals(0, Quick.all(app).size); assertEquals(0, Habits.table(app).size); assertEquals(6, Habits.timers(app).size)
        assertEquals("L'originale si conserva", "[{rotto", app.getSharedPreferences("notes", 0).getString("items.bad", null))
    }

    /** Il primo piano tolto in silenzio si recupera alla prima accensione dello schermo. */
    @Test @Config(shadows = [Honest::class]) fun primoPianoPerso() {
        val c = Robolectric.buildService(PipService::class.java).create().startCommand(0, 1); val s = c.get()
        // Finché il primo piano c'è, la notifica non va ripubblicata: chi l'ha scacciata la vedrebbe tornare.
        val before = Honest.posts; repeat(3) { app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON)); ShadowLooper.idleMainLooper() }; assertEquals(before, Honest.posts)
        s.stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE); assertTrue(shadowOf(s).isForegroundStopped)
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON)); ShadowLooper.idleMainLooper()
        assertFalse(shadowOf(s).isForegroundStopped); assertNotNull(s.field("handle")); c.destroy()
    }

    /** Se il telefono limita Pip arriva un avviso, uno solo al giorno; se non lo limita, nessuno. */
    @Test fun avvisoLimite() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(android.app.NotificationManager::class.java); fun shown() = nm.activeNotifications.count { it.id == 2 }
        Guard.ensure(app); assertEquals(0, shown())
        shadowOf(app.getSystemService(android.app.ActivityManager::class.java)).setBackgroundRestricted(true)
        Guard.ensure(app); assertEquals("Gli avvisi sono spenti finché non si chiedono", 0, shown()); Guard.setWarns(app, true)
        Guard.ensure(app); assertEquals(1, shown()); nm.cancelAll(); Guard.ensure(app); assertEquals(0, shown())
    }

    /** La riga letta su un moto g86: va riconosciuta come risparmio energetico, non come chiusura generica. */
    @Test fun chiusoDalRisparmio() {
        val e = org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder().setReason(ApplicationExitInfo.REASON_OTHER)
            .setDescription("[KILL UID] Foreground kill").setImportance(125).setTimestamp(System.currentTimeMillis() - 300_000).build()
        assertEquals(R.string.stop_saver, Guard.why(e))
        shadowOf(app.getSystemService(android.app.ActivityManager::class.java)).addApplicationExitInfo(e); assertEquals(1, Guard.saved(app))
        org.robolectric.shadows.ShadowBuild.setManufacturer("motorola")
        val ui = org.robolectric.Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val seen = java.util.ArrayList<android.view.View>(); ui.window.decorView.findViewsWithText(seen, app.tr(R.string.maker_hit), android.view.View.FIND_VIEWS_WITH_TEXT)
        assertEquals("la riga Motorola deve comparire una volta", 1, seen.size)
    }

    @Test fun tempoDiRitorno() {
        assertNull(Guard.gap(app, 1_000)); Guard.born(app, 500); assertNull(Guard.gap(app, 1_000))
        Guard.born(app, 6_000); Guard.born(app, 90_000); assertEquals(5_000L, Guard.gap(app, 1_000)); assertNull("chiusura precedente ai dati", Guard.gap(app, 400))
    }

    @Test fun produttori() { assertNotNull(Guard.maker("Samsung")); assertNotNull(Guard.maker("Xiaomi")); assertEquals(R.string.maker_motorola, Guard.maker("motorola")!!.how); assertNull(Guard.maker("Google")) }

    @Test fun motivi() {
        assertEquals(R.string.stop_memory, Guard.why(ApplicationExitInfo.REASON_LOW_MEMORY)); assertNull(Guard.why(ApplicationExitInfo.REASON_PACKAGE_UPDATED))
        val e = IllegalStateException("testo privato", RuntimeException("altro testo privato"))
        assertFalse("Niente testi dell'utente", "privato" in Guard.describe(e)); assertTrue("GuardTest" in Guard.describe(e)); assertTrue(Guard.report(app).startsWith("Pip 0."))
    }

    /** In partita il mini Pip sparisce, e torna uscendo dal gioco o passando a un'altra app. */
    @Test fun inPartita() {
        val c = Robolectric.buildService(PipService::class.java).create().startCommand(0, 1); val s = c.get(); fun seen() = (s.field("handle") as android.view.View).visibility == android.view.View.VISIBLE
        val g = Robolectric.buildActivity(GameActivity::class.java, Intent().putExtra("game", "PUFF")).setup(); assertFalse(seen()); assertTrue(s.field("handle") != null)
        g.pause().stop(); assertTrue("Uscendo", seen()); g.restart().resume(); assertFalse("Tornando", seen()); g.pause().stop().destroy(); assertTrue("Chiuso", seen())
        // Un gioco aperto sopra a un altro: il primo si ferma dopo che il secondo è già partito.
        val one = Robolectric.buildActivity(GameActivity::class.java, Intent().putExtra("game", "PUFF")).setup().pause(); val two = Robolectric.buildActivity(GameActivity::class.java, Intent().putExtra("game", "CATCH")).setup(); one.stop().destroy(); assertFalse("Cambio di gioco", seen()); two.pause().stop().destroy(); assertTrue(seen())
        val m = Robolectric.buildActivity(GameActivity::class.java, Intent().putExtra("game", "SLING")).setup(); assertTrue(seen()); m.pause().stop().destroy(); c.destroy()
    }
}

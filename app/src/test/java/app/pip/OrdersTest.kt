package app.pip

import android.app.Activity
import android.media.AudioManager
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import java.time.LocalDateTime

/** Comandi per il telefono, copia dei dati, apertura e trascinamento del pannello. */
class OrdersTest : Screens() {
    private val c get() = RuntimeEnvironment.getApplication(); private val now = LocalDateTime.of(2026, 3, 10, 9, 0)
    private fun of(q: String) = (Brain.answer(q, now) as? Answer.Do)?.let { if (it.kind == Answer.Kind.PHONE) it.arg.trimEnd('|') else it.kind.name + ":" + it.arg }
    private fun check(m: Map<String, String?>) { val bad = m.filter { of(it.key) != it.value }.map { "${it.key} → ${of(it.key)}" }; assertEquals(emptyList<String>(), bad); m.keys.filter { m[it] != null }.forEach { assertFalse(it, Brain.command(it) is Brain.Open) } }

    @Test fun italiano() = check(mapOf("alza il volume" to "UP", "Ehi Pip, abbassa la musica per favore" to "DOWN", "volume al 50%" to "SET|50", "metti il volume al massimo" to "SET|100", "volume 30" to "SET|30", "volume 300" to null, "togli l'audio" to "MUTE",
        "metti la vibrazione" to "VIBRATE", "modalità silenziosa" to "VIBRATE", "attiva la suoneria" to "RING", "togli il silenzioso" to "RING", "pausa" to "PAUSE", "ferma la musica" to "PAUSE", "metti la musica" to "PLAY", "prossima canzone" to "NEXT", "la canzone successiva" to null, "salta questa canzone" to "NEXT", "canzone precedente" to "PREVIOUS",
        "attiva il wifi" to "NET", "wi-fi" to "NET", "accendi il bluetooth" to "BLUETOOTH", "apri bluetooth" to "BLUETOOTH", "modalità aereo" to "PLANE", "attiva l'hotspot" to "HOTSPOT", "non disturbare" to "DISTURB", "alza la luminosità" to "SCREEN", "attiva la posizione" to "PLACE", "risparmio energetico" to "SAVER", "impostazioni del telefono" to "PHONE",
        "scatta una foto" to "PHOTO", "fai un video" to "VIDEO", "ferma il timer" to "STOP", "aggiungi 5 minuti al timer" to "MORE|5", "quanta batteria ho?" to "BATTERY:",
        "scrivi a Anna che arrivo tardi" to "MESSAGE:sms|Anna che arrivo tardi", "manda un messaggio su whatsapp a Marco: ci sono" to "MESSAGE:wa|Marco: ci sono", "scrivi a Marco ci sono su whatsapp" to "MESSAGE:wa|Marco ci sono",
        "aggiungi al calendario dentista domani alle 15" to "EVENT|2026-03-11T15:00|Dentista", "evento cena da Luca" to "EVENT||Cena da Luca",
        // Restano quello che erano.
        "torcia" to "TORCH:", "accendi la torcia" to "TORCH:on", "scrivi la relazione" to null, "metti il latte" to null, "timer 5" to null, "aggiungi un timer di 5 minuti" to null, "volumetria" to null, "ricordami di scrivere a Anna domani" to null, "chiama Anna" to null))

    @Test fun inglese() { Brain.english = true; try { check(mapOf("turn it up" to "UP", "turn down the music" to "DOWN", "set the volume to 40%" to "SET|40", "mute" to "MUTE", "silent mode" to "VIBRATE", "unmute" to "RING", "pause the music" to "PAUSE", "play some music" to "PLAY", "next song" to "NEXT", "skip" to "NEXT", "previous track" to "PREVIOUS",
        "turn on wifi" to "NET", "bluetooth" to "BLUETOOTH", "airplane mode" to "PLANE", "do not disturb" to "DISTURB", "brightness" to "SCREEN", "take a photo" to "PHOTO", "cancel the timer" to "STOP", "add 5 minutes to the timer" to "MORE|5", "how much battery do I have?" to "BATTERY:",
        "text Anna I'm running late" to "MESSAGE:sms|Anna I'm running late", "send a message to Marco on whatsapp" to "MESSAGE:wa|Marco", "add to my calendar dentist tomorrow at 3 pm" to "EVENT|2026-03-11T15:00|Dentist",
        "play" to null, "write down milk" to null, "send flowers to mom" to null, "text" to null, "timer 5 min" to null)) } finally { Brain.english = false } }

    @Test fun esegue() {
        val am = c.getSystemService(AudioManager::class.java)
        assertNull(Orders.run(c, Orders.Act.SET, "100").go); assertEquals(am.getStreamMaxVolume(3), am.getStreamVolume(3)); Orders.run(c, Orders.Act.DOWN, ""); assertTrue(am.getStreamVolume(3) < am.getStreamMaxVolume(3))
        assertFalse(Orders.run(c, Orders.Act.STOP, "").ok); val t = Reminders.add(c, System.currentTimeMillis() + 60_000, "Timer", true); assertTrue(Orders.run(c, Orders.Act.MORE, "5").ok); assertEquals(t.at + 300_000, Reminders.find(c, t.id)!!.at); Orders.run(c, Orders.Act.STOP, ""); assertTrue(Reminders.all(c).isEmpty())
        val e = Orders.run(c, Orders.Act.EVENT, "2026-03-11T15:00|Dentista").go!!; assertEquals("Dentista", e.getStringExtra("title")); assertTrue(e.getLongExtra("beginTime", 0) > 0)
        val people = listOf(Contact("Anna Rossi", "3471112222"), Contact("Anna Bianchi", "3473334444"), Contact("Marco", "3475556666"))
        assertEquals("Arrivo tardi", Orders.split("Anna Rossi che arrivo tardi", people).second); assertEquals(1, Orders.split("Anna Rossi che arrivo tardi", people).first.size); assertEquals(2, Orders.split("anna: ciao", people).first.size); assertEquals("Ciao", Orders.split("anna: ciao", people).second); assertTrue(Orders.split("Zoe ciao", people).first.isEmpty())
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = PanelView(a, host(a)); v.setData(apps, Usage(emptyList(), emptyMap()), true, people)
        assertEquals("alza il volume", v.best(listOf("alza il volumi", "alza il volume"))); assertEquals("bla", v.best(listOf("bla", "blu"))); assertEquals("", v.best(emptyList()))
        v.heard("scrivi a Marco che ci sono", true); assertEquals("Ci sono", started!!.getStringExtra("sms_body")); assertEquals("smsto:3475556666", started!!.dataString)
        val w = PanelView(a, host(a)); w.setData(apps, Usage(emptyList(), emptyMap()), true, people); started = null; w.input.setText("scrivi a Anna ciao"); shot(w, "o-messaggio"); assertNull(started); w.input.setText("volume al 50%"); shot(w, "o-volume"); w.heard("volume al 50%", true); shot(w, "o-fatto")
    }

    @Test fun copia() {
        val n = NoteStore.shared(c); n.all().forEach { n.remove(it.id) }; n.add("Latte"); n.add("Pane \"fresco\"\nè"); Quick.put(c, "Anna", "3471112222"); val at = System.currentTimeMillis() + 86_400_000; Reminders.add(c, at, "Dentista", false)
        val p = c.getSharedPreferences("pip", 0); p.edit().putString("skin", "BOT").putInt("best", 50).putString("landStars", "312").putString("scene", "PHOTO").putBoolean("on", true).putBoolean("voiceService", true).commit()
        val s = Backup.make(c); val o = Backup.read(s)!!; assertEquals(2, Backup.counts(o).notes); assertFalse(o.getJSONObject("settings").has("on")); assertFalse(o.getJSONObject("settings").has("voiceService"))
        // Telefono nuovo, con qualcosa già dentro.
        n.all().forEach { n.remove(it.id) }; n.add("Latte"); n.add("Mia"); Reminders.all(c).forEach { Reminders.remove(c, it.id) }; Quick.remove(c, 0); p.edit().clear().putInt("best", 80).putString("landStars", "1330").commit()
        Backup.restore(c, o); Backup.restore(c, o)
        assertEquals(setOf("Latte", "Mia", "Pane \"fresco\"\nè"), n.all().map { it.text }.toSet()); assertEquals(3, n.all().map { it.id }.toSet().size); assertEquals(listOf("Dentista"), Reminders.all(c).map { it.text }); assertEquals(listOf("Anna"), Quick.all(c).map { it.name })
        assertEquals("BOT", p.getString("skin", "")); assertEquals("I record non scendono", 80, p.getInt("best", 0)); assertEquals("3330", p.getString("landStars", "")); assertNull("Senza la foto lo sfondo non cambia", p.getString("scene", null)); assertFalse(p.contains("on"))
        for (bad in listOf("", "ciao", "{}", "[]", "{\"kind\":\"altro\"}", s.replace("\"version\": 1", "\"version\": 9"), s.dropLast(40), s.replace("\"id\"", "\"ix\""))) assertNull(bad.take(30), Backup.read(bad))
    }

    private fun <T> PanelView.get(n: String): T { @Suppress("UNCHECKED_CAST") return PanelView::class.java.getDeclaredField(n).apply { isAccessible = true }.get(this) as T }
    private val many = apps + (1..60).map { AppEntry("App $it", "p.x$it", "M") }
    private fun find(g: View, s: String): View? = if (g is android.widget.TextView && g.text.toString() == s) g else if (g is ViewGroup) (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), s) } else null
    private fun bottom(v: PanelView, w: View): Float { var y = w.height.toFloat(); var x: View = w; while (x !== v) { y += x.y - ((x.parent as? View)?.scrollY ?: 0); x = x.parent as View }; return y }

    @Test fun numeriVisibili() {
        listOf("Zia", "Luca", "Sara").forEachIndexed { i, n -> Quick.put(c, n, "34700000$i") }
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); many.take(3).forEach { Pins.flip(a, it.key) }
        for (extra in listOf(0, 2, 9)) {
            Reminders.all(a).forEach { Reminders.remove(a, it.id) }; repeat(extra) { Reminders.add(a, System.currentTimeMillis() + 3_600_000L * (it + 1), "Cosa $it", false) }
            val v = PanelView(a, host(a)); v.setData(many, Usage(many.map { it.pkg }.take(20), emptyMap(), many.drop(5).take(5).map { it.pkg }), true); a.setContentView(v); shot(v, "o-apre$extra"); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); shot(v, "o-apre$extra")
            val d = v.get<View>("deck"); val z = find(v, "Zia"); assertNotNull(z); assertTrue("$extra: ${bottom(v, z!!)} ${bottom(v, d)}", bottom(v, z) <= bottom(v, d))
        }
    }

    /** Un gesto solo alza il pannello e poi scorre la lista; al contrario, la riporta in cima e abbassa il pannello. */
    @Test fun gestoUnico() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val v = PanelView(a, host(a)); v.setData(many, Usage(apps.map { it.pkg }, emptyMap()), true); a.setContentView(v); shot(v, "o-x"); val scroll = v.get<Roll>("scroll"); var t = 0L
        fun touch(k: Int, y: Float) { t += 16; v.dispatchTouchEvent(MotionEvent.obtain(1, t, k, 200f, y, 0)); shot(v, "o-x") }
        val y = bottom(v, v.get("deck")) - 40; touch(0, y); var at = y; while (at > y - 1000) { at -= 40; touch(2, at) }
        assertEquals(1f, v.get<Float>("up")); assertTrue("Scorre: ${scroll.scrollY}", scroll.scrollY > 200); val s = scroll.scrollY; at -= 40; touch(2, at); assertEquals("Segue il dito", s + 40, scroll.scrollY)
        while (at < y + 200) { at += 40; touch(2, at) }; assertEquals(0, scroll.scrollY); assertTrue("Si abbassa", v.get<Float>("up") < .2f); touch(3, at)
    }

    /** La spesa scritta nel riquadro, dall'inizio alla fine. */
    @Test fun spesaDalPannello() {
        val a = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get(); val v = panel(a); Shop.all(a).forEach { Shop.remove(a, it.text) }
        v.input.setText("aggiungi latte, uova e pane alla spesa"); shot(v, "x-spesa1"); go(v); assertEquals(listOf("Latte", "Uova", "Pane"), Shop.all(a).map { it.text }); v.pip.settle(); shot(v, "x-spesa2")
        assertEquals("Non deve diventare una nota", 0, NoteStore(a).all().size)
    }
}

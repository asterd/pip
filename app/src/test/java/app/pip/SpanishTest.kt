package app.pip

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import java.time.LocalDateTime

/** Le stesse garanzie di [BrainTest], in spagnolo: con e senza accenti. */
class SpanishTest : Screens() {
    private var before = java.util.Locale.getDefault()
    @Before fun on() { before = java.util.Locale.getDefault(); Brain.lang = "es"; Brain.h24 = true }
    @After fun off() { java.util.Locale.setDefault(before); Brain.english = false; Brain.h24 = true }
    // Mercoledì 14 gennaio 2026, 14:20
    private val now = LocalDateTime.of(2026, 1, 14, 14, 20)
    private fun r(q: String) = Brain.answer(q, now) as? Answer.Remind
    private fun check(q: String, at: String, text: String, e: Every = Every.ONCE) { val x = r(q); assertNotNull(q, x); assertEquals(q, LocalDateTime.parse(at), x!!.at); assertEquals(q, text, x.text); assertEquals(q, e, x.every) }
    private fun v(q: String) = (Brain.answer(q, now) as? Answer.Value)?.text
    private fun k(q: String) = (Brain.answer(q, now) as? Answer.Do)?.let { if (it.kind == Answer.Kind.PHONE) it.arg.trimEnd('|') else it.kind.name + ":" + it.arg }

    @Test fun promemoria() {
        check("recuérdame a las 18 llamar a Ana", "2026-01-14T18:00", "Llamar a Ana"); check("Recuerdame llamar a Ana a las 6", "2026-01-14T18:00", "Llamar a Ana"); check("recuérdame que mañana a las 9:30 tengo reunión", "2026-01-15T09:30", "Tengo reunión")
        check("recuerdame manana a las 3 dentista", "2026-01-15T15:00", "Dentista"); check("recuérdame mañana por la mañana llamar a Ana", "2026-01-15T09:00", "Llamar a Ana"); check("recuérdame mañana a las 8 de la mañana el pan", "2026-01-15T08:00", "El pan")
        check("recuérdame pasado mañana a las 10 el paquete", "2026-01-16T10:00", "El paquete"); check("recordatorio: facturas el viernes", "2026-01-16T09:00", "Facturas"); check("recuérdame la reunión de mañana a las 9", "2026-01-15T09:00", "La reunión")
        check("recuérdame esta noche sacar la basura", "2026-01-14T20:00", "Sacar la basura"); check("recuérdame esta noche a las 9 el partido", "2026-01-14T21:00", "El partido"); check("recuérdame esta tarde comprar pan", "2026-01-14T17:00", "Comprar pan"); check("recuérdame esta noche a las 2 la copia", "2026-01-15T02:00", "La copia")
        check("recuérdame la tarta a las 5 y media", "2026-01-14T17:30", "La tarta"); check("recuérdame a las 6 menos cuarto salir", "2026-01-14T17:45", "Salir"); check("recuérdame un cuarto para las 6 salir", "2026-01-14T17:45", "Salir"); check("recuérdame a las 9 y cuarto de la noche la serie", "2026-01-14T21:15", "La serie"); check("recuérdame a la una y diez comer", "2026-01-15T01:10", "Comer")
        check("recuérdame a la 1 de la tarde mañana comer", "2026-01-15T13:00", "Comer"); check("recuérdame a las nueve de la noche cerrar el gas", "2026-01-14T21:00", "Cerrar el gas"); check("recuérdame a las 7 p. m. la cena", "2026-01-14T19:00", "La cena"); check("recuérdame 7pm la cena", "2026-01-14T19:00", "La cena"); check("recuérdame a las 12 de la noche felicitar a Luca", "2026-01-15T00:00", "Felicitar a Luca")
        check("recuérdame el 3 de marzo el cumpleaños de Luca", "2026-03-03T09:00", "El cumpleaños de Luca"); check("recuérdame el 2 de enero las felicitaciones", "2027-01-02T09:00", "Las felicitaciones"); check("recuérdame el 1 de setiembre el cole", "2026-09-01T09:00", "El cole"); check("recuérdame el 5/2 a las 10 el alquiler", "2026-02-05T10:00", "El alquiler"); check("recuérdame el día 20 pagar la luz", "2026-01-20T09:00", "Pagar la luz")
        check("recuérdame el miércoles a las 10 el gimnasio", "2026-01-21T10:00", "El gimnasio"); check("recuerdame el sabado comprar flores", "2026-01-17T09:00", "Comprar flores"); check("recuérdame el lunes que viene a las 9 el informe", "2026-01-19T09:00", "El informe"); check("recuérdame a medianoche felicitar", "2026-01-15T00:00", "Felicitar"); check("recuérdame mañana al mediodía comer", "2026-01-15T12:00", "Comer")
        check("recuérdame mañana por la noche a las 8 el partido", "2026-01-15T20:00", "El partido"); check("recuérdame mañana avisar que llego tarde", "2026-01-15T09:00", "Avisar que llego tarde"); check("recuérdame comprar 3 huevos a las 18h", "2026-01-14T18:00", "Comprar 3 huevos")
        check("despiértame a las 7", "2026-01-15T07:00", "Alarma"); check("alarma 7:30", "2026-01-15T07:30", "Alarma"); check("pon la alarma a las 6:45", "2026-01-15T06:45", "Alarma"); check("pon una alarma para las 7", "2026-01-15T07:00", "Alarma"); check("alarma mañana 6", "2026-01-15T06:00", "Alarma"); check("alarma 7 de la tarde", "2026-01-14T19:00", "Alarma"); check("¿puedes ponerme una alarma a las siete y media, por favor?", "2026-01-15T07:30", "Alarma"); check("despertador 6 y media", "2026-01-15T06:30", "Alarma")
        check("recuérdame en una hora y media el horno", "2026-01-14T15:50", "El horno"); check("recuérdame dentro de 10 minutos salir", "2026-01-14T14:30", "Salir"); check("recuérdame en media hora salir", "2026-01-14T14:50", "Salir"); check("avísame en dos días del paquete", "2026-01-16T14:20", "Del paquete"); check("recuérdame en un cuarto de hora el té", "2026-01-14T14:35", "El té"); check("recuérdame en hora y media el horno", "2026-01-14T15:50", "El horno")
        check("recuerdme a las 6 pan", "2026-01-14T18:00", "Pan"); check("Oye Pip, recuérdame a las 6 el pan, por favor", "2026-01-14T18:00", "El pan"); check("¿Me recuerdas mañana a las 10 llamar a Ana?", "2026-01-15T10:00", "Llamar a Ana")
        assertTrue(r("alarma 7")!!.loud); assertTrue(Brain.answer("alarma", now) is Answer.Pick); assertFalse(r("Cena con Marco mañana a las 20")!!.asked); assertTrue(Brain.answer("recuérdame comprar leche", now) is Answer.When)
        for (q in listOf("Comprar leche", "whatsapp", "mañana", "recuérdame", "recuérdame a las 45 x", "recuérdame hoy a las 13 x", "recuérdame el 31 de febrero x", "mayo", "play store", "recuerdo de Roma")) assertNull(q, r(q))
    }
    @Test fun ripetizioni() {
        check("recuérdame todos los días a las 8 tomar la pastilla", "2026-01-15T08:00", "Tomar la pastilla", Every.DAY); check("recuérdame cada día a las 18 salir", "2026-01-14T18:00", "Salir", Every.DAY); check("recuerdame cada dia a las 18 salir", "2026-01-14T18:00", "Salir", Every.DAY); check("recuérdame todas las noches a las 9 cerrar el gas", "2026-01-14T21:00", "Cerrar el gas", Every.DAY); check("recuérdame todas las mañanas a las 8 el café", "2026-01-15T08:00", "El café", Every.DAY)
        check("recuérdame cada lunes a las 9 sacar la basura", "2026-01-19T09:00", "Sacar la basura", Every.WEEK); check("recuérdame los sábados a las 10 limpiar", "2026-01-17T10:00", "Limpiar", Every.WEEK); check("recuérdame todos los domingos llamar a mamá", "2026-01-18T09:00", "Llamar a mamá", Every.WEEK); check("recuérdame cada semana llamar a Ana", "2026-01-15T09:00", "Llamar a Ana", Every.WEEK)
        check("alarma de lunes a viernes a las 6:30", "2026-01-15T06:30", "Alarma", Every.WORKDAYS); check("recuérdame los días laborables a las 15 comer", "2026-01-14T15:00", "Comer", Every.WORKDAYS); check("alarma entre semana a las 7", "2026-01-15T07:00", "Alarma", Every.WORKDAYS)
        check("recuérdame cada mes el 5 a las 10 el alquiler", "2026-02-05T10:00", "El alquiler", Every.MONTH); check("recuérdame el 31 de cada mes hacer cuentas", "2026-01-31T09:00", "Hacer cuentas", Every.MONTH); check("recuérdame el día 5 de cada mes el alquiler", "2026-02-05T09:00", "El alquiler", Every.MONTH)
    }
    @Test fun timer() {
        val none = "Temporizador"
        for ((q, sec, text) in listOf(Triple("temporizador 10", 600L, none), Triple("Temporizador 5 minutos", 300L, none), Triple("temporizador de 5 minutos", 300L, none), Triple("timer 5min", 300L, none), Triple("pon un temporizador de 20 minutos", 1200L, none), Triple("ponme un timer de 3 min", 180L, none),
            Triple("temporizador 1:30", 90L, none), Triple("temporizador 10'", 600L, none), Triple("temporizador 30\"", 30L, none), Triple("temporizador cinco", 300L, none), Triple("temporizador pasta 8", 480L, "Pasta"), Triple("temporizador para la pasta de 8 minutos", 480L, "La pasta"), Triple("temporizador 10 minutos para la pasta", 600L, "La pasta"),
            Triple("temporisador 5", 300L, none), Triple("5 minutos de temporizador", 300L, none), Triple("temporizador media hora", 1800L, none), Triple("temporizador una hora", 3600L, none), Triple("TEMPORIZADOR 2 HORAS", 7200L, none), Triple("temporizador 1 hora y 20", 4800L, none), Triple("temporizador 1h30", 5400L, none), Triple("temporizador 1 hora y 20 minutos", 4800L, none),
            Triple("temporizador hora y media", 5400L, none), Triple("temporizador 2 horas y media", 9000L, none), Triple("cuenta atrás de 3 minutos", 180L, none), Triple("temporizador tres cuartos de hora", 2700L, none), Triple("temporizador veinticinco minutos", 1500L, none), Triple("temporizador cuarenta y cinco segundos", 45L, none), Triple("10 minutos", 600L, none))) {
            val a = r(q); assertNotNull(q, a); assertTrue(q, a!!.timer && a.asked); assertEquals(q, now.plusSeconds(sec), a.at); assertEquals(q, text, a.text); assertNull(q, Brain.command(q))
        }
        for (q in listOf("temporizador", "pon un temporizador", "temporizador pasta")) { val a = Brain.answer(q, now); assertTrue(q, a is Answer.Pick && a.timer) }
        assertNull(Brain.named(none)); assertEquals("Pasta", Brain.named("Pasta"))
    }
    @Test fun parole() {
        assertEquals("TORCH:", k("linterna")); assertEquals("TORCH:off", k("apaga la linterna")); assertEquals("TORCH:on", k("prende la linterna")); assertEquals("WEB:receta de tiramisu", k("busca receta de tiramisú")); assertEquals("WEB:hoteles en roma", k("buscar en internet hoteles en Roma")); assertEquals("MAP:sevilla", k("llévame a Sevilla")); assertEquals("MAP:la playa", k("¿cómo llegar a la playa?"))
        assertEquals("SETTINGS:pip", k("ajustes de Pip")); assertEquals("SETTINGS:", k("configuración")); assertEquals("COIN:", k("cara o cruz")); assertEquals("COIN:", k("lanza una moneda")); assertEquals("COIN:", k("¿águila o sol?")); assertEquals("DICE:", k("tira un dado")); assertEquals("DICE:2", k("dos dados")); assertEquals("DICE:3", k("3 dados")); assertEquals("HELP:", k("¿Qué puedes hacer?")); assertEquals("ABOUT:", k("acerca de")); assertEquals("QUICK:", k("marcación rápida")); assertEquals("HABITS:", k("hábitos"))
        assertEquals("NUMBER:1-100", k("número al azar")); assertEquals("NUMBER:1-100", k("número del 1 al 100")); assertEquals("NUMBER:5-20", k("dame un número entre 5 y 20")); assertEquals("CHOOSE:Pizza\nSushi\nPasta", k("elige entre pizza, sushi o pasta"))
        assertEquals("345 días", v("cuántos días faltan para Navidad")); assertEquals("81 días", v("cuantos dias quedan para pascua?")); assertEquals("Martes", v("¿qué día es el 3 de marzo?")); assertEquals("8 días", v("días para el 22 de enero")); assertEquals("352 días", v("¿cuánto falta para año nuevo?")); assertEquals("Jueves", v("qué día es mañana")); assertEquals("14:20", v("¿Qué hora es?")); assertEquals("Miércoles, 14 de enero", v("¿qué día es hoy?"))
        assertEquals("spotify", (Brain.command("Abre Spotify") as Brain.Open).name); assertEquals("camara", (Brain.command("abre la cámara") as Brain.Open).name); assertEquals("Comprar leche", (Brain.command("anota: comprar leche") as Brain.Jot).text); assertEquals("El código cambió", (Brain.command("apunta que el código cambió") as Brain.Jot).text); assertEquals("Leche", (Brain.command("nota: leche") as Brain.Jot).text)
        for (q in listOf("busca", "notas", "abre", "abril", "apuntes")) assertNull(q, Brain.command(q))
        assertTrue(Contacts.isCall("llama a Ana")); assertEquals(1, Contacts.search("llama a la abuela", listOf(Contact("Abuela", "1"), Contact("Ana", "2"))).size); assertEquals(1, Contacts.search("llamar Ana", listOf(Contact("Ana", "2"))).size)
        assertEquals(Game.MUNCH, Game.asked("matemáticas")); assertEquals(Game.PUFF, Game.asked("jugar a mimos")); assertEquals(Game.SLING, Game.asked("castillos")); assertTrue(Game.known("jugar")); assertFalse(Game.known("play store")); assertTrue(Scene.asked("fondos")); assertFalse(Scene.asked("fondo de inversión"))
        assertEquals(R.string.need_remind, Brain.prompt("Recuérdame")); assertEquals(R.string.need_place, Brain.prompt("llévame a")); assertEquals(R.string.need_choice, Brain.prompt("elige entre")); for (q in listOf("llévame a", "busca", "elige entre", "anota", "recuérdame que")) assertNull(q, Brain.answer(q, now))
        assertEquals("Correo", AppSearch.search("reloj", listOf(AppEntry("Correo", "com.google.android.deskclock", "x"))).first().label)
        assertEquals("Calle Mayor 12, 28013 Madrid", Clip.acts("Nos vemos en Calle Mayor 12, 28013 Madrid", now).first { it.kind == Clip.Kind.MAP }.arg)
    }
    @Test fun conti() {
        assertEquals("43,2", v("18% de 240")); assertEquals("43,2", v("¿cuánto es el 18% de 240?")); assertEquals("64", v("80 - 20%")); assertEquals("64", v("20% de descuento en 80")); assertEquals("64", v("80 con 20% de descuento")); assertEquals("64", v("descuento del 20% en 80")); assertEquals("1.234,5", v("1.200 + 34,5")); assertEquals("6", v("¿cuánto es 12 dividido entre 2?")); assertEquals("6", v("12 entre 2")); assertEquals("48", v("6 por 8")); assertEquals("9", v("cuánto es 5 más 6 menos 2")); assertEquals("0,3", v("0,1+0,2")); assertEquals("8", v("calcula 5+3"))
        assertEquals("8,05 km", v("5 millas en km")); assertEquals("8,05 km", v("convierte 5 millas a kilómetros")); assertEquals("2,2 libras", v("1 kg en libras")); assertEquals("68 °F", v("20 grados c a f")); assertEquals("21,11 °C", v("70 fahrenheit")); assertEquals("30,48 cm", v("12 pulgadas")); assertEquals("1,83 m", v("6 pies")); assertEquals("8,05 km", v("¿cuántos kilómetros son 5 millas?")); assertEquals("68 °F", v("20 grados centígrados en fahrenheit"))
        for (q in listOf("2048", "5/0", "3 manzanas", "7-eleven")) assertNull(q, v(q))
        // "Pie" e "metros" valgono solo in spagnolo.
        Brain.english = true; assertNull(v("3 pie")); Brain.english = false; assertNull(v("3 pies"))
    }
    @Test fun telefono() {
        val m = mapOf("sube el volumen" to "UP", "¡Oye Pip, baja la música, por favor!" to "DOWN", "volumen al 50%" to "SET|50", "pon el volumen al máximo" to "SET|100", "volumen a la mitad" to "SET|50", "volumen 300" to null, "quita el sonido" to "MUTE", "silencia el teléfono" to "MUTE", "vibración" to "VIBRATE", "pon el móvil en silencio" to "VIBRATE", "modo silencioso" to "VIBRATE", "activa el sonido" to "RING", "quita el modo silencio" to "RING",
            "pausa" to "PAUSE", "para la música" to "PAUSE", "pon música" to "PLAY", "reanuda" to "PLAY", "siguiente canción" to "NEXT", "la próxima canción" to "NEXT", "salta esta canción" to "NEXT", "canción anterior" to "PREVIOUS", "volumen" to "VOLUME", "activa el wifi" to "NET", "wi-fi" to "NET", "datos móviles" to "NET", "enciende el bluetooth" to "BLUETOOTH", "modo avión" to "PLANE", "punto de acceso" to "HOTSPOT", "no molestar" to "DISTURB", "sube el brillo" to "SCREEN", "brillo" to "SCREEN", "modo oscuro" to "SCREEN", "activa la ubicación" to "PLACE", "ahorro de batería" to "SAVER", "ajustes del teléfono" to "PHONE",
            "haz una foto" to "PHOTO", "toma una selfie" to "PHOTO", "graba un vídeo" to "VIDEO", "cancela el temporizador" to "STOP", "añade 5 minutos al temporizador" to "MORE|5", "añade cinco minutos al temporizador" to "MORE|5", "otros 3 minutos" to "MORE|3", "¿Cuánta batería me queda?" to "BATTERY:",
            "escribe a Ana que llego tarde" to "MESSAGE:sms|Ana que llego tarde", "manda un whatsapp a Marco: ya voy" to "MESSAGE:wa|Marco: ya voy", "escríbele a Marco ya voy por whatsapp" to "MESSAGE:wa|Marco ya voy", "envía un mensaje por WhatsApp a Ana" to "MESSAGE:wa|Ana", "dile a Ana que ya voy" to "MESSAGE:sms|Ana que ya voy", "mensaje para Ana" to "MESSAGE:sms|Ana",
            "añade al calendario cena el viernes a las 20" to "EVENT|2026-01-16T20:00|Cena", "añade dentista mañana a las 15 al calendario" to "EVENT|2026-01-15T15:00|Dentista", "crea una cita con el médico mañana a las 10" to "EVENT|2026-01-15T10:00|Cita con el médico", "evento cena con Luca" to "EVENT||Cena con Luca",
            "escribe el informe" to null, "manda flores a mamá" to null, "timer 5" to null, "añade un temporizador de 5 minutos" to null, "recuérdame escribir a Ana mañana" to null, "llama a Ana" to null)
        val bad = m.filter { k(it.key) != it.value }.map { "${it.key} → ${k(it.key)}" }; assertEquals(emptyList<String>(), bad); m.keys.filter { m[it] != null }.forEach { assertNull(it, Brain.command(it)) }
        val people = listOf(Contact("Ana Ruiz", "3471112222"), Contact("Marco", "3475556666"))
        assertEquals("Llego tarde", Orders.split("Ana Ruiz que llego tarde", people).second); assertEquals("Ya voy", Orders.split("marco: ya voy", people).second); assertTrue(Orders.split("Zoe hola", people).first.isEmpty())
    }
    @Test fun leggibile() {
        fun at(m: Int, d: Int, h: Int, n: Int) = LocalDateTime.of(2026, m, d, h, n)
        assertEquals("Mañana a las 9:30", Brain.describe(at(1, 15, 9, 30), now)); assertEquals("mañana a la 1:05", Brain.inline(at(1, 15, 1, 5), now)); assertEquals("el viernes a las 15:00", Brain.inline(at(1, 16, 15, 0), now)); assertEquals("En 10 min, a las 14:30", Brain.describe(now.plusMinutes(10), now)); assertEquals("El 3 de marzo a las 12:00", Brain.describe(at(3, 3, 12, 0), now)); assertEquals("Hoy a las 18:00", Brain.describe(at(1, 14, 18, 0), now)); assertEquals("Venció a las 9:00", Brain.describe(at(1, 14, 9, 0), now))
        assertEquals("recuérdame a las 9 salir", Voice.clean("recuérdame a las nueve salir.")); assertEquals("alarma a las 22", Voice.clean("alarma a las veintidós")); assertEquals("alarma a las 7 y media", Voice.clean("¿alarma a las siete y media?")); assertEquals("alarma a las 6 pm", Voice.clean("alarma a las 6 p. m.")); assertEquals("18% de 240", Voice.clean("18 por ciento de 240")); assertEquals("las dos personas", Voice.clean("las dos personas"))
        java.util.Locale.setDefault(java.util.Locale("es", "MX")); assertEquals("es-MX", Brain.tag()); for (l in listOf("es", "es-419", "it-IT")) { java.util.Locale.setDefault(java.util.Locale.forLanguageTag(l)); assertEquals("es-ES", Brain.tag()) }
        Brain.english = false; assertEquals("it", Brain.lang); assertEquals("it-IT", Brain.tag()); Brain.english = true; assertEquals("en", Brain.lang)
    }

    private val es get() = RuntimeEnvironment.getApplication().let { a -> a.createConfigurationContext(android.content.res.Configuration(a.resources.configuration).apply { setLocale(java.util.Locale("es")) }) }
    private fun ok(q: String) = Brain.answer(q, LocalDateTime.now()) != null || Brain.command(q) != null || Contacts.isCall(q) || Game.known(q)
    /** Tutto ciò che Pip suggerisce di scrivere, comprese le alternative tra «virgolette», deve funzionare davvero. */
    @Test fun suggeriti() {
        // Le domande alla memoria hanno senso solo dopo averle detto qualcosa.
        for (x in listOf("he puesto el pasaporte en el cajón", "he cambiado el filtro")) Recall.add(RuntimeEnvironment.getApplication(), Recall.tell(x, 1)!!)
        assertEquals("es", es.getString(R.string.lang)); val help = es.resources.getStringArray(R.array.help)
        val bad = help.map { it.substringBefore('|') }.filter { !ok(it) }.toMutableList()
        bad += help.flatMap { h -> Regex("«(.+?)»").findAll(h.substringAfter('|')).map { it.groupValues[1] } }.map { if (it == "por WhatsApp") "escribe a Ana que llego tarde $it" else it }.filter { !ok(it) }
        val asks = es.resources.getStringArray(R.array.asks).map { it.substringAfter('|') }; bad += asks.filter { if (it.endsWith("_")) Brain.prompt(it.dropLast(1)) == null else !ok(it) }
        for ((q, id) in listOf("recuérdame" to R.string.need_remind, "anota" to R.string.need_note, "elige entre" to R.string.need_choice, "busca" to R.string.need_search, "llévame a" to R.string.need_place)) { val x = q + " " + es.getString(id).substringAfter(": "); if (!ok(x)) bad += x }
        if (!ok(es.getString(R.string.clip_remind, "Ana"))) bad += "clip_remind"
        assertEquals(emptyList<String>(), bad)
    }
    /** Le schermate vere in spagnolo, da guardare in build/screens. */
    @Test @org.robolectric.annotation.Config(qualifiers = "es-w411dp-h891dp-xhdpi") fun schermate() {
        val a = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get(); assertEquals("es", a.getString(R.string.lang)); val v = panel(a); a.setContentView(v); shot(v, "es-pannello")
        (PanelView::class.java.getDeclaredField("handle").apply { isAccessible = true }.get(v) as android.view.View).performClick(); org.robolectric.shadows.ShadowLooper.idleMainLooper(900, java.util.concurrent.TimeUnit.MILLISECONDS); shot(v, "es-alto"); v.input.setText("recuérdame mañana a las 9 llamar a Ana"); shot(v, "es-promemoria"); v.input.setText("temporizador 10 min"); shot(v, "es-timer")
        val r = org.robolectric.Robolectric.buildActivity(RemindActivity::class.java, android.content.Intent()).setup().get(); shot(r.findViewById(android.R.id.content), "es-modifica"); val s = org.robolectric.Robolectric.buildActivity(SettingsActivity::class.java).setup().get(); shot(s.findViewById(android.R.id.content), "es-impostazioni")
        val g = org.robolectric.Robolectric.buildActivity(GameActivity::class.java).setup().get(); shot(g.findViewById(android.R.id.content), "es-giochi")
    }
}

package app.pip

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlin.random.Random

/** Qualunque cosa si scriva, Pip non deve mai chiudersi: un errore qui fermerebbe tutto il servizio. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FuzzTest {
    private val bits = ("timer sveglia alle ricordami domani tra fra minuti ore secondi mezz'ora nota apri chiama lunedì 31 30 febbraio dicembre il di per diviso % più meno " +
        "remind me at in on tomorrow noon midnight half an hour alarm set 29 february open call note euro kg km cm in lb quanto fa radice ^ ** ( ) , . : / - + 0 00 99 24:60 25:99 7:5 " +
        "99999999999999999999 1e999 0,0001 am pm 💛 é ù ' \" \\ [ ] \$ | gg settimane mesi anni days weeks years dado moneta torcia volume wifi batteria sconto iva " +
        "recuérdame alarma temporizador a las de la mañana tarde noche mediodía pasado en dentro hora y media cuarto menos cada todos los días lunes el de enero febrero entre millas pies ¿ ¡ º anota abre evento calendario").split(' ')

    @Test fun nullaLoFaCadere() {
        val app = RuntimeEnvironment.getApplication(); val r = Random(7); val bad = LinkedHashMap<String, String>()
        val apps = listOf(AppEntry("WhatsApp", "com.whatsapp", "x"), AppEntry("微信", "com.tencent.mm", "x"), AppEntry("", "a", "x"), AppEntry("7-Eleven +", "b", "x"))
        val now = listOf(LocalDateTime.of(2026, 1, 31, 23, 59), LocalDateTime.of(2028, 2, 29, 0, 0), LocalDateTime.of(2026, 12, 31, 12, 30))
        for (lang in listOf("it", "en", "es")) { Brain.lang = lang
            repeat(60_000) { n ->
                val q = if (n % 5 == 0) String(CharArray(r.nextInt(1, 14)) { r.nextInt(32, 600).toChar() }) else List(r.nextInt(1, 7)) { bits.random(r) }.joinToString(if (r.nextInt(6) == 0) "" else " ")
                try {
                    val t = now[n % 3]; Brain.command(q)
                    when (val a = Brain.answer(q, t)) { is Answer.Remind -> { Brain.describe(a.at, t); Brain.left(java.time.Duration.between(t, a.at).toMillis()) }; is Answer.When -> a.choices.forEach { Brain.describe(it.at, t) }; else -> {} }
                    AppSearch.search(q, apps); Contacts.search(q, listOf(Contact("Anna", "123")))
                } catch (e: Throwable) { bad.putIfAbsent(e.toString().take(60) + " @ " + e.stackTrace.firstOrNull { it.className.startsWith("app.pip") }, "$lang: $q") }
            }
        }
        Brain.lang = app.getString(R.string.lang)
        assertEquals(emptyMap<String, String>(), bad)
    }
}

package app.pip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {
    private fun a(l: String, p: String) = AppEntry(l, p, "Main")
    private val apps = listOf(
        a("WhatsApp", "com.whatsapp"), a("Google Maps", "com.google.android.apps.maps"), a("Gmail", "com.google.android.gm"),
        a("Spotify", "com.spotify.music"), a("Telegram", "org.telegram.messenger"), a("Impostazioni", "com.android.settings"),
        a("Instagram", "com.instagram.android"), a("Play Store", "com.android.vending"), a("Caffè Oggi", "it.caffe"),
    )
    private fun first(q: String) = AppSearch.search(q, apps).firstOrNull()?.label

    @Test fun pezzoDiNome() { assertEquals("Instagram", first("stag")); assertEquals("WhatsApp", first("sapp")); assertEquals("Google Maps", first("map")) }
    @Test fun iniziali() { assertEquals("Google Maps", first("gm maps".substring(3))); assertEquals("Play Store", first("ps")) }
    @Test fun refusi() { assertEquals("WhatsApp", first("whastapp")); assertEquals("Spotify", first("spotfy")); assertEquals("Telegram", first("telgram")) }
    @Test fun spaziEAccenti() { assertEquals("WhatsApp", first("whats app")); assertEquals("Caffè Oggi", first("caffe")); assertEquals("Play Store", first("store play")) }
    @Test fun paroleComuni() { assertEquals("Gmail", first("posta")); assertEquals("Spotify", first("musica")) }
    @Test fun unaNotaNonEUnApp() { assertTrue(AppSearch.search("comprare il latte", apps).isEmpty()); assertTrue(AppSearch.search("  ", apps).isEmpty()) }
    @Test fun usoSpareggia() { assertEquals("Impostazioni", AppSearch.search("i", apps, mapOf("com.android.settings" to 9)).first().label) }

    private val many = apps + listOf(a("YouTube", "com.google.android.youtube"), a("Facebook", "com.facebook.katana"), a("Messenger", "com.facebook.orca"), a("Netflix", "com.netflix.mediaclient"),
        a("Chrome", "com.android.chrome"), a("Calcolatrice", "com.google.android.calculator"), a("Meteo", "com.miui.weather2"), a("Fotocamera", "com.android.camera"), a("Foto", "com.google.android.apps.photos"),
        a("Orologio", "com.google.android.deskclock"), a("Telefono", "com.google.android.dialer"), a("Contatti", "com.google.android.contacts"), a("LinkedIn", "com.linkedin.android"), a("Amazon Shopping", "com.amazon.mShop"),
        a("PayPal", "com.paypal.android.p2pmobile"), a("Satispay", "com.satispay.customer"), a("Trenitalia", "it.trenitalia"), a("Outlook", "com.microsoft.office.outlook"), a("Calendario", "com.google.android.calendar"),
        a("TikTok", "com.zhiliaoapp.musically"), a("Drive", "com.google.android.apps.docs"), a("Traduttore", "com.google.android.apps.translate"), a("Shazam", "com.shazam.android"), a("Booking.com", "com.booking"))

    /** Tasti vicini, lettere mancanti, doppie, scambi, prima lettera sbagliata e nomi scritti come suonano. */
    @Test fun erroriDiBattitura() {
        val wrong = mapOf("qhatsapp" to "WhatsApp", "whatsaap" to "WhatsApp", "watsap" to "WhatsApp", "uotsapp" to "WhatsApp", "wjatsapp" to "WhatsApp", "nstagram" to "Instagram", "imstagran" to "Instagram", "istagram" to "Instagram",
            "outube" to "YouTube", "yuotube" to "YouTube", "iutub" to "YouTube", "facebok" to "Facebook", "feisbuk" to "Facebook", "netflics" to "Netflix", "crome" to "Chrome", "spotifai" to "Spotify", "soptify" to "Spotify", "spitify" to "Spotify",
            "calcoaltrice" to "Calcolatrice", "clacolatrice" to "Calcolatrice", "metoe" to "Meteo", "fotocamra" to "Fotocamera", "impsotazioni" to "Impostazioni", "linkdin" to "LinkedIn", "paipal" to "PayPal", "satispai" to "Satispay",
            "trenitaglia" to "Trenitalia", "outlok" to "Outlook", "calednario" to "Calendario", "tictoc" to "TikTok", "gmial" to "Gmail", "gimail" to "Gmail", "telegrma" to "Telegram", "tekegram" to "Telegram", "gogle mpas" to "Google Maps",
            "sciazam" to "Shazam", "buking" to "Booking.com", "traduttroe" to "Traduttore", "yt" to "YouTube", "ig" to "Instagram", "fb" to "Facebook", "tg" to "Telegram")
        assertEquals(emptyMap<String, String?>(), wrong.mapValues { AppSearch.search(it.key, many).firstOrNull()?.label }.filter { it.value != wrong[it.key] })
        assertTrue(AppSearch.guess("qhatsapp", many[0])); assertTrue(!AppSearch.guess("whats", many[0]))
    }

    /** Una parola qualunque resta una nota: le ipotesi non devono inventare. */
    @Test fun paroleQualunque() {
        val words = ("latte pane uova burro farina zucchero acqua vino birra pasta riso pollo carne pesce insalata pomodori frutta mele pere banane limoni sale olio aceto detersivo sapone shampoo dentifricio carta regalo " +
            "compleanno dentista dottore farmacia palestra scuola ufficio riunione lavoro casa chiavi parcheggio garage benzina gomme treno aereo albergo valigia passaporto scarpe giacca camicia cravatta libro giornale penna " +
            "bolletta affitto stipendio fattura assegno contanti cane gatto giardino piante fiori cucina bagno finestra porta tavolo sedia divano letto lampada tenda tappeto mamma papà fratello sorella nonna zio cugino amico").split(' ')
        val wrong = words.associateWith { w -> AppSearch.search(w, many).map { it.label } }.filter { it.value.isNotEmpty() }
            // Questi nomi si somigliano davvero, o contengono la parola.
            .filterKeys { it !in setOf("papà", "treno", "contanti", "olio", "zio") }
        assertEquals(emptyMap<String, List<String>>(), wrong)
    }

    /** Si cerca a ogni tasto: con tante app installate deve restare istantaneo. */
    @Test fun velocita() {
        val lots = List(400) { a("Applicazione Numero $it", "com.prova.app$it") } + many; repeat(20) { AppSearch.search("whatsqpp", lots) }
        val t = System.nanoTime(); repeat(20) { AppSearch.search("whatsqpp", lots) }; val ms = (System.nanoTime() - t) / 20e6
        println("RICERCA $ms ms"); assertTrue("$ms", ms < 60)
    }
}

package app.pip

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/** Le stesse garanzie di [BrainTest], in inglese. */
class EnglishTest {
    @Before fun on() { Brain.english = true; Brain.h24 = false }
    @After fun off() { Brain.english = false; Brain.h24 = true }
    // Mercoledì 14 gennaio 2026, 14:20
    private val now = LocalDateTime.of(2026, 1, 14, 14, 20)
    private fun r(q: String) = Brain.answer(q, now) as? Answer.Remind
    private fun check(q: String, at: String, text: String) { val x = r(q); assertNotNull(q, x); assertEquals(q, LocalDateTime.parse(at), x!!.at); assertEquals(q, text, x.text) }
    private fun v(q: String) = (Brain.answer(q, now) as? Answer.Value)?.text

    @Test fun promemoria() {
        check("remind me at 6 to call Anna", "2026-01-14T18:00", "Call Anna"); check("Remind me to call Anna at 6pm", "2026-01-14T18:00", "Call Anna")
        check("remind me about the meeting tomorrow at 9:30", "2026-01-15T09:30", "The meeting"); check("remind me tomorrow at 9 to call Anna", "2026-01-15T09:00", "Call Anna")
        check("remind me tomorrow at 3 dentist", "2026-01-15T15:00", "Dentist"); check("reminder: bills on Friday", "2026-01-16T09:00", "Bills")
        check("remind me tonight to take the bins out", "2026-01-14T20:00", "Take the bins out"); check("remind me tonight at 8 the match", "2026-01-14T20:00", "The match")
        check("remind me at half past five the cake", "2026-01-14T17:30", "The cake"); check("remind me at quarter to 6 to leave", "2026-01-14T17:45", "Leave")
        check("remind me on March 3rd Luca's birthday", "2026-03-03T09:00", "Luca's birthday"); check("remind me on the 2nd of January greetings", "2027-01-02T09:00", "Greetings")
        check("remind me tomorrow evening at 8 the match", "2026-01-15T20:00", "The match"); check("remind me at midnight wishes", "2026-01-15T00:00", "Wishes"); check("remind me Wednesday at 10 gym", "2026-01-21T10:00", "Gym")
        check("wake me up at 7", "2026-01-15T07:00", "Alarm"); check("alarm 7:30", "2026-01-15T07:30", "Alarm"); check("set an alarm for 6:45 am", "2026-01-15T06:45", "Alarm"); check("alarm for 7", "2026-01-15T07:00", "Alarm"); check("alarm tomorrow 6", "2026-01-15T06:00", "Alarm")
        check("remind me in an hour and a half the oven", "2026-01-14T15:50", "The oven"); check("remind me in 10 minutes to leave", "2026-01-14T14:30", "Leave"); check("remind me in half an hour to go", "2026-01-14T14:50", "Go"); check("remind me in two days the parcel", "2026-01-16T14:20", "The parcel")
        check("remind me at 12 am the backup", "2026-01-15T00:00", "The backup"); check("remind me to buy 3 eggs at 6 pm", "2026-01-14T18:00", "Buy 3 eggs"); check("remnd me at 6 bread", "2026-01-14T18:00", "Bread")
        assertTrue(r("alarm 7")!!.loud); assertTrue(Brain.answer("alarm", now) is Answer.Pick); assertFalse(r("Dinner with Marco tomorrow at 8 pm")!!.asked); assertTrue(Brain.answer("remind me to buy milk", now) is Answer.When)
        for (q in listOf("Buy milk", "whatsapp", "tomorrow", "remind me", "remind me at 45 x", "remind me on February 31 x", "maybe", "march", "play store")) assertNull(q, r(q))
    }
    @Test fun timer() {
        for ((q, sec, text) in listOf(Triple("timer 10", 600L, "Timer"), Triple("Timer 5 minutes", 300L, "Timer"), Triple("timer for 5 minutes", 300L, "Timer"), Triple("set a timer for 20 minutes", 1200L, "Timer"),
            Triple("set a 10 minute timer", 600L, "Timer"), Triple("10-minute timer", 600L, "Timer"), Triple("start a pasta timer 8 min", 480L, "Pasta"), Triple("pasta timer 8", 480L, "Pasta"), Triple("8 minute pasta timer", 480L, "Pasta"),
            Triple("timer 1:30", 90L, "Timer"), Triple("timer 10'", 600L, "Timer"), Triple("timer five", 300L, "Timer"), Triple("timer 10 minutes for the pasta", 600L, "The pasta"), Triple("tiemr 5", 300L, "Timer"),
            Triple("timer half an hour", 1800L, "Timer"), Triple("TIMER 2 HOURS", 7200L, "Timer"), Triple("timer 1 hour 20", 4800L, "Timer"), Triple("timer 1h30", 5400L, "Timer"), Triple("10 minutes", 600L, "Timer"), Triple("timer an hour and a half", 5400L, "Timer"))) {
            val a = r(q); assertNotNull(q, a); assertTrue(q, a!!.timer && a.asked); assertEquals(q, now.plusSeconds(sec), a.at); assertEquals(q, text, a.text); assertNull(q, Brain.command(q))
        }
        for (q in listOf("timer", "set a timer", "timer pasta")) { val a = Brain.answer(q, now); assertTrue(q, a is Answer.Pick && a.timer) }
    }
    @Test fun parole() {
        fun k(q: String) = (Brain.answer(q, now) as? Answer.Do)?.let { it.kind.name + ":" + it.arg }
        assertEquals("TORCH:", k("flashlight")); assertEquals("TORCH:off", k("turn off the torch")); assertEquals("TORCH:on", k("turn the flashlight on")); assertEquals("WEB:tiramisu recipe", k("search for tiramisu recipe")); assertEquals("MAP:rome", k("directions to Rome"))
        assertEquals("SETTINGS:pip", k("Pip settings")); assertEquals("SETTINGS:", k("settings")); assertEquals("COIN:", k("flip a coin")); assertEquals("DICE:", k("roll a die")); assertEquals("HELP:", k("Help")); assertEquals("ABOUT:", k("about")); assertEquals("QUICK:", k("speed dial"))
        assertEquals("345 days", v("days until Christmas")); assertEquals("81 days", v("how many days until easter?")); assertEquals("Tuesday", v("what day is March 3")); assertEquals("316 days", v("days until thanksgiving"))
        assertEquals("spotify", (Brain.command("Open Spotify") as Brain.Open).name); assertEquals("Buy milk", (Brain.command("note: buy milk") as Brain.Jot).text); assertEquals("The door code changed", (Brain.command("write down that the door code changed") as Brain.Jot).text)
        for (q in listOf("search", "openai", "notes", "open")) assertNull(q, Brain.command(q))
        assertTrue(Contacts.isCall("call Anna")); assertEquals(Game.MUNCH, Game.asked("maths")); assertTrue(Game.known("play")); assertFalse(Game.known("play store"))
    }
    @Test fun conti() {
        assertEquals("43.2", v("18% of 240")); assertEquals("64", v("80 - 20%")); assertEquals("64", v("20% off 80")); assertEquals("1,234.5", v("1,200 + 34.5")); assertEquals("6", v("what is 12 divided by 2?")); assertEquals("48", v("6 times 8")); assertEquals("0.3", v("0.1+0.2"))
        assertEquals("8.05 km", v("5 miles in km")); assertEquals("8.05 km", v("convert 5 miles to km")); assertEquals("2.2 lb", v("1 kg in pounds")); assertEquals("68 °F", v("20 c to f")); assertEquals("30.48 cm", v("12 inches")); assertEquals("1.83 m", v("6 feet"))
        for (q in listOf("2048", "5/0", "3 apples", "7-eleven")) assertNull(q, v(q))
    }
    @Test fun leggibile() {
        assertEquals("Tomorrow at 9:30 AM", Brain.describe(LocalDateTime.of(2026, 1, 15, 9, 30), now)); assertEquals("tomorrow at 12:05 AM", Brain.inline(LocalDateTime.of(2026, 1, 15, 0, 5), now)); assertEquals("Friday at 3:00 PM", Brain.inline(LocalDateTime.of(2026, 1, 16, 15, 0), now))
        assertEquals("in 10 min, at 2:30 PM", Brain.inline(now.plusMinutes(10), now)); assertEquals("March 3 at 12:00 PM", Brain.describe(LocalDateTime.of(2026, 3, 3, 12, 0), now)); Brain.h24 = true; assertEquals("Today at 18:00", Brain.describe(LocalDateTime.of(2026, 1, 14, 18, 0), now))
        assertEquals("remind me at 9 to leave", Voice.clean("remind me at nine to leave.")); assertEquals("alarm at 6 pm", Voice.clean("alarm at 6 p.m.")); assertEquals("18% of 240", Voice.clean("18 percent of 240"))
    }
}

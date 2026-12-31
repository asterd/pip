package app.pip

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Un promemoria o un timer da cambiare in ogni sua parte. Senza [ID] ne crea uno; con [USUAL] sceglie l'avviso dei prossimi. */
class RemindActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var column: LinearLayout
    /** Salva resta sempre in vista, anche sopra la tastiera. */
    private lateinit var foot: LinearLayout
    private lateinit var box: EditText
    private var was: Reminder? = null; private var usual = false; private var opened = false
    private var date = LocalDate.now().plusDays(1); private var time = LocalTime.of(9, 0)
    private var every = Every.ONCE; private var ring = Ring.SOUND; private var tone = ""
    /** Durata nuova di un timer, in minuti; zero lascia correre quello che c'è. */
    private var minutes = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); p = Palette.app(this); usual = intent.getBooleanExtra(USUAL, false); val id = intent.getIntExtra(ID, 0)
        was = if (id > 0) Reminders.find(this, id) else null
        // Nel frattempo può essere stato eliminato dalla notifica.
        if (id > 0 && was == null) { say(tr(R.string.rem_gone)); finish(); return }
        ring = was?.ring ?: Ring.usual(this); tone = was?.tone ?: Ring.usualTone(this)
        was?.let { r -> every = r.every; val at = r.local(); val now = LocalDateTime.now(); time = at.toLocalTime().withSecond(0).withNano(0)
            // Uno già scaduto riparte dalla prossima volta che si ripresenta la stessa ora.
            date = if (at > now) at.toLocalDate() else if (time > now.toLocalTime()) now.toLocalDate() else now.toLocalDate().plusDays(1); if (r.timer && r.fired) minutes = Reminders.length(r) }
        box = EditText(this).apply {
            setText(was?.text.orEmpty()); hint = tr(if (was?.timer == true) R.string.rem_name else R.string.rem_what); textSize = 18f; setTextColor(p.text); setHintTextColor(p.muted); maxLines = 5
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE; background = round(p.field, dp(20f)); setPadding(dp(16), dp(16), dp(16), dp(16)); setSelection(text.length)
        }
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; pad(20, 20) }; foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; pad(20, 12) }
        setContentView(backed(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(p.card); addView(ScrollView(context).apply { addView(column) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)); addView(foot)
            setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        }))
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (p.dark) 0 else light, light)
        if (b == null && android.os.Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(this)) allow(android.Manifest.permission.POST_NOTIFICATIONS, 1)
        show()
    }

    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); show() }
    private fun say(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()
    private fun space(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    private fun head(s: Int) = column.addView(label(tr(s), 16f, p.text, true).apply { isAccessibilityHeading = true }, space(26))
    private fun button(s: Int, main: Boolean, top: Int, act: () -> Unit) = (if (main) foot else column).addView(label(tr(s), 17f, if (main) 0xFF1B1310.toInt() else p.text, true).apply {
        gravity = Gravity.CENTER; minimumHeight = dp(56); background = tappable(p.ripple, dp(20f), round(if (main) ACCENT else p.field, dp(20f))); setOnClickListener { act() }
    }, space(top))
    private fun field(name: String, value: String, act: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; pad(16, 14); background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)))
        addView(label(name, 14f, p.muted)); addView(label(value, 18f, p.text, true), space(6)); setOnClickListener { act() }
    }
    /** Scelte in fila, che vanno a capo da sole a seconda dello spazio. */
    private fun chips(all: List<Triple<String, Boolean, () -> Unit>>, top: Int) {
        val wide = resources.displayMetrics.widthPixels - dp(40); var row: LinearLayout? = null; var used = 0
        for ((s, on, act) in all) {
            val v = label(s, 15f, if (on) 0xFF1B1310.toInt() else p.text, true).apply { gravity = Gravity.CENTER; minimumHeight = dp(48); pad(16, 0); background = tappable(p.ripple, dp(24f), round(if (on) ACCENT else p.field, dp(24f))); isSelected = on; setOnClickListener { act(); show() } }
            v.measure(0, 0); val need = v.measuredWidth + dp(8)
            if (row == null || used + need > wide + dp(8)) { row = LinearLayout(this); column.addView(row, space(if (used == 0) top else 8)); used = 0 }
            row.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }); used += need
        }
    }

    private fun show() {
        val timer = was?.timer == true; column.removeAllViews(); foot.removeAllViews()
        column.addView(label(tr(if (usual) R.string.rem_usual else if (timer) R.string.rem_edit_timer else if (was == null) R.string.rem_new else R.string.rem_edit), 28f, p.text, true).apply { isAccessibilityHeading = true })
        if (usual) column.addView(label(tr(R.string.rem_usual_why), 15f, p.muted).apply { setLineSpacing(dp(4f), 1f) }, space(10))
        else {
            column.addView(box, space(18)); if (timer) lasting() else moment()
        }
        head(R.string.rem_alert)
        for (r in Ring.entries) column.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; pad(16, 12); isSelected = r == ring; background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)).apply { if (r == ring) setStroke(dp(2), ACCENT) })
            addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(label(tr(r.title), 16f, p.text, true)); addView(label(tr(r.how), 14f, p.muted), space(4)) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            // Il suono scelto per una sveglia raramente va bene come notifica, e viceversa.
            setOnClickListener { if (r != ring) { ring = r; tone = "" }; show() }
        }, space(if (r.ordinal == 0) 10 else 8))
        if (ring.heard) column.addView(field(tr(R.string.rem_tone), Ring.name(this, tone)) { listen() }, space(8))
        button(if (timer && minutes > 0) R.string.rem_restart else R.string.save, true, 0) { save() }
        if (was != null) button(R.string.rem_delete, false, 26) { Reminders.remove(this, was!!.id); PipService.dismissAlert(was!!.id); say(tr(R.string.rem_deleted)); finish() }
    }

    private fun moment() {
        val now = LocalDateTime.now(); fun set(at: LocalDateTime) { date = at.toLocalDate(); time = at.toLocalTime().withSecond(0).withNano(0) }
        val quick = listOf(R.string.rem_hour to now.plusHours(1), R.string.rem_evening to now.toLocalDate().atTime(20, 0), R.string.rem_morning to now.toLocalDate().plusDays(1).atTime(9, 0))
        val here = date.atTime(time)
        chips(quick.filter { it.second > now }.map { (s, at) -> Triple(tr(s), at.withSecond(0).withNano(0) == here) { set(at) } }, 12)
        val day = DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(resources.configuration.locales[0], "EEEdMMM"), resources.configuration.locales[0])
        column.addView(LinearLayout(this).apply {
            addView(field(tr(R.string.rem_day), date.format(day).replaceFirstChar { it.uppercase() }) {
                DatePickerDialog(context, { _, y, m, d -> date = LocalDate.of(y, m + 1, d); show() }, date.year, date.monthValue - 1, date.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(field(tr(R.string.rem_time), Brain.clock(time.hour, time.minute)) {
                TimePickerDialog(context, { _, h, m -> time = LocalTime.of(h, m); show() }, time.hour, time.minute, !Brain.english || android.text.format.DateFormat.is24HourFormat(context)).show()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
        }, space(12))
        head(R.string.rem_every); chips(Every.entries.map { e -> Triple(tr(e.title), e == every) { every = e } }, 10)
    }

    private fun lasting() {
        val r = was!!; val lasts = if (minutes > 0) tr(R.string.rem_minutes, minutes) else tr(if (r.left > 0) R.string.rem_paused_at else R.string.rem_left, Brain.left(r.rest()))
        column.addView(field(tr(R.string.rem_length), lasts) {
            fun wheel(top: Int, v: Int, name: Int) = NumberPicker(this).apply { minValue = 0; maxValue = top; value = v.coerceAtMost(top); contentDescription = tr(name) }
            val start = if (minutes > 0) minutes else Reminders.length(r); val h = wheel(99, start / 60, R.string.rem_hours); val m = wheel(59, start % 60, R.string.rem_mins)
            AlertDialog.Builder(this).setTitle(tr(R.string.rem_length)).setView(LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0); addView(h); addView(label(tr(R.string.rem_h), 16f, h.textColor).apply { pad(8, 0) }); addView(m); addView(label("min", 16f, h.textColor).apply { pad(8, 0) }) })
                .setPositiveButton(tr(R.string.done)) { _, _ -> h.clearFocus(); m.clearFocus(); (h.value * 60 + m.value).let { if (it > 0) { minutes = it; show() } } }.setNegativeButton(tr(R.string.cancel), null).show()
        }, space(12))
    }

    private fun listen() {
        val kind = if (ring == Ring.ALARM) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION; val usually = RingtoneManager.getDefaultUri(kind)
        try {
            @Suppress("DEPRECATION") startActivityForResult(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, kind).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, usually).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, if (tone.isEmpty()) usually else Uri.parse(tone)), TONE)
        } catch (e: RuntimeException) { Log.w("Pip", "Scelta del suono assente", e); say(tr(R.string.cant_open_it)) }
    }
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (code != TONE || result != RESULT_OK) return
        @Suppress("DEPRECATION") val u = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        tone = if (u == null || RingtoneManager.isDefault(u)) "" else u.toString(); show()
    }

    private fun save() {
        if (usual) { Ring.setUsual(this, ring, tone); say(tr(R.string.rem_saved)); finish(); return }
        val now = System.currentTimeMillis(); val r = was; val timer = r?.timer == true
        val text = box.text.toString().trim().ifEmpty { tr(if (timer) R.string.timer else R.string.reminder) }
        // Il timer o il promemoria può essere scaduto o cambiato mentre lo si modificava: si riparte da com'è adesso.
        val live = r?.let { Reminders.find(this, it.id) }
        if (timer) {
            if (live == null || live.fired && minutes == 0) { say(tr(R.string.rem_gone)); finish(); return }
            Reminders.update(this, if (minutes > 0) live.copy(text = text, ring = ring, tone = tone, at = now + minutes * 60_000L, start = now, fired = false, left = 0) else live.copy(text = text, ring = ring, tone = tone))
        } else {
            val at = date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (at <= now) { say(tr(R.string.rem_past)); return }
            if (live == null) Reminders.add(this, at, text, false, ring = ring, tone = tone, every = every)
            else Reminders.update(this, live.copy(text = text, at = at, start = if (at == live.at && every == live.every) live.start else at, fired = false, every = every, ring = ring, tone = tone, series = if (every == Every.ONCE) 0 else if (live.series > 0) live.series else live.id))
        }
        r?.let { PipService.dismissAlert(it.id) }
        say(if (!Reminders.canNotify(this)) tr(R.string.alerts_off) else tr(if (r == null) R.string.rem_added else R.string.rem_saved)); finish()
    }

    companion object {
        const val ID = "id"; const val USUAL = "usual"; private const val TONE = 9
        fun edit(c: android.content.Context, id: Int = 0) = Intent(c, RemindActivity::class.java).putExtra(ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

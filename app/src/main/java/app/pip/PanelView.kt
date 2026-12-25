package app.pip

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Typeface
import android.net.Uri
import android.os.BatteryManager
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.SpannableString
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min

interface PanelHost {
    val notes: NoteStore
    fun launch(app: AppEntry)
    fun icon(app: AppEntry, done: (Bitmap) -> Unit)
    fun grantUsage()
    fun start(i: Intent)
    val canListen: Boolean
    fun listen(on: Boolean)
    /** Come ascoltare quando l'italiano non è già sul telefono. */
    fun voiceChoice(download: Boolean)
    fun closed()
}

class PanelView(ctx: Context, private val host: PanelHost) : FrameLayout(ctx) {
    private val p = Palette(ctx)
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val ease = PathInterpolator(.2f, .9f, .25f, 1f)

    /** Velo dietro la scheda, animato a parte: niente sfocatura da spegnere di colpo. */
    private val scrim = android.graphics.drawable.ColorDrawable(0x99000000.toInt())
    private var veil: android.animation.ValueAnimator? = null
    val pip = PipView(ctx)
    var vibe = mood(ctx)
        set(v) { field = v; note = null; render() }
    /** Frase del momento, finché non si scrive altro. */
    private var note: String? = null
    private var people = emptyList<Contact>()
    private val quick = Quick.all(ctx)
    /** Lente nella schermata iniziale, freccia per tornarci da tutte le altre. */
    private val lead = ImageView(ctx)
    private var answer: Answer? = null
    private var command: Brain.Command? = null
    private var undoReminder: Reminder? = null
    private val clocks = ArrayList<() -> Unit>()
    private val says = ctx.label(vibe.hello(ctx), 16f, Color.WHITE, true)
    private val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = object : ScrollView(ctx) {
        override fun onMeasure(w: Int, h: Int) =
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(min(MeasureSpec.getSize(h), context.dp(380)), MeasureSpec.AT_MOST))
    }
    val input = EditText(ctx)
    private val save = ImageView(ctx)
    private val mic = ImageView(ctx)
    private var hearing = false
    private var voiceAsk: Boolean? = null
    private val sheet = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    private var apps = emptyList<AppEntry>()
    private var usage = Usage(emptyList(), emptyMap())
    private var usageGranted = true
    private var loaded = false
    private var results = emptyList<AppEntry>()
    private var editing: Note? = null
    private var undo: Pair<Int, Note>? = null
    private var closing = false

    init {
        background = scrim
        setOnClickListener { close() }
        contentDescription = tr(R.string.close_pip)

        val head = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(pip, LinearLayout.LayoutParams(ctx.dp(128), ctx.dp(120)))
            pip.setOnClickListener { cuddle() }
            pip.setOnLongClickListener {
                pip.skin = pip.skin.next(); Skin.choose(ctx, pip.skin); pip.wave()
                say(tr(R.string.new_look, tr(pip.skin.title)))
                true
            }
            says.maxLines = 3
            says.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
            petting()
            addView(says, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = ctx.dp(8); marginEnd = ctx.dp(8) })
            fun round(icon: Int, name: String, act: () -> Unit) = addView(ImageView(ctx).apply {
                setImageResource(icon); imageTintList = ColorStateList.valueOf(Color.WHITE); scaleType = ImageView.ScaleType.CENTER
                background = tappable(0x33FFFFFF, ctx.dp(24f), round(0x26FFFFFF, ctx.dp(24f))); contentDescription = name
                setOnClickListener { act() }
            }, LinearLayout.LayoutParams(ctx.dp(46), ctx.dp(46)).apply { marginEnd = ctx.dp(8) })
            round(R.drawable.ic_play, tr(R.string.games)) { play() }
            round(R.drawable.ic_tune, tr(R.string.settings)) { settings() }
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = round(p.card, ctx.dp(28f))
            isClickable = true
            setPadding(ctx.dp(12), ctx.dp(20), ctx.dp(12), ctx.dp(12))
        }
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(list)
        card.addView(scroll, LinearLayout.LayoutParams(match, 0, 1f).apply { height = wrap })
        card.addView(field(), LinearLayout.LayoutParams(match, wrap).apply { topMargin = ctx.dp(10) })

        // Le zampe di Pip scendono sul bordo della scheda: la testata si sovrappone e resta davanti.
        sheet.addView(head, LinearLayout.LayoutParams(match, ctx.dp(120)).apply { marginStart = ctx.dp(16) })
        sheet.addView(card, LinearLayout.LayoutParams(match, 0, 1f).apply { height = wrap; topMargin = -ctx.dp(17.3f).toInt() })
        head.elevation = 1f
        head.clipChildren = false
        head.outlineProvider = null
        sheet.clipChildren = false
        addView(sheet, LayoutParams(min(ctx.resources.displayMetrics.widthPixels - ctx.dp(20), ctx.dp(480)), wrap, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        render()
    }

    private fun field() = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = round(p.field, context.dp(20f))
        minimumHeight = context.dp(54)
        addView(lead.apply { scaleType = ImageView.ScaleType.CENTER; background = tappable(p.ripple, context.dp(20f)) }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)).apply { marginStart = context.dp(3) })
        input.apply {
            hint = tr(R.string.input_hint)
            setHintTextColor(p.muted); setTextColor(p.text); textSize = 16f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setHorizontallyScrolling(false); maxLines = 4
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(context.dp(3), context.dp(12), context.dp(12), context.dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { undo = null; undoReminder = null; if (!s.isNullOrBlank()) { note = null; voiceAsk = null }; idle(); render() }
            })
            setOnEditorActionListener { _, _, e ->
                if (e == null || e.action == KeyEvent.ACTION_DOWN) submit()
                true
            }
        }
        addView(input, LinearLayout.LayoutParams(0, wrap, 1f))
        save.apply {
            imageTintList = ColorStateList.valueOf(0xFF1B1310.toInt())
            background = tappable(0x33000000, context.dp(16f), round(ACCENT, context.dp(16f)))
            scaleType = ImageView.ScaleType.CENTER
            // Se Pip ha capito un comando, il tasto lo esegue; altrimenti salva una nota.
            setOnClickListener { if (understood()) submit() else saveNote() }
        }
        mic.apply {
            scaleType = ImageView.ScaleType.CENTER
            setOnClickListener {
                if (hearing) { host.listen(false); voiceEnded(tr(R.string.voice_stopped)) } else host.listen(true)
            }
        }
        addView(mic, LinearLayout.LayoutParams(context.dp(48), context.dp(48)).apply { marginEnd = context.dp(3) })
        addView(save, LinearLayout.LayoutParams(context.dp(48), context.dp(48)).apply { marginEnd = context.dp(3) })
    }

    // ---- Voce ----

    fun listening() { voiceAsk = null; hearing = true; input.setText(""); note = tr(R.string.listening); render(); performHapticFeedback(HapticFeedbackConstants.GESTURE_START) }

    fun voiceEnded(s: String) { hearing = false; voiceAsk = null; note = s; render(); says.text = s }

    fun askVoice(download: Boolean) { hearing = false; input.setText(""); voiceAsk = download; render() }

    fun heard(t: String, done: Boolean) {
        if (closing) return
        if (done) hearing = false
        input.setText(t); input.setSelection(input.length())
        if (!done) { pip.mood(PipView.Mood.LISTENING); return }
        // Le azioni innocue partono da sole; promemoria e chiamate aspettano una conferma.
        val a = answer
        when {
            command is Brain.Jot -> saveNote()
            command is Brain.Open && results.isNotEmpty() -> open(results.first())
            a is Answer.Remind && a.timer -> remind(a)
            a is Answer.Do && !plainSettings(a) -> perform(a)
            Game.known(t) -> play(Game.asked(t))
        }
    }

    fun setData(apps: List<AppEntry>, usage: Usage, granted: Boolean, people: List<Contact> = emptyList()) {
        // I numeri rapidi si trovano anche senza il permesso Contatti.
        this.people = (quick + people).distinctBy { Quick.key(it.number) to it.name }; this.apps = apps; this.usage = usage; usageGranted = granted; loaded = true
        render()
    }

    private var cuddles = 0
    private fun cuddle() {
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        pip.cuddle(); if (cuddles % 3 == 2) pip.act(PipView.Act.FLIP)
        say(resources.getStringArray(R.array.cuddles).let { it[cuddles++ % it.size] }); idle()
    }

    private fun say(s: String) { note = s; says.text = s }

    /** Il dito che scorre su Pip è una carezza: fa le fusa finché dura. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun petting() {
        var x = 0f; var y = 0f; var path = 0f; var on = false
        pip.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x = e.x; y = e.y; path = 0f; on = false }
                MotionEvent.ACTION_MOVE -> {
                    path += abs(e.x - x) + abs(e.y - y); x = e.x; y = e.y
                    if (!on && path > context.dp(16f)) { on = true; v.cancelLongPress(); v.isPressed = false; say(tr(R.string.purr)) }
                    if (on) { pip.pet(); if (path > context.dp(22f)) { path = context.dp(16f); v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (on) { v.isPressed = false; idle(); return@setOnTouchListener true }
            }
            on
        }
    }

    /** Finché non si scrive, Pip si dà da fare: una scenetta ogni tanto, mai due uguali di fila. */
    private val bored = Runnable { if (query().isEmpty() && !hearing && !closing) { pip.act(); idle(kotlin.random.Random.nextLong(6_500, 10_500)) } }
    private fun idle(wait: Long = 5_000) { removeCallbacks(bored); postDelayed(bored, wait) }

    private val tick = object : Runnable {
        override fun run() {
            clocks.toList().forEach { it() }
            // Allineato al secondo, così il conto alla rovescia scorre regolare.
            postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); idle(2_800); post(tick) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(bored); removeCallbacks(tick) }

    private fun settings() { host.start(Intent(context, SettingsActivity::class.java)); close() }
    private fun play(g: Game? = null) { host.start(Intent(context, GameActivity::class.java).putExtra("game", g?.name)); close() }

    private fun remind(r: Answer.Remind) {
        // "Tra 10 min" vale da quando si conferma, non da quando si è finito di scrivere.
        val fresh = (Brain.answer(query(), LocalDateTime.now()) as? Answer.Remind)?.takeIf { it.text == r.text } ?: r
        val saved = Reminders.add(context, fresh.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), r.text, r.timer, r.loud)
        if (r.timer) Habits.usedTimer(context, ((saved.at - System.currentTimeMillis() + 30_000) / 60_000).toInt())
        input.setText("")
        performHapticFeedback(HapticFeedbackConstants.CONFIRM); pip.react(PipView.Mood.HAPPY)
        say(if (r.timer) tr(R.string.timer_started) else if (Reminders.canNotify(context) || PipService.running) tr(R.string.will_remind, Brain.inline(saved.local(), LocalDateTime.now()))
            else tr(R.string.saved_no_alerts))
        scroll.scrollTo(0, 0)
    }

    private fun copy(v: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pip", v))
        performHapticFeedback(HapticFeedbackConstants.CONFIRM); pip.react(PipView.Mood.HAPPY); say(tr(R.string.copied))
    }

    private fun query() = input.text.toString().trim()

    private fun submit() {
        if (query().isEmpty()) return
        val first = results.firstOrNull(); val a = answer
        when {
            editing != null || command is Brain.Jot -> saveNote()
            a is Answer.Remind && a.asked -> remind(a)
            a is Answer.When -> remind(a.choices.first())
            a is Answer.Pick -> { says.text = if (a.timer) tr(R.string.pick_duration) else tr(R.string.pick_time); pip.react(PipView.Mood.PUZZLED) }
            a is Answer.Do && !(plainSettings(a) && first != null) -> perform(a)
            a is Answer.Value -> copy(a.text)
            Game.known(query()) -> play(Game.asked(query()))
            first != null -> open(first)
            Contacts.isCall(query()) && Contacts.search(query(), people).isNotEmpty() -> dial(Contacts.search(query(), people).first())
            else -> saveNote()
        }
    }

    private fun open(a: AppEntry) { performHapticFeedback(HapticFeedbackConstants.CONFIRM); host.launch(a); close() }

    private fun saveNote() {
        val t = (command as? Brain.Jot)?.text ?: query(); if (t.isEmpty()) return
        val e = editing
        if (e != null) host.notes.update(e.id, t) else host.notes.add(t)
        editing = null
        input.setText("")
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        pip.act(PipView.Act.TYPE)
        say(if (e != null) tr(R.string.note_updated) else tr(R.string.note_saved))
        scroll.scrollTo(0, 0)
    }

    private fun understood(): Boolean {
        val a = answer
        return editing == null && (command is Brain.Jot || Game.known(query()) || a != null && (a as? Answer.Remind)?.asked != false ||
            Contacts.isCall(query()) && Contacts.search(query(), people).isNotEmpty())
    }

    /** "Impostazioni" da solo può voler dire quelle del telefono. */
    private fun plainSettings(a: Answer.Do) = a.kind == Answer.Kind.SETTINGS && a.arg.isEmpty()

    private fun perform(a: Answer.Do) {
        fun tell(s: String) { input.setText(""); say(s); pip.react(PipView.Mood.HAPPY); performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
        when (a.kind) {
            Answer.Kind.TORCH -> tell(Torch.set(context, when (a.arg) { "on" -> true; "off" -> false; else -> !Torch.on }))
            Answer.Kind.COIN -> tell(if (kotlin.random.Random.nextBoolean()) tr(R.string.heads) else tr(R.string.tails))
            Answer.Kind.DICE -> tell(tr(R.string.rolled, kotlin.random.Random.nextInt(1, 7)))
            Answer.Kind.SETTINGS -> settings()
            Answer.Kind.HABITS -> { host.start(Intent(context, HabitsActivity::class.java)); close() }
            Answer.Kind.QUICK -> configure()
            Answer.Kind.HELP -> showHelp(true)
            Answer.Kind.ABOUT -> { host.start(Intent(context, AboutActivity::class.java)); close() }
            Answer.Kind.WEB -> { host.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(a.arg)))); close() }
            Answer.Kind.MAP -> { host.start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a.arg)))); close() }
        }
    }

    private var help = false; private var tried = false
    private fun showHelp(on: Boolean) { help = on; tried = false; input.setText(""); if (on) context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0); render(); scroll.scrollTo(0, 0) }

    /** Un passo indietro: dall'esempio all'elenco, dall'elenco all'inizio, dall'inizio si chiude. */
    fun back() {
        when {
            closing -> {}
            help -> showHelp(false)
            query().isNotEmpty() && !hearing -> showHelp(tried)
            else -> close()
        }
    }

    private fun helpRows() {
        says.text = tr(R.string.help_intro)
        list.addView(row(R.drawable.ic_back, tr(R.string.back_to_menu), p.accentText) { back() })
        resources.getStringArray(R.array.help).map { it.substringBefore('|') to it.substringAfter('|') }
            .forEach { (q, what) -> list.addView(big(R.drawable.ic_go, q.replaceFirstChar { it.uppercase() }, what, false) { input.setText(q); input.setSelection(q.length); tried = true; keyboard() }) }
    }

    private fun dial(c: Contact) { host.start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", c.number, null))); close() }

    private fun render() {
        val q = query()
        if (q.isEmpty() && editing != null) editing = null
        save.visibility = if (q.isEmpty() || hearing) GONE else VISIBLE
        mic.visibility = if (hearing || q.isEmpty() && host.canListen) VISIBLE else GONE
        mic.setImageResource(if (hearing) R.drawable.ic_close else R.drawable.ic_mic)
        mic.contentDescription = if (hearing) tr(R.string.stop_listening) else tr(R.string.dictate)
        mic.imageTintList = ColorStateList.valueOf(if (hearing) 0xFF1B1310.toInt() else p.accentText)
        mic.background = tappable(p.ripple, context.dp(16f), if (hearing) round(ACCENT, context.dp(16f)) else null)
        command = if (editing == null) Brain.command(q) else null
        val find = (command as? Brain.Open)?.name ?: q
        save.setImageResource(if (editing != null) R.drawable.ic_check else R.drawable.ic_plus)
        list.removeAllViews(); clocks.clear(); if (q.isNotEmpty()) help = false
        val away = (help || q.isNotEmpty()) && !hearing
        lead.setImageResource(if (away) R.drawable.ic_back else R.drawable.ic_search); lead.imageTintList = ColorStateList.valueOf(if (away) p.text else p.muted)
        lead.contentDescription = if (away) tr(R.string.back) else tr(R.string.search); lead.setOnClickListener { if (away) back() else keyboard() }
        results = if (editing != null || command is Brain.Jot) emptyList() else AppSearch.search(find, apps, usage.counts)
        if (command == null && editing == null && results.isEmpty()) Regex("^(?:nota|note)\\s+(.+)$", RegexOption.IGNORE_CASE).find(q)?.let { command = Brain.Jot(it.groupValues[1].replaceFirstChar { c -> c.uppercase() }) }
        answer = if (editing != null || q.isEmpty() || command != null) null else Brain.answer(q, LocalDateTime.now())
        if (answer != null && answer !is Answer.Value && answer !is Answer.Pick && answer !is Answer.Do && (answer as? Answer.Remind)?.asked != false) results = emptyList()
        if (editing == null) {
            val a = answer; val run = understood()
            save.setImageResource(when { !run -> R.drawable.ic_plus; a is Answer.Remind && a.timer || a is Answer.Pick && a.timer -> R.drawable.ic_timer
                a is Answer.Remind || a is Answer.When || a is Answer.Pick -> R.drawable.ic_bell; a is Answer.Value -> R.drawable.ic_check; else -> R.drawable.ic_go })
            save.contentDescription = if (run) tr(R.string.run) else tr(R.string.save_as_note)
        } else save.contentDescription = tr(R.string.save)
        when {
            help && q.isEmpty() && !hearing && voiceAsk == null -> { pip.mood(PipView.Mood.CALM); helpRows() }
            editing != null -> { pip.mood(PipView.Mood.READING); says.text = tr(R.string.edit_note); notes() }
            voiceAsk != null && q.isEmpty() -> voiceRows(voiceAsk!!)
            q.isEmpty() -> { pip.mood(if (hearing) PipView.Mood.LISTENING else vibe.mood); says.text = note ?: vibe.hello(context); reminders(); recents(); rapid(); people(); notes(); list.addView(row(R.drawable.ic_go, tr(R.string.what_to_ask), p.muted) { showHelp(true) }) }
            else -> {
                val found = if (command != null) emptyList() else Contacts.search(q, people); val a = answer; val game = Game.known(q)
                val lost = results.isEmpty() && loaded && a == null && found.isEmpty() && !game && command !is Brain.Jot
                pip.mood(if (lost) PipView.Mood.PUZZLED else PipView.Mood.READING)
                pip.lookAt(-.4f + q.length / 14f)
                says.text = when {
                    a is Answer.Remind && a.timer -> tr(R.string.ask_timer)
                    a is Answer.Pick -> if (a.timer) tr(R.string.ask_long) else tr(R.string.ask_hour)
                    a is Answer.Do && !plainSettings(a) -> tr(R.string.right_away)
                    a is Answer.Remind && a.asked -> tr(R.string.ask_remind)
                    a is Answer.Remind -> tr(R.string.ask_remind_too)
                    a is Answer.When -> tr(R.string.ask_when)
                    a is Answer.Value -> tr(R.string.result)
                    command is Brain.Jot -> tr(R.string.ask_note)
                    game -> tr(R.string.lets_play)
                    lost -> tr(R.string.no_results)
                    results.isNotEmpty() && found.isEmpty() && AppSearch.guess(find, results.first()) -> tr(R.string.maybe)
                    results.size + found.size == 1 -> if (results.isEmpty()) tr(R.string.found) else tr(R.string.found_app)
                    else -> tr(R.string.found_some)
                }
                val now = LocalDateTime.now()
                when (a) {
                    is Answer.Remind -> if (a.timer) list.addView(big(R.drawable.ic_timer, tr(R.string.start_timer, Brain.left(java.time.Duration.between(now, a.at).toMillis())), a.text.takeIf { it != "Timer" }) { remind(a) }) else if (a.asked) list.addView(big(R.drawable.ic_bell, Brain.describe(a.at, now), a.text) { remind(a) })
                    is Answer.When -> a.choices.forEachIndexed { i, c -> list.addView(big(R.drawable.ic_bell, Brain.describe(c.at, now), if (i == 0) c.text else null, i == 0) { remind(c) }) }
                    is Answer.Pick -> list.addView(chips(a))
                    is Answer.Do -> {
                        val (icon, head, sub) = when (a.kind) {
                            Answer.Kind.TORCH -> Triple(R.drawable.ic_go, if (a.arg == "off" || a.arg == "" && Torch.on) tr(R.string.torch_off) else tr(R.string.torch_on), null)
                            Answer.Kind.COIN -> Triple(R.drawable.ic_go, tr(R.string.flip_coin), null); Answer.Kind.DICE -> Triple(R.drawable.ic_go, tr(R.string.roll_die), null)
                            Answer.Kind.SETTINGS -> Triple(R.drawable.ic_tune, tr(R.string.settings), null); Answer.Kind.HABITS -> Triple(R.drawable.ic_go, tr(R.string.habits), null); Answer.Kind.QUICK -> Triple(R.drawable.ic_phone, tr(R.string.edit_quick), null); Answer.Kind.HELP -> Triple(R.drawable.ic_go, tr(R.string.what_to_ask), null); Answer.Kind.ABOUT -> Triple(R.drawable.ic_go, tr(R.string.about), null)
                            Answer.Kind.WEB -> Triple(R.drawable.ic_search, tr(R.string.search_web), a.arg); Answer.Kind.MAP -> Triple(R.drawable.ic_go, tr(R.string.open_maps), a.arg)
                        }
                        list.addView(big(icon, head, sub, !plainSettings(a) || results.isEmpty()) { perform(a) })
                    }
                    is Answer.Value -> list.addView(big(R.drawable.ic_check, a.text, tr(R.string.tap_copy)) { copy(a.text) })
                    null -> {}
                }
                if (game) { val g = Game.asked(q); list.addView(big(R.drawable.ic_play, tr(g?.title ?: R.string.games), tr(g?.how ?: R.string.four_games)) { play(g) }) }
                results.forEachIndexed { i, r -> list.addView(result(r, find, i == 0 && !game && (a == null || a is Answer.Remind || a is Answer.Do && plainSettings(a))) ) }
                found.forEach { c -> list.addView(big(R.drawable.ic_phone, c.name, c.number, false) { dial(c) }) }
                if (a is Answer.Remind && !a.asked) list.addView(big(R.drawable.ic_bell, Brain.describe(a.at, now), tr(R.string.remind_me), false) { remind(a) })
                list.addView(saveRow((command as? Brain.Jot)?.text ?: q))
            }
        }
    }

    /** Riga con titolo e dettaglio, per risposte, promemoria e contatti. */
    private fun big(icon: Int, head: String, sub: String?, first: Boolean = true, act: () -> Unit) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; pad(10, 8); minimumHeight = context.dp(56)
        background = tappable(p.ripple, context.dp(18f), if (first) round(p.field, context.dp(18f)) else null)
        addView(ImageView(context).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(p.accentText); scaleType = ImageView.ScaleType.CENTER }, LinearLayout.LayoutParams(context.dp(40), context.dp(40)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(context.label(head, if (first) 19f else 17f, p.text, first).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            if (sub != null) addView(context.label(sub, 14f, p.muted).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(4) })
        }, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = context.dp(14) })
        setOnClickListener { act() }
    }

    private fun voiceRows(download: Boolean) {
        pip.mood(PipView.Mood.CALM); says.text = tr(R.string.voice_how)
        if (download) list.addView(big(R.drawable.ic_mic, tr(R.string.voice_device), tr(R.string.voice_device_why)) { host.voiceChoice(true) })
        list.addView(big(R.drawable.ic_mic, tr(R.string.voice_service), tr(R.string.voice_service_why), !download) { host.voiceChoice(false) })
        list.addView(row(R.drawable.ic_close, tr(R.string.cancel), p.muted) { voiceAsk = null; render() })
    }

    private fun chips(a: Answer.Pick) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        // Le durate che usi più spesso prendono il posto di quelle classiche.
        val label = a.options.first().second.text
        val options = if (a.timer) Habits.timers(context).map { "$it min" to Answer.Remind(LocalDateTime.now().plusMinutes(it.toLong()), label, true, true) } else a.options
        options.chunked(3).forEach { part ->
            addView(LinearLayout(context).apply {
                part.forEachIndexed { i, (name, r) ->
                    addView(context.label(name, 17f, p.text, true).apply {
                        gravity = Gravity.CENTER; minimumHeight = context.dp(52); background = tappable(p.ripple, context.dp(18f), round(p.field, context.dp(18f)))
                        setOnClickListener {
                            // Le durate partono dal tocco, non da quando si è scritto "timer".
                            remind(if (a.timer) Answer.Remind(LocalDateTime.now().plusMinutes(name.substringBefore(' ').toLong()), r.text, true, true) else r)
                        }
                    }, LinearLayout.LayoutParams(0, wrap, 1f).apply { if (i > 0) marginStart = context.dp(8) })
                }
            }, LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(8) })
        }
    }

    /** Timer in corso: tempo rimasto, barra, +1 minuto e annulla. */
    private fun countdown(r: Reminder) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; background = round(p.field, context.dp(20f)); setPadding(context.dp(16), context.dp(10), context.dp(6), context.dp(14))
        val time = context.label("", 32f, p.text, true).apply { fontFeatureSettings = "tnum" }
        val bar = object : View(context) {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: android.graphics.Canvas) {
                val h = height.toFloat(); val f = ((r.at - System.currentTimeMillis()).toFloat() / (r.at - r.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                paint.color = p.ripple; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, paint)
                paint.color = ACCENT; if (f > 0) c.drawRoundRect(0f, 0f, maxOf(h, width * f), h, h / 2, h / 2, paint)
            }
        }
        val update = {
            time.text = Brain.left(r.at - System.currentTimeMillis()); bar.invalidate()
            if (r.at <= System.currentTimeMillis() && query().isEmpty() && Reminders.find(context, r.id)?.fired != false) post { render() }
        }
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(time); addView(context.label(r.text, 14f, p.muted).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(2) })
            }, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(context.label(tr(R.string.plus_minute), 15f, p.accentText, true).apply {
                gravity = Gravity.CENTER; minimumHeight = context.dp(48); pad(12, 0); background = tappable(p.ripple, context.dp(16f))
                setOnClickListener { Reminders.plus(context, r.id); render() }
            })
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_close); imageTintList = ColorStateList.valueOf(p.muted); scaleType = ImageView.ScaleType.CENTER
                contentDescription = tr(R.string.cancel_timer); background = tappable(p.ripple, context.dp(24f))
                setOnClickListener { Reminders.remove(context, r.id); undoReminder = r; render() }
            }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
        })
        addView(bar, LinearLayout.LayoutParams(match, context.dp(5)).apply { topMargin = context.dp(10); marginEnd = context.dp(10) })
        update(); clocks += update
    }

    private fun reminders() {
        val all = Reminders.all(context); val u = undoReminder
        if (all.isEmpty() && u == null) return
        list.addView(title(if (all.isNotEmpty() && all.all { it.timer }) tr(R.string.timers_title) else tr(R.string.reminders_title)))
        if (u != null) list.addView(row(R.drawable.ic_close, tr(R.string.reminder_deleted), p.accentText) { Reminders.restore(context, u); undoReminder = null; render() })
        all.filter { it.timer && !it.fired }.forEach { list.addView(countdown(it), LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(8) }) }
        all.filter { !it.timer || it.fired }.forEach { r ->
            list.addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; pad(8, 8)
                    addView(context.label(r.text, 16f, p.text).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                    val at = context.label(Brain.describe(r.local(), LocalDateTime.now()), 14f, p.accentText); clocks += { at.text = Brain.describe(r.local(), LocalDateTime.now()) }
                    addView(at, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(4) })
                }, LinearLayout.LayoutParams(0, wrap, 1f))
                addView(ImageView(context).apply {
                    setImageResource(if (r.fired) R.drawable.ic_check else R.drawable.ic_close); imageTintList = ColorStateList.valueOf(p.muted); scaleType = ImageView.ScaleType.CENTER
                    contentDescription = if (r.fired) tr(R.string.done) else tr(R.string.delete_reminder); background = tappable(p.ripple, context.dp(24f))
                    setOnClickListener { Reminders.remove(context, r.id); undoReminder = r; render() }
                }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
            })
        }
        list.addView(View(context), LinearLayout.LayoutParams(1, context.dp(12)))
    }

    private fun title(s: String) = context.label(s, 13f, p.muted, true).apply {
        setPadding(context.dp(8), context.dp(4), context.dp(8), context.dp(8)); isAccessibilityHeading = true
    }

    private fun recents() {
        if (!usageGranted && usage.recent.isEmpty()) {
            list.addView(title(tr(R.string.recent_apps)))
            list.addView(row(R.drawable.ic_plus, tr(R.string.allow_usage), p.accentText) { host.grantUsage() })
            return
        }
        val byPkg = apps.groupBy { it.pkg }
        val usual = usage.usual.mapNotNull { byPkg[it]?.first() }.take(5).takeIf { it.size >= 3 }.orEmpty()
        val recent = usage.recent.filter { p -> usual.none { it.pkg == p } }.mapNotNull { byPkg[it]?.first() }.take(if (usual.isEmpty()) 10 else 5)
        if (usual.isNotEmpty()) {
            list.addView(title(tr(R.string.usual_now)))
            list.addView(LinearLayout(context).apply { weightSum = 5f; usual.forEach { addView(tile(it), LinearLayout.LayoutParams(0, wrap, 1f)) } })
        }
        if (usual.isEmpty() || recent.isNotEmpty()) list.addView(title(tr(R.string.recent_apps)))
        if (usual.isNotEmpty() && recent.isEmpty()) return
        if (recent.isEmpty()) {
            // Altezza riservata mentre i dati arrivano, così la scheda non salta.
            list.addView(context.label(if (loaded) tr(R.string.apps_empty) else "", 15f, p.muted).apply { pad(8, 8); if (!loaded) minimumHeight = context.dp(168) })
        } else recent.chunked(5).forEach { chunk ->
            list.addView(LinearLayout(context).apply {
                weightSum = 5f
                chunk.forEach { addView(tile(it), LinearLayout.LayoutParams(0, wrap, 1f)) }
            })
        }
    }

    private fun configure() { host.start(Intent(context, QuickActivity::class.java)); close() }

    private fun rapid() {
        list.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(title(tr(R.string.quick)), LinearLayout.LayoutParams(0, wrap, 1f))
            if (quick.isNotEmpty()) addView(context.label(tr(R.string.edit), 13f, p.accentText, true).apply {
                gravity = Gravity.CENTER; minimumHeight = context.dp(40); pad(10, 0); background = tappable(p.ripple, context.dp(14f)); contentDescription = tr(R.string.edit_quick); setOnClickListener { configure() }
            })
        }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(6) })
        if (quick.isEmpty()) list.addView(row(R.drawable.ic_plus, tr(R.string.add_quick), p.accentText) { configure() })
        else quick.chunked(5).forEach { list.addView(faces(it) { c -> host.start(Quick.intent(context, c)); close() }) }
    }

    private fun people() {
        // Chi è già tra i numeri rapidi non si ripete.
        val calls = usage.calls.filter { c -> quick.none { Quick.key(it.number) == Quick.key(c.number) } }.take(5)
        if (calls.isEmpty()) return
        list.addView(title(tr(R.string.frequent)).apply { setPadding(paddingLeft, context.dp(12), paddingRight, context.dp(4)) })
        list.addView(faces(calls, ::dial))
    }

    private fun faces(all: List<Contact>, act: (Contact) -> Unit) = LinearLayout(context).apply {
            weightSum = 5f
            all.forEach { c ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; background = tappable(p.ripple, context.dp(18f)); pad(2, 8)
                    addView(initials(context, c.name, p, 48))
                    addView(context.label(c.name.substringBefore(' '), 12f, p.text).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(7) })
                    contentDescription = tr(R.string.call_name, c.name); setOnClickListener { act(c) }
                }, LinearLayout.LayoutParams(0, wrap, 1f))
            }
    }

    private fun tile(a: AppEntry) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        background = tappable(p.ripple, context.dp(18f)); pad(2, 8)
        addView(icon(a), LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
        addView(context.label(a.label, 12f, p.text).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(7) })
        setOnClickListener { open(a) }
    }

    private fun icon(a: AppEntry) = ImageView(context).apply {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        host.icon(a) { setImageBitmap(it) }
    }

    private fun result(a: AppEntry, q: String, first: Boolean) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; pad(10, 8)
        background = tappable(p.ripple, context.dp(18f), if (first) round(p.field, context.dp(18f)) else null)
        addView(icon(a), LinearLayout.LayoutParams(context.dp(40), context.dp(40)))
        val name = SpannableString(a.label)
        val at = a.norm.indexOf(AppSearch.normalize(q))
        if (at >= 0) name.setSpan(ForegroundColorSpan(p.accentText), at, at + q.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        addView(context.label(name, 17f, p.text, first).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
            LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = context.dp(14) })
        setOnClickListener { open(a) }
    }

    private fun saveRow(q: String) = row(R.drawable.ic_note, tr(R.string.save_note_as, q), p.muted) { saveNote() }

    private fun row(icon: Int, s: String, color: Int, act: () -> Unit) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; pad(10, 0); minimumHeight = context.dp(52)
        background = tappable(p.ripple, context.dp(18f))
        addView(ImageView(context).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(color); scaleType = ImageView.ScaleType.CENTER },
            LinearLayout.LayoutParams(context.dp(40), context.dp(40)))
        addView(context.label(s, 15f, color).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END },
            LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = context.dp(14) })
        setOnClickListener { act() }
    }

    private fun notes() {
        val all = host.notes.all()
        val u = undo
        if (all.isEmpty() && u == null) return
        list.addView(title(tr(R.string.notes)).apply { setPadding(paddingLeft, context.dp(16), paddingRight, context.dp(4)) })
        if (u != null) list.addView(row(R.drawable.ic_close, tr(R.string.note_deleted), p.accentText) {
            host.notes.restore(u.first, u.second); undo = null; render()
        })
        all.forEach { n ->
            list.addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = tappable(p.ripple, context.dp(14f), if (n.id == editing?.id) round(p.field, context.dp(14f)) else null)
                addView(context.label(n.text, 16f, p.text).apply {
                    maxLines = 3; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(context.dp(2f), 1f); pad(8, 12)
                }, LinearLayout.LayoutParams(0, wrap, 1f))
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_close); imageTintList = ColorStateList.valueOf(p.muted)
                    scaleType = ImageView.ScaleType.CENTER; contentDescription = tr(R.string.delete_note)
                    background = tappable(p.ripple, context.dp(24f))
                    setOnClickListener {
                        if (editing?.id == n.id) { editing = null; input.setText("") }
                        undo = host.notes.remove(n.id) to n; render()
                    }
                }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
                setOnClickListener {
                    editing = n; input.setText(n.text); input.setSelection(input.length()); keyboard()
                }
            })
        }
    }

    private fun keyboard() {
        input.requestFocus()
        context.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
    }

    fun enter() {
        if (vibe.mood != PipView.Mood.SLEEPY) pip.wave() else pip.yawn()
        fade(0, 255, 200) {}
        sheet.alpha = 0f
        sheet.translationY = context.dp(90f)
        sheet.animate().alpha(1f).translationY(0f).setDuration(340).setInterpolator(ease).start()
    }

    private fun fade(from: Int, to: Int, ms: Long, end: () -> Unit) {
        veil?.removeAllListeners(); veil?.cancel()
        scrim.alpha = from
        veil = android.animation.ValueAnimator.ofInt(from, to).apply {
            duration = ms; interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { scrim.alpha = it.animatedValue as Int }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) = end() })
            start()
        }
    }

    fun close() {
        if (closing) return
        closing = true
        if (hearing) { hearing = false; host.listen(false) }
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        pip.leave()
        // Scheda su un livello solo mentre sfuma, così le parti sovrapposte non si vedono in trasparenza.
        sheet.animate().alpha(0f).translationY(context.dp(56f)).setDuration(180).withLayer().start()
        fade(scrim.alpha, 0, 220) { sheet.alpha = 0f; host.closed() }
    }

    companion object {
        fun mood(c: Context): Vibe {
            val b = c.getSystemService(BatteryManager::class.java)
            val level = b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val v = Vibe.of(LocalDateTime.now().hour, level, b.isCharging)
            val feast = Outfit.hello(LocalDateTime.now().toLocalDate())
            return if (feast != null && v.mood == PipView.Mood.CALM) Vibe(v.mood, R.string.hello_feast, feast) else v
        }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) back(); return true }
        return super.dispatchKeyEvent(e)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val i: Insets = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
        setPadding(i.left, i.top, i.right, i.bottom + context.dp(10))
        return WindowInsets.CONSUMED
    }
}

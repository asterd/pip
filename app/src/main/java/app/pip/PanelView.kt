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
    /** Il pannello comincia a sfumare: da qui i tocchi vanno a ciò che sta sotto. */
    fun closing() {}
    fun closed()
}

class PanelView(ctx: Context, private val host: PanelHost) : FrameLayout(ctx) {
    private val p = Palette.panel(ctx)
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val ease = PathInterpolator(.2f, .9f, .25f, 1f)

    private var veil: android.animation.ValueAnimator? = null
    /** Lo sfondo scelto riempie la scheda; dietro ne resta l'atmosfera: una copia piccola, ferma e sfocata una volta sola. */
    private val chosen = Scene.of(ctx, Scene.PANEL)
    private val scenery = chosen?.takeIf { Scene.behind(ctx) }?.let { SceneView(ctx, it, 0x80000000.toInt(), 8).apply { running = false } }
    /** Si vede il telefono: ciò che sta fuori dalla scheda ha bisogno di un fondo suo per leggersi su qualunque app. */
    private val clear = chosen != null && scenery == null
    /** Velo dietro la scheda, animato a parte. Con lo sfondo solo nel riquadro è leggero: il telefono resta ben visibile. */
    private val scrim = android.graphics.drawable.ColorDrawable(if (clear) 0x66000000 else 0x99000000.toInt())
    val pip = PipView(ctx)
    var vibe = mood(ctx)
        set(v) { field = v; note = null; render() }
    /** Frase del momento, finché non si scrive altro. */
    private var note: String? = null
    /** Quello che Pip ha appena fatto: resta in cima, con il modo di tornare indietro. [id] è il promemoria o la nota appena creati. */
    private class Done(val icon: Int, val head: String, val sub: String?, val button: Int = 0, val id: Long? = null, val undo: () -> Unit = {}, val act: (() -> Unit)? = null)
    private var done: Done? = null
    private var toss: Toss? = null; private var tossed = ""; private var coins = IntArray(2)
    private var copiedValue: String? = null
    private var people = emptyList<Contact>()
    private val quick = Quick.all(ctx)
    /** Lente nella schermata iniziale, freccia per tornarci da tutte le altre. */
    private val lead = ImageView(ctx)
    private var answer: Answer? = null
    private var command: Brain.Command? = null
    private var undoReminder: Reminder? = null
    private val clocks = ArrayList<() -> Unit>()
    /** Il saluto si sceglie una volta: non cambia mentre si usa il pannello. */
    private var greeted: Pair<Vibe, String>? = null
    private fun hello() = (greeted?.takeIf { it.first === vibe } ?: (vibe to Wit.hello(context, vibe)).also { greeted = it }).second
    private val says = ctx.label(hello(), if (ctx.resources.configuration.screenWidthDp < 390) 14f else 16f, Color.WHITE, true)
    private val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = Roll(ctx, if (chosen == null) p.card else 0)
    /** Ultima riga dei numeri rapidi: il pannello si apre alto abbastanza da mostrarla. Se non ci sta, i numeri salgono in cima. */
    private var dials: View? = null; private var tight = false
    /** Altezza del pannello: 0 come si apre, 1 tutto alzato. */
    private var up = 0f
    private var room = 0; private var low = 0; private var avail = 0
    private val reach = Reach(ctx, p, host::icon, { mark("reachKnown"); open(it) }) { on ->
        if (on) { pip.mood(PipView.Mood.READING); if (!context.getSharedPreferences("pip", Context.MODE_PRIVATE).getBoolean("reachKnown", false)) says.text = tr(R.string.reach_up) } else { pip.mood(vibe.mood); says.text = note ?: hello() }
        scroll.alpha = if (on) 0f else 1f; crumb.visibility = if (on) VISIBLE else GONE; lead(); letters.invalidate(); deck.requestLayout()
    }
    /** Sopra alle app di una lettera: il modo esplicito di tornare alla schermata iniziale. */
    private val crumb = ctx.label(tr(R.string.back_home), 15f, p.accentText, true)
    private val letters: LetterBar = LetterBar(ctx, p, reach)
    private val deck: FrameLayout = object : FrameLayout(ctx) {
        override fun onMeasure(w: Int, h: Int) {
            val size = MeasureSpec.getSize(h); val base = min(size, context.dp(380))
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(base, MeasureSpec.AT_MOST)); low = measuredHeight
            val free = (avail - context.dp(103) - card.paddingTop - card.paddingBottom - (0 until card.childCount).map { card.getChildAt(it) }.filter { it !== this && it.visibility != GONE }.sumOf { it.measuredHeight + (it.layoutParams as MarginLayoutParams).topMargin })
            val need = dials?.takeIf { home && it.parent === list }?.let { d -> var y = 0; for (i in 0..list.indexOfChild(d)) list.getChildAt(i).let { c -> val m = c.layoutParams as MarginLayoutParams; y += c.measuredHeight + m.topMargin + m.bottomMargin }; y + context.dp(8) } ?: 0
            if (need > base) { val tall = min(size, maxOf(base, min(need, free))); if (tall > base) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall, MeasureSpec.AT_MOST)); low = measuredHeight }
                if (need > free && avail > context.dp(560) && !tight && quick.isNotEmpty()) { tight = true; post { if (home) render() } } }
            room = free.coerceAtLeast(low)
            val want = maxOf(min(maxOf(size, low), low + ((room - low) * if (home) up else 0f).toInt()), if (reach.letter != null) min(min(size, room), reach.need) else 0)
            if (want != low) super.onMeasure(w, MeasureSpec.makeMeasureSpec(want, MeasureSpec.EXACTLY))
        }
    }
    private val card = object : LinearLayout(ctx) {
        private var x0 = 0f; private var y0 = 0f; private var from = 0f; private var under = 0; private var drag = false; private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
        private var speed: android.view.VelocityTracker? = null
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; drag = false; watch(e, true) }
                MotionEvent.ACTION_MOVE -> { watch(e, false); val dy = e.rawY - y0
                    if (abs(dy) > slop && abs(dy) > abs(e.rawX - x0) && (if (dy < 0) home && up < 1f else home && up == 1f || scroll.scrollY == 0 || e.y < context.dp(40))) { start(dy); return true } }
            }
            return false
        }
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> return true
                MotionEvent.ACTION_MOVE -> { watch(e, false); if (!drag && abs(e.rawY - y0) > slop) start(e.rawY - y0); if (drag) follow(e) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (drag) { watch(e, false); if (e.actionMasked == MotionEvent.ACTION_UP) follow(e); speed?.computeCurrentVelocity(1000); val v = speed?.yVelocity ?: 0f; if (home && scroll.scrollY > 0 && rise.value >= 1f) { settle(1f); scroll.fling(-v.toInt()) } else release(v) }; drag = false; speed?.recycle(); speed = null }
            }
            return true
        }
        /** Un gesto solo: prima si alza la scheda, poi scorre la lista; tornando giù, il contrario. */
        private fun follow(e: MotionEvent) {
            if (!home || from < 1f && under > 0) { pull(from - (e.rawY - y0) / span, from <= 0f); return }
            val over = from * span + under - (e.rawY - y0) - span
            if (over > 0 && up == 1f) { if (rise.value != 1f || sheet.translationY != 0f) pull(1f, false); if (over > scroll.range) y0 -= over - scroll.range; scroll.scrollTo(0, over.toInt()) }
            else { if (scroll.scrollY != 0) scroll.scrollTo(0, 0); pull(min(1f, over / span + 1f), from <= 0f) }
        }
        /** La soglia che distingue un tocco da un trascinamento non fa saltare il contenuto. */
        private fun start(dy: Float) { drag = true; y0 += if (dy < 0) -slop else slop; grab() }
        private fun grab() { rise.stop(); under = scroll.scrollY; from = if (home) rise.value else 0f; parent.requestDisallowInterceptTouchEvent(true) }
        // In coordinate dello schermo: la scheda si muove sotto al dito e falserebbe la velocità.
        private fun watch(e: MotionEvent, fresh: Boolean) { if (fresh) { speed?.recycle(); speed = null }; val v = speed ?: android.view.VelocityTracker.obtain().also { speed = it }; val m = MotionEvent.obtain(e); m.setLocation(e.rawX, e.rawY); v.addMovement(m); m.recycle() }
    }
    private val handle = ImageView(ctx)
    /** Altezza inseguita dal dito e dalla molla: oltre 1 e sotto 0 la scheda cede un po' e torna. */
    private val rise = Glide(.34f, .76f) { place(it) }
    /** La scheda cambia altezza secondo il contenuto: il bordo superiore la insegue invece di saltare. */
    private val slab = chosen?.let { SceneSlab(ctx, it, ctx.dp(28f)) } ?: Slab(p.card, ctx.dp(28f))
    private val grow = Glide(.3f, 1f, .5f) { g -> slab.cut = g; head.translationY = g; handle.translationY = g; deck.clipBounds = if (g > 0) android.graphics.Rect(0, (g + handle.height - deck.top).toInt().coerceAtLeast(0), deck.width, deck.height) else null }
    private var leaving = false; private var led = false; private var foot = 0
    private val head = LinearLayout(ctx)
    /** Schermata iniziale, quella che si può alzare. */
    private var home = false
    /** Testo copiato o condiviso su cui scegliere cosa fare, e app di cui si vedono le opzioni. */
    private var clip: String? = null; private var menu: AppEntry? = null
    private var copied: android.content.ClipDescription? = null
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
    var closing = false; private set
    private var seen = false

    init {
        background = scrim
        scenery?.let { clipToPadding = false; addView(it, LayoutParams(match, match)); it.alpha = 0f }
        if (chosen != null) says.setShadowLayer(ctx.dp(6f), 0f, ctx.dp(1f), 0xB3000000.toInt())
        // Finché il pannello sta comparendo, un secondo tocco dato per sicurezza non deve richiuderlo.
        setOnClickListener { if (seen) { keep(); close() } }; Torch.watch(ctx)
        contentDescription = tr(R.string.close_pip)

        head.apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(pip, LinearLayout.LayoutParams(ctx.dp(128), ctx.dp(120)))
            pip.setOnClickListener { cuddle() }
            pip.setOnLongClickListener {
                pip.skin = pip.skin.next(); Skin.choose(ctx, pip.skin); pip.wave()
                say(tr(R.string.new_look, tr(pip.skin.title)))
                true
            }
            says.maxLines = 4
            says.addTextChangedListener(object : TextWatcher {
                private var was = ""
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { was = s.toString() }
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { if (Motion.on && says.isAttachedToWindow && s.toString() != was) { says.animate().cancel(); says.alpha = .2f; says.translationY = ctx.dp(5f); says.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(Motion.out).start() } }
            })
            says.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
            petting()
            addView(says, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = ctx.dp(if (clear) 2 else 6); marginEnd = ctx.dp(6) })
            if (clear) { says.background = round(0xA6101014.toInt(), ctx.dp(16f)); says.pad(8, 6); if (ctx.resources.configuration.screenWidthDp < 390) says.textSize = 12f }
            fun round(icon: Int, name: String, act: () -> Unit) = addView(ImageView(ctx).apply {
                setImageResource(icon); imageTintList = ColorStateList.valueOf(Color.WHITE); scaleType = ImageView.ScaleType.CENTER
                background = tappable(0x33FFFFFF, ctx.dp(24f), round(if (clear) 0xA6101014.toInt() else 0x26FFFFFF, ctx.dp(24f))); contentDescription = name
                setOnClickListener { act() }
            }, LinearLayout.LayoutParams(ctx.dp(48), ctx.dp(48)).apply { marginEnd = ctx.dp(8) })
            round(R.drawable.ic_play, tr(R.string.games)) { play() }
            round(R.drawable.ic_tune, tr(R.string.settings)) { settings() }
        }
        card.apply {
            orientation = LinearLayout.VERTICAL; clipChildren = false
            background = slab; clipToPadding = false
            isClickable = true
            setPadding(ctx.dp(12), 0, ctx.dp(12), ctx.dp(12))
        }
        handle.apply { setImageDrawable(round(p.muted and 0xFFFFFF or (0x66 shl 24), ctx.dp(3f)).apply { setSize(ctx.dp(36), ctx.dp(5)) }); scaleType = ImageView.ScaleType.CENTER; setOnClickListener { settle(if (up < .5f) 1f else 0f) } }
        card.addView(handle, LinearLayout.LayoutParams(ctx.dp(120), ctx.dp(28)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        scroll.isVerticalScrollBarEnabled = false; scroll.isVerticalFadingEdgeEnabled = true; scroll.setFadingEdgeLength(ctx.dp(18))
        scroll.addView(list); (slab as? SceneSlab)?.let { s -> scroll.setOnScrollChangeListener { _, _, _, _, _ -> s.drift.hold() } }
        deck.addView(scroll, LayoutParams(match, match)); deck.addView(reach, LayoutParams(match, match))
        crumb.apply { gravity = Gravity.CENTER_VERTICAL; pad(12, 0); compoundDrawablePadding = ctx.dp(8); val a = ctx.getDrawable(R.drawable.ic_back)!!.mutate(); a.setTint(p.accentText); a.setBounds(0, 0, ctx.dp(20), ctx.dp(20)); setCompoundDrawablesRelative(a, null, null, null); background = tappable(p.ripple, ctx.dp(18f), round(p.field, ctx.dp(18f))); visibility = GONE; setOnClickListener { reach.hide() } }
        deck.addView(crumb, LayoutParams(wrap, ctx.dp(44)))
        card.addView(deck, LinearLayout.LayoutParams(match, 0, 1f).apply { height = wrap })
        letters.contentDescription = tr(R.string.all_apps); letters.setOnClickListener { settle(1f) }
        card.addView(letters, LinearLayout.LayoutParams(match, ctx.dp(48)).apply { topMargin = ctx.dp(2); marginStart = -ctx.dp(8); marginEnd = -ctx.dp(8) })
        card.addView(field(), LinearLayout.LayoutParams(match, wrap).apply { topMargin = ctx.dp(4) })

        // Le zampe di Pip scendono sul bordo della scheda: la testata si sovrappone e resta davanti.
        sheet.addView(head, LinearLayout.LayoutParams(match, ctx.dp(120)).apply { marginStart = ctx.dp(16) })
        sheet.addView(card, LinearLayout.LayoutParams(match, 0, 1f).apply { height = wrap; topMargin = -ctx.dp(17.3f).toInt() })
        head.elevation = 1f
        head.clipChildren = false
        head.outlineProvider = null
        sheet.clipChildren = false; clipChildren = false
        card.addOnLayoutChangeListener { _, _, _, _, _, _, t, _, b ->
            // Se la guida il dito, o se è la tastiera a spostare tutto, il bordo è già dove deve stare.
            val d = card.height - (b - t); if (d == 0 || b == t) return@addOnLayoutChangeListener
            if (led || rise.running || closing || !Motion.on || !isAttachedToWindow || sheet.alpha < 1f || sheet.bottom != foot) grow.snap(0f) else { val v = grow.velocity; grow.snap(grow.value + d); grow.to(0f, v) }
        }
        addView(sheet, LayoutParams(min(ctx.resources.displayMetrics.widthPixels - ctx.dp(20), ctx.dp(480)), wrap, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        render(); recall()
    }

    // ---- Altezza ----

    /** Lo sfondo passa anche sotto alle barre di sistema. */
    override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(c, l, t, r, b); scenery?.fill(r - l, b - t); led = false; foot = sheet.bottom }
    override fun onMeasure(w: Int, h: Int) { avail = MeasureSpec.getSize(h) - paddingTop - paddingBottom; super.onMeasure(w, h) }

    private fun raise(v: Float) {
        val n = v.coerceIn(0f, 1f); if (n == up) return; led = true; val more = up == 0f; up = n
        if ((more || n == 0f) && home) render() else deck.requestLayout()
        if (n == 1f || n == 0f) name()
    }
    private fun name() { handle.contentDescription = tr(if (up < .5f) R.string.raise_panel else R.string.lower_panel) }
    /** Il dito trascina la scheda. Un passo alla volta: da alzata si abbassa soltanto, da bassa scivola via. */
    private val span get() = maxOf(1, room - low, context.dp(80)).toFloat()
    private fun pull(v: Float, away: Boolean) { leaving = away; sheet.animate().cancel(); rise.snap(if (v > 1f) 1f + Motion.rubber((v - 1f) * span, room.toFloat()) / span else if (v < 0f && !away) -Motion.rubber(-v * span, room.toFloat()) / span else v) }
    private fun place(v: Float) { raise(v); sheet.translationY = if (v < 0f) -v * span else if (v > 1f) (1f - v) * span else 0f }
    private fun release(v: Float) {
        val fast = context.dp(500f); val y = sheet.translationY
        if (leaving && (y > context.dp(90f) || y > 0 && v > fast)) { keep(); close(); return }
        // Conta dove il gesto stava andando, non solo dove si è fermato.
        settle(if (home && (if (abs(v) > fast) v < 0 else up - Motion.glide(v) / span > .45f)) 1f else 0f, -v / span)
    }
    private fun settle(to: Float, v: Float = rise.velocity) {
        if (to == rise.value) { rise.stop(); return }; if (to == 0f) scroll.smoothScrollTo(0, 0) else hush()
        rise.to(to, v)
        if (to != up) handle.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    private fun hush() = context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
    private fun mark(k: String) = context.getSharedPreferences("pip", Context.MODE_PRIVATE).edit().putBoolean(k, true).apply()

    // ---- Testo copiato ----

    /** Guarda solo se c'è qualcosa di copiato da poco e di che tipo: il testo si legge soltanto quando si tocca la riga. */
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on) { peek(); if (typing) { typing = false; post { keyboard() } } } }
    internal var clock: () -> Long = System::currentTimeMillis
    fun peek() {
        val d = try { context.getSystemService(ClipboardManager::class.java).primaryClipDescription } catch (e: RuntimeException) { android.util.Log.w("Pip", "Appunti non disponibili", e); null }
        val used = context.getSharedPreferences("pip", Context.MODE_PRIVATE).getLong("clipUsed", 0)
        val good = d != null && d.label != "Pip" && d.hasMimeType("text/*") && d.timestamp != used && clock() - d.timestamp < 10 * 60_000 && d.extras?.getBoolean("android.content.extra.IS_SENSITIVE") != true
        val was = copied?.timestamp; copied = if (good) d else null; if (was != copied?.timestamp && home && !closing) render()
    }
    private fun copiedRow() {
        val d = copied ?: return; fun sure(t: String) = d.classificationStatus == android.content.ClipDescription.CLASSIFICATION_COMPLETE && d.getConfidenceScore(t) > .5f
        val head = when { sure(android.view.textclassifier.TextClassifier.TYPE_PHONE) -> R.string.copied_phone; sure(android.view.textclassifier.TextClassifier.TYPE_ADDRESS) -> R.string.copied_address
            sure(android.view.textclassifier.TextClassifier.TYPE_URL) -> R.string.copied_link; sure(android.view.textclassifier.TextClassifier.TYPE_EMAIL) -> R.string.copied_mail; else -> R.string.copied_text }
        list.addView(big(R.drawable.ic_paste, tr(head), tr(R.string.copied_use)) {
            context.getSharedPreferences("pip", Context.MODE_PRIVATE).edit().putLong("clipUsed", d.timestamp).apply(); copied = null
            val t = context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
            if (t.isNullOrBlank()) render() else offer(t)
        }, LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(12) })
    }
    /** Propone cosa fare con un testo: copiato, condiviso da un'altra app o preso da una nota. */
    fun offer(t: String) { input.setText(""); note = null; menu = null; help = false; shop = false; memory = false; clip = t.take(100_000); render(); scroll.scrollTo(0, 0); list.turn(1) }
    private fun clipRows(t: String) {
        pip.mood(PipView.Mood.READING); says.text = tr(R.string.clip_ask); val now = LocalDateTime.now()
        list.addView(context.label(t.trim(), 15f, p.muted).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(context.dp(3f), 1f); setPadding(context.dp(10), 0, context.dp(10), context.dp(12)) })
        val fromNote = host.notes.all().any { it.text == t.trim() }
        Clip.acts(t, now).filter { (it.kind != Clip.Kind.NOTE || !fromNote) && (it.kind != Clip.Kind.STICK || Guard.wanted(context)) }.forEachIndexed { i, a -> val r = a.remind
            val (icon, head, sub) = when (a.kind) {
                Clip.Kind.CALL -> Triple(R.drawable.ic_phone, tr(R.string.clip_call), a.arg); Clip.Kind.CHAT -> Triple(R.drawable.ic_chat, tr(R.string.clip_chat), tr(R.string.clip_chat_how))
                Clip.Kind.MAIL -> Triple(R.drawable.ic_go, tr(R.string.clip_mail), a.arg); Clip.Kind.LINK -> Triple(R.drawable.ic_link, tr(R.string.clip_link), a.arg.substringAfter("://"))
                Clip.Kind.MAP -> Triple(R.drawable.ic_place, tr(R.string.open_maps), a.arg); Clip.Kind.VALUE -> Triple(R.drawable.ic_check, a.arg, tr(R.string.tap_copy))
                Clip.Kind.REMIND -> Triple(R.drawable.ic_bell, Brain.describe(r!!.at, now), a.arg); Clip.Kind.NOTE -> Triple(R.drawable.ic_note, tr(R.string.save_as_note), null)
                Clip.Kind.LATER -> Triple(R.drawable.ic_bell, tr(R.string.clip_later), null); Clip.Kind.WEB -> Triple(R.drawable.ic_search, tr(R.string.search_web), null)
                Clip.Kind.STICK -> Triple(R.drawable.ic_pin, tr(R.string.stick), tr(R.string.stick_how))
            }
            list.addView(big(icon, head, sub, i == 0) { act(a) })
        }
        if (fromNote) { list.addView(big(R.drawable.ic_paste, tr(R.string.copy), null, false) { clip = null; copy(t) }); list.addView(big(R.drawable.ic_link, tr(R.string.share), null, false) { host.start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null)); close() }) }
    }
    private fun act(a: Clip.Act) {
        fun go(i: Intent) { host.start(i); close() }; fun view(u: String) = go(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
        when (a.kind) {
            Clip.Kind.CALL -> go(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", a.arg, null)))
            Clip.Kind.CHAT -> view("https://wa.me/" + (android.telephony.PhoneNumberUtils.formatNumberToE164(a.arg, country()) ?: a.arg).filter { it.isDigit() })
            Clip.Kind.MAIL -> go(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", a.arg, null))); Clip.Kind.LINK -> view(a.arg)
            Clip.Kind.MAP -> perform(Answer.Do(Answer.Kind.MAP, a.arg)); Clip.Kind.WEB -> perform(Answer.Do(Answer.Kind.WEB, a.arg))
            Clip.Kind.VALUE -> { clip = null; render(); copy(a.arg) }
            Clip.Kind.REMIND -> { clip = null; remind(a.remind!!) }
            Clip.Kind.NOTE -> { clip = null; host.notes.add(a.arg); noted(); render(); performHapticFeedback(HapticFeedbackConstants.CONFIRM); pip.act(PipView.Act.TYPE) }
            Clip.Kind.STICK -> { clip = null; stick(a.arg) }
            Clip.Kind.LATER -> { clip = null; input.setText(tr(R.string.clip_remind, a.arg)); input.setSelection(input.length()) }
        }
    }
    private fun country(): String = context.getSystemService(android.telephony.TelephonyManager::class.java)?.simCountryIso?.ifEmpty { null }?.uppercase() ?: resources.configuration.locales[0].country.ifEmpty { "IT" }

    // ---- App ----

    private fun menuRows(a: AppEntry) {
        pip.mood(PipView.Mood.READING); says.text = a.label; val on = a.key in Pins.all(context)
        list.addView(big(R.drawable.ic_pin, tr(if (on) R.string.unpin else R.string.pin), tr(R.string.pin_how)) { menu = null; note = tr(if (Pins.flip(context, a.key)) R.string.pinned else R.string.unpinned, a.label); performHapticFeedback(HapticFeedbackConstants.CONFIRM); render() })
        list.addView(big(R.drawable.ic_tune, tr(R.string.app_info), tr(R.string.app_info_how), false) { host.start(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.pkg, null))); close() })
    }
    private fun pinned() = Pins.all(context).mapNotNull { k -> apps.firstOrNull { it.key == k } }
    private fun pins() {
        val l = pinned(); if (l.isEmpty()) return
        list.addView(title(tr(R.string.pinned_apps))); l.chunked(5).forEach { list.addView(tiles(it)) }
    }
    private fun tiles(l: List<AppEntry>) = LinearLayout(context).apply { weightSum = 5f; l.forEach { addView(tile(it), LinearLayout.LayoutParams(0, wrap, 1f)) } }

    /** Solo a pannello alzato: comandi del telefono e tutte le app. */
    private fun extras() {
        list.addView(title(tr(R.string.controls)).apply { setPadding(paddingLeft, context.dp(16), paddingRight, context.dp(8)) })
        list.addView(LinearLayout(context).apply {
            fun knob(icon: Int, name: Int, on: Boolean = false, act: () -> Unit) = addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; minimumHeight = context.dp(76); background = tappable(p.ripple, context.dp(20f), round(if (on) ACCENT else p.field, context.dp(20f))); val ink = if (on) 0xFF1B1310.toInt() else p.text
                addView(ImageView(context).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(ink) }, LinearLayout.LayoutParams(context.dp(24), context.dp(24)))
                addView(context.label(tr(name), 12f, ink).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(7) }); setOnClickListener { act() }
            }, LinearLayout.LayoutParams(0, wrap, 1f).apply { if (childCount > 0) marginStart = context.dp(8) })
            fun sys(a: String) { host.start(Intent(a)); close() }
            knob(R.drawable.ic_torch, R.string.torch, Torch.on) { light(!Torch.on) }
            knob(R.drawable.ic_net, R.string.net) { sys(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY) }
            knob(R.drawable.ic_volume, R.string.volume) { sys(android.provider.Settings.Panel.ACTION_VOLUME) }
            knob(R.drawable.ic_timer, R.string.timer) { input.setText("timer"); input.setSelection(input.length()) }
        }, LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(12) })
        if (apps.isEmpty()) return
        list.addView(title(tr(R.string.all_apps)).apply { setPadding(paddingLeft, paddingTop, paddingRight, context.dp(2)) }); list.addView(context.label(tr(R.string.hold_app), 13f, p.muted).apply { setPadding(context.dp(8), 0, context.dp(8), context.dp(8)) })
        // Poche righe per volta, così alzando il pannello il dito non sente scatti.
        val rows = apps.sortedBy { it.norm }.chunked(5); val turn = ++filling
        fun fill(from: Int) { if (turn != filling) return; for (i in from until min(from + 4, rows.size)) list.addView(tiles(rows[i])); if (from + 4 < rows.size) list.post { fill(from + 4) } }
        fill(0)
    }
    private var filling = 0

    private fun field() = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        background = round(p.field, context.dp(16f))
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
                override fun afterTextChanged(s: Editable?) { undo = null; undoReminder = null; if (!s.isNullOrBlank()) { note = null; done = null; voiceAsk = null; clip = null; menu = null; shop = false; memory = false; reach.hide() }; idle(); render() }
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

    /** Tra le versioni proposte dal riconoscimento, la prima che Pip sa eseguire. */
    fun best(l: List<String>): String {
        fun ok(t: String): Boolean {
            val c = Brain.command(t); if (c is Brain.Jot || Game.known(t)) return true
            if (Contacts.isCall(t)) return Contacts.search(t, people).isNotEmpty()
            if (AppSearch.search((c as? Brain.Open)?.name ?: t, apps, usage.counts).firstOrNull()?.let { !AppSearch.guess((c as? Brain.Open)?.name ?: t, it) } == true) return true
            if (c != null) return false
            return when (val a = Brain.answer(t, LocalDateTime.now())) { null -> false; is Answer.Remind -> a.asked; is Answer.Do -> a.kind != Answer.Kind.MESSAGE || Orders.split(a.arg.substringAfter('|'), people).first.isNotEmpty(); else -> true }
        }
        val all = l.filter { it.isNotBlank() }; return all.firstOrNull(::ok) ?: all.firstOrNull().orEmpty()
    }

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
            // Una risposta della memoria si legge e basta: non deve finire tra gli appunti.
            a is Answer.Do && a.kind == Answer.Kind.RECALL && a.arg.take(1) in setOf("?", "!") -> pip.react(if (a.arg[0] == '?') PipView.Mood.HAPPY else PipView.Mood.PUZZLED)
            a is Answer.Do && !plainSettings(a) -> perform(a)
            Game.known(t) -> play(Game.asked(t))
            // Si apre il tastierino con il numero: la chiamata parte solo se la confermi lì.
            Contacts.isCall(t) -> Contacts.search(t, people).singleOrNull()?.let(::dial)
        }
    }

    fun setData(apps: List<AppEntry>, usage: Usage, granted: Boolean, people: List<Contact> = emptyList()) {
        // I numeri rapidi si trovano anche senza il permesso Contatti.
        // Rileggere le stesse cose non deve ridisegnare il pannello sotto al dito.
        if (loaded && usageGranted == granted && this.apps.size == apps.size && this.apps.indices.all { this.apps[it].key == apps[it].key && this.apps[it].label == apps[it].label } && this.usage.recent == usage.recent && this.usage.usual == usage.usual && this.usage.calls.map { it.number } == usage.calls.map { it.number } && known?.size == people.size && people.indices.all { known!![it].name == people[it].name && known!![it].number == people[it].number }) { this.usage = usage; return }
        known = people; this.people = (quick + people).distinctBy { Quick.key(it.number) to it.name }; this.apps = apps; this.usage = usage; usageGranted = granted; loaded = true; reach.apps = apps; reach.counts = usage.counts; letters.set(apps)
        render()
    }

    private var known: List<Contact>? = null
    private var cuddles = 0
    private fun cuddle() {
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        pip.cuddle(); useful(Bond.Gain.CUDDLE); if (cuddles % 3 == 2) pip.act(PipView.Act.FLIP)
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
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); if (!closing) keep(); removeCallbacks(bored); removeCallbacks(tick) }

    private fun settings() { host.start(Intent(context, SettingsActivity::class.java)); close() }
    private fun wallpapers() { host.start(Intent(context, SceneActivity::class.java)); close() }
    private fun play(g: Game? = null) { host.start(Intent(context, GameActivity::class.java).putExtra("game", g?.name)); close() }

    private fun edit(id: Int = 0) { host.start(RemindActivity.edit(context, id)); close() }
    private fun remind(r: Answer.Remind) {
        // "Tra 10 min" vale da quando si conferma, non da quando si è finito di scrivere.
        val fresh = (Brain.answer(query(), LocalDateTime.now()) as? Answer.Remind)?.takeIf { it.text == r.text } ?: r
        val saved = Reminders.add(context, fresh.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), r.text, r.timer, r.loud, every = r.every)
        useful(); if (r.timer) Habits.usedTimer(context, ((saved.at - System.currentTimeMillis() + 30_000) / 60_000).toInt())
        val alerts = Reminders.canNotify(context)
        done = if (r.timer) { if (alerts) null else Done(R.drawable.ic_bell, tr(R.string.timer_started), tr(R.string.alerts_off)) { settings() } } else Done(R.drawable.ic_bell, tr(if (r.loud) R.string.alarm_set else R.string.reminder_set), saved.line(context) + " · " + r.text + "\n" + tr(R.string.rem_tap) + if (alerts) "" else "\n" + tr(R.string.alerts_off), R.string.undo, saved.id.toLong(), { Reminders.remove(context, saved.id) }) { edit(saved.id) }
        input.setText("")
        performHapticFeedback(HapticFeedbackConstants.CONFIRM); pip.react(PipView.Mood.HAPPY)
        say(if (r.timer) tr(R.string.timer_started) else tr(R.string.all_done))
        scroll.scrollTo(0, 0)
    }

    private fun copy(v: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pip", v))
        performHapticFeedback(HapticFeedbackConstants.CONFIRM); pip.react(PipView.Mood.HAPPY)
        copiedValue = v; if (query().isEmpty()) done = Done(R.drawable.ic_check, v, tr(R.string.copied_already)); render(); say(tr(R.string.copied))
    }

    private fun light(on: Boolean) {
        val s = Torch.set(context, on).removeSuffix("."); val ok = Torch.on == on
        done = Done(R.drawable.ic_torch, s, null, if (!ok) 0 else if (on) R.string.turn_off else R.string.turn_on) { light(!on) }
        input.setText(""); say(tr(if (ok) R.string.all_done else R.string.not_done)); if (ok) pip.react(PipView.Mood.HAPPY); performHapticFeedback(HapticFeedbackConstants.CONFIRM); scroll.scrollTo(0, 0)
    }
    private fun noted() { useful(); val n = host.notes.all().first(); done = Done(R.drawable.ic_note, tr(R.string.note_saved).removeSuffix("."), n.text, R.string.undo, n.id) { host.notes.remove(n.id) }; note = tr(R.string.all_done) }

    // ---- Risposte: sempre qui, sempre con la stessa forma ----

    private fun icon(i: Int) = ImageView(context).apply { setImageResource(i); imageTintList = ColorStateList.valueOf(p.accentText); scaleType = ImageView.ScaleType.CENTER }

    /** La scheda di una risposta: cosa hai chiesto, il risultato in grande, cosa puoi farci. */
    private fun reply(face: View, asked: String?, head: String, sub: String?, button: View? = null, act: (() -> Unit)?) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(context.dp(12), context.dp(14), context.dp(if (button == null) 14 else 6), context.dp(14)); minimumHeight = context.dp(84)
        background = if (act != null) tappable(p.ripple, context.dp(20f), round(p.field, context.dp(20f))) else round(p.field, context.dp(20f))
        val size = context.dp(if (face is TossView) 60 else 40); addView(face, LinearLayout.LayoutParams(size, size))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (asked != null) addView(context.label(asked, 13f, p.muted).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(5) })
            addView(context.label(head, if (asked == null) 18f else if (head.length > 18) 20f else 26f, p.text, true).apply { tag = "head"; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE })
            if (sub != null) addView(context.label(sub, 14f, p.muted).apply { tag = "sub"; maxLines = 3; setLineSpacing(context.dp(2f), 1f); ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(5) })
        }, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = context.dp(12) })
        if (button != null) addView(button)
        if (act != null) setOnClickListener { act() }
    }

    private fun doneRow() {
        val d = done ?: return
        val b = if (d.button == 0) null else context.label(tr(d.button), 15f, p.accentText, true).apply {
            gravity = Gravity.CENTER; minimumHeight = context.dp(48); pad(12, 0); background = tappable(p.ripple, context.dp(16f)); setOnClickListener { done = null; note = null; d.undo(); render() }
        }
        list.addView(reply(icon(d.icon), null, d.head, d.sub, b, d.act), LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(12) })
    }

    // ---- Suggerimento ----

    private var tip: Tip? = null; private var tipped = false
    /** Una scheda sola, e solo se in cima non c'è già altro. */
    private fun tipRow() {
        if (!tipped) { tipped = true; tip = Hints.best(context) }
        val t = tip ?: return; if (done != null || copied != null || hearing) return
        list.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; background = round(p.field, context.dp(18f)); pad(10, 6)
            addView(LinearLayout(context).apply {
                addView(ImageView(context).apply { setImageResource(t.kind.icon); imageTintList = ColorStateList.valueOf(p.accentText); scaleType = ImageView.ScaleType.CENTER }, LinearLayout.LayoutParams(context.dp(40), context.dp(48)))
                addView(context.label(t.text, 16f, p.text).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = context.dp(48); maxLines = 4; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(context.dp(2f), 1f); pad(0, 6) }, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = context.dp(14) })
                addView(ImageView(context).apply { setImageResource(R.drawable.ic_close); imageTintList = ColorStateList.valueOf(p.muted); scaleType = ImageView.ScaleType.CENTER; contentDescription = tr(R.string.tip_no); background = tappable(p.ripple, context.dp(24f))
                    setOnClickListener { tip = null; say(tr(if (Hints.refuse(context, t)) R.string.tip_never else R.string.tip_later)); render() } }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
            })
            addView(context.label(t.yes, 16f, p.accentText, true).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = context.dp(48); pad(12, 0); background = tappable(p.ripple, context.dp(16f)); setOnClickListener { take(t) } }, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = context.dp(42) })
        }, LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(12) })
    }
    private fun take(t: Tip) {
        Hints.accept(context, t); tip = null; val now = LocalDateTime.now(); fun ms(d: LocalDateTime) = d.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        fun set(r: Reminder, undo: () -> Unit) { done = Done(R.drawable.ic_bell, tr(R.string.reminder_set), r.text + " · " + r.line(context), R.string.undo, r.id.toLong(), undo); finished() }
        when (t.kind) {
            Hints.Kind.TIMER -> remind(Brain.answer("timer ${t.n} min", now) as? Answer.Remind ?: return)
            Hints.Kind.SHOP -> showShop(true)
            Hints.Kind.PACE -> Recall.known.firstOrNull { it.id == t.n }?.let { f -> val r = Reminders.add(context, ms(Hints.day(now)), tr(R.string.tip_pace_ask, f.text), false); set(r) { Reminders.remove(context, r.id) } }
            Hints.Kind.CHARGE -> Reminders.add(context, System.currentTimeMillis() + 30 * 60_000, tr(R.string.tip_charge_do), false).let { r -> set(r) { Reminders.remove(context, r.id) } }
            Hints.Kind.STUCK -> Reminders.find(context, t.n.toInt())?.let { was -> val at = ms(now.toLocalDate().plusDays(1).atTime(9, 0)); val r = was.copy(at = at, start = at, fired = false, late = 0); Reminders.update(context, r); PipService.dismissAlert(r.id); set(r) { Reminders.update(context, was) } }
        }
    }

    /** Si lancia una volta quando la frase è completa, poi a ogni tocco. */
    private fun luck(a: Answer.Do, q: String): View {
        val fresh = toss == null || tossed != q
        if (fresh) { tossed = q; toss = Toss.of(a).also { if (it.kind == Answer.Kind.COIN) coins[it.values[0]]++ } }
        val t = toss!!; val again = tr(R.string.again)
        val sub = if (t.kind == Answer.Kind.COIN && coins.sum() > 1) again + " · " + tr(R.string.tally, coins[0], coins[1]) else again
        lateinit var card: View
        val show = { card.findViewWithTag<TextView>("head").text = t.text(context); card.findViewWithTag<TextView>("sub").text = sub }
        val face = if (t.kind == Answer.Kind.COIN || t.kind == Answer.Kind.DICE && t.values.size == 1) TossView(context, t, fresh, show) else icon(R.drawable.ic_check)
        card = reply(face, q, if (face is TossView) "…" else t.text(context), if (face is TossView) " " else sub) { perform(a) }
        return card
    }

    // ---- Comandi a portata di dito ----

    /** Una fila di comandi da toccare; "_" in fondo vuol dire che il resto lo scrivi tu. */
    private fun strip(l: List<Pair<String, String>>) = android.widget.HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(context.dp(20))
        addView(LinearLayout(context).apply {
            l.forEachIndexed { i, (name, q) ->
                addView(context.label(name, 15f, p.text, true).apply {
                    gravity = Gravity.CENTER; minimumHeight = context.dp(48); pad(16, 0); background = tappable(p.ripple, context.dp(18f), round(p.field, context.dp(18f))); setOnClickListener { ask(q) }
                }, LinearLayout.LayoutParams(wrap, wrap).apply { if (i > 0) marginStart = context.dp(8) })
            }
        })
    }
    fun ask(q: String) { val open = q.endsWith("_"); input.setText(if (open) q.dropLast(1) + " " else q); input.setSelection(input.length()); if (open) keyboard(); scroll.scrollTo(0, 0) }
    private fun asks() {
        list.addView(title(tr(R.string.ask_pip)))
        list.addView(strip(resources.getStringArray(R.array.asks).map { it.substringBefore('|') to it.substringAfter('|') }), LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(12) })
    }
    /** Comandi che cominciano come quello che stai scrivendo. */
    private fun ideas(q: String): List<String> {
        val s = AppSearch.normalize(q); if (s.length < 2) return emptyList()
        return (resources.getStringArray(R.array.asks).map { it.substringAfter('|') }.filter { !it.endsWith("_") } + resources.getStringArray(R.array.help).map { it.substringBefore('|') })
            .distinct().filter { val n = AppSearch.normalize(it); n != s && (n.startsWith(s) || s.length > 2 && n.contains(" $s")) }.take(3)
    }

    /** Note e promemoria che contengono tutte le parole scritte. */
    private fun kept(q: String): Pair<List<Note>, List<Reminder>> {
        val w = AppSearch.words(q); if (w.sumOf { it.length } < 3) return emptyList<Note>() to emptyList()
        fun hit(t: String) = AppSearch.words(t).let { have -> w.all { x -> have.any { it.startsWith(x) } } }
        return host.notes.all().asSequence().filter { hit(it.text) }.take(3).toList() to Reminders.all(context).filter { !it.timer && !it.fired && hit(it.text) }.take(3)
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
            Scene.asked(query()) -> wallpapers()
            a == null && command == null && Brain.prompt(query()) != null -> { pip.react(PipView.Mood.PUZZLED); keyboard() }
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
        if (e == null) noted()
        input.setText("")
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        pip.act(PipView.Act.TYPE)
        say(tr(if (e != null) R.string.note_updated else R.string.all_done))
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
        when (a.kind) {
            Answer.Kind.TORCH -> light(when (a.arg) { "on" -> true; "off" -> false; else -> !Torch.on })
            in Toss.kinds -> { toss = null; render(); says.text = tr(R.string.result); pip.react(PipView.Mood.HAPPY); performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
            Answer.Kind.PHONE -> { val (x, v) = Orders.of(a); val o = Orders.run(context, x, v)
                if (o.go != null) { host.start(o.go); close() } else { done = Done(x.icon, o.head, o.sub); input.setText(""); say(tr(if (o.ok) R.string.all_done else R.string.not_done)); if (o.ok) pip.react(PipView.Mood.HAPPY); performHapticFeedback(HapticFeedbackConstants.CONFIRM); scroll.scrollTo(0, 0) } }
            Answer.Kind.MESSAGE -> Orders.split(a.arg.substringAfter('|'), people).let { (who, text) -> who.singleOrNull()?.let { write(a, it, text) } }
            Answer.Kind.BATTERY -> copy(battery())
            Answer.Kind.SETTINGS -> settings()
            Answer.Kind.HABITS -> { host.start(Intent(context, HabitsActivity::class.java)); close() }
            Answer.Kind.QUICK -> configure()
            Answer.Kind.SHOP -> when (a.arg.firstOrNull()) { null -> showShop(true)
                '+' -> { val l = a.arg.drop(1).lines(); Shop.add(context, l); done = Done(R.drawable.ic_cart, tr(R.string.shop_added), l.joinToString(", "), R.string.undo, null, { l.forEach { Shop.remove(context, it) } }) { showShop(true) }; input.setText(""); say(tr(R.string.all_done)); pip.react(PipView.Mood.HAPPY); useful(); performHapticFeedback(HapticFeedbackConstants.CONFIRM); scroll.scrollTo(0, 0) }
                else -> { val x = a.arg.drop(1); val ok = Shop.remove(context, x); done = Done(R.drawable.ic_cart, tr(if (ok) R.string.shop_removed else R.string.shop_missing), x.replaceFirstChar { it.uppercase() }) { showShop(true) }; input.setText(""); say(tr(if (ok) R.string.all_done else R.string.not_done)) } }
            Answer.Kind.RECALL -> recall(a.arg)
            Answer.Kind.CUE -> { val q = Cues.of(a); val x = Cues.add(context, q.text, q.moment); done = Done(R.drawable.ic_bell, tr(q.moment.title), q.text + if (Guard.wanted(context)) "" else "\n" + tr(R.string.cue_needs), R.string.undo, null, { Cues.remove(context, x.id) }); fresh = x.id; finished() }
            Answer.Kind.STICK -> if (Guard.wanted(context)) stick(a.arg) else { done = Done(R.drawable.ic_pin, tr(R.string.stick), tr(R.string.cue_needs)) { settings() }; input.setText(""); say(tr(R.string.not_done)) }
            Answer.Kind.HIDE -> if (a.arg == "0") { Presence.back(context); input.setText(""); say(tr(R.string.hide_back)); pip.react(PipView.Mood.HAPPY) } else { Presence.leave(context, Presence.until(a.arg.toInt())); android.widget.Toast.makeText(context, tr(R.string.hide_bye, Presence.clock(context)), android.widget.Toast.LENGTH_LONG).show(); input.setText(""); close() }
            Answer.Kind.CALM -> { host.start(Intent(context, CalmActivity::class.java)); close() }
            Answer.Kind.BOND -> { host.start(Intent(context, BondActivity::class.java)); close() }
            Answer.Kind.FOCUS -> { Reminders.focus(context, a.arg.toInt()); done = if (Reminders.canNotify(context)) null else Done(R.drawable.ic_bell, tr(R.string.timer_started), tr(R.string.alerts_off)) { settings() }; input.setText(""); say(tr(R.string.focus_on)); useful(); performHapticFeedback(HapticFeedbackConstants.CONFIRM); scroll.scrollTo(0, 0) }
            Answer.Kind.HELP -> showHelp(true)
            Answer.Kind.ABOUT -> { host.start(Intent(context, AboutActivity::class.java)); close() }
            Answer.Kind.WEB -> { host.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(a.arg)))); close() }
            Answer.Kind.MAP -> { host.start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a.arg)))); close() }
            else -> {}
        }
    }

    /** Apre la chat o l'SMS con il testo pronto: a inviarlo sei tu. */
    private fun write(a: Answer.Do, c: Contact, text: String) {
        if (a.arg.startsWith("wa")) host.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + (android.telephony.PhoneNumberUtils.formatNumberToE164(c.number, country()) ?: c.number).filter { it.isDigit() } + if (text.isEmpty()) "" else "?text=" + Uri.encode(text))))
        else host.start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", c.number, null)).putExtra("sms_body", text)); close()
    }
    private fun messageRows(a: Answer.Do) {
        val (who, text) = Orders.split(a.arg.substringAfter('|'), people)
        if (who.isEmpty()) list.addView(big(R.drawable.ic_chat, tr(R.string.o_no_contact), tr(R.string.o_no_contact_why)) { settings() })
        who.forEachIndexed { i, c -> list.addView(big(R.drawable.ic_chat, tr(if (a.arg.startsWith("wa")) R.string.o_write_wa else R.string.o_write, c.name), listOf(c.number, text).filter { it.isNotEmpty() }.joinToString(" · "), i == 0) { write(a, c, text) }) }
    }
    private fun battery() = "${context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%"

    /** Ogni cosa fatta insieme avvicina un po': se il livello sale, Pip lo dice. */
    private fun useful(g: Bond.Gain = Bond.Gain.USE) { val up = Bond.gain(context, g) ?: return; done = Done(R.drawable.ic_heart, tr(R.string.bond_up, up), Outfit.entries.firstOrNull { it.level == up }?.let { tr(R.string.bond_gift, tr(it.title)) }) { host.start(Intent(context, BondActivity::class.java)); close() }; pip.react(PipView.Mood.HAPPY, 3f); if (home) render() }

    private fun finished() { input.setText(""); say(tr(R.string.all_done)); pip.react(PipView.Mood.HAPPY); performHapticFeedback(HapticFeedbackConstants.CONFIRM); useful(); scroll.scrollTo(0, 0) }
    private fun stick(s: String) { Presence.setNote(context, s); performHapticFeedback(HapticFeedbackConstants.CONFIRM); input.setText(""); close() }

    // ---- Memoria ----

    /** Promemoria a momento appena creato: è già nella scheda in cima, non si ripete sotto. */
    private var fresh = 0L
    private var memory = false; private var forgot: List<Fact>? = null
    private fun showMemory(on: Boolean) { memory = on; forgot = null; input.setText(""); hush(); render(); scroll.scrollTo(0, 0); list.turn(if (on) 1 else -1) }
    private fun recall(a: String) {
        when (a.firstOrNull()) {
            null -> showMemory(true)
            '+' -> { val (f, was) = Recall.add(context, Recall.tell(a.drop(1), System.currentTimeMillis()) ?: return); done = Done(factIcon(f), tr(R.string.mem_saved), told(f), R.string.undo, null, { Recall.save(context, was) }) { showMemory(true) }; finished() }
            '?' -> fact(a)?.let { copy(answerOf(it)) }
            else -> keyboard()
        }
    }
    private fun fact(a: String) = Recall.known.firstOrNull { "?${it.id}" == a }
    private fun factIcon(f: Fact) = if (f.place.isEmpty()) R.drawable.ic_check else R.drawable.ic_place
    private fun told(f: Fact) = f.text + " · " + f.place.ifEmpty { Recall.ago(context, f.times.first()) }
    private fun answerOf(f: Fact) = f.place.ifEmpty { Recall.ago(context, f.times.first()) }
    private fun detail(f: Fact) = f.text + " · " + if (f.place.isNotEmpty()) tr(R.string.mem_told, Recall.date(context, f.times.first())) else Recall.date(context, f.times.first()) + (Recall.pace(f)?.let { " · " + tr(R.string.mem_pace, it) } ?: "")
    private fun recallRows(a: String, q: String) {
        when (a.firstOrNull()) {
            '+' -> Recall.tell(a.drop(1), System.currentTimeMillis())?.let { f -> list.addView(big(factIcon(f), tr(R.string.mem_keep), told(f)) { recall(a) }) }
            '?' -> { val f = fact(a) ?: return; list.addView(reply(icon(factIcon(f)), q, answerOf(f), detail(f)) { copy(answerOf(f)) })
                if (f.place.isEmpty()) list.addView(big(R.drawable.ic_plus, tr(R.string.mem_again), f.text, false) { val (_, was) = Recall.add(context, Fact(f.id, f.text, "", listOf(System.currentTimeMillis()))); done = Done(R.drawable.ic_check, tr(R.string.mem_saved), f.text + " · " + tr(R.string.mem_today), R.string.undo, null, { Recall.save(context, was) }) { showMemory(true) }; finished() })
                list.addView(big(R.drawable.ic_note, tr(R.string.memory), tr(R.string.mem_all), false) { showMemory(true) }) }
            '!' -> list.addView(big(R.drawable.ic_place, tr(R.string.mem_unknown), tr(R.string.mem_teach)) { ask(tr(R.string.mem_type) + "_") })
            else -> list.addView(big(R.drawable.ic_note, tr(R.string.memory), tr(R.string.mem_all)) { showMemory(true) })
        }
    }
    private fun memoryRows() {
        val l = Recall.known; pip.mood(PipView.Mood.CALM); says.text = tr(if (l.isEmpty()) R.string.mem_empty else R.string.memory)
        list.addView(big(R.drawable.ic_plus, tr(R.string.mem_new), tr(R.string.mem_teach)) { memory = false; ask(tr(R.string.mem_type) + "_") })
        forgot?.let { was -> list.addView(row(R.drawable.ic_close, tr(R.string.mem_forgot), p.accentText) { Recall.save(context, was); forgot = null; render() }) }
        for (f in l) list.addView(kept(f.text, if (f.place.isEmpty()) answerOf(f) + " · " + Recall.date(context, f.times.first()) else f.place, tr(R.string.mem_forget)) { forgot = l; Recall.save(context, l - f); render() })
    }
    /** Riga con due testi e la crocetta. */
    private fun kept(head: String, sub: String, off: String, drop: () -> Unit) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; pad(8, 8); addView(context.label(head, 16f, p.text).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }); addView(context.label(sub, 14f, p.accentText).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(4) }) }, LinearLayout.LayoutParams(0, wrap, 1f))
        addView(ImageView(context).apply { setImageResource(R.drawable.ic_close); imageTintList = ColorStateList.valueOf(p.muted); scaleType = ImageView.ScaleType.CENTER; contentDescription = off; background = tappable(p.ripple, context.dp(24f)); setOnClickListener { drop() } }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
    }
    /** Promemoria che aspettano un momento e, se Pip è nascosto, il modo di richiamarlo. */
    private fun waiting() {
        if (Presence.away(context) && Guard.wanted(context)) list.addView(big(R.drawable.ic_wind, tr(R.string.hide_now, Presence.clock(context)), tr(R.string.hide_show)) { Presence.back(context); say(tr(R.string.hide_back)); render() }, LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(12) })
        val l = Cues.all(context).filter { it.id != fresh || done == null }; if (l.isEmpty()) return
        list.addView(title(tr(R.string.cue_title))); l.forEach { q -> list.addView(kept(q.text, tr(q.moment.title), tr(R.string.delete_reminder)) { Cues.remove(context, q.id); render() }) }; list.addView(View(context), LinearLayout.LayoutParams(1, context.dp(12)))
    }

    private var shop = false
    private fun showShop(on: Boolean) { shop = on; input.setText(""); hush(); render(); scroll.scrollTo(0, 0); list.turn(if (on) 1 else -1) }
    private fun shopRow(i: Shop.Item) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = context.dp(48); pad(8, 0); background = tappable(p.ripple, context.dp(14f))
        addView(object : View(context) { private val f = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = context.dp(2f); strokeCap = android.graphics.Paint.Cap.ROUND }
            override fun onDraw(c: android.graphics.Canvas) { val r = context.dp(10f); val x = width / 2f; val y = height / 2f; f.style = if (i.taken) android.graphics.Paint.Style.FILL else android.graphics.Paint.Style.STROKE; f.color = if (i.taken) ACCENT else p.muted; c.drawCircle(x, y, r, f)
                if (i.taken) { f.color = 0xFF1B1310.toInt(); c.drawLine(x - r * .4f, y, x - r * .1f, y + r * .34f, f); c.drawLine(x - r * .1f, y + r * .34f, x + r * .45f, y - r * .34f, f) } } }, LinearLayout.LayoutParams(context.dp(32), context.dp(32)))
        addView(context.label(i.text, 16f, if (i.taken) p.muted else p.text).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END; if (i.taken) paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG }, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginStart = context.dp(10) })
        isSelected = i.taken; contentDescription = i.text + if (i.taken) ", " + tr(R.string.shop_taken) else ""
        setOnClickListener { Shop.flip(context, i.text); performHapticFeedback(HapticFeedbackConstants.CONFIRM); if (Shop.left(context) == 0) { say(tr(R.string.shop_all)); pip.act(PipView.Act.HOP) }; render() }
    }
    /** Nella schermata iniziale solo quello che manca, e non più di quattro righe. */
    private fun shopping() {
        val l = Shop.all(context).filter { !it.taken }; if (l.isEmpty()) return
        list.addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; addView(title(tr(R.string.shop)), LinearLayout.LayoutParams(0, wrap, 1f))
            addView(context.label(if (l.size > 4) tr(R.string.shop_more, l.size) else tr(R.string.open), 13f, p.accentText, true).apply { gravity = Gravity.CENTER; minimumHeight = context.dp(40); pad(10, 0); background = tappable(p.ripple, context.dp(14f)); setOnClickListener { showShop(true) } }) })
        l.take(4).forEach { list.addView(shopRow(it)) }; list.addView(View(context), LinearLayout.LayoutParams(1, context.dp(12)))
    }
    private fun shopRows() {
        val l = Shop.all(context); pip.mood(PipView.Mood.CALM); says.text = if (l.isEmpty()) tr(R.string.shop_empty) else if (l.all { it.taken }) tr(R.string.shop_all) else tr(R.string.shop_left, l.count { !it.taken })
        list.addView(big(R.drawable.ic_plus, tr(R.string.shop_new), tr(R.string.shop_new_how)) { shop = false; ask(tr(R.string.shop_type) + "_") })
        l.forEach { list.addView(shopRow(it)) }
        if (l.any { it.taken }) list.addView(row(R.drawable.ic_close, tr(R.string.shop_clean), p.muted) { Shop.clean(context); render() })
        if (l.any { !it.taken }) list.addView(row(R.drawable.ic_go, tr(R.string.shop_send), p.muted) { host.start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, l.filter { !it.taken }.joinToString("\n") { "• " + it.text }), null)); close() })
    }

    private var help = false; private var tried = false
    private fun showHelp(on: Boolean) { help = on; tried = false; input.setText(""); if (on) context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0); render(); scroll.scrollTo(0, 0); list.turn(if (on) 1 else -1) }

    private var away = false
    /** Accanto al campo: la lente sulla schermata iniziale, la freccia per tornarci da tutte le altre, lettere comprese. */
    private fun lead() {
        val out = away || reach.letter != null; lead.swap(if (out) R.drawable.ic_back else R.drawable.ic_search); lead.imageTintList = ColorStateList.valueOf(if (out) p.text else p.muted)
        lead.contentDescription = tr(if (reach.letter != null) R.string.back_home else if (out) R.string.back else R.string.search); lead.setOnClickListener { if (away || reach.letter != null) back() else keyboard() }
    }

    /** Un passo indietro: dall'esempio all'elenco, dall'elenco all'inizio, dall'inizio si chiude. */
    fun back() {
        when {
            closing -> {}
            reach.letter != null -> reach.hide()
            clip != null || menu != null -> { clip = null; menu = null; render(); list.turn(-1) }
            shop -> showShop(false)
            memory -> showMemory(false)
            help -> showHelp(false)
            query().isNotEmpty() && !hearing -> showHelp(tried)
            up > 0f && home -> settle(0f)
            else -> close()
        }
    }

    private fun helpRows() {
        says.text = tr(R.string.help_intro)
        list.addView(row(R.drawable.ic_back, tr(R.string.back_to_menu), p.accentText) { back() })
        resources.getStringArray(R.array.help).map { it.substringBefore('|') to it.substringAfter('|') }
            .forEach { (q, what) -> list.addView(big(R.drawable.ic_go, q.replaceFirstChar { it.uppercase() }, what, false) { input.setText(q); input.setSelection(q.length); tried = true; scroll.scrollTo(0, 0) }) }
    }

    private fun dial(c: Contact) { host.start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", c.number, null))); close() }

    private fun render() {
        val q = query()
        if (q.isEmpty() && editing != null) editing = null
        save.visibility = if (q.isEmpty() || hearing) GONE else VISIBLE
        mic.visibility = if (hearing || q.isEmpty() && host.canListen) VISIBLE else GONE
        mic.swap(if (hearing) R.drawable.ic_close else R.drawable.ic_mic)
        mic.contentDescription = if (hearing) tr(R.string.stop_listening) else tr(R.string.dictate)
        mic.imageTintList = ColorStateList.valueOf(if (hearing) 0xFF1B1310.toInt() else p.accentText)
        mic.background = tappable(p.ripple, context.dp(16f), if (hearing) round(ACCENT, context.dp(16f)) else null)
        command = if (editing == null) Brain.command(q) else null
        val find = (command as? Brain.Open)?.name ?: q
        if (editing != null) save.swap(R.drawable.ic_check)
        list.removeAllViews(); clocks.clear(); filling++; if (q.isNotEmpty()) help = false
        val away = (help || q.isNotEmpty() || clip != null || menu != null || shop || memory) && !hearing
        home = !away && !hearing && voiceAsk == null && editing == null; letters.visibility = if (home && letters.ready) VISIBLE else GONE; handle.visibility = if (home) VISIBLE else INVISIBLE; if (!home) reach.hide(); name(); deck.requestLayout()
        this.away = away; lead()
        results = if (editing != null || command is Brain.Jot) emptyList() else AppSearch.search(find, apps, usage.counts)
        if (command == null && editing == null && results.isEmpty()) Regex("^(?:nota|note)\\s+(.+)$", RegexOption.IGNORE_CASE).find(q)?.let { command = Brain.Jot(it.groupValues[1].replaceFirstChar { c -> c.uppercase() }) }
        answer = if (editing != null || q.isEmpty() || command != null) null else Brain.answer(q, LocalDateTime.now())
        if (answer != null && answer !is Answer.Value && answer !is Answer.Pick && answer !is Answer.Do && (answer as? Answer.Remind)?.asked != false) results = emptyList()
        if (editing == null) {
            val a = answer; val run = understood()
            save.swap(when { !run -> R.drawable.ic_plus; a is Answer.Remind && a.timer || a is Answer.Pick && a.timer -> R.drawable.ic_timer
                a is Answer.Remind || a is Answer.When || a is Answer.Pick -> R.drawable.ic_bell; a is Answer.Value -> R.drawable.ic_check; else -> R.drawable.ic_go })
            save.contentDescription = if (run) tr(R.string.run) else tr(R.string.save_as_note)
        } else save.contentDescription = tr(R.string.save)
        when {
            help && q.isEmpty() && !hearing && voiceAsk == null -> { pip.mood(PipView.Mood.CALM); helpRows() }
            clip != null && q.isEmpty() && !hearing -> clipRows(clip!!)
            menu != null && q.isEmpty() && !hearing -> menuRows(menu!!)
            shop && q.isEmpty() && !hearing && voiceAsk == null -> shopRows()
            memory && q.isEmpty() && !hearing && voiceAsk == null -> memoryRows()
            editing != null -> { pip.mood(PipView.Mood.READING); says.text = tr(R.string.edit_note); notes() }
            voiceAsk != null && q.isEmpty() -> voiceRows(voiceAsk!!)
            q.isEmpty() -> { pip.mood(if (hearing) PipView.Mood.LISTENING else vibe.mood); says.text = note ?: hello(); if (home) { doneRow(); copiedRow(); tipRow() }; if (tight) rapid(); waiting(); reminders(); shopping(); pins(); recents(); if (!tight) rapid(); if (home) asks(); people(); notes(); list.addView(row(R.drawable.ic_go, tr(R.string.what_to_ask), p.muted) { showHelp(true) }); if (up > 0f && home) extras() }
            else -> {
                val found = if (command != null) emptyList() else Contacts.search(q, people); val a = answer; val game = Game.known(q); val wall = Scene.asked(q)
                val (inNotes, inReminders) = if (command == null && (a == null || a is Answer.Remind && !a.asked)) kept(q) else emptyList<Note>() to emptyList(); val need = if (a == null && command == null) Brain.prompt(q) else null; val ideas = if (a == null && command == null && need == null) ideas(q) else emptyList()
                val lost = results.isEmpty() && loaded && a == null && found.isEmpty() && inNotes.isEmpty() && inReminders.isEmpty() && !game && !wall && command !is Brain.Jot && need == null && ideas.isEmpty()
                pip.mood(if (lost) PipView.Mood.PUZZLED else PipView.Mood.READING)
                pip.lookAt(-.4f + q.length / 14f)
                says.text = when {
                    a is Answer.Remind && a.timer -> tr(R.string.ask_timer)
                    a is Answer.Pick -> if (a.timer) tr(R.string.ask_long) else tr(R.string.ask_hour)
                    need != null -> tr(R.string.go_on)
                    a is Answer.Do && (a.kind in Toss.kinds || a.kind == Answer.Kind.BATTERY || a.kind == Answer.Kind.RECALL && a.arg.startsWith("?")) -> tr(R.string.result)
                    a is Answer.Do && a.kind == Answer.Kind.RECALL && a.arg.startsWith("!") -> tr(R.string.mem_dunno)
                    a is Answer.Do && !plainSettings(a) -> tr(R.string.right_away)
                    a is Answer.Remind && a.asked -> tr(R.string.ask_remind)
                    a is Answer.Remind -> tr(R.string.ask_remind_too)
                    a is Answer.When -> tr(R.string.ask_when)
                    a is Answer.Value -> tr(R.string.result)
                    command is Brain.Jot -> tr(R.string.ask_note)
                    game -> tr(R.string.lets_play)
                    lost -> tr(R.string.no_results)
                    results.isEmpty() && found.isEmpty() -> tr(if (inNotes.size + inReminders.size > 0) R.string.found_some else R.string.maybe)
                    results.isNotEmpty() && found.isEmpty() && AppSearch.guess(find, results.first()) -> tr(R.string.maybe)
                    results.size + found.size == 1 -> if (results.isEmpty()) tr(R.string.found) else tr(R.string.found_app)
                    else -> tr(R.string.found_some)
                }
                val now = LocalDateTime.now()
                when (a) {
                    is Answer.Remind -> if (a.timer) list.addView(big(R.drawable.ic_timer, tr(R.string.start_timer, Brain.left(java.time.Duration.between(now, a.at).toMillis())), Brain.named(a.text)) { remind(a) }) else if (a.asked) list.addView(big(R.drawable.ic_bell, listOfNotNull(Brain.describe(a.at, now), tr(a.every.title).takeIf { a.every != Every.ONCE }).joinToString(" · "), a.text) { remind(a) })
                    is Answer.When -> a.choices.forEachIndexed { i, c -> list.addView(big(R.drawable.ic_bell, Brain.describe(c.at, now), if (i == 0) c.text else null, i == 0) { remind(c) }) }
                    is Answer.Pick -> list.addView(chips(a))
                    is Answer.Do -> if (a.kind in Toss.kinds) list.addView(luck(a, q)) else if (a.kind == Answer.Kind.MESSAGE) messageRows(a) else if (a.kind == Answer.Kind.RECALL) recallRows(a.arg, q)
                    else if (a.kind == Answer.Kind.BATTERY) list.addView(reply(icon(R.drawable.ic_check), q, battery(), if (context.getSystemService(BatteryManager::class.java).isCharging) tr(R.string.o_charging) else null) { copy(battery()) }) else {
                        val (icon, head, sub) = when (a.kind) {
                            Answer.Kind.TORCH -> Triple(R.drawable.ic_torch, if (a.arg == "off" || a.arg == "" && Torch.on) tr(R.string.torch_off) else tr(R.string.torch_on), null)
                            Answer.Kind.PHONE -> Orders.of(a).let { (x, v) -> Triple(x.icon, Orders.title(context, x, v), Orders.sub(x, v, now)) }
                            Answer.Kind.SETTINGS -> Triple(R.drawable.ic_tune, tr(R.string.settings), null); Answer.Kind.HABITS -> Triple(R.drawable.ic_go, tr(R.string.habits), null); Answer.Kind.QUICK -> Triple(R.drawable.ic_phone, tr(R.string.edit_quick), null); Answer.Kind.HELP -> Triple(R.drawable.ic_go, tr(R.string.what_to_ask), null); Answer.Kind.ABOUT -> Triple(R.drawable.ic_go, tr(R.string.about), null)
                            Answer.Kind.SHOP -> if (a.arg.isEmpty()) Triple(R.drawable.ic_cart, tr(R.string.shop), Shop.left(context).let { if (it == 0) tr(R.string.shop_empty) else tr(R.string.shop_left, it) }) else Triple(R.drawable.ic_cart, tr(if (a.arg[0] == '+') R.string.shop_add else R.string.shop_remove), a.arg.drop(1).lines().joinToString(", "))
                            Answer.Kind.CUE -> Cues.of(a).let { Triple(R.drawable.ic_bell, tr(it.moment.title), it.text) }; Answer.Kind.STICK -> Triple(R.drawable.ic_pin, tr(R.string.stick), a.arg)
                            Answer.Kind.HIDE -> Triple(R.drawable.ic_wind, tr(if (a.arg == "0") R.string.hide_show else R.string.hide_title), if (a.arg == "0") null else tr(R.string.hide_until, a.arg.toInt().let { m -> java.time.Instant.ofEpochMilli(Presence.until(m)).atZone(ZoneId.systemDefault()).let { Brain.clock(it.hour, it.minute) } }))
                            Answer.Kind.CALM -> Triple(R.drawable.ic_wind, tr(R.string.calm), tr(R.string.calm_how)); Answer.Kind.BOND -> Triple(R.drawable.ic_heart, tr(R.string.bond), tr(R.string.bond_level, Bond.level(context)))
                            Answer.Kind.FOCUS -> Triple(R.drawable.ic_timer, tr(R.string.focus_start, a.arg.toInt()), tr(R.string.focus_how))
                            Answer.Kind.WEB -> Triple(R.drawable.ic_search, tr(R.string.search_web), a.arg); Answer.Kind.MAP -> Triple(R.drawable.ic_go, tr(R.string.open_maps), a.arg)
                            else -> error(a.kind)
                        }
                        list.addView(big(icon, head, sub, !plainSettings(a) || results.isEmpty()) { perform(a) })
                    }
                    is Answer.Value -> list.addView(reply(icon(R.drawable.ic_check), q, a.text, tr(if (copiedValue == a.text) R.string.copied_already else R.string.tap_copy)) { copy(a.text) })
                    null -> {}
                }
                if (need != null) list.addView(tr(need).split('|').let { (ask, eg) -> big(R.drawable.ic_go, ask, eg) { keyboard() } })
                if (game) { val g = Game.asked(q); list.addView(big(R.drawable.ic_play, tr(g?.title ?: R.string.games), tr(g?.how ?: R.string.four_games)) { play(g) }) }
                if (wall) list.addView(big(R.drawable.ic_wall, tr(R.string.scenes), tr(R.string.scenes_why)) { wallpapers() })
                results.forEachIndexed { i, r -> list.addView(result(r, find, i == 0 && !game && !wall && (a == null || a is Answer.Remind || a is Answer.Do && plainSettings(a))) ) }
                found.forEach { c -> list.addView(big(R.drawable.ic_phone, c.name, c.number, false) { dial(c) }) }
                inReminders.forEach { r -> list.addView(big(R.drawable.ic_bell, r.text, r.line(context), false) { edit(r.id) }) }
                inNotes.forEach { n -> list.addView(big(R.drawable.ic_note, n.text.lineSequence().first(), n.text.substringAfter('\n', "").ifEmpty { null }, false) { editing = n; input.setText(n.text); input.setSelection(input.length()) }) }
                if (a is Answer.Remind && !a.asked) list.addView(big(R.drawable.ic_bell, Brain.describe(a.at, now), tr(R.string.remind_me), false) { remind(a) })
                if (ideas.isNotEmpty()) list.addView(strip(ideas.map { it to it }), LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(6); bottomMargin = context.dp(6) })
                if (need == null && (a !is Answer.Do || plainSettings(a) || a.kind == Answer.Kind.RECALL && a.arg.startsWith("+"))) list.addView(saveRow((command as? Brain.Jot)?.text ?: q))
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
                val h = height.toFloat(); val f = (r.rest().toFloat() / (r.at - r.start).coerceAtLeast(1)).coerceIn(0f, 1f)
                paint.color = p.ripple; c.drawRoundRect(0f, 0f, width.toFloat(), h, h / 2, h / 2, paint)
                paint.color = ACCENT; if (f > 0) c.drawRoundRect(0f, 0f, maxOf(h, width * f), h, h / 2, h / 2, paint)
            }
        }
        val update = {
            time.text = Brain.left(r.rest()); bar.invalidate()
            if (r.rest() <= 0 && query().isEmpty() && Reminders.find(context, r.id)?.fired != false) post { render() }
        }
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                contentDescription = tr(R.string.rem_edit_timer) + ": " + r.text; background = tappable(p.ripple, context.dp(14f)); setOnClickListener { edit(r.id) }
                addView(time); addView(context.label(if (r.left > 0) r.text + " · " + tr(R.string.rem_paused) else r.text, 14f, p.muted).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = context.dp(2) })
            }, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(context.label(tr(R.string.plus_minute), 15f, p.accentText, true).apply {
                gravity = Gravity.CENTER; minimumHeight = context.dp(48); pad(12, 0); background = tappable(p.ripple, context.dp(16f))
                setOnClickListener { Reminders.plus(context, r.id); render() }
            })
            addView(ImageView(context).apply {
                setImageResource(if (r.left > 0) R.drawable.ic_start else R.drawable.ic_pause); imageTintList = ColorStateList.valueOf(p.accentText); scaleType = ImageView.ScaleType.CENTER
                contentDescription = tr(if (r.left > 0) R.string.rem_resume else R.string.pause); background = tappable(p.ripple, context.dp(24f))
                setOnClickListener { Reminders.pause(context, r.id); render() }
            }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_close); imageTintList = ColorStateList.valueOf(p.muted); scaleType = ImageView.ScaleType.CENTER
                contentDescription = tr(R.string.cancel_timer); background = tappable(p.ripple, context.dp(24f))
                setOnClickListener { Reminders.remove(context, r.id); undoReminder = r; if (r.fired && r.late >= 2) { say(Wit.pick(context, R.array.wit_finally)); pip.react(PipView.Mood.HAPPY) }; render() }
            }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
        })
        addView(bar, LinearLayout.LayoutParams(match, context.dp(5)).apply { topMargin = context.dp(10); marginEnd = context.dp(10) })
        update(); clocks += update
    }

    private fun reminders() {
        val all = Reminders.all(context).filter { it.id.toLong() != done?.id }; val u = undoReminder
        if (all.isEmpty() && u == null) return
        list.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(title(if (all.isNotEmpty() && all.all { it.timer }) tr(R.string.timers_title) else tr(R.string.reminders_title)), LinearLayout.LayoutParams(0, wrap, 1f))
            addView(context.label(tr(R.string.add), 13f, p.accentText, true).apply { gravity = Gravity.CENTER; minimumHeight = context.dp(40); pad(10, 0); background = tappable(p.ripple, context.dp(14f)); contentDescription = tr(R.string.rem_new); setOnClickListener { edit() } })
        })
        if (u != null) list.addView(row(R.drawable.ic_close, tr(R.string.reminder_deleted), p.accentText) { Reminders.restore(context, u); undoReminder = null; render() })
        all.filter { it.timer && !it.fired }.forEach { list.addView(countdown(it), LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = context.dp(8) }) }
        all.filter { !it.timer || it.fired }.forEach { r ->
            list.addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = tappable(p.ripple, context.dp(14f)); setOnClickListener { edit(r.id) }
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; pad(8, 8)
                    addView(context.label(r.text, 16f, p.text).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                    val at = context.label(r.line(context), 14f, p.accentText); clocks += { at.text = r.line(context) }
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
        val byPkg = apps.groupBy { it.pkg }; val fixed = pinned().map { it.pkg }.toSet()
        val usual = usage.usual.filter { it !in fixed }.mapNotNull { byPkg[it]?.first() }.take(5).takeIf { it.size >= 3 }.orEmpty()
        val recent = usage.recent.filter { p -> p !in fixed && usual.none { it.pkg == p } }.mapNotNull { byPkg[it]?.first() }.take(if (usual.isEmpty() && fixed.isEmpty()) 10 else 5)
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
        dials = if (tight) null else list.getChildAt(list.childCount - 1)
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
        setOnLongClickListener { menu = a; note = null; render(); scroll.scrollTo(0, 0); list.turn(1); true }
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
        val all = host.notes.all().filter { it.id != done?.id }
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
                setOnLongClickListener { offer(n.text); true }
            })
        }
    }

    private fun keyboard() {
        input.requestFocus()
        context.getSystemService(InputMethodManager::class.java).showSoftInput(input, 0)
    }

    /** Tastiera subito, appena la finestra può riceverla. */
    fun type() { typing = true; if (hasWindowFocus()) { typing = false; keyboard() } }
    private var typing = false
    /** Preparato ma mai mostrato: la bozza letta torna al suo posto. */
    fun shelve() = keep()

    fun enter() {
        if (vibe.mood != PipView.Mood.SLEEPY) pip.wave() else pip.yawn()
        Wit.met(context); tip?.let { Hints.seen(context, it) }
        fade(0, 255, 200) { postDelayed({ seen = true }, 300) }
        // Le lettere si spiegano da sole le prime volte, finché non si usano.
        val prefs = context.getSharedPreferences("pip", Context.MODE_PRIVATE); val seen = prefs.getInt("reachSeen", 0)
        if (!prefs.getBoolean("reachKnown", false) && seen < 4 && note == null) { prefs.edit().putInt("reachSeen", seen + 1).apply(); say(tr(R.string.reach_hint)) }
        useful(Bond.Gain.DAY)
        sheet.alpha = 0f
        sheet.translationY = context.dp(90f)
        sheet.animate().alpha(1f).translationY(0f).setDuration(340).setInterpolator(ease).start()
    }

    /** Tolto di mezzo mentre sfumava: l'animazione rimasta non deve chiudere anche il pannello nuovo. */
    fun drop() { veil?.removeAllListeners(); veil?.cancel(); sheet.animate().cancel() }

    private fun veil(a: Int) { scrim.alpha = a; scenery?.alpha = a / 255f }
    private fun fade(from: Int, to: Int, ms: Long, end: () -> Unit) {
        veil?.removeAllListeners(); veil?.cancel()
        veil(from)
        veil = android.animation.ValueAnimator.ofInt(from, to).apply {
            duration = ms; interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { veil(it.animatedValue as Int) }
            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) = end() })
            start()
        }
    }

    /** Quello che si stava scrivendo si ritrova riaprendo Pip: non le ricerche, solo testi veri. */
    private fun keep() {
        val q = query(); val e = editing; val worth = !hearing && (e != null && q != e.text || command is Brain.Jot || answer is Answer.Remind || q.length >= 12 && results.isEmpty())
        draft = if (q.isNotEmpty() && worth) Draft(q, e?.id, clock()) else null
    }
    private fun recall() {
        val d = draft ?: return; draft = null; if (clock() - d.at > 30 * 60_000) return
        editing = d.note?.let { id -> host.notes.all().firstOrNull { it.id == id } }; input.setText(d.text); input.setSelection(input.length())
    }

    fun close() {
        if (closing) return
        closing = true; host.closing()
        if (hearing) { hearing = false; host.listen(false) }
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        pip.leave()
        // Scheda su un livello solo mentre sfuma, così le parti sovrapposte non si vedono in trasparenza.
        rise.stop(); sheet.animate().alpha(0f).translationY(sheet.translationY + context.dp(56f)).setDuration(180).withLayer().start()
        fade(scrim.alpha, 0, 220) { sheet.alpha = 0f; host.closed() }
    }

    private class Draft(val text: String, val note: Long?, val at: Long)
    companion object {
        private var draft: Draft? = null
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

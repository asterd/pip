package app.pip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP

class PipService : Service(), PanelHost {
    private lateinit var wm: WindowManager
    private val hub by lazy { Hub.get(this) }
    private var shape = Configuration()
    private var handle: HandleView? = null
    private var panel: PanelView? = null
    private var apps = emptyList<AppEntry>()
    private var people = emptyList<Contact>()
    private var alert: AlertView? = null
    private var usage = Usage(emptyList(), emptyMap())
    override val notes by lazy { NoteStore.shared(this) }

    private val homePressed = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { when (i.action) {
            Intent.ACTION_SCREEN_ON -> { Guard.ensure(this@PipService); handle?.dress(); shade(); live(true) }
            Intent.ACTION_SCREEN_OFF -> { main.removeCallbacks(moment); dropBubble() }
            Intent.ACTION_POWER_CONNECTED -> Cues.fire(this@PipService, Moment.PLUG)
            Intent.ACTION_POWER_DISCONNECTED -> Cues.fire(this@PipService, Moment.UNPLUG)
            // Un attimo, così l'avviso compare sopra alla schermata e non al blocco.
            Intent.ACTION_USER_PRESENT -> main.postDelayed({ Cues.fire(this@PipService, Moment.UNLOCK) }, 700)
            else -> panel?.close()
        } }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate(); Guard.born(this)
        wm = getSystemService(WindowManager::class.java)
        current = this; shape = Configuration(resources.configuration)
        Reminders.rescheduleAll(this)
        registerReceiver(homePressed, IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(Intent.ACTION_USER_PRESENT) }, RECEIVER_EXPORTED)
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val front = front()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        running = true
        Guard.watch(this); listenForCues()
        if (handle == null) { addHandle(); live() } else handle?.dress()
        if (i?.action == LOVE) main.postDelayed({ say(Life.thought(this, System.currentTimeMillis())) }, 400)
        if (i?.action == OPEN) open() else if (i?.action == ALERT) alert(i.getIntExtra("id", -1)) else refresh()
        // Dopo aver messo Pip a schermo: con una finestra visibile Android concede il primo piano.
        if (front) tries = 0 else if (tries++ < 6) main.postDelayed({ Guard.start(this) }, 1_500L * tries)
        return START_STICKY
    }

    /** Rimette a posto ciò che il sistema può aver tolto senza avvisare: la finestra o il primo piano. */
    private fun heal() {
        if (!Settings.canDrawOverlays(this)) return
        handle?.let { if (!it.isAttachedToWindow) { hide(it); handle = null } }
        if (handle == null) addHandle()
        // Ripubblicare la notifica quando non serve la farebbe ricomparire a chi l'ha appena scacciata.
        if (foregroundServiceType == 0 && !front()) Guard.start(this)
    }

    private var tries = 0
    /** Quando è Android a ricreare il servizio, il primo piano può essere negato: senza questo controllo Pip si chiudeva. */
    private fun front() = try { startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); true }
        catch (e: IllegalStateException) { android.util.Log.w("Pip", "Primo piano rimandato", e); false }

    /** Una finestra che non si apre o non si chiude non deve fermare tutto il resto. */
    private fun show(v: View, lp: LP) = try { wm.addView(v, lp); true } catch (e: RuntimeException) { android.util.Log.w("Pip", "Finestra non aperta", e); false }
    private fun hide(v: View) = try { wm.removeViewImmediate(v) } catch (e: IllegalArgumentException) { android.util.Log.w("Pip", "Finestra già chiusa", e) }
    private fun move(v: View, lp: LP) = try { wm.updateViewLayout(v, lp) } catch (e: IllegalArgumentException) { android.util.Log.w("Pip", "Finestra non spostata", e) }

    override fun onTaskRemoved(i: Intent?) { super.onTaskRemoved(i); if (Guard.wanted(this)) Guard.watch(this, 3_000) }
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (panel == null) hub.trim() }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, tr(R.string.on_title), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val tap = PendingIntent.getService(this, 0, Intent(this, PipService::class.java).setAction(OPEN), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat).setContentTitle(tr(R.string.on_title))
            .setContentText(tr(R.string.notif_open)).setContentIntent(tap).setOngoing(true).setOnlyAlertOnce(true).setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED)
            .addAction(Notification.Action.Builder(null, tr(R.string.settings), PendingIntent.getActivity(this, 3, Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).build()).build()
    }

    // ---- Mini Pip: agganciato a un bordo o libero sullo schermo ----

    private lateinit var spot: LP
    private var side = 1; private var fx = 1f; private var fy = .42f

    /** Area in cui Pip può stare: lo schermo senza barre e fotocamera. */
    private fun room(): Rect {
        val m = wm.currentWindowMetrics
        val i = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        return Rect(i.left, i.top, m.bounds.width() - i.right, m.bounds.height() - i.bottom)
    }

    private fun settle() {
        val r = room(); val v = handle
        spot.width = if (side == 0) dp(56) else dp(34); spot.height = if (side == 0) dp(56) else dp(96)
        spot.x = when (side) { 1 -> r.right - spot.width; -1 -> r.left; else -> (r.left + fx * (r.width() - spot.width)).toInt() }
        spot.y = (r.top + fy * (r.height() - spot.height)).toInt()
        if (v != null) { v.side = side; move(v, spot) }
        badge?.let { move(it, badgeSpot()) }
    }

    // ---- Farsi da parte ----

    /** Barra di stato nascosta: un video, un gioco o un libro a tutto schermo. */
    private var full = false
    /** La barra c'è, ed è nascosta anche per il sistema. Nel dubbio Pip resta visibile: sparire per sbaglio è peggio che restare. */
    internal var barGone = { wm.currentWindowMetrics.windowInsets.let { it.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top > 0 && !it.isVisible(WindowInsets.Type.statusBars()) } }
    private val shading = Runnable { full = !bar && barGone(); shade() }
    private var bar = true
    /** Decide se e quanto Pip si vede. Con lo schermo intero resta una finestra trasparente e intoccabile: è lei che si accorge di quando finisce. */
    private fun shade() {
        val v = handle ?: return; val gone = playing || Presence.away(this); val duck = full && Presence.ducks(this)
        v.visibility = if (gone) View.INVISIBLE else View.VISIBLE; badge?.visibility = if (gone || duck) View.INVISIBLE else View.VISIBLE; if (gone || duck) dropBubble()
        val a = if (duck) 0f else if (Presence.calm(this)) .55f else 1f; val f = if (duck) spot.flags or LP.FLAG_NOT_TOUCHABLE else spot.flags and LP.FLAG_NOT_TOUCHABLE.inv()
        if (spot.alpha != a || spot.flags != f) { spot.alpha = a; spot.flags = f; move(v, spot) }
        sticky?.visibility = if (playing) View.INVISIBLE else View.VISIBLE
        main.removeCallbacks(shading); if (Presence.away(this)) main.postDelayed(shading, Presence.until(this) - System.currentTimeMillis() + 500)
    }
    private fun watchBars(v: View) = v.setOnApplyWindowInsetsListener { _, i ->
        val on = i.isVisible(WindowInsets.Type.statusBars()); if (on != bar) { bar = on; main.removeCallbacks(shading); main.postDelayed(shading, if (on) 0 else 500) }; i
    }

    private var nest: NestView? = null
    /** Mentre si porta in giro Pip compare in basso il posto dove lasciarlo per un'ora. */
    private fun nest(x: Float, y: Float, done: Boolean): Boolean {
        val r = room(); val w = minOf(dp(230), r.width() - dp(40)); val h = dp(56); val top = r.bottom - h - dp(24)
        val over = y > top - dp(16) && x > r.centerX() - w / 2f - dp(10) && x < r.centerX() + w / 2f + dp(10)
        if (done) { nest?.let { hide(it) }; nest = null; return over }
        val v = nest ?: NestView(this).also { n ->
            val lp = LP(w, h, LP.TYPE_APPLICATION_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.LEFT or Gravity.TOP; setFitInsetsTypes(0); title = "Pip"; this.x = r.centerX() - w / 2; this.y = top }
            if (!show(n, lp)) return false; nest = n; n.alpha = 0f; n.animate().alpha(1f).setDuration(160).start()
        }
        v.over = over; return over
    }

    // ---- Foglietto a vista ----

    private var sticky: StickyView? = null; private var stuck = ""
    private fun stick() {
        val s = Presence.note(this); if (s == stuck && (sticky != null || s.isEmpty())) return
        sticky?.let { hide(it) }; sticky = null; stuck = s; if (s.isEmpty()) return
        val prefs = getSharedPreferences("pip", MODE_PRIVATE); val r = room()
        val lp = LP(LP.WRAP_CONTENT, LP.WRAP_CONTENT, LP.TYPE_APPLICATION_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.LEFT or Gravity.TOP; lp.setFitInsetsTypes(0); lp.title = "Pip"; lp.x = prefs.getInt("stickyX", r.left + dp(16)).coerceIn(r.left, maxOf(r.left, r.right - dp(130))); lp.y = prefs.getInt("stickyY", r.top + dp(60)).coerceIn(r.top, maxOf(r.top, r.bottom - dp(60)))
        var x0 = lp.x; var y0 = lp.y; lateinit var v: StickyView
        v = StickyView(this, s, { dx, dy, done ->
            lp.x = (x0 + dx).toInt().coerceIn(r.left, maxOf(r.left, r.right - v.width)); lp.y = (y0 + dy).toInt().coerceIn(r.top, maxOf(r.top, r.bottom - v.height)); move(v, lp)
            if (done) { x0 = lp.x; y0 = lp.y; prefs.edit().putInt("stickyX", x0).putInt("stickyY", y0).apply() }
        }) { Presence.setNote(this, null) }
        if (show(v, lp)) sticky = v
    }

    // ---- Momenti: si ascolta solo quello che serve ai promemoria in attesa ----

    private val sound by lazy { getSystemService(android.media.AudioManager::class.java) }
    private var ears: android.media.AudioDeviceCallback? = null; private var line: android.media.AudioManager.OnModeChangedListener? = null
    private fun listenForCues() {
        val waits = Cues.all(this).map { it.moment }.toSet()
        if (Moment.AUDIO in waits && ears == null) ears = object : android.media.AudioDeviceCallback() {
            // La prima chiamata elenca quello che è già collegato: non è un momento.
            private var first = true
            override fun onAudioDevicesAdded(l: Array<android.media.AudioDeviceInfo>) { if (first) { first = false; return }; if (l.any { it.isSink && it.type in HEADSETS }) Cues.fire(this@PipService, Moment.AUDIO) }
        }.also { sound.registerAudioDeviceCallback(it, main) }
        else if (Moment.AUDIO !in waits) { ears?.let { sound.unregisterAudioDeviceCallback(it) }; ears = null }
        if (Moment.CALL in waits && line == null) { var talking = busy(sound.mode); line = android.media.AudioManager.OnModeChangedListener { m -> val now = busy(m); if (talking && !now) main.postDelayed({ Cues.fire(this, Moment.CALL) }, 900); talking = now }.also { sound.addOnModeChangedListener(mainExecutor, it) } }
        else if (Moment.CALL !in waits) { line?.let { sound.removeOnModeChangedListener(it) }; line = null }
    }
    private fun busy(m: Int) = m == android.media.AudioManager.MODE_IN_CALL || m == android.media.AudioManager.MODE_IN_COMMUNICATION
    private fun deaf() { ears?.let { sound.unregisterAudioDeviceCallback(it) }; ears = null; line?.let { sound.removeOnModeChangedListener(it) }; line = null }

    private fun addHandle() {
        val prefs = getSharedPreferences("pip", MODE_PRIVATE)
        side = prefs.getInt("side", 1); fx = prefs.getFloat("x", 1f); fy = prefs.getFloat("y", .42f)
        spot = LP(1, 1, LP.TYPE_APPLICATION_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        spot.gravity = Gravity.LEFT or Gravity.TOP
        spot.setFitInsetsTypes(0); spot.layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        spot.title = "Pip"
        settle()
        val v = HandleView(this, { open() }) { x, y, done -> drag(x, y, done) }
        v.search = { open(true) }; v.talk = { if (canListen) listen(true) else open(true) }; v.ready = ::prepare
        v.side = side; full = false; bar = true; watchBars(v)
        if (!show(v, spot)) return
        handle = v
        showTimer(); shade(); stick()
    }

    // ---- Tempo rimasto sotto il mini Pip ----

    private var badge: android.widget.Chronometer? = null
    private fun badgeSpot(): LP {
        val r = room(); val w = dp(58); val h = dp(26)
        return LP(w, h, LP.TYPE_APPLICATION_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.LEFT or Gravity.TOP; setFitInsetsTypes(0); title = "Pip"
            // Oltre l'80% di opacità Android blocca i tocchi alle app sottostanti.
            alpha = .8f
            x = (spot.x + spot.width / 2 - w / 2).coerceIn(r.left + dp(2), r.right - w - dp(2))
            val low = spot.y + spot.height / 2 + dp(26)
            y = if (low + h <= r.bottom) low else spot.y + spot.height / 2 - dp(26) - h
        }
    }

    private fun showTimer() {
        val now = System.currentTimeMillis()
        val t = if (handle == null) null else Reminders.all(this).firstOrNull { it.timer && it.waiting && it.at > now }
        if (t == null) { badge?.let { it.stop(); hide(it) }; badge = null; return }
        val v = badge ?: android.widget.Chronometer(this).apply {
            val p = Palette(this@PipService)
            isCountDown = true; gravity = Gravity.CENTER; textSize = 13f; setTextColor(p.text); includeFontPadding = false
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL); fontFeatureSettings = "tnum"
            background = round(p.card, dp(13f))
        }.also { if (!show(it, badgeSpot())) return; badge = it }
        v.base = android.os.SystemClock.elapsedRealtime() + (t.at - now); v.start()
    }

    /** Il dito porta Pip in giro; lasciato vicino a un bordo ci si aggancia. */
    private fun drag(x: Float, y: Float, done: Boolean) {
        dropBubble(); shelve()
        if (nest(x, y, done) && done) {
            // Torna dov'era: quando ricompare lo si ritrova al solito posto.
            getSharedPreferences("pip", MODE_PRIVATE).let { side = it.getInt("side", 1); fx = it.getFloat("x", 1f); fy = it.getFloat("y", .42f) }; settle()
            Presence.leave(this, Presence.until(60)); android.widget.Toast.makeText(this, tr(R.string.hide_bye, Presence.clock(this)), android.widget.Toast.LENGTH_LONG).show(); return
        }
        val r = room(); val size = dp(56)
        fx = ((x - size / 2 - r.left) / (r.width() - size)).coerceIn(0f, 1f)
        fy = ((y - size / 2 - r.top) / (r.height() - size)).coerceIn(0f, 1f)
        side = if (!done) 0 else if (x < r.left + r.width() * .13f) -1 else if (x > r.right - r.width() * .13f) 1 else 0
        settle()
        if (done) getSharedPreferences("pip", MODE_PRIVATE).edit().putInt("side", side).putFloat("x", fx).putFloat("y", fy).apply()
    }

    // ---- Piccola vita propria: solo a schermo acceso, mai con batteria bassa ----

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var bubble: View? = null
    private val moment = Runnable { stir(); live() }
    private var hinting = false
    private val hush = Runnable { if (bubble != null && !hinting) Life.received(this, false); dropBubble() }
    private fun live(woken: Boolean = false) { main.removeCallbacks(moment); main.postDelayed(moment, Life.pause(woken)) }

    private fun stir() {
        if (playing || full || Presence.calm(this) || Presence.away(this)) return
        val v = handle ?: return; val hour = java.time.LocalTime.now().hour
        val power = getSystemService(android.os.PowerManager::class.java)
        val level = getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (panel != null || alert != null || !power.isInteractive) return
        // In un video, al telefono o mentre si scrive, meglio non distrarre.
        if (v.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true || sound.mode != android.media.AudioManager.MODE_NORMAL) return
        if (getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        val quiet = getSystemService(NotificationManager::class.java).currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
        // Un suggerimento può servire proprio con poca batteria; il resto no.
        if (!quiet) Hints.outside(this)?.let { say(it.text, true); return }
        if (power.isPowerSaveMode || level in 0..20 || Vibe.asleep(hour)) return
        if (!quiet && Life.due(this, System.currentTimeMillis(), hour)) say(Life.thought(this, System.currentTimeMillis())) else v.stir()
    }

    /** Fumetto accanto al mini Pip: sparisce da solo o con un tocco. */
    private fun say(s: String, tip: Boolean = false) {
        val v = handle ?: return; val since = android.os.SystemClock.elapsedRealtime()
        dropBubble(); v.stir()
        val p = Palette(this); val r = room()
        val t = label(s, 15f, p.text, true).apply {
            pad(16, 12); maxWidth = minOf(dp(240), r.width() - dp(90)); setLineSpacing(dp(2f), 1f)
            background = round(p.card, dp(20f)).apply { setStroke(dp(1), if (p.dark) 0x33FFFFFF else 0x1A000000) }
            // Toccando un suggerimento si apre il pannello, dove lo si può accettare.
            setOnClickListener { dropBubble(); if (tip) open() else if (android.os.SystemClock.elapsedRealtime() - since < 3_000) Life.received(this@PipService, true) }
        }
        val any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED); t.measure(any, any)
        val lp = LP(LP.WRAP_CONTENT, LP.WRAP_CONTENT, LP.TYPE_APPLICATION_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.LEFT or Gravity.TOP; lp.setFitInsetsTypes(0); lp.title = "Pip"
        val left = side > 0 || side == 0 && spot.x + spot.width / 2 > r.centerX()
        lp.x = if (left) spot.x - t.measuredWidth - dp(6) else spot.x + spot.width + dp(6)
        lp.y = (spot.y + spot.height / 2 - t.measuredHeight / 2).coerceIn(r.top, maxOf(r.top, r.bottom - t.measuredHeight))
        if (!show(t, lp)) return; bubble = t; hinting = tip
        t.alpha = 0f; t.translationX = dp(if (left) 12 else -12).toFloat(); t.animate().alpha(1f).translationX(0f).setDuration(260).start()
        main.postDelayed(hush, if (tip) 10_000 else 7_000)
    }
    private fun dropBubble() { main.removeCallbacks(hush); bubble?.let { hide(it) }; bubble = null }

    private fun alert(id: Int) {
        val r = Reminders.find(this, id) ?: return
        dropAlert()
        val v = AlertView(this, r) { a ->
            when (a) { Reminders.DONE -> { Bond.gain(this, Bond.Gain.DONE); Reminders.remove(this, id) }; Reminders.NEXT -> Reminders.after(this, id); Reminders.LATER -> Reminders.snooze(this, id, 60); Reminders.TOMORROW -> Reminders.snooze(this, id, 0); Reminders.EDIT -> startActivity(RemindActivity.edit(this, id)); else -> Reminders.snooze(this, id) }
            dropAlert(); if (a == Reminders.DONE && r.late >= 2) say(Wit.pick(this, R.array.wit_finally))
        }
        val lp = LP(minOf(wm.currentWindowMetrics.bounds.width() - dp(20), dp(480)), LP.WRAP_CONTENT, LP.TYPE_APPLICATION_OVERLAY,
            LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; lp.y = dp(10); lp.title = "Pip"
        if (!show(v, lp)) return; alert = v
        v.alpha = 0f; v.translationY = dp(60).toFloat(); v.animate().alpha(1f).translationY(0f).setDuration(300).start()
    }
    private fun dropAlert() { alert?.let { hide(it) }; alert = null }

    /** Il pannello costruito mentre il dito è ancora giù: all'apertura è già pronto. Se il tocco non arriva, si butta. */
    private var warm: PanelView? = null
    private val cool = Runnable { shelve() }
    private fun prepare() { if (panel == null && warm == null) handle?.postOnAnimation { main.post { if (panel == null && warm == null && handle != null) { warm = build(); main.postDelayed(cool, 1_200) } } } }
    private fun shelve() { main.removeCallbacks(cool); warm?.shelve(); warm = null }
    private fun build() = PanelView(this, this).also { if (apps.isNotEmpty()) it.setData(apps, usage, Apps.hasUsageAccess(this), people) }

    private fun open(typing: Boolean = false) {
        if (!Settings.canDrawOverlays(this)) return
        panel?.let { if (!it.closing) return; closed() }
        dropBubble()
        main.removeCallbacks(cool); val v = warm ?: build(); warm = null
        val lp = LP(LP.MATCH_PARENT, LP.MATCH_PARENT, LP.TYPE_APPLICATION_OVERLAY,
            LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        lp.setFitInsetsTypes(0)
        lp.layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        lp.softInputMode = LP.SOFT_INPUT_ADJUST_RESIZE or LP.SOFT_INPUT_STATE_HIDDEN
        lp.windowAnimations = 0
        lp.title = "Pip"
        smooth(lp)
        if (!show(v, lp)) return
        panel = v
        v.enter(); if (typing) v.type()
        refresh()
    }

    private fun refresh() = hub.load { a, u, granted, c -> apps = a; usage = u; people = c; panel?.setData(a, u, granted, c) }

    override fun start(i: Intent) = hub.start(this, i)

    // Da una finestra sovrapposta il microfono può essere negato: si ascolta dalla schermata normale.
    override val canListen by lazy { Voice.possible(this) }
    override fun listen(on: Boolean) { if (on) { hub.start(this, Intent(this, PanelActivity::class.java).putExtra(PanelActivity.LISTEN, true)); panel?.close() } }
    override fun voiceChoice(download: Boolean) {}

    override fun launch(app: AppEntry) = hub.launch(this, app)
    override fun icon(app: AppEntry, done: (Bitmap) -> Unit) = hub.icon(app, done)

    override fun grantUsage() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        panel?.close()
    }

    override fun closing() { panel?.let { v -> (v.layoutParams as? LP)?.let { it.flags = it.flags or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_NOT_FOCUSABLE; move(v, it) } } }

    override fun closed() {
        val v = panel ?: return
        v.drop(); panel = null; hub.relax(); v.visibility = View.INVISIBLE
        // Si toglie la finestra dopo che l'ultimo fotogramma trasparente è arrivato a schermo.
        v.postOnAnimation { v.post { if (v.isAttachedToWindow) hide(v) } }
        handle?.dress()
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        val changed = shape.diff(c); shape = Configuration(c)
        // Solo ciò che cambia misure, colori o testi: il resto non deve chiudere il pannello.
        if (changed and SHAPE == 0) return
        closed(); dropBubble(); shelve(); nest?.let { hide(it) }; nest = null; sticky?.let { hide(it) }; sticky = null
        handle?.let { hide(it) }; handle = null; showTimer()
        if (Settings.canDrawOverlays(this)) addHandle()
    }

    override fun onDestroy() {
        running = false; current = null
        dropAlert(); dropBubble(); deaf(); shelve(); nest?.let { hide(it) }; nest = null; sticky?.let { hide(it) }; sticky = null; main.removeCallbacksAndMessages(null)
        unregisterReceiver(homePressed)
        closed()
        handle?.let { hide(it) }; handle = null; showTimer()
        if (Guard.wanted(this)) Guard.watch(this, 3_000)
        super.onDestroy()
    }

    companion object {
        const val CHANNEL = "pip"
        const val OPEN = "app.pip.OPEN"
        const val ALERT = "app.pip.ALERT"; const val LOVE = "app.pip.LOVE"
        var running = false; private set
        @android.annotation.SuppressLint("StaticFieldLeak") private var current: PipService? = null
        private const val SHAPE = ActivityInfo.CONFIG_ORIENTATION or ActivityInfo.CONFIG_SCREEN_SIZE or ActivityInfo.CONFIG_DENSITY or ActivityInfo.CONFIG_UI_MODE or
            ActivityInfo.CONFIG_LOCALE or ActivityInfo.CONFIG_FONT_SCALE or ActivityInfo.CONFIG_LAYOUT_DIRECTION
        /** Durante una partita il mini Pip si fa da parte: coprirebbe il gioco e prenderebbe i tocchi sul bordo. */
        var playing = false; set(on) { field = on; current?.shade() }
        fun presenceChanged() { current?.run { shade(); stick() } }
        fun cuesChanged() { current?.listenForCues() }
        private val HEADSETS = setOf(android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLE_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_USB_HEADSET)
        fun heal() { current?.heal() }
        fun timersChanged() { current?.showTimer() }
        fun dismissAlert(id: Int) { current?.run { if (alert?.reminder?.id == id) dropAlert() } }
    }
}

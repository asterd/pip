package app.pip

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView

/** Configurazione: i permessi, uno alla volta, e l'interruttore. */
class SettingsActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var column: LinearLayout
    private var shift = 0
    private var worn: Scene? = null
    private val prefs by lazy { getSharedPreferences("pip", MODE_PRIVATE) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Palette.app(this); worn = Scene.of(this, Scene.APP)
        Reminders.rescheduleAll(this)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; pad(20, 16) }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(p.card); isFillViewport = true; clipToPadding = false; addView(column)
            setOnApplyWindowInsetsListener { v, i ->
                val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED
            }
        }
        setContentView(backed(scroll))
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (p.dark) 0 else light, light)
    }

    override fun onResume() { super.onResume(); if (Scene.of(this, Scene.APP) != worn) recreate() else render() }

    override fun onRequestPermissionsResult(c: Int, ps: Array<String>, r: IntArray) = render()

    private fun render() {
        val overlay = Settings.canDrawOverlays(this)
        val usage = Apps.hasUsageAccess(this)
        val notif = Reminders.canNotify(this)
        val on = overlay && prefs.getBoolean("on", false)
        Guard.ensure(this)
        val pkg = Uri.parse("package:$packageName")

        column.removeAllViews()
        column.addView(PipView(this, false).apply { if (on) react(PipView.Mood.HAPPY, 2f); setOnClickListener { cuddle() } }, LinearLayout.LayoutParams(dp(168), dp(168)).apply { marginStart = -dp(14) })
        column.addView(label(if (on) tr(R.string.on_title) else tr(R.string.off_title), 30f, p.text, true), space(4))
        column.addView(label(
            if (on) tr(R.string.on_text)
            else tr(R.string.off_text),
            16f, p.muted).apply { setLineSpacing(dp(4f), 1f) }, space(10))
        // Senza il permesso Pip si apre comunque, come schermata normale.
        button(if (on) tr(R.string.turn_off_pip) else if (overlay) tr(R.string.turn_on_pip) else tr(R.string.try_pip), !on, 20) {
            if (!overlay) startActivity(Intent(this, PanelActivity::class.java))
            else {
                prefs.edit().putBoolean("on", !on).apply()
                if (on) { stopService(Intent(this, PipService::class.java)); Guard.rest(this) } else Guard.ensure(this)
                render()
            }
        }
        val free = Guard.unrestricted(this)
        if (on && Guard.restricted(this)) step(tr(R.string.limited), tr(R.string.limited_why), false, tr(R.string.open)) { go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }
        val maker = Guard.maker(); val hit = if (on && maker != null) Guard.saved(this) else 0
        if (hit > 0) step(tr(R.string.maker_hit), tr(maker!!.how), false, tr(R.string.open)) { maker(maker, pkg) }
        if (on && !free) step(tr(R.string.perm_battery), tr(R.string.perm_battery_why), false) { battery(pkg) }
        button(tr(R.string.games), false, 8) { startActivity(Intent(this, GameActivity::class.java)) }
        step(tr(R.string.bond), tr(R.string.bond_line, Bond.level(this), Bond.hearts(this)), false, tr(R.string.open)) { startActivity(Intent(this, BondActivity::class.java)) }
        if (on) {
            column.addView(label(tr(R.string.presence), 16f, p.text, true), space(26))
            if (Presence.away(this)) step(tr(R.string.hide_now, Presence.clock(this)), tr(R.string.hide_why), false, tr(R.string.show)) { Presence.back(this); render() }
            else step(tr(R.string.hide_title), tr(R.string.hide_why), false, tr(R.string.hide_1h)) { Presence.leave(this, Presence.until(60)); render() }
            Presence.calm(this).let { c -> step(tr(R.string.calm_mode), tr(if (c) R.string.calm_mode_on else R.string.calm_mode_off), false, tr(if (c) R.string.turn_off else R.string.turn_on)) { Presence.setCalm(this, !c); render() } }
            Presence.ducks(this).let { d -> step(tr(R.string.duck), tr(if (d) R.string.duck_on else R.string.duck_off), false, tr(if (d) R.string.turn_off else R.string.turn_on)) { Presence.setDucks(this, !d); render() } }
        }
        column.addView(label(tr(R.string.look), 16f, p.text, true), space(26))
        column.addView(LinearLayout(this).apply {
            Skin.entries.forEach { sk ->
                val chosen = sk == Skin.current(context)
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(6), 0, dp(12))
                    background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)).apply { if (chosen) setStroke(dp(2), ACCENT) })
                    addView(PipView(context, false, sk, null, true), LinearLayout.LayoutParams(dp(74), dp(74)))
                    addView(label(tr(sk.title), 13f, if (chosen) p.text else p.muted, chosen).apply { maxLines = 1; gravity = Gravity.CENTER })
                    isSelected = chosen; contentDescription = tr(R.string.look_x, tr(sk.title))
                    setOnClickListener {
                        Skin.choose(context, sk)
                        if (PipService.running) startService(Intent(context, PipService::class.java))
                        render()
                    }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (sk.ordinal > 0) marginStart = dp(8) })
            }
        }, space(10))
        column.addView(label(tr(R.string.scenes), 16f, p.text, true), space(26))
        for ((n, place) in listOf(Scene.APP, Scene.PANEL).withIndex()) column.addView(placeRow(p, place, tr(if (Scene.of(this, place) == null) R.string.bg_choose else R.string.bg_change), true, {
            Scene.choose(this, place, null); if (place == Scene.APP) recreate() else render()
        }, false) { startActivity(Intent(this, SceneActivity::class.java).putExtra("place", place)) }, space(if (n == 0) 10 else 8))
        if (Scene.of(this, Scene.PANEL) != null) column.addView(behindRow(p, ::render), space(8))
        column.addView(label(tr(R.string.app_icon), 16f, p.text, true), space(26))
        column.addView(LinearLayout(this).apply {
            val worn = icons.firstOrNull { packageManager.getComponentEnabledSetting(part(it.first)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED } ?: icons[0]
            icons.forEachIndexed { n, icon ->
                val (part, title, res) = icon; val name = tr(title); val chosen = icon == worn
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(12))
                    background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)).apply { if (chosen) setStroke(dp(2), ACCENT) })
                    addView(android.widget.ImageView(context).apply { setImageResource(res) }, LinearLayout.LayoutParams(dp(52), dp(52)))
                    addView(label(name, 13f, if (chosen) p.text else p.muted, chosen).apply { maxLines = 1; gravity = Gravity.CENTER }, space(8))
                    isSelected = chosen; contentDescription = tr(R.string.icon_x, name)
                    setOnClickListener { if (!chosen) { wear(part); render() } }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (n > 0) marginStart = dp(8) })
            }
        }, space(10))
        column.addView(label(tr(R.string.outfits), 16f, p.text, true), space(26))
        column.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(context).apply {
                val now = Outfit.choice(context)
                val all = listOf(Triple(Outfit.AUTO, tr(R.string.automatic), Outfit.of(java.time.LocalDate.now())), Triple(Outfit.NONE, tr(R.string.none), null)) + Outfit.entries.map { Triple(it.name, if (Bond.open(context, it)) tr(it.title) else tr(R.string.bond_level, it.level), it) }
                all.forEachIndexed { n, (key, name, o) ->
                    val chosen = key == now
                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(8), dp(6), dp(8), dp(12)); minimumWidth = dp(92)
                        background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)).apply { if (chosen) setStroke(dp(2), ACCENT) })
                        addView(PipView(context, false, outfit = o, still = true), LinearLayout.LayoutParams(dp(74), dp(74)))
                        addView(label(name, 13f, if (chosen) p.text else p.muted, chosen).apply { maxLines = 1; gravity = Gravity.CENTER })
                        isSelected = chosen; contentDescription = tr(R.string.outfit_x, name)
                        // Quelli ancora da guadagnare si vedono, ma in trasparenza.
                        val locked = o != null && key == o.name && !Bond.open(context, o); if (locked) getChildAt(0).alpha = .4f
                        setOnClickListener {
                            if (locked) { startActivity(Intent(context, BondActivity::class.java)); return@setOnClickListener }
                            Outfit.choose(context, key)
                            if (PipService.running) startService(Intent(context, PipService::class.java))
                            shift = this@apply.let { (it.parent.parent as View).scrollX }; render()
                        }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (n > 0) marginStart = dp(8) })
                }
            })
            post { scrollTo(shift, 0) }
        }, space(10))
        column.addView(View(this), space(12).apply { height = 1 })
        step(tr(R.string.habits), if (Habits.on(this)) tr(R.string.habits_why) else tr(R.string.off), false, tr(R.string.open)) { startActivity(Intent(this, HabitsActivity::class.java)) }
        step(tr(R.string.quick), Quick.all(this).let { q -> if (q.isEmpty()) tr(R.string.quick_why) else q.joinToString { it.name } }, false, tr(R.string.edit)) { startActivity(Intent(this, QuickActivity::class.java)) }
        step(tr(R.string.rem_usual), Ring.usual(this).let { r -> tr(r.title) + if (r.heard && Ring.usualTone(this).isNotEmpty()) " · " + Ring.name(this, Ring.usualTone(this)) else "" }, false, tr(R.string.bg_change)) { startActivity(Intent(this, RemindActivity::class.java).putExtra(RemindActivity.USUAL, true)) }
        if (prefs.getBoolean("voiceService", false)) step(tr(R.string.dictation), tr(R.string.dictation_why), false, tr(R.string.revoke)) {
            prefs.edit().remove("voiceService").apply(); render()
        }
        if (overlay && !Presence.calm(this)) step(tr(R.string.thoughts_title), if (Life.loves(this)) tr(R.string.thoughts_why) else tr(R.string.off_m), false, if (Life.loves(this)) tr(R.string.turn_off) else tr(R.string.turn_on)) {
            val now = !Life.loves(this); Life.setLoves(this, now)
            // Quando si attivano, uno subito: così si vede com'è.
            if (now && PipService.running) startService(Intent(this, PipService::class.java).setAction(PipService.LOVE))
            render()
        }

        Hints.on(this).let { h -> step(tr(R.string.tips), tr(if (h) R.string.tips_on else R.string.tips_off), false, tr(if (h) R.string.turn_off else R.string.turn_on)) { Hints.setOn(this, !h); render() } }

        step(tr(R.string.perm_overlay), tr(R.string.perm_overlay_why), overlay) { go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)) }
        step(tr(R.string.perm_usage), tr(R.string.perm_usage_why), usage) { go(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        if (!on || free) step(tr(R.string.perm_battery), tr(R.string.perm_battery_why), free) { battery(pkg) }
        if (maker != null && hit == 0) step(tr(R.string.maker), tr(maker.how), false, tr(R.string.open)) { maker(maker, pkg) }
        step(tr(R.string.perm_notif), tr(R.string.perm_notif_why), notif) {
            allow(Manifest.permission.POST_NOTIFICATIONS, 1)
        }
        if (on && notif) {
            val hidden = Guard.hidden(this)
            step(tr(R.string.fixed_notif), tr(if (hidden) R.string.fixed_notif_off else R.string.fixed_notif_why), false, tr(if (hidden) R.string.show else R.string.hide)) {
                go(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName).putExtra(Settings.EXTRA_CHANNEL_ID, PipService.CHANNEL))
            }
            val warns = Guard.warns(this)
            step(tr(R.string.warn_notif), tr(if (warns) R.string.warn_notif_why else R.string.off_m), false, tr(if (warns) R.string.turn_off else R.string.turn_on)) { Guard.setWarns(this, !warns); render() }
        }
        step(tr(R.string.perm_contacts), tr(R.string.perm_contacts_why), checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            allow(Manifest.permission.READ_CONTACTS, 2)
        }
        val chief = getSystemService(android.app.role.RoleManager::class.java).isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT)
        step(tr(R.string.assistant), tr(if (chief) R.string.assistant_on else R.string.assistant_why), false, tr(if (chief) R.string.bg_change else R.string.assistant_set)) { assistant() }
        if (chief && Voice.possible(this)) prefs.getBoolean("assistListens", false).let { now -> step(tr(R.string.assist_listens), tr(if (now) R.string.assist_listens_on else R.string.assist_listens_off), false, tr(if (now) R.string.turn_off else R.string.turn_on)) { prefs.edit().putBoolean("assistListens", !now).apply(); render() } }
        if (on) OpenActivity.wanted(this).let { now -> step(tr(R.string.icon_opens), tr(if (now) R.string.icon_panel else R.string.icon_settings), false, tr(R.string.bg_change)) { OpenActivity.want(this, !now); render() } }
        val widgets = getSystemService(android.appwidget.AppWidgetManager::class.java)
        if (widgets?.isRequestPinAppWidgetSupported == true) step(tr(R.string.widget), tr(R.string.widget_why), Widget.any(this), tr(R.string.add)) { widgets.requestPinAppWidget(ComponentName(this, Widget::class.java), null, null) }
        if (Build.VERSION.SDK_INT >= 33) step(tr(R.string.tile), tr(R.string.tile_why), prefs.getBoolean("tile", false), tr(R.string.add)) {
            getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(this, PipTile::class.java), "Pip",
                Icon.createWithResource(this, R.drawable.ic_stat), mainExecutor) { r ->
                if (r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED || r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED)
                    prefs.edit().putBoolean("tile", true).apply()
                render()
            }
        }
        if (!overlay || !usage) column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; pad(16, 4)
            addView(label(tr(R.string.blocked), 16f, p.text, true))
            listOf(tr(R.string.blocked_1),
                tr(R.string.blocked_2),
                tr(R.string.blocked_3),
                tr(R.string.blocked_4)).forEach {
                addView(label(it, 15f, p.muted).apply { setLineSpacing(dp(3f), 1f) }, space(8))
            }
            addView(label(tr(R.string.app_info), 15f, p.accentText, true).apply {
                gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(48); background = tappable(p.ripple, dp(14f))
                setOnClickListener { go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }
            }, space(2))
        }, space(16))

        step(tr(R.string.backup), tr(R.string.backup_why), false, tr(R.string.save)) { pick(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE, "Pip-${java.time.LocalDate.now()}.json"), SAVE) }
        step(tr(R.string.restore), tr(R.string.restore_why), false, tr(R.string.bg_choose)) { pick(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), LOAD) }
        Guard.last(this)?.let { step(tr(R.string.last_stop), it, false, tr(R.string.send)) {
            go(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Guard.report(this)), null))
        } }
        step(tr(R.string.about), tr(R.string.about_why), false, tr(R.string.open)) { startActivity(Intent(this, AboutActivity::class.java)) }

        column.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        column.addView(label(if (prefs.getBoolean("voiceService", false)) tr(R.string.foot_voice) else tr(R.string.foot), 13f, p.muted).apply { gravity = Gravity.CENTER }, space(14))
    }

    private fun button(text: String, primary: Boolean, top: Int, act: () -> Unit) =
        column.addView(label(text, 17f, if (primary) 0xFF1B1310.toInt() else p.text, true).apply {
            gravity = Gravity.CENTER; minimumHeight = dp(56)
            background = tappable(0x33000000, dp(20f), round(if (primary) ACCENT else p.field, dp(20f)))
            setOnClickListener { act() }
        }, space(top))

    private val icons = listOf(Triple("MainActivity", R.string.icon_smile, R.mipmap.ic_launcher), Triple("IconClay", R.string.icon_cub, R.mipmap.ic_launcher_clay),
        Triple("IconNight", R.string.icon_night, R.mipmap.ic_launcher_night), Triple("IconFluff", R.string.icon_plush, R.mipmap.ic_launcher_fluff))
    private fun part(n: String) = ComponentName(packageName, "app.pip.$n")
    /** Prima si accende la nuova, poi si spengono le altre: l'app non resta mai senza icona. */
    private fun wear(n: String) = (listOf(n) + icons.map { it.first }.filter { it != n }).forEach {
        packageManager.setComponentEnabledSetting(part(it), if (it == n) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }

    private fun space(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun step(name: String, why: String, done: Boolean, verb: String = tr(R.string.allow), act: () -> Unit) {
        column.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; pad(16, 14)
            background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(name, 16f, p.text, true)); addView(label(why, 14f, p.muted), space(5))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(label(if (done) tr(R.string.done) else verb, 15f, if (done) p.muted else p.accentText, true))
            if (!done) setOnClickListener { act() }
        }, space(8))
    }

    @android.annotation.SuppressLint("BatteryLife") // Pip deve restare acceso: è lo scopo dell'app, e non passa dal Play Store.
    private fun battery(pkg: Uri) = go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))

    /** Le schermate dei produttori cambiano da un modello all'altro: se non c'è, si apre la pagina Batteria. */
    private fun maker(m: Guard.Maker, pkg: Uri) {
        for (s in m.screens) try { startActivity(Intent().setComponent(ComponentName.unflattenFromString(s))); return } catch (e: RuntimeException) { android.util.Log.i("Pip", "Schermata assente: $s") }
        try { startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)); return } catch (e: RuntimeException) { android.util.Log.i("Pip", "Pagina Batteria assente") }
        go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
    }

    // ---- Copia dei dati ----

    @Suppress("DEPRECATION")
    private fun pick(i: Intent, code: Int) = try { startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code) } catch (e: RuntimeException) { android.util.Log.w("Pip", "Gestore file assente", e); say(tr(R.string.cant_open_it)) }
    private fun say(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return; if (result != RESULT_OK) return
        try {
            if (code == SAVE) { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.make(this).toByteArray()) }; say(tr(R.string.backup_done)) }
            if (code == LOAD) {
                val b = contentResolver.openInputStream(uri)!!.use { s -> val o = java.io.ByteArrayOutputStream(); val part = ByteArray(1 shl 16); while (o.size() <= Backup.LIMIT) { val n = s.read(part); if (n < 0) break; o.write(part, 0, n) }; o.toByteArray() }
                val o = if (b.size > Backup.LIMIT) null else Backup.read(String(b)); if (o == null) { say(tr(R.string.restore_bad)); return }
                val n = Backup.counts(o)
                android.app.AlertDialog.Builder(this).setTitle(tr(R.string.restore_ask)).setMessage(tr(R.string.restore_what, n.notes, n.reminders, n.quick))
                    .setPositiveButton(tr(R.string.restore_go)) { _, _ -> val left = Backup.restore(this, o); if (PipService.running) startService(Intent(this, PipService::class.java)); say(tr(R.string.restore_done) + if (left > 0) "\n" + tr(R.string.restore_quick, left, Quick.MAX) else ""); recreate() }.setNegativeButton(tr(R.string.cancel), null).show()
            }
        } catch (e: Exception) { android.util.Log.w("Pip", "Copia non riuscita", e); say(tr(if (code == SAVE) R.string.backup_failed else R.string.restore_bad)) }
    }
    private companion object { const val SAVE = 11; const val LOAD = 12 }

    /** Android non lascia chiedere questo ruolo con una finestra: si apre la schermata dove sceglierlo. */
    private fun assistant() {
        for (a in listOf(Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) try { startActivity(Intent(a)); return } catch (e: RuntimeException) { android.util.Log.i("Pip", "Schermata assente: $a") }
        go(Intent(Settings.ACTION_SETTINGS))
    }

    /** Alcuni produttori tolgono o bloccano certe schermate: si prova quella generale, e se manca si resta qui. */
    private fun go(i: Intent) {
        for (x in listOf(i, Intent(Settings.ACTION_SETTINGS))) try { startActivity(x); return } catch (e: RuntimeException) { android.util.Log.w("Pip", "Schermata non disponibile", e) }
    }
}

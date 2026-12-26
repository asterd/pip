package app.pip

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import android.util.LruCache
import android.widget.Toast
import java.util.concurrent.Executors

/** Elenco app, icone e avvio: condivisi tra la linguetta e il pannello aperto dal riquadro rapido. */
class Hub private constructor(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val icons = LruCache<String, Bitmap>(200)

    fun load(done: (List<AppEntry>, Usage, Boolean, List<Contact>) -> Unit) = io.execute {
        val a = try { Apps.load(ctx) } catch (e: Exception) { Log.w("Pip", "Elenco app non disponibile", e); return@execute }
        val u = try { Apps.usage(ctx) } catch (e: Exception) { Log.w("Pip", "Uso app non disponibile", e); Usage(emptyList(), emptyMap()) }
        val granted = Apps.hasUsageAccess(ctx)
        val people = try { Contacts.load(ctx) } catch (e: Exception) { Log.w("Pip", "Contatti non disponibili", e); emptyList() }
        main.post { done(a, u, granted, people) }
    }

    /** Le icone si ricreano in un attimo: meno memoria occupata, meno motivi per essere chiusi. */
    fun trim() = icons.evictAll()
    /** A pannello chiuso bastano le icone delle app più usate. */
    fun relax() = icons.trimToSize(40)

    fun icon(app: AppEntry, done: (Bitmap) -> Unit) {
        icons[app.key]?.let { done(it); return }
        io.execute {
            val size = ctx.dp(48)
            val b = try {
                val d = ctx.packageManager.getActivityIcon(ComponentName(app.pkg, app.activity))
                Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, size, size); d.draw(Canvas(it)) }
            } catch (e: Exception) { return@execute }
            main.post { icons.put(app.key, b); done(b) }
        }
    }

    fun launch(from: Context, app: AppEntry) {
        try {
            from.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(app.pkg, app.activity))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
            Apps.remember(ctx, app.pkg)
        } catch (e: RuntimeException) {
            Log.w("Pip", "Avvio non riuscito", e)
            Toast.makeText(ctx, ctx.tr(R.string.cant_open, app.label), Toast.LENGTH_SHORT).show()
        }
    }

    fun start(from: Context, i: Intent) = try { from.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: RuntimeException) {
        Log.w("Pip", "Apertura non riuscita", e); Toast.makeText(ctx, ctx.tr(R.string.cant_open_it), Toast.LENGTH_SHORT).show()
    }

    companion object {
        @SuppressLint("StaticFieldLeak") private var hub: Hub? = null
        fun get(c: Context) = hub ?: Hub(c.applicationContext).also { hub = it }
    }
}

/** Lo stesso pannello come schermata trasparente: funziona senza permessi speciali. */
class PanelActivity : Activity(), PanelHost {
    private lateinit var panel: PanelView
    private val hub by lazy { Hub.get(this) }
    override val notes by lazy { NoteStore.shared(this) }
    private lateinit var voice: Voice
    override val canListen by lazy { Voice.possible(this) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        window.setDecorFitsSystemWindows(false)
        still(true)
        panel = PanelView(this, this)
        setContentView(panel)
        voice = Voice(this, panel)
        panel.enter()
        if (b == null) hearIfAsked(intent)
        Guard.ensure(this)
        hub.load { a, u, granted, people -> if (!isDestroyed) panel.setData(a, u, granted, people) }
    }

    private fun hearIfAsked(i: Intent?) { if (i?.getBooleanExtra(LISTEN, false) == true) panel.post { voice.start() }
        // "Condividi" da un'altra app: Pip chiede cosa farne.
        if (i?.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { panel.offer(it) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); hearIfAsked(i) }
    override fun onRequestPermissionsResult(c: Int, ps: Array<String>, r: IntArray) {
        if (c == Voice.REQUEST && r.isNotEmpty()) voice.permission(r[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    override fun listen(on: Boolean) = if (on) voice.start() else voice.stop()
    override fun voiceChoice(download: Boolean) = if (download) voice.download() else voice.useService()
    companion object { const val LISTEN = "listen" }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = panel.back()
    override fun onStop() { super.onStop(); voice.stop(); if (!isChangingConfigurations) finish() }

    override fun launch(app: AppEntry) = hub.launch(this, app)
    override fun icon(app: AppEntry, done: (Bitmap) -> Unit) = hub.icon(app, done)
    override fun grantUsage() { startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); panel.close() }
    override fun start(i: Intent) = hub.start(this, i)
    override fun closed() { hub.relax(); finish(); still(false) }

    @Suppress("DEPRECATION")
    private fun still(opening: Boolean) {
        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(if (opening) OVERRIDE_TRANSITION_OPEN else OVERRIDE_TRANSITION_CLOSE, 0, 0) else overridePendingTransition(0, 0)
    }
}

/** Riquadro nelle impostazioni rapide. */
class PipTile : TileService() {
    private fun added(v: Boolean) = getSharedPreferences("pip", MODE_PRIVATE).edit().putBoolean("tile", v).apply()
    override fun onTileAdded() = added(true)
    override fun onTileRemoved() = added(false)
    override fun onStartListening() { qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() } }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val i = Intent(this, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE))
            else @Suppress("DEPRECATION") startActivityAndCollapse(i)
        } catch (e: ActivityNotFoundException) { Log.w("Pip", "Pannello non disponibile", e) }
    }
}

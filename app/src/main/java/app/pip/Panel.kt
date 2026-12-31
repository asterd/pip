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

/** Icone già disegnate, salvate nella cache dell'app: Android può svuotarla quando serve spazio, e si ricreano da sole. */
class IconStore(private val dir: java.io.File) {
    private fun name(key: String) = java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).take(10).joinToString("") { "%02x".format(it) }
    fun get(key: String, version: String, make: () -> Bitmap): Bitmap {
        val n = name(key); val f = java.io.File(dir, "$n-${name(version)}.webp")
        if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.path)?.let { return it }
        val b = make()
        try {
            dir.mkdirs(); dir.listFiles { x -> x.name.startsWith("$n-") }?.forEach { it.delete() }
            // Prima un file provvisorio: un'interruzione non lascia icone a metà.
            val t = java.io.File(dir, "$n.${Thread.currentThread().id}.tmp"); t.outputStream().use { b.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 60, it) }; t.renameTo(f)
        } catch (e: java.io.IOException) { Log.i("Pip", "Icona non salvata") }
        return b
    }
    /** Elimina le icone delle app disinstallate. */
    fun keep(keys: Set<String>) { val n = keys.map(::name).toSet(); dir.listFiles()?.filter { it.name.substringBefore('-').substringBefore('.') !in n }?.forEach { it.delete() } }
}

/** Elenco app, icone e avvio: condivisi tra la linguetta e il pannello aperto dal riquadro rapido. */
class Hub private constructor(private val ctx: Context) {
    /** L'ultimo elenco letto: il pannello si apre già pieno e si aggiorna solo se qualcosa è cambiato. */
    class Known(val apps: List<AppEntry>, val usage: Usage, val granted: Boolean, val people: List<Contact>)
    var known: Known? = null; private set
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    /** Icone in memoria, contate in byte, e una copia su disco: aprirle da lì costa molto meno che chiederle al sistema. */
    private val icons = object : LruCache<String, Bitmap>(12 shl 20) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount }
    private val store = IconStore(java.io.File(ctx.cacheDir, "icone"))
    private val painters = Executors.newFixedThreadPool(2) { r -> Thread(r, "icone").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val waiting = HashMap<String, ArrayList<(Bitmap) -> Unit>>(); private var warmed = emptySet<String>()

    fun load(done: (List<AppEntry>, Usage, Boolean, List<Contact>) -> Unit) = io.execute {
        val a = try { Apps.load(ctx) } catch (e: Exception) { Log.w("Pip", "Elenco app non disponibile", e); return@execute }
        val u = try { Apps.usage(ctx) } catch (e: Exception) { Log.w("Pip", "Uso app non disponibile", e); Usage(emptyList(), emptyMap()) }
        val granted = Apps.hasUsageAccess(ctx)
        val people = try { Contacts.load(ctx) } catch (e: Exception) { Log.w("Pip", "Contatti non disponibili", e); emptyList() }
        main.post { known = Known(a, u, granted, people); done(a, u, granted, people); warm(a, u) }
    }

    /** Le icone si ricreano in un attimo: meno memoria occupata, meno motivi per essere chiusi. */
    fun trim() = icons.evictAll()
    /** A pannello chiuso bastano le icone delle app più usate. */
    fun relax() = icons.trimToSize(4 shl 20)

    /** Da chiamare sul thread principale. Chi chiede la stessa icona mentre arriva la riceve insieme agli altri. */
    fun icon(app: AppEntry, done: (Bitmap) -> Unit) {
        icons[app.key]?.let { done(it); return }
        waiting[app.key]?.let { it += done; return }; waiting[app.key] = arrayListOf(done)
        painters.execute { val b = paint(app); main.post { val l = waiting.remove(app.key); if (b != null) { icons.put(app.key, b); l?.forEach { it(b) } } } }
    }
    private fun paint(app: AppEntry): Bitmap? = try {
        val size = ctx.dp(48); val pm = ctx.packageManager
        // Se l'app o Android si aggiornano, l'icona salvata non vale più.
        store.get(app.key, "${pm.getPackageInfo(app.pkg, 0).lastUpdateTime}-${Build.TIME}-$size") {
            val d = pm.getActivityIcon(ComponentName(app.pkg, app.activity)); Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, size, size); d.draw(Canvas(it)) }
        }
    } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    /** Prepara le icone prima che servano: le più usate in memoria, le altre su disco. Solo quando l'elenco delle app cambia. */
    private fun warm(a: List<AppEntry>, u: Usage) {
        val keys = a.map { it.key }.toSet(); if (keys == warmed) return; warmed = keys
        val first = a.sortedByDescending { u.counts[it.pkg] ?: 0 }; first.take(40).forEach { icon(it) {} }; painters.execute { first.drop(40).forEach { paint(it) }; store.keep(keys) }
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

/** Finché il pannello è aperto lo schermo va alla sua frequenza più alta. */
fun Context.smooth(lp: android.view.WindowManager.LayoutParams) { getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)?.supportedModes?.maxOfOrNull { it.refreshRate }?.let { lp.preferredRefreshRate = it } }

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
        window.setDecorFitsSystemWindows(false); window.attributes = window.attributes.also { smooth(it) }
        still(true)
        panel = PanelView(this, this); hub.known?.let { panel.setData(it.apps, it.usage, it.granted, it.people) }
        setContentView(panel)
        voice = Voice(this, panel)
        panel.enter()
        if (b == null) hearIfAsked(intent)
        Guard.ensure(this)
        hub.load { a, u, granted, people -> if (!isDestroyed) panel.setData(a, u, granted, people) }
    }

    private fun hearIfAsked(i: Intent?) { if (i?.getBooleanExtra(LISTEN, false) == true || i?.action == Intent.ACTION_ASSIST && canListen && getSharedPreferences("pip", MODE_PRIVATE).getBoolean("assistListens", false)) panel.post { voice.start() }
        if (i?.getBooleanExtra(TYPE, false) == true) panel.type()
        i?.getStringExtra(ASK)?.let { panel.ask(if (it == "shop") getString(R.string.shop_ask) else it) }
        // "Pip" nel menu del testo selezionato.
        if (i?.action == Intent.ACTION_PROCESS_TEXT) i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { panel.offer(it) }
        // "Condividi" da un'altra app: Pip chiede cosa farne.
        if (i?.action == Intent.ACTION_SEND) i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let { panel.offer(it) } }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); hearIfAsked(i) }
    override fun onRequestPermissionsResult(c: Int, ps: Array<String>, r: IntArray) {
        if (c == Voice.REQUEST && r.isNotEmpty()) voice.permission(r[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    override fun listen(on: Boolean) = if (on) voice.start() else voice.stop()
    override fun voiceChoice(download: Boolean) = if (download) voice.download() else voice.useService()
    companion object { const val LISTEN = "listen"; const val TYPE = "type"; const val ASK = "ask" }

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

package app.pip

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.InputType
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray
import org.json.JSONObject

/** Numeri rapidi scelti a mano, nell'ordine voluto. */
object Quick {
    const val MAX = 10
    private fun prefs(c: Context) = c.getSharedPreferences("quick", Context.MODE_PRIVATE)
    fun key(number: String) = number.filter { it.isDigit() }.takeLast(9)
    fun valid(number: String) = number.count { it.isDigit() } >= 2

    fun all(c: Context): List<Contact> = prefs(c).items { Contact(it.getString("name"), it.getString("number")) }
    private fun save(c: Context, l: List<Contact>) = prefs(c).edit().putString("items", JSONArray().apply { l.forEach { put(JSONObject().put("name", it.name).put("number", it.number)) } }.toString()).apply()

    /** Aggiunge in fondo, oppure sostituisce la voce [at]. Lo stesso numero non compare due volte. */
    fun put(c: Context, name: String, number: String, at: Int = -1): Boolean {
        val l = all(c).toMutableList(); val new = Contact(name.trim().ifEmpty { number.trim() }, number.trim())
        if (!valid(number) || l.withIndex().any { (i, x) -> i != at && key(x.number) == key(number) } || at !in l.indices && l.size >= MAX) return false
        if (at in l.indices) l[at] = new else l += new
        save(c, l); return true
    }
    fun remove(c: Context, at: Int) = save(c, all(c).filterIndexed { i, _ -> i != at })
    fun up(c: Context, at: Int) { val l = all(c).toMutableList(); if (at in 1 until l.size) { l.add(at - 1, l.removeAt(at)); save(c, l) } }

    /** Chiamata al primo tocco: spenta finché non la si sceglie, per evitare chiamate per sbaglio. */
    fun canCall(c: Context) = c.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    fun direct(c: Context) = prefs(c).getBoolean("direct", false) && canCall(c)
    fun setDirect(c: Context, v: Boolean) = prefs(c).edit().putBoolean("direct", v).apply()
    fun intent(c: Context, to: Contact) = Intent(if (direct(c)) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", to.number, null))
}

/** Dove si scelgono, si ordinano e si tolgono i numeri rapidi. */
class QuickActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var column: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Palette.app(this)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; pad(20, 20) }
        setContentView(backed(ScrollView(this).apply {
            setBackgroundColor(p.card); clipToPadding = false; addView(column)
            setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        }))
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (p.dark) 0 else light, light)
        show()
    }

    private fun space(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    private fun button(s: String, main: Boolean, top: Int, act: () -> Unit) = column.addView(label(s, 16f, if (main) 0xFF1B1310.toInt() else p.text, true).apply {
        gravity = Gravity.CENTER; minimumHeight = dp(54); background = tappable(p.ripple, dp(18f), round(if (main) ACCENT else p.field, dp(18f))); setOnClickListener { act() }
    }, space(top))
    private fun tool(icon: Int, name: String, act: () -> Unit) = ImageView(this).apply {
        setImageResource(icon); imageTintList = ColorStateList.valueOf(p.muted); scaleType = ImageView.ScaleType.CENTER; contentDescription = name
        background = tappable(p.ripple, dp(24f)); layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)); setOnClickListener { act(); show() }
    }

    private fun show() {
        column.removeAllViews(); val all = Quick.all(this)
        column.addView(label(tr(R.string.quick), 30f, p.text, true).apply { isAccessibilityHeading = true })
        column.addView(label(if (all.isEmpty()) tr(R.string.quick_empty) else tr(R.string.quick_help), 15f, p.muted).apply { setLineSpacing(dp(4f), 1f) }, space(10))
        all.forEachIndexed { i, c ->
            column.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(10), dp(4), dp(10)); background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)))
                addView(initials(context, c.name, p, 44))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(label(c.name, 17f, p.text, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                    if (c.name != c.number) addView(label(c.number, 14f, p.muted).apply { maxLines = 1 }, space(4))
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(14) })
                if (i > 0) addView(tool(R.drawable.ic_up, tr(R.string.move_up, c.name)) { Quick.up(context, i) })
                addView(tool(R.drawable.ic_close, tr(R.string.remove_x, c.name)) { Quick.remove(context, i) })
                setOnClickListener { edit(i, c.name, c.number) }
            }, space(if (i == 0) 20 else 8))
        }
        if (all.size < Quick.MAX) {
            button(tr(R.string.from_contacts), true, 20) {
                // La rubrica di sistema consegna solo il numero scelto: non serve il permesso Contatti.
                try { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI), PICK) } catch (e: RuntimeException) { Log.w("Pip", "Rubrica non disponibile", e); edit(-1, "", "") }
            }
            button(tr(R.string.type_number), false, 8) { edit(-1, "", "") }
        } else column.addView(label(tr(R.string.quick_max, Quick.MAX), 15f, p.muted), space(20))

        val direct = Quick.direct(this)
        column.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; pad(16, 14); background = tappable(p.ripple, dp(20f), round(p.field, dp(20f)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(tr(R.string.direct), 16f, p.text, true)); addView(label(if (direct) tr(R.string.direct_on) else tr(R.string.direct_off), 14f, p.muted), space(5))
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(label(if (direct) tr(R.string.turn_off) else tr(R.string.turn_on), 15f, p.accentText, true))
            setOnClickListener {
                Quick.setDirect(context, !direct)
                if (!direct && !Quick.canCall(context)) requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 1) else show()
            }
        }, space(28))
    }

    override fun onRequestPermissionsResult(c: Int, ps: Array<String>, r: IntArray) { if (!Quick.canCall(this)) Quick.setDirect(this, false); show() }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (code != PICK || result != RESULT_OK) return
        try {
            contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { if (it.moveToFirst()) add(it.getString(0).orEmpty(), it.getString(1).orEmpty(), -1) }
        } catch (e: RuntimeException) { Log.w("Pip", "Contatto non leggibile", e); say(tr(R.string.contact_unreadable)) }
    }

    private fun say(s: String) = android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show()
    private fun add(name: String, number: String, at: Int) {
        if (!Quick.put(this, name, number, at)) say(if (Quick.valid(number)) tr(R.string.number_twice) else tr(R.string.number_bad))
        show()
    }

    private fun edit(at: Int, name: String, number: String) {
        fun box(hint: String, s: String, type: Int) = EditText(this).apply { this.hint = hint; setText(s); inputType = type; setSelection(s.length); isSingleLine = true }
        val n = box(tr(R.string.name), name, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS); val t = box(tr(R.string.number), number, InputType.TYPE_CLASS_PHONE)
        AlertDialog.Builder(this).setTitle(if (at < 0) tr(R.string.new_number) else tr(R.string.edit))
            .setView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(n); addView(t) })
            .setPositiveButton(tr(R.string.save)) { _, _ -> add(n.text.toString(), t.text.toString(), at) }.setNegativeButton(tr(R.string.cancel), null).show()
        n.requestFocus()
    }
    private companion object { const val PICK = 7 }
}

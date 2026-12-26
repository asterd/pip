package app.pip

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Informazioni sull'app: versione, sviluppatore, lingua, novità, privacy e licenze. */
class AboutActivity : Activity() {
    private lateinit var p: Palette
    private lateinit var column: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Palette.app(this); column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; pad(20, 24) }
        setContentView(backed(ScrollView(this).apply {
            setBackgroundColor(p.card); clipToPadding = false; isFillViewport = true; addView(column)
            setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom); WindowInsets.CONSUMED }
        }))
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (p.dark) 0 else light, light)
        fill()
    }

    private fun space(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    private fun center(s: String, size: Float, color: Int, medium: Boolean, top: Int) = column.addView(label(s, size, color, medium).apply { gravity = Gravity.CENTER; setLineSpacing(dp(3f), 1f) }, space(top))
    private fun title(s: String) = column.addView(label(s, 18f, p.text, true).apply { isAccessibilityHeading = true }, space(32))
    private fun text(s: String, top: Int = 10) = column.addView(label(s, 15f, p.muted).apply { setLineSpacing(dp(4f), 1f) }, space(top))
    private fun row(box: LinearLayout, name: String, value: String, act: (() -> Unit)? = null) = box.addView(LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(52); pad(18, 10)
        addView(label(name, 16f, p.text)); addView(label(value, 16f, if (act != null) p.accentText else p.muted, act != null).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(16) })
        if (act != null) { background = tappable(p.ripple, dp(20f)); setOnClickListener { act() } }
    })

    private fun fill() {
        val info = packageManager.getPackageInfo(packageName, 0); val locale = resources.configuration.locales[0]
        val pip = PipView(this).apply { settle(); setOnClickListener { cuddle(); act(PipView.Act.FLIP) } }
        center("Pip", 32f, p.text, true, 8); center(tr(R.string.about_tag), 16f, p.muted, false, 8)
        // Seduto sul bordo della scheda, con le zampe davanti.
        pip.translationZ = 1f
        column.addView(pip, LinearLayout.LayoutParams(dp(168), dp(158)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(14) })
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = round(p.field, dp(22f)); setPadding(0, dp(6), 0, dp(6))
            row(this, tr(R.string.version), tr(R.string.version_x, info.versionName.orEmpty(), info.longVersionCode))
            row(this, tr(R.string.developer_title), getString(R.string.developer))
            row(this, tr(R.string.updated), Instant.ofEpochMilli(info.lastUpdateTime).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)))
            // Da Android 13 la lingua si può scegliere anche solo per Pip.
            row(this, tr(R.string.language), tr(R.string.language_name), if (Build.VERSION.SDK_INT >= 33) ({ language() }) else null)
        }, space(-23))
        title(tr(R.string.whats_new)); resources.getStringArray(R.array.news).forEach { text(it) }
        title(tr(R.string.privacy)); text(tr(R.string.privacy_text))
        title(tr(R.string.licenses)); text(tr(R.string.licenses_text))
        center("© 2026 " + getString(R.string.developer), 13f, p.muted, false, 36)
    }

    private fun language() {
        for (x in listOf(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", packageName, null)), Intent(Settings.ACTION_LOCALE_SETTINGS)))
            try { startActivity(x); return } catch (e: RuntimeException) { android.util.Log.w("Pip", "Schermata non disponibile", e) }
    }
}

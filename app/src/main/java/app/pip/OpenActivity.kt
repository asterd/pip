package app.pip

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle

/** Passaggio invisibile per l'icona e i gesti del telefono: porta al pannello o, prima di aver attivato Pip, alle impostazioni. */
class OpenActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        startActivity(Intent(this, if (panel(this)) PanelActivity::class.java else SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("pip", Context.MODE_PRIVATE)
        fun wanted(c: Context) = prefs(c).getBoolean("iconPanel", true)
        fun want(c: Context, on: Boolean) = prefs(c).edit().putBoolean("iconPanel", on).apply()
        fun panel(c: Context) = wanted(c) && prefs(c).getBoolean("on", false)
    }
}

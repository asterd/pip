package app.pip

import android.app.Application
import android.content.res.Configuration
import android.text.format.DateFormat

/** Tiene la comprensione delle frasi nella stessa lingua dei testi, anche quando il telefono la cambia. */
class PipApp : Application() {
    override fun onCreate() { super.onCreate(); Guard.record(this); Scene.spread(this); sync() }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); sync() }
    private fun sync() { Brain.english = getString(R.string.lang) == "en"; Brain.h24 = !Brain.english || DateFormat.is24HourFormat(this) }
}

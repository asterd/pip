package app.pip

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/** La torcia non richiede il permesso fotocamera. */
object Torch {
    var on = false; private set
    private var watched = false
    /** La torcia si accende anche dalle impostazioni rapide: si ascolta il sistema invece di ricordare l'ultimo comando. */
    fun watch(c: Context) {
        if (watched) return; watched = true
        try { c.applicationContext.getSystemService(CameraManager::class.java).registerTorchCallback(c.mainExecutor, object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, now: Boolean) { on = now } }) }
        catch (e: RuntimeException) { android.util.Log.i("Pip", "Stato della torcia non disponibile") }
    }
    fun set(c: Context, want: Boolean): String = try {
        val m = c.getSystemService(CameraManager::class.java)
        val id = m.cameraIdList.firstOrNull { m.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (id == null) c.tr(R.string.torch_none) else { m.setTorchMode(id, want); on = want; if (want) c.tr(R.string.torch_is_on) else c.tr(R.string.torch_is_off) }
    } catch (e: CameraAccessException) { c.tr(R.string.camera_busy) } catch (e: IllegalArgumentException) { c.tr(R.string.torch_error) }
}

package de.ble1st.vigil.waechter

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import de.ble1st.vigil.kern.waechter.Uebertragungslage
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **F-Bildschirmübertragung (1.1.0): Leser des Wächters** – nur lesend. Die Ziele kommen aus den Rückrufen in
 * `:laufzeit` ([stand], `Displaywache`: `DisplayManager.DisplayListener`, `WindowManager.addScreenRecordingCallback`,
 * Einordnung über `MediaRouter` und `overlay_display_devices`); dazu frisch gelesen:
 * * gesperrt: `KeyguardManager.isDeviceLocked` (sichere Sperre; Smart Lock zählt als offen);
 * * Bildschirm aus: `!PowerManager.isInteractive`;
 * * „Bildschirmaufnahme sperren“ (N5) **wirksam**: `DevicePolicyManager.getScreenCaptureDisabled(null)` – der Stand
 *   über alle Admins, egal wer ihn setzte; ob N5 im **Soll** steht, gibt `:app/Dienste` dem Wächter mit;
 * * `Settings.Global.BOOT_COUNT` (trennt Sitzungen über einen Geräteneustart).
 *
 * Nicht angemeldete Rückrufe ⇒ `ziele = null` ⇒ Ausfall des Wächters, nie „kein Display“.
 */
class UebertragungLeser(
    context: Context,
    private val stand: (gesperrt: Boolean?, bildschirmAus: Boolean?) -> Uebertragungslage?,
) : WaechterLeser<Uebertragungslage> {
    private val app: Context = context.applicationContext

    override fun lesen(): Uebertragungslage? {
        val gesperrt = runCatching { app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked }.getOrNull()
        val aus = runCatching { app.getSystemService(PowerManager::class.java)?.isInteractive }.getOrNull()?.not()
        val l = stand(gesperrt, aus) ?: return null
        val n5 = runCatching {
            app.getSystemService(DevicePolicyManager::class.java)?.getScreenCaptureDisabled(null)
        }.getOrNull()
        return l.copy(n5Wirksam = n5, boot = boot())
    }

    private fun boot(): Long = runCatching {
        Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong()
    }.getOrDefault(-1L)
}

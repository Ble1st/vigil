package de.ble1st.vigil.waechter

import android.content.Context
import android.os.UserManager
import android.provider.Settings
import de.ble1st.vigil.kern.waechter.Bootprobe
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **#35–#37 Boot-Spur** (Warden `BootSpur.pruefen`): `BOOT_COUNT`, `PackageManager.isSafeMode` und ob `no_safe_boot`
 * gesetzt ist (`UserManager.hasUserRestriction`). `BOOT_COUNT` nicht lesbar ⇒ `boot = -1` (Ausfall).
 */
class BootLeser(context: Context) : WaechterLeser<Bootprobe> {
    private val app: Context = context.applicationContext

    override fun lesen(): Bootprobe = Bootprobe(
        boot = runCatching { Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT).toLong() }
            .getOrDefault(-1L),
        sicherJetzt = runCatching { app.packageManager.isSafeMode }.getOrDefault(false),
        sicherGesperrt = runCatching {
            app.getSystemService(UserManager::class.java)?.hasUserRestriction(UserManager.DISALLOW_SAFE_BOOT)
        }.getOrNull() == true,
    )
}

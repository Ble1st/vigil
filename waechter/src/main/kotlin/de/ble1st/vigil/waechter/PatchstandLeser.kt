package de.ble1st.vigil.waechter

import android.app.admin.DevicePolicyManager
import android.app.admin.SystemUpdateInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import de.ble1st.vigil.kern.waechter.Patchprobe
import de.ble1st.vigil.kern.waechter.Updatestand
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **F3 Sicherheitspatch**: `Build.VERSION.SECURITY_PATCH` (`JJJJ-MM-TT`, API 23; kein Recht, kein Netz) samt Wanduhr,
 * Laufuhr und – falls vorhanden – Netzzeit (`SystemClock.currentNetworkTimeClock()`, API 33) als Gegenprobe der Uhr.
 * Ein nicht lesbarer Wert ist `null` im Feld ([Patchprobe.patch]) und wird vom Wächter als **Ausfall** gewertet (W-07).
 *
 * **N16:** dazu `DevicePolicyManager.getPendingSystemUpdate` (API 26, Device Owner; nur lesen): Eingang
 * (`receivedTime`) und ob es ein Sicherheitspatch ist. Scheitert der Aufruf, ist der Update-Stand
 * [Updatestand.UNLESBAR].
 */
class PatchstandLeser(context: Context, private val admin: () -> ComponentName) : WaechterLeser<Patchprobe> {
    private val dpm: DevicePolicyManager? =
        runCatching { context.applicationContext.getSystemService(DevicePolicyManager::class.java) }.getOrNull()

    override fun lesen(): Patchprobe = Patchprobe(
        patch = runCatching { Build.VERSION.SECURITY_PATCH }.getOrNull(),
        wandMs = System.currentTimeMillis(),
        laufMs = SystemClock.elapsedRealtime(),
        netzMs = runCatching { SystemClock.currentNetworkTimeClock().millis() }.getOrNull(),
        update = update(),
    )

    private fun update(): Updatestand {
        val d = dpm ?: return Updatestand.UNLESBAR
        return runCatching { d.getPendingSystemUpdate(admin()) }.fold(
            onSuccess = { info -> info?.let(::stand) ?: Updatestand.KEINS },
            onFailure = { Updatestand.UNLESBAR },
        )
    }

    private fun stand(info: SystemUpdateInfo): Updatestand = Updatestand(
        seitMs = info.receivedTime.takeIf { it > 0L },
        sicherheit = when (info.securityPatchState) {
            SystemUpdateInfo.SECURITY_PATCH_STATE_TRUE -> true
            SystemUpdateInfo.SECURITY_PATCH_STATE_FALSE -> false
            else -> null
        },
    )
}

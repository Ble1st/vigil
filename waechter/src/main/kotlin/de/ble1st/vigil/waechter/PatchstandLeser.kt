package de.ble1st.vigil.waechter

import android.os.Build
import android.os.SystemClock
import de.ble1st.vigil.kern.waechter.Patchprobe
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **F3 Sicherheitspatch**: `Build.VERSION.SECURITY_PATCH` (`JJJJ-MM-TT`, API 23; kein Recht, kein Netz) samt Wanduhr,
 * Laufuhr und – falls vorhanden – Netzzeit (`SystemClock.currentNetworkTimeClock()`, API 33) als Gegenprobe der Uhr.
 * Ein nicht lesbarer Wert ist `null` im Feld ([Patchprobe.patch]) und wird vom Wächter als **Ausfall** gewertet (W-07).
 */
class PatchstandLeser : WaechterLeser<Patchprobe> {
    override fun lesen(): Patchprobe = Patchprobe(
        patch = runCatching { Build.VERSION.SECURITY_PATCH }.getOrNull(),
        wandMs = System.currentTimeMillis(),
        laufMs = SystemClock.elapsedRealtime(),
        netzMs = runCatching { SystemClock.currentNetworkTimeClock().millis() }.getOrNull(),
    )
}

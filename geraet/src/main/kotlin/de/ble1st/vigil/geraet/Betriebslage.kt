package de.ble1st.vigil.geraet

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Debug
import de.ble1st.vigil.kern.betrieb.Prozessende
import de.ble1st.vigil.kern.betrieb.Prozessenden

/**
 * Lesende Betriebslage (M7): Selbstprüfung #59 (`FLAG_DEBUGGABLE`, Debugger), Prozessenden #60
 * (`getHistoricalProcessExitReasons`, **ohne** Trace – `getTraceInputStream` wird nie gelesen) und die
 * Prozess-Zusammenfassung mit dem versionCode (damit ein späterer Exit-Eintrag die Version kennt).
 */
class Betriebslage(context: Context) {
    private val app: Context = context.applicationContext

    fun debuggable(): Boolean = app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    fun debugger(): Boolean = Debug.isDebuggerConnected()

    /** versionCode in die Prozess-Zusammenfassung (≤ 128 Byte) – erscheint im Exit-Eintrag dieses Prozesses. */
    fun zusammenfassungSetzen(versionCode: Long): Boolean = runCatching {
        app.getSystemService(ActivityManager::class.java).setProcessStateSummary(
            Prozessenden.zusammenfassung(versionCode),
        )
    }.isSuccess

    /** Die früheren Prozessenden dieses Pakets (neueste zuerst laut System); `null` = nicht lesbar. */
    fun prozessenden(): List<Prozessende>? = runCatching {
        app.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(app.packageName, 0, HOECHSTENS)
            .map { e ->
                Prozessende(
                    grund = e.reason,
                    status = e.status,
                    zeitMs = e.timestamp,
                    versionCode = Prozessenden.versionAus(e.processStateSummary),
                    beschreibung = e.description?.let(Prozessenden::kuerzen),
                )
            }
    }.getOrNull()

    private companion object {
        const val HOECHSTENS = 32
    }
}

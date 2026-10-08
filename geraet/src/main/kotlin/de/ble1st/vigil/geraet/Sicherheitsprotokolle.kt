package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.app.admin.SecurityLog
import android.content.Context

/** Ein Eintrag des System-Sicherheitsprotokolls, ohne Auswertung (Daten als Text). */
data class Sicherheitseintrag(val id: Long, val tag: Int, val zeitNs: Long, val stufe: Int, val daten: String)

/**
 * Liest das System-Sicherheitsprotokoll des Device Owners (Plan §5.1 #9/#10). M4 Dl. 1 nur
 * [vorNeustart] (`retrievePreRebootSecurityLogs`, im Boot-Abgleich); die laufende Abholung nach
 * `onSecurityLogsAvailable` und die Auswertung folgen in Dl. 2. Nie auf dem Hauptfaden (Debug-Prüfung).
 */
class Sicherheitsprotokolle(context: Context) {
    private val app: Context = context.applicationContext
    private val dpm: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)

    /**
     * Einträge von vor dem Neustart; `null`, wenn Android keine liefert (Sicherheitsprotokoll aus oder auf diesem
     * Gerät nicht unterstützt). Wirft ohne Device Owner (`SecurityException`).
     */
    fun vorNeustart(): List<Sicherheitseintrag>? {
        Hauptfadenpruefung.pruefen("Sicherheitsprotokoll")
        return dpm.retrievePreRebootSecurityLogs(AndroidDpmZugriff.admin(app))?.map(::eintrag)
    }

    private fun eintrag(e: SecurityLog.SecurityEvent): Sicherheitseintrag =
        Sicherheitseintrag(e.id, e.tag, e.timeNanos, e.logLevel, daten(e.data))

    private fun daten(d: Any?): String = when (d) {
        null -> ""
        is Array<*> -> d.joinToString("|") { it.toString() }
        else -> d.toString()
    }
}

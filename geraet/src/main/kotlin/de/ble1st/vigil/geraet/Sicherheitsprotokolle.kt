package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.app.admin.SecurityLog
import android.content.Context
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag

/**
 * Ein Eintrag des System-Sicherheitsprotokolls, ohne Auswertung.
 *
 * @property daten `SecurityEvent.getData()` als ein Text (Werte mit `|` getrennt; Ablage vor dem Neustart).
 * @property werte dieselben Werte einzeln (Tag → Stufe-Tabelle in `:kern`).
 */
data class Sicherheitseintrag(
    val id: Long,
    val tag: Int,
    val zeitNs: Long,
    val stufe: Int,
    val daten: String,
    val werte: List<String> = emptyList(),
)

/** Für die Tag → Stufe-Tabelle in `:kern` (`SicherheitslogBewerter`). */
fun Sicherheitseintrag.alsKern(): Sicherheitslogeintrag = Sicherheitslogeintrag(id, tag, zeitNs, werte)

/**
 * Liest das System-Sicherheitsprotokoll des Device Owners (Plan §5.1 #9/#10) – **nur lesend**: [laufend]
 * (`retrieveSecurityLogs`, nach `onSecurityLogsAvailable` und im 6-h-Lauf; Android begrenzt die Abrufrate und
 * liefert dann `null`) und [vorNeustart] (`retrievePreRebootSecurityLogs`, im Boot-Abgleich). Nie auf dem
 * Hauptfaden (Debug-Prüfung). Ausgewertet wird in `:kern` (`Sicherheitslogwaechter`).
 */
class Sicherheitsprotokolle(context: Context) {
    private val app: Context = context.applicationContext
    private val dpm: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)

    /**
     * Neue Einträge seit dem letzten Abruf; `null`, wenn Android keine liefert (aus, Ratenbegrenzung). Wirft ohne
     * Device Owner (`SecurityException`).
     */
    fun laufend(): List<Sicherheitseintrag>? {
        Hauptfadenpruefung.pruefen("Sicherheitsprotokoll")
        return dpm.retrieveSecurityLogs(AndroidDpmZugriff.admin(app))?.map(::eintrag)
    }

    /**
     * Einträge von vor dem Neustart; `null`, wenn Android keine liefert (Sicherheitsprotokoll aus oder auf diesem
     * Gerät nicht unterstützt). Wirft ohne Device Owner (`SecurityException`).
     */
    fun vorNeustart(): List<Sicherheitseintrag>? {
        Hauptfadenpruefung.pruefen("Sicherheitsprotokoll")
        return dpm.retrievePreRebootSecurityLogs(AndroidDpmZugriff.admin(app))?.map(::eintrag)
    }

    private fun eintrag(e: SecurityLog.SecurityEvent): Sicherheitseintrag {
        val werte = werte(e.data)
        return Sicherheitseintrag(e.id, e.tag, e.timeNanos, e.logLevel, werte.joinToString("|"), werte)
    }

    /** `getData()`: Integer, Long, Float, String, `null` oder ein Array davon (Warden `formatData`). */
    private fun werte(d: Any?): List<String> = when (d) {
        null -> emptyList()
        is Array<*> -> d.map { it?.toString().orEmpty() }
        is IntArray -> d.map { it.toString() }
        is LongArray -> d.map { it.toString() }
        else -> listOf(d.toString())
    }
}

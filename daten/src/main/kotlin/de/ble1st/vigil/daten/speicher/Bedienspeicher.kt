package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Fortschritt der Einführung (M3), soweit er sich nicht aus PIN-, Export- und Soll-Speicher ergibt:
 *
 * @property codesNotiert der Nutzer hat bestätigt, die angezeigten Wiederherstellungscodes notiert zu haben (bis
 *   dahin darf die Einführung sie ersetzen – die Klartexte gibt es nur einmal).
 * @property abgeschlossen der letzte Schritt ist bestätigt.
 */
data class Einfuehrungsstand(val codesNotiert: Boolean = false, val abgeschlossen: Boolean = false)

/**
 * `zustand/einfuehrung.json`. Fehlt die Datei, ist nichts erledigt; eine **unlesbare** Datei wirft – der Aufrufer
 * zeigt dann die Einführung als offen (fail-closed: nie „fertig“ geraten).
 */
class EinfuehrungSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    fun lesen(): Einfuehrungsstand = speicher.lesen()?.let { Einfuehrungsstand(it.codesNotiert, it.abgeschlossen) }
        ?: Einfuehrungsstand()

    fun schreiben(stand: Einfuehrungsstand): Result<Unit> =
        speicher.schreiben(Form(stand.codesNotiert, stand.abgeschlossen))

    @Serializable
    internal data class Form(val codesNotiert: Boolean = false, val abgeschlossen: Boolean = false)
}

/**
 * `zustand/export.json`: Wanduhr des letzten erfolgreichen Exports (E-46; Fakt `letzterExportWandMs` für L1-Trio
 * und die Einführung, E-27). Fehlt die Datei = nie exportiert (`null`); unlesbar ⇒ ebenfalls `null` (der ältere,
 * strengere Wert – L1 verlangt dann einen neuen Export).
 */
class ExportSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    fun letzterExportWandMs(): Long? = runCatching { speicher.lesen()?.letzterExportWandMs }.getOrNull()

    fun merken(wandMs: Long): Result<Unit> = speicher.schreiben(Form(wandMs))

    @Serializable
    internal data class Form(val letzterExportWandMs: Long? = null)
}

package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Betriebsmarken (M7, `zustand/betrieb.json`): **Absturz-Erfassung #60** – Marke der zuletzt ausgewerteten
 * Prozessende-Zeit (je Ende genau einmal protokolliert), Zeit der letzten Absturz-Mitteilung (Entprellung 24 h), die
 * letzten [ENDEN] auffälligen Enden als Kurztext (Seite Info) – und das Merkmal der zuletzt gemeldeten
 * **Selbstprüfung #59** (eine GEFAHR je Befund einmal, nicht bei jedem Prozessstart). Fehlt die Datei ⇒ leer;
 * unlesbar ⇒ Fehler (die Erfassung schreibt dann nichts fort und wiederholt beim nächsten Start).
 */
class Betriebsspeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Betriebsform.serializer())

    fun lesen(): Result<Betriebsform> = runCatching { speicher.lesen() ?: Betriebsform() }

    @Synchronized
    fun aendern(aenderung: (Betriebsform) -> Betriebsform): Result<Betriebsform> = runCatching {
        val neu = aenderung(lesen().getOrThrow())
        val gekuerzt = neu.copy(enden = neu.enden.takeLast(ENDEN))
        speicher.schreiben(gekuerzt).getOrThrow()
        gekuerzt
    }

    @Serializable
    data class Betriebsform(
        val exitMarke: Long? = null,
        val letzteAbsturzMitteilung: Long? = null,
        val enden: List<String> = emptyList(),
        val integritaetGemeldet: String? = null,
    )

    companion object {
        /** So viele Kurztexte auffälliger Enden zeigt die Seite Info. */
        const val ENDEN: Int = 10
    }
}

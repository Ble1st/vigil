package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.auswertung.Entsperrart
import de.ble1st.vigil.kern.auswertung.Entsperrchronik
import de.ble1st.vigil.kern.auswertung.Entsperrmethode
import de.ble1st.vigil.kern.auswertung.Entsperrung
import kotlinx.serialization.Serializable
import java.io.File

/**
 * **Entsperr-Chronik** in `waechter/entsperrungen.json`: je Eintrag Zeitpunkt, Art und Methode (Namen der
 * Aufzählungen; unbekannte Namen einer späteren Version fallen weg). Abgeleitet aus dem gesicherten
 * Sicherheitsprotokoll, wie dieses nur auf dem Gerät (nicht im Export, nicht im Backup). Jedes Schreiben geht durch
 * das Fenster von [Entsperrchronik] (30 Tage, 3 000 Einträge).
 *
 * Fehlt die Datei ⇒ leer. Unlesbar ⇒ [lesen] scheitert (Seite „nicht lesbar“); [aufnehmen] beginnt dann neu –
 * die Quelle (Sicherheitsprotokoll) bleibt davon unberührt.
 */
class EntsperrSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    fun lesen(): Result<List<Entsperrung>> = runCatching {
        speicher.lesen()?.eintraege.orEmpty().mapNotNull { f ->
            val art = Entsperrart.entries.firstOrNull { it.name == f.art } ?: return@mapNotNull null
            val methode = Entsperrmethode.entries.firstOrNull { it.name == f.m } ?: Entsperrmethode.UNBEKANNT
            Entsperrung(f.t, art, methode)
        }
    }

    /** [neu] aufnehmen (doppelte fallen weg, Fenster); liefert die Zahl der Einträge danach. */
    @Synchronized
    fun aufnehmen(neu: List<Entsperrung>, jetztMs: Long): Result<Int> = runCatching {
        val alt = lesen().getOrDefault(emptyList())
        val alle = Entsperrchronik.aufnehmen(alt, neu, jetztMs)
        if (alle != alt) {
            val form = Form(alle.map { EintragForm(it.wandMs, it.art.name, it.methode.name) })
            speicher.schreiben(form).getOrThrow()
        }
        alle.size
    }

    @Serializable
    internal data class EintragForm(val t: Long, val art: String, val m: String)

    @Serializable
    internal data class Form(val eintraege: List<EintragForm> = emptyList())
}

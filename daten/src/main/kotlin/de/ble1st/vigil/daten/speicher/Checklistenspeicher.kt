package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import kotlinx.serialization.Serializable
import java.io.File

/** Ein Punkt der Selbstauskunft (N20): erledigt ja/nein und wann zuletzt abgehakt (Wanduhr). */
data class Checklistenpunkt(val erledigt: Boolean, val wandMs: Long)

/**
 * N20 „Gerät prüfen“: `zustand/checkliste.json` – je Punkt der Selbstauskunft (Schlüssel wie `sim_pin`) nur
 * **Ja/Nein und ein Zeitstempel**, kein Freitext, keine Nutzerdaten. Ohne Sicherheitswirkung (nichts wird gesetzt).
 *
 * Fehlt die Datei ⇒ nichts abgehakt. Unlesbar oder zu neu ⇒ Fehler (die Seite zeigt „nicht lesbar“ und zählt alle
 * Punkte als offen). [abhaken] auf eine unlesbare Datei ersetzt sie mit dem einen neuen Punkt – eine kaputte
 * Checkliste soll sich durch erneutes Abhaken heilen lassen, verloren geht dabei nur Ja/Nein.
 */
class Checklistenspeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    fun lesen(): Result<Map<String, Checklistenpunkt>> = runCatching {
        speicher.lesen()?.punkte.orEmpty().associate { it.punkt to Checklistenpunkt(it.erledigt, it.wandMs) }
    }

    /** Einen Punkt abhaken bzw. zurücknehmen; [punkt] nur `a-z`, `0-9`, `_` (höchstens [SCHLUESSEL_MAX] Zeichen). */
    @Synchronized
    fun abhaken(punkt: String, erledigt: Boolean, wandMs: Long): Result<Unit> = runCatching {
        require(SCHLUESSEL.matches(punkt)) { "ungültiger Schlüssel" }
        val alt = lesen().getOrDefault(emptyMap())
        val neu = alt + (punkt to Checklistenpunkt(erledigt, wandMs))
        val form = Form(neu.toSortedMap().map { (k, p) -> PunktForm(k, p.erledigt, p.wandMs) })
        speicher.schreiben(form).getOrThrow()
    }

    @Serializable
    internal data class PunktForm(val punkt: String, val erledigt: Boolean, val wandMs: Long)

    @Serializable
    internal data class Form(val punkte: List<PunktForm> = emptyList())

    companion object {
        const val SCHLUESSEL_MAX: Int = 40
        private val SCHLUESSEL = Regex("[a-z0-9_]{1,$SCHLUESSEL_MAX}")
    }
}

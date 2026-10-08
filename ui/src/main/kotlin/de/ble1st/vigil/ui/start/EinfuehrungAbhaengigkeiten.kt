package de.ble1st.vigil.ui.start

import android.net.Uri
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.sicherheit.PinSetzung
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten

/**
 * Gespeicherter Stand der Einführung (aus PIN-, Export-, Soll- und Einführungsspeicher). Unlesbar zählt als
 * „nicht erledigt“ (fail-closed).
 *
 * @property biometrieMoeglich Class-3-Biometrie ist eingerichtet (dann darf sie als Nachweis zugelassen werden).
 */
data class Einfuehrungslage(
    val pinGesetzt: Boolean,
    val codesVorhanden: Boolean,
    val codesNotiert: Boolean,
    val exportiert: Boolean,
    val stufe: Stufe?,
    val abgeschlossen: Boolean,
    val codesUebrig: Int,
    val biometrieMoeglich: Boolean,
    val biometrieAn: Boolean,
)

/** Vorschau einer Stufe (Plan §3.4 „Vorschau“): exakter Diff gegen den Soll und der Auftrag dazu. */
data class Stufenvorschau(val stufe: Stufe, val ein: Set<KatalogId>, val aus: Set<KatalogId>, val auftrag: Auftrag)

/** Was die Einführung von außen braucht; `:app` implementiert es (Plan §2.2). */
interface EinfuehrungAbhaengigkeiten : NachweisAbhaengigkeiten {
    suspend fun einfuehrungslage(): Einfuehrungslage

    /** Neue PIN (nur ohne bestehende PIN); beide werden überschrieben. */
    suspend fun pinSetzen(pin: CharArray, wiederholung: CharArray): PinSetzung

    /** Fünf Codes, Klartext nur dieses eine Mal; `null` = nichts gespeichert. */
    suspend fun codesErzeugen(ersetzen: Boolean): List<String>?

    suspend fun codesNotiert(): Boolean

    /** Einfacher SAF-Export (E-46) nach [ziel]; setzt bei Erfolg `letzterExportWandMs`. */
    suspend fun exportieren(ziel: Uri): Boolean

    /** Vorschau der Stufe; [adbSperre] `false` wählt `debugging` im Auftrag ab (E-48, „ADB-Sperre jetzt“ aus). */
    suspend fun vorschau(stufe: Stufe, adbSperre: Boolean): Stufenvorschau?

    /** Biometrie als Nachweis zulassen (legt `vigil_biometrie` an) oder abschalten. */
    suspend fun biometrieSetzen(an: Boolean): Boolean

    suspend fun abschliessen(): Boolean
}

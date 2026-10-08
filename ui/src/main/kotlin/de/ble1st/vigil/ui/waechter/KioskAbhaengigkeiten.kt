package de.ble1st.vigil.ui.waechter

import de.ble1st.vigil.kern.automatik.Kioskanlass
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten

/**
 * Was die Seite „Kiosk“ und der Kiosk-Bildschirm zeigen (M6, #46).
 *
 * @property vorschau Urteil der Prüfstelle (L2) je Strenge mit den Fakten von jetzt (`null` = nicht lesbar); nur
 *   Erklärung – entscheidend urteilt der Pfad beim Start.
 * @property lockTaskErlaubt `isLockTaskPermitted` (nur bei laufendem Kiosk sinnvoll).
 */
data class Kioskbild(
    val deviceOwner: Boolean,
    val aktiv: Boolean,
    val strenge: KioskStrenge,
    val anlass: Kioskanlass?,
    val seitWandMs: Long?,
    val vorgabe: KioskStrenge,
    val notrufBestaetigt: Boolean,
    val vorschau: Map<KioskStrenge, Urteil?> = emptyMap(),
    val lockTaskErlaubt: Boolean? = null,
)

/**
 * Was die Seite „Kiosk“ (Plan §3.4, `ui-waechter`) und die Kiosk-Fläche der `KioskActivity` von außen brauchen;
 * `:app` implementiert es. Kiosk ein/aus nur als `Auftrag.Kiosk` über den einen Pfad ([ausfuehren]); Einstellungen
 * (Vorgabe der Kachel, Notruf-Bestätigung) nur mit frischer PIN im selben Vorgang.
 */
interface KioskAbhaengigkeiten : NachweisAbhaengigkeiten {
    suspend fun kioskbild(): Kioskbild?

    /** Strenge der Kiosk-Kachel speichern (frische PIN im selben Vorgang, Zeile SICHERHEIT). */
    suspend fun kioskVorgabeMitPin(pin: CharArray, strenge: KioskStrenge): Pinantwort

    /**
     * L2C „Notruf im Kiosk geprüft“ setzen bzw. zurücknehmen (frische PIN, Zeile SICHERHEIT; gilt nur unter der
     * jetzigen Android-Version). Den Notruf-Weg prüft der Nutzer **selbst** am Sperrbildschirm.
     */
    suspend fun notrufMitPin(pin: CharArray, bestaetigt: Boolean): Pinantwort

    /** Den Kiosk-Bildschirm (`KioskActivity`) öffnen – nach dem Einschalten heftet er an. */
    fun kioskZeigen()
}

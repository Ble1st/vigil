package de.ble1st.vigil.ui.waechter

import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.sicherheit.NotfallSetzung
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten

/**
 * Lage der Seite „Automatik“ (Plan §3.4): Soll (Katalog-Schalter), Automatik-Einstellwerte (E-86), Zubehör-Liste (#26),
 * `canUsbDataSignalingBeDisabled` (E-78), Besitzlisten der Laufzeitwirkungen (Status) und ob eine Notfall-PIN steht.
 * `null` je Feld = nicht lesbar.
 */
data class Automatikstand(
    val soll: Set<KatalogId>,
    val werte: Einstellwerte?,
    val zubehoer: List<Zubehoer>,
    val usbAbschaltbar: Boolean?,
    val besitz: Map<String, Set<String>>?,
    val notfallGesetzt: Boolean?,
) {
    fun an(id: KatalogId): Boolean = id in soll

    /** Was die Laufzeitwirkung [besitzer] gerade hält (leer = nichts gesetzt, `null` = nicht lesbar). */
    fun haelt(besitzer: String): Set<String>? = besitz?.let { it[besitzer].orEmpty() }
}

/** Notfall-PIN mit Haupt-PIN (#43): Antwort der Haupt-PIN und – nur bei bestandener – das Ergebnis des Setzens. */
class Notfallantwort(val antwort: Pinantwort, val setzung: NotfallSetzung?) {
    override fun toString(): String = "Notfallantwort($antwort, ${setzung?.javaClass?.simpleName})"
}

/**
 * Was die Seite „Automatik“ von außen braucht; `:app` implementiert es. Alles mit Sicherheitswirkung verlangt die
 * **frische PIN im selben Vorgang** (E-49); Katalog-Schalter gehen als `Auftrag.Einzeln` über den Pfad
 * ([NachweisAbhaengigkeiten.ausfuehren]).
 */
interface AutomatikAbhaengigkeiten : NachweisAbhaengigkeiten {
    suspend fun automatikstand(): Automatikstand?

    /**
     * Automatik-Einstellwerte speichern (nur gültige), Protokollzeile, danach die betroffenen Termine neu planen
     * (Inaktivitätsfrist, Uhrzeit, Funk-Takt, Offline-Prüfung). [basis]: wie bei `werteMitPin` – nur das gegenüber
     * [basis] geänderte Feld wird geschrieben (B-07); `null` = ganzes [neu].
     */
    suspend fun automatikMitPin(pin: CharArray, neu: Einstellwerte, basis: Einstellwerte? = null): Pinantwort

    /** D1-3: Vertrauen nur für **AOA**-Zubehör – sonst ohne Wirkung (`false` im Ergebnis). */
    suspend fun zubehoerVertrauen(pin: CharArray, schluessel: String): Pinantwort

    /** Eintrag entfernen (nimmt auch das Vertrauen – eine Verschärfung, ohne PIN wie E-80). */
    suspend fun zubehoerEntfernen(schluessel: String): Boolean

    /** #43: Notfall-PIN setzen/ändern – erst die Haupt-PIN, dann `Nachweisstelle.notfallSetzen` (≠ Haupt-PIN). */
    suspend fun notfallMitPin(pin: CharArray, neu: CharArray, wiederholung: CharArray): Notfallantwort

    /** #43: Notfall-PIN entfernen (mit Haupt-PIN). */
    suspend fun notfallEntfernen(pin: CharArray): Pinantwort
}

/** Katalog-IDs der Seite „Automatik“. */
object AutomatikIds {
    val USB_AUTOSPERRE: KatalogId = KatalogId("usb_autolock_on_screen_off")
    val DIEBSTAHL: KatalogId = KatalogId("lockscreen_lockdown")
    val INAKTIVITAET: KatalogId = KatalogId("inactivity_reboot")
    val TAEGLICH: KatalogId = KatalogId("daily_reboot")
    val FORENSIK: KatalogId = KatalogId("forensik_schutz")

    /** E-87: bindet die Reaktion des Fehlversuchs-Schutzes (Neustart ab der Schwelle); gezählt wird immer. */
    val FEHLVERSUCHSSCHUTZ: KatalogId = KatalogId("failed_attempts_guard")

    val USB_BESITZ: String = Besitzer.USB_AUTOSPERRE
    val DIEBSTAHL_BESITZ: String = Besitzer.DIEBSTAHL_SPERRE
}

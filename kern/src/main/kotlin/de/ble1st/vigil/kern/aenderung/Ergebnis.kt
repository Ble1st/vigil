package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.plan.Planschritt
import de.ble1st.vigil.kern.reaktion.ReaktionsSpeicher
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand

/**
 * Was mit einem Planschritt geschah.
 *
 * @property ist rückgelesener Wert nach dem Setzen (`null` = nicht gelesen oder nicht lesbar).
 */
data class Schrittbericht(val schritt: Planschritt, val ergebnis: Schrittergebnis, val ist: Boolean? = null)

/** Ergebnis von [Aenderungen.ausfuehren] (Konzept §4.4, Warden `data/Aenderungen.Ergebnis`). */
sealed interface Ergebnis {
    /**
     * Der Vorgang lief (ganz oder teilweise).
     *
     * @property abbruch Grund eines Teilabbruchs (Port-Fehler); `null` = alle Schritte versucht.
     * @property sollBestaetigt der neue Soll ist gespeichert und jede Wirkung rückgelesen bestätigt.
     */
    data class Ausgefuehrt(
        val schritte: List<Schrittbericht>,
        val sollBestaetigt: Boolean,
        val abbruch: String? = null,
    ) : Ergebnis {
        /** IDs, deren Rücklesen nicht den Zielwert zeigt (Abweichung oder unlesbar). */
        val abweichungen: Set<KatalogId>
            get() = schritte.filter { it.ergebnis in RUECKLESE_PROBLEME }.mapTo(sortedSetOf()) { it.schritt.id }

        val teilabbruch: Boolean get() = abbruch != null

        private companion object {
            val RUECKLESE_PROBLEME = setOf(Schrittergebnis.ABWEICHUNG, Schrittergebnis.UNLESBAR)
        }
    }

    /** Die Prüfstelle verlangt eine Rückfrage, die die Freigabe nicht deckt; nichts geändert. */
    data class BrauchtBestaetigung(val urteil: Urteil.Bestaetigung) : Ergebnis

    /** Lockerung oder L1-Verschärfung ohne gültigen frischen Nachweis für genau [ids]; nichts geändert. */
    data class BrauchtFrischePin(val ids: Set<KatalogId>) : Ergebnis

    /** Prüfstelle, Herkunft oder Auftrag lehnen ab; nichts geändert. */
    data class Verweigert(val grund: String, val codes: List<Pruefcode> = emptyList(), val urteil: Urteil? = null) :
        Ergebnis

    /** Ein Port fiel vor jeder Wirkung aus (Soll, Gerät, Protokoll nicht lesbar/schreibbar); nichts geändert. */
    data class Abgebrochen(val grund: String) : Ergebnis
}

/**
 * Zustände, die der Änderungspfad außer Soll und Gerät liest bzw. schreibt: die Reaktionstabelle (E-13) und den
 * Stand des Prüfstellen-Selbsttests (fail-closed).
 */
data class Pfadumgebung(val reaktionen: ReaktionsSpeicher, val selbsttest: SelbsttestStand)

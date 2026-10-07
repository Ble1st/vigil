package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L9 Löschen (Warden `l09_loeschen.rs`): Eine Änderung mit Lösch-, Wipe- oder Duress-Aktion wird immer
 * verweigert – unabhängig von Herkunft und Art. Vigil hat keine Löschaktion (E-8); L9 ist die zweite Linie
 * hinter Konsist („kein wipe* im Code“).
 */
internal object L09Loeschen {
    fun pruefen(s: Sammler, a: Aenderung) {
        if (a.loeschen) s.befund(Pruefcode.L9_LOESCHEN, Art.VERWEIGERN)
    }
}

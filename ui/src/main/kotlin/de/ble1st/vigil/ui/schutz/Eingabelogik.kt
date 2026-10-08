package de.ble1st.vigil.ui.schutz

import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.ui.einstellungen.Eingabeart
import de.ble1st.vigil.ui.einstellungen.Eingabelage

/** Reine Regeln der Eingabe-Seite (Tests ohne Android). */
object Eingabelogik {
    /**
     * Was die Prüfstelle **L4** bei aktiver ID verweigern würde (Plan §4.2): keine System-Tastatur in der Liste, oder
     * die aktive Tastatur ist eine nicht freigegebene Dritt-Tastatur. Leer = L4 erlaubt.
     */
    fun l4(lage: Eingabelage, freigabe: Set<String>): List<Pruefcode> = buildList {
        val tastaturen = lage.eintraege.filter { it.art == Eingabeart.TASTATUR }
        if (tastaturen.none { it.system }) add(Pruefcode.L4_KEINE_SYSTEM_IME)
        val aktiv = lage.aktiveIme
        val aktivSystem = tastaturen.any { it.paket == aktiv && it.system }
        if (aktiv != null && !aktivSystem && aktiv !in freigabe) add(Pruefcode.L4_IME_FEHLT)
    }
}

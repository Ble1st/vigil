package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L6 Displaysperre-Anforderung (Warden `l06_komplexitaet.rs`): Eine höhere Komplexität verlangt beim
 * nächsten Entsperren eine neue Displaysperre (Hinweis, keine Aussperrung). Erfüllt die eingerichtete
 * Sperre die Stufe schon (`komplexitaetNeueSperre == false`), gibt es nichts zu bestätigen; unlesbar zählt
 * vorsichtig wie „erzwingt“. Vigil kennt nur diesen einen Weg (kein `password_quality`, Konzept §2.2).
 */
internal object L06Komplexitaet {
    fun pruefen(s: Sammler, neu: Set<KatalogId>, f: Fakten) {
        val id = Relevanz.KOMPLEXITAET
        if (id in neu && f.komplexitaetNeueSperre != false) {
            s.befund(Pruefcode.L6_KOMPLEXITAET, Art.BESTAETIGEN, listOf(id))
        }
    }
}

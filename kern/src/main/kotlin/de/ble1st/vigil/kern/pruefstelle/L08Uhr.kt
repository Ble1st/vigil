package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L8 Uhr (Warden `l08_uhr.rs`): Datum und Uhrzeit sperren, ohne dass die automatische Zeit erzwungen ist –
 * eine falsche Uhr ließe sich dann nicht mehr korrigieren.
 */
internal object L08Uhr {
    fun pruefen(s: Sammler, neu: Set<KatalogId>, nachher: Set<KatalogId>) {
        if (Relevanz.UHR_SPERRE in neu && Relevanz.AUTO_ZEIT !in nachher) {
            s.befund(Pruefcode.L8_UHR, Art.BESTAETIGEN, listOf(Relevanz.UHR_SPERRE))
        }
    }
}

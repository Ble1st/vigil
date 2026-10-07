package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L4 Eingabe (Warden `l04_eingabe.rs`): Die Freigabeliste für Bedienungshilfen und Tastaturen muss die
 * aktive Tastatur und mindestens eine System-Tastatur enthalten – sonst bliebe keine Eingabe für PIN oder
 * Passwort übrig.
 */
internal object L04Eingabe {
    fun pruefen(s: Sammler, neu: Set<KatalogId>, f: Fakten) {
        val id = Relevanz.EINGABE_FREIGABE
        if (id !in neu) return
        val ime = f.aktiveIme
        val liste = f.imeAllowlist
        val system = f.systemImes
        if (ime == null || liste == null || system == null) {
            s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN, listOf(id))
            return
        }
        if (ime !in liste) s.befund(Pruefcode.L4_IME_FEHLT, Art.VERWEIGERN, listOf(id))
        if (liste.none { it in system }) s.befund(Pruefcode.L4_KEINE_SYSTEM_IME, Art.VERWEIGERN, listOf(id))
    }
}

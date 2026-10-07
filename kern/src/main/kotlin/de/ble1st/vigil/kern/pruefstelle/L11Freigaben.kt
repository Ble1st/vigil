package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L11 Freigaben (Warden `l11_freigaben.rs`): `permission_policy_auto_deny` lehnt jede neue
 * Berechtigungsanfrage still ab. Fehlt einer Notfall-App noch ein benötigtes Recht (Standort, Telefon, SMS),
 * bliebe sie im Ernstfall stumm ⇒ VERWEIGERN; unlesbar ⇒ `FAKTEN_UNLESBAR`.
 */
internal object L11Freigaben {
    fun pruefen(s: Sammler, neu: Set<KatalogId>, f: Fakten) {
        val id = Relevanz.AUTO_DENY
        if (id !in neu) return
        val fehlen = f.notfallRechteFehlen
        when {
            fehlen == null -> s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN, listOf(id))
            fehlen.isNotEmpty() -> s.befund(Pruefcode.L11_NOTFALL_OHNE_FREIGABE, Art.VERWEIGERN, listOf(id))
        }
    }

    /** Nur die fail-closed-Hälfte (Soll-Abgleich, E-24): unlesbarer Fakt ⇒ `FAKTEN_UNLESBAR`. */
    fun unlesbar(s: Sammler, neu: Set<KatalogId>, f: Fakten) {
        val id = Relevanz.AUTO_DENY
        if (id in neu && f.notfallRechteFehlen == null) s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN, listOf(id))
    }
}

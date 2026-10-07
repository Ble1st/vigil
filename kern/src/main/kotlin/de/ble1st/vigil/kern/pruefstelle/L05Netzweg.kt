package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L5 Netzweg (Warden `l05_netzweg.rs`, E-18 „Mobilfunk immer aktiv, wenn WLAN gesperrt“): Ist der
 * WLAN-Schalter gesperrt, muss der Mobilfunk-Datenweg belegt sein (Daten an, Flugmodus aus, SIM bereit) –
 * sonst wäre das Gerät ohne Netz. Unbekannte Fakten zählen als nicht belegt; eine solche Kombination wird
 * **verweigert**, nicht bestätigt.
 *
 * Greift, wenn die Zielmenge `wifi_state` enthält und im Übergang (Einzelschalter) eine Netz-ID neu
 * eingeschaltet wird bzw. bei Zielmenge (Profil, Reaktion) irgendetwas neu eingeschaltet wird.
 */
internal object L05Netzweg {
    fun mobilfunkwegBelegt(f: Fakten): Boolean =
        f.mobileDatenAn == true && f.flugmodusAn == false && f.simBereit == true

    fun pruefen(s: Sammler, neu: Set<KatalogId>, nachher: Set<KatalogId>, f: Fakten, zielmenge: Boolean) {
        val neuNetz = Relevanz.NETZ.filter { it in neu }
        val greift = Relevanz.WLAN_SCHALTER in nachher && (neuNetz.isNotEmpty() || zielmenge)
        if (greift && !mobilfunkwegBelegt(f)) {
            s.befund(Pruefcode.L5_KEIN_NETZWEG, Art.VERWEIGERN, listOf(Relevanz.WLAN_SCHALTER) + neuNetz)
        }
    }
}

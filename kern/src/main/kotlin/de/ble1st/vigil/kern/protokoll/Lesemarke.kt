package de.ble1st.vigil.kern.protokoll

import kotlinx.serialization.Serializable

/**
 * **Beobachtung Feature-Test 3 (1.1.3): die Marke „gelesen“ einer Meldung** – Laufnummer **und** Zeit ihrer
 * Protokollzeile (`zustand/oberflaeche.json`, nur lokal; das Protokoll bleibt unberührt).
 *
 * Bis 1.1.2 merkte die Seite „Meldungen“ nur die Laufnummer. „Protokoll löschen“ (E-108) beginnt eine neue Kette bei
 * #1 – eine neue Meldung mit der Laufnummer einer früher als gelesen markierten galt dann sofort als gelesen (im
 * Feature-Test 3 einmal: „0 ungelesen“ ohne Knopf „Alle gelesen“, obwohl die Konto-Meldung #607 neu war; das Protokoll
 * war im Feature-Test 1 gelöscht worden). Mit der Zeit der Zeile trifft eine Marke nur genau diese Zeile; Marken
 * älterer Fassungen (nur Laufnummer) gelten nicht mehr.
 */
@Serializable
data class Lesemarke(val n: Long, val wandMs: Long)

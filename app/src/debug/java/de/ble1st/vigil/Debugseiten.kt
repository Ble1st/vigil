package de.ble1st.vigil

import de.ble1st.vigil.debug.SimulatorSeite
import de.ble1st.vigil.ui.navigation.Zusatzseite

/**
 * **Nur Debug-Build** (Plan §3.4 Zeile `Debug`, §6.4 Regel 8): die Zusatzseiten der Navigation – seit M4 Dl. 4 der
 * Wächter-Simulator (Einstellungen → „Simulator (Debug)“). Der Release hat eine leere Liste (`src/release`).
 */
object Debugseiten {
    fun liste(): List<Zusatzseite> = listOf(Zusatzseite("Simulator (Debug)") { zurueck -> SimulatorSeite(zurueck) })
}

package de.ble1st.vigil.ui

import de.ble1st.vigil.ui.einstellungen.EinstellungenAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.KachelAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.ProtokollAbhaengigkeiten
import de.ble1st.vigil.ui.schutz.SchutzAbhaengigkeiten
import de.ble1st.vigil.ui.start.EinfuehrungAbhaengigkeiten
import de.ble1st.vigil.ui.start.StartAbhaengigkeiten

/**
 * Alles, was `:ui` von außen braucht – die Summe der Abhängigkeits-Interfaces der Pakete (Plan §2.2). `:app`
 * implementiert es (`Bedienung`) über die `Dienste`; `:ui` kennt weder Speicher noch Gerät (Konsist).
 */
interface Oberflaeche :
    StartAbhaengigkeiten,
    EinfuehrungAbhaengigkeiten,
    SchutzAbhaengigkeiten,
    EinstellungenAbhaengigkeiten,
    ProtokollAbhaengigkeiten,
    KachelAbhaengigkeiten

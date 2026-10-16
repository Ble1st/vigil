package de.ble1st.vigil.ui

import de.ble1st.vigil.ui.einstellungen.ChecklisteAbhaengigkeiten
import de.ble1st.vigil.ui.einstellungen.EingabeAbhaengigkeiten
import de.ble1st.vigil.ui.einstellungen.EinstellungenAbhaengigkeiten
import de.ble1st.vigil.ui.einstellungen.InfoAbhaengigkeiten
import de.ble1st.vigil.ui.einstellungen.LeihnutzerAbhaengigkeiten
import de.ble1st.vigil.ui.einstellungen.UpdateAbhaengigkeiten
import de.ble1st.vigil.ui.frist.FristAbhaengigkeiten
import de.ble1st.vigil.ui.nachweis.KachelAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.EntsperrchronikAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.ExportAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.NetzverkehrAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.ProtokollAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.SicherheitsprotokollAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.WochenberichtAbhaengigkeiten
import de.ble1st.vigil.ui.schutz.AppsAbhaengigkeiten
import de.ble1st.vigil.ui.schutz.SchutzAbhaengigkeiten
import de.ble1st.vigil.ui.start.EinfuehrungAbhaengigkeiten
import de.ble1st.vigil.ui.start.StartAbhaengigkeiten
import de.ble1st.vigil.ui.waechter.AutomatikAbhaengigkeiten
import de.ble1st.vigil.ui.waechter.KioskAbhaengigkeiten
import de.ble1st.vigil.ui.waechter.ReaktionenAbhaengigkeiten
import de.ble1st.vigil.ui.waechter.WaechterAbhaengigkeiten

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
    KachelAbhaengigkeiten,
    WaechterAbhaengigkeiten,
    AppsAbhaengigkeiten,
    SicherheitsprotokollAbhaengigkeiten,
    EingabeAbhaengigkeiten,
    ReaktionenAbhaengigkeiten,
    AutomatikAbhaengigkeiten,
    KioskAbhaengigkeiten,
    ExportAbhaengigkeiten,
    WochenberichtAbhaengigkeiten,
    UpdateAbhaengigkeiten,
    InfoAbhaengigkeiten,
    FristAbhaengigkeiten,
    ChecklisteAbhaengigkeiten,
    // Auswerter (Netzverkehr, Entsperr-Chronik) – Vorgaben „nicht lesbar“, `:app/Bedienung` überschreibt sie.
    NetzverkehrAbhaengigkeiten,
    EntsperrchronikAbhaengigkeiten,
    LeihnutzerAbhaengigkeiten

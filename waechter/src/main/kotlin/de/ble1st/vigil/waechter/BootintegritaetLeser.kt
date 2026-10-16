package de.ble1st.vigil.waechter

import de.ble1st.vigil.daten.schluessel.Bootattestierung
import de.ble1st.vigil.kern.waechter.Integritaetsprobe
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **N12 Boot-Integrität**: liest `RootOfTrust` und Patchlevel aus einer **frischen** Key-Attestierung je Lauf
 * ([Bootattestierung] in `:daten`, kurzlebiger Schlüssel `vigil_boot_attest`; die Keystore-Erzeugung liegt dort, weil
 * `:waechter` nie setzt). Kein Recht, kein Netz. Keine Merkmale (nicht attestierbar, Kette ungültig, Software-Stufe)
 * ⇒ der Wächter wertet das als **Ausfall** (W-07). Auf dem Strang, nie auf dem Hauptfaden.
 */
class BootintegritaetLeser(private val attestierung: Bootattestierung) : WaechterLeser<Integritaetsprobe> {
    override fun lesen(): Integritaetsprobe = attestierung.messen()
}

package de.ble1st.vigil

import de.ble1st.vigil.laufzeit.melder.Meldezwang

/**
 * Release: kein vorgetäuschtes Hindernis des Melders (I-3c, 1.1.2) – das Gegenstück mit Debug-Schalter liegt nur in
 * `src/debug`. Der Melder sieht hier immer `null` und prüft allein die echten Gründe.
 */
object Meldezwaenge {
    fun aktuell(): Meldezwang? = null
}

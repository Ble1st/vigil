package de.ble1st.vigil.ui.gemeinsam

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.waechter.Displayart
import de.ble1st.vigil.ui.R

/**
 * **F-Bildschirmübertragung (1.1.0):** Anzeigetext der Art eines Ziels (Nutzlast `displayart`, Zustandszeilen,
 * Detailseite). Deutsch wörtlich der Kern-Text (`Displayart.text`); vollständiges `when` ohne `else` (eine neue Art
 * bricht den Bau, bis sie Texte hat). Display-Namen sind Fremdtext und werden nie übersetzt.
 */
object Uebertragungstexte {
    @StringRes
    fun art(a: Displayart): Int = when (a) {
        Displayart.EXTERN -> R.string.bu_art_extern
        Displayart.UEBERTRAGUNG -> R.string.bu_art_uebertragung
        Displayart.VIRTUELL -> R.string.bu_art_virtuell
        Displayart.SIMULIERT -> R.string.bu_art_simuliert
        Displayart.AUFNAHME -> R.string.bu_art_aufnahme
    }
}

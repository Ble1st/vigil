package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.kern.bericht.Exportgrund
import de.ble1st.vigil.kern.bericht.Exporthinweis
import de.ble1st.vigil.ui.R

/**
 * Befund B-3: die Export-Erinnerung (#55) in der Sprache der Oberfläche. `:kern` liefert den Grund und die Zahlen
 * ([Exporthinweis]), nicht mehr den deutschen Satz; der Wochenbericht behält den Kern-Text (deutsch wie das
 * Protokoll).
 */
@Composable
fun exporthinweisText(h: Exporthinweis): String = when (h.grund) {
    Exportgrund.KEINER -> stringResource(R.string.ue_export_keiner)
    Exportgrund.ALT -> if (h.nie) {
        stringResource(R.string.ue_export_nie)
    } else {
        pluralStringResource(R.plurals.ue_export_alt, mehrzahlMenge(h.tage), h.tage)
    }
    Exportgrund.FUELLSTAND -> h.prozent?.let { stringResource(R.string.ue_export_voll, it) }
        ?: stringResource(R.string.ue_export_voll_unbekannt)
}

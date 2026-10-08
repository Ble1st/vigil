package de.ble1st.vigil.laufzeit

import android.util.Log
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.reaktion.Melder

/**
 * Übergangs-Melder **bis M4** (Kanäle, `VISIBILITY_PRIVATE`): schreibt nur ins Logcat, keine Benachrichtigung,
 * kein Kanal (Plan §6.4 Regel 3 bleibt unberührt). Das Protokoll hat jedes Ereignis und jeden Ausfall ohnehin.
 */
class LogMelder : Melder {
    override fun melden(ereignis: Ereignis, stufe: Meldestufe) {
        Log.w(TAG, "Meldung $stufe: ${ereignis.art} (${ereignis.quelle})")
    }

    override fun ausfall(befund: Waechterbefund) {
        Log.w(TAG, "Ausfall: ${befund.quelle}: ${befund.text}")
    }

    private companion object {
        const val TAG = "VigilMelder"
    }
}

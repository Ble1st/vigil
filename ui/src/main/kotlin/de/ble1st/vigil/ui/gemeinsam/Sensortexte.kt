package de.ble1st.vigil.ui.gemeinsam

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.waechter.Aufnahmequelle
import de.ble1st.vigil.kern.waechter.Sensor
import de.ble1st.vigil.ui.R

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0):** Anzeigetexte zu den Enums des Wächters – Etikett der Aufnahmequelle
 * (Nutzlast `aufnahmequelle`, Detailseite) und Name des Sensors. Deutsch wörtlich der Kern-Text
 * (`Aufnahmequelle.text`); vollständige `when` ohne `else` (eine neue Quelle bricht den Bau, bis sie Texte hat).
 */
object Sensortexte {
    @StringRes
    fun quelle(q: Aufnahmequelle): Int = when (q) {
        Aufnahmequelle.STANDARD -> R.string.ss_q_standard
        Aufnahmequelle.MIKROFON -> R.string.ss_q_mikrofon
        Aufnahmequelle.VIDEOAUFNAHME -> R.string.ss_q_videoaufnahme
        Aufnahmequelle.SPRACHERKENNUNG -> R.string.ss_q_spracherkennung
        Aufnahmequelle.SPRACHKOMMUNIKATION -> R.string.ss_q_sprachkommunikation
        Aufnahmequelle.UNBEARBEITET -> R.string.ss_q_unbearbeitet
        Aufnahmequelle.LIVEAUFNAHME -> R.string.ss_q_liveaufnahme
        Aufnahmequelle.ANRUFTON -> R.string.ss_q_anrufton
        Aufnahmequelle.ANDERE -> R.string.ss_q_andere
        Aufnahmequelle.RUECKKAMERA -> R.string.ss_q_rueckkamera
        Aufnahmequelle.FRONTKAMERA -> R.string.ss_q_frontkamera
        Aufnahmequelle.EXTERNE_KAMERA -> R.string.ss_q_externe_kamera
        Aufnahmequelle.KAMERA -> R.string.ss_q_kamera
    }

    @StringRes
    fun sensor(s: Sensor): Int = when (s) {
        Sensor.KAMERA -> R.string.w_ss_kamera
        Sensor.MIKROFON -> R.string.w_ss_mikrofon
    }
}

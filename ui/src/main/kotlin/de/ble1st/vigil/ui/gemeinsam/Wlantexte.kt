package de.ble1st.vigil.ui.gemeinsam

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.ui.R

/**
 * **F-WLAN-Wächter (1.1.0):** Anzeigetexte der Etiketten (Nutzlast `sicherheit`, `frueher`, `band`, `wlanstandard`,
 * `befund`, Zustandszeilen, Detailseite). Deutsch wörtlich der Kern-Text; vollständiges `when` ohne `else` (ein neuer
 * Wert bricht den Bau, bis er Texte hat). Fachbegriffe (WEP, WPA3-Personal …) lauten in beiden Sprachen gleich.
 */
object Wlantexte {
    @StringRes
    fun sicherheit(s: Wlansicherheit): Int = when (s) {
        Wlansicherheit.OFFEN -> R.string.wl_s_offen
        Wlansicherheit.WEP -> R.string.wl_s_wep
        Wlansicherheit.OWE -> R.string.wl_s_owe
        Wlansicherheit.PSK -> R.string.wl_s_psk
        Wlansicherheit.WAPI_PSK -> R.string.wl_s_wapi_psk
        Wlansicherheit.SAE -> R.string.wl_s_sae
        Wlansicherheit.EAP -> R.string.wl_s_eap
        Wlansicherheit.WAPI_CERT -> R.string.wl_s_wapi_cert
        Wlansicherheit.PASSPOINT -> R.string.wl_s_passpoint
        Wlansicherheit.DPP -> R.string.wl_s_dpp
        Wlansicherheit.EAP_WPA3 -> R.string.wl_s_eap_wpa3
        Wlansicherheit.EAP_192 -> R.string.wl_s_eap_192
        Wlansicherheit.UNBEKANNT -> R.string.wl_s_unbekannt
    }

    @StringRes
    fun band(b: Wlanband): Int = when (b) {
        Wlanband.GHZ_2 -> R.string.wl_b_2
        Wlanband.GHZ_5 -> R.string.wl_b_5
        Wlanband.GHZ_6 -> R.string.wl_b_6
        Wlanband.GHZ_60 -> R.string.wl_b_60
    }

    @StringRes
    fun standard(s: Wlanstandard): Int = when (s) {
        Wlanstandard.ALT -> R.string.wl_st_alt
        Wlanstandard.N -> R.string.wl_st_n
        Wlanstandard.AC -> R.string.wl_st_ac
        Wlanstandard.AX -> R.string.wl_st_ax
        Wlanstandard.AD -> R.string.wl_st_ad
        Wlanstandard.BE -> R.string.wl_st_be
    }

    @StringRes
    fun befund(b: Wlanbefund): Int = when (b) {
        Wlanbefund.ZWILLING -> R.string.wl_bf_zwilling
        Wlanbefund.HERABSTUFUNG -> R.string.wl_bf_herab
        Wlanbefund.KONFIGURATION -> R.string.wl_bf_konfig
    }
}

package de.ble1st.vigil.ui.nachweis

import androidx.annotation.StringRes
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.ui.R

/** Titel und „was tun“ eines Prüfcodes (Texte in `strings.xml`). */
data class Urteiltext(@param:StringRes val titel: Int, @param:StringRes val tun: Int)

/**
 * Je Prüfcode (19, Plan §4.2) ein verständlicher deutscher Text und was der Nutzer tun kann. Der `when` ist
 * vollständig ohne `else`: ein neuer Code bricht den Bau, bis er einen Text hat (Test „jeder Code hat einen Text“).
 */
object Urteiltexte {
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Code, bewusst ohne else (neuer Code ⇒ Baufehler)
    fun zu(code: Pruefcode): Urteiltext = when (code) {
        Pruefcode.L1_TRIO_KEINE_CODES -> t(R.string.urteil_l1_trio_keine_codes, R.string.tun_l1_trio_keine_codes)
        Pruefcode.L1_TRIO_EXPORT_ALT -> t(R.string.urteil_l1_trio_export_alt, R.string.tun_l1_trio_export_alt)
        Pruefcode.L1_TRIO_BESTAETIGEN -> t(R.string.urteil_l1_trio_bestaetigen, R.string.tun_l1_trio_bestaetigen)
        Pruefcode.L1_ADB_BESTAETIGEN -> t(R.string.urteil_l1_adb_bestaetigen, R.string.tun_l1_adb_bestaetigen)
        Pruefcode.L2A_PIN_SPEICHER -> t(R.string.urteil_l2a_pin_speicher, R.string.tun_l2a_pin_speicher)
        Pruefcode.L2B_ZU_WENIG_AUSSTIEGE -> t(R.string.urteil_l2b_ausstiege, R.string.tun_l2b_ausstiege)
        Pruefcode.L2C_NOTRUF_UNBESTAETIGT -> t(R.string.urteil_l2c_notruf, R.string.tun_l2c_notruf)
        Pruefcode.L2D_FREMD_APP -> t(R.string.urteil_l2d_fremd_app, R.string.tun_l2d_fremd_app)
        Pruefcode.L3_KRITISCHES_PAKET -> t(R.string.urteil_l3_paket, R.string.tun_l3_paket)
        Pruefcode.L4_IME_FEHLT -> t(R.string.urteil_l4_ime_fehlt, R.string.tun_l4_ime_fehlt)
        Pruefcode.L4_KEINE_SYSTEM_IME -> t(R.string.urteil_l4_keine_system_ime, R.string.tun_l4_keine_system_ime)
        Pruefcode.L5_KEIN_NETZWEG -> t(R.string.urteil_l5_netzweg, R.string.tun_l5_netzweg)
        Pruefcode.L6_KOMPLEXITAET -> t(R.string.urteil_l6_komplexitaet, R.string.tun_l6_komplexitaet)
        Pruefcode.L7_UPDATE_WEG -> t(R.string.urteil_l7_update_weg, R.string.tun_l7_update_weg)
        Pruefcode.L7_INSTALL_SPERRE -> t(R.string.urteil_l7_install_sperre, R.string.tun_l7_install_sperre)
        Pruefcode.L8_UHR -> t(R.string.urteil_l8_uhr, R.string.tun_l8_uhr)
        Pruefcode.L11_NOTFALL_OHNE_FREIGABE -> t(R.string.urteil_l11_notfall, R.string.tun_l11_notfall)
        Pruefcode.FAKTEN_UNLESBAR -> t(R.string.urteil_fakten_unlesbar, R.string.tun_fakten_unlesbar)
        Pruefcode.KACHEL_NUR_IN_APP -> t(R.string.urteil_kachel_nur_in_app, R.string.tun_kachel_nur_in_app)
    }

    private fun t(@StringRes titel: Int, @StringRes tun: Int) = Urteiltext(titel, tun)
}

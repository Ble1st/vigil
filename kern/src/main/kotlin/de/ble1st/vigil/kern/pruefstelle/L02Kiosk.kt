package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L2 Kiosk-Ausweg (Warden `l02_kiosk.rs`): (a) PIN gesetzt und PIN-Speicher lesbar, (b) mindestens zwei
 * prüfbare Ausstiege, (c) STRENG nur mit bestätigter Notruf-Prüfung, (d) keine fremde App (E-12: nur der
 * Vigil-Kiosk, L2D wird nur als Verweigerung erreicht). Dazu L1 über die Restriktionen, die der Kiosk setzt.
 */
internal object L02Kiosk {
    /** Mindestzahl prüfbarer Ausstiege für den Kiosk. */
    const val AUSSTIEGE_MIN: Int = 2

    fun scharf(s: Sammler, k: Anfrage.KioskScharf, f: Fakten, ausstiege: Int) {
        val vorher = f.katalogAktiv + f.kioskEigene
        L01Trio.pruefen(s, vorher, vorher + k.setzt, f, zielmenge = false)
        when {
            !f.pinGesetzt || f.pinSpeicherLesbar == false -> s.befund(Pruefcode.L2A_PIN_SPEICHER, Art.VERWEIGERN)
            f.pinSpeicherLesbar == null -> s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN)
        }
        if (ausstiege < AUSSTIEGE_MIN) s.befund(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Art.BESTAETIGEN)
        if (k.strenge == KioskStrenge.STRENG && !f.notrufBestaetigt) {
            s.befund(Pruefcode.L2C_NOTRUF_UNBESTAETIGT, Art.BESTAETIGEN)
        }
        if (k.fremdApp != null) s.befund(Pruefcode.L2D_FREMD_APP, Art.VERWEIGERN)
    }

    /** Wiederanheften nach dem Neustart: ohne Ausstieg oder mit Trio ohne Codes lösen (VERWEIGERN). */
    fun boot(s: Sammler, f: Fakten, ausstiege: Int) {
        if (ausstiege == 0) s.befund(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Art.VERWEIGERN)
        L01Trio.boot(s, f.katalogAktiv + f.kioskEigene, f)
    }
}

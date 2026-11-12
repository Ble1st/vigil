package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.Pruefcode

/**
 * L2 Kiosk-Ausweg (Warden `l02_kiosk.rs`): (a) PIN gesetzt und PIN-Speicher lesbar, (b) mindestens zwei
 * **Kiosk-Ausstiege** (K-01, [Pruefstelle.kioskAusstiege]: nur PIN und Wiederherstellungscode – Biometrie und
 * Displaysperre-Notweg verlässt der Kiosk-Pfad nicht, E-89), (c) STRENG nur mit bestätigter Notruf-Prüfung,
 * (d) keine fremde App (E-12: nur der Vigil-Kiosk, L2D wird nur als Verweigerung erreicht). Dazu L1 über die
 * Restriktionen, die der Kiosk setzt.
 */
internal object L02Kiosk {
    /** Mindestzahl der Kiosk-Ausstiege (PIN, Codes) für den Kiosk. */
    const val AUSSTIEGE_MIN: Int = 2

    fun scharf(s: Sammler, k: Anfrage.KioskScharf, f: Fakten, kioskAusstiege: Int) {
        val vorher = f.katalogAktiv + f.kioskEigene
        L01Trio.pruefen(s, vorher, vorher + k.setzt, f, zielmenge = false)
        // SA-12 (Sicherheitsaudit 11.11.2026, 1.1.16): steht das Trio schon, prüft L01Trio.pruefen den Rückweg „Codes“
        // nicht (es wird nicht vervollständigt). Ohne Codes löst aber der Boot-Notausstieg (E-06, [boot]) den Kiosk
        // nach jedem Neustart – wer das Gerät hält, beendet den Kiosk dann mit einem erzwungenen Neustart. Darum gilt
        // beim Einschalten dieselbe Regel wie beim Wiederanheften: Trio ohne Codes ⇒ verweigert (erst neue Codes).
        if (L01Trio.enthaeltTrio(vorher)) L01Trio.boot(s, vorher, f)
        when {
            !f.pinGesetzt || f.pinSpeicherLesbar == false -> s.befund(Pruefcode.L2A_PIN_SPEICHER, Art.VERWEIGERN)
            f.pinSpeicherLesbar == null -> s.befund(Pruefcode.FAKTEN_UNLESBAR, Art.VERWEIGERN)
        }
        if (kioskAusstiege < AUSSTIEGE_MIN) s.befund(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Art.BESTAETIGEN)
        if (k.strenge == KioskStrenge.STRENG && !f.notrufBestaetigt) {
            s.befund(Pruefcode.L2C_NOTRUF_UNBESTAETIGT, Art.BESTAETIGEN)
        }
        if (k.fremdApp != null) s.befund(Pruefcode.L2D_FREMD_APP, Art.VERWEIGERN)
    }

    /**
     * Wiederanheften nach dem Neustart: ohne Kiosk-Ausstieg (K-01: weder PIN noch Code – Biometrie und Displaysperre
     * reichen nicht) oder mit Trio ohne Codes lösen (VERWEIGERN, Boot-Notausstieg E-06).
     */
    fun boot(s: Sammler, f: Fakten, kioskAusstiege: Int) {
        if (kioskAusstiege == 0) s.befund(Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Art.VERWEIGERN)
        L01Trio.boot(s, f.katalogAktiv + f.kioskEigene, f)
    }
}

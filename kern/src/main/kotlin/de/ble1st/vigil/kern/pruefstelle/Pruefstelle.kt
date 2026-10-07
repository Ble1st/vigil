package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Pruefregel
import de.ble1st.vigil.kern.modell.Urteil

/**
 * Prüfstelle: Aussperr-Bewertung L1–L11 (Port von Warden `pruefstelle/`, Plan §4.2). Reine,
 * deterministische Funktion `Anfrage + Fakten → Urteil`, ohne Uhr, Zufall oder Gerät.
 *
 * Grundregeln (Warden `mod.rs`):
 * * **Lockerung** (nichts neu eingeschaltet, keine Löschaktion) ⇒ immer ERLAUBEN.
 * * **Unlesbarer Fakt** bei einer Verschärfung, den eine Regel braucht ⇒ VERWEIGERN `FAKTEN_UNLESBAR`.
 * * Ein Urteil ≠ ERLAUBEN nennt nur IDs aus [Relevanz.AUSSPERR_RELEVANT] (bzw. bei L3 Paketnamen).
 *
 * Aufgerufen wird sie zweimal: von der Oberfläche nur für Dialoge, entscheidend im Änderungspfad zum
 * Ausführungszeitpunkt mit frischen Fakten (Plan §2.6).
 */
object Pruefstelle {
    /** Alle Regeln; Konsist prüft später, dass jede einen erreichbaren Aufrufpfad hat (Plan §6.4 Regel 4). */
    val REGELN: List<Pruefregel> = Pruefregel.entries

    fun bewerten(anfrage: Anfrage, f: Fakten): Urteil {
        val ausstiege = ausstiege(f)
        val s = Sammler()
        when (anfrage) {
            is Anfrage.Einzeln -> aenderung(s, anfrage.aenderung, f, zielmenge = false, einzeln = true)
            is Anfrage.Profil -> aenderung(s, anfrage.aenderung, f, zielmenge = true, einzeln = false)
            is Anfrage.Reaktion -> aenderung(s, anfrage.aenderung, f, zielmenge = true, einzeln = false)
            is Anfrage.KioskScharf -> L02Kiosk.scharf(s, anfrage, f, ausstiege)
            Anfrage.KioskBoot -> L02Kiosk.boot(s, f, ausstiege)
            is Anfrage.PaketeSperren -> L03Pakete.pakete(s, anfrage, f)
        }
        // Reaktion und Kiosk-Boot haben keinen Dialog: BESTÄTIGEN gilt dort als VERWEIGERN.
        val ohneDialog = anfrage is Anfrage.Reaktion || anfrage == Anfrage.KioskBoot
        val ueberKachel = anfrage is Anfrage.KioskScharf && anfrage.ueberKachel
        return s.urteil(ausstiege, ohneDialog, ueberKachel)
    }

    /**
     * Zahl prüfbarer Ausstiege – PIN (gesetzt und Speicher lesbar), Codes ≥ 1, Class-3-Biometrie und, nur bei
     * beschädigtem PIN-Speicher ohne Biometrie, der Displaysperre-Notweg.
     */
    fun ausstiege(f: Fakten): Int {
        val pin = f.pinGesetzt && f.pinSpeicherLesbar == true
        val codes = (f.codesUebrig ?: 0) >= 1
        val bio = f.biometrieKlasse3 == true
        val notweg = f.pinSpeicherLesbar == false && !bio && f.displaysperre == true
        return listOf(pin, codes, bio, notweg).count { it }
    }

    /** `zielmenge`: Profil und Reaktion (L1-Trio, L5 prüfen die Zielmenge); `einzeln`: nur dort L7 mit Wort. */
    private fun aenderung(s: Sammler, a: Aenderung, f: Fakten, zielmenge: Boolean, einzeln: Boolean) {
        L09Loeschen.pruefen(s, a)
        val neu = a.neu
        if (neu.isEmpty()) return // reine Lockerung: kann nie aussperren
        val vorher = a.vorher + f.kioskEigene
        val nachher = a.nachher + f.kioskEigene
        L01Trio.pruefen(s, vorher, nachher, f, zielmenge)
        L01Adb.pruefen(s, neu, nachher)
        L03Pakete.richtlinie(s, neu, f)
        L04Eingabe.pruefen(s, neu, f)
        L05Netzweg.pruefen(s, neu, nachher, f, zielmenge)
        L06Komplexitaet.pruefen(s, neu, f)
        L07Update.pruefen(s, neu, vorher, nachher, einzeln)
        L08Uhr.pruefen(s, neu, nachher)
        L11Freigaben.pruefen(s, neu, f)
    }
}

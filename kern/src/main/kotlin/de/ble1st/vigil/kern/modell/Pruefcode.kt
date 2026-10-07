package de.ble1st.vigil.kern.modell

/**
 * Codes der Prüfstelle in fester Reihenfolge (Ausgabe sortiert danach; Reihenfolge wie Warden
 * `pruefstelle/urteil.rs` `ALLE_CODES`). **19 Codes** (Plan §4.2, E-22): 17 Regel-Codes, [KACHEL_NUR_IN_APP] und der
 * Grundregel-Code [FAKTEN_UNLESBAR] (§4.2 „unlesbarer Fakt bei Verschärfung ⇒ VERWEIGERN `FAKTEN_UNLESBAR`“).
 *
 * Nicht portiert (Plan §4.2): `L5_VPN_FEHLT`, `L5_VPN_OFFLINE`, `L10_ADB` (in Warden nie vergeben),
 * `KERN_NOTBETRIEB` (Kotlin-Notbetrieb entfällt mit dem Rust-Kern), `L9_LOESCHEN` (E-22: Vigil hat keine
 * Löschaktion und kein Modell dafür, E-8). Neue Codes nur mit Nutzerentscheidung.
 *
 * @property verlangtWort ein BESTÄTIGEN mit diesem Code verlangt das [BESTAETIGUNGSWORT].
 */
enum class Pruefcode(val verlangtWort: Boolean = false) {
    L1_TRIO_KEINE_CODES,
    L1_TRIO_EXPORT_ALT,
    L1_TRIO_BESTAETIGEN(verlangtWort = true),
    L1_ADB_BESTAETIGEN(verlangtWort = true),
    L2A_PIN_SPEICHER,
    L2B_ZU_WENIG_AUSSTIEGE,
    L2C_NOTRUF_UNBESTAETIGT,
    L2D_FREMD_APP,
    L3_KRITISCHES_PAKET,
    L4_IME_FEHLT,
    L4_KEINE_SYSTEM_IME,
    L5_KEIN_NETZWEG,
    L6_KOMPLEXITAET,
    L7_UPDATE_WEG,
    L7_INSTALL_SPERRE(verlangtWort = true),
    L8_UHR,
    L11_NOTFALL_OHNE_FREIGABE,
    FAKTEN_UNLESBAR,
    KACHEL_NUR_IN_APP,
}

/** Bestätigungswort für L1 (Trio, ADB) und die L7-Installationssperre (Warden `WORT`, Plan §4.5 „L1-Wort“). */
const val BESTAETIGUNGSWORT: String = "AUSSPERREN"

/**
 * Die Regeln der Prüfstelle (eine Datei je Regel in `pruefstelle/`) mit den Codes, die sie vergeben.
 * [Pruefcode.FAKTEN_UNLESBAR] vergeben mehrere Regeln, [Pruefcode.KACHEL_NUR_IN_APP] das Urteil bzw. der
 * Änderungspfad. L10 (Übertragungsfenster) war in Warden nie bewertet und entfällt, L9 (Löschen) entfällt mit E-22.
 */
enum class Pruefregel(vararg codes: Pruefcode) {
    L1_TRIO(Pruefcode.L1_TRIO_KEINE_CODES, Pruefcode.L1_TRIO_EXPORT_ALT, Pruefcode.L1_TRIO_BESTAETIGEN),
    L1_ADB(Pruefcode.L1_ADB_BESTAETIGEN),
    L2_KIOSK(
        Pruefcode.L2A_PIN_SPEICHER, Pruefcode.L2B_ZU_WENIG_AUSSTIEGE, Pruefcode.L2C_NOTRUF_UNBESTAETIGT,
        Pruefcode.L2D_FREMD_APP,
    ),
    L3_PAKETE(Pruefcode.L3_KRITISCHES_PAKET),
    L4_EINGABE(Pruefcode.L4_IME_FEHLT, Pruefcode.L4_KEINE_SYSTEM_IME),
    L5_NETZWEG(Pruefcode.L5_KEIN_NETZWEG),
    L6_KOMPLEXITAET(Pruefcode.L6_KOMPLEXITAET),
    L7_UPDATE(Pruefcode.L7_INSTALL_SPERRE, Pruefcode.L7_UPDATE_WEG),
    L8_UHR(Pruefcode.L8_UHR),
    L11_FREIGABEN(Pruefcode.L11_NOTFALL_OHNE_FREIGABE),
    ;

    val codes: Set<Pruefcode> = codes.toSet()
}

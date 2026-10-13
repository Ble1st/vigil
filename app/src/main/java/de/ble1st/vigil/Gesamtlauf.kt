package de.ble1st.vigil

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * **E-70 (M4-Dl.-2-Befund 3):** Nach dem Abschluss der Einführung und nach jedem ausgeführten Stufenwechsel läuft
 * sofort ein Wächter-Gesamtlauf – sonst bliebe z. B. `ADB_AN` (jetzt GEFAHR statt HINWEIS) bis zum nächsten Auslöser,
 * schlimmstenfalls 6 h, ungemeldet. [anstossen] reiht den Lauf auf dem Strang ein (`Dienste.gesamtlaufEinreihen`).
 */
class Gesamtlauf(
    private val anstossen: (anlass: String) -> Unit,
    /** M5: Termin-Selbstheilung der Automaten (Inaktivität, täglich) nach einem Richtlinien-Auftrag einreihen. */
    private val termine: () -> Unit = {},
) {
    /**
     * Nach einem Auftrag der Oberfläche: nur ein **ausgeführter** Stufenwechsel (`Auftrag.Wahl`) stößt den
     * Gesamtlauf an; jeder ausgeführte Richtlinien-Auftrag (Wahl, Einzeln) plant die Automaten-Termine sofort.
     */
    fun nachAuftrag(a: Auftrag, e: Ergebnis) {
        if (a is Auftrag.Wahl && e is Ergebnis.Ausgefuehrt) anstossen(STUFENWECHSEL)
        // BF-08: Zero-Trust einzeln eingeschaltet – die Grundlinie entsteht sofort, nicht erst durch das nächste
        // Paket-Signal (sonst wäre eine App, die unmittelbar danach kommt, still „bekannt“).
        if (e is Ergebnis.Ausgefuehrt && schaltetZeroTrustEin(a)) anstossen(ZERO_TRUST_AN)
        if ((a is Auftrag.Wahl || a is Auftrag.Einzeln) && e is Ergebnis.Ausgefuehrt) termine()
    }

    private fun schaltetZeroTrustEin(a: Auftrag): Boolean = a is Auftrag.Einzeln && a.an && a.id == ZERO_TRUST

    /** Nach „Einführung abschließen“: nur bei Erfolg. */
    fun nachAbschluss(ok: Boolean) {
        if (ok) anstossen(EINFUEHRUNG)
    }

    companion object {
        const val STUFENWECHSEL: String = "Stufenwechsel"
        const val ZERO_TRUST_AN: String = "Zero-Trust eingeschaltet"
        private val ZERO_TRUST = KatalogId("app_allowlist_suspension")
        const val EINFUEHRUNG: String = "Einführung abgeschlossen"
    }
}

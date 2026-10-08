package de.ble1st.vigil

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag

/**
 * **E-70 (M4-Dl.-2-Befund 3):** Nach dem Abschluss der Einführung und nach jedem ausgeführten Stufenwechsel läuft
 * sofort ein Wächter-Gesamtlauf – sonst bliebe z. B. `ADB_AN` (jetzt GEFAHR statt HINWEIS) bis zum nächsten Auslöser,
 * schlimmstenfalls 6 h, ungemeldet. [anstossen] reiht den Lauf auf dem Strang ein (`Dienste.gesamtlaufEinreihen`).
 */
class Gesamtlauf(private val anstossen: (anlass: String) -> Unit) {
    /** Nach einem Auftrag der Oberfläche: nur ein **ausgeführter** Stufenwechsel (`Auftrag.Wahl`) stößt an. */
    fun nachAuftrag(a: Auftrag, e: Ergebnis) {
        if (a is Auftrag.Wahl && e is Ergebnis.Ausgefuehrt) anstossen(STUFENWECHSEL)
    }

    /** Nach „Einführung abschließen“: nur bei Erfolg. */
    fun nachAbschluss(ok: Boolean) {
        if (ok) anstossen(EINFUEHRUNG)
    }

    companion object {
        const val STUFENWECHSEL: String = "Stufenwechsel"
        const val EINFUEHRUNG: String = "Einführung abgeschlossen"
    }
}

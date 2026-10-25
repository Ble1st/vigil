package de.ble1st.vigil

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter

/**
 * **B-1 (Feature-Test 1, 1.1.1): Nachlauf nach einem Richtlinien-Auftrag.** Die Detailseiten von WLAN-Wächter („Nur
 * gesicherte WLANs“, „Keine neuen WLANs“), Bildschirmübertragung („Bildschirmaufnahme sperren“) und
 * Netzprotokoll-Auswertung (Netzprotokoll) zeigen den Stand ihres letzten Laufs – ein geänderter Schalter blieb dort
 * bis „Jetzt prüfen“ alt. Nach einem ausgeführten Richtlinien-Auftrag, der eine dieser IDs betreffen kann
 * (Einzelschalter und Abgleich mit ihren IDs, eine Stufenwahl kann jede ändern), läuft der Wächter sofort nach – auf
 * dem Strang, nach dem Auftrag (`Aenderungen.nachRichtlinie`).
 */
internal object Richtliniennachlauf {
    /** N5 „Bildschirmaufnahme sperren“ (dieselbe ID wie `Dienste.BILDSCHIRMAUFNAHME_ID`). */
    private val BILDSCHIRMAUFNAHME_ID = KatalogId("screen_capture_disabled")

    /** Richtlinie → Wächter, der nach ihrer Änderung nachläuft. */
    val NACHLAUF: List<Pair<KatalogId, Waechter>> = listOf(
        WlanWaechter.MINDEST_ID to Waechter.WLAN_SICHERHEIT,
        WlanWaechter.KONFIG_ID to Waechter.WLAN_SICHERHEIT,
        BILDSCHIRMAUFNAHME_ID to Waechter.BILDSCHIRM_UEBERTRAGUNG,
        Netzdienst.NETZPROTOKOLL_ID to Waechter.NETZ_AUSWERTUNG,
    )

    /** Die Wächter, die nach [a] nachlaufen (je höchstens einmal, in Reihenfolge von [NACHLAUF]). */
    fun waechter(a: Auftrag): List<Waechter> {
        val ids = when (a) {
            is Auftrag.Einzeln -> setOf(a.id)
            is Auftrag.Abgleich -> a.ids
            else -> null
        }
        return NACHLAUF.filter { (id, _) -> ids == null || id in ids }.map { it.second }.distinct()
    }
}

/**
 * Nach jedem ausgeführten Richtlinien-Auftrag (auf dem Strang): die Termine heilen (M5-Gesamttest Befund 5/9) und die
 * Wächter aus [Richtliniennachlauf] nachlaufen lassen (B-1, 1.1.1).
 */
internal fun Dienste.richtlinieAusgefuehrt(a: Auftrag) {
    automatik.selbstheilung()
    Richtliniennachlauf.waechter(a).forEach { w -> runCatching { waechter.laufen(w) } }
}

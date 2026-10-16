package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Soll

/**
 * Befund des Soll-Abgleichs (Plan §5.1 #21).
 *
 * @property abweichend Soll-IDs, die das Gerät rückgelesen **nicht** an hat (auch ein fremder Wert, E-52) – nur sie
 *   werden repariert, und nur durch Einschalten.
 * @property unlesbar Soll-IDs, deren Rücklesen nichts liefert: **kein** Ereignis, nur Zustand (z. B. DHCP, E-42).
 * @property zuviel IDs außerhalb des Solls, die am Gerät an sind und keiner Vigil-Laufzeitwirkung gehören: nur
 *   melden (Zustand), nie lösen – Lösen wäre eine Lockerung, die niemand bestellt hat.
 */
data class Abgleichbefund(
    val abweichend: Set<KatalogId>,
    val unlesbar: Set<KatalogId>,
    val zuviel: Set<KatalogId>,
    /**
     * BF-01: Soll-IDs, die noch als „offen“ (nicht bestätigt) im Soll stehen, das Gerät aber inzwischen rückgelesen
     * an hat – der Änderungspfad bestätigt sie (`soll.offen` bereinigen), ohne etwas am Gerät zu ändern.
     */
    val offenBestaetigt: Set<KatalogId> = emptySet(),
) {
    /** Reparaturauftrag (Herkunft ABGLEICH, E-24) oder `null`, wenn nichts abweicht. */
    val auftrag: Auftrag.Abgleich? get() = if (abweichend.isEmpty()) null else Auftrag.Abgleich(abweichend)

    val ruhig: Boolean get() = abweichend.isEmpty() && unlesbar.isEmpty() && zuviel.isEmpty()
}

/**
 * **Soll-Abgleich als reiner Bewerter** (Plan §2.4 „Sonderbewerter“, §5.1 #21; Warden `DriftKern`): Soll gegen den
 * rückgelesenen Ist. Nicht unterstützte IDs (keine Maßnahme auf diesem Gerät) zählen nie. Eigene Laufzeitwirkungen
 * (Besitzlisten: Diebstahl-Sperre, USB-Auto-Sperre, Kiosk – Plan §2.6, Warden N-6) sind nie „zuviel“; vom Netzweg
 * **ausgesetzte** Soll-IDs (#40) sind nie „abweichend“ (sonst stellte der Abgleich die WLAN-Sperre ohne Netz wieder
 * her).
 *
 * Eigenschaft **PA1**: Der Auftrag enthält nur Soll-IDs, und der Änderungspfad plant daraus nie eine Lockerung.
 */
object SollAbgleich {
    /**
     * N-2 (Emulatortest Runde 3): Besitzlisten-Einträge in Katalog-IDs übersetzen. Eine Besitzliste führt die
     * Laufzeitziele so, wie der Pfad sie setzt – Katalog-IDs (`camera_dpm`, `usb_file_transfer`) **und** rohe
     * Restriktionsschlüssel (`no_change_wifi_state`, Diebstahl-Sperre mit Mobilfunkweg). Setzt auch eine
     * Katalog-Maßnahme diesen Schlüssel (`wifi_state` ⇒ `DISALLOW_CHANGE_WIFI_STATE`), liest sich die ID am Gerät
     * „an“; ohne Übersetzung meldete der Abgleich bei stehender Sperre „am Gerät an, nicht im Soll: wifi_state“.
     * Ein Eintrag, der weder Katalog-ID noch bekannter Schlüssel ist, fällt weg.
     */
    fun besitzIds(eintraege: Collection<String>, idFuerRestriktion: (String) -> KatalogId?): Set<KatalogId> =
        eintraege.flatMapTo(sortedSetOf()) { e ->
            listOfNotNull(runCatching { KatalogId(e) }.getOrNull(), runCatching { idFuerRestriktion(e) }.getOrNull())
        }

    fun bewerten(
        soll: Soll,
        ist: (KatalogId) -> Boolean?,
        unterstuetzt: Set<KatalogId>,
        eigeneLaufzeit: Set<KatalogId> = emptySet(),
        ausgesetzt: Set<KatalogId> = emptySet(),
    ): Abgleichbefund {
        // #40 Netzweg: ausgesetzte Soll-IDs (Wirkung ohne Mobilfunkweg aufgehoben) weder melden noch reparieren.
        val pruefbar = (soll.ids intersect unterstuetzt) - ausgesetzt
        val stand = pruefbar.associateWith(ist)
        return Abgleichbefund(
            abweichend = stand.filterValues { it == false }.keys.toSortedSet(),
            unlesbar = stand.filterValues { it == null }.keys.toSortedSet(),
            zuviel = (unterstuetzt - soll.ids - eigeneLaufzeit).filterTo(sortedSetOf()) { ist(it) == true },
            offenBestaetigt = stand.filter { (id, wert) -> wert == true && id in soll.offen }.keys.toSortedSet(),
        )
    }
}

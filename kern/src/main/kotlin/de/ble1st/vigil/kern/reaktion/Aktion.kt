package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * Aktionen der Reaktionstabelle (Plan §4.3, Warden `RuleEngine.ActionType` ohne `APPLY_PROFILE`, dafür
 * [STUFE_ANHEBEN]; Supervisor M1 Dl. 3: dazu [PAKETE_PAUSIEREN], [RECHTE_ENTZIEHEN]). **Jede Aktion verschärft
 * nur**; eine Lösch-Aktion gibt es nicht (E-8, E-22). Gespeichert wird der Name – nie umbenennen.
 */
enum class Aktion {
    /** Melden in der Stufe des Ereignisses; ein Hinweis steht nur im Protokoll und im Wochenbericht. */
    MELDEN,

    /** Sofort sperren (`lockNow`). */
    SPERREN,

    /** Neustart in den BFU-Zustand: nur AFU, höchstens 1× je 10 min, nie bei (möglichem) Anruf. */
    NEUSTART_BFU,

    /** Eine Katalog-ID einschalten – über den Änderungspfad mit Herkunft REAKTION. */
    RICHTLINIE_EIN,

    /** Stufe Alltag → Festung (nur additiv) – über den Änderungspfad mit Herkunft REAKTION. */
    STUFE_ANHEBEN,

    /** WLAN ausschalten (Laufzeitwirkung, ändert keinen Soll). */
    WLAN_AUS,

    /** Bluetooth ausschalten (Laufzeitwirkung, ändert keinen Soll). */
    BT_AUS,

    /** Vigil-Kiosk (streng) – nur bei SIM-Entnahme und Offline (E-12); Prüfstelle L2. */
    KIOSK_EIN,

    /** Das Paket des Ereignisses pausieren; Prüfstelle L3 (Notfall-, Telefon-, Vigil-Pakete nie). */
    PAKETE_PAUSIEREN,

    /** Dem Paket des Ereignisses gefährliche Rechte entziehen; Prüfstelle L3 wie beim Pausieren. */
    RECHTE_ENTZIEHEN,
}

/** Eine Reaktion: Aktion und – nur bei [Aktion.RICHTLINIE_EIN] – die Katalog-ID. */
data class Reaktion(val aktion: Aktion, val id: KatalogId? = null) {
    init {
        require((aktion == Aktion.RICHTLINIE_EIN) == (id != null)) { "ID genau bei RICHTLINIE_EIN" }
        require(id == null || id in Katalog.ids) { "unbekannte Katalog-ID: $id" }
    }

    override fun toString(): String = if (id == null) aktion.name else "${aktion.name}($id)"
}

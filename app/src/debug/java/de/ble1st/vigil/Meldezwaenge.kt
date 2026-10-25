package de.ble1st.vigil

import de.ble1st.vigil.laufzeit.melder.Meldezwang

/**
 * **Nur Debug-Build – I-3c (Feature-Test 2, 1.1.2): das vorgetäuschte Hindernis des Melders.** Am Emulator legt der
 * Device Owner `POST_NOTIFICATIONS` fest (`POLICY_FIXED`), Kanal und App-Benachrichtigungen lassen sich nicht
 * ausschalten. Der Debug-Befehl `mitteilungen_test … --es zwinge kanal_stumm|app_aus|grenze|aus [--es kanal
 * gefahr|warnungen]` (`debug/MelderDebugBefehle`) setzt hier ein [Meldezwang]; der Melder (`Dienste.melder`) fragt
 * [aktuell] vor jedem Posten und in den Proben (`bereit`, `kanalproblem`). Nur im Speicher – ein Prozess-Neustart hebt
 * es auf. Der Release hat dieselbe Quelle ohne Schalter (`src/release`, immer `null`).
 */
object Meldezwaenge {
    @Volatile
    var jetzt: Meldezwang? = null

    fun aktuell(): Meldezwang? = jetzt
}

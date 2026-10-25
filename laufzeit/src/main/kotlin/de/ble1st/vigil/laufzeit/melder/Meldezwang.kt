package de.ble1st.vigil.laufzeit.melder

import de.ble1st.vigil.kern.ereignis.Meldekanal

/**
 * **I-3c (Feature-Test 2, 1.1.2): ein Grund, aus dem Android eine Mitteilung nicht zeigen würde** – dieselben drei, die
 * der Melder auch echt erkennt: Benachrichtigungen der App aus (bzw. Recht fehlt), Kanal stummgeschaltet, Grenze der
 * Mitteilungen erreicht. [befehl] ist der Wert des Debug-Befehls (`mitteilungen_test … --es zwinge <befehl>`).
 */
enum class Meldehindernis(val befehl: String) {
    APP_AUS("app_aus"),
    KANAL_STUMM("kanal_stumm"),
    GRENZE("grenze"),
    ;

    companion object {
        fun zu(befehl: String?): Meldehindernis? = entries.firstOrNull { it.befehl == befehl }
    }
}

/**
 * **I-3c (Feature-Test 2, 1.1.2): ein vorgetäuschtes Hindernis für den Emulatortest.** Am Emulator legt der Device
 * Owner `POST_NOTIFICATIONS` fest (`POLICY_FIXED`): weder ein Kanal noch die Benachrichtigungen der App lassen sich
 * dort ausschalten, die ehrlichen Ausgänge „Mitteilung nicht angezeigt: …“ und der Ausfall „Benachrichtigungen“ waren
 * nicht auslösbar. Der Melder fragt deshalb eine Quelle ([Melder] `zwang`), die **nur der Debug-Bau** füllen kann
 * (`:app` `src/debug/…/Meldezwaenge`, Befehl `mitteilungen_test … --es zwinge kanal_stumm|app_aus|grenze|aus`); der
 * Release liefert immer `null` (`src/release`, kein Schalter). Der Melder behandelt ein vorgetäuschtes Hindernis genau
 * wie ein echtes – derselbe Pfad über `Melder`/`Meldungsport`, dieselben Gründe und Ausfälle.
 *
 * @property kanal bei [Meldehindernis.KANAL_STUMM] der stummgeschaltete Kanal (Standard `warnungen`).
 */
data class Meldezwang(val hindernis: Meldehindernis, val kanal: Meldekanal = Meldekanal.WARNUNGEN)

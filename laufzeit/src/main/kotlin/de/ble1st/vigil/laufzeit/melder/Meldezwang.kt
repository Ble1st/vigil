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
 * **K-2 (Feature-Test 3, 1.1.3):** mehrere Hindernisse zugleich ([hindernisse], Debug
 * `--es zwinge kanal_stumm,app_aus`) und mehrere stumme Kanäle ([stumm], Debug `--es kanal gefahr,warnungen`) – so ist
 * auch „Gefahr und Warnungen stumm“ am Emulator prüfbar.
 *
 * @property stumm bei [Meldehindernis.KANAL_STUMM] die stummgeschalteten Kanäle (Standard `warnungen`).
 */
data class Meldezwang(
    val hindernisse: Set<Meldehindernis>,
    val stumm: Set<Meldekanal> = setOf(Meldekanal.WARNUNGEN),
) {
    /** Ein Hindernis (wie bis 1.1.2); [kanal] = der stumme Kanal bei [Meldehindernis.KANAL_STUMM]. */
    constructor(hindernis: Meldehindernis, kanal: Meldekanal = Meldekanal.WARNUNGEN) :
        this(setOf(hindernis), setOf(kanal))

    fun hat(h: Meldehindernis): Boolean = h in hindernisse

    /** Ist der Kanal [k] vorgetäuscht stumm? */
    fun stumm(k: Meldekanal): Boolean = Meldehindernis.KANAL_STUMM in hindernisse && k in stumm

    /** Debug (`mitteilungen_lesen`): „kanal_stumm/gefahr,warnungen“, „app_aus“ … */
    val kurz: String
        get() = hindernisse.sorted().joinToString(",") { it.befehl } +
            if (Meldehindernis.KANAL_STUMM in hindernisse) "/" + stumm.sorted().joinToString(",") { it.id } else ""

    override fun toString(): String = "Meldezwang($kurz)"
}

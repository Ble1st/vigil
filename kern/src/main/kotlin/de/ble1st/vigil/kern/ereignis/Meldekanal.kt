package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.waechter.Waechter

/**
 * Die **drei Benachrichtigungskanäle** von Vigil (E-59, Plan §6.4 Regel 3) – genau diese, ein vierter nur nach E-4.
 * [id] ist die Kanal-ID am Gerät (nie umbenennen: Nutzereinstellungen hängen daran).
 *
 * **K-3 (Feature-Test 3, 1.1.3):** [anzeigename] ist der deutsche Name, unter dem Android den Kanal in den
 * App-Einstellungen zeigt (wörtlich die deutsche Ressource `kanal_*` in `:laufzeit`, `MeldungsspracheTest`). Kern-Texte
 * nennen den Kanal nur noch so („Kanal „Warnungen“ stummgeschaltet“), nie mit der ID; die Oberfläche übersetzt den
 * Namen wie Android („Warnings“) und schreibt ältere Zeilen mit der ID um (`Kernaltform`).
 */
enum class Meldekanal(val id: String, val anzeigename: String) {
    /** Hohe Wichtigkeit, Ton; auf dem Sperrbildschirm nur der Titel. */
    GEFAHR("gefahr", "Gefahr"),

    /** Standard-Wichtigkeit: Warnungen und Ausfälle. */
    WARNUNGEN("warnungen", "Warnungen"),

    /** Niedrige Wichtigkeit: Wochenbericht, Export-Erinnerung (M6). */
    BERICHT("bericht", "Bericht"),
    ;

    /** K-3: „Kanal „Warnungen““ – so steht der Kanal in Kern-Texten (Ausfall, Ausgang, Probe). */
    val inText: String get() = "Kanal „$anzeigename“"

    companion object {
        /** Stufe → Kanal: GEFAHR → `gefahr`, WARNUNG → `warnungen`, **HINWEIS → keiner** (nur Protokoll). */
        fun fuer(stufe: Meldestufe): Meldekanal? = when (stufe) {
            Meldestufe.GEFAHR -> GEFAHR
            Meldestufe.WARNUNG -> WARNUNGEN
            Meldestufe.HINWEIS -> null
        }

        /** Ein Wächter-Ausfall ist eine Warnung (Plan §3.2: Ausfall in Warnfarbe). */
        val AUSFALL: Meldekanal = WARNUNGEN

        /**
         * **Stumme Arten** (#43): `NOTFALL_PIN` erzeugt **nie** eine Benachrichtigung – wer die Notfall-PIN erzwungen
         * hat, darf nichts sehen. Protokollzeile ja (Pipeline), Meldung nein, auch nicht als GEFAHR.
         */
        val STUMM: Set<Ereignisart> = setOf(Ereignisart.NOTFALL_PIN)

        /** Kanal eines Ereignisses: wie [fuer], aber [STUMM]e Arten nie (Melder, Konsist „Melder stumm“). */
        fun fuerEreignis(art: Ereignisart, stufe: Meldestufe): Meldekanal? = if (art in STUMM) null else fuer(stufe)
    }
}

/**
 * Wohin das Antippen einer Benachrichtigung führt (Route in `:ui`, Intent-Extra [EXTRA]): `Meldungen` oder
 * `Waechter/{id}`. Als Text, damit `:laufzeit` (setzt) und `:ui` (navigiert) sich nicht kennen müssen.
 */
object Meldeziel {
    const val EXTRA: String = "de.ble1st.vigil.extra.ZIEL"
    const val MELDUNGEN: String = "Meldungen"

    /** Seite „Apps“ (pausierte neue Apps freigeben, entzogene Rechte; Seite in Dl. 4). */
    const val APPS: String = "Apps"

    /** Seite „Export“ (Export-Erinnerung #55, M6 Dl. 2). */
    const val EXPORT: String = "Export"

    /** Seite „Wochenbericht“ (#54, M6 Dl. 3). */
    const val WOCHENBERICHT: String = "Wochenbericht"

    /** Seite „Update“ (Selbstupdate-Ergebnis #63, M7). */
    const val UPDATE: String = "Update"

    /** Seite „Info“ (Selbstprüfung #59, Prozessenden #60, M7). */
    const val INFO: String = "Info"

    /** Seite „Leihnutzer“ (Schnelleinstellungs-Kachel „Leihnutzer“ öffnet sie; Start dort mit PIN). */
    const val LEIHNUTZER: String = "Leihnutzer"
    private const val WAECHTER = "Waechter/"

    fun waechter(id: String): String = WAECHTER + id

    /** `Waechter/{id}` → id, sonst `null`; S-05: nur eine bekannte Wächter-Kennung ([Waechter.entries]) zählt. */
    fun waechterId(ziel: String): String? =
        ziel.removePrefix(WAECHTER).takeIf { ziel.startsWith(WAECHTER) && Waechter.entries.any { w -> w.name == it } }
}

/**
 * Eine **Mitteilung ohne Ereignisart** (M4 Dl. 3): was eine Reaktion eines Wächters bewirkt hat – „Neue App
 * pausiert“ (Zero-Trust #12), „Rechte entzogen“ (#15). Das Ereignis dazu ist die App-Prüfung; die Mitteilung sagt
 * nur, was Vigil getan hat, und bietet einen Weg zurück an ([aktion] öffnet [ziel]). Kanal nach [stufe], HINWEIS
 * postet nie (E-59).
 *
 * @property schluessel Sache der Mitteilung (gleiche Sache ersetzt die alte Benachrichtigung).
 * @property text Klartext mit App-Namen, ohne Paketnamen; [detail] mit Rohkennungen.
 */
data class Mitteilung(
    val stufe: Meldestufe,
    val schluessel: String,
    val titel: String,
    val text: String,
    val detail: String? = null,
    val ziel: String = Meldeziel.MELDUNGEN,
    val aktion: String? = null,
) {
    /** Langtext der Benachrichtigung. */
    val lang: String get() = listOfNotNull(text, detail?.let { "Detail: $it" }).joinToString("\n")
}

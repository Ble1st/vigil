package de.ble1st.vigil.kern.ereignis

/**
 * Die **drei Benachrichtigungskanäle** von Vigil (E-59, Plan §6.4 Regel 3) – genau diese, ein vierter nur nach E-4.
 * [id] ist die Kanal-ID am Gerät (nie umbenennen: Nutzereinstellungen hängen daran).
 */
enum class Meldekanal(val id: String) {
    /** Hohe Wichtigkeit, Ton; auf dem Sperrbildschirm nur der Titel. */
    GEFAHR("gefahr"),

    /** Standard-Wichtigkeit: Warnungen und Ausfälle. */
    WARNUNGEN("warnungen"),

    /** Niedrige Wichtigkeit: Wochenbericht, Export-Erinnerung (M6). */
    BERICHT("bericht"),
    ;

    companion object {
        /** Stufe → Kanal: GEFAHR → `gefahr`, WARNUNG → `warnungen`, **HINWEIS → keiner** (nur Protokoll). */
        fun fuer(stufe: Meldestufe): Meldekanal? = when (stufe) {
            Meldestufe.GEFAHR -> GEFAHR
            Meldestufe.WARNUNG -> WARNUNGEN
            Meldestufe.HINWEIS -> null
        }

        /** Ein Wächter-Ausfall ist eine Warnung (Plan §3.2: Ausfall in Warnfarbe). */
        val AUSFALL: Meldekanal = WARNUNGEN
    }
}

/**
 * Wohin das Antippen einer Benachrichtigung führt (Route in `:ui`, Intent-Extra [EXTRA]): `Meldungen` oder
 * `Waechter/{id}`. Als Text, damit `:laufzeit` (setzt) und `:ui` (navigiert) sich nicht kennen müssen.
 */
object Meldeziel {
    const val EXTRA: String = "de.ble1st.vigil.extra.ZIEL"
    const val MELDUNGEN: String = "Meldungen"
    private const val WAECHTER = "Waechter/"

    fun waechter(id: String): String = WAECHTER + id

    /** `Waechter/{id}` → id, sonst `null`. */
    fun waechterId(ziel: String): String? =
        ziel.removePrefix(WAECHTER).takeIf { ziel.startsWith(WAECHTER) && it.isNotEmpty() }
}

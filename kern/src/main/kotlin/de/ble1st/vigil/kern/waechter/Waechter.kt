package de.ble1st.vigil.kern.waechter

/**
 * Die Wächter und Abläufe, deren Gesundheit Vigil führt (Plan §5.1 #23, Warden `data/GuardHealth.kt` `enum Guard`).
 * Gespeichert wird der Name: nie umbenennen, nur anhängen. Die Wächter K-B (#1–#20) kommen in M4 Dl. 2/3 dazu, die
 * Automaten in M5. [titel] ist der Anzeigename (Quelle in Protokoll und Meldung).
 */
enum class Waechter(val titel: String) {
    /** Soll-Abgleich (#21) im 6-h-Takt und beim Boot. */
    SOLL_ABGLEICH("Soll-Abgleich"),

    /** Kettenprüfung des Protokolls (#22) im 6-h-Takt; gleiche Quelle wie `:daten/DatenStart`. */
    PROTOKOLLKETTE("Protokollkette"),

    /** Boot-Abgleich (#49): ein Ausfall nennt den gescheiterten Schritt. */
    BOOT_ABGLEICH("Boot-Abgleich"),

    /** Benachrichtigungen (Melder, E-59): Posten gescheitert oder nicht erlaubt. */
    MELDER("Benachrichtigungen"),
}

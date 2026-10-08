package de.ble1st.vigil.kern.waechter

/**
 * Die Wächter und Abläufe, deren Gesundheit Vigil führt (Plan §5.1 #23, Warden `data/GuardHealth.kt` `enum Guard`).
 * Gespeichert wird der Name: nie umbenennen, nur anhängen. Die Wächter K-B #1–#11 seit M4 Dl. 2, #12–#20 folgen
 * in Dl. 3, die Automaten in M5. [titel] ist der Anzeigename (Quelle in Protokoll und Meldung).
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

    /** #1 Bedienungshilfen einer Dritt-App (`BEDIENUNGSHILFE_NEU`). */
    BEDIENUNGSHILFEN("Bedienungshilfen"),

    /** #2 Benachrichtigungszugriff (`ZUGRIFF_NEU`). */
    BENACHRICHTIGUNGSZUGRIFF("Benachrichtigungszugriff"),

    /** #3 Geräteadministratoren außer Vigil (`GERAETEADMIN_NEU`). */
    GERAETEADMINS("Geräteadministratoren"),

    /** #4 Autofill-Dienst (`AUTOFILL_NEU`). */
    AUTOFILL("Autofill-Dienst"),

    /** #5 Overlay-Recht „Über anderen Apps einblenden“ (`OVERLAY_NEU`, E-21). */
    OVERLAY("Overlay-Recht"),

    /** #6 Install-Erlaubnis „Unbekannte Apps installieren“ (`APP_AUFFAELLIG`, E-21; Grundlage App-Prüfung Dl. 3). */
    INSTALL_ERLAUBNIS("Install-Erlaubnis"),

    /** #7 USB-Debugging und Entwickleroptionen (`ADB_AN`). */
    ADB("USB-Debugging"),

    /** #8 Nutzer-Zertifikate (CA) (`NUTZER_CA_NEU`). */
    NUTZER_CA("Nutzer-Zertifikate"),

    /** #9/#10 Sicherheitsprotokoll (`SICHERHEITSPROTOKOLL`, Tag → Stufe-Tabelle). */
    SICHERHEITSPROTOKOLL("Sicherheitsprotokoll"),

    /** #11 Standard-Apps SMS/Telefon/Browser/Assistent/Startbildschirm (`STANDARD_APP_GEAENDERT`). */
    STANDARD_APPS("Standard-Apps"),
}

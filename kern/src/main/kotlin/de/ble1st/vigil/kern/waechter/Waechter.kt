package de.ble1st.vigil.kern.waechter

/**
 * Die Wächter und Abläufe, deren Gesundheit Vigil führt (Plan §5.1 #23, Warden `data/GuardHealth.kt` `enum Guard`).
 * Gespeichert wird der Name: nie umbenennen, nur anhängen. Die Wächter K-B #1–#11 seit M4 Dl. 2, #12–#20 seit
 * Dl. 3, die Automaten in M5. [titel] ist der Anzeigename (Quelle in Protokoll und Meldung).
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

    /** #12 Zero-Trust: neue Apps pausieren (`app_allowlist_suspension`, Reaktion über den Änderungspfad). */
    ZERO_TRUST("Zero-Trust"),

    /** #13/#14 App-Prüfung: Quelle, Startsymbol, Sonderrechte, neue Rechte nach Update (`APP_AUFFAELLIG`). */
    APP_PRUEFUNG("App-Prüfung"),

    /** #15 Berechtigungs-Wächter: verdächtigen Apps gefährliche Rechte entziehen (`permission_guard`). */
    BERECHTIGUNGEN("Berechtigungs-Wächter"),

    /** #16 Auto-Revoke der Systemfunktion – nur Zustand (E-17). */
    AUTO_REVOKE("Rechte ungenutzter Apps"),

    /** #17 Kennungen: Gerätename, Bluetooth, Privates DNS, Captive Portal (`KENNUNG_GEAENDERT`). */
    KENNUNGEN("Kennungen"),

    /** #18 Konten (`KONTO_GEAENDERT`). */
    KONTEN("Konten"),

    /** #19 Wechseldatenträger (`DATENTRAEGER_EIN`/`DATENTRAEGER_AUS`). */
    DATENTRAEGER("Datenträger"),

    /** #20 Uhr und Hochwassermarke (`UHR_VERSTELLT`). */
    UHR("Uhr"),

    // Automaten (M5 Dl. 1, `kern/automatik`): Namen gleich `Automat`.

    /** #25 USB-Auto-Sperre (`usb_autolock_on_screen_off`). */
    USB_AUTOSPERRE("USB-Auto-Sperre"),

    /** #26/#27 USB-Wächter mit Zubehör-Liste (`USB_BEI_SPERRE`). */
    USB_FORENSIK("USB-Wächter"),

    /** #29 Diebstahl-Sperre (`lockscreen_lockdown`). */
    DIEBSTAHL_SPERRE("Diebstahl-Sperre"),

    /** #30 Inaktivitäts-Neustart (`inactivity_reboot`). */
    INAKTIVITAET("Inaktivitäts-Neustart"),

    /** #31 Täglicher Neustart (`daily_reboot`). */
    TAEGLICHER_NEUSTART("Täglicher Neustart"),

    /** #50 Termin-Selbstheilung der Alarme. */
    TERMINE("Termine"),

    // Gerät in fremder Hand (M5 Dl. 2, `kern/waechter/Fremdhand`, `Bootspur`).

    /** #32 Fehlversuchs-Schutz (`FEHLVERSUCH`, `FEHLVERSUCHE_SCHWELLE`). */
    FEHLVERSUCHE("Fehlversuchs-Schutz"),

    /** #33 Displaysperre (`DISPLAYSPERRE_SCHWAECHER`). */
    DISPLAYSPERRE("Displaysperre"),

    /** #34 Biometrie-Kanarienvogel (`BIOMETRIE_NEU`). */
    BIOMETRIE("Biometrie"),

    /** #35–#37 Boot-Spur: abgesicherter Start, unerwarteter Neustart (`ABGESICHERTER_START`, `UNERWARTETER_…`). */
    BOOT_SPUR("Boot-Spur"),

    // Netz-Automaten (M5 Dl. 3, `kern/automatik/Netzautomaten`): Namen gleich `Automat`.

    /** #38 SIM-Notschalter (`SIM_ENTNOMMEN_GESPERRT`, Alarm `SIM_FRIST`). */
    SIM_NOTSCHALTER("SIM-Notschalter"),

    /** #39 Offline-Wächter (`OFFLINE_SEIT`). */
    OFFLINE("Offline-Wächter"),

    /** #40 Netzweg: WLAN-Schalter-Sperre nie ohne Mobilfunk-Datenweg. */
    NETZWEG("Netzweg"),

    /** #41 Funk-Auto-Aus (Alarm `FUNK_AUS`). */
    FUNK_AUS("Funk-Auto-Aus"),

    /**
     * #46–#48 Vigil-Kiosk (M6, Warden `Guard.SENTINEL`): Austritt ohne Nachweis, #47 Wachhund (3 Prozessstarts in
     * 60 s bei aktivem Kiosk), Fortsetzen nach dem Neustart.
     */
    KIOSK("Kiosk"),

    /**
     * #67 Ausweg-Bewerter (M6 Dl. 3, Warden `Guard.EXIT_HEALTH`): prüfbare Auswege wie L2, Protokoll schreibbar (E-29),
     * Protokollschlüssel (E-38), Keystore-Stufe (E-45) – ein **Zustand** („rot“), nie ein Ausfall.
     */
    AUSWEGE("Auswege und Schlüssel"),

    /**
     * #63 Selbstupdate (M7, Warden `Guard.SELF_UPDATE`): Ergebnis der letzten Installations-Session – Erfolg ⇒ grün,
     * Fehlschlag ⇒ Ausfall (Mitteilung WARNUNG über die Gesundheit).
     */
    SELBSTUPDATE("Selbstupdate"),

    /**
     * #68 Private DNS (Prüfmechanismus für `private_dns_enforced`): strengen Anbieter nach dem Setzen auf
     * Netz-Gesundheit beobachten (`NET_CAPABILITY_VALIDATED`); bei dauerhaftem Ausfall automatisch auf den
     * vorherigen Modus zurücksetzen, damit ein falscher Anbieter das Netz nicht sperrt. Nach Gnadenfrist und im
     * 6-h-Takt.
     */
    DNS_GESUNDHEIT("Private DNS"),

    /**
     * F3 Sicherheitspatch (`Build.VERSION.SECURITY_PATCH`): Alter gegen feste Schwelle (HINWEIS/WARNUNG, die Uhr ist
     * nicht vertrauenswürdig), Update und Zurücksetzen des Patchstands (Rollback ist verdächtig); nicht lesbar ⇒
     * Ausfall.
     */
    PATCHSTAND("Sicherheitspatch"),

    /**
     * N12 Boot-Integrität (TOFU wie GrapheneOS Auditor): je Lauf frische Key-Attestierung, `RootOfTrust` und
     * Patchlevel gegen die beim ersten Lauf gespeicherte Grundlinie (`waechter/bootgrundlinie.json`).
     * Schlüsselwechsel, entsperrter Bootloader oder nicht verifizierter Boot ⇒ GEFAHR; Patchlevel-Rückgang oder
     * Boot-Hash-Wechsel ohne Update ⇒ WARNUNG; nicht attestierbar ⇒ Ausfall.
     */
    BOOT_INTEGRITAET("Boot-Integrität"),

    /**
     * Installer-Herkunft je Nutzer-App (16.10.2026): Installer gegen eine feste Positivliste (F-Droid, Droid-ify,
     * Neo Store, Obtainium, Aurora, Play, Vigil) – fremde Herkunft ⇒ HINWEIS; Grundlinie je Paket beim ersten Sehen,
     * gewechselter Installer ⇒ WARNUNG (Lieferkette). „Als bekannt bestätigen“ je App mit PIN (`INSTALLER_AUFFAELLIG`).
     */
    INSTALLER_HERKUNFT("Installer-Herkunft"),

    /**
     * Bluetooth-Kopplung (16.10.2026): Grundlinie der gekoppelten Geräte (nur gekürzte Prüfwerte, nie MAC/Name);
     * neu gekoppelt ⇒ WARNUNG, entkoppelt ⇒ HINWEIS (`BLUETOOTH_KOPPLUNG`). Sofort über `BOND_STATE_CHANGED`, dazu 6 h.
     */
    BLUETOOTH_KOPPLUNG("Bluetooth-Kopplung"),

    /**
     * Tracker-Scan (16.10.2026): Typ-Deskriptoren der DEX-Dateien jeder Nutzer-App gegen eine mitgelieferte
     * Signaturliste (offline, kein Import, E-7); Ergebnis je Paket zwischengespeichert, neue Tracker nach einem
     * Update ⇒ HINWEIS (`TRACKER_NEU`). Zu große oder unlesbare Apps stehen sichtbar als „nicht geprüft“.
     */
    TRACKER_SCAN("Tracker-Scan"),

    /**
     * **F-Rufumleitung (1.1.0):** Umleitungs-Indikator je SIM-Abo
     * (`TelephonyCallback.CallForwardingIndicatorListener`, Dual-SIM/eSIM) gegen eine TOFU-Grundlinie – an ⇒
     * WARNUNG/GEFAHR (`RUFUMLEITUNG_AN`), aus ⇒ HINWEIS (`RUFUMLEITUNG_AUS`). Sofort über den Rückruf, dazu
     * Dienststart und 6 h; Recht `READ_PHONE_STATE` (selbst gewährt).
     */
    RUFUMLEITUNG("Rufumleitung"),

    /**
     * **F-Eingriffswerkzeuge (1.1.0):** Werkzeuge, mit denen das System **nach** dem Start verändert wird – Root- und
     * Hooking-Verwaltungen (feste Paketliste), Xposed-/LSPosed-Module (Manifest-Metadaten, `META-INF/xposed/`),
     * Frida-Gadget und LSPatch in APKs (Einträge des Zip-Verzeichnisses) ⇒ GEFAHR (`EINGRIFFSWERKZEUG`); Test-Schlüssel
     * und Entwicklerbau des Systems ⇒ WARNUNG (`EINGRIFF_INDIZ`). Ergänzt die Boot-Integrität (Startkette) um die
     * Laufzeit-Seite; kein Netz, keine Root-Befehle. TOFU-Grundlinie, Vertrauen je App mit PIN.
     */
    EINGRIFFSWERKZEUGE("Eingriffswerkzeuge"),

    /**
     * **F-Kamera/Mikrofon bei Sperre (1.1.0):** eine fremde App benutzt Kamera oder Mikrofon, während das Gerät
     * gesperrt ist (`CameraManager.AvailabilityCallback`, `AudioManager.AudioRecordingCallback` in
     * `:laufzeit/Sensorwache`, nur Rückrufe) – Kamera bei ausgeschaltetem Bildschirm ⇒ GEFAHR (`KAMERA_BEI_SPERRE`),
     * Mikrofon ab 15 s ⇒ WARNUNG, ab 2 min ⇒ GEFAHR (`MIKROFON_BEI_SPERRE`); Bildschirm an ⇒ HINWEIS, Anruf ⇒ keine
     * Mikrofon-Meldung, stummgeschaltet ⇒ eine Stufe milder. Höchstens eine Meldung je Sensor und Sperrphase (eine
     * Steigerung darf nachmelden). Die App ist nicht erkennbar.
     */
    SENSOR_BEI_SPERRE("Kamera/Mikrofon bei Sperre"),

    /**
     * **F-Bildschirmübertragung (1.1.0):** der Bildschirminhalt geht (oder kann gehen) an ein anderes Ziel – externer
     * Bildschirm (HDMI/USB-C), Übertragung (Miracast), öffentliches virtuelles Display, simuliertes Display
     * (Entwickleroption) oder eine Bildschirmaufnahme mit Vigil im Bild (`DisplayManager.DisplayListener`,
     * `WindowManager.addScreenRecordingCallback` in `:laufzeit/Displaywache`, nur Rückrufe) –
     * `BILDSCHIRM_UEBERTRAGUNG`: gesperrt WARNUNG, gesperrt und Bildschirm aus oder ohne sichere Ausgabe GEFAHR,
     * entsperrt HINWEIS; N5 wirksam eine Stufe milder. Höchstens eine Meldung je Ziel und Sperrphase; Vertrauen je
     * Display mit PIN.
     */
    BILDSCHIRM_UEBERTRAGUNG("Bildschirmübertragung"),

    /**
     * **F-WLAN-Wächter (1.1.0):** Verbindungen mit offenen, WEP- und OWE-Netzen (`NetworkCallback` auf `TRANSPORT_WIFI`
     * in `:laufzeit/Wlanwache`, nur Felder ohne Standortrecht) – `WLAN_UNSICHER`: offen bei gesperrtem Gerät oder
     * unbekannter Lage WARNUNG, entsperrt HINWEIS, WEP WARNUNG, OWE HINWEIS, `wifi_min_security` wirksam und doch offen
     * GEFAHR; mit lesbarem Netznamen (nur mit Standortrecht – offene Nutzerentscheidung) zusätzlich `WLAN_ZWILLING`
     * (gleicher Name zuvor gesichert ⇒ GEFAHR, Herabstufung ⇒ WARNUNG) und Vertrauen je Netz mit PIN. Höchstens eine
     * Meldung je Verbindung und je Netz bzw. Sicherheitsart in 24 h, Flattern ≤ 10 s zählt einmal.
     */
    WLAN_SICHERHEIT("WLAN-Sicherheit"),

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** Auffälligkeiten aus dem Netzprotokoll #58 (Experte `network_logging`,
     * Schalter „Domains aufzeichnen“), ausgewertet im Stapelpfad (`Netzdienst` → `NetzauswertungWaechter.stapel`) –
     * neue Ziele nach der Grundlinie und erster Verkehr einer stillen App (`NETZ_NEUE_ZIELE`), Verkehr bei Sperre
     * (`NETZ_BEI_SPERRE`), DNS am Systemresolver vorbei (`NETZ_DNS_UMGEHUNG`). Meldungen nennen nie Hostnamen, Adressen
     * oder Ports. Je App und Erkennung höchstens eine Meldung in 24 h; Vertrauen je App mit PIN.
     */
    NETZ_AUSWERTUNG("Netzprotokoll-Auswertung"),
}

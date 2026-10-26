package de.ble1st.vigil.kern.ereignis

/**
 * Meldestufe (Warden `sentinel/WaechterMeldungen.kt` `MeldeStufe`, Plan §4.3): [HINWEIS] steht nur im Protokoll
 * und im Wochenbericht, [WARNUNG] und [GEFAHR] werden gemeldet (Kanäle in `:laufzeit`, M4).
 */
enum class Meldestufe { HINWEIS, WARNUNG, GEFAHR }

/**
 * Die **46 Ereignisarten** von Vigil (Plan §5.5: 30; seit 16.10.2026 auf Nutzerauftrag `LEIHNUTZER` und drei
 * Wächter-Arten dazu: `INSTALLER_AUFFAELLIG`, `BLUETOOTH_KOPPLUNG`, `TRACKER_NEU`; seit 1.1.0 (Nutzerauftrag
 * 25.10.2026) `RUFUMLEITUNG_AN`/`RUFUMLEITUNG_AUS`, `EINGRIFFSWERKZEUG`/`EINGRIFF_INDIZ`,
 * `KAMERA_BEI_SPERRE`/`MIKROFON_BEI_SPERRE`, `BILDSCHIRM_UEBERTRAGUNG`, `WLAN_UNSICHER`/`WLAN_ZWILLING` und
 * `NETZ_NEUE_ZIELE`/`NETZ_BEI_SPERRE`/`NETZ_DNS_UMGEHUNG`) – genau diese, neue nur mit Nutzerentscheidung. Jede hat
 * eine Zeile in der Reaktionstabelle (`reaktion/Reaktionstabelle`, Konsist-Regel 4) und einen Erzeuger.
 *
 * Gespeichert wird der Name (Protokoll, Reaktionstabelle): nie umbenennen.
 *
 * @property stufe Standard-Meldestufe (Plan §5.1/§5.2); ein Bewerter darf sie je Ereignis anpassen (etwa
 *   `ADB_AN` vor der Einrichtung als Hinweis, Datenträger bei gesperrtem Gerät als Warnung).
 * @property pflicht Pflichtfelder der Nutzlast (nie Kennungen oder Geheimnisse: Paketname, Katalog-IDs, Zahlen).
 * @property schluessel Felder, die zusammen mit der Art den Entprell-Schlüssel bilden (Teilmenge von [pflicht]).
 * @property fein zusätzliche, **optionale** Felder des Entprell-Schlüssels (W-04: Konto-Liste, Datenträger-UUID,
 *   Protokolltext): sie verfeinern den Schlüssel, damit ein anderes Objekt derselben Art nicht verschluckt wird;
 *   fehlt das Feld, zählt es als leer.
 */
enum class Ereignisart(
    val stufe: Meldestufe,
    val pflicht: List<String> = emptyList(),
    val schluessel: List<String> = pflicht,
    val fein: List<String> = emptyList(),
) {
    // K-B: Schadsoftware (Plan §5.1)
    BEDIENUNGSHILFE_NEU(Meldestufe.GEFAHR, listOf(PAKET)),
    ZUGRIFF_NEU(Meldestufe.GEFAHR, listOf(PAKET)),
    GERAETEADMIN_NEU(Meldestufe.GEFAHR, listOf(PAKET)),
    AUTOFILL_NEU(Meldestufe.WARNUNG, listOf(PAKET)),
    OVERLAY_NEU(Meldestufe.WARNUNG, listOf(PAKET)),
    APP_AUFFAELLIG(Meldestufe.WARNUNG, listOf(PAKET, BEFUND)),
    ADB_AN(Meldestufe.GEFAHR),
    NUTZER_CA_NEU(Meldestufe.GEFAHR, listOf(SHA256)),
    SICHERHEITSPROTOKOLL(Meldestufe.WARNUNG, listOf(TAG), fein = listOf(TEXT)),
    STANDARD_APP_GEAENDERT(Meldestufe.WARNUNG, listOf(ROLLE, PAKET)),
    KENNUNG_GEAENDERT(Meldestufe.HINWEIS, listOf(KENNUNG)),
    KONTO_GEAENDERT(Meldestufe.WARNUNG, listOf(RICHTUNG), fein = listOf(DETAIL)),
    DATENTRAEGER_EIN(Meldestufe.HINWEIS, fein = listOf(DETAIL)),
    DATENTRAEGER_AUS(Meldestufe.HINWEIS, fein = listOf(DETAIL)),
    UHR_VERSTELLT(Meldestufe.HINWEIS, listOf(SPRUNG_MS), schluessel = emptyList(), fein = listOf(SPRUNG_MS)),
    SOLL_ABWEICHUNG(Meldestufe.WARNUNG, listOf(IDS)),
    PROTOKOLL_BRUCH(Meldestufe.GEFAHR, listOf(BEFUND)),

    // K-C: Gerät in fremder Hand (Plan §5.2)
    USB_BEI_SPERRE(Meldestufe.GEFAHR),
    FEHLVERSUCH(Meldestufe.HINWEIS, listOf(ANZAHL)),
    FEHLVERSUCHE_SCHWELLE(Meldestufe.GEFAHR, listOf(ANZAHL)),
    DISPLAYSPERRE_SCHWAECHER(Meldestufe.GEFAHR),
    BIOMETRIE_NEU(Meldestufe.GEFAHR),
    ABGESICHERTER_START(Meldestufe.WARNUNG),
    UNERWARTETER_NEUSTART(Meldestufe.HINWEIS),
    SIM_ENTNOMMEN_GESPERRT(Meldestufe.GEFAHR),
    OFFLINE_SEIT(Meldestufe.WARNUNG, listOf(MINUTEN)),
    NOTFALL_PIN(Meldestufe.GEFAHR),

    // Zustandswechsel, die nur als Auslöser dienen (Warden SCREEN_OFF, USER_PRESENT, BOOT_COMPLETED)
    BILDSCHIRM_AUS(Meldestufe.HINWEIS),
    ENTSPERRT(Meldestufe.HINWEIS),
    GESTARTET(Meldestufe.HINWEIS),

    // Leihnutzer (ephemerer Nebennutzer, vom Eigentümer mit PIN gestartet): Spur im Protokoll, nie eine Meldung.
    LEIHNUTZER(Meldestufe.HINWEIS, listOf(SCHRITT)),
    // Wächter-Erweiterung (16.10.2026, Nutzerauftrag): Lieferkette, Funk-Kopplung, Tracker.

    /**
     * Installer-Herkunft einer Nutzer-App: fremde Herkunft (nicht auf der Positivliste) als HINWEIS, ein
     * **gewechselter** Installer (Lieferketten-Signal) als WARNUNG. [BEFUND] trennt die beiden im Entprell-Schlüssel.
     */
    INSTALLER_AUFFAELLIG(Meldestufe.WARNUNG, listOf(PAKET, BEFUND)),

    /**
     * Bluetooth-Kopplung: neu gekoppelt (WARNUNG) bzw. entkoppelt (HINWEIS). [KENNUNG] ist nur der gekürzte
     * Prüfwert der Geräteadresse – nie MAC oder Gerätename im Klartext.
     */
    BLUETOOTH_KOPPLUNG(Meldestufe.WARNUNG, listOf(RICHTUNG, KENNUNG)),

    /** Tracker-Scan: nach Neuinstallation/Update enthält eine App neue bekannte Tracker-Bibliotheken (HINWEIS). */
    TRACKER_NEU(Meldestufe.HINWEIS, listOf(PAKET), fein = listOf(BEFUND)),

    /**
     * **F-Rufumleitung (1.1.0):** für eine SIM wurde die Umleitung aller Anrufe eingeschaltet (Indikator,
     * `kern/waechter/RufumleitungWaechter`) – WARNUNG, GEFAHR bei gesperrtem Gerät oder neuer SIM. [SLOT] (1-basiert)
     * bildet den Entprell-Schlüssel; nie Rufnummer oder Ziel (Android liefert keins).
     */
    RUFUMLEITUNG_AN(Meldestufe.WARNUNG, listOf(SLOT)),

    /** **F-Rufumleitung (1.1.0):** die Umleitung ist wieder aus (nach 5 min Ruhe) – HINWEIS, nur Protokoll. */
    RUFUMLEITUNG_AUS(Meldestufe.HINWEIS, listOf(SLOT)),

    /**
     * **F-Eingriffswerkzeuge (1.1.0):** eine App ist ein Werkzeug für Eingriffe in das laufende System – Root- oder
     * Hooking-Verwaltung, Xposed-/LSPosed-Modul, Frida-Gadget oder LSPatch (`kern/waechter/EingriffWaechter`) – GEFAHR.
     * [PAKET] und [BEFUND] (Text des `Eingriffsbefund`) bilden den Entprell-Schlüssel; je Befund ein Ereignis.
     */
    EINGRIFFSWERKZEUG(Meldestufe.GEFAHR, listOf(PAKET, BEFUND)),

    /**
     * **F-Eingriffswerkzeuge (1.1.0):** ein Anzeichen im Systembau (Test-Schlüssel, Entwicklerbau) – WARNUNG, ohne
     * Paket. [BEFUND] trennt die Anzeichen im Entprell-Schlüssel.
     */
    EINGRIFF_INDIZ(Meldestufe.WARNUNG, listOf(BEFUND)),

    /**
     * **F-Kamera/Mikrofon bei Sperre (1.1.0):** eine fremde App hat die Kamera bei gesperrtem Gerät benutzt
     * (`kern/waechter/SensorWaechter`) – GEFAHR bei ausgeschaltetem Bildschirm, HINWEIS bei eingeschaltetem
     * (Sperrbildschirm-Kamera). [BILDSCHIRM] bildet den Entprell-Schlüssel (dazu die Stufe, wenn sie abweicht); nie ein
     * Paket – Android verrät die App nicht.
     */
    KAMERA_BEI_SPERRE(Meldestufe.GEFAHR, listOf(BILDSCHIRM)),

    /**
     * **F-Kamera/Mikrofon bei Sperre (1.1.0):** eine fremde App hat das Mikrofon bei gesperrtem Gerät benutzt –
     * WARNUNG ab 15 s bei ausgeschaltetem Bildschirm, GEFAHR ab 2 min, HINWEIS bei eingeschaltetem; stummgeschaltet
     * eine Stufe milder; während eines Anrufs (nur Mikrofon) keine Meldung. Schlüssel wie [KAMERA_BEI_SPERRE].
     */
    MIKROFON_BEI_SPERRE(Meldestufe.WARNUNG, listOf(BILDSCHIRM)),

    /**
     * **F-Bildschirmübertragung (1.1.0):** ein neues Ziel für den Bildschirminhalt – externer Bildschirm (HDMI/USB-C),
     * Übertragung (Miracast), öffentliches virtuelles Display einer App, simuliertes Display (Entwickleroption) oder
     * eine Bildschirmaufnahme, in der Vigil zu sehen war (`kern/waechter/UebertragungWaechter`). WARNUNG bei
     * gesperrtem Gerät, GEFAHR bei gesperrtem Gerät und ausgeschaltetem Bildschirm oder ohne sichere Ausgabe, HINWEIS
     * bei entsperrtem Gerät; „Bildschirmaufnahme sperren“ (N5) wirksam ⇒ eine Stufe milder für Displays ohne sichere
     * Ausgabe. [ZIEL] (stabiler Schlüssel aus Name, Größe und Hersteller-Kennung – nicht die wechselnde Display-ID)
     * bildet den Entprell-Schlüssel, [DISPLAYART] ist Pflicht.
     */
    BILDSCHIRM_UEBERTRAGUNG(Meldestufe.WARNUNG, listOf(ZIEL, DISPLAYART), schluessel = listOf(ZIEL)),

    /**
     * **F-WLAN-Wächter (1.1.0):** das Gerät hat sich mit einem offenen, WEP- oder OWE-WLAN verbunden
     * (`kern/waechter/WlanWaechter`) – WARNUNG (offen bei gesperrtem Gerät oder unbekannter Lage, WEP), HINWEIS (offen
     * bei entsperrtem Gerät, OWE), GEFAHR (`wifi_min_security` im Soll und wirksam und doch offen/OWE). [SICHERHEIT]
     * (lesbares Etikett) bildet den Entprell-Schlüssel, verfeinert um [NETZ] (Prüfwert des Netznamens, nur wenn
     * lesbar). Nie Netzname, BSSID oder MAC.
     */
    WLAN_UNSICHER(Meldestufe.WARNUNG, listOf(SICHERHEIT), fein = listOf(NETZ)),

    /**
     * **F-WLAN-Wächter (1.1.0):** Muster eines „bösen Zwillings“ – ein Netz gleichen Namens war bisher gesichert und
     * ist jetzt offen/WEP/OWE (GEFAHR) – bzw. einer Herabstufung (schwächere Sicherheit als zuvor, WARNUNG). Braucht
     * einen lesbaren Netznamen (ohne Standortrecht nie). [BEFUND] (Kern-Wert) bildet den Entprell-Schlüssel, verfeinert
     * um [NETZ]. **F-WLAN-Standortrecht (1.1.11):** auch ein neu gespeichertes WLAN ohne Passwort mit dem Namen eines
     * gesicherten Netzes (GEFAHR, Befund „Konfiguration“, ohne Verbindung und Lage) – keine neue Ereignisart.
     */
    WLAN_ZWILLING(Meldestufe.GEFAHR, listOf(BEFUND, SICHERHEIT), schluessel = listOf(BEFUND), fein = listOf(NETZ)),

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** eine App spricht nach der Grundlinie viele neue registrierbare Domains an
     * (HINWEIS), eine zuvor stille App sendet erstmals (WARNUNG) oder baut auffällig viele Verbindungen ohne DNS-Namen
     * auf (HINWEIS) – `kern/waechter/NetzauswertungWaechter`. [PAKET] und [BEFUND] (festes Etikett) bilden den
     * Entprell-Schlüssel; die Nutzlast nennt nur Zähler ([ANZAHL], [BISHER]) – **nie** Hostname, Adresse oder Port.
     */
    NETZ_NEUE_ZIELE(Meldestufe.HINWEIS, listOf(PAKET, BEFUND)),

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** eine App hat bei gesperrtem Gerät deutlich mehr Verkehr als in der
     * Lernzeit bzw. spricht neue Domains zuerst bei Sperre an – WARNUNG. Schlüssel wie [NETZ_NEUE_ZIELE]; Zähler
     * [ANZAHL], [BISHER], Dauer der Sperrphase [MINUTEN].
     */
    NETZ_BEI_SPERRE(Meldestufe.WARNUNG, listOf(PAKET, BEFUND)),

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** eine App nutzt eigenes DNS am Systemresolver vorbei – DNS-over-TLS bzw.
     * DoH über die feste Adresse eines bekannten Dienstes (WARNUNG) oder DoH über dessen Namen (HINWEIS). [PAKET] und
     * [BEFUND] bilden den Entprell-Schlüssel, verfeinert um [DIENST] (Etikett aus fester Liste).
     */
    NETZ_DNS_UMGEHUNG(Meldestufe.WARNUNG, listOf(PAKET, BEFUND), fein = listOf(DIENST)),
}

/** Namen der Nutzlast-Felder (Konstanten, damit Erzeuger und Leser dieselben Schlüssel benutzen). */
const val PAKET: String = "paket"
const val BEFUND: String = "befund"
const val SHA256: String = "sha256"
const val TAG: String = "tag"
const val ROLLE: String = "rolle"
const val KENNUNG: String = "kennung"
const val RICHTUNG: String = "richtung"
const val SPRUNG_MS: String = "sprungMs"
const val IDS: String = "ids"
const val ANZAHL: String = "anzahl"
const val MINUTEN: String = "minuten"

/** Anzeigename (App-Label, Zertifikat-Kurzform) – Meldetexte nennen ihn statt der Rohkennung. */
const val NAME: String = "name"

/** Rohkennungen und Einzelheiten (Komponente, Verwaltungspaket) – nur im Detail einer Meldung. */
const val DETAIL: String = "detail"

/** Klartext eines Befunds (Sicherheitsprotokoll). */
const val TEXT: String = "text"

/** Herkunft eines Sicherheitsprotokoll-Eintrags („laufend“, „vor Neustart“). */
const val HERKUNFT: String = "herkunft"

/**
 * #38 SIM-Notschalter: Stand des Abbruch-Fensters in der Nutzlast von `SIM_ENTNOMMEN_GESPERRT` – [OFFEN] (nur melden,
 * die übrigen Reaktionen warten die Frist ab) bzw. [ABGELAUFEN] (die Reaktion nach der Frist, ohne erneute Meldung).
 */
const val FRIST: String = "frist"
const val OFFEN: String = "offen"
const val ABGELAUFEN: String = "abgelaufen"

/** Leihnutzer: welcher Schritt geschah („angelegt“, „gestartet“ – `kern/nutzer/Leihnutzerstart`). Nie der Name. */
const val SCHRITT: String = "schritt"

/** F-Rufumleitung (1.1.0): SIM-Slot, 1-basiert (Nutzlast von `RUFUMLEITUNG_AN`/`_AUS`). */
const val SLOT: String = "slot"

/**
 * F-Kamera/Mikrofon bei Sperre (1.1.0): Bildschirm bei der Meldung – [WERT_AN] oder [WERT_AUS] (Nutzlast von
 * `KAMERA_BEI_SPERRE`/`MIKROFON_BEI_SPERRE`, Pflicht und Entprell-Schlüssel).
 */
const val BILDSCHIRM: String = "bildschirm"

/** F-Kamera/Mikrofon bei Sperre (1.1.0): Dauer der Benutzung bei Sperre bis zur Meldung, ganze Sekunden. */
const val SEKUNDEN: String = "sekunden"

/** F-Kamera/Mikrofon bei Sperre (1.1.0): lief ein Anruf ([WERT_JA], [WERT_NEIN], [WERT_UNBEKANNT])? */
const val ANRUF: String = "anruf"

/** F-Kamera/Mikrofon bei Sperre (1.1.0): Mikrofon stummgeschaltet ([WERT_JA], [WERT_NEIN], [WERT_UNBEKANNT])? */
const val STUMM: String = "stumm"

/**
 * F-Kamera/Mikrofon bei Sperre (1.1.0): lesbares Etikett der Aufnahmequelle (`Aufnahmequelle.text`, mehrere mit
 * „ · “ getrennt) – nie eine rohe Plattform-Konstante.
 */
const val AUFNAHMEQUELLE: String = "aufnahmequelle"

/**
 * F-Bildschirmübertragung (1.1.0): stabiler Schlüssel des Ziels (12 Hex aus Name, größtem Modus, Hersteller-Kennung,
 * Präsentations-Flag; „aufnahme“ für die Bildschirmaufnahme) – Entprell-Schlüssel, Vertrauen, Debug-Befehle.
 */
const val ZIEL: String = "ziel"

/** F-Bildschirmübertragung (1.1.0): lesbares Etikett der Art des Ziels (`Displayart.text`) – nie ein Plattform-Typ. */
const val DISPLAYART: String = "displayart"

/** F-Bildschirmübertragung (1.1.0): Auflösung des Displays „1920 × 1080“ (Pixel, sprachneutral). */
const val AUFLOESUNG: String = "aufloesung"

/**
 * F-Bildschirmübertragung (1.1.0): sichere Ausgabe des Displays (`Display.FLAG_SECURE`, HDCP) – [WERT_JA]/[WERT_NEIN]/
 * [WERT_UNBEKANNT].
 */
const val SICHER: String = "sicher"

/** F-Bildschirmübertragung (1.1.0): Gerät beim Erscheinen gesperrt – [WERT_JA]/[WERT_NEIN]/[WERT_UNBEKANNT]. */
const val GESPERRT: String = "gesperrt"

/**
 * F-Bildschirmübertragung (1.1.0): „Bildschirmaufnahme sperren“ (N5) im Soll **und** wirksam – [WERT_JA]/[WERT_NEIN]/
 * [WERT_UNBEKANNT].
 */
const val BILDSCHIRMAUFNAHME: String = "bildschirmaufnahme"

/** Werte der Nutzlast-Felder [BILDSCHIRM], [ANRUF], [STUMM] (Kern-Werte, die Oberfläche übersetzt sie). */
const val WERT_AN: String = "an"
const val WERT_AUS: String = "aus"
const val WERT_JA: String = "ja"
const val WERT_NEIN: String = "nein"
const val WERT_UNBEKANNT: String = "unbekannt"

/**
 * F-WLAN-Wächter (1.1.0): lesbares Etikett der Sicherheitsart der Verbindung (`Wlansicherheit.text`: „offen“, „WEP“,
 * „Enhanced Open (OWE)“, „WPA/WPA2-Personal“ …) – nie eine Plattform-Konstante.
 */
const val SICHERHEIT: String = "sicherheit"

/** F-WLAN-Wächter (1.1.0): die stärkste zuvor gesehene Sicherheitsart desselben Netzes (`WLAN_ZWILLING`). */
const val FRUEHER: String = "frueher"

/** F-WLAN-Wächter (1.1.0): Frequenzband der Verbindung (`Wlanband.text`: „2,4 GHz“, „5 GHz“, „6 GHz“, „60 GHz“). */
const val BAND: String = "band"

/** F-WLAN-Wächter (1.1.0): WLAN-Standard der Verbindung (`Wlanstandard.text`: „Wi-Fi 6 (802.11ax)“ …). */
const val WLANSTANDARD: String = "wlanstandard"

/**
 * F-WLAN-Wächter (1.1.0): das Netz verlangt eine Anmeldeseite (`NET_CAPABILITY_CAPTIVE_PORTAL`) – [WERT_JA]/
 * [WERT_NEIN]/[WERT_UNBEKANNT].
 */
const val ANMELDESEITE: String = "anmeldeseite"

/**
 * F-WLAN-Wächter (1.1.0): „Mindestsicherheit für WLAN“ (`wifi_min_security`) im Soll **und** wirksam – [WERT_JA]/
 * [WERT_NEIN]/[WERT_UNBEKANNT].
 */
const val MINDESTSICHERHEIT: String = "mindestsicherheit"

/**
 * F-WLAN-Wächter (1.1.0): Netzschlüssel – Prüfwert (HMAC-SHA256, gerätelokaler Schlüssel, 16 Hex) des Netznamens;
 * nur, wenn Android den Namen herausgibt (ohne Standortrecht nie). Nie der Name selbst.
 */
const val NETZ: String = "netz"

/**
 * F-Netzprotokoll-Auswertung (1.1.0): lesbares Etikett eines bekannten DNS-Dienstes (`Dohdienst.text`: „Cloudflare“,
 * „Quad9“, „unbekannter Dienst“ …) – nie eine Adresse oder ein Hostname.
 */
const val DIENST: String = "dienst"

/**
 * F-Netzprotokoll-Auswertung (1.1.0): Vergleichswert aus der Grundlinie bzw. Lernzeit (Domains in der Grundlinie,
 * höchstens je Sperrphase, Schnitt je Tag) – eine Zahl.
 */
const val BISHER: String = "bisher"

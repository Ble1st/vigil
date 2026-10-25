package de.ble1st.vigil.laufzeit.anker

/**
 * Was ein Empfänger, Beobachter oder DAR-Rückruf gesehen hat (Plan §2.5 „System-Signal“). **Keine** der 30
 * Ereignisarten: ein [Systemereignis] ist nur der Anlass, den der [Verteiler] auf dem Strang an die Leser (Dl. 2/3)
 * und Automaten (M5) weiterreicht. Drei Signale sind selbst schon Ereignisarten-Auslöser (`BILDSCHIRM_AUS`,
 * `ENTSPERRT`, beim Boot `GESTARTET`).
 */
enum class Signal {
    // dynamische Empfänger (VigilAdminService)
    BILDSCHIRM_AN,
    BILDSCHIRM_AUS,
    ENTSPERRT,
    USB_ZUSTAND,
    USB_GERAET,
    USB_ZUBEHOER,
    PAKET_NEU,
    PAKET_ERSETZT,
    PAKET_ENTFERNT,
    ZEIT_GEAENDERT,
    ZEITZONE_GEAENDERT,
    HERUNTERFAHREN,
    SIM_ZUSTAND,
    DATENTRAEGER_EIN,
    DATENTRAEGER_AUS,

    /** N1: Systemsprache gewechselt (`ACTION_LOCALE_CHANGED`) – Support-Meldung in der neuen Sprache anbringen. */
    SPRACHE,

    /** Standardnetz verfügbar/verloren (`ConnectivityManager.registerDefaultNetworkCallback`, #39/#40). */
    NETZ,

    /**
     * N18: Audio-Modus gewechselt (`AudioManager.addOnModeChangedListener`, API 31, ohne Berechtigung) – Anruf
     * begonnen/beendet (Klingeln, Gespräch, VoIP). Zusatz `modus` (Zahl). Nur der Anlass für die Mikrofon-Sperre.
     */
    AUDIOMODUS,

    // Beobachter (ContentObserver, AppOps)
    BEDIENUNGSHILFEN,
    BENACHRICHTIGUNGSZUGRIFF,
    ADB,
    ENTWICKLEROPTIONEN,
    AUTOFILL,
    OVERLAY_RECHT,

    /**
     * B-5: `Settings.Global.AUTO_TIME` geändert (Schalter „Uhrzeit automatisch einstellen“) – Anlass für die sofortige
     * Wiederherstellung, wenn `auto_time` im Soll ist (`takt/Autozeitwache`).
     */
    AUTO_ZEIT,

    /** Kennungen (#17): Gerätename, Privates DNS, Captive Portal (Settings.Global). */
    KENNUNG,

    /** Konten (#18): `OnAccountsUpdateListener`. */
    KONTEN,

    // Device-Admin-Rückrufe (VigilAdminEmpfaenger)
    PASSWORT_FALSCH,
    PASSWORT_RICHTIG,
    PASSWORT_GEAENDERT,
    SICHERHEITSPROTOKOLL,
    NETZPROTOKOLL,
    SPERRMODUS_EIN,
    SPERRMODUS_AUS,
    ADMIN_AKTIV,

    /** W-02 `onDisabled`: die Geräteverwaltung (Device-Admin-Rolle) wurde entzogen. */
    ADMIN_DEAKTIVIERT,

    /** W-02 `onDisableRequested`: jemand will die Geräteverwaltung deaktivieren. */
    ADMIN_DEAKTIVIERUNG_ANGEFRAGT,

    /** W-11 `onUserAdded`: ein weiterer Nutzer (oder ein Profil) wurde auf dem Gerät angelegt. */
    NUTZER_NEU,
    UEBERTRAGUNG_FERTIG,

    /** N16 `onSystemUpdatePending`: ein Systemupdate (OTA) wartet; Zusatz `seit` (Wanduhr ms laut Android). */
    SYSTEMUPDATE,

    /**
     * N14 `PolicyUpdateReceiver` (API 34): Android meldet eine geänderte Richtlinie (`onPolicyChanged`) oder das
     * Ergebnis eines Setzens (`onPolicySetResult`). Zusatz: `richtlinie` (Policy-Identifier, kein Nutzerdatum),
     * `ergebnis` (`PolicyUpdateResult`-Code), `art` (`geaendert`/`ergebnis`).
     */
    RICHTLINIE,

    /** #47 Wachhund (M6): der Prozessanker wurde gebunden – jeder Prozessstart unter Device Owner. */
    ANKER_GEBUNDEN,

    /**
     * Bluetooth-Kopplung (16.10.2026): `BluetoothDevice.ACTION_BOND_STATE_CHANGED` – **ohne** Zusatz (keine Adresse,
     * kein Name im Signal); der Wächter liest die gekoppelten Geräte selbst.
     */
    BLUETOOTH_KOPPLUNG,

    /**
     * **F-Rufumleitung (1.1.0):** der Umleitungs-Indikator eines SIM-Abos hat sich gemeldet (`Rufumleitungswache`,
     * 5 s entprellt) – **ohne** Zusatz; der Wächter liest die Abos selbst.
     */
    RUFUMLEITUNG,

    /**
     * **F-Kamera/Mikrofon bei Sperre (1.1.0):** Kamera oder Mikrofon wurde belegt oder frei (`Sensorwache`, 1 s
     * entprellt, nur bei ausgeschaltetem Bildschirm oder offener Sperrphase) – **ohne** Zusatz; der Wächter liest den
     * Stand selbst.
     */
    SENSOR,

    /**
     * **F-Bildschirmübertragung (1.1.0):** ein Display kam, ging oder änderte sich wesentlich bzw. Vigils Fenster wurde
     * in einer Bildschirmaufnahme sichtbar oder nicht mehr (`Displaywache`, 2 s entprellt) – **ohne** Zusatz; der
     * Wächter liest den Stand selbst.
     */
    UEBERTRAGUNG,

    /**
     * **F-WLAN-Wächter (1.1.0):** ein WLAN wurde verbunden, getrennt oder änderte ein Merkmal (Sicherheitsart, Band,
     * Standard, Internet-Prüfung, Anmeldeseite – nie Signalstärke) (`Wlanwache`, 2 s entprellt) – **ohne** Zusatz; der
     * Wächter liest den Stand selbst.
     */
    WLAN,
}

/**
 * Ein eingereihtes System-Signal.
 *
 * @property zusatz wenige, unkritische Angaben (Paketname, USB-Zustand, SIM-Zustand, Zahl der Netzprotokolle) – nie
 *   Geheimnisse; nur zur Weitergabe an die Leser.
 */
data class Systemereignis(
    val signal: Signal,
    val wandMs: Long,
    val laufMs: Long,
    val zusatz: Map<String, String> = emptyMap(),
)

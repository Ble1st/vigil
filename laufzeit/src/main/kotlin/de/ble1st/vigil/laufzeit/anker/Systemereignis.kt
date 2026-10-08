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

    /** Standardnetz verfügbar/verloren (`ConnectivityManager.registerDefaultNetworkCallback`, #39/#40). */
    NETZ,

    // Beobachter (ContentObserver, AppOps)
    BEDIENUNGSHILFEN,
    BENACHRICHTIGUNGSZUGRIFF,
    ADB,
    ENTWICKLEROPTIONEN,
    AUTOFILL,
    OVERLAY_RECHT,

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
    UEBERTRAGUNG_FERTIG,

    /** #47 Wachhund (M6): der Prozessanker wurde gebunden – jeder Prozessstart unter Device Owner. */
    ANKER_GEBUNDEN,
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

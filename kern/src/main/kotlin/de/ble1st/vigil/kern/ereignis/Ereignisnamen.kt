package de.ble1st.vigil.kern.ereignis

/**
 * **J-3 (Feature-Test 2, 1.1.2): der deutsche Anzeigename jeder Ereignisart** – für Kern-Texte, die eine Art ohne
 * eigenen Meldungstitel nennen (Wochenbericht „Entprellt (…)“, „Ereignisse der Woche“, „Nur gezählt“, Kurzzeile des
 * Berichts, Titel-Ersatz der Wächter-Detailseite). Bis 1.1.1 stand dort der rohe Name (`UHR_VERSTELLT`,
 * `OFFLINE_SEIT`, `BILDSCHIRM_AUS`, `ENTSPERRT`): die englische Oberfläche übersetzte ihn (D-1), die deutsche zeigte
 * ihn unverändert. Der Name ist wörtlich die deutsche Ressource `ea_*` der Reaktionen-Seite (`:ui`
 * `Reaktionstexte.art`) – die Oberfläche übersetzt ihn über dieselbe Ressource (`Kernuebersetzung.exakt`), ein Test
 * prüft die Gleichheit für jede Art. Ohne `else`: eine neue Art braucht hier ihren Namen (Compiler).
 */
object Ereignisnamen {
    @Suppress("CyclomaticComplexMethod") // ein Zweig je Ereignisart (46), ohne Rückfall auf den rohen Namen
    fun von(art: Ereignisart): String = when (art) {
        Ereignisart.BEDIENUNGSHILFE_NEU -> "Neue Bedienungshilfe"
        Ereignisart.ZUGRIFF_NEU -> "Neuer Benachrichtigungszugriff"
        Ereignisart.GERAETEADMIN_NEU -> "Neuer Geräteadministrator"
        Ereignisart.AUTOFILL_NEU -> "Autofill-Dienst gewechselt"
        Ereignisart.OVERLAY_NEU -> "Neues Overlay-Recht"
        Ereignisart.APP_AUFFAELLIG -> "Auffällige App"
        Ereignisart.ADB_AN -> "USB-Debugging eingeschaltet"
        Ereignisart.NUTZER_CA_NEU -> "Neues Nutzer-Zertifikat"
        Ereignisart.SICHERHEITSPROTOKOLL -> "Alarm aus dem Sicherheitsprotokoll"
        Ereignisart.STANDARD_APP_GEAENDERT -> "Standard-App geändert"
        Ereignisart.KENNUNG_GEAENDERT -> "Gerätekennung geändert"
        Ereignisart.KONTO_GEAENDERT -> "Konto hinzugefügt oder entfernt"
        Ereignisart.DATENTRAEGER_EIN -> "Datenträger eingesteckt"
        Ereignisart.DATENTRAEGER_AUS -> "Datenträger entfernt"
        Ereignisart.UHR_VERSTELLT -> "Uhr verstellt"
        Ereignisart.SOLL_ABWEICHUNG -> "Richtlinie weicht vom Soll ab"
        Ereignisart.PROTOKOLL_BRUCH -> "Protokoll verändert"
        Ereignisart.USB_BEI_SPERRE -> "USB-Verbindung bei gesperrtem Gerät"
        Ereignisart.FEHLVERSUCH -> "Fehlversuch an der Displaysperre"
        Ereignisart.FEHLVERSUCHE_SCHWELLE -> "Fehlversuche über der Schwelle"
        Ereignisart.DISPLAYSPERRE_SCHWAECHER -> "Displaysperre geschwächt"
        Ereignisart.BIOMETRIE_NEU -> "Neue Biometrie"
        Ereignisart.ABGESICHERTER_START -> "Abgesicherter Start"
        Ereignisart.UNERWARTETER_NEUSTART -> "Unerwarteter Neustart"
        Ereignisart.SIM_ENTNOMMEN_GESPERRT -> "SIM bei gesperrtem Gerät entnommen"
        Ereignisart.OFFLINE_SEIT -> "Gerät offline"
        Ereignisart.NOTFALL_PIN -> "Notfall-PIN eingegeben"
        Ereignisart.BILDSCHIRM_AUS -> "Bildschirm aus"
        Ereignisart.ENTSPERRT -> "Gerät entsperrt"
        Ereignisart.GESTARTET -> "Gerät gestartet"
        Ereignisart.LEIHNUTZER -> "Leihnutzer angelegt/gestartet"
        Ereignisart.INSTALLER_AUFFAELLIG -> "App aus unbekannter Quelle oder Installer gewechselt"
        Ereignisart.BLUETOOTH_KOPPLUNG -> "Bluetooth-Gerät gekoppelt oder entkoppelt"
        Ereignisart.TRACKER_NEU -> "Neue Tracker in einer App"
        Ereignisart.RUFUMLEITUNG_AN -> "Rufumleitung eingeschaltet"
        Ereignisart.RUFUMLEITUNG_AUS -> "Rufumleitung ausgeschaltet"
        Ereignisart.EINGRIFFSWERKZEUG -> "Eingriffswerkzeug gefunden"
        Ereignisart.EINGRIFF_INDIZ -> "Anzeichen für verändertes System"
        Ereignisart.KAMERA_BEI_SPERRE -> "Kamera bei Sperre benutzt"
        Ereignisart.MIKROFON_BEI_SPERRE -> "Mikrofon bei Sperre benutzt"
        Ereignisart.BILDSCHIRM_UEBERTRAGUNG -> "Bildschirmübertragung erkannt"
        Ereignisart.WLAN_UNSICHER -> "Unsicheres WLAN verbunden"
        Ereignisart.WLAN_ZWILLING -> "Möglicher WLAN-Zwilling oder Herabstufung"
        Ereignisart.NETZ_NEUE_ZIELE -> "Neue Netzziele einer App"
        Ereignisart.NETZ_BEI_SPERRE -> "Netzverkehr bei gesperrtem Gerät"
        Ereignisart.NETZ_DNS_UMGEHUNG -> "DNS am Systemresolver vorbei"
    }
}

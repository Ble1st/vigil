package de.ble1st.vigil.geraet

/**
 * Systemupdate-Vorgabe wie gelesen bzw. zu setzen (`SystemUpdatePolicy`): [typ] = `TYPE_INSTALL_*`,
 * [startMinute]/[endeMinute] nur beim Wartungsfenster.
 */
data class Updatevorgabe(val typ: Int, val startMinute: Int = 0, val endeMinute: Int = 0)

/** Die beiden Freigabelisten von „Bedienungshilfen und Tastaturen begrenzen“; `null` = nicht begrenzt. */
data class Eingabelisten(val bedienungshilfen: List<String>?, val tastaturen: List<String>?)

/**
 * Gesundheit des aktiven Netzes für den DNS-Wächter #68 (`ConnectivityManager`, lesend). Entscheidend ist
 * `NET_CAPABILITY_VALIDATED`: Android setzt es erst, wenn die Namensauflösung (auch über strengen Private DNS)
 * wirklich funktioniert hat – ein Netz ohne funktionierendes DNS bekommt es nicht (Captive Portal ebenso nicht,
 * dafür `NET_CAPABILITY_CAPTIVE_PORTAL`).
 */
enum class NetzZustand {
    /** Netz hat Internet und ist validiert – Namensauflösung funktioniert. */
    VALIDIERT,

    /** Netz hat Internet, aber die Anmeldung an einem Captive Portal steht aus (kein VALIDATED). */
    CAPTIVE_PORTAL,

    /** Kein aktives Netz oder ohne `NET_CAPABILITY_INTERNET` – nicht beurteilbar, nie zurücksetzen. */
    KEIN_INTERNET,

    /** Netz hat Internet, aber weder VALIDATED noch Captive Portal – Namensauflösung (z. B. strenger DNS) kaputt. */
    DNS_KAPUTT,

    /** Nicht lesbar – nicht beurteilbar, nie zurücksetzen. */
    UNLESBAR,
}

/**
 * **Dünne Hülle um DevicePolicyManager, UserManager, WifiManager und LocationManager** (Plan §2.2: `:geraet` ist
 * die einzige Stelle mit Systemsettern). Keine Logik: jede Methode ist genau ein Systemaufruf (oder ein festes
 * Paar), damit die [Massnahmentabelle] ohne Gerät gegen eine Fälschung testbar bleibt. Jede Methode darf werfen
 * (`SecurityException` ohne Device Owner, `UnsupportedOperationException`, `IllegalStateException` …); die
 * Maßnahmen machen daraus `null` (Rücklesen) bzw. einen Fehler (Setzen).
 *
 * Werte sind die SDK-Konstanten selbst (`DevicePolicyManager.*`, `UserManager.DISALLOW_*`), keine eigenen Abbilder.
 */
@Suppress("TooManyFunctions") // eine Methode je Systemaufruf ist der Zweck dieser Hülle
interface DpmZugriff {
    fun istDeviceOwner(): Boolean

    /** Läuft der Aufruf auf dem Hauptfaden? (DPM, Binder und Netztests nie dort, Plan §2.8.) */
    fun hauptfaden(): Boolean

    /** `PackageManager.hasSystemFeature`. */
    fun hatFunktion(funktion: String): Boolean

    /** Gesetzte Nutzerrestriktionen dieses Admins (`getUserRestrictions(admin)`, ein Binder-Aufruf). */
    fun restriktionen(): Set<String>

    fun restriktionSetzen(schluessel: String, an: Boolean)

    /**
     * Am Nutzer **wirksame** Restriktionen (`UserManager.getUserRestrictions()`: Basis, Device Policy lokal und
     * geräteweit); `null` = nicht lesbar. Core-M6 (18.10.2026): nach einer Freigabe beim Herunterfahren führte die
     * Policy-Engine `no_change_wifi_state`/`no_config_mobile_networks` als „von niemandem gesetzt“, der Nutzerdienst
     * hatte sie aber weiter wirksam – [restriktionen] allein sah den Rest nicht.
     */
    fun restriktionenWirksam(): Set<String>? = null

    /**
     * Einen hängenden Rest auffrischen: einmal setzen und wieder aufheben, damit Android die Restriktion neu auflöst
     * und den Nutzerdienst nachzieht. Wirkt nur auf den Device-Policy-Anteil (Basis-Restriktionen bleiben).
     */
    fun restriktionAuffrischen(schluessel: String) {
        restriktionSetzen(schluessel, true)
        restriktionSetzen(schluessel, false)
    }

    /**
     * Thread-Netzwerk (Matter/IoT-Funk) sperrbar: `UserManager.DISALLOW_THREAD_NETWORK` gibt es erst ab API 36 –
     * auf API 35 wäre die Restriktion eine wirkungslose Leiche (V-04, Bericht 09.10.).
     */
    fun threadNetzwerkUnterstuetzt(): Boolean

    fun keyguardBits(): Int

    fun keyguardBitsSetzen(bits: Int)

    fun kameraAus(): Boolean

    fun kameraAusSetzen(aus: Boolean)

    /** N5: `getScreenCaptureDisabled(admin)` – Screenshots/Bildschirmaufnahme gesperrt. */
    fun bildschirmaufnahmeAus(): Boolean

    /** N5: `setScreenCaptureDisabled(admin, aus)`; als Device Owner für alle Nutzer. */
    fun bildschirmaufnahmeAusSetzen(aus: Boolean)

    fun sicherheitsprotokoll(): Boolean

    fun sicherheitsprotokollSetzen(an: Boolean)

    fun netzprotokoll(): Boolean

    fun netzprotokollSetzen(an: Boolean)

    /** Erweiterter Schutz (Android 16, nur lesen); Standard (Fakes, Android 15): nicht verfügbar. */
    val erweiterterSchutz: ErweiterterSchutzLeser
        get() = ErweiterterSchutzLeser.OHNE

    /** FRP durchsetzbar: Persistent-Data-Block vorhanden (Lesen wirft nicht) und Play-Dienste installiert. */
    fun frpUnterstuetzt(): Boolean

    /** `isFactoryResetProtectionEnabled` der eigenen Richtlinie (nur „an/aus“, die Konten liest [frpKonten]). */
    fun frpAn(): Boolean

    /** C-01: die gesetzten Konto-IDs der FRP-Richtlinie (`getFactoryResetProtectionAccounts`); leer = keine/aus. */
    fun frpKonten(): List<String>

    fun frpSetzen(an: Boolean, konten: List<String>)

    /** `canUsbDataSignalingBeDisabled()` (USB-HAL ≥ 1.3). */
    fun usbAbschaltbar(): Boolean

    fun usbDatenAn(): Boolean

    fun usbDatenSetzen(an: Boolean)

    fun eingabelisten(): Eingabelisten

    /**
     * Setzt die Liste der Bedienungshilfen ([bedienungshilfen]) und die der Tastaturen ([tastaturen]) – C-10: zwei
     * getrennte Mengen; `null` = nicht begrenzt. `false`, wenn Android eine davon ablehnt (die andere kann dann
     * schon übernommen sein – Wiederherstellung des Vorzustands ist Sache des Aufrufers, [eingabelisten] vorher).
     */
    fun eingabelistenSetzen(bedienungshilfen: List<String>?, tastaturen: List<String>?): Boolean

    fun updatevorgabe(): Updatevorgabe?

    fun updatevorgabeSetzen(vorgabe: Updatevorgabe?)

    /** `WifiManager.setSendDhcpHostnameRestriction` (API 35). */
    fun dhcpSetzen(flags: Int)

    /** `querySendDhcpHostnameRestriction`: wartet höchstens [warteMs] auf den Rückruf; `null` = keine Antwort. */
    fun dhcpLesen(warteMs: Long): Int?

    fun wlanMindeststufe(): Int

    fun wlanMindeststufeSetzen(stufe: Int)

    fun komplexitaet(): Int

    fun komplexitaetSetzen(stufe: Int)

    fun starkeAuthMs(): Long

    fun starkeAuthMsSetzen(ms: Long)

    fun sperrzeitMs(): Long

    fun sperrzeitMsSetzen(ms: Long)

    /** Eigenes Paket in `getUserControlDisabledPackages` **und** Deinstallation gesperrt. */
    fun selbstschutz(): Boolean

    fun selbstschutzSetzen(an: Boolean)

    /**
     * #62 (M7): beide Teile des Selbstschutzes einzeln zurückgelesen – (eigenes Paket in
     * `getUserControlDisabledPackages`, `isUninstallBlocked`). Standard: aus dem Gesamtwert abgeleitet.
     */
    fun selbstschutzTeile(): Pair<Boolean, Boolean> = selbstschutz().let { it to it }

    /** Backup-Status (M7): `isBackupServiceEnabled`; `null` = nicht lesbar (Standard der Fakes). */
    fun backupDienst(): Boolean? = null

    /** N21: `setBackupServiceEnabled(admin, an)` (nur Device Owner); Rücklesen über [backupDienst]. */
    fun backupDienstSetzen(an: Boolean)

    fun dnsModus(): Int

    /** `getGlobalPrivateDnsHost` – der gesetzte Anbieter (`null` = keiner). */
    fun dnsHost(): String?

    /** `setGlobalPrivateDnsModeSpecifiedHost` (`@WorkerThread`, Verbindungstest); Rückgabecode der API. */
    fun dnsHostSetzen(host: String): Int

    fun dnsOpportunistisch(): Int

    /**
     * `getOrganizationName` (0.9.7, Offen 22): der Name im System-Satz „Dieses Gerät wird von <Name> verwaltet“ auf dem
     * Sperrbildschirm; `null` = keiner gesetzt (Systemstandard „Dieses Gerät gehört deiner Organisation“). Nutzerdaten:
     * nie ins Protokoll oder Log. Wirft eine `SecurityException`, wenn Android den Namen dem Device Owner nicht
     * herausgibt (BF-02) – die Maßnahmentabelle wertet das als „über Schreiberfolg und Merker bestätigt“.
     */
    fun organisationsname(): String?

    /** `setOrganizationName`; `null` = Systemstandard. Nur Device Owner (sonst `SecurityException`). */
    fun organisationsnameSetzen(name: String?)

    /**
     * `getDeviceOwnerLockScreenInfo` (API 23, 0.9.7): der eigene Text des Device Owners auf dem Sperrbildschirm;
     * `null`/leer = keiner (dann zeigt Android den Owner-Info-Text des Nutzers). Nutzerdaten wie [organisationsname].
     */
    fun sperrbildschirmText(): String?

    /** `setDeviceOwnerLockScreenInfo`; `null` = Systemstandard (der Text des Nutzers gilt wieder). */
    fun sperrbildschirmTextSetzen(text: String?)

    /**
     * Gesundheit des aktiven Netzes für den DNS-Wächter #68 (`ConnectivityManager`, `ACCESS_NETWORK_STATE`).
     * Nie werfend: Lesefehler ⇒ [NetzZustand.UNLESBAR].
     */
    fun netzZustand(): NetzZustand

    /**
     * P-06/W-06: Kennung des aktiven Netzes für die netzspezifische Rollback-Sperre ([DnsRollbackMerker]); ändert sich
     * mit jeder neuen Verbindung (Android vergibt je Verbindung ein neues Netz). `null` = kein Netz oder nicht lesbar.
     * Nie ein Klarname (SSID/BSSID/Standort): nur Transportart und Netz-Handle.
     */
    fun netzKennung(): String? = null

    /** `LocationManager.isLocationEnabled`. */
    fun standortAn(): Boolean

    /** `setLocationEnabled` (nur Device Owner). */
    fun standortSetzen(an: Boolean)

    /** Benachrichtigungs- **und** App-Streaming an Geräte in der Nähe gesperrt. */
    fun nearbyGesperrt(): Boolean

    fun nearbySetzen(gesperrt: Boolean)

    /** Automatische Zeit durchgesetzt (die einzige API-36-Weiche, [AndroidDpmZugriff]). */
    fun autoZeitDurchgesetzt(): Boolean

    /** Setzt die automatische Zeit; auf API 35 nur einschaltend (ohne Zustand „nicht gesteuert“). */
    fun autoZeitSetzen(an: Boolean)

    /** Automatische Zeitzone durchgesetzt (V-07; eigene ID, analog [autoZeitDurchgesetzt]). */
    fun autoZeitzoneDurchgesetzt(): Boolean

    /** Setzt die automatische Zeitzone; auf API 35 nur einschaltend (ohne Zustand „nicht gesteuert“). */
    fun autoZeitzoneSetzen(an: Boolean)

    fun berechtigungsRichtlinie(): Int

    fun berechtigungsRichtlinieSetzen(richtlinie: Int)

    /** App Functions (Cross-App-Orchestrierung) steuerbar: `setAppFunctionsPolicy` erst ab API 36 (V-06). */
    fun appFunktionenUnterstuetzt(): Boolean

    /** `getAppFunctionsPolicy() == APP_FUNCTIONS_DISABLED` (API 36; auf API 35 nicht vorhanden). */
    fun appFunktionenGesperrt(): Boolean

    /** `setAppFunctionsPolicy` (API 36): an = APP_FUNCTIONS_DISABLED, aus = nicht gesteuert. */
    fun appFunktionenSetzen(an: Boolean)

    /** `setPackagesSuspended`; Rückgabe: Pakete, die Android **nicht** umgestellt hat. */
    fun pausieren(pakete: List<String>, an: Boolean): List<String>

    fun pausiert(paket: String): Boolean

    /**
     * Angeforderte **gefährliche** Laufzeitrechte von [paket] (`PackageManager`, Schutzstufe `dangerous`) → gewährt?
     */
    fun gefaehrlicheRechte(paket: String): Map<String, Boolean>

    /** `getPermissionGrantState == PERMISSION_GRANT_STATE_DENIED` (von der Verwaltung verweigert). */
    fun rechtVerweigert(paket: String, recht: String): Boolean

    /**
     * `setPermissionGrantState` mit **DENIED** ([verweigern]) oder **DEFAULT** (dem Nutzer zurückgeben) – es gibt
     * bewusst keinen Weg zu `GRANTED` (Plan §4.1: Sensorrechte nie erteilen). `false` = Android lehnt ab.
     */
    fun rechtSetzen(paket: String, recht: String, verweigern: Boolean): Boolean

    /** `getMeteredDataDisabledPackages(admin)`: die Mobilfunkdaten-Sperrliste dieses Admins. */
    fun mobildatenListe(): List<String>

    /**
     * `setMeteredDataDisabledPackages(admin, pakete)` – ersetzt die **ganze** Liste. Rückgabe: Pakete, die Android
     * nicht sperren konnte.
     */
    fun mobildatenListeSetzen(pakete: List<String>): List<String>

    /**
     * `getApplicationRestrictions(admin, paket)` als Werte ([Browserbuendel.lesen]: `Boolean`/`Int`/`String`,
     * alles andere als [Fremdwert]).
     */
    fun appRestriktionen(paket: String): Map<String, Any>

    /**
     * `setApplicationRestrictions(admin, paket, Bundle)` – ersetzt das **ganze** Bündel; [werte] werden mit
     * [Browserbuendel.uebertragen] übersetzt (wirft vor dem Setzen bei nicht übersetzbaren Werten).
     */
    fun appRestriktionenSetzen(paket: String, werte: Map<String, Any>)

    /**
     * `Settings.Global.BOOT_COUNT` (Neustart-Zähler), −1 = unbekannt. Nicht-abstrakt (Standard −1): der Guard des
     * DNS-Rollback-Merkers ([DnsRollbackMerker]) erkennt damit „derselbe Boot“ sicher; ohne Zähler entscheidet er
     * fail-safe über beide Uhren.
     */
    fun bootZaehler(): Long = -1L

    /** `lockNow()`. */
    fun sperren()

    /** `reboot(admin)`; wirft `IllegalStateException` bei laufendem Anruf. */
    fun neustarten()
}

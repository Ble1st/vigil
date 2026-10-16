package de.ble1st.vigil.kern.waechter

/**
 * **Browser härten per Managed Configuration** (Pro-App-Menü, rein): ein **festes** Profil von Chrome-Enterprise-
 * Policies, das Vigil als App-Restriktionen (`setApplicationRestrictions`) an Chromium-basierte Browser gibt.
 * Chromium liest App-Restriktionen auf Android als Plattform-Policies (`AppRestrictionsProvider`); die gesetzten
 * Werte zeigt der Browser unter `chrome://policy`. Die Firefox-Familie kennt auf Android keine Policies über
 * App-Restriktionen – sie steht deshalb nicht in [PAKETE].
 *
 * **Ein Profil, kein Editor:** ein Editor für beliebige Schlüssel wäre ein generisches Werkzeug ohne Prüfregel; ein
 * festes Profil ist prüfbar (Rücklesen Schlüssel für Schlüssel), bleibt in jeder Version gleich und braucht keine
 * Eingaben. Werte sind nur `Boolean`, `Int` und `String` (die Typen der Chrome-Policy-Liste für diese Schlüssel);
 * `:geraet/Browserbuendel` übersetzt sie in ein `Bundle`.
 *
 * Bewusst **nicht** im Profil (Begründung je Schlüssel, Entscheidung Pro-App-Menü 16.10.2026):
 * * `IncognitoModeAvailability` – Inkognito ist auf einem **Privatgerät** ein Datenschutzwerkzeug des Besitzers
 *   (keine dauerhaften Cookies, kein Verlauf); Vigil härtet das Gerät gegen Fremde, es überwacht den Besitzer
 *   nicht und führt keinen Verlaufsnachweis. Abschalten wäre Elternkontrolle, keine Härtung.
 * * `SafeBrowsingEnabled`/`SafeBrowsingProtectionLevel` – ein Google-Dienst; ob URLs an Google gehen, wählt der
 *   Nutzer selbst.
 * * `TranslateEnabled`, `AlwaysOpenPdfExternally` – Komfort ohne Sicherheitsbezug, bleibt Nutzerwahl.
 * * `WebRtcIpHandling=disable_non_proxied_udp` – zwingt WebRTC ohne Proxy auf TCP/TURN und bricht Video-/
 *   Sprachanrufe im Browser; ein Android-VPN (`VpnService`) leitet ohnehin den ganzen Verkehr inkl. UDP, ein
 *   „VPN-Leck“ über WebRTC betrifft vor allem Desktop-Proxys.
 * * `ThirdPartyBlockingEnabled` – Windows-Policy (Fremdsoftware im Browserprozess), nicht Cookies; Drittanbieter-
 *   Cookies sperrt [BLOCK_THIRD_PARTY_COOKIES].
 * * `DnsOverHttpsMode=secure` und `DnsOverHttpsTemplates` – `secure` ohne passende Vorlage bricht jede
 *   Namensauflösung im Browser, und aus dem DoT-Host des privaten DNS (`dnsHost`) lässt sich die DoH-Vorlage nicht
 *   sicher ableiten (Pfad je Anbieter verschieden, NextDNS mit Kennung). Ist Vigils striktes privates DNS aktiv,
 *   löst der Browser im Modus `automatic` über den System-Resolver auf – verschlüsselt (DoT) zum gewählten Host,
 *   geprüft vom DNS-Wächter #68. Deshalb fest `automatic`: das Profil hängt von keiner Einstellung ab.
 */
object Browserhaertung {
    /** Edge (Microsoft) liest nur einen Teil der Chrome-Namen; es bekommt nur die gemeinsamen ([EDGE_PROFIL]). */
    const val EDGE: String = "com.microsoft.emmx"

    /** Die unterstützten Chromium-Browser (Paketnamen). Nur bei ihnen zeigt das Pro-App-Menü „Browser härten“. */
    val PAKETE: Set<String> = sortedSetOf(
        "com.android.chrome",
        "org.chromium.chrome",
        "app.vanadium.browser",
        "org.bromite.bromite",
        "org.cromite.cromite",
        "com.brave.browser",
        "com.vivaldi.browser",
        "com.kiwibrowser.browser",
        EDGE,
    )

    private const val BLOCK_THIRD_PARTY_COOKIES = "BlockThirdPartyCookies"

    /** Chrome-Werte der Inhaltseinstellungen (`Default…Setting`): 2 = blockieren, 3 = nachfragen. */
    private const val BLOCKIEREN = 2
    private const val NACHFRAGEN = 3

    /** `DeveloperToolsAvailability` 2 = Entwicklertools nie verfügbar. */
    private const val NIE = 2

    /** Die Schlüssel, die Chrome-Ableger **und** Edge lesen (Edge übernimmt die Chrome-Namen für diese Policies). */
    private val GEMEINSAM: Map<String, Any> = sortedMapOf(
        "PasswordManagerEnabled" to false,
        "AutofillAddressEnabled" to false,
        "AutofillCreditCardEnabled" to false,
        // 0 = Anmeldung im Browser aus (kein Konto im Browser, keine Synchronisation über das Konto).
        "BrowserSignin" to 0,
        "SyncDisabled" to true,
        "SearchSuggestEnabled" to false,
        BLOCK_THIRD_PARTY_COOKIES to true,
        // 3 = nachfragen statt blockieren: Karten/Navigation im Browser bleiben möglich, jede Seite fragt einzeln.
        "DefaultGeolocationSetting" to NACHFRAGEN,
        "DefaultNotificationsSetting" to BLOCKIEREN,
        "DnsOverHttpsMode" to "automatic",
    )

    /** Das volle Profil der Chrome-Ableger (Chrome, Chromium, Vanadium, Bromite, Cromite, Brave, Vivaldi, Kiwi). */
    val CHROME_PROFIL: Map<String, Any> = (
        GEMEINSAM + sortedMapOf(
            "MetricsReportingEnabled" to false,
            "UrlKeyedAnonymizedDataCollectionEnabled" to false,
            "HttpsOnlyMode" to "force_enabled",
            "SitePerProcessAndroid" to true,
            "PromotionsEnabled" to false,
            "DeveloperToolsAvailability" to NIE,
            "RemoteDebuggingAllowed" to false,
        )
        ).toSortedMap()

    /** Edge: nur die gemeinsamen Schlüssel (Edge-eigene Namen wie `InPrivateModeAvailability` setzt Vigil nie). */
    val EDGE_PROFIL: Map<String, Any> = GEMEINSAM

    /**
     * Policy-Namen, die aus dem Wissen der Chrome-Policy-Liste nicht sicher **auf Android** wirken – am Gerät unter
     * `chrome://policy` zu prüfen (dort steht „nicht unterstützt“ bzw. ein Fehler, wenn die Plattform ihn nicht kennt).
     * Unbekannte Schlüssel ignoriert Chromium; das Rücklesen hier prüft nur, was Android gespeichert hat.
     */
    val AM_GERAET_ZU_PRUEFEN: Set<String> = sortedSetOf(
        "HttpsOnlyMode",
        "DnsOverHttpsMode",
        "PromotionsEnabled",
        "DeveloperToolsAvailability",
        "RemoteDebuggingAllowed",
        // Emulatortest 16.10.2026 (Chrome 124, API 35): „Unknown policy“ – neuere Chrome-Versionen zu prüfen.
        "DefaultNotificationsSetting",
    )

    fun unterstuetzt(paket: String): Boolean = paket in PAKETE

    /** Das Profil für [paket]; `null` = kein unterstützter Browser (das Pro-App-Menü bietet nichts an). */
    fun profil(paket: String): Map<String, Any>? = when {
        paket == EDGE -> EDGE_PROFIL
        paket in PAKETE -> CHROME_PROFIL
        else -> null
    }

    /**
     * Das zu schreibende Bündel beim **Härten**: die gelesenen Restriktionen [ist] mit dem Profil darüber. Fremde
     * Schlüssel (nicht im Profil) bleiben – Android ersetzt das ganze Bündel, also muss Vigil sie mitschreiben.
     */
    fun haerten(ist: Map<String, Any>, profil: Map<String, Any>): Map<String, Any> = (ist + profil).toSortedMap()

    /**
     * Das Bündel beim **Zurücknehmen**: [ist] ohne die Schlüssel des Profils. Stammt das Bündel vollständig von Vigil,
     * ist es danach leer (= keine Restriktionen); fremde Schlüssel bleiben stehen. Ein Profilschlüssel mit fremdem
     * Wert wird ebenfalls entfernt: Vigil ist der einzige Admin, der App-Restriktionen setzen kann (keine Delegation
     * `DELEGATION_APP_RESTRICTIONS`), ein abweichender Wert stammt also aus einem älteren Vigil-Profil.
     */
    fun zuruecknehmen(ist: Map<String, Any>, profil: Map<String, Any>): Map<String, Any> =
        ist.filterKeys { it !in profil }.toSortedMap()

    /** Die Profilschlüssel, deren gelesener Wert **nicht** dem Soll entspricht (fehlt, anderer Wert oder Typ). */
    fun abweichungen(ist: Map<String, Any>, profil: Map<String, Any>): Set<String> =
        profil.filter { (k, v) -> ist[k] != v }.keys.toSortedSet()

    /** Hält [ist] das volle Profil von [paket]? `null` = kein unterstützter Browser. */
    fun gehaertet(
        paket: String,
        ist: Map<String, Any>
    ): Boolean? = profil(paket)?.let { abweichungen(ist, it).isEmpty() }

    /** Steht noch **irgendein** Profilschlüssel in [ist]? (Zurücknehmen ist erst ohne jeden Schlüssel belegt.) */
    fun restVorhanden(
        paket: String,
        ist: Map<String, Any>
    ): Boolean? = profil(paket)?.let { p -> p.keys.any { it in ist } }
}

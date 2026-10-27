package de.ble1st.vigil.kern.modell

/** Mindest-Komplexität der Displaysperre (`setRequiredPasswordComplexity`: LOW/MEDIUM/HIGH). */
enum class Komplexitaet { NIEDRIG, MITTEL, HOCH }

/** Wartungsfenster für Systemupdates in Minuten nach Mitternacht (Ende vor Start = über Mitternacht). */
data class Updatefenster(val startMinute: Int, val endeMinute: Int)

/**
 * Bekannter Anbieter für „Privates DNS (streng)“ (E-43 Wert `dnsHost`): Auswahl in der Oberfläche mit dem
 * offiziellen DNS-over-TLS-Hostnamen (RFC 7858, Android „Private DNS provider hostname“). Eigene Adressen bleiben
 * zusätzlich möglich – die Liste ist nur eine Komfortauswahl, kein Filter ([Einstellwerte.hostGueltig] bleibt das
 * Gate).
 */
data class DnsAnbieter(val name: String, val host: String)

/** Was an einem Wert nicht stimmt (Text in der Oberfläche). */
enum class Wertmangel {
    STARKE_AUTH,
    SPERRZEIT,
    UPDATEFENSTER,
    DNS_HOST,
    PAKET,
    INAKTIVITAET,
    NEUSTARTZEIT,
    FEHLVERSUCHE,
    OFFLINE,
    FUNK_AUS,
    FRP_KONTO,
    ORGANISATIONSNAME,
    SPERRBILDSCHIRM_TEXT,
}

/**
 * Die einstellbaren **Maßnahmenwerte** (E-43, Plan §3.4 `Einstellungen`): Vorgaben wie Warden (`WardenSettings`).
 * Gespeichert in `:daten`, gelesen von der Maßnahmen-Tabelle in `:geraet`; zurückgelesen wird gegen **genau**
 * diesen Wert. Nur die festen Auswahlen ([STARKE_AUTH_STUNDEN] …) sind gültig, damit Android keinen Wert still
 * auf seine Grenzen zieht (dann wiche das Rücklesen ab).
 *
 * @property eingabeFreigabe Dritt-Pakete, die trotz `accessibility_ime_allowlist` Tastatur/Bedienungshilfe sein
 *   dürfen.
 * @property inaktivitaetMinuten Frist des Inaktivitäts-Neustarts #30 (Warden `INACTIVITY_REBOOT`, Standard 8 h).
 * @property neustartMinute Uhrzeit des täglichen Neustarts #31 als Minute des Tages (volle Stunden, Standard 04:00).
 * @property usbHardware USB-Auto-Sperre #25 zusätzlich mit abgeschalteter Datenleitung (`usb_data_signaling`, nur
 *   wenn das Gerät es kann; trennt auch Kopfhörer und Android Auto – daher Standard aus, Warden `KEY_USB_HW_AUTOLOCK`).
 * @property fehlversuchSchwelle Fehlversuche in Folge bis `FEHLVERSUCHE_SCHWELLE` (#32, Warden
 *   `LOCKSCREEN_FAILED_THRESHOLD`: 3/4/5/7/10, Standard 5; Oberfläche M5 Dl. 4).
 * @property simNotschalter #38 SIM-Notschalter an (Warden `SIM_KILLSWITCH`, Standard „nichts tun“ ⇒ aus; keine
 *   Katalog-ID – Automatik-Einstellung wie E-26; die Wirkung steht in der Reaktionstabelle, Standard Sperren).
 * @property offlineSchwellen #39 Offline-Schwellen in Minuten ⊆ [OFFLINE_MINUTEN] (Warden `OFFLINE_FOR`: je Regel
 *   eine Schwelle, ohne Regel nichts ⇒ Standard leer = aus).
 * @property funkAusWlan / [funkAusBt] #41 Funk-Auto-Aus je Funk (E-18 Standard aus, E-26 Automatik-Einstellung).
 * @property funkAusMinuten #41 Frist „an, aber unverbunden“ (Warden `RADIO_OFF_DELAY` „15 Minuten (Standard)“).
 * @property hotspotBeiSperre V-2: ein laufender Hotspot soll beim Ausschalten des Displays **nicht** beendet werden –
 *   die Diebstahl-Sperre #29 setzt dann `no_config_tethering` nicht (Standard aus: die Restriktion beendet den
 *   Hotspot, ein Fremdzugriffsweg bleibt zu; Lockern braucht wie jede Automatik-Einstellung die PIN).
 * @property mikrofonBeiSperre N18: die Diebstahl-Sperre #29 setzt zusätzlich `no_unmute_microphone` (das Mikrofon ist
 *   global stumm) – nicht während eines Anrufs, dann nachgeholt (`kern/automatik/Mikrofonsperre`). Standard aus.
 * @property kameraBeiSperre Die Diebstahl-Sperre #29 schaltet zusätzlich die Kamera global ab (`camera_dpm` als
 *   Laufzeitwirkung, `setCameraDisabled`) und beim Entsperren wieder an (`kern/automatik/Kamerasperre`); steht
 *   `camera_dpm` selbst im Soll, ist die Kamera ohnehin aus und die Einstellung wirkungslos. Standard aus.
 * @property frpKonten E-54 (M7 Dl. 2): Google-**Konto-IDs** für `frp_policy` (`FactoryResetProtectionPolicy`,
 *   numerisch – nicht die E-Mail [Wissen]); ohne Eintrag lässt die Stufe `frp_policy` aus. Höchstens [FRP_KONTEN_MAX].
 * @property organisationsname 0.9.7 (Offen 22): Soll-Wert für `organization_name` – der Name im System-Satz „Dieses
 *   Gerät wird von <Name> verwaltet“ auf dem Sperrbildschirm; leer = Systemstandard (am Gerät `null`). Regeln und
 *   Grenzen: [Anzeigetexte]. **Nutzerdaten**: [toString] zeigt nur die Länge.
 * @property sperrbildschirmText 0.9.7 (Offen 22): Soll-Wert für `lockscreen_info` (eigener Sperrbildschirm-Text,
 *   `setDeviceOwnerLockScreenInfo`), höchstens [Anzeigetexte.ZEILEN_MAX] Zeilen; leer = Systemstandard. **Nutzerdaten**
 *   wie [organisationsname].
 * @property wlanNetznamen **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026, Plan E-113):** der
 *   WLAN-Wächter prüft Netznamen und gespeicherte WLANs („Netznamen prüfen“, Standortrecht vom Nutzer erteilt).
 *   Standard aus; einschalten nur auf der WLAN-Seite (eine Verschärfung: ohne PIN, nach dem Android-Dialog),
 *   ausschalten nur mit frischer PIN (`:app/Wlanortdienst`). Keine Katalog-ID, keine Maßnahme.
 * @property wlanHintergrund **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114):** „Auch im
 *   Hintergrund prüfen“ – die zweite Stufe von [wlanNetznamen] (Recht „Immer zulassen“ vom Nutzer erteilt). Standard
 *   aus; einschalten ohne PIN (Verschärfung), ausschalten mit frischer PIN; das Ausschalten von [wlanNetznamen]
 *   schaltet sie mit aus. Keine Katalog-ID, keine Maßnahme.
 */
data class Einstellwerte(
    val starkeAuthStunden: Int = 4,
    val sperrzeitSekunden: Int = 60,
    val komplexitaet: Komplexitaet = Komplexitaet.HOCH,
    val updatefenster: Updatefenster = Updatefenster(FENSTER_START, FENSTER_ENDE),
    val dnsHost: String = "dns.quad9.net",
    val eingabeFreigabe: Set<String> = emptySet(),
    val inaktivitaetMinuten: Int = INAKTIVITAET_STANDARD,
    val neustartMinute: Int = NEUSTART_STANDARD,
    val usbHardware: Boolean = false,
    val fehlversuchSchwelle: Int = FEHLVERSUCHE_STANDARD,
    val simNotschalter: Boolean = false,
    val offlineSchwellen: Set<Int> = emptySet(),
    val funkAusWlan: Boolean = false,
    val funkAusBt: Boolean = false,
    val funkAusMinuten: Int = FUNK_AUS_STANDARD,
    val hotspotBeiSperre: Boolean = false,
    val mikrofonBeiSperre: Boolean = false,
    val kameraBeiSperre: Boolean = false,
    val frpKonten: List<String> = emptyList(),
    val organisationsname: String = "",
    val sperrbildschirmText: String = "",
    val wlanNetznamen: Boolean = false,
    val wlanHintergrund: Boolean = false,
) {
    /** Erster Mangel oder `null` = gültig. */
    fun mangel(): Wertmangel? = richtlinienMangel() ?: automatikMangel()

    /** Werte der Richtlinien (E-43) und FRP-Konten (E-54). */
    private fun richtlinienMangel(): Wertmangel? = when {
        starkeAuthStunden !in STARKE_AUTH_STUNDEN -> Wertmangel.STARKE_AUTH
        sperrzeitSekunden !in SPERRZEIT_SEKUNDEN -> Wertmangel.SPERRZEIT
        updatefenster !in UPDATEFENSTER -> Wertmangel.UPDATEFENSTER
        !hostGueltig(dnsHost) -> Wertmangel.DNS_HOST
        eingabeFreigabe.any { !paketGueltig(it) } -> Wertmangel.PAKET
        !frpKontenGueltig(frpKonten) -> Wertmangel.FRP_KONTO
        Anzeigetexte.mangelName(organisationsname) != null -> Wertmangel.ORGANISATIONSNAME
        Anzeigetexte.mangelText(sperrbildschirmText) != null -> Wertmangel.SPERRBILDSCHIRM_TEXT
        else -> null
    }

    /** Werte der Automatiken (M5). */
    private fun automatikMangel(): Wertmangel? = when {
        inaktivitaetMinuten !in INAKTIVITAET_MINUTEN -> Wertmangel.INAKTIVITAET
        neustartMinute !in NEUSTART_MINUTEN -> Wertmangel.NEUSTARTZEIT
        fehlversuchSchwelle !in FEHLVERSUCHE -> Wertmangel.FEHLVERSUCHE
        !OFFLINE_MINUTEN.containsAll(offlineSchwellen) -> Wertmangel.OFFLINE
        funkAusMinuten !in FUNK_AUS_MINUTEN -> Wertmangel.FUNK_AUS
        else -> null
    }

    /** Katalog-IDs, deren Maßnahme einen Wert liest, der sich zwischen diesen Werten und [neu] unterscheidet. */
    fun betroffen(neu: Einstellwerte): Set<KatalogId> = buildSet {
        if (starkeAuthStunden != neu.starkeAuthStunden) add(STARKE_AUTH)
        if (sperrzeitSekunden != neu.sperrzeitSekunden) add(SPERRZEIT)
        if (komplexitaet != neu.komplexitaet) add(KOMPLEXITAET)
        if (updatefenster != neu.updatefenster) add(UPDATES)
        if (dnsHost != neu.dnsHost) add(DNS)
        if (eingabeFreigabe != neu.eingabeFreigabe) add(EINGABE)
        if (frpKonten != neu.frpKonten) add(FRP)
        if (organisationsname != neu.organisationsname) add(ORGANISATIONSNAME_ID)
        if (sperrbildschirmText != neu.sperrbildschirmText) add(SPERRBILDSCHIRM_ID)
    }.toSortedSet()

    /**
     * B-07 (Lost Update): Diese (frisch gelesenen) Werte, aber mit genau den Feldern aus [neu], die sich gegenüber
     * [basis] – dem Stand, auf dem die Oberfläche aufgebaut hat – geändert haben. Ein Feld, das die Seite nicht
     * angefasst hat, behält so den aktuellen Wert, auch wenn er sich seit dem Laden der Seite geändert hat.
     */
    fun mitAenderungen(basis: Einstellwerte, neu: Einstellwerte): Einstellwerte = copy(
        starkeAuthStunden = wahl(basis.starkeAuthStunden, neu.starkeAuthStunden, starkeAuthStunden),
        sperrzeitSekunden = wahl(basis.sperrzeitSekunden, neu.sperrzeitSekunden, sperrzeitSekunden),
        komplexitaet = wahl(basis.komplexitaet, neu.komplexitaet, komplexitaet),
        updatefenster = wahl(basis.updatefenster, neu.updatefenster, updatefenster),
        dnsHost = wahl(basis.dnsHost, neu.dnsHost, dnsHost),
        eingabeFreigabe = wahl(basis.eingabeFreigabe, neu.eingabeFreigabe, eingabeFreigabe),
        inaktivitaetMinuten = wahl(basis.inaktivitaetMinuten, neu.inaktivitaetMinuten, inaktivitaetMinuten),
        neustartMinute = wahl(basis.neustartMinute, neu.neustartMinute, neustartMinute),
        usbHardware = wahl(basis.usbHardware, neu.usbHardware, usbHardware),
        fehlversuchSchwelle = wahl(basis.fehlversuchSchwelle, neu.fehlversuchSchwelle, fehlversuchSchwelle),
        simNotschalter = wahl(basis.simNotschalter, neu.simNotschalter, simNotschalter),
        offlineSchwellen = wahl(basis.offlineSchwellen, neu.offlineSchwellen, offlineSchwellen),
        funkAusWlan = wahl(basis.funkAusWlan, neu.funkAusWlan, funkAusWlan),
        funkAusBt = wahl(basis.funkAusBt, neu.funkAusBt, funkAusBt),
        funkAusMinuten = wahl(basis.funkAusMinuten, neu.funkAusMinuten, funkAusMinuten),
        hotspotBeiSperre = wahl(basis.hotspotBeiSperre, neu.hotspotBeiSperre, hotspotBeiSperre),
        mikrofonBeiSperre = wahl(basis.mikrofonBeiSperre, neu.mikrofonBeiSperre, mikrofonBeiSperre),
        kameraBeiSperre = wahl(basis.kameraBeiSperre, neu.kameraBeiSperre, kameraBeiSperre),
        frpKonten = wahl(basis.frpKonten, neu.frpKonten, frpKonten),
        organisationsname = wahl(basis.organisationsname, neu.organisationsname, organisationsname),
        sperrbildschirmText = wahl(basis.sperrbildschirmText, neu.sperrbildschirmText, sperrbildschirmText),
        wlanNetznamen = wahl(basis.wlanNetznamen, neu.wlanNetznamen, wlanNetznamen),
        wlanHintergrund = wahl(basis.wlanHintergrund, neu.wlanHintergrund, wlanHintergrund),
    )

    private fun <T> wahl(basis: T, neu: T, aktuell: T): T = if (neu != basis) neu else aktuell

    /** Ist der Anzeigetext der ID [id] (`organization_name`, `lockscreen_info`) leer = Systemstandard? */
    fun anzeigeLeer(id: KatalogId): Boolean = when (id) {
        ORGANISATIONSNAME_ID -> organisationsname.isEmpty()
        SPERRBILDSCHIRM_ID -> sperrbildschirmText.isEmpty()
        else -> false
    }

    /**
     * Protokoll-Zusatz zu einer Wertänderung auf [neu]: je geänderten Anzeigetext der [Anzeigetexte.vermerk] (Länge und
     * Prüfwert, **nie** der Klartext – Muster E-105…E-110); leer, wenn sich keiner geändert hat.
     */
    fun anzeigevermerk(neu: Einstellwerte): String = buildString {
        if (organisationsname != neu.organisationsname) {
            append(" · Organisationsname ").append(Anzeigetexte.vermerk(neu.organisationsname))
        }
        if (sperrbildschirmText != neu.sperrbildschirmText) {
            append(" · Sperrbildschirm-Text ").append(Anzeigetexte.vermerk(neu.sperrbildschirmText))
        }
    }

    /**
     * Ohne die Anzeigetexte im Klartext (Nutzerdaten, Muster E-105…E-110): `Einstellwerte` landet in Debug-Logs,
     * Testmeldungen und Ausnahmetexten – dort steht nur der [Anzeigetexte.vermerk] (Länge und Prüfwert).
     */
    override fun toString(): String = "Einstellwerte(starkeAuthStunden=$starkeAuthStunden, " +
        "sperrzeitSekunden=$sperrzeitSekunden, komplexitaet=$komplexitaet, updatefenster=$updatefenster, " +
        "dnsHost=$dnsHost, eingabeFreigabe=$eingabeFreigabe, inaktivitaetMinuten=$inaktivitaetMinuten, " +
        "neustartMinute=$neustartMinute, usbHardware=$usbHardware, fehlversuchSchwelle=$fehlversuchSchwelle, " +
        "simNotschalter=$simNotschalter, offlineSchwellen=$offlineSchwellen, funkAusWlan=$funkAusWlan, " +
        "funkAusBt=$funkAusBt, funkAusMinuten=$funkAusMinuten, hotspotBeiSperre=$hotspotBeiSperre, " +
        "mikrofonBeiSperre=$mikrofonBeiSperre, kameraBeiSperre=$kameraBeiSperre, frpKonten=${frpKonten.size} Konten, " +
        "organisationsname=${Anzeigetexte.vermerk(organisationsname)}, " +
        "sperrbildschirmText=${Anzeigetexte.vermerk(sperrbildschirmText)}, wlanNetznamen=$wlanNetznamen, " +
        "wlanHintergrund=$wlanHintergrund)"

    companion object {
        val STARKE_AUTH: KatalogId = KatalogId("strong_auth_timeout")
        val SPERRZEIT: KatalogId = KatalogId("max_time_to_lock")
        val KOMPLEXITAET: KatalogId = KatalogId("required_password_complexity")
        val UPDATES: KatalogId = KatalogId("system_updates")
        val DNS: KatalogId = KatalogId("private_dns_enforced")
        val EINGABE: KatalogId = KatalogId("accessibility_ime_allowlist")

        /** E-54: `frp_policy` – Wert sind die FRP-Konten (eigene Seite, nicht in [IDS]). */
        val FRP: KatalogId = KatalogId("frp_policy")

        /** 0.9.7: `organization_name` – Wert ist [organisationsname] (Seite „Anzeige auf dem Sperrbildschirm“). */
        val ORGANISATIONSNAME_ID: KatalogId = KatalogId("organization_name")

        /** 0.9.7: `lockscreen_info` – Wert ist [sperrbildschirmText] (eigene Seite, nicht in [IDS]). */
        val SPERRBILDSCHIRM_ID: KatalogId = KatalogId("lockscreen_info")

        /** Alle IDs mit einstellbarem Wert auf der Seite Maßnahmenwerte. */
        val IDS: Set<KatalogId> = sortedSetOf(STARKE_AUTH, SPERRZEIT, KOMPLEXITAET, UPDATES, DNS, EINGABE)

        /** Die beiden IDs der Seite „Anzeige auf dem Sperrbildschirm“ (0.9.7), getrennt von [IDS] wie [FRP]. */
        val ANZEIGE_IDS: Set<KatalogId> = sortedSetOf(ORGANISATIONSNAME_ID, SPERRBILDSCHIRM_ID)

        /** Android: 1 h bis 72 h (`setRequiredStrongAuthTimeout`). */
        val STARKE_AUTH_STUNDEN: List<Int> = listOf(1, 2, 4, 8, 24, 72)
        val SPERRZEIT_SEKUNDEN: List<Int> = listOf(15, 30, 60, 120, 300, 600)
        val UPDATEFENSTER: List<Updatefenster> = listOf(
            Updatefenster(0, 120),
            Updatefenster(120, 240),
            Updatefenster(240, 360),
            Updatefenster(1320, 0),
        )

        private val HOST = Regex("^(?=.{4,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}$")
        private val PAKET = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

        /** Warden `WardenSettings.INACTIVITY_REBOOT`: 10 min bis 72 h. */
        val INAKTIVITAET_MINUTEN: List<Int> = listOf(10, 30, 60, 120, 240, 480, 720, 1440, 4320)
        const val INAKTIVITAET_STANDARD: Int = 480

        /** Volle Stunden (Android bündelt den inexakten Alarm ohnehin um bis zu etwa eine Stunde). */
        val NEUSTART_MINUTEN: List<Int> = (0..23).map { it * 60 }
        const val NEUSTART_STANDARD: Int = 240

        /** Warden `LOCKSCREEN_FAILED_THRESHOLD`. */
        val FEHLVERSUCHE: List<Int> = listOf(3, 4, 5, 7, 10)
        const val FEHLVERSUCHE_STANDARD: Int = 5

        /** Warden `RuleEngine.Trigger.OFFLINE_FOR`: 15/30/60/120 min. */
        val OFFLINE_MINUTEN: List<Int> = listOf(15, 30, 60, 120)

        /** Warden `RADIO_OFF_DELAY` ohne die Testwerte in Sekunden (Debug: `funk_aus_jetzt`). */
        val FUNK_AUS_MINUTEN: List<Int> = listOf(1, 5, 15, 30, 60, 120)
        const val FUNK_AUS_STANDARD: Int = 15

        /**
         * Bekannte DoT-Anbieter für die Auswahl in der Oberfläche (offizielle Hostnamen; eigene Adressen bleiben
         * möglich). Alle Hosts müssen [hostGueltig] sein (Test `EinstellwerteTest`).
         */
        val DNS_ANBIETER: List<DnsAnbieter> = listOf(
            DnsAnbieter("Quad9", "dns.quad9.net"),
            DnsAnbieter("Cloudflare", "1dot1dot1dot1.cloudflare-dns.com"),
            DnsAnbieter("Google", "dns.google"),
            DnsAnbieter("AdGuard", "dns.adguard-dns.com"),
            DnsAnbieter("Mullvad", "dns.mullvad.net"),
            DnsAnbieter("NextDNS", "dns.nextdns.io"),
        )

        fun hostGueltig(h: String): Boolean = HOST.matches(h)

        /** Ist [host] einer der bekannten Anbieter ([DNS_ANBIETER])? */
        fun istBekannterDnsHost(host: String): Boolean = DNS_ANBIETER.any { it.host == host }

        /** Google-Konto-ID: nur Ziffern, 1…[FRP_ID_MAX] Stellen [Wissen: die Gaia-ID hat meist 21 Stellen]. */
        fun frpKontoGueltig(id: String): Boolean = id.length in 1..FRP_ID_MAX && id.all { it in '0'..'9' }

        /** Höchstens [FRP_KONTEN_MAX] gültige IDs, keine doppelt. */
        fun frpKontenGueltig(ids: List<String>): Boolean =
            ids.size <= FRP_KONTEN_MAX && ids.toSet().size == ids.size && ids.all(::frpKontoGueltig)

        const val FRP_ID_MAX: Int = 30
        const val FRP_KONTEN_MAX: Int = 5

        fun paketGueltig(p: String): Boolean = p.length <= PAKET_MAX && PAKET.matches(p)

        private const val PAKET_MAX = 255
        private const val FENSTER_START = 120
        private const val FENSTER_ENDE = 240
    }
}

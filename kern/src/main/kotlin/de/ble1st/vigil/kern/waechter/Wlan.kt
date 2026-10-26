package de.ble1st.vigil.kern.waechter

// ---------------------------------------------------------------------------------------------------------------
// F-WLAN-Wächter (1.1.0, Nutzerauftrag 25.10.2026, Vorschlag Nr. 20: Evil-Twin-/unsicheres-WLAN-Wächter)
// ---------------------------------------------------------------------------------------------------------------

/**
 * **F-WLAN-Wächter (1.1.0): Sicherheitsart einer WLAN-Verbindung** – lesbares Etikett statt der Plattform-Konstante
 * `WifiInfo.SECURITY_TYPE_*` (API 31, `getCurrentSecurityType()`; die Wache in `:laufzeit` übersetzt). [text] ist der
 * Kern-Wert der Nutzlast `sicherheit` (die Oberfläche übersetzt ihn), [kuerzel] steht in der Grundlinie (nie ändern),
 * [rang] ordnet die Stärke (−1 = unbekannt, nie vergleichbar): offen < WEP < OWE < Personal < WPA3/Enterprise.
 */
enum class Wlansicherheit(val text: String, val kuerzel: String, val rang: Int) {
    /** Ohne Verschlüsselung (`SECURITY_TYPE_OPEN`). */
    OFFEN("offen", "o", 0),

    /** WEP (`SECURITY_TYPE_WEP`) – gilt seit Jahren als gebrochen. */
    WEP("WEP", "w", 1),

    /** „Enhanced Open“ (`SECURITY_TYPE_OWE`): verschlüsselt, aber ohne Anmeldung (jeder Betreiber ist „das Netz“). */
    OWE("Enhanced Open (OWE)", "e", 2),

    /** WPA/WPA2-Personal (`SECURITY_TYPE_PSK`). */
    PSK("WPA/WPA2-Personal", "p", 3),

    /** WAPI-PSK (`SECURITY_TYPE_WAPI_PSK`). */
    WAPI_PSK("WAPI-PSK", "a", 3),

    /** WPA3-Personal (`SECURITY_TYPE_SAE`). */
    SAE("WPA3-Personal", "s", 4),

    /** WPA/WPA2-Enterprise (`SECURITY_TYPE_EAP`). */
    EAP("WPA/WPA2-Enterprise", "x", 4),

    /** WAPI mit Zertifikat (`SECURITY_TYPE_WAPI_CERT`). */
    WAPI_CERT("WAPI-CERT", "c", 4),

    /** Passpoint (`SECURITY_TYPE_PASSPOINT_R1_R2`, `_R3`, `SECURITY_TYPE_OSEN`). */
    PASSPOINT("Passpoint", "h", 4),

    /** Wi-Fi Easy Connect (`SECURITY_TYPE_DPP`). */
    DPP("Wi-Fi Easy Connect (DPP)", "d", 4),

    /** WPA3-Enterprise (`SECURITY_TYPE_EAP_WPA3_ENTERPRISE`). */
    EAP_WPA3("WPA3-Enterprise", "y", 5),

    /** WPA3-Enterprise 192-Bit (`SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT`). */
    EAP_192("WPA3-Enterprise 192-Bit", "z", 6),

    /** `SECURITY_TYPE_UNKNOWN` oder ein Wert, den diese Version nicht kennt. */
    UNBEKANNT("unbekannt", "?", -1),
    ;

    /** Ohne brauchbare Verschlüsselung: offen oder WEP. */
    val unsicher: Boolean get() = this == OFFEN || this == WEP

    /** Eine Verbindung damit ist ein Befund des Wächters (offen, WEP, OWE). */
    val meldbar: Boolean get() = unsicher || this == OWE

    /** Schwächer als [o] (beide bekannt). */
    fun schwaecherAls(o: Wlansicherheit): Boolean = rang >= 0 && o.rang >= 0 && rang < o.rang

    companion object {
        fun zu(kuerzel: String?): Wlansicherheit? = entries.firstOrNull { it.kuerzel == kuerzel }

        /** Die Art zum Kern-Wert der Nutzlast; `null` = unbekannt. */
        fun ausText(t: String?): Wlansicherheit? = entries.firstOrNull { it.text == t }
    }
}

/**
 * **F-WLAN-Wächter: Frequenzband** aus `WifiInfo.getFrequency()` (MHz) – Grenzen wie `ScanResult.BAND_*_START/END_FREQ`
 * (2412–2484, 5160–5885 (mit 4,9-GHz-Kanälen ab 4900), 5955–7115, 58320–70200). [text] ist der Kern-Wert der Nutzlast
 * `band`.
 */
enum class Wlanband(val text: String, val kuerzel: String) {
    GHZ_2("2,4 GHz", "2"),
    GHZ_5("5 GHz", "5"),
    GHZ_6("6 GHz", "6"),
    GHZ_60("60 GHz", "60"),
    ;

    companion object {
        fun zu(kuerzel: String?): Wlanband? = entries.firstOrNull { it.kuerzel == kuerzel }

        /** Das Band zu einer Frequenz; `null` = unbekannt (−1, 0) oder außerhalb der Bänder. */
        fun aus(mhz: Int?): Wlanband? = when (mhz) {
            null -> null
            in BAND_2_VON..BAND_2_BIS -> GHZ_2
            in BAND_5_VON..BAND_5_BIS -> GHZ_5
            in BAND_6_VON..BAND_6_BIS -> GHZ_6
            in BAND_60_VON..BAND_60_BIS -> GHZ_60
            else -> null
        }

        private const val BAND_2_VON = 2_400
        private const val BAND_2_BIS = 2_500
        private const val BAND_5_VON = 4_900
        private const val BAND_5_BIS = 5_900
        private const val BAND_6_VON = 5_925
        private const val BAND_6_BIS = 7_125
        private const val BAND_60_VON = 58_000
        private const val BAND_60_BIS = 70_200
    }
}

/**
 * **F-WLAN-Wächter: WLAN-Standard** aus `WifiInfo.getWifiStandard()` (`ScanResult.WIFI_STANDARD_*`, API 30). [text] ist
 * der Kern-Wert der Nutzlast `wlanstandard` (Fachbegriffe, in beiden Sprachen gleich, trotzdem als Ressource).
 */
enum class Wlanstandard(val text: String, val kuerzel: String) {
    ALT("802.11a/b/g", "l"),
    N("Wi-Fi 4 (802.11n)", "4"),
    AC("Wi-Fi 5 (802.11ac)", "5"),
    AX("Wi-Fi 6 (802.11ax)", "6"),
    AD("WiGig (802.11ad)", "g"),
    BE("Wi-Fi 7 (802.11be)", "7"),
    ;

    companion object {
        fun zu(kuerzel: String?): Wlanstandard? = entries.firstOrNull { it.kuerzel == kuerzel }
    }
}

/**
 * **F-WLAN-Wächter: Einordnung** (rein): Netzschlüssel und Netzname.
 *
 * Der **Netzname (SSID) ist personenbezogen** – der Name des Heimnetzes verrät den Ort. Vigil speichert ihn **nie**
 * im Klartext: der Schlüssel ist ein Prüfwert (HMAC-SHA256 unter dem gerätelokalen Schlüssel [Pruefsalz], 16 Hex) über
 * `wlan|<SSID>` – wie Konten- und Bluetooth-Schlüssel. **Ohne Standortrecht** gibt Android den Namen nicht heraus
 * (`WifiInfo.getSSID()` liefert dann `<unknown ssid>`, die Wache macht daraus `null`) – dann gibt es keinen Schlüssel.
 * Mit dem optionalen Standortrecht (F-WLAN-Standortrecht, 1.1.11) gilt derselbe Schlüssel für die Verbindung und die
 * gespeicherten WLANs ([Wlankonfiguration.schluessel]).
 */
object Wlaneinordnung {
    /** `WifiManager.UNKNOWN_SSID` – so meldet Android einen geschwärzten Netznamen. */
    const val UNBEKANNTE_SSID: String = "<unknown ssid>"

    private const val PRAEFIX = "wlan|"

    /**
     * Der Netzname ohne die Anführungszeichen, die `WifiInfo.getSSID()` um UTF-8-Namen setzt; `null` = nicht lesbar
     * (leer oder [UNBEKANNTE_SSID]). Nicht-UTF-8-Namen liefert Android als Hex ohne Anführungszeichen – sie bleiben so.
     */
    fun name(roh: String?): String? {
        val t = roh?.trim().orEmpty()
        val ohne = if (t.length >= 2 && t.startsWith('"') && t.endsWith('"')) t.substring(1, t.length - 1) else t
        return ohne.takeIf { it.isNotEmpty() && t != UNBEKANNTE_SSID }
    }

    /** Der Netzschlüssel (Prüfwert) zu einem lesbaren Namen. */
    fun schluessel(name: String): String = pruefwert(PRAEFIX + name)
}

/**
 * **F-WLAN-Wächter: eine WLAN-Verbindung, wie die Wache sie sieht** (`ConnectivityManager.NetworkCallback` auf
 * `TRANSPORT_WIFI`, `:laufzeit/Wlanwache`) – Felder, die Android **ohne Standortrecht** herausgibt (Teilbericht
 * `docs/changelog-teile/1.1.0-wlan-waechter.md` §2); nur [ssid] und [netzId] brauchen das optionale Standortrecht
 * (F-WLAN-Standortrecht, 1.1.11, `docs/changelog-teile/1.1.11-wlan-standort.md`).
 *
 * @property netz `Network.getNetworkHandle()` – Kennung dieser Verbindung (bleibt über einen Neustart von Vigil
 *   gleich, wechselt bei jeder neuen Verbindung; nach einem Geräteneustart kann sie wiederkehren ⇒ zusammen mit
 *   `BOOT_COUNT`). Keine Netz- oder Geräteadresse.
 * @property sicherheit `WifiInfo.getCurrentSecurityType()`.
 * @property seitLaufMs seit wann verbunden (`elapsedRealtime`, Rückruf `onAvailable`); bei einer schon bei der
 *   Anmeldung bestehenden Verbindung die Anmeldung (I-1, 1.1.1: Beginn unbekannt, gezählt ab der Anmeldung).
 * @property bekannt das Verbinden kam als Rückruf; `false` = schon bei der Anmeldung verbunden (Beginn unbekannt).
 * @property gesperrt Gerät beim Verbinden gesperrt (`isDeviceLocked` im Rückruf); `null` = unbekannt.
 * @property aus Bildschirm beim Verbinden aus.
 * @property validiert `NET_CAPABILITY_VALIDATED` (Internet geprüft).
 * @property anmeldeseite `NET_CAPABILITY_CAPTIVE_PORTAL` (das Netz verlangt eine Anmeldeseite).
 * @property ssid der Netzname, **nur** wenn Android ihn herausgibt (ohne Standortrecht nie; mit Standortrecht
 *   – F-WLAN-Standortrecht, 1.1.11 – nur solange Vigil im Vordergrund ist) – nur im Speicher, nie gespeichert, nie im
 *   Protokoll; [toString] zeigt ihn nicht.
 * @property endeLaufMs nur bei getrennten Verbindungen: wann getrennt (`onLost`).
 * @property netzId **F-WLAN-Standortrecht (1.1.11):** `WifiInfo.getNetworkId()` – die gespeicherte Konfiguration,
 *   über die das Gerät verbunden ist (Zuordnung Verbindung ↔ [Wlankonfiguration]); wie der Name nur mit Standortrecht,
 *   sonst `null`. Nie gespeichert.
 */
data class Wlanverbindung(
    val netz: Long,
    val sicherheit: Wlansicherheit,
    val seitLaufMs: Long,
    val bekannt: Boolean = true,
    val gesperrt: Boolean? = null,
    val aus: Boolean? = null,
    val frequenzMhz: Int? = null,
    val standard: Wlanstandard? = null,
    val validiert: Boolean? = null,
    val anmeldeseite: Boolean? = null,
    val ssid: String? = null,
    val endeLaufMs: Long? = null,
    val netzId: Int? = null,
) {
    val band: Wlanband? get() = Wlanband.aus(frequenzMhz)

    /** Netzschlüssel (Prüfwert des Namens); `null` = Name nicht lesbar (ohne Standortrecht immer). */
    val schluessel: String? get() = Wlaneinordnung.name(ssid)?.let(Wlaneinordnung::schluessel)

    override fun toString(): String = "Wlanverbindung(netz=$netz, sicherheit=$sicherheit, seit=$seitLaufMs, " +
        "bekannt=$bekannt, gesperrt=$gesperrt, aus=$aus, frequenz=$frequenzMhz, standard=$standard, " +
        "validiert=$validiert, anmeldeseite=$anmeldeseite, name=${if (ssid == null) "nicht lesbar" else "‹lesbar›"}, " +
        "ende=$endeLaufMs, netzId=$netzId)"

    /** Ohne Netzname und `networkId` – so, wie Android die Verbindung ohne Standortrecht herausgibt. */
    fun ohneOrt(): Wlanverbindung = if (ssid == null && netzId == null) this else copy(ssid = null, netzId = null)
}

/**
 * **F-WLAN-Wächter: was der Leser sieht.**
 *
 * @property verbindungen die WLAN-Verbindungen jetzt; `null` = Wache nicht angemeldet ⇒ Ausfall.
 * @property getrennt die zuletzt getrennten Verbindungen (Wache, höchstens 16, älteste zuerst) – genaues Ende für
 *   das Flattern (Wiederverbindung binnen 10 s zählt einmal).
 * @property mindestWirksam `DevicePolicyManager.getMinimumRequiredWifiSecurityLevel() >= WIFI_SECURITY_PERSONAL`
 *   (Stand am Gerät, egal wer ihn setzte); ob `wifi_min_security` im **Soll** steht, gibt `:app/Dienste` mit.
 * @property konfigsperreWirksam `UserManager.hasUserRestriction(DISALLOW_ADD_WIFI_CONFIG)`.
 * @property boot `BOOT_COUNT` (−1 = unbekannt).
 * @property bereit **I-1 (Feature-Test 1, 1.1.1):** die Wache hat den ersten vollständigen Rückruf-Stand nach ihrer
 *   Anmeldung ([Wlanrueckrufe.bereit]); `false` ⇒ der Lauf wartet (keine Grundlinie, keine Meldung, kein Ausfall), die
 *   Wache reiht den Nachlauf selbst ein.
 * @property ort **F-WLAN-Standortrecht (1.1.11):** Schalter „Netznamen prüfen“, Recht, Standortfunktion und die
 *   gespeicherten WLANs; `null` = nicht angegeben (Debug-Lagen, ältere Tests) – die Betriebsart bleibt dann, wie sie
 *   in der Grundlinie steht.
 */
data class Wlanlage(
    val verbindungen: List<Wlanverbindung>?,
    val getrennt: List<Wlanverbindung> = emptyList(),
    val mindestWirksam: Boolean? = null,
    val konfigsperreWirksam: Boolean? = null,
    val boot: Long = -1L,
    val bereit: Boolean = true,
    val ort: Wlanort? = null,
)

/**
 * **F-WLAN-Wächter: der Stand der Wache** (`:laufzeit/Wlanwache.stand`) für den Leser.
 *
 * @property verbindungen die Verbindungen jetzt; `null` = Rückruf nicht angemeldet ⇒ Ausfall.
 * @property getrennt die zuletzt getrennten Verbindungen (älteste zuerst).
 * @property bereit **I-1 (Feature-Test 1, 1.1.1):** Android hat nach der Anmeldung die Rückrufe der schon bestehenden
 *   Verbindungen geliefert (Anmeldefenster vorbei und jede bei der Anmeldung bestehende WLAN-Verbindung mit ihren
 *   Fähigkeiten gemeldet, höchstens bis zur Obergrenze der Wache). Vorher sähe ein Lauf „keine WLAN-Verbindung“ – die
 *   danach eintreffende, längst bestehende Verbindung wäre „neu“ (Fehlalarm im Erstlauf).
 */
data class Wlanrueckrufe(
    val verbindungen: List<Wlanverbindung>?,
    val getrennt: List<Wlanverbindung> = emptyList(),
    val bereit: Boolean = true,
)

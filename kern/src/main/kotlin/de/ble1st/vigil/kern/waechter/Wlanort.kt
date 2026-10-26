package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe

// ---------------------------------------------------------------------------------------------------------------
// F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113): Betriebsart „Netznamen prüfen“
// und die gespeicherten WLANs. Nie ein Netzname im Klartext außerhalb des Speichers – Netze nur als Prüfwert.
// ---------------------------------------------------------------------------------------------------------------

/**
 * **F-WLAN-Standortrecht (1.1.11): Betriebsart „Netznamen prüfen“** – aus dem Schalter in Vigil, dem vom Nutzer im
 * Android-Dialog erteilten Recht `ACCESS_FINE_LOCATION` und der geräteweiten Standortfunktion. [kuerzel] steht in der
 * Grundlinie (nie ändern).
 */
enum class Wlanortbetrieb(val kuerzel: String) {
    /** In Vigil nicht eingeschaltet (Standard) – der Wächter arbeitet wie bis 1.1.10, ohne Netznamen. */
    AUS("a"),

    /** Eingeschaltet, genaues Standortrecht erteilt, Standortfunktion an – Netznamen, sobald Android sie herausgibt. */
    AKTIV("o"),

    /** Eingeschaltet, aber das genaue Standortrecht fehlt (außerhalb von Vigil entzogen oder nur „ungefähr“). */
    OHNE_RECHT("r"),

    /** Eingeschaltet, Recht erteilt, aber die Standortfunktion ist geräteweit aus – Vigil schaltet sie nie ein. */
    STANDORT_AUS("s"),
    ;

    /** Eingeschaltet, aber Android gibt keine Netznamen heraus. */
    val eingeschraenkt: Boolean get() = this == OHNE_RECHT || this == STANDORT_AUS

    companion object {
        fun zu(kuerzel: String?): Wlanortbetrieb? = entries.firstOrNull { it.kuerzel == kuerzel }
    }
}

/**
 * **F-WLAN-Standortrecht (1.1.11): ein gespeichertes WLAN**, wie der Leser es aus `WifiManager.getConfiguredNetworks()`
 * liest – nur mit Standortrecht, eingeschalteter Standortfunktion und solange Vigil im Vordergrund ist (sonst gibt
 * Android still eine leere Liste). Android liefert je Sicherheitsart einer Konfiguration einen Eintrag
 * (`WifiConfigurationUtil.convertMultiTypeConfigsToLegacyConfigs`, etwa WPA2 + WPA3 durch das Auto-Upgrade); der
 * Leser fasst sie je `networkId` zusammen.
 *
 * @property netzId `WifiConfiguration.networkId` – gilt nur für diesen Gerätestart (Android vergibt sie beim Laden
 *   neu); dient der Zuordnung Verbindung ↔ Konfiguration im Speicher, gespeichert wird sie nie.
 * @property ssid der Netzname – **nur im Speicher**, nie gespeichert, nie im Protokoll; [toString] zeigt ihn nicht.
 * @property sicherheiten die Sicherheitsarten dieser Konfiguration.
 * @property festeMac `getMacRandomizationSetting() == RANDOMIZATION_NONE` (die echte Geräte-MAC – Tracking über
 *   Orte hinweg); `null` = nicht lesbar.
 */
data class Wlankonfiguration(
    val netzId: Int,
    val ssid: String?,
    val sicherheiten: Set<Wlansicherheit>,
    val festeMac: Boolean? = null,
) {
    /** Netzschlüssel (Prüfwert des Namens); `null` = Name nicht lesbar. */
    val schluessel: String? get() = Wlaneinordnung.name(ssid)?.let(Wlaneinordnung::schluessel)

    /** Die schwächste bekannte Sicherheitsart – so verbindet sich das Gerät im schlechtesten Fall. */
    val schwaechste: Wlansicherheit
        get() = sicherheiten.filter { it.rang >= 0 }.minByOrNull { it.rang } ?: Wlansicherheit.UNBEKANNT

    /** Eine Konfiguration ab WPA/WPA2-Personal (ihre schwächste Art), also mit Passwort bzw. Anmeldung. */
    val gesichert: Boolean get() = schwaechste.rang >= Wlansicherheit.PSK.rang

    override fun toString(): String = "Wlankonfiguration(netzId=$netzId, name=" +
        "${if (Wlaneinordnung.name(ssid) == null) "nicht lesbar" else "‹lesbar›"}, sicherheiten=$sicherheiten, " +
        "festeMac=$festeMac)"
}

/**
 * **F-WLAN-Standortrecht (1.1.11): was der Leser zum Standortrecht sieht.**
 *
 * @property gewuenscht der Schalter „Netznamen prüfen“ in Vigil (Einstellwert `wlanNetznamen`).
 * @property recht `ACCESS_FINE_LOCATION` erteilt (nur der Nutzer erteilt es, im Android-Dialog oder in den
 *   App-Einstellungen – Vigil nie, Plan §4.1, E-112); `null` = nicht lesbar.
 * @property standortAn die Standortfunktion ist geräteweit an; `null` = nicht lesbar.
 * @property konfigurationen die gespeicherten WLANs, nur bei [Wlanortbetrieb.AKTIV] und nur, wenn Android sie
 *   herausgab; `null` = nicht lesbar (dann bleibt die Grundlinie der Konfigurationen, wie sie ist).
 */
data class Wlanort(
    val gewuenscht: Boolean,
    val recht: Boolean?,
    val standortAn: Boolean?,
    val konfigurationen: List<Wlankonfiguration>? = null,
) {
    val betrieb: Wlanortbetrieb
        get() = when {
            !gewuenscht -> Wlanortbetrieb.AUS
            recht != true -> Wlanortbetrieb.OHNE_RECHT
            standortAn != true -> Wlanortbetrieb.STANDORT_AUS
            else -> Wlanortbetrieb.AKTIV
        }
}

/**
 * **F-WLAN-Standortrecht (1.1.11): Zustandszeilen des Wächters** (Protokoll, keine Mitteilung, keine Reaktion) – der
 * Wächter schreibt je Hinweis eine feste Zeile (`WlanWaechter`).
 */
sealed interface Wlanhinweis {
    /** Die Betriebsart wechselte in [betrieb] (eingeschränkt bzw. wieder aktiv) – entprellt ([WlanBewerter.ORT_MS]). */
    data class Betrieb(val betrieb: Wlanortbetrieb) : Wlanhinweis

    /** Die gespeicherten WLANs wurden zum ersten Mal gelesen und als Grundlinie übernommen (TOFU, kein Alarm). */
    data class KonfigGrundlinie(val anzahl: Int) : Wlanhinweis

    /** Ein nach der Grundlinie gespeichertes WLAN nutzt die echte Geräte-MAC (Prüfwert [netz]). */
    data class FesteMac(val netz: String) : Wlanhinweis
}

/**
 * **F-WLAN-Standortrecht (1.1.11): ein gespeichertes WLAN in der Grundlinie** (Schlüssel `c-<Netzschlüssel>-<Art>`,
 * Art = die schwächste Sicherheitsart der Konfiguration): seit wann bekannt, ob aus der Grundlinie (TOFU), feste MAC
 * und ob als untergeschobener Zwilling gemeldet. Nie Name, BSSID oder `networkId`.
 */
data class Wlankonfigmerkmal(
    val seitWandMs: Long,
    val grundlinie: Boolean,
    val festeMac: Boolean? = null,
    val stufe: Meldestufe? = null,
) {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf(
                "t" to "$seitWandMs", "g" to Merkmalfelder.wahr(grundlinie), "m" to Merkmalfelder.wahr(festeMac),
                "u" to Merkmalfelder.stufe(stufe),
            ),
        )

    companion object {
        fun lesen(t: String): Wlankonfigmerkmal? {
            val f = Merkmalfelder.lesen(t)
            val seit = f["t"]?.toLongOrNull() ?: return null
            return Wlankonfigmerkmal(
                seit, Merkmalfelder.wahr(f["g"]) == true, Merkmalfelder.wahr(f["m"]), Merkmalfelder.stufe(f["u"]),
            )
        }
    }
}

/**
 * **F-WLAN-Standortrecht (1.1.11): Stand der Betriebsart** (Schlüssel [WlanWaechter.ORT]): zuletzt gesehen ([betrieb]),
 * zuletzt als Zeile geschrieben ([gemeldet]) und wann je eingeschränkter Betriebsart zuletzt eine Zeile kam – damit ein
 * Wechsel höchstens einmal je [WlanBewerter.ORT_MS] im Protokoll steht (entprellt, ohne Mitteilungsflut).
 */
data class Wlanortstand(
    val betrieb: Wlanortbetrieb,
    val gemeldet: Wlanortbetrieb? = null,
    val zeilen: Map<Wlanortbetrieb, Long> = emptyMap(),
) {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf("z" to betrieb.kuerzel, "p" to (gemeldet?.kuerzel ?: "")) +
                zeilen.toSortedMap().map { (b, t) -> "t${b.kuerzel}" to "$t" },
        )

    companion object {
        /** Der Stand einer Grundlinie; `null` = noch keiner (erster Lauf ab 1.1.11). */
        fun aus(g: Grundlinie?): Wlanortstand? = g?.namen?.get(WlanWaechter.ORT)?.let(::lesen)

        fun lesen(t: String): Wlanortstand? {
            val f = Merkmalfelder.lesen(t)
            val b = Wlanortbetrieb.zu(f["z"]) ?: return null
            val zeilen = Wlanortbetrieb.entries.mapNotNull { e -> f["t${e.kuerzel}"]?.toLongOrNull()?.let { e to it } }
            return Wlanortstand(b, Wlanortbetrieb.zu(f["p"]), zeilen.toMap())
        }
    }
}

package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe

// ---------------------------------------------------------------------------------------------------------------
// F-WLAN-Wächter (1.1.0): gespeicherte Merkmale des Wächters (Grundlinie `waechter/grundlinien.json`).
// Nie ein Netzname, nie eine BSSID oder MAC – Netze nur als Prüfwert ([Wlaneinordnung.schluessel]).
// ---------------------------------------------------------------------------------------------------------------

/**
 * **F-WLAN-Wächter: warum eine Sitzung nicht gemeldet wurde.** [kurz] steht in der Grundlinie (nie ändern).
 * Sitzungen aus der Grundlinie und vertraute Netze erscheinen weder im Protokoll noch in der Liste.
 */
enum class Wlanohnemeldung(val kurz: String) {
    /** Schon beim ersten Lauf verbunden (TOFU). */
    GRUNDLINIE("b"),

    /** Netz (Schlüssel und Sicherheitsart) mit PIN vertraut – nur mit lesbarem Netznamen möglich. */
    VERTRAUT("v"),

    /**
     * In den letzten 24 h schon (mindestens so hoch) gemeldet – je Netz und Sicherheitsart, ohne lesbaren Namen je
     * Sicherheitsart ([WlanBewerter.DROSSEL_MS]).
     */
    SCHON_GEMELDET("d"),
    ;

    companion object {
        fun zu(kurz: String?): Wlanohnemeldung? = entries.firstOrNull { it.kurz == kurz }
    }
}

/**
 * **F-WLAN-Wächter: Befund einer Meldung `WLAN_ZWILLING`** (Nutzlast `befund`, Kern-Wert – die Oberfläche übersetzt
 * ihn). Alle brauchen einen lesbaren Netznamen (Verlauf je Netzschlüssel, gespeicherte WLANs) – ohne Standortrecht nie.
 */
enum class Wlanbefund(val text: String, val kuerzel: String) {
    /** Ein Netz gleichen Namens war bisher gesichert (ab WPA/WPA2-Personal) und ist jetzt offen, WEP oder OWE. */
    ZWILLING("gleicher Netzname wie ein gesichertes Netz, jetzt ohne Schutz", "z"),

    /** Ein bekanntes Netz nutzt eine schwächere Sicherheitsart als zuvor (etwa WPA2 statt WPA3). */
    HERABSTUFUNG("bekanntes Netz mit schwächerer Sicherheit als zuvor", "h"),

    /**
     * **F-WLAN-Standortrecht (1.1.11):** ein **neu gespeichertes** WLAN ohne Passwort (offen, WEP, OWE) trägt den Namen
     * eines gesicherten Netzes – das eigentliche Evil-Twin-Muster (Teilbericht 1.1.0 §2.4): Android verbindet sich
     * damit von selbst, sobald ein Zugangspunkt den Namen ohne Passwort aussendet. Ohne Verbindung, ohne Lage.
     */
    KONFIGURATION("neu gespeichertes Netz ohne Passwort mit dem Namen eines gesicherten Netzes", "k"),
    ;

    companion object {
        fun zu(kuerzel: String?): Wlanbefund? = entries.firstOrNull { it.kuerzel == kuerzel }

        fun ausText(t: String?): Wlanbefund? = entries.firstOrNull { it.text == t }
    }
}

/**
 * **F-WLAN-Wächter: eine Sitzung** – die zusammenhängende Verbindung mit einem offenen, WEP- oder OWE-Netz (bzw. einem
 * bekannten Netz mit schwächerer Sicherheit). Eine Wiederverbindung binnen [WlanBewerter.FLATTERN_MS] setzt sie fort
 * (Flattern zählt einmal). Offen in der Grundlinie unter `offen-<id>`, beendet in der Liste „letzte unsichere
 * Verbindungen“ unter `l<Beginn>-<id>` (höchstens 20, längstens 30 Tage).
 *
 * @property id `<BOOT_COUNT>-<Network-Handle>` – eine Verbindung, kein Netz.
 * @property schluessel Netzschlüssel (Prüfwert des Namens); `null` = Name nicht lesbar (ohne Standortrecht immer).
 * @property gesperrt Gerät beim Verbinden gesperrt; `null` = unbekannt (schon vor Vigil verbunden).
 * @property anmeldeseite das Netz verlangte eine Anmeldeseite (Captive Portal), zuletzt gesehen.
 * @property mindest `wifi_min_security` im Soll **und** wirksam (bei der Bewertung); `null` = nicht lesbar.
 * @property befund Zwilling bzw. Herabstufung; `null` = nur unsicher.
 * @property frueher die stärkste zuvor gesehene Sicherheitsart dieses Netzes (nur mit [befund]).
 * @property stufe gemeldete Stufe; `null` = nicht gemeldet ([grund]).
 * @property endeLaufMs getrennt (Flatter-Fenster läuft); `null` = verbunden bzw. beendet ([offen] = false).
 */
data class Wlansitzung(
    val id: String,
    val sicherheit: Wlansicherheit,
    val beginnWandMs: Long,
    val sekunden: Long = 0L,
    val schluessel: String? = null,
    val band: Wlanband? = null,
    val standard: Wlanstandard? = null,
    val gesperrt: Boolean? = null,
    val anmeldeseite: Boolean? = null,
    val mindest: Boolean? = null,
    val befund: Wlanbefund? = null,
    val frueher: Wlansicherheit? = null,
    val stufe: Meldestufe? = null,
    val grund: Wlanohnemeldung? = null,
    val offen: Boolean = true,
    val boot: Long = -1L,
    val seitLaufMs: Long = 0L,
    val endeLaufMs: Long? = null,
) {
    /** Schlüssel in der Liste der beendeten Sitzungen (sortiert nach Beginn). */
    val listenschluessel: String
        get() = "${WlanWaechter.LISTE}${beginnWandMs.toString().padStart(BREITE, '0')}-$id"

    /** Kennung zum Vertrauen: `<Netzschlüssel>-<Sicherheitsart>`; `null` = ohne lesbaren Namen kein Vertrauen. */
    val vertrauensschluessel: String? get() = schluessel?.let { "$it-${sicherheit.kuerzel}" }

    val text: String
        get() = Merkmalfelder.schreiben(
            listOf(
                "i" to id, "s" to sicherheit.kuerzel, "t" to "$beginnWandMs", "d" to "$sekunden",
                "k" to schluessel.orEmpty(), "f" to (band?.kuerzel ?: ""), "w" to (standard?.kuerzel ?: ""),
                "g" to Merkmalfelder.wahr(gesperrt), "a" to Merkmalfelder.wahr(anmeldeseite),
                "m" to Merkmalfelder.wahr(mindest), "z" to (befund?.kuerzel ?: ""), "v" to (frueher?.kuerzel ?: ""),
                "u" to Merkmalfelder.stufe(stufe), "r" to (grund?.kurz ?: "-"), "o" to Merkmalfelder.wahr(offen),
                "b" to "$boot", "e" to "$seitLaufMs", "x" to (endeLaufMs?.toString() ?: ""),
            ),
        )

    companion object {
        private const val BREITE = 13

        /** Liest eine Sitzung; `null` = kein gültiger Text. */
        fun lesen(t: String): Wlansitzung? {
            val f = Merkmalfelder.lesen(t)
            val id = f["i"]?.takeIf { it.isNotEmpty() }
            val s = Wlansicherheit.zu(f["s"])
            val beginn = f["t"]?.toLongOrNull()
            if (id == null || s == null || beginn == null) return null
            return Wlansitzung(
                id = id,
                sicherheit = s,
                beginnWandMs = beginn,
                sekunden = f["d"]?.toLongOrNull() ?: 0L,
                schluessel = f["k"]?.takeIf { it.isNotEmpty() },
                band = Wlanband.zu(f["f"]),
                standard = Wlanstandard.zu(f["w"]),
                gesperrt = Merkmalfelder.wahr(f["g"]),
                anmeldeseite = Merkmalfelder.wahr(f["a"]),
                mindest = Merkmalfelder.wahr(f["m"]),
                befund = Wlanbefund.zu(f["z"]),
                frueher = Wlansicherheit.zu(f["v"]),
                stufe = Merkmalfelder.stufe(f["u"]),
                grund = Wlanohnemeldung.zu(f["r"]),
                offen = Merkmalfelder.wahr(f["o"]) == true,
                boot = f["b"]?.toLongOrNull() ?: -1L,
                seitLaufMs = f["e"]?.toLongOrNull() ?: 0L,
                endeLaufMs = f["x"]?.toLongOrNull(),
            )
        }
    }
}

/**
 * **F-WLAN-Wächter: Meldedrossel** (Schlüssel `d-<Eimer>`): wann zuletzt (Wanduhr) und wie hoch gemeldet – je Netz und
 * Sicherheitsart (`<Netzschlüssel>-<Art>`), ohne lesbaren Namen je Sicherheitsart (`*-<Art>`). Innerhalb von
 * [WlanBewerter.DROSSEL_MS] meldet derselbe Eimer nur eine höhere Stufe – auch nach Prozess- und Geräteneustart (die
 * Grundlinie überdauert beide).
 */
data class Wlandrossel(val wandMs: Long, val stufe: Meldestufe) {
    val text: String get() = Merkmalfelder.schreiben(listOf("t" to "$wandMs", "u" to Merkmalfelder.stufe(stufe)))

    companion object {
        fun lesen(t: String): Wlandrossel? {
            val f = Merkmalfelder.lesen(t)
            val wand = f["t"]?.toLongOrNull() ?: return null
            return Merkmalfelder.stufe(f["u"])?.let { Wlandrossel(wand, it) }
        }
    }
}

/**
 * **F-WLAN-Wächter: Verlauf eines Netzes** (Schlüssel `n-<Netzschlüssel>`, nur mit lesbarem Namen): die stärkste je
 * gesehene Sicherheitsart (Grundlage für Zwilling und Herabstufung) und wann das Netz zuletzt verbunden war –
 * höchstens [WlanBewerter.NETZE_HOECHSTENS] Netze (die am längsten nicht gesehenen fallen zuerst heraus).
 */
data class Netzverlauf(val staerkste: Wlansicherheit, val zuletztWandMs: Long) {
    val text: String get() = Merkmalfelder.schreiben(listOf("s" to staerkste.kuerzel, "t" to "$zuletztWandMs"))

    /** Mit einer neuen Verbindung [s] (unbekannte Arten ändern die stärkste nicht). */
    fun mit(s: Wlansicherheit, wandMs: Long): Netzverlauf =
        Netzverlauf(if (staerkste.schwaecherAls(s) || staerkste.rang < 0) s else staerkste, wandMs)

    companion object {
        fun lesen(t: String): Netzverlauf? {
            val f = Merkmalfelder.lesen(t)
            val s = Wlansicherheit.zu(f["s"]) ?: return null
            return Netzverlauf(s, f["t"]?.toLongOrNull() ?: 0L)
        }
    }
}

/**
 * **F-WLAN-Wächter: ein vertrautes Netz** (Schlüssel `v-<Netzschlüssel>-<Art>`): mit PIN bestätigt, gebunden an den
 * Netzschlüssel **und** die Sicherheitsart – dasselbe Netz mit anderer Sicherheit (ein offener Zwilling des eigenen
 * Gastnetzes mit WPA2) bleibt fremd. Ohne lesbaren Netznamen gibt es kein Vertrauen.
 */
data class Wlanvertrauen(val sicherheit: Wlansicherheit, val wandMs: Long) {
    val text: String get() = Merkmalfelder.schreiben(listOf("s" to sicherheit.kuerzel, "t" to "$wandMs"))

    companion object {
        /** Die vertrauten Netze einer Grundlinie (`<Netzschlüssel>-<Art>` → Merkmal). */
        fun alle(g: Grundlinie?): Map<String, Wlanvertrauen> = g?.namen.orEmpty()
            .filterKeys { it.startsWith(WlanWaechter.VERTRAUT) }
            .mapNotNull { (k, t) -> lesen(t)?.let { k.removePrefix(WlanWaechter.VERTRAUT) to it } }.toMap()

        fun lesen(t: String): Wlanvertrauen? {
            val f = Merkmalfelder.lesen(t)
            val s = Wlansicherheit.zu(f["s"]) ?: return null
            return Wlanvertrauen(s, f["t"]?.toLongOrNull() ?: 0L)
        }
    }
}

/**
 * **F-WLAN-Wächter: Lage für die Detailseite** (Schlüssel [WlanWaechter.STAND]): die aktuelle Verbindung (die
 * schwächste, wenn es mehrere gibt) und die beiden Richtlinien – zuletzt gelesen. Nur Anzeige, keine Bewertung.
 *
 * @property sicherheit `null` = keine WLAN-Verbindung.
 * @property seitWandMs Beginn der Verbindung (Wanduhr); `null` = unbekannt.
 * @property namenLesbar Android gab den Netznamen heraus (ohne Standortrecht nie).
 * @property mindest `wifi_min_security` im Soll und wirksam; `null` = nicht lesbar.
 * @property konfigsperre `add_wifi_config_locked` im Soll und wirksam; `null` = nicht lesbar.
 * @property netz **F-WLAN-Standortrecht (1.1.11):** Netzschlüssel (Prüfwert) der Verbindung, nur mit lesbarem Namen.
 * @property verbindung **Y-B1 (1.1.12):** Kennung der Verbindung (`<BOOT_COUNT>-<Network-Handle>`, wie die Sitzung –
 *   keine Adresse): meldet die Wache dieselbe Verbindung neu, bleibt [seitWandMs]; `null` = keine bzw. Stand bis
 *   1.1.11.
 */
data class Wlanstand(
    val sicherheit: Wlansicherheit? = null,
    val band: Wlanband? = null,
    val standard: Wlanstandard? = null,
    val validiert: Boolean? = null,
    val anmeldeseite: Boolean? = null,
    val seitWandMs: Long? = null,
    val namenLesbar: Boolean = false,
    val mindest: Boolean? = null,
    val konfigsperre: Boolean? = null,
    val netz: String? = null,
    val verbindung: String? = null,
) {
    val text: String
        get() = Merkmalfelder.schreiben(
            listOf(
                "s" to (sicherheit?.kuerzel ?: ""), "f" to (band?.kuerzel ?: ""), "w" to (standard?.kuerzel ?: ""),
                "v" to Merkmalfelder.wahr(validiert), "a" to Merkmalfelder.wahr(anmeldeseite),
                "t" to (seitWandMs?.toString() ?: ""), "n" to Merkmalfelder.wahr(namenLesbar),
                "m" to Merkmalfelder.wahr(mindest), "k" to Merkmalfelder.wahr(konfigsperre),
            ) + listOfNotNull(netz?.let { "z" to it }, verbindung?.let { "i" to it }),
        )

    companion object {
        /** Lage einer Grundlinie; `null` = noch kein Lauf. */
        fun aus(g: Grundlinie?): Wlanstand? = g?.namen?.get(WlanWaechter.STAND)?.let(::lesen)

        fun lesen(t: String): Wlanstand {
            val f = Merkmalfelder.lesen(t)
            return Wlanstand(
                Wlansicherheit.zu(f["s"]), Wlanband.zu(f["f"]), Wlanstandard.zu(f["w"]), Merkmalfelder.wahr(f["v"]),
                Merkmalfelder.wahr(f["a"]), f["t"]?.toLongOrNull(), Merkmalfelder.wahr(f["n"]) == true,
                Merkmalfelder.wahr(f["m"]), Merkmalfelder.wahr(f["k"]), f["z"]?.takeIf { it.isNotEmpty() },
                f["i"]?.takeIf { it.isNotEmpty() },
            )
        }
    }
}

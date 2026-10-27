package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.ANMELDESEITE
import de.ble1st.vigil.kern.ereignis.BAND
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.GESPERRT
import de.ble1st.vigil.kern.ereignis.MINDESTSICHERHEIT
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.ereignis.WLANSTANDARD
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * **F-WLAN-Wächter (1.1.0): Wächter** (`Waechter.WLAN_SICHERHEIT`, Ereignisarten `WLAN_UNSICHER` und
 * `WLAN_ZWILLING`). Leser `:waechter/WlanLeser` (Verbindungen aus `:laufzeit/Wlanwache` – ein
 * `NetworkCallback` auf `TRANSPORT_WIFI`, nur Felder ohne Standortrecht –, `getMinimumRequiredWifiSecurityLevel`,
 * `DISALLOW_ADD_WIFI_CONFIG`, `BOOT_COUNT`), Bewerter [WlanBewerter], Grundlinie in `waechter/grundlinien.json`.
 * [soll] = die Katalog-IDs im Soll (`:app/Dienste`); der Wächter prüft darin [MINDEST_ID] und [KONFIG_ID].
 *
 * Auslöser: Rückrufe der Wache (Signal `WLAN`, 2 s entprellt), Dienststart und 6 h. Wache nicht angemeldet ⇒
 * **Ausfall**, nie „kein WLAN“. Grundlinie **vor** den Ereignissen gespeichert (nur wenn geändert): nach Prozess- oder
 * Geräteneustart meldet dieselbe Verbindung nicht erneut.
 *
 * **Stufenzuordnung:** läuft in jeder Stufe und schon während der Einführung – nur lesend, keine Gerätewirkung,
 * Rückrufe statt Abfragen; keine Katalog-ID, kein Schalter. **Reaktionen:** Standard nur Melden, wählbar die Grundmenge
 * – darin „Richtlinie einschalten“ mit `wifi_min_security` (Mindestsicherheit „Personal“: Android trennt offene/OWE-
 * Netze und verbindet nicht mehr) bzw. `add_wifi_config_locked` und „WLAN aus“, beides über den einen Änderungspfad.
 * **Vertrauen** je Netz mit PIN ([bestaetigen]) – nur mit lesbarem Netznamen (ohne Standortrecht nie).
 *
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026 „optional“, Plan E-113):** mit „Netznamen prüfen“
 * liest der Leser Netznamen und gespeicherte WLANs ([Wlanlage.ort]) – Vigil fragt das Recht nur, wenn der Nutzer die
 * Funktion einschaltet, erteilt es sich nie (E-112) und schaltet die Standortfunktion nie ein (E-6). Hinweise
 * ([Wlanhinweis]: Betriebsart, Grundlinie der gespeicherten WLANs, feste MAC) sind Zustandszeilen – keine Mitteilung,
 * keine Reaktion. Ausschalten (mit PIN, `:app`) vergisst die Prüfwerte der Netze ([ortVergessen]).
 *
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114):** mit „Auch im Hintergrund prüfen“
 * ([Wlanhintergrund]) und dem vom Nutzer erteilten „Immer zulassen“ kommt dieselbe Lage auch, wenn Vigil nicht sichtbar
 * ist; Meldungen nennen weiterhin keinen Namen. Fehlt das Recht später, schreibt der Wächter höchstens einmal in 24 h
 * eine Zustandszeile – keine Mitteilung, keine Reaktion.
 */
class WlanWaechter(
    private val leser: WaechterLeser<Wlanlage>,
    private val u: Waechterumgebung,
    private val soll: () -> Set<KatalogId>? = { null },
) : Waechterlauf {
    override val waechter: Waechter = Waechter.WLAN_SICHERHEIT

    override fun laufen(): Laufbericht = pruefen(runCatching { leser.lesen() }.getOrNull())

    /**
     * Bewertet [lage] (öffentlich für den Debug-Befehl `wlan_test`: synthetische Verbindung, echte Pipeline);
     * [mindestSoll] ersetzt dort „`wifi_min_security` im Soll“ (`null` = das echte Soll).
     */
    fun pruefen(lage: Wlanlage?, mindestSoll: Boolean? = null): Laufbericht {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            lage?.verbindungen == null -> u.ausfall(waechter, "WLAN-Verbindungen nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            // I-1 (Feature-Test 1, 1.1.1): die Rückrufe der schon bestehenden Verbindungen fehlen noch – weder eine
            // Grundlinie „keine WLAN-Verbindung“ noch das vorzeitige Ende einer offenen Sitzung; die Wache läuft nach.
            !lage.bereit -> Laufbericht(waechter, NICHT_BEREIT)
            else -> bewerten(lage, alle, mindestSoll)
        }
    }

    private fun bewerten(lage: Wlanlage, alle: Grundlinien, mindestSoll: Boolean?): Laufbericht {
        val ids = runCatching { soll() }.getOrNull()
        val mindest = mindestSoll ?: ids?.let { MINDEST_ID in it }
        val konfig = ids?.let { KONFIG_ID in it }
        val b = WlanBewerter.bewerten(alle.von(waechter), lage, mindest, konfig, u.uhr.wandMs(), u.uhr.laufMs())
        val gespeichert = !b.geaendert || u.ablage.schreiben(alle.mit(waechter, b.grundlinie)).isSuccess
        if (b.ersterLauf) u.zustand(waechter, grundlinientext(Wlanstand.aus(b.grundlinie)))
        b.hinweise.forEach(::hinweis)
        b.meldungen.forEach { u.ereignis(ereignis(it)) }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, berichtstext(lage, b), b.meldungen.size)
    }

    /**
     * F-WLAN-Standortrecht (1.1.11): je Hinweis eine feste Zustandszeile (Protokoll, keine Mitteilung). Netze nur als
     * Prüfwert ‹…›, nie der Name.
     */
    private fun hinweis(h: Wlanhinweis) {
        when (h) {
            is Wlanhinweis.Betrieb -> when (h.betrieb) {
                Wlanortbetrieb.OHNE_RECHT ->
                    u.zustand(waechter, "Netznamen prüfen: Standortrecht fehlt – Vigil prüft ohne Netznamen weiter")
                Wlanortbetrieb.STANDORT_AUS ->
                    u.zustand(waechter, "Netznamen prüfen: Standortfunktion aus – Vigil prüft ohne Netznamen weiter")
                Wlanortbetrieb.AKTIV -> u.zustand(waechter, "Netznamen prüfen: wieder aktiv")
                Wlanortbetrieb.AUS -> Unit
            }
            is Wlanhinweis.KonfigGrundlinie ->
                u.zustand(waechter, "Gespeicherte WLANs als Grundlinie übernommen: ${h.anzahl}")
            is Wlanhinweis.FesteMac ->
                u.zustand(waechter, "Neues gespeichertes WLAN mit fester Geräte-MAC: Netz ‹${h.netz}›")
            // F-WLAN-Hintergrund (1.1.14): „Immer zulassen“ außerhalb von Vigil zurückgenommen – still nur Vordergrund.
            is Wlanhinweis.Hintergrund -> when (h.hintergrund) {
                Wlanhintergrund.ENTZOGEN -> u.zustand(
                    waechter,
                    "Netznamen im Hintergrund: „Immer zulassen“ fehlt – Vigil prüft Netznamen nur im Vordergrund",
                )
                Wlanhintergrund.AKTIV -> u.zustand(waechter, "Netznamen im Hintergrund: wieder aktiv")
                Wlanhintergrund.AUS -> Unit
            }
        }
    }

    private fun ereignis(m: Wlanmeldung): Ereignis {
        val s = m.sitzung
        if (m.konfiguration) return konfigereignis(m)
        val nutzlast = mapOf(
            SICHERHEIT to s.sicherheit.text,
            GESPERRT to SensorWaechter.wert(s.gesperrt),
            MINDESTSICHERHEIT to SensorWaechter.wert(s.mindest),
        ) + listOfNotNull(
            s.band?.let { BAND to it.text },
            s.standard?.let { WLANSTANDARD to it.text },
            s.anmeldeseite?.let { ANMELDESEITE to SensorWaechter.wert(it) },
            s.befund?.let { BEFUND to it.text },
            s.frueher?.let { FRUEHER to it.text },
            s.schluessel?.let { NETZ to it },
        )
        return Ereignis(m.art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, m.stufe)
    }

    /**
     * F-WLAN-Standortrecht (1.1.11): ein untergeschobenes gespeichertes WLAN – Sicherheitsart der neuen Konfiguration,
     * Befund, die gesicherte Art desselben Namens und der Prüfwert; keine Lage, kein Band (es gibt keine Verbindung).
     */
    private fun konfigereignis(m: Wlanmeldung): Ereignis {
        val s = m.sitzung
        val nutzlast = mapOf(SICHERHEIT to s.sicherheit.text) + listOfNotNull(
            s.befund?.let { BEFUND to it.text },
            s.frueher?.let { FRUEHER to it.text },
            s.schluessel?.let { NETZ to it },
        )
        return Ereignis(m.art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast, m.stufe)
    }

    /**
     * **F-WLAN-Standortrecht (1.1.11):** „Netznamen prüfen“ ausgeschaltet (mit PIN, `:app/Wlanortdienst`) – ein
     * erneutes Einschalten beginnt mit einer neuen Grundlinie (TOFU) und prüft eine laufende Verbindung einmal nach
     * (wie beim ersten Einschalten). `false` = Grundlinie nicht les- oder schreibbar.
     *
     * **Y-B3 (Feature-Test 12, 1.1.12): jeder aus einem Netznamen abgeleitete Prüfwert verschwindet** ([ohneOrt]):
     * * **entfernt:** Verlauf je Netz, gespeicherte WLANs samt deren Grundlinie und letztem Lesen, vertraute Netze
     *   (ohne Netznamen gibt es kein Vertrauen) und das Netz der aktuellen Verbindung;
     * * **in die namenlose Form ohne Recht überführt:** die Sitzungen (offen und beendet) verlieren nur den
     *   Netzschlüssel – Liste, Zustand, Wochenbericht, Flattern und das Fortsetzen nach einem Neustart arbeiten ohne
     *   Namen wie bisher, eine laufende Sitzung meldet nicht neu; jeder Drossel-Eimer `<Netzschlüssel>-<Art>` wird zu
     *   einem namenlosen `*<n>-<Art>` mit derselben Zeit und Stufe – die Drossel ohne Recht zählt jeden Eimer derselben
     *   Art und gilt so unverändert weiter (keine Doppelmeldung, kein Fehlalarm, nicht stiller).
     *
     * Bis 1.1.11 blieben Sitzungen, Drossel und vertraute Netze mit Prüfwert stehen, obwohl Rückmeldung, Protokoll und
     * Karte „Prüfwerte der Netze gelöscht“ sagten. Was schon im **Protokoll** steht (Meldungen mit Netzkennung, Zeilen
     * zu Vertrauen und fester MAC), bleibt dort – die Kette wird nur angehängt, nie geändert.
     */
    fun ortVergessen(): Boolean {
        val alle = runCatching { u.ablage.lesen() }.getOrNull() ?: return false
        val g = alle.von(waechter)
        return g == null || u.ablage.schreiben(alle.mit(waechter, ohneOrt(g))).isSuccess
    }

    /**
     * Y-B3: nur was ohne Netznamen Bestand hat (Liste statt Sperrliste – ein künftiger Schlüssel mit Prüfwert fällt so
     * von selbst heraus): Lage ohne Netz, Sitzungen ohne Netzschlüssel, Betriebsart, namenlose Drossel.
     */
    private fun ohneOrt(g: Grundlinie): Grundlinie {
        val namen = g.namen.mapNotNull { (k, v) -> namenlos(k, v)?.let { k to it } }.toMap() + namenloseDrossel(g.namen)
        return g.copy(
            bekannt = namen.keys.toSortedSet(),
            gemeldet = g.gemeldet.filter { it in namen }.toSortedSet(),
            namen = namen,
        )
    }

    /** Y-B3: ein Eintrag ohne Netz-Prüfwert; `null` = entfällt (Verlauf, gespeicherte WLANs, Vertrauen, Drossel …). */
    private fun namenlos(k: String, v: String): String? = when {
        k == STAND -> Wlanstand.lesen(v).copy(netz = null, namenLesbar = false).text
        k.startsWith(OFFEN) || k.startsWith(LISTE) -> Wlansitzung.lesen(v)?.copy(schluessel = null)?.text
        k == ORT -> v
        else -> null
    }

    /**
     * Y-B3: die Drossel ohne Netzschlüssel – `*-<Art>` bleibt, jeder andere Eimer einer Art (mit Netzschlüssel oder
     * schon namenlos nummeriert) wird `*<n>-<Art>` (n ab 1, nach Zeit und Stufe); Zeit und Stufe bleiben, so meldet
     * ohne Recht genau dasselbe wie vorher (jeder Eimer derselben Art zählt, [WlanBewerter]).
     */
    private fun namenloseDrossel(namen: Map<String, String>): Map<String, String> {
        val eimer = namen.filterKeys { it.startsWith(DROSSEL) }
            .mapNotNull { (k, t) -> Wlandrossel.lesen(t)?.let { k.removePrefix(DROSSEL) to it } }
        val (bleibt, andere) = eimer.partition { it.first.startsWith("$OHNE_NAMEN-") }
        val nummeriert = andere.groupBy({ it.first.substringAfterLast('-') }, { it.second }).flatMap { (art, liste) ->
            liste.sortedWith(compareBy<Wlandrossel>({ it.wandMs }, { it.stufe }))
                .mapIndexed { i, d -> "$OHNE_NAMEN${i + 1}-$art" to d }
        }
        return (bleibt + nummeriert).associate { (k, d) -> DROSSEL + k to d.text }
    }

    /**
     * „Vertrauen“ (mit frischer PIN): das Netz [schluessel] gilt als eigenes – `<Netzschlüssel>-<Sicherheitsart>` (wie
     * die Oberfläche ihn übergibt) oder nur der Netzschlüssel aus der Meldung (dann die Sicherheitsart seiner jüngsten
     * Sitzung). Gebunden an Schlüssel **und** Sicherheitsart; ohne lesbaren Netznamen gibt es keinen Schlüssel – dann
     * `false`. Die offene Sitzung zählt ab jetzt als vertraut.
     */
    override fun bestaetigen(schluessel: String, nachweis: String): Boolean {
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        val g = alle?.von(waechter)
        val s = g?.let { sitzung(it, schluessel) }
        val k = s?.vertrauensschluessel
        val neu = if (g != null && s != null && k != null) vertraut(g, s, k) else null
        val ok = alle != null && neu != null && u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        if (ok) u.zustand(waechter, "als WLAN vertraut ($nachweis): Netz ‹${s?.schluessel}› (${s?.sicherheit?.text})")
        return ok
    }

    private fun vertraut(g: Grundlinie, s: Wlansitzung, k: String): Grundlinie {
        val v = Wlanvertrauen(s.sicherheit, u.uhr.wandMs())
        val offen = sitzungen(g).filter { it.offen && it.vertrauensschluessel == k }
            .associate { OFFEN + it.id to it.copy(grund = Wlanohnemeldung.VERTRAUT, stufe = null).text }
        val namen = g.namen + mapOf(VERTRAUT + k to v.text) + offen
        return g.copy(bekannt = namen.keys.toSortedSet(), gemeldet = g.gemeldet - offen.keys, namen = namen)
    }

    private fun berichtstext(lage: Wlanlage, b: Wlanergebnis): String {
        val v = lage.verbindungen.orEmpty()
        val k = konfigUebersicht(b.grundlinie)
        return "WLAN ${v.size} (${v.joinToString { it.sicherheit.name }}), getrennt ${lage.getrennt.size}, " +
            "Name lesbar ${v.any { it.schluessel != null }}, Mindestsicherheit wirksam ${lage.mindestWirksam}, " +
            "Konfigurationssperre wirksam ${lage.konfigsperreWirksam}, Netznamen prüfen ${lage.ort?.betrieb ?: "-"}, " +
            "im Hintergrund ${lage.ort?.hintergrund ?: "-"}, " +
            "gespeicherte WLANs ${lage.ort?.konfigurationen?.size ?: "nicht lesbar"} (Grundlinie ${k.anzahl}), " +
            "gemeldet ${b.meldungen.size}, Hinweise ${b.hinweise.size}"
    }

    companion object {
        /** „Nur gesicherte WLANs“ im Soll und wirksam ⇒ eine offene oder OWE-Verbindung ist GEFAHR. */
        val MINDEST_ID: KatalogId = KatalogId("wifi_min_security")

        /** „Keine neuen WLANs“ im Soll und wirksam (Anzeige der Detailseite). */
        val KONFIG_ID: KatalogId = KatalogId("add_wifi_config_locked")

        /** Grundlinien-Schlüssel der Lage für die Detailseite. */
        const val STAND: String = "stand"

        /** I-1 (1.1.1): Text des Laufberichts, solange die Wache noch nicht bereit ist (nur Log, nie Protokoll). */
        const val NICHT_BEREIT: String = "WLAN-Rückrufe noch nicht vollständig – Lauf folgt"

        /** Präfixe: offene Sitzung, beendete Sitzung (Liste), Meldedrossel, Verlauf je Netz, vertrautes Netz. */
        const val OFFEN: String = "offen-"
        const val LISTE: String = "l"
        const val DROSSEL: String = "d-"
        const val VERLAUF: String = "n-"
        const val VERTRAUT: String = "v-"

        /**
         * Drossel-Eimer ohne lesbaren Netznamen: `*-<Art>`; Y-B3 (1.1.12) nach dem Ausschalten von „Netznamen prüfen“
         * auch `*<n>-<Art>` (vorher Eimer mit Netzschlüssel).
         */
        const val OHNE_NAMEN: String = "*"

        /**
         * F-WLAN-Standortrecht (1.1.11): gespeichertes WLAN (`c-<Netzschlüssel>-<Art>`), Zeitpunkt der Grundlinie und
         * des letzten Lesens der gespeicherten WLANs, Stand der Betriebsart „Netznamen prüfen“.
         */
        const val KONFIG: String = "c-"
        const val KONFIG_GRUNDLINIE: String = "kg"
        const val KONFIG_GELESEN: String = "kl"
        const val ORT: String = "ort"

        private const val WOCHE_MS = 7L * 24 * 60 * 60_000L

        /**
         * Die Sitzung [schluessel] (`<Netzschlüssel>-<Art>` oder nur der Netzschlüssel): die offene, sonst die jüngste;
         * `null` = unbekannt oder ohne Netzschlüssel.
         */
        private fun sitzung(g: Grundlinie, schluessel: String): Wlansitzung? = sitzungen(g)
            .filter { it.schluessel != null && (it.vertrauensschluessel == schluessel || it.schluessel == schluessel) }
            .sortedWith(compareByDescending<Wlansitzung> { it.offen }.thenByDescending { it.beginnWandMs })
            .firstOrNull()

        /** Alle Sitzungen (offene und beendete, auch Grundlinie und vertraute), neueste zuerst. */
        fun sitzungen(g: Grundlinie?): List<Wlansitzung> = g?.namen.orEmpty()
            .filterKeys { it.startsWith(OFFEN) || it.startsWith(LISTE) }.values.mapNotNull(Wlansitzung::lesen)
            .sortedByDescending { it.beginnWandMs }

        /** Die Sitzungen für Liste, Zustand und Wochenbericht – ohne Grundlinie und vertraute, neueste zuerst. */
        fun gezaehlt(g: Grundlinie?): List<Wlansitzung> = sitzungen(g)
            .filter { it.grund != Wlanohnemeldung.GRUNDLINIE && it.grund != Wlanohnemeldung.VERTRAUT }

        /** Zustandszeile der ersten Grundlinie: die Verbindung jetzt (Sicherheitsart) oder keine. */
        fun grundlinientext(st: Wlanstand?): String = st?.sicherheit?.let {
            "Grundlinie gesetzt: verbunden mit WLAN (${it.text})"
        } ?: "Grundlinie gesetzt: keine WLAN-Verbindung"

        /**
         * Wochenbericht-Zeile (`Berichtdienst`): unsichere Verbindungen (und Befunde) der letzten 7 Tage je Lage –
         * `null`, wenn es keine gab (die Meldungen selbst zählt der Bericht über ihre Titel).
         */
        fun wochenzeile(g: Grundlinie?, jetztWandMs: Long): String? {
            val woche = gezaehlt(g).filter { it.beginnWandMs >= jetztWandMs - WOCHE_MS }
            val teile = listOfNotNull(
                woche.count { it.gesperrt == true }.takeIf { it > 0 }?.let { "$it× bei gesperrtem Gerät" },
                woche.count { it.gesperrt == false }.takeIf { it > 0 }?.let { "$it× bei entsperrtem Gerät" },
                woche.count { it.gesperrt == null }.takeIf { it > 0 }?.let { "$it× ohne bekannte Lage" },
            )
            return "Unsichere WLAN-Verbindungen der letzten 7 Tage: ${teile.joinToString(", ")}"
                .takeIf { teile.isNotEmpty() }
        }

        /** Gemeldete Sitzungen (Warnung/Gefahr) einer Grundlinie – Zustand der Oberfläche. */
        fun gemeldet(g: Grundlinie?): List<Wlansitzung> =
            gezaehlt(g).filter { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }

        /** F-WLAN-Standortrecht (1.1.11): gespeicherte WLANs einer Grundlinie (`<Netzschlüssel>-<Art>` → Merkmal). */
        fun konfigurationen(g: Grundlinie?): Map<String, Wlankonfigmerkmal> = g?.namen.orEmpty()
            .filterKeys { it.startsWith(KONFIG) }
            .mapNotNull { (k, t) -> Wlankonfigmerkmal.lesen(t)?.let { k.removePrefix(KONFIG) to it } }.toMap()

        /** F-WLAN-Standortrecht (1.1.11): Übersicht der gespeicherten WLANs für Detailseite und Lauf-Bericht. */
        fun konfigUebersicht(g: Grundlinie?): Wlankonfiguebersicht {
            val k = konfigurationen(g)
            val art = { schluessel: String -> Wlansicherheit.zu(schluessel.substringAfterLast('-')) }
            val gesichert = k.keys.filter { (art(it)?.rang ?: -1) >= Wlansicherheit.PSK.rang }
                .map { it.substringBeforeLast('-') }.toSet()
            val ohnePasswort = k.keys.filter { art(it)?.meldbar == true }
            val zwillinge = ohnePasswort
                .filter { it.substringBeforeLast('-') in gesichert && k[it]?.grundlinie == true }
            return Wlankonfiguebersicht(
                anzahl = k.size,
                ohnePasswort = ohnePasswort.size,
                festeMac = k.values.count { it.festeMac == true },
                zwillingeInGrundlinie = zwillinge.size,
                gemeldet = k.values.count { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS },
                gesetztWandMs = g?.namen?.get(KONFIG_GRUNDLINIE)?.toLongOrNull(),
                gelesenWandMs = g?.namen?.get(KONFIG_GELESEN)?.toLongOrNull(),
            )
        }
    }
}

/**
 * **F-WLAN-Standortrecht (1.1.11): die gespeicherten WLANs einer Grundlinie in Zahlen** (Detailseite) – nie Namen.
 *
 * @property zwillingeInGrundlinie offene/WEP/OWE-Konfigurationen mit dem Namen eines gesicherten Netzes, die schon beim
 *   ersten Lesen da waren (TOFU: kein Alarm, nur Anzeige).
 * @property gemeldet als untergeschoben gemeldete, noch gespeicherte Konfigurationen.
 * @property gesetztWandMs Grundlinie der gespeicherten WLANs; `null` = noch nie gelesen.
 */
data class Wlankonfiguebersicht(
    val anzahl: Int = 0,
    val ohnePasswort: Int = 0,
    val festeMac: Int = 0,
    val zwillingeInGrundlinie: Int = 0,
    val gemeldet: Int = 0,
    val gesetztWandMs: Long? = null,
    val gelesenWandMs: Long? = null,
)

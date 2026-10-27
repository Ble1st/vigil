package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe

/**
 * F-WLAN-Wächter: eine fällige Meldung (Art `WLAN_UNSICHER` bzw. `WLAN_ZWILLING`). [konfiguration]
 * (F-WLAN-Standortrecht, 1.1.11): der Befund betrifft ein gespeichertes WLAN, keine Verbindung – ohne Lage, Band,
 * Anmeldeseite, Richtlinie.
 */
data class Wlanmeldung(
    val sitzung: Wlansitzung,
    val art: Ereignisart,
    val stufe: Meldestufe,
    val konfiguration: Boolean = false,
)

/** F-WLAN-Wächter: Ergebnis einer Bewertung; [hinweise] (1.1.11) sind Zustandszeilen ohne Mitteilung. */
data class Wlanergebnis(
    val grundlinie: Grundlinie,
    val ersterLauf: Boolean,
    val meldungen: List<Wlanmeldung>,
    val geaendert: Boolean,
    val hinweise: List<Wlanhinweis> = emptyList(),
)

/**
 * **F-WLAN-Wächter (1.1.0): Bewerter** (rein, getestet in `WlanWaechterTest`). Bewertet wird jede **neue** Verbindung
 * mit einem offenen, WEP- oder OWE-Netz (und, nur mit lesbarem Netznamen, ein bekanntes Netz mit schwächerer
 * Sicherheit):
 *
 * * **offen** – gesperrt oder unbekannt (schon vor Vigil verbunden, etwa nach einem Neustart) ⇒ **WARNUNG**: das
 *   Gerät verband sich ohne Zutun mit einem gespeicherten offenen Netz – genau so greift ein „böser Zwilling“, der den
 *   Namen eines offenen Netzes (Café, Bahn, Hotel) vortäuscht; entsperrt ⇒ **HINWEIS** (meist die eigene Wahl, nur
 *   Protokoll);
 * * **WEP** ⇒ **WARNUNG** (gebrochen, in Minuten zu knacken – auch wenn der Nutzer es selbst wählte);
 * * **OWE** („Enhanced Open“) ⇒ **HINWEIS**: verschlüsselt, aber ohne Anmeldung – wer das Netz betreibt oder
 *   vortäuscht, sieht den Verkehr;
 * * `wifi_min_security` im Soll **und** wirksam und doch eine offene oder OWE-Verbindung ⇒ **GEFAHR**: Android lässt
 *   sie dann nicht zu (OWE zählt wie offen; Teilbericht §2.5) – die Richtlinie wurde umgangen. WEP fällt unter
 *   „Personal“ und bleibt WARNUNG;
 * * **nur mit lesbarem Netznamen** (ohne Standortrecht nie): dasselbe Netz (Prüfwert des Namens) war zuvor gesichert
 *   (ab WPA/WPA2-Personal) und ist jetzt offen/WEP/OWE ⇒ `WLAN_ZWILLING` **GEFAHR**; war es zuvor stärker gesichert
 *   (WPA3) und ist jetzt schwächer (WPA2) ⇒ `WLAN_ZWILLING` **WARNUNG** (Herabstufung); vertraute Netze (Schlüssel und
 *   Sicherheitsart, mit PIN) melden nie.
 *
 * **Entprellung und keine Doppelmeldung:** eine Wiederverbindung binnen [FLATTERN_MS] (10 s) setzt die Sitzung fort;
 * eine laufende Verbindung (gleicher Network-Handle und `BOOT_COUNT`) wird nur einmal bewertet – auch nach einem
 * Prozess-Neustart. **Geräteneustart (Feature-Test 2, 1.1.2):** eine Verbindung, die schon vor Vigil bestand („schon
 * da“), setzt die beim Herunterfahren noch offene Sitzung desselben Netzes (gleiche Sicherheitsart, gleicher
 * Netzschlüssel bzw. beide ohne lesbaren Namen) fort, wenn seit deren letztem Stand höchstens [DROSSEL_MS] vergingen –
 * dieselbe Lage meldet binnen 24 h nicht noch einmal (bis 1.1.1 war sie nach dem Neustart neu, „Lage unbekannt“ ⇒
 * WARNUNG, sobald die Drossel fehlte: nach einer Grundlinie ohne Meldung, einer zuvor nur als Hinweis gemeldeten
 * Verbindung oder dem täglichen Neustart). Gemeldet wird je Eimer (Netz und Sicherheitsart, ohne Namen je
 * Sicherheitsart) höchstens einmal je [DROSSEL_MS] (24 h), eine höhere Stufe darf nachmelden – die Drossel steht in der
 * Grundlinie und überdauert Prozess- und Geräteneustart. **Grundlinie (TOFU):** der erste Lauf meldet nichts (die
 * Verbindung jetzt steht im Zustand).
 *
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026, Plan E-113):** mit „Netznamen prüfen“ (Recht vom
 * Nutzer erteilt, Standortfunktion an) kommen Netzname und `networkId` – Android gibt sie ohne „Standort im
 * Hintergrund“ nur heraus, solange Vigil im Vordergrund ist. Dann zusätzlich:
 * * **gespeicherte WLANs** ([Wlankonfiguration], je `<Netzschlüssel>-<schwächste Art>`): das erste Lesen ist die
 *   Grundlinie (TOFU, kein Alarm); ein **neu gespeichertes** WLAN ohne Passwort (offen, WEP, OWE) mit dem Namen eines
 *   gesicherten Netzes (gespeichert, in der Grundlinie oder im Verlauf) ⇒ `WLAN_ZWILLING` **GEFAHR**
 *   ([Wlanbefund.KONFIGURATION], einmal je Konfiguration); eine neue Konfiguration mit fester Geräte-MAC ⇒
 *   Hinweiszeile; vergessene fallen aus der Grundlinie (erneut gespeichert gilt als neu);
 * * **Nachbewertung:** bekommt eine laufende offene Sitzung erst später ihren Namen (Vigil kam in den Vordergrund),
 *   wird sie einmal als Zwilling geprüft;
 * * **Übergänge ohne Doppelmeldung:** mit Namen zählt auch die Drossel ohne Namen (`*-<Art>`), ohne Namen auch jede
 *   Drossel mit Namen derselben Art; Flattern und Fortsetzen nach einem Neustart vergleichen den Netzschlüssel nur,
 *   wenn beide Seiten einen haben;
 * * **Betriebsart** ([Wlanortbetrieb]): ein Wechsel nach „Recht fehlt“ bzw. „Standortfunktion aus“ steht höchstens
 *   einmal je [ORT_MS] als Zustandszeile im Protokoll, „wieder aktiv“ nur nach einer solchen Zeile; der erste Lauf ab
 *   1.1.11 schreibt keine.
 *
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114):** mit „Auch im Hintergrund prüfen“ und
 * dem vom Nutzer erteilten „Immer zulassen“ kommen Netzname, `networkId` und die gespeicherten WLANs auch, wenn keine
 * Vigil-Seite sichtbar ist – die Bewertung bleibt dieselbe (ein untergeschobenes WLAN meldet dann sofort, eine offene
 * Verbindung mit dem Namen eines gesicherten Netzes schon beim Verbinden statt erst beim Öffnen). Neu ist nur die
 * Zustandszeile [Wlanhintergrund.ENTZOGEN] (höchstens einmal je [ORT_MS], „wieder aktiv“ nur danach).
 */
object WlanBewerter {
    /** Eine Wiederverbindung binnen 10 s zählt als dieselbe Sitzung (Flattern). */
    const val FLATTERN_MS: Long = 10_000L

    /** Je Eimer höchstens eine Meldung (gleicher oder niedrigerer Stufe) in 24 h. */
    const val DROSSEL_MS: Long = 24L * 60 * 60_000L

    /**
     * Feature-Test 2 (1.1.2): so lange darf eine beim Herunterfahren getrennte Sitzung vor dem Gerätestart enden, um
     * sich mit der Verbindung „schon da“ fortzusetzen (Herunterfahren, Neustart, Anmeldung – wie bei den Displays).
     */
    const val NEUSTART_LUECKE_MS: Long = 10L * 60_000L

    /** Höchstens so viele beendete Sitzungen in der Liste (älteste zuerst heraus). */
    const val HOECHSTENS: Int = 20

    /** Beendete Sitzungen fallen nach 30 Tagen aus der Liste. */
    const val AUFBEWAHREN_MS: Long = 30L * 24 * 60 * 60_000L

    /** Höchstens so viele Netze im Verlauf (nur mit lesbarem Namen). */
    const val NETZE_HOECHSTENS: Int = 32

    /** F-WLAN-Standortrecht (1.1.11): höchstens so viele gespeicherte WLANs in der Grundlinie (älteste heraus). */
    const val KONFIG_HOECHSTENS: Int = 256

    /** F-WLAN-Standortrecht (1.1.11): je eingeschränkter Betriebsart höchstens eine Zustandszeile in 24 h. */
    const val ORT_MS: Long = 24L * 60 * 60_000L

    /** F-WLAN-Standortrecht (1.1.11): zwei Netzschlüssel meinen dasselbe Netz, fehlt einer oder sind sie gleich. */
    fun gleichesNetz(a: String?, b: String?): Boolean = a == null || b == null || a == b

    /**
     * Die Stufe einer unsicheren Verbindung [s]: [gesperrt] beim Verbinden (`null` = unbekannt zählt als „ohne
     * Zutun“), [mindest] = `wifi_min_security` im Soll und wirksam.
     */
    fun stufe(s: Wlansicherheit, gesperrt: Boolean?, mindest: Boolean?): Meldestufe = when {
        (s == Wlansicherheit.OFFEN || s == Wlansicherheit.OWE) && mindest == true -> Meldestufe.GEFAHR
        s == Wlansicherheit.WEP -> Meldestufe.WARNUNG
        s == Wlansicherheit.OFFEN && gesperrt != false -> Meldestufe.WARNUNG
        else -> Meldestufe.HINWEIS
    }

    @Suppress("LongParameterList") // ein Lauf: alles Werte, keine Ports
    fun bewerten(
        alt: Grundlinie?,
        l: Wlanlage,
        mindestImSoll: Boolean?,
        konfigImSoll: Boolean?,
        wandMs: Long,
        laufMs: Long,
    ): Wlanergebnis = WlanBewertung(alt, l, mindestImSoll, konfigImSoll, wandMs, laufMs).ergebnis()

    /** Im Soll **und** wirksam; `false`, sobald eines nein sagt; sonst `null` (nicht lesbar). */
    fun beides(soll: Boolean?, wirksam: Boolean?): Boolean? = when {
        soll == false || wirksam == false -> false
        soll == true && wirksam == true -> true
        else -> null
    }
}

/** Ein Bewertungslauf mit veränderlichem Zwischenstand (rein; nur [WlanBewerter.bewerten] baut ihn). */
@Suppress("TooManyFunctions") // je Schritt eine Funktion (Neustart, Ende, Verbindung, Flattern, Melden, Grundlinie)
private class WlanBewertung(
    private val alt: Grundlinie?,
    private val l: Wlanlage,
    mindestImSoll: Boolean?,
    konfigImSoll: Boolean?,
    private val wandMs: Long,
    private val laufMs: Long,
) {
    private val namen = alt?.namen.orEmpty()
    private val mindest: Boolean? = WlanBewerter.beides(mindestImSoll, l.mindestWirksam)
    private val konfigsperre: Boolean? = WlanBewerter.beides(konfigImSoll, l.konfigsperreWirksam)
    private val offen: MutableMap<String, Wlansitzung> =
        lesen(WlanWaechter.OFFEN, Wlansitzung::lesen).values.associateBy { it.id }.toMutableMap()

    /** Y-B1 (1.1.12): die offenen Sitzungen vor diesem Lauf (Beginn einer laufenden Verbindung für die Anzeige). */
    private val offenVorher: Map<String, Wlansitzung> = offen.toMap()

    /** Y-B1 (1.1.12): die Lage des letzten Laufs (Beginn derselben Verbindung, wenn die Wache sie neu meldet). */
    private val standVorher: Wlanstand? = Wlanstand.aus(alt)
    private val liste: MutableMap<String, Wlansitzung> =
        lesen(WlanWaechter.LISTE, Wlansitzung::lesen).mapKeys { WlanWaechter.LISTE + it.key }.toMutableMap()
    private val drossel: MutableMap<String, Wlandrossel> =
        lesen(WlanWaechter.DROSSEL, Wlandrossel::lesen).toMutableMap()
    private val netze: MutableMap<String, Netzverlauf> =
        lesen(WlanWaechter.VERLAUF, Netzverlauf::lesen).toMutableMap()
    private val vertraut: Map<String, Wlanvertrauen> = lesen(WlanWaechter.VERTRAUT, Wlanvertrauen::lesen)
    private val meldungen = mutableListOf<Wlanmeldung>()

    /** F-WLAN-Standortrecht (1.1.11): gespeicherte WLANs (`<Netzschlüssel>-<Art>`), Grundlinie und letztes Lesen. */
    private val konfig: MutableMap<String, Wlankonfigmerkmal> =
        lesen(WlanWaechter.KONFIG, Wlankonfigmerkmal::lesen).toMutableMap()
    private var konfigGesetzt: Long? = namen[WlanWaechter.KONFIG_GRUNDLINIE]?.toLongOrNull()
    private var konfigGelesen: Long? = namen[WlanWaechter.KONFIG_GELESEN]?.toLongOrNull()
    private var ortstand: Wlanortstand? = namen[WlanWaechter.ORT]?.let(Wlanortstand::lesen)
    private val hinweise = mutableListOf<Wlanhinweis>()

    /** Beim Geräteneustart noch offene Sitzungen des früheren Starts (Kandidaten zum Fortsetzen, 1.1.2). */
    private val vorNeustart = mutableListOf<Wlansitzung>()

    /** Einträge mit Präfix [praefix], Schlüssel ohne Präfix (die Liste beginnt mit „l“ – Präfixe sind eindeutig). */
    private fun <T> lesen(praefix: String, lies: (String) -> T?): Map<String, T> =
        namen.filterKeys { it.startsWith(praefix) }
            .mapNotNull { (k, t) -> lies(t)?.let { k.removePrefix(praefix) to it } }.toMap()

    fun ergebnis(): Wlanergebnis {
        val jetzt = l.verbindungen.orEmpty()
        val ids = jetzt.map(::id).toSet()
        geraetestart()
        getrennte()
        // Offene Sitzungen ohne Verbindung jetzt und ohne bekanntes Ende (die Wache meldete sich neu an): Ende jetzt.
        offen.values.filter { it.id !in ids && it.endeLaufMs == null }
            .forEach { offen[it.id] = it.copy(endeLaufMs = laufMs) }
        // 1.1.11: erst die gespeicherten WLANs – ihr Stand zählt für die Verbindungen dieses Laufs mit.
        konfigurationen()
        jetzt.sortedBy { it.seitLaufMs }.forEach(::verbindung)
        vorNeustart.forEach(::schliessen)
        abschliessen()
        drossel.entries.removeAll { !imFenster(it.value) }
        betriebsart()
        val g = grundlinie(jetzt)
        return Wlanergebnis(g, alt == null, meldungen, g != alt, hinweise)
    }

    /**
     * **F-WLAN-Standortrecht (1.1.11): gespeicherte WLANs** – nur bei [Wlanortbetrieb.AKTIV] und wenn Android sie
     * herausgab (eine leere Liste gilt als nicht lesbar: im Hintergrund liefert Android still keine). Erstes Lesen ⇒
     * Grundlinie (TOFU, keine Meldung); danach je neue Konfiguration: ohne Passwort mit dem Namen eines gesicherten
     * Netzes ⇒ [Wlanbefund.KONFIGURATION], feste Geräte-MAC ⇒ Hinweis (außer jede gespeicherte nutzt eine – dann kann
     * das Gerät keinen MAC-Zufall). Vergessene fallen heraus.
     */
    private fun konfigurationen() {
        val liste = l.ort?.takeIf { it.betrieb == Wlanortbetrieb.AKTIV }?.konfigurationen.orEmpty()
            .filter { it.schluessel != null && it.schwaechste.rang >= 0 }
        if (liste.isEmpty()) return
        val jetzt = liste.associateBy(::konfigKennung)
        konfigGelesen = wandMs
        if (konfigGesetzt == null) konfigGrundlinie(jetzt) else neueKonfigurationen(jetzt, liste)
    }

    /** Das erste Lesen (bzw. das erste nach dem Ausschalten): alles ist Grundlinie, kein Alarm (TOFU). */
    private fun konfigGrundlinie(jetzt: Map<String, Wlankonfiguration>) {
        konfig.clear()
        jetzt.forEach { (k, c) -> konfig[k] = Wlankonfigmerkmal(wandMs, grundlinie = true, festeMac = c.festeMac) }
        konfigGesetzt = wandMs
        hinweise += Wlanhinweis.KonfigGrundlinie(jetzt.size)
    }

    /** Nach der Grundlinie: vergessene heraus, neue bewerten (Zwilling, feste MAC) und merken. */
    private fun neueKonfigurationen(jetzt: Map<String, Wlankonfiguration>, liste: List<Wlankonfiguration>) {
        konfig.keys.retainAll(jetzt.keys)
        val jedeFest = liste.all { it.festeMac == true }
        jetzt.filterKeys { it !in konfig }.forEach { (k, c) ->
            val netz = checkNotNull(c.schluessel)
            val frueher = gesichertBekannt(netz, liste).takeIf { c.schwaechste.meldbar && k !in vertraut }
            val stufe = frueher?.let { konfigMelden(c, netz, it) }
            if (c.festeMac == true && !jedeFest) hinweise += Wlanhinweis.FesteMac(netz)
            konfig[k] = Wlankonfigmerkmal(wandMs, grundlinie = false, festeMac = c.festeMac, stufe = stufe)
        }
    }

    /** `<Netzschlüssel>-<schwächste Art>` – so trennt auch Android Konfigurationen gleichen Namens (Bericht §2.4). */
    private fun konfigKennung(c: Wlankonfiguration): String = "${c.schluessel}-${c.schwaechste.kuerzel}"

    /**
     * Die stärkste bekannte Sicherheit des Netzes [netz] ab WPA/WPA2-Personal: gespeichert (jetzt gelesen oder in der
     * Grundlinie, je die schwächste Art der Konfiguration) oder im Verlauf; `null` = kein gesichertes Netz dieses
     * Namens.
     */
    private fun gesichertBekannt(netz: String, liste: List<Wlankonfiguration> = emptyList()): Wlansicherheit? {
        val gelesen = liste.filter { it.schluessel == netz && it.gesichert }.map { it.schwaechste }
        val gespeichert = konfig.keys.filter { it.substringBeforeLast('-') == netz }
            .mapNotNull { Wlansicherheit.zu(it.substringAfterLast('-')) }
        val verlauf = listOfNotNull(netze[netz]?.staerkste)
        return (gelesen + gespeichert + verlauf).filter { it.rang >= Wlansicherheit.PSK.rang }.maxByOrNull { it.rang }
    }

    /** Ein untergeschobenes WLAN melden (GEFAHR, einmal je Konfiguration – sie steht danach in der Grundlinie). */
    private fun konfigMelden(c: Wlankonfiguration, netz: String, frueher: Wlansicherheit): Meldestufe {
        val sitzung = Wlansitzung(
            id = "k-${c.netzId}", sicherheit = c.schwaechste, beginnWandMs = wandMs, schluessel = netz,
            befund = Wlanbefund.KONFIGURATION, frueher = frueher, stufe = Meldestufe.GEFAHR, offen = false,
            boot = l.boot,
        )
        meldungen += Wlanmeldung(sitzung, Ereignisart.WLAN_ZWILLING, Meldestufe.GEFAHR, konfiguration = true)
        return Meldestufe.GEFAHR
    }

    /**
     * **F-WLAN-Standortrecht (1.1.11): Betriebsart** – ein Wechsel nach „Recht fehlt“/„Standortfunktion aus“ als
     * Hinweis (je Art höchstens einmal in [WlanBewerter.ORT_MS]), „wieder aktiv“ nur nach einer solchen Zeile. Ohne
     * Angabe ([Wlanlage.ort] `null`) bleibt der Stand; der erste Stand ab 1.1.11 schreibt keine Zeile.
     */
    private fun betriebsart() {
        val o = l.ort ?: return
        val b = o.betrieb
        val alt = ortstand
        val basis = when {
            alt == null -> Wlanortstand(b)
            alt.betrieb == b -> alt
            b.eingeschraenkt -> {
                val zuletzt = alt.zeilen[b]
                if (zuletzt == null || kotlin.math.abs(wandMs - zuletzt) >= WlanBewerter.ORT_MS) {
                    hinweise += Wlanhinweis.Betrieb(b)
                    alt.copy(betrieb = b, gemeldet = b, zeilen = alt.zeilen + (b to wandMs))
                } else {
                    alt.copy(betrieb = b)
                }
            }
            b == Wlanortbetrieb.AKTIV && alt.gemeldet?.eingeschraenkt == true -> {
                hinweise += Wlanhinweis.Betrieb(b)
                alt.copy(betrieb = b, gemeldet = b)
            }
            else -> alt.copy(betrieb = b, gemeldet = null)
        }
        ortstand = hintergrundart(basis, o.hintergrund)
    }

    /**
     * **F-WLAN-Hintergrund (1.1.14, Plan E-114): „Auch im Hintergrund prüfen“** – wie die Betriebsart: ein Wechsel nach
     * [Wlanhintergrund.ENTZOGEN] („Immer zulassen“ außerhalb von Vigil zurückgenommen) steht höchstens einmal je
     * [WlanBewerter.ORT_MS] als Zustandszeile im Protokoll, „wieder aktiv“ nur nach einer solchen Zeile; keine Meldung,
     * kein Alarm – Vigil prüft still nur noch im Vordergrund. Der erste Stand ab 1.1.14 schreibt keine Zeile; nach
     * [Wlanhintergrund.AUS] (in Vigil ausgeschaltet bzw. „Netznamen prüfen“ gerade nicht aktiv) folgt kein „wieder
     * aktiv“ (das meldet dann die Sicherheits- bzw. Betriebsart-Zeile).
     */
    private fun hintergrundart(s: Wlanortstand, h: Wlanhintergrund): Wlanortstand = when {
        s.hintergrund == null || s.hintergrund == h -> s.copy(hintergrund = h)
        h == Wlanhintergrund.ENTZOGEN -> {
            val zuletzt = s.hintergrundZeile
            if (zuletzt == null || kotlin.math.abs(wandMs - zuletzt) >= WlanBewerter.ORT_MS) {
                hinweise += Wlanhinweis.Hintergrund(h)
                s.copy(hintergrund = h, hintergrundGemeldet = true, hintergrundZeile = wandMs)
            } else {
                s.copy(hintergrund = h)
            }
        }
        h == Wlanhintergrund.AKTIV && s.hintergrundGemeldet -> {
            hinweise += Wlanhinweis.Hintergrund(h)
            s.copy(hintergrund = h, hintergrundGemeldet = false)
        }
        else -> s.copy(hintergrund = h, hintergrundGemeldet = false)
    }

    private fun id(c: Wlanverbindung): String = "${l.boot}-${c.netz}"

    /**
     * Ein anderer `BOOT_COUNT` (oder eine Laufzeit vor dem gespeicherten Beginn – `elapsedRealtime` beginnt nach einem
     * Neustart bei 0): die offenen Sitzungen des früheren Gerätestarts enden (Ende unbekannt) – außer eine noch
     * verbundene mit jüngstem Stand im Fenster ([fortsetzbar]): sie wartet in [vorNeustart] auf ihre Verbindung „schon
     * da“ ([wiederbeleben]), sonst endet sie nach den Verbindungen dieses Laufs.
     */
    private fun geraetestart() {
        offen.values.filter { it.boot != l.boot || it.seitLaufMs > laufMs }.forEach {
            offen.remove(it.id)
            if (fortsetzbar(it)) vorNeustart += it else schliessen(it)
        }
    }

    /**
     * Feature-Test 2 (1.1.2): beim Herunterfahren noch verbunden (kein Ende) und der letzte Stand der Sitzung (Beginn
     * plus gezählte Dauer) liegt höchstens [WlanBewerter.DROSSEL_MS] vor dem Start dieses Geräts (Wanduhr minus
     * Laufzeit) – wie die Drossel: eine zurückgestellte Uhr zählt mit, lieber still als doppelt. Trennte Android das
     * WLAN erst beim Herunterfahren (ein Rückruf `onLost` vor dem Ende des Prozesses setzt ein Ende), zählt die Sitzung
     * auch, wenn das Ende höchstens [WlanBewerter.NEUSTART_LUECKE_MS] vor dem Start liegt.
     */
    private fun fortsetzbar(s: Wlansitzung): Boolean {
        val start = wandMs - laufMs
        val zuletzt = s.beginnWandMs + s.sekunden * MS
        return if (s.endeLaufMs == null) {
            kotlin.math.abs(start - zuletzt) < WlanBewerter.DROSSEL_MS
        } else {
            start - zuletzt in 0..WlanBewerter.NEUSTART_LUECKE_MS
        }
    }

    /**
     * Feature-Test 2 (1.1.2): eine Verbindung „schon da“ nach einem Geräteneustart setzt die beim Herunterfahren offene
     * Sitzung desselben Netzes fort (gleiche Sicherheitsart und gleicher Netzschlüssel – ohne lesbaren Namen beide
     * `null`): neue Kennung und Start, Bewertung, Stufe, Grund und Beginn bleiben, die Dauer zählt weiter (ohne die
     * Zeit des Neustarts). `null` = keine solche Sitzung.
     */
    private fun wiederbeleben(c: Wlanverbindung): Wlansitzung? {
        val s = vorNeustart.firstOrNull {
            !c.bekannt && it.sicherheit == c.sicherheit && WlanBewerter.gleichesNetz(it.schluessel, c.schluessel)
        } ?: return null
        vorNeustart.remove(s)
        val seit = c.seitLaufMs - s.sekunden * MS
        return s.copy(id = id(c), boot = l.boot, seitLaufMs = seit, endeLaufMs = null, offen = true)
    }

    /** Getrennte Verbindungen (Wache): das genaue Ende für offene Sitzungen ohne Ende (Flatter-Fenster beginnt). */
    private fun getrennte() {
        l.getrennt.forEach { r ->
            val s = offen[id(r)] ?: return@forEach
            val ende = r.endeLaufMs ?: laufMs
            if (s.endeLaufMs == null) offen[s.id] = s.copy(endeLaufMs = ende, sekunden = dauer(s, ende))
        }
    }

    /** Eine Verbindung jetzt: offene Sitzung fortsetzen, eine eben getrennte übernehmen (Flattern) – oder neu. */
    private fun verbindung(c: Wlanverbindung) {
        val id = id(c)
        val laufend = offen[id]
        val flatternd = if (laufend == null) flattern(c) else null
        val wieder = if (laufend == null && flatternd == null) wiederbeleben(c) else null
        when {
            // I-1 (1.1.1): verbunden ⇒ kein Ende. Ein Lauf vor den ersten Rückrufen nach einer Neuanmeldung hatte der
            // Sitzung ein Ende gesetzt („Wache meldete sich neu an“); blieb es stehen, schloss ein späterer Lauf die
            // noch bestehende Verbindung ab, und der nächste meldete sie als neu.
            laufend != null -> offen[id] = nachbewerten(fortsetzen(laufend.copy(endeLaufMs = null), c), c)
            flatternd != null -> {
                offen.remove(flatternd.id)
                offen[id] = nachbewerten(fortsetzen(flatternd.copy(id = id, endeLaufMs = null), c), c)
            }
            wieder != null -> offen[id] = nachbewerten(fortsetzen(wieder, c), c)
            else -> neu(c)
        }
        merken(c)
    }

    /** Eine eben (binnen 10 s vor [c]) getrennte Sitzung gleicher Sicherheitsart und gleichen Netzes. */
    private fun flattern(c: Wlanverbindung): Wlansitzung? = offen.values.firstOrNull { s ->
        val ende = s.endeLaufMs
        ende != null && s.boot == l.boot && s.sicherheit == c.sicherheit &&
            WlanBewerter.gleichesNetz(s.schluessel, c.schluessel) && c.seitLaufMs - ende in 0..WlanBewerter.FLATTERN_MS
    }

    /**
     * **F-WLAN-Standortrecht (1.1.11): Nachbewertung.** Eine fortgesetzte Sitzung ohne Netzschlüssel bekommt ihn,
     * sobald Android den Namen herausgibt (Vigil kam in den Vordergrund) – und eine offene/WEP/OWE-Sitzung ohne Befund
     * wird dabei **einmal** als Zwilling geprüft: war das Netz dieses Namens gesichert (gespeichert, Verlauf) ⇒
     * `WLAN_ZWILLING` GEFAHR (außer das Netz ist mit dieser Sicherheitsart vertraut).
     */
    private fun nachbewerten(s: Wlansitzung, c: Wlanverbindung): Wlansitzung {
        val k = c.schluessel
        if (k == null || s.schluessel != null) return s
        val mitNetz = s.copy(schluessel = k)
        val pruefen = s.befund == null && s.sicherheit.meldbar && mitNetz.vertrauensschluessel !in vertraut
        val frueher = if (pruefen) gesichertBekannt(k, l.ort?.konfigurationen.orEmpty()) else null
        return if (frueher == null) {
            mitNetz
        } else {
            melden(mitNetz.copy(befund = Wlanbefund.ZWILLING, frueher = frueher, stufe = null, grund = null))
        }
    }

    private fun fortsetzen(s: Wlansitzung, c: Wlanverbindung): Wlansitzung = s.copy(
        sekunden = maxOf(s.sekunden, dauer(s, laufMs)),
        anmeldeseite = c.anmeldeseite ?: s.anmeldeseite,
        band = c.band ?: s.band,
        standard = c.standard ?: s.standard,
    )

    private fun dauer(s: Wlansitzung, bis: Long): Long = (bis - s.seitLaufMs).coerceAtLeast(0L) / MS

    /**
     * Eine neue Verbindung: gesichert und ohne Befund ⇒ nur Verlauf und Stand; sonst eine Sitzung – Grundlinie (erster
     * Lauf), vertraut, schon gemeldet oder melden.
     */
    private fun neu(c: Wlanverbindung) {
        val frueher = frueher(c)
        val befund = when {
            frueher == null -> null
            c.sicherheit.meldbar && frueher.rang >= Wlansicherheit.PSK.rang -> Wlanbefund.ZWILLING
            !c.sicherheit.meldbar && c.sicherheit.schwaecherAls(frueher) -> Wlanbefund.HERABSTUFUNG
            else -> null
        }
        if (!c.sicherheit.meldbar && befund == null) return
        val basis = sitzung(c, befund, frueher.takeIf { befund != null })
        val s = ohneMeldung(basis, c)?.let { basis.copy(grund = it) } ?: melden(basis)
        offen[s.id] = s
    }

    /**
     * Die stärkste früher gesehene Sicherheit des Netzes von [c]: Verlauf (Verbindungen) und – 1.1.11 – gespeicherte
     * WLANs gleichen Namens ab WPA/WPA2-Personal außer der eigenen Konfiguration der Verbindung (`networkId`); `null` =
     * ohne Netzschlüssel bzw. unbekannt.
     */
    private fun frueher(c: Wlanverbindung): Wlansicherheit? {
        val k = c.schluessel ?: return null
        val andere = l.ort?.konfigurationen.orEmpty().filter { c.netzId == null || it.netzId != c.netzId }
        val gesichert = gesichertBekannt(k, andere)
        return listOfNotNull(netze[k]?.staerkste, gesichert).maxByOrNull { it.rang }
    }

    /** Warum eine neue Sitzung nicht meldet: Grundlinie (erster Lauf, I-1: schon bei ihr da) oder vertraut. */
    private fun ohneMeldung(basis: Wlansitzung, c: Wlanverbindung): Wlanohnemeldung? = when {
        alt == null || schonBeiGrundlinie(c) -> Wlanohnemeldung.GRUNDLINIE
        basis.vertrauensschluessel?.let { it in vertraut } == true -> Wlanohnemeldung.VERTRAUT
        else -> null
    }

    /**
     * **I-1 (Feature-Test 1, 1.1.1):** eine Verbindung, die schon bei der Anmeldung der Wache bestand
     * ([Wlanverbindung.bekannt] `false`, Beginn = Anmeldung) und **nicht nach** dem Setzen der Grundlinie begann, war
     * beim Setzen schon da – sie gehört zur Grundlinie und ist nie neu, auch wenn ihr Rückruf erst nach dem ersten Lauf
     * kam. Nach einem späteren Prozess- oder Geräteneustart liegt die Anmeldung nach der Grundlinie: dann gilt die
     * Regel für „schon da“ (fortsetzen bzw. Lage unbekannt).
     */
    private fun schonBeiGrundlinie(c: Wlanverbindung): Boolean {
        val gesetzt = alt?.gesetztWandMs ?: return false
        return !c.bekannt && wandMs - (laufMs - c.seitLaufMs).coerceAtLeast(0L) <= gesetzt
    }

    private fun sitzung(c: Wlanverbindung, befund: Wlanbefund?, frueher: Wlansicherheit?): Wlansitzung = Wlansitzung(
        id = id(c),
        sicherheit = c.sicherheit,
        beginnWandMs = wandMs - (laufMs - c.seitLaufMs).coerceAtLeast(0L),
        sekunden = (laufMs - c.seitLaufMs).coerceAtLeast(0L) / MS,
        schluessel = c.schluessel,
        band = c.band,
        standard = c.standard,
        gesperrt = c.gesperrt.takeIf { c.bekannt },
        anmeldeseite = c.anmeldeseite,
        mindest = mindest,
        befund = befund,
        frueher = frueher,
        boot = l.boot,
        seitLaufMs = c.seitLaufMs,
    )

    /** Melden – außer derselbe Eimer meldete in den letzten 24 h schon mindestens so hoch. */
    private fun melden(s: Wlansitzung): Wlansitzung {
        val (art, stufe) = when (s.befund) {
            // KONFIGURATION meldet [konfigMelden] ohne Sitzung und ohne Drossel (einmal je gespeichertem WLAN).
            Wlanbefund.ZWILLING, Wlanbefund.KONFIGURATION -> Ereignisart.WLAN_ZWILLING to Meldestufe.GEFAHR
            Wlanbefund.HERABSTUFUNG -> Ereignisart.WLAN_ZWILLING to Meldestufe.WARNUNG
            null -> Ereignisart.WLAN_UNSICHER to WlanBewerter.stufe(s.sicherheit, s.gesperrt, s.mindest)
        }
        val eimer = "${s.schluessel ?: WlanWaechter.OHNE_NAMEN}-${s.sicherheit.kuerzel}"
        val vorher = vergleichseimer(s).mapNotNull { drossel[it]?.takeIf(::imFenster) }.maxByOrNull { it.stufe }
        if (vorher != null && stufe <= vorher.stufe) return s.copy(grund = Wlanohnemeldung.SCHON_GEMELDET)
        drossel[eimer] = Wlandrossel(wandMs, stufe)
        val neu = s.copy(stufe = stufe)
        meldungen += Wlanmeldung(neu, art, stufe)
        return neu
    }

    /**
     * Die Eimer, deren Drossel für [s] zählt. **F-WLAN-Standortrecht (1.1.11):** Android gibt den Namen nur im
     * Vordergrund heraus – dieselbe Verbindung erscheint mal mit, mal ohne Netzschlüssel. Mit Namen zählt darum auch
     * der Eimer ohne Namen (`*-<Art>`), ohne Namen jeder Eimer derselben Art (ohne Namen sind Netze nicht
     * unterscheidbar – wie bis 1.1.10 je Sicherheitsart). **Y-B3 (1.1.12):** mit Namen zählen auch die beim Ausschalten
     * von „Netznamen prüfen“ namenlos gewordenen Eimer `*<n>-<Art>` (welches Netz es war, weiß Vigil dann nicht mehr –
     * lieber still als doppelt nach dem erneuten Einschalten).
     */
    private fun vergleichseimer(s: Wlansitzung): List<String> {
        val art = "-${s.sicherheit.kuerzel}"
        val k = s.schluessel ?: return drossel.keys.filter { it.endsWith(art) }
        return listOf("$k$art") + drossel.keys.filter { it.startsWith(WlanWaechter.OHNE_NAMEN) && it.endsWith(art) }
    }

    /**
     * Im 24-h-Fenster: auch eine zurückgestellte Wanduhr (bis 24 h) zählt noch als „im Fenster“ – lieber still als
     * doppelt; weiter zurück endet es.
     */
    private fun imFenster(d: Wlandrossel): Boolean = kotlin.math.abs(wandMs - d.wandMs) < WlanBewerter.DROSSEL_MS

    /** Verlauf des Netzes (nur mit lesbarem Namen und bekannter Sicherheitsart). */
    private fun merken(c: Wlanverbindung) {
        val k = c.schluessel ?: return
        if (c.sicherheit.rang < 0) return
        netze[k] = netze[k]?.mit(c.sicherheit, wandMs) ?: Netzverlauf(c.sicherheit, wandMs)
    }

    /** Sitzungen, die seit mehr als 10 s getrennt sind (kein Flattern mehr), in die Liste. */
    private fun abschliessen() {
        offen.values.filter { s -> s.endeLaufMs?.let { laufMs - it > WlanBewerter.FLATTERN_MS } == true }.forEach {
            offen.remove(it.id)
            schliessen(it)
        }
    }

    /** In die Liste (nicht Grundlinie und vertraute Netze). */
    private fun schliessen(s: Wlansitzung) {
        if (s.grund == Wlanohnemeldung.GRUNDLINIE || s.grund == Wlanohnemeldung.VERTRAUT) return
        val fertig = s.copy(offen = false, endeLaufMs = null)
        liste[fertig.listenschluessel] = fertig
    }

    /** Die schwächste Verbindung jetzt (unbekannte zuletzt) für die Detailseite. */
    private fun stand(jetzt: List<Wlanverbindung>): Wlanstand {
        val c = jetzt.minByOrNull { if (it.sicherheit.rang < 0) Int.MAX_VALUE else it.sicherheit.rang }
        return Wlanstand(
            sicherheit = c?.sicherheit,
            band = c?.band,
            standard = c?.standard,
            validiert = c?.validiert,
            anmeldeseite = c?.anmeldeseite,
            seitWandMs = c?.let(::seit),
            namenLesbar = jetzt.any { it.schluessel != null },
            mindest = mindest,
            konfigsperre = konfigsperre,
            netz = c?.schluessel,
            verbindung = c?.let(::id),
        )
    }

    /**
     * Beginn der Verbindung [c] für die Detailseite („Verbunden seit“). **Y-B1 (Feature-Test 12, 1.1.12):** meldet die
     * Wache **dieselbe** Verbindung (gleicher Handle und `BOOT_COUNT`) neu als „schon da“ – nach einem Prozess-Neustart
     * bzw. (bis 1.1.11) nach jeder Neuanmeldung beim Öffnen der WLAN-Seite oder Umlegen des Schalters –, bleibt ihr
     * Beginn aus dem letzten Lauf (bzw. der ihrer laufenden Sitzung); bis 1.1.11 sprang „Verbunden seit“ dann auf die
     * Zeit der Anmeldung. Eine neue Verbindung (anderer Handle, anderer Gerätestart) beginnt neu.
     */
    private fun seit(c: Wlanverbindung): Long {
        val berechnet = wandMs - (laufMs - c.seitLaufMs).coerceAtLeast(0L)
        if (c.bekannt) return berechnet
        val v = standVorher
        return v?.seitWandMs?.takeIf { v.verbindung == id(c) } ?: offenVorher[id(c)]?.beginnWandMs ?: berechnet
    }

    private fun grundlinie(jetzt: List<Wlanverbindung>): Grundlinie {
        val grenze = wandMs - WlanBewerter.AUFBEWAHREN_MS
        val behalten = liste.filterValues { it.beginnWandMs >= grenze }.toSortedMap().entries.toList()
            .takeLast(WlanBewerter.HOECHSTENS).associate { it.key to it.value }
        val netzeBehalten = netze.entries.sortedByDescending { it.value.zuletztWandMs }
            .take(WlanBewerter.NETZE_HOECHSTENS)
        val n = sortedMapOf<String, String>()
        n[WlanWaechter.STAND] = stand(jetzt).text
        offen.values.forEach { n[WlanWaechter.OFFEN + it.id] = it.text }
        behalten.forEach { (k, v) -> n[k] = v.text }
        drossel.forEach { (k, v) -> n[WlanWaechter.DROSSEL + k] = v.text }
        netzeBehalten.forEach { (k, v) -> n[WlanWaechter.VERLAUF + k] = v.text }
        vertraut.forEach { (k, v) -> n[WlanWaechter.VERTRAUT + k] = v.text }
        // F-WLAN-Standortrecht (1.1.11): gespeicherte WLANs (nur Prüfwerte), Zeitpunkte und die Betriebsart.
        konfig.entries.sortedByDescending { it.value.seitWandMs }.take(WlanBewerter.KONFIG_HOECHSTENS)
            .forEach { (k, v) -> n[WlanWaechter.KONFIG + k] = v.text }
        konfigGesetzt?.let { n[WlanWaechter.KONFIG_GRUNDLINIE] = "$it" }
        konfigGelesen?.let { n[WlanWaechter.KONFIG_GELESEN] = "$it" }
        ortstand?.let { n[WlanWaechter.ORT] = it.text }
        val gemeldet = offen.values.filter { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }
            .map { WlanWaechter.OFFEN + it.id } +
            behalten.filterValues { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }.keys +
            konfig.filterValues { (it.stufe ?: Meldestufe.HINWEIS) > Meldestufe.HINWEIS }.keys
                .map { WlanWaechter.KONFIG + it }.filter { it in n }
        val gesetzt = alt?.gesetztWandMs ?: wandMs
        return Grundlinie(n.keys.toSortedSet(), gemeldet.toSortedSet(), n, false, gesetzt)
    }

    private companion object {
        const val MS = 1_000L
    }
}

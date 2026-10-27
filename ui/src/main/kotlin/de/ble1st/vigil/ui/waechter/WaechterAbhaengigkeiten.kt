package de.ble1st.vigil.ui.waechter

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.protokoll.Lesemarke
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Wlanhintergrund
import de.ble1st.vigil.kern.waechter.Wlanort
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.ProtokollAbhaengigkeiten
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Was die Wächter-Seiten brauchen (Plan §3.4 `Waechter`, `Waechter/{id}`): Gesundheit (#23) und Grundlinien aller
 * Wächter – **Zustand** (was der Wächter sieht) und **Ausfall** (konnte nicht prüfen) getrennt (Plan §4.3).
 *
 * @property grundlinien `null` = Ablage nicht lesbar (Zustand „unbekannt“, nie „in Ordnung“).
 * @property verdrahtet die in dieser Version laufenden Wächter (`Waechterbereich.waechter` + Abläufe).
 * @property uebernehmbar Wächter mit „Grundlinie übernehmen“ (Mengen-Wächter #1–#6, #8, #11).
 * @property aus Wächter, deren Maßnahme nicht im Soll steht (Zero-Trust, Berechtigungs-Wächter, Sicherheitsprotokoll;
 *   seit M5 Dl. 4 auch Automaten ohne Katalog-ID bzw. ohne Automatik-Einstellung).
 * @property netzwegAusgesetzt #40: die WLAN-Sperre ist gerade ausgesetzt (Besitzliste `netzweg`).
 */
data class Waechterlage(
    val gesundheit: Gesundheitsstand,
    val grundlinien: Grundlinien?,
    val verdrahtet: Set<Waechter>,
    val uebernehmbar: Set<Waechter>,
    val aus: Set<Waechter> = emptySet(),
    val netzwegAusgesetzt: Boolean = false,
    /** #67 Ausweg-Bewerter (M6 Dl. 3): Zustand je Ausweg; `null` = nicht gelesen. */
    val auswege: de.ble1st.vigil.kern.waechter.Auswegbefund? = null,
    /** F-Netzprotokoll-Auswertung (1.1.0): Lage des Wächters aus `netzverkehr.json`; `null` = nicht gelesen. */
    val netz: Netzauswertungslage? = null,
    /** F-WLAN-Standortrecht (1.1.11): „Netznamen prüfen“ live; `null` = nicht gelesen (die Karte fehlt dann). */
    val wlanOrt: Wlanortlage? = null,
)

/**
 * **F-WLAN-Standortrecht (1.1.11, Nutzerentscheidung 26.10.2026, Plan E-113): „Netznamen prüfen“ live** für die
 * WLAN-Seite (`:app/Seitenlagen`, bei jedem Lesen frisch – nichts davon gespeichert).
 *
 * @property gewuenscht der Schalter in Vigil.
 * @property genau `ACCESS_FINE_LOCATION` erteilt (nur der Nutzer erteilt es); [ungefaehr] `ACCESS_COARSE_LOCATION`.
 * @property standortAn Standortfunktion geräteweit an; `null` = nicht lesbar.
 * @property netzname der Name des verbundenen WLANs, nur wenn Android ihn jetzt herausgibt – **nur Anzeige**, nie
 *   gespeichert, nie im Protokoll, nie im Log; [netzschluessel] sein Prüfwert (wie in Meldungen und Protokoll).
 * @property ablehnung **Y-B5 (1.1.12):** die letzte Standortrecht-Anfrage der WLAN-Seite wurde abgelehnt (gemerkt im
 *   Prozess, [Wlananfragegedaechtnis]); nur solange weder das genaue noch das ungefähre Recht erteilt ist.
 * @property hintergrundGewuenscht **F-WLAN-Hintergrund (1.1.14, Plan E-114):** „Auch im Hintergrund prüfen“ in Vigil.
 * @property hintergrundRecht **F-WLAN-Hintergrund (1.1.14):** `ACCESS_BACKGROUND_LOCATION` („Immer zulassen“) erteilt –
 *   nur der Nutzer erteilt es, auf der Einstellungsseite von Android.
 * @property kiosk **F-WLAN-Hintergrund (1.1.14):** der Vigil-Kiosk ist aktiv – die Einstellungsseite von Android ist
 *   dann nicht erreichbar (Lock Task), die Karte sagt ehrlich „erst Kiosk beenden“.
 * @property hintergrundAblehnung **F-WLAN-Hintergrund (1.1.14):** die letzte Anfrage „Immer zulassen“ kam ohne das
 *   Recht zurück (gemerkt im Prozess wie [ablehnung]).
 */
data class Wlanortlage(
    val gewuenscht: Boolean,
    val genau: Boolean,
    val ungefaehr: Boolean,
    val standortAn: Boolean?,
    val netzname: Netzname? = null,
    val netzschluessel: String? = null,
    val ablehnung: Wlanablehnung? = null,
    val hintergrundGewuenscht: Boolean = false,
    val hintergrundRecht: Boolean = false,
    val kiosk: Boolean = false,
    val hintergrundAblehnung: Wlanablehnung? = null,
) {
    val betrieb: Wlanortbetrieb get() = Wlanort(gewuenscht, genau, standortAn).betrieb

    /** F-WLAN-Hintergrund (1.1.14): die zweite Stufe (nur bei aktiver Funktion von Bedeutung). */
    val hintergrund: Wlanhintergrund
        get() = Wlanort(gewuenscht, genau, standortAn, null, hintergrundGewuenscht, hintergrundRecht).hintergrund

    /** Y-B5: die Ablehnung, die die Karte zeigt – nie bei erteiltem (genauem oder ungefährem) Recht. */
    val abgelehnt: Wlanablehnung? get() = ablehnung?.takeIf { !genau && !ungefaehr }

    /** F-WLAN-Hintergrund (1.1.14): die Ablehnung von „Immer zulassen“ – nie bei erteiltem Recht. */
    val hintergrundAbgelehnt: Wlanablehnung? get() = hintergrundAblehnung?.takeIf { !hintergrundRecht }
}

/**
 * **Y-B5 (Feature-Test 12, 1.1.12): Ergebnis einer abgelehnten Standortrecht-Anfrage** der WLAN-Seite – [ABGELEHNT]
 * (Android fragt beim nächsten Mal wieder: „Erneut fragen“) bzw. [DAUERHAFT] („Nicht mehr fragen“ oder zweimal
 * abgelehnt: nur noch die App-Einstellungen).
 */
enum class Wlanablehnung { ABGELEHNT, DAUERHAFT }

/**
 * **Y-B5 (Feature-Test 12, 1.1.12): die letzte Ablehnung, gemerkt im Speicher des Prozesses** (`:app/Bedienung`, je
 * Prozess eine Instanz; nichts gespeichert). Bis 1.1.11 stand sie nur im Zustand der Karte und ging verloren, sobald
 * die WLAN-Seite neu entstand – etwa beim erneuten Öffnen über eine Mitteilung bzw. ein Meldeziel (ersetzt alles über
 * der Startseite, O-4), nach einem Zurück oder im Test nach dem Sprachwechsel mit `am start … ZIEL`. [anwenden] gibt
 * sie der Lage der Seite mit und vergisst sie, sobald das Recht (genau oder ungefähr) erteilt ist.
 */
class Wlananfragegedaechtnis {
    @Volatile
    private var zuletzt: Wlanablehnung? = null

    /** F-WLAN-Hintergrund (1.1.14): dasselbe für die Anfrage „Immer zulassen“ (zweite Stufe). */
    @Volatile
    private var hintergrund: Wlanablehnung? = null

    fun merken(ablehnung: Wlanablehnung?) {
        zuletzt = ablehnung
    }

    fun hintergrundMerken(ablehnung: Wlanablehnung?) {
        hintergrund = ablehnung
    }

    fun anwenden(o: Wlanortlage): Wlanortlage {
        if (o.genau || o.ungefaehr) zuletzt = null
        if (o.hintergrundRecht) hintergrund = null
        return o.copy(ablehnung = zuletzt, hintergrundAblehnung = hintergrund)
    }
}

/** Ein Netzname nur zur Anzeige – [toString] ohne Inhalt (landet so nie versehentlich in einem Log). */
class Netzname(val text: String) {
    override fun equals(other: Any?): Boolean = other is Netzname && other.text == text

    override fun hashCode(): Int = text.hashCode()

    override fun toString(): String = "Netzname(‹…›)"
}

/** Was `ui.waechter` (Wächter, Meldungen) von außen braucht; `:app` implementiert es (Plan §2.2). */
interface WaechterAbhaengigkeiten : NachweisAbhaengigkeiten, ProtokollAbhaengigkeiten, WlanortAbhaengigkeiten {
    /** `null` = Gesundheit nicht lesbar. */
    suspend fun waechterlage(): Waechterlage?

    /** „Jetzt prüfen“: Gesamtlauf auf dem Strang (E-70); Zahl der gelaufenen Wächter, `null` = nicht möglich. */
    suspend fun gesamtlauf(): Int?

    /** Grundlinie := Ist, nur mit frischer PIN im selben Vorgang (`Dienste.grundlinieUebernehmen`, E-49). */
    suspend fun grundlinieUebernehmen(w: Waechter, pin: CharArray): Pinantwort

    /**
     * Einen Eintrag als bekannt bestätigen (Installer-Herkunft je App, 16.10.2026), nur mit frischer PIN
     * (`Dienste.eintragBestaetigen`). Standard: nicht möglich.
     */
    suspend fun eintragBestaetigen(w: Waechter, schluessel: String, pin: CharArray): Pinantwort =
        Pinantwort.NichtPruefbar

    /**
     * Marken der als gelesen markierten Meldungen (Laufnummer und Zeit, [Lesemarke]; nur lokal,
     * `zustand/oberflaeche.json`; nie Protokoll).
     */
    suspend fun gelesen(): Set<Lesemarke>

    suspend fun gelesenSetzen(marken: Set<Lesemarke>): Boolean

    /**
     * **B-6/I-3 (Feature-Test 1, 1.1.1):** die Mitteilungen gelesener Meldungen entfernen – [sachen] = ihre Sachen
     * (`Ereignis.schluessel`), `null` = „Alle gelesen“ (alle Meldungs-Mitteilungen samt Sammelmitteilungen). Ergebnis =
     * Zahl der entfernten. Standard: nichts (Tests, Bilder).
     */
    suspend fun mitteilungenEntfernen(sachen: Set<String>?): Int = 0
}

/**
 * **F-WLAN-Standortrecht (1.1.11): „Netznamen prüfen“** – was die WLAN-Seite von außen braucht (`:app/Bedienung`).
 * Eigene Schnittstelle seit 1.1.12 (Y-B5 kam hinzu), [WaechterAbhaengigkeiten] erbt sie.
 */
interface WlanortAbhaengigkeiten {
    /**
     * **F-WLAN-Standortrecht (1.1.11):** „Netznamen prüfen“ einschalten – eine Verschärfung (mehr Prüfung), darum ohne
     * PIN; nur wenn der Nutzer das genaue Standortrecht im Android-Dialog erteilt hat. `false` = nicht möglich.
     */
    suspend fun wlanNetznamenEinschalten(): Boolean = false

    /** F-WLAN-Standortrecht (1.1.11): ausschalten lockert die Überwachung – nur mit frischer PIN im selben Vorgang. */
    suspend fun wlanNetznamenAusMitPin(pin: CharArray): Pinantwort = Pinantwort.NichtPruefbar

    /**
     * F-WLAN-Standortrecht (1.1.11): die WLAN-Seite ist offen (Vigil im Vordergrund) – die Wache meldet sich neu an,
     * damit Android Netznamen und gespeicherte WLANs jetzt herausgibt. `true` = neu angemeldet (Lauf folgt).
     */
    suspend fun wlanAuffrischen(): Boolean = false

    /**
     * **Y-B5 (Feature-Test 12, 1.1.12):** das Ergebnis der Standortrecht-Anfrage der WLAN-Seite merken (`null` = nicht
     * abgelehnt) – die Lage der Seite ([Wlanortlage.ablehnung]) gibt es zurück, auch nach einem Neuaufbau oder erneuten
     * Öffnen der Seite. Standard: nichts (Tests, Bilder).
     */
    suspend fun wlanAnfrageMerken(ablehnung: Wlanablehnung?) {}

    /**
     * **F-WLAN-Hintergrund (1.1.14, Plan E-114):** „Auch im Hintergrund prüfen“ einschalten – eine Verschärfung, ohne
     * PIN; nur mit „Netznamen prüfen“ an, genauem Recht und dem vom Nutzer erteilten „Immer zulassen“. `false` = nicht
     * möglich. Standard: nicht möglich (Tests, Bilder).
     */
    suspend fun wlanHintergrundEinschalten(): Boolean = false

    /** F-WLAN-Hintergrund (1.1.14): ausschalten lockert – nur mit frischer PIN im selben Vorgang. */
    suspend fun wlanHintergrundAusMitPin(pin: CharArray): Pinantwort = Pinantwort.NichtPruefbar

    /** F-WLAN-Hintergrund (1.1.14): das Ergebnis der Anfrage „Immer zulassen“ merken (`null` = nicht abgelehnt). */
    suspend fun wlanHintergrundAnfrageMerken(ablehnung: Wlanablehnung?) {}

    /**
     * **AA-A1 (Emulator-Feature-Test 14, 1.1.15): Zähler der Läufe des WLAN-Wächters** – zählt nach jedem Lauf hoch
     * (nach einem Rückruf der Wache – verbunden, getrennt, wesentliche Änderung, 2 s entprellt –, „Jetzt prüfen“,
     * Dienststart, 6-h-Lauf). Die sichtbare WLAN-Seite liest danach neu; ein Lauf ohne neue Protokollzeile (etwa das
     * Trennen eines offenen Netzes) änderte bis 1.1.14 nichts an der Seite. Standard: ändert sich nie (Tests, Bilder).
     */
    val wlanStand: StateFlow<Long> get() = KEIN_WLANSTAND
}

/** AA-A1: der Zähler, der sich nie ändert (Standard von [WlanortAbhaengigkeiten.wlanStand]). */
private val KEIN_WLANSTAND = MutableStateFlow(0L)

/** Eine Meldung der Meldungen-Seite: ein Ereignis ab WARNUNG aus dem Protokoll mit seiner Laufnummer. */
data class Meldung(val n: Long, val wandMs: Long, val ereignis: Ereignis) {
    /** Die Marke „gelesen“ genau dieser Zeile (Laufnummer und Zeit – eine neue Kette trifft sie nie). */
    val marke: Lesemarke get() = Lesemarke(n, wandMs)
}

/** Reine Auswahl aus den Protokollzeilen (Tests ohne Android). */
object Waechterlogik {
    /** Ereignisse ab WARNUNG, neueste zuerst (Plan §3.4 `Meldungen`). */
    fun meldungen(zeilen: List<Kettenzeile>): List<Meldung> = zeilen.asReversed().mapNotNull { z ->
        // #43: stumme Arten (Notfall-PIN) erscheinen nie als Meldung – nur im Protokoll.
        Eintraege.alsEreignis(z)?.takeIf { it.stufe != Meldestufe.HINWEIS && it.art !in Meldekanal.STUMM }
            ?.let { Meldung(z.n, z.wandMs, it) }
    }

    /** Die letzten [hoechstens] Zeilen (Ereignis oder Befund) eines Wächters, neueste zuerst. */
    fun letzte(zeilen: List<Kettenzeile>, w: Waechter, hoechstens: Int = LETZTE): List<Pair<Kettenzeile, String>> =
        zeilen.asReversed().asSequence().mapNotNull { z ->
            val e: Ereignis? = Eintraege.alsEreignis(z)
            val b: Waechterbefund? = if (e == null) Eintraege.alsWaechterbefund(z) else null
            when {
                // B-7: der deutsche Meldungstitel statt des Enum-Namens (die Seite übersetzt ihn per Kerntexte).
                e != null && e.quelle == w.titel -> z to titel(e)
                b != null && b.quelle == w.titel -> z to b.text
                // M7-D1-Befund 4: Klartextzeilen SICHERHEIT, die mit dem Wächternamen beginnen (z. B.
                // „Selbstupdate geprüft: …“), gehören ebenfalls zu diesem Wächter.
                e == null && b == null && z.typ == Eintragstyp.SICHERHEIT.name && z.inhalt.startsWith(w.titel) ->
                    z to z.inhalt
                else -> null
            }
        }.take(hoechstens).toList()

    /**
     * Deutscher Meldungstitel eines Ereignisses (Fallback der Anzeige); unlesbar ⇒ Anzeigename der Art (J-3, 1.1.2:
     * nie der rohe Name).
     */
    private fun titel(e: Ereignis): String =
        runCatching { Meldetexte.fuer(e).titel }.getOrDefault(Ereignisnamen.von(e.art))

    /** Bereiche der Wächter-Seite: K-B (#1–#20) und die Abläufe (#21–#23, Boot, #68 DNS-Wächter). */
    val ABLAEUFE: List<Waechter> =
        listOf(
            Waechter.SOLL_ABGLEICH, Waechter.PROTOKOLLKETTE, Waechter.BOOT_ABGLEICH, Waechter.MELDER, Waechter.AUSWEGE,
            Waechter.SELBSTUPDATE, Waechter.DNS_GESUNDHEIT,
        )

    /** Automaten (M5 Dl. 1–3): eigener Abschnitt der Wächter-Seite (Dl. 4), eingestellt auf der Seite `Automatik`. */
    val AUTOMATEN: List<Waechter> = listOf(
        Waechter.USB_AUTOSPERRE, Waechter.USB_FORENSIK, Waechter.DIEBSTAHL_SPERRE, Waechter.INAKTIVITAET,
        Waechter.TAEGLICHER_NEUSTART, Waechter.TERMINE, Waechter.SIM_NOTSCHALTER, Waechter.OFFLINE, Waechter.NETZWEG,
        Waechter.FUNK_AUS, Waechter.KIOSK,
    )

    /** Automaten, die über Automatik-Einstellwerte (E-86) statt Katalog-IDs eingeschaltet werden. */
    val AUTOMATIK_EINSTELLUNG: Set<Waechter> = setOf(Waechter.SIM_NOTSCHALTER, Waechter.OFFLINE, Waechter.FUNK_AUS)

    /** Gerät in fremder Hand (M5 Dl. 2, #32–#37): eigener Abschnitt der Wächter-Seite. */
    val FREMDE_HAND: List<Waechter> =
        listOf(Waechter.FEHLVERSUCHE, Waechter.DISPLAYSPERRE, Waechter.BIOMETRIE, Waechter.BOOT_SPUR)

    val KB: List<Waechter> = Waechter.entries - ABLAEUFE.toSet() - AUTOMATEN.toSet() - FREMDE_HAND.toSet()

    /**
     * Wächter ohne Mengen-Grundlinie: ohne Eintrag „läuft“ statt „noch keine Grundlinie“ (Befund 11). Die
     * Boot-Integrität (N12) führt ihre Grundlinie in einer eigenen Datei, nicht in `grundlinien.json`.
     */
    val OHNE_GRUNDLINIE: Set<Waechter> =
        setOf(
            Waechter.UHR, Waechter.SICHERHEITSPROTOKOLL, Waechter.AUTO_REVOKE, Waechter.FEHLVERSUCHE,
            Waechter.BOOT_SPUR, Waechter.DNS_GESUNDHEIT, Waechter.PATCHSTAND, Waechter.BOOT_INTEGRITAET,
        ) + AUTOMATEN

    const val LETZTE: Int = 10

    /** Grundlinie im Detail gekürzt auf so viele Einträge. */
    const val GRUNDLINIE_KURZ: Int = 15
}

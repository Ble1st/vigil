package de.ble1st.vigil.debug

import android.content.Context
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisse
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.ROLLE
import de.ble1st.vigil.kern.ereignis.SHA256
import de.ble1st.vigil.kern.ereignis.Verarbeitung
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionen
import de.ble1st.vigil.kern.reaktion.ReaktionsSpeicher
import de.ble1st.vigil.kern.reaktion.Reaktionsports
import de.ble1st.vigil.kern.reaktion.Reaktionsquellen
import de.ble1st.vigil.kern.waechter.AdbWaechter
import de.ble1st.vigil.kern.waechter.Adbstand
import de.ble1st.vigil.kern.waechter.Element
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitsablage
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Grundlinienablage
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.KennungenWaechter
import de.ble1st.vigil.kern.waechter.Mengenwaechter
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitslogwaechter
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechterumgebung
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
import de.ble1st.vigil.waechter.KennungenLeser

/**
 * **Nur Debug-Build – Wächter-Simulator** (Plan §3.4 Zeile `Debug`, M4-DoD „jede K-B-Ereignisart am Emulator einmal
 * ausgelöst, richtiger Kanal“): je K-B-Ereignisart ein synthetischer Fall **durch die echten Bewerter** (Mengen-,
 * ADB-, Kennungen-, Konten-, Datenträger-, Uhr-, Sicherheitsprotokoll-Bewerter, Soll-Abgleich, Kettenwächter) und
 * die echte Pipeline (Entprellung 60 s, Flutschutz, Protokoll, Reaktion, Melder). Die **echten Grundlinien und die
 * Gesundheit bleiben unberührt**: die Mengen-, ADB- und Kennungen-Wächter laufen gegen eine Kopie im Speicher, der
 * Kettenwächter mit eigener Gesundheit. Ausnahmen wie bei den Debug-Befehlen: der Sicherheitsprotokoll-Fall sichert
 * seinen Eintrag (Herkunft „Simulator“), der Soll-Abgleich repariert eine **nur gelesen** fehlende Soll-ID über den
 * echten Pfad (das Gerät hat sie ohnehin). Auf dem Strang aufrufen.
 */
internal class Simulator(private val context: Context, private val d: Dienste) {
    /**
     * Alle 34 Arten (M5 Dl. 4, 16.10.2026): K-B, K-C ([SimulatorFremdhand]), [SimulatorHerkunft], die nur gezählten
     * Zustandswechsel, Leihnutzer.
     */
    val arten: List<Ereignisart> = Ereignisart.entries

    /** Debug-Fakt „gesperrt“ für die K-C-Fälle (Schalter auf der Seite; der Emulator hat keinen Sperrbildschirm). */
    @Volatile
    var gesperrt: Boolean = true

    /**
     * **E-88** „Neustart unterdrücken“ (Standard **an**): dann läuft der Fall durch eine Kopie der Pipeline, deren
     * Reaktionstabelle `NEUSTART_BFU` auslässt; stünde in der echten Tabelle ein Neustart, schreibt der Simulator nur
     * die Protokollzeile „Neustart unterdrückt (Debug)“. Alles andere (Melden, Sperren, Kiosk, Protokoll) bleibt echt.
     */
    @Volatile
    var neustartUnterdruecken: Boolean = true

    /** Pipeline-Kopie für E-88 (eigene Entprellung/Flutschutz im Speicher; echte Pfade, Melder und Protokoll). */
    private val ohneNeustart: Ereignisse by lazy {
        val tabelle = object : ReaktionsSpeicher {
            override fun lesen(): Belegung = ohneNeustart(d.daten.reaktionen.lesen())

            override fun schreiben(belegung: Belegung): Result<Unit> =
                Result.failure(UnsupportedOperationException("Simulator schreibt keine Reaktionstabelle"))
        }
        val reaktionen = Reaktionen(
            d.aenderungen,
            Reaktionsquellen(tabelle, d.fakten, d.daten.soll),
            Reaktionsports(d.reaktionsgeraet, d.zustand, d.daten.neustart, d.melder),
            d.daten.protokoll,
            d.uhr,
        )
        Ereignisse(d.daten.protokoll, reaktionen, d.melder, d.strang, d.uhr)
    }

    private val fremdhand = SimulatorFremdhand(d, { gesperrt }, ::umgebung, ::verarbeiten)

    private val herkunft = SimulatorHerkunft(context.packageName, ::umgebung)

    /** F-Netzprotokoll-Auswertung (1.1.0): der echte Wächter gegen eine Kopie des Stands im Speicher. */
    private val netz = SimulatorNetz(context.packageName, ::umgebung)

    /** Einen Fall auslösen; Ergebnis als eine Zeile (auch im Logcat, Tag `VigilDebug`). */
    fun ausloesen(art: Ereignisart): String {
        eingespeist = null
        val text = runCatching { fall(art) }.getOrElse { "Fehler ${it.javaClass.simpleName}: ${it.message}" }
        // M4-Gesamttest Befund 6: die **tatsächliche** Stufe des eingespeisten Ereignisses (nicht die Standardstufe).
        val stufe = eingespeist ?: erwarteteStufe(art)
        val kanal = kanal(art, stufe)
        val zeile = "simulator ${art.name} (Stufe $stufe, Kanal $kanal): $text"
        Log.i(TAG, zeile)
        return zeile
    }

    /** Stufe des zuletzt eingespeisten Ereignisses dieses Falls. */
    private var eingespeist: Meldestufe? = null

    @Suppress("CyclomaticComplexMethod") // ein Zweig je Ereignisart
    private fun fall(art: Ereignisart): String = when (art) {
        Ereignisart.BEDIENUNGSHILFE_NEU -> menge(Waechter.BEDIENUNGSHILFEN, art, nutzlast = ::mitDetail)
        Ereignisart.ZUGRIFF_NEU -> menge(Waechter.BENACHRICHTIGUNGSZUGRIFF, art)
        Ereignisart.GERAETEADMIN_NEU -> menge(Waechter.GERAETEADMINS, art, nutzlast = ::mitDetail)
        Ereignisart.AUTOFILL_NEU -> menge(Waechter.AUTOFILL, art)
        Ereignisart.OVERLAY_NEU -> menge(Waechter.OVERLAY, art)
        Ereignisart.APP_AUFFAELLIG -> menge(Waechter.INSTALL_ERLAUBNIS, art) { e ->
            standard(e) + (BEFUND to "darf unbekannte Apps installieren")
        }
        Ereignisart.NUTZER_CA_NEU ->
            menge(Waechter.NUTZER_CA, art, CA) { e -> mapOf(SHA256 to e.schluessel, NAME to e.name) }
        Ereignisart.STANDARD_APP_GEAENDERT -> menge(Waechter.STANDARD_APPS, art, BROWSER) { e ->
            standard(e) + (ROLLE to e.schluessel.substringBefore('='))
        }
        Ereignisart.ADB_AN -> adb()
        Ereignisart.SICHERHEITSPROTOKOLL -> sicherheitsprotokoll()
        Ereignisart.KENNUNG_GEAENDERT -> kennung()
        Ereignisart.KONTO_GEAENDERT -> mitGrundlinie(Waechter.KONTEN) { AppDebugBefehle(context, d).kontoTest(false) }
        Ereignisart.DATENTRAEGER_EIN ->
            mitGrundlinie(Waechter.DATENTRAEGER) { AppDebugBefehle(context, d).datentraegerTest(true) }
        Ereignisart.DATENTRAEGER_AUS ->
            mitGrundlinie(Waechter.DATENTRAEGER) { AppDebugBefehle(context, d).datentraegerTest(false) }
        Ereignisart.UHR_VERSTELLT -> AppDebugBefehle(context, d).uhrTest(UHR_ZURUECK_MS)
        Ereignisart.SOLL_ABWEICHUNG -> sollAbweichung()
        Ereignisart.PROTOKOLL_BRUCH -> kettenbruch()
        // 16.10.2026: Installer-Herkunft, Bluetooth-Kopplung, Tracker-Scan (SimulatorHerkunft).
        Ereignisart.INSTALLER_AUFFAELLIG -> herkunft.installer()
        Ereignisart.BLUETOOTH_KOPPLUNG -> herkunft.bluetooth()
        Ereignisart.TRACKER_NEU -> herkunft.tracker()
        // F-Rufumleitung (1.1.0): der echte Rufumleitungs-Wächter gegen eine Grundlinien-Kopie (SimulatorHerkunft).
        Ereignisart.RUFUMLEITUNG_AN -> herkunft.rufumleitung(an = true)
        Ereignisart.RUFUMLEITUNG_AUS -> herkunft.rufumleitung(an = false)
        // F-Eingriffswerkzeuge (1.1.0): der echte Wächter gegen eine Grundlinien-Kopie (SimulatorHerkunft).
        Ereignisart.EINGRIFFSWERKZEUG -> herkunft.eingriff(app = true)
        Ereignisart.EINGRIFF_INDIZ -> herkunft.eingriff(app = false)
        // F-Kamera/Mikrofon bei Sperre (1.1.0): der echte Wächter gegen eine Grundlinien-Kopie (SimulatorHerkunft).
        Ereignisart.KAMERA_BEI_SPERRE -> herkunft.sensor(kamera = true)
        Ereignisart.MIKROFON_BEI_SPERRE -> herkunft.sensor(kamera = false)
        // F-Bildschirmübertragung (1.1.0): der echte Wächter gegen eine Grundlinien-Kopie (SimulatorHerkunft).
        Ereignisart.BILDSCHIRM_UEBERTRAGUNG -> herkunft.uebertragung()
        // F-WLAN-Wächter (1.1.0): der echte Wächter gegen eine Grundlinien-Kopie (SimulatorHerkunft).
        Ereignisart.WLAN_UNSICHER -> herkunft.wlan(zwilling = false)
        Ereignisart.WLAN_ZWILLING -> herkunft.wlan(zwilling = true)
        // F-Netzprotokoll-Auswertung (1.1.0): echter Wächter, Stand-Kopie und erfundener Stapel (SimulatorNetz).
        Ereignisart.NETZ_NEUE_ZIELE, Ereignisart.NETZ_BEI_SPERRE, Ereignisart.NETZ_DNS_UMGEHUNG ->
            netz.fall(art) ?: "nicht simulierbar"
        // M5 Dl. 4: K-C und Zustandswechsel (SimulatorFremdhand nennt jede Art einzeln, Konsist).
        else -> fremdhand.fall(art) ?: "nicht simulierbar"
    }

    /**
     * Mengen-Wächter (#1–#6, #8, #11): der echte [Mengenwaechter] gegen eine **Kopie** der Grundlinie, Ist = die
     * bekannten Elemente + ein synthetisches fremdes Element ⇒ genau ein Ereignis der festen Art.
     */
    private fun menge(
        w: Waechter,
        art: Ereignisart,
        element: Element = DIENST,
        nutzlast: (Element) -> Map<String, String> = ::standard,
    ): String {
        val basis = runCatching { d.daten.grundlinien.lesen().von(w) }.getOrNull() ?: Grundlinie(emptySet())
        val ist = basis.bekannt.map { Element(it, basis.namen[it] ?: it, fremd = false) } + element
        val u = umgebung(Grundlinien().mit(w, basis.copy(gemeldet = basis.gemeldet - element.schluessel)))
        val b = Mengenwaechter(w, art, { ist }, u, nutzlast).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /** #7: der echte [AdbWaechter] mit „USB-Debugging an“ gegen eine leere Grundlinie (Phase laut Einführung). */
    private fun adb(): String {
        val u = umgebung(Grundlinien())
        val einfuehrung = { d.daten.einfuehrung.lesen().abgeschlossen }
        val b = AdbWaechter({ Adbstand(adb = true, entwickler = true) }, u, einfuehrung, { false }, {}).laufen()
        return "${b.text}; Ereignisse ${b.ereignisse} (vor der Einführung HINWEIS, danach GEFAHR)"
    }

    /** #9: ein synthetischer `LOGGING_STOPPED` durch die Tag → Stufe-Tabelle (GEFAHR). */
    private fun sicherheitsprotokoll(): String {
        val w = d.waechter.lauf(Waechter.SICHERHEITSPROTOKOLL) as? Sicherheitslogwaechter
            ?: return "Sicherheitsprotokoll-Wächter nicht verdrahtet"
        val tag = Sicherheitstag.LOGGING_STOPPED.nummer
        val e = Sicherheitslogeintrag(-1, tag, d.uhr.wandMs() * NS_JE_MS, emptyList())
        val b = w.auswerten(listOf(e), HERKUNFT)
        return "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /** #17: der echte [KennungenWaechter] mit Gerätename „Vigil-Simulator“ gegen eine Kopie der Grundlinie. */
    private fun kennung(): String = mitGrundlinie(Waechter.KENNUNGEN) {
        val basis = d.daten.grundlinien.lesen().von(Waechter.KENNUNGEN) ?: Grundlinie(emptySet())
        val ist = KennungenLeser(context).lesen() + (Kennung.GERAETENAME to "Vigil-Simulator")
        val b = KennungenWaechter({ ist }, umgebung(Grundlinien().mit(Waechter.KENNUNGEN, basis))).laufen()
        "${b.text}; Ereignisse ${b.ereignisse}"
    }

    /**
     * #21: der echte [Abgleichlauf] mit einem Gerät, das **eine** Soll-ID beim Lesen als „aus“ meldet (sonst echt);
     * die Reparatur läuft über den echten Pfad und das echte Gerät (die ID ist dort ohnehin an).
     */
    private fun sollAbweichung(): String {
        val soll = d.daten.soll.lesen().ids
        val ziel = (listOf(USB) + soll.sortedBy { it.wert }).firstOrNull { it in soll && d.geraet.ist(it) == true }
            ?: return "keine gesetzte Soll-ID – erst Einführung/Stufe anwenden"
        val leser = object : Geraet {
            override fun unterstuetzt(): Set<KatalogId> = d.geraet.unterstuetzt()

            override fun ist(id: KatalogId): Boolean? = if (id == ziel) false else d.geraet.ist(id)

            override fun setzen(id: KatalogId, an: Boolean): Result<Unit> = d.geraet.setzen(id, an)
        }
        val lauf = Abgleichlauf(
            d.daten.soll, leser, d.aenderungen, d.fakten, { emptySet() }, d.gesundheit, d.verteiler::ereignis,
            { b -> d.ereignisse.befund(b) }, d.uhr,
        )
        val b = lauf.laufen()
        return "ID ${ziel.wert} als „aus“ gelesen: abweichend=${b.befund?.abweichend?.map { it.wert }} " +
            "reparatur=${b.reparatur?.javaClass?.simpleName} ausfall=${b.ausfall ?: "-"}"
    }

    /** #22: der echte [Kettenwaechter] mit einem synthetischen Bruch (eigene Gesundheit, die echte Kette bleibt). */
    private fun kettenbruch(): String {
        val k = Kettenwaechter(
            { Kettenbefund.Bruch(0, "Simulator") },
            Gesundheit(SpeicherGesundheit(), d.uhr) {},
            d.verteiler::ereignis,
            { b -> d.ereignisse.befund(b) },
            d.uhr,
        )
        return "Befund ${k.laufen()}"
    }

    /** Ohne echte Grundlinie den Wächter einmal echt laufen lassen (setzt sie, ohne Ereignis), dann den Fall. */
    private fun mitGrundlinie(w: Waechter, fall: () -> String): String {
        if (runCatching { d.daten.grundlinien.lesen().von(w) }.getOrNull() == null) d.waechter.laufen(w)
        return fall()
    }

    /** Umgebung mit Grundlinien-Kopie und eigener Gesundheit, aber echter Pipeline (Strang des Aufrufers). */
    private fun umgebung(start: Grundlinien): Waechterumgebung = Waechterumgebung(
        SpeicherGrundlinien(start),
        Gesundheit(SpeicherGesundheit(), d.uhr) {},
        { e: Ereignis -> verarbeiten(e) },
        { b -> d.ereignisse.befund(b) },
        d.uhr,
    )

    /** Ereignis sofort durch die Pipeline (wir sind schon auf dem Strang) und Ergebnis ins Log. */
    private fun verarbeiten(e: Ereignis) {
        val unterdrueckt = neustartUnterdruecken
        val v = if (unterdrueckt) ohneNeustart.verarbeiten(e) else d.ereignisse.verarbeiten(e)
        val neustart = runCatching { d.daten.reaktionen.lesen().fuer(e.art) }.getOrDefault(emptySet())
            .any { it.aktion == Aktion.NEUSTART_BFU }
        if (unterdrueckt && neustart && v is Verarbeitung.Weitergegeben) {
            val text = "${e.art}: NEUSTART_BFU – Neustart unterdrückt (Debug)"
            d.daten.protokoll.eintragen(Eintraege.text(Eintragstyp.REAKTION, d.uhr.wandMs(), d.uhr.laufMs(), text))
            Log.i(TAG, "simulator $text")
        }
        val wie = when (v) {
            is Verarbeitung.Entprellt -> "entprellt (60 s)"
            is Verarbeitung.Gezaehlt -> "nur gezählt"
            is Verarbeitung.Weitergegeben -> if (v.gefaltet) "Flutschutz: zusammengefasst" else "protokolliert"
        }
        val kanal = kanal(e.art, e.stufe)
        if (eingespeist == null || e.art != Ereignisart.SOLL_ABWEICHUNG) eingespeist = e.stufe
        Log.i(TAG, "simulator eingespeist ${e.art} stufe=${e.stufe} kanal=$kanal: $wie")
    }

    /** E-88: jede Art ohne `NEUSTART_BFU` (bliebe nichts, dann Melden – erlaubt für jede Art). */
    private fun ohneNeustart(b: Belegung): Belegung = Belegung(
        Ereignisart.entries.associateWith { a ->
            b.fuer(a).filterNot { it.aktion == Aktion.NEUSTART_BFU }.toSet().ifEmpty { setOf(Reaktion(Aktion.MELDEN)) }
        },
    )

    private class SpeicherGrundlinien(var g: Grundlinien) : Grundlinienablage {
        override fun lesen(): Grundlinien = g

        override fun schreiben(g: Grundlinien): Result<Unit> = Result.success(Unit).also { this.g = g }
    }

    private class SpeicherGesundheit(var s: Gesundheitsstand = Gesundheitsstand()) : Gesundheitsablage {
        override fun lesen(): Gesundheitsstand = s

        override fun schreiben(stand: Gesundheitsstand): Result<Unit> = Result.success(Unit).also { s = stand }
    }

    private companion object {
        const val TAG = "VigilDebug"
        const val HERKUNFT = "Simulator"
        const val NS_JE_MS = 1_000_000L
        const val UHR_ZURUECK_MS = -7_200_000L
        val USB = KatalogId("usb_file_transfer")
        const val SIM_PAKET = "de.ble1st.vigil.simulator"
        val DIENST = Element("$SIM_PAKET/.SimDienst", "Vigil-Simulator", SIM_PAKET, fremd = true)
        val CA = Element("5157".repeat(16), "CN=Vigil Simulator-CA", null, fremd = true)
        val BROWSER = Element("Browser=$SIM_PAKET", "Vigil-Simulator", SIM_PAKET, fremd = true)

        fun standard(e: Element): Map<String, String> = Mengenwaechter.standardNutzlast(e)

        fun mitDetail(e: Element): Map<String, String> = standard(e) + (DETAIL to e.schluessel)
    }
}

/** Kanal der erwarteten Meldung; Notfall-PIN stumm (E-81): „keine Benachrichtigung erwartet“. */
internal fun kanal(art: Ereignisart, stufe: Meldestufe): String = when {
    art in Meldekanal.STUMM -> "keiner – stumm, keine Benachrichtigung erwartet"
    else -> Meldekanal.fuer(stufe)?.id ?: "keiner"
}

/**
 * M4-Gesamttest Befund 6: die Stufe, die ein Simulator-Fall **tatsächlich** erzeugt (Knopf-Beschriftung) – Uhr −2 h
 * ist eine Warnung, der Sicherheitsprotokoll-Fall `LOGGING_STOPPED` eine Gefahr, ADB vor der Einführung ein Hinweis.
 */
internal fun erwarteteStufe(art: Ereignisart, einfuehrungFertig: Boolean = true): Meldestufe = when (art) {
    Ereignisart.UHR_VERSTELLT, Ereignisart.FEHLVERSUCHE_SCHWELLE -> Meldestufe.WARNUNG
    Ereignisart.SICHERHEITSPROTOKOLL -> Meldestufe.GEFAHR
    Ereignisart.ADB_AN -> if (einfuehrungFertig) Meldestufe.GEFAHR else Meldestufe.HINWEIS
    else -> art.stufe
}

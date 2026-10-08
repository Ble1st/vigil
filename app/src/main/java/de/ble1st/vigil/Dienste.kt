package de.ble1st.vigil

import android.content.Context
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.daten.Daten
import de.ble1st.vigil.daten.DatenOrte
import de.ble1st.vigil.daten.protokoll.Startbericht
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.daten.speicher.Merkerliste
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.geraet.AndroidGeraetezustand
import de.ble1st.vigil.geraet.AndroidSystemlage
import de.ble1st.vigil.geraet.DpmGeraet
import de.ble1st.vigil.geraet.DpmReaktionsgeraet
import de.ble1st.vigil.geraet.Eigenquelle
import de.ble1st.vigil.geraet.Eigenstand
import de.ble1st.vigil.geraet.FaktenSammler
import de.ble1st.vigil.geraet.Geraetemerker
import de.ble1st.vigil.geraet.Massnahmentabelle
import de.ble1st.vigil.geraet.Massnahmenwerte
import de.ble1st.vigil.geraet.Neustart
import de.ble1st.vigil.geraet.Pakete
import de.ble1st.vigil.geraet.SperrenJetzt
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Kachelschalter
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.ereignis.Ereignisse
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.reaktion.Reaktionen
import de.ble1st.vigil.kern.reaktion.Reaktionsports
import de.ble1st.vigil.kern.reaktion.Reaktionsquellen
import de.ble1st.vigil.kern.selbsttest.Selbsttest
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand
import de.ble1st.vigil.kern.selbsttest.Selbsttestergebnis
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.sicherheit.Nachweisstelle
import de.ble1st.vigil.laufzeit.Laufzeit
import de.ble1st.vigil.laufzeit.LogMelder
import de.ble1st.vigil.laufzeit.VigilStrang
import de.ble1st.vigil.laufzeit.anker.Verteiler
import java.io.OutputStream

/**
 * **Verdrahtung von Hand** (Plan §2.2: `VigilApp` als Kompositionswurzel, kein DI-Framework). Ein schlanker
 * Container statt Dagger/Hilt/Koin: Vigil hat eine Handvoll Objekte mit fester Lebensdauer „Prozess“, die
 * Abhängigkeiten stehen hier als lesbarer Konstruktorbaum, und Fehler zeigt der Compiler statt einer Laufzeit-
 * Auflösung – ein Framework brächte Annotationsverarbeitung, Bauzeit und eine zweite Regelwelt neben dem
 * Modulgraphen (Plan §2.3), ohne etwas zu prüfen, was `pruefeModulgraph` und Konsist nicht schon prüfen.
 *
 * Genau **eine** Instanz je Prozess ([VigilApplication]); die Dateien von `:daten` sind über ihre Objekte
 * synchronisiert. Konstruktion ohne Binder- und Dateizugriff; alles Blockierende läuft auf dem [strang].
 */
class Dienste(context: Context) {
    private val app: Context = context.applicationContext

    val uhr: Uhr = SystemUhr
    val strang: VigilStrang = VigilStrang()

    val zugriff: AndroidDpmZugriff = AndroidDpmZugriff(app)
    val zustand: AndroidGeraetezustand = AndroidGeraetezustand(app, zugriff)
    val daten: Daten = Daten(DatenOrte.aus(app), AndroidSchluesselquelle(app), uhr, zustand::boot)

    /**
     * Maßnahmenwerte aus den Einstellungen (E-43, `zustand/werte.json`); unlesbar ⇒ wirft (die Maßnahme liest dann
     * `null`, nie still die Vorgabe).
     */
    val werte: () -> Massnahmenwerte = { Massnahmenwerte.aus(daten.werte.lesen()) }
    val massnahmen: Massnahmentabelle = Massnahmentabelle(zugriff, werte, DateiMerker(daten.geraetemerker))
    val geraet: DpmGeraet = DpmGeraet(zugriff, massnahmen)
    val system: AndroidSystemlage = AndroidSystemlage(app)
    val fakten: FaktenSammler = FaktenSammler(system, massnahmen, Eigenquelle(::eigenstand), werte, app.packageName)

    /** Stand des Prüfstellen-Selbsttests: `false` bis er beim Start bestanden ist (fail-closed). */
    val selbsttest: Selbsttestlauf = Selbsttestlauf()

    /** Fremde Bedienungshilfe ⇒ Einmal-Token (E-31); nicht lesbar zählt als aktiv. */
    val frischePin: FrischePin = FrischePin(uhr) { runCatching { system.fremdeBedienungshilfe() }.getOrDefault(true) }

    /** PIN, Codes, Biometrie: die eine Stelle, die eine bestandene Abfrage bestätigt (M3, `kern/sicherheit`). */
    val nachweis: Nachweisstelle = Nachweisstelle(
        daten.pin, daten.bremse, daten.pfeffer, daten.zufall, uhr, zustand::boot, frischePin, daten.protokoll,
    )

    /** Die Oberfläche (`:ui`) über ihr Abhängigkeits-Interface; eine Instanz je Prozess. */
    val bedienung: Bedienung by lazy { Bedienung(this, app) }

    val aenderungen: Aenderungen = Aenderungen(
        geraet, daten.soll, daten.protokoll, uhr, frischePin, Pfadumgebung(daten.reaktionen, selbsttest),
    )

    private val melder = LogMelder()

    /** Reaktionen (Pipeline) und der Neustart von Hand (Neustart-Kachel, mit PIN). */
    val reaktionen: Reaktionen = Reaktionen(
        aenderungen,
        Reaktionsquellen(daten.reaktionen, fakten, daten.soll),
        Reaktionsports(
            DpmReaktionsgeraet(SperrenJetzt(zugriff), Neustart(zugriff, zustand), Pakete(zugriff)),
            zustand,
            daten.neustart,
            melder,
        ),
        daten.protokoll,
        uhr,
    )
    /** Kacheln (M3 Dl. 3): verschärfen ohne PIN (Herkunft KACHEL), lockern nur in der Entschärfen-Activity. */
    val kachelschalter: Kachelschalter = Kachelschalter(aenderungen, geraet, fakten, zustand::deviceOwner)

    val ereignisse: Ereignisse = Ereignisse(daten.protokoll, reaktionen, melder, strang, uhr, daten.ereignisstand)

    /** Laufzeit (M4): Strang und Verteiler der System-Signale (Prozessanker, Device-Admin-Rückrufe, Boot). */
    val laufzeit: Laufzeit = Laufzeit(strang, Verteiler(strang) { e -> ereignisse.verarbeiten(e) })

    /** Startroutine auf dem Strang einreihen (Prozessstart, [VigilApplication.onCreate]). */
    fun starten() = strang.einreihen { startroutine() }

    /**
     * Beim Start, vor allem anderen auf dem Strang: (1) Protokollkette prüfen (`DatenStart`, E-35/E-37) und das
     * Ergebnis in die Pipeline geben, (2) Prüfstellen-Selbsttest – bis er bestanden ist, verweigert der
     * Änderungspfad jede Verschärfung am Gerät.
     */
    fun startroutine(): Pair<Startbericht?, Selbsttestergebnis> {
        val bericht = runCatching { daten.start.pruefen() }
            .onFailure { Log.e(TAG, "Protokoll-Start gescheitert: ${it.javaClass.simpleName}") }.getOrNull()
        bericht?.let { b ->
            Log.i(TAG, "Protokoll beim Start: ${b.vorher} → ${b.nachher}")
            b.ereignis?.let(ereignisse::verarbeiten)
            b.ausfall?.let(ereignisse::befund)
        }
        return bericht to selbsttestAusfuehren()
    }

    /** Selbsttest ausführen, Stand setzen, Ergebnis ins Protokoll (Eintragstyp SELBSTTEST). */
    fun selbsttestAusfuehren(): Selbsttestergebnis {
        val e = runCatching { Selbsttest.ausfuehren(massnahmen) }
            .getOrElse { Selbsttestergebnis.Gescheitert(listOf("Ausnahme ${it.javaClass.simpleName}")) }
        selbsttest.bestanden = e == Selbsttestergebnis.Bestanden
        val text = when (e) {
            Selbsttestergebnis.Bestanden -> "Prüfstellen-Selbsttest bestanden"
            is Selbsttestergebnis.Gescheitert -> "Prüfstellen-Selbsttest gescheitert: ${e.gruende.joinToString("; ")}"
        }
        val zeile = Eintraege.text(Eintragstyp.SELBSTTEST, uhr.wandMs(), uhr.laufMs(), text)
        val geschrieben = daten.protokoll.eintragen(zeile)
        Log.i(TAG, "$text (Protokoll ${if (geschrieben.isSuccess) "geschrieben" else "nicht schreibbar"})")
        return e
    }

    /**
     * Einfacher Export (E-46): Protokoll + Kopf als ZIP nach [oeffnen], danach `letzterExportWandMs` und eine Zeile
     * SICHERHEIT. Auf dem Strang aufrufen. `false` = nichts gemerkt.
     */
    fun exportieren(oeffnen: () -> OutputStream?): Boolean {
        val bericht = oeffnen()?.use { daten.exporteur.schreiben(it) }?.getOrNull()
        val gemerkt = bericht != null && daten.export.merken(uhr.wandMs()).isSuccess
        if (bericht != null) nachweis.notieren("Export geschrieben (${bericht.zeilen} Zeilen, ${bericht.bytes} Byte)")
        return gemerkt
    }

    /** Eigener Stand aus `:daten` für den Faktensammler; Export seit M3 (E-46), Kiosk folgt in M6. */
    private fun eigenstand(): Eigenstand {
        val pin = daten.pin.lesen()
        val stand = pin.getOrNull()
        return Eigenstand(
            pinGesetzt = stand?.pin != null,
            pinSpeicherLesbar = pin.isSuccess,
            codesUebrig = if (pin.isSuccess) stand?.codes?.uebrig ?: 0 else null,
            letzterExportWandMs = daten.export.letzterExportWandMs(),
            uhrmarkeWandMs = daten.uhrmarke.lesen(),
            kioskEigene = emptySet(),
            notrufBestaetigt = false,
        )
    }

    /** Stand des Selbsttests für den Änderungspfad (Port `SelbsttestStand`). */
    class Selbsttestlauf : SelbsttestStand {
        @Volatile
        var bestanden: Boolean = false

        override fun bestanden(): Boolean = bestanden
    }

    /** `:daten/Merkerliste` als Port `Geraetemerker` von `:geraet`. */
    private class DateiMerker(private val liste: Merkerliste) : Geraetemerker {
        override fun lesen(): Set<String> = liste.lesen()

        override fun schreiben(merker: Set<String>): Result<Unit> = liste.schreiben(merker)
    }

    /** Wanduhr und `elapsedRealtime`. */
    object SystemUhr : Uhr {
        override fun wandMs(): Long = System.currentTimeMillis()

        override fun laufMs(): Long = SystemClock.elapsedRealtime()
    }

    private companion object {
        const val TAG = "Vigil"
    }
}

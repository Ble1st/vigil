package de.ble1st.vigil

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import de.ble1st.vigil.daten.Daten
import de.ble1st.vigil.daten.DatenOrte
import de.ble1st.vigil.daten.protokoll.Startbericht
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.daten.speicher.Merkerliste
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.geraet.AndroidFunk
import de.ble1st.vigil.geraet.AndroidGeraetezustand
import de.ble1st.vigil.geraet.AndroidSupportmeldung
import de.ble1st.vigil.geraet.AndroidSystemlage
import de.ble1st.vigil.geraet.DpmGeraet
import de.ble1st.vigil.geraet.DpmReaktionsgeraet
import de.ble1st.vigil.geraet.Eigenquelle
import de.ble1st.vigil.geraet.Eigenstand
import de.ble1st.vigil.geraet.FaktenSammler
import de.ble1st.vigil.geraet.Geraetemerker
import de.ble1st.vigil.geraet.Installierer
import de.ble1st.vigil.geraet.Laufzeitrestriktionen
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.geraet.Massnahmentabelle
import de.ble1st.vigil.geraet.Massnahmenwerte
import de.ble1st.vigil.geraet.Neustart
import de.ble1st.vigil.geraet.Pakete
import de.ble1st.vigil.geraet.Selbstgewaehrung
import de.ble1st.vigil.geraet.Sicherheitsprotokolle
import de.ble1st.vigil.geraet.SperrenJetzt
import de.ble1st.vigil.geraet.alsKern
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.aenderung.Kachelschalter
import de.ble1st.vigil.kern.aenderung.Kioskumgebung
import de.ble1st.vigil.kern.aenderung.Laufzeitumgebung
import de.ble1st.vigil.kern.aenderung.Paketumgebung
import de.ble1st.vigil.kern.aenderung.Pfadumgebung
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Funklage
import de.ble1st.vigil.kern.automatik.Netzweglage
import de.ble1st.vigil.kern.automatik.Simzustand
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.DETAIL
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisse
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.ROLLE
import de.ble1st.vigil.kern.ereignis.SHA256
import de.ble1st.vigil.kern.ereignis.Verarbeitung
import de.ble1st.vigil.kern.frist.Fristumgebung
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.reaktion.Reaktionen
import de.ble1st.vigil.kern.reaktion.Reaktionsports
import de.ble1st.vigil.kern.reaktion.Reaktionsquellen
import de.ble1st.vigil.kern.selbsttest.Selbsttest
import de.ble1st.vigil.kern.selbsttest.SelbsttestStand
import de.ble1st.vigil.kern.selbsttest.Selbsttestergebnis
import de.ble1st.vigil.kern.sicherheit.FrischePin
import de.ble1st.vigil.kern.sicherheit.Nachweisstelle
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.waechter.AdbWaechter
import de.ble1st.vigil.kern.waechter.AppAbgleich
import de.ble1st.vigil.kern.waechter.AppPruefungWaechter
import de.ble1st.vigil.kern.waechter.Appbindung
import de.ble1st.vigil.kern.waechter.Appquellen
import de.ble1st.vigil.kern.waechter.AutoRevokeWaechter
import de.ble1st.vigil.kern.waechter.BerechtigungsWaechter
import de.ble1st.vigil.kern.waechter.BiometrieWaechter
import de.ble1st.vigil.kern.waechter.BluetoothWaechter
import de.ble1st.vigil.kern.waechter.BootintegritaetWaechter
import de.ble1st.vigil.kern.waechter.BootspurWaechter
import de.ble1st.vigil.kern.waechter.Bootspurquellen
import de.ble1st.vigil.kern.waechter.DatentraegerWaechter
import de.ble1st.vigil.kern.waechter.DisplaysperreWaechter
import de.ble1st.vigil.kern.waechter.EingriffWaechter
import de.ble1st.vigil.kern.waechter.Element
import de.ble1st.vigil.kern.waechter.FehlversuchsWaechter
import de.ble1st.vigil.kern.waechter.Fremddienststand
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.InstallerHerkunftWaechter
import de.ble1st.vigil.kern.waechter.KennungenWaechter
import de.ble1st.vigil.kern.waechter.Kettenmerkmal
import de.ble1st.vigil.kern.waechter.KontenWaechter
import de.ble1st.vigil.kern.waechter.Mengenwaechter
import de.ble1st.vigil.kern.waechter.NetzauswertungWaechter
import de.ble1st.vigil.kern.waechter.PatchstandWaechter
import de.ble1st.vigil.kern.waechter.Pruefsalz
import de.ble1st.vigil.kern.waechter.RestriktionLage
import de.ble1st.vigil.kern.waechter.RufumleitungWaechter
import de.ble1st.vigil.kern.waechter.SensorWaechter
import de.ble1st.vigil.kern.waechter.Sicherheitslogquellen
import de.ble1st.vigil.kern.waechter.Sicherheitslogwaechter
import de.ble1st.vigil.kern.waechter.SollAbgleich
import de.ble1st.vigil.kern.waechter.Sperrstufe
import de.ble1st.vigil.kern.waechter.TrackerWaechter
import de.ble1st.vigil.kern.waechter.Trackerscan
import de.ble1st.vigil.kern.waechter.UebertragungWaechter
import de.ble1st.vigil.kern.waechter.UhrWaechter
import de.ble1st.vigil.kern.waechter.Verwaltung
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechter.AUTOFILL
import de.ble1st.vigil.kern.waechter.Waechter.BEDIENUNGSHILFEN
import de.ble1st.vigil.kern.waechter.Waechter.BENACHRICHTIGUNGSZUGRIFF
import de.ble1st.vigil.kern.waechter.Waechter.GERAETEADMINS
import de.ble1st.vigil.kern.waechter.Waechter.INSTALL_ERLAUBNIS
import de.ble1st.vigil.kern.waechter.Waechter.NUTZER_CA
import de.ble1st.vigil.kern.waechter.Waechter.OVERLAY
import de.ble1st.vigil.kern.waechter.Waechter.STANDARD_APPS
import de.ble1st.vigil.kern.waechter.Waechter.TRACKER_SCAN
import de.ble1st.vigil.kern.waechter.Waechterlauf
import de.ble1st.vigil.kern.waechter.Waechterumgebung
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.ZeroTrustWaechter
import de.ble1st.vigil.laufzeit.Ablaeufe
import de.ble1st.vigil.laufzeit.Einrichtung
import de.ble1st.vigil.laufzeit.Gesamtlaufbericht
import de.ble1st.vigil.laufzeit.Laufzeit
import de.ble1st.vigil.laufzeit.Startschritt
import de.ble1st.vigil.laufzeit.Taktwaechter
import de.ble1st.vigil.laufzeit.VigilStrang
import de.ble1st.vigil.laufzeit.alarm.Alarme
import de.ble1st.vigil.laufzeit.anker.Displaywache
import de.ble1st.vigil.laufzeit.anker.Rufumleitungswache
import de.ble1st.vigil.laufzeit.anker.Sensorwache
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Usbkennung
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.anker.Wlanwache
import de.ble1st.vigil.laufzeit.automatik.AutomatikAusfuehrer
import de.ble1st.vigil.laufzeit.automatik.Automatikumgebung
import de.ble1st.vigil.laufzeit.automatik.Lagequelle
import de.ble1st.vigil.laufzeit.boot.Bootabgleich
import de.ble1st.vigil.laufzeit.boot.Bootschritte
import de.ble1st.vigil.laufzeit.boot.Bootumgebung
import de.ble1st.vigil.laufzeit.melder.Kanaele
import de.ble1st.vigil.laufzeit.melder.Melder
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Autozeitwache
import de.ble1st.vigil.laufzeit.takt.Dnswaechter
import de.ble1st.vigil.laufzeit.takt.EigeneRichtlinien
import de.ble1st.vigil.laufzeit.takt.Fristlauf
import de.ble1st.vigil.laufzeit.takt.GesundheitFristmeldung
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter
import de.ble1st.vigil.laufzeit.takt.Nachlesen
import de.ble1st.vigil.laufzeit.takt.Richtlinienrueckruf
import de.ble1st.vigil.laufzeit.takt.Takte
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich
import de.ble1st.vigil.ui.schutz.Richtlinientexte
import de.ble1st.vigil.waechter.AdbLeser
import de.ble1st.vigil.waechter.ApkEingriffspruefer
import de.ble1st.vigil.waechter.ApkTrackerScanner
import de.ble1st.vigil.waechter.AppLeser
import de.ble1st.vigil.waechter.AppOpsLeser
import de.ble1st.vigil.waechter.AutoRevokeLeser
import de.ble1st.vigil.waechter.AutofillLeser
import de.ble1st.vigil.waechter.BedienungshilfenLeser
import de.ble1st.vigil.waechter.BenachrichtigungszugriffLeser
import de.ble1st.vigil.waechter.BluetoothLeser
import de.ble1st.vigil.waechter.BootLeser
import de.ble1st.vigil.waechter.BootintegritaetLeser
import de.ble1st.vigil.waechter.DatentraegerLeser
import de.ble1st.vigil.waechter.GeraeteadminLeser
import de.ble1st.vigil.waechter.KennungenLeser
import de.ble1st.vigil.waechter.KontenLeser
import de.ble1st.vigil.waechter.NetzappLeser
import de.ble1st.vigil.waechter.NutzerCaLeser
import de.ble1st.vigil.waechter.Paketlage
import de.ble1st.vigil.waechter.PatchstandLeser
import de.ble1st.vigil.waechter.RufumleitungLeser
import de.ble1st.vigil.waechter.SensorLeser
import de.ble1st.vigil.waechter.SperrLeser
import de.ble1st.vigil.waechter.StandardAppsLeser
import de.ble1st.vigil.waechter.SystembauLeser
import de.ble1st.vigil.waechter.UebertragungLeser
import de.ble1st.vigil.waechter.UhrLeser
import de.ble1st.vigil.waechter.WlanLeser
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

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
class Dienste(context: Context, val strang: VigilStrang = VigilStrang()) {
    private val app: Context = context.applicationContext

    val uhr: Uhr = SystemUhr

    /** B-7: eigene Richtlinien-Änderungen (der Gerätezugriff vermerkt, der N14-Rückruf fragt). */
    val eigeneRichtlinien: EigeneRichtlinien = EigeneRichtlinien(uhr)

    val zugriff: AndroidDpmZugriff = AndroidDpmZugriff(app, eigeneRichtlinien::vermerken)
    val zustand: AndroidGeraetezustand = AndroidGeraetezustand(app, zugriff)
    val daten: Daten = Daten(DatenOrte.aus(app), AndroidSchluesselquelle(app), uhr, zustand::boot)

    init {
        // B-02: Prüfwerte (Namen, Konten, Anzeigetexte in Protokoll und Export) mit gerätelokalem Schlüssel, bevor
        // der erste Wächter oder Automat einen Prüfwert bildet. Ohne lesbare Datei bleibt das Altformat.
        daten.pruefsalz.laden()?.let { Pruefsalz.festlegen(it) }
    }

    /**
     * Maßnahmenwerte aus den Einstellungen (E-43, `zustand/werte.json`); unlesbar ⇒ wirft (die Maßnahme liest dann
     * `null`, nie still die Vorgabe).
     */
    val werte: () -> Massnahmenwerte = { Massnahmenwerte.aus(daten.werte.lesen()) }
    val massnahmen: Massnahmentabelle = Massnahmentabelle(
        zugriff, werte, DateiMerker(daten.geraetemerker),
        // #68: nach erfolgreichem Setzen eines strengen DNS-Anbieters den Wächter armen (erst nach dnswaechter).
        dnsBeobachten = { b -> dnswaechter.beobachten(b) },
    )
    val geraet: DpmGeraet = DpmGeraet(zugriff, massnahmen)
    val system: AndroidSystemlage = AndroidSystemlage(app)
    val fakten: FaktenSammler = FaktenSammler(system, massnahmen, Eigenquelle(::eigenstand), werte, app.packageName)

    /** #63 (M7): die einzige `PackageInstaller`-Stelle; Ergebnis an den nicht exportierten Empfänger in `:laufzeit`. */
    val installierer: Installierer = Installierer(app, Updatedienst.ruecksender(app))

    /** #38–#41 (M5 Dl. 3): SIM, Netz, Mobilfunkweg, WLAN/Bluetooth – und das einzige Abschalten von WLAN/BT. */
    val funk: AndroidFunk = AndroidFunk(app, system, zustand::anrufAktiv)

    /** Stand des Prüfstellen-Selbsttests: `false` bis er beim Start bestanden ist (fail-closed). */
    val selbsttest: Selbsttestlauf = Selbsttestlauf()

    /**
     * Inventur #24 (E-31): fremder Dienst (Bedienungshilfe, Benachrichtigungszugriff, Autofill einer Dritt-App) laut
     * **Wächterzustand** ⇒ Einmal-Token; ohne Grundlinie die Live-Abfrage; unlesbar zählt als aktiv.
     */
    val frischePin: FrischePin = FrischePin(
        uhr,
        // Bugfind N9: der Fallback (keine Grundlinie) prüft alle drei Fremddienste, nicht nur Bedienungshilfen.
        Fremddienststand(daten.grundlinien) {
            listOf(
                { system.fremdeBedienungshilfe() },
                { system.fremderBenachrichtigungszugriff() },
                { system.fremderAutofill() },
            ).any { abfrage -> runCatching(abfrage).getOrDefault(true) }
        },
    )

    /** PIN, Codes, Biometrie: die eine Stelle, die eine bestandene Abfrage bestätigt (M3, `kern/sicherheit`). */
    val nachweis: Nachweisstelle = Nachweisstelle(
        daten.pin, daten.bremse, daten.pfeffer, daten.zufall, uhr, zustand::boot, frischePin,
        // #43: Notfall-PIN ⇒ Ereignis auf dem Strang (die Antwort „falsch“ geht zuerst an den Dialog).
        notfall = { e -> strang.einreihen { verteiler.ereignis(e) } },
        // E-83: die Sperre „jede Eingabe falsch bis zum Neustart“ überlebt einen Prozessneustart.
        marke = daten.notfall,
        buch = daten.protokoll,
    )

    /** Die Oberfläche (`:ui`) über ihr Abhängigkeits-Interface; eine Instanz je Prozess. */
    val bedienung: Bedienung by lazy { Bedienung(this, app) }

    /** Apps am Gerät (Pausieren, Rechte; M4 Dl. 3) – nur über den Änderungspfad. */
    val pakete: Pakete = Pakete(zugriff)

    /**
     * M6: Lock Task und Startbildschirm-Alias des Vigil-Kiosks – nur über den Änderungspfad (`Kioskpfad`). T-B1
     * (1.1.7): beim Beenden löst die lebende Kiosk-Fläche den Lock Task selbst (`KioskActivity.flaecheLoesen`).
     */
    val lockTask: LockTask =
        LockTask(app, flaecheLoesen = { KioskActivity.flaecheLoesen() }, vermerken = eigeneRichtlinien::vermerken)

    /** M6: Kiosk-Betrieb (#46–#48) – zeigen, fortsetzen, Austritt, Wachhund. */
    val kiosk: Kioskbetrieb by lazy { Kioskbetrieb(this, app) }

    /** W-11: neue Nutzer und Profile (`onUserAdded`) als Fakt und GEFAHR-Meldung. */
    val nutzer: Nutzerbetrieb by lazy { Nutzerbetrieb(this) }

    /** Leihnutzer (ephemerer Nebennutzer, Einstellungen › Leihnutzer): Lage und Start mit PIN. */
    val leihnutzer: Leihnutzerdienst by lazy { Leihnutzerdienst(this, app) }

    val aenderungen: Aenderungen = Aenderungen(
        geraet, daten.soll, daten.protokoll, uhr, frischePin, Pfadumgebung(daten.reaktionen, selbsttest),
        Paketumgebung(pakete, daten.apps),
        // M5: Laufzeitwirkungen der Automaten (Diebstahl-/USB-Sperre) mit Besitzlisten, Soll unverändert.
        // E-77: Erfolge ohne Protokollzeile nur zählen (Wochenbericht).
        Laufzeitumgebung(Laufzeitrestriktionen(zugriff, massnahmen), daten.besitz) { k ->
            ereignisse.wirkungZaehlen(k)
        },
        // M6: Vigil-Kiosk (#46–#48) – Zustand, Lock Task, Besitzliste `kiosk`, Android-Version (L2C).
        Kioskumgebung(daten.kiosk, lockTask, daten.besitz, LockTask::androidVersion),
        // M5-Gesamttest Befund 5/9: nach jedem ausgeführten Richtlinien-Auftrag die Termine sofort heilen; B-1 (1.1.1):
        // dazu die Wächter, deren Seite eine Richtlinie „im Soll und wirksam“ zeigt (`Richtliniennachlauf`).
        nachRichtlinie = { a -> strang.einreihen { richtlinieAusgefuehrt(a) } },
        // F1: befristete Lockerung – Merker in `fristen.json`, Neustartzähler, Meldung an die Wächter-Gesundheit.
        frist = Fristumgebung(
            daten.fristen,
            boot = { runCatching { zustand.boot() }.getOrNull() },
            meldung = GesundheitFristmeldung({ gesundheit }, Waechter.SOLL_ABGLEICH),
        ),
    )

    /** F1: Rücknahme fälliger befristeter Lockerungen (Strang); Anstöße: Worker, 6-h-Lauf, Boot, Entsperren. */
    val fristlauf: Fristlauf = Fristlauf(aenderungen, fakten)

    /** M6: das Gerät der Reaktionen (Sperren, Neustart, Funk, Kiosk-Bildschirm zeigen). */
    val reaktionsgeraet: DpmReaktionsgeraet = DpmReaktionsgeraet(
        SperrenJetzt(zugriff), Neustart(zugriff, zustand), funk::aus,
    ) { runCatching { kiosk.zeigen() } }

    /** Melder (E-59, [appMelder]): Ausfall „Benachrichtigungen“ an die Gesundheit, I-3c-Hindernis nur im Debug-Bau. */
    val melder: Melder = appMelder(app) { gesundheit }

    /** Reaktionen (Pipeline) und der Neustart von Hand (Neustart-Kachel, mit PIN). */
    val reaktionen: Reaktionen = Reaktionen(
        aenderungen,
        Reaktionsquellen(daten.reaktionen, fakten, daten.soll),
        Reaktionsports(
            reaktionsgeraet,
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

    /**
     * Wächter-Gesundheit (#23): Ausfall einmal je Ausfall gemeldet, Rückkehr als Protokollzeile. M7-Gesamttest
     * Befund 1: ohne Device Owner (Erststart nach `dpm set-device-owner`) zählt ein Ausfall nicht (WARTET).
     * W-02: ein Rollenverlust nach bestätigter Verwaltung ist dagegen eine GEFAHR-Meldung (`gefahr`, ohne Rolle).
     */
    val gesundheit: Gesundheit =
        Gesundheit(daten.gesundheit, uhr, verwaltet = zugriff::istDeviceOwner, gefahr = melder::mitteilen) { b ->
            ereignisse.befund(b)
        }

    /**
     * #68 DNS-Wächter (Prüfmechanismus E-43 `private_dns_enforced`): beobachtet das Netz nach dem Setzen eines
     * strengen Anbieters (Gnadenfrist, dann `NET_CAPABILITY_VALIDATED`) und setzt bei dauerhaftem Ausfall
     * automatisch auf den vorherigen Zustand zurück – mit Rollback-Merker, damit der Soll-Abgleich nicht gegen
     * den Wächter kämpft. Läuft außerdem im 6-h-Takt und per Debug-Befehl `dns_jetzt`.
     */
    val dnswaechter: Dnswaechter = Dnswaechter(
        dnsStand = { zugriff.dnsModus() to zugriff.dnsHost() },
        netz = zugriff::netzZustand,
        hostSetzen = zugriff::dnsHostSetzen,
        opportunistischSetzen = zugriff::dnsOpportunistisch,
        merker = DateiMerker(daten.geraetemerker),
        gesundheit = gesundheit,
        befund = { b -> ereignisse.befund(b) },
        mitteilen = melder::mitteilen,
        uhr = uhr,
        warten = { ms, a -> Handler(Looper.getMainLooper()).postDelayed({ strang.einreihen(a) }, ms) },
        verantwortlich = { host ->
            Einstellwerte.DNS in daten.soll.lesen().ids && daten.werte.lesen().dnsHost == host
        },
        // Boot-Zähler (`BOOT_COUNT`) wie bei der Maßnahme: der Rollback-Merker erkennt damit „derselbe Boot“ sicher.
        bootZaehler = zugriff::bootZaehler,
        // P-06: die Rollback-Sperre gilt nur im Netz, in dem zurückgesetzt wurde; P-05: Sperre der Einstellung lösen.
        netzKennung = zugriff::netzKennung,
        sperreLoesen = zugriff::dnsSperreLoesen,
    )

    /**
     * Verteiler der System-Signale (Prozessanker, Device-Admin-Rückrufe) – erzeugt Ereignisse auf dem Strang.
     *
     * M5-D1-Befund 1: Ein entprelltes Ereignis (gleiche Art/Sache binnen 60 s) hinterlässt eine **Logzeile**
     * (`VigilTakt`, nur Logcat – nie Protokoll, sonst verdrängte es die Kette), damit ein ausbleibender Vorgang
     * erklärbar ist.
     */
    val verteiler: Verteiler = Verteiler(strang) { e ->
        if (ereignisse.verarbeiten(e) is Verarbeitung.Entprellt) {
            Log.i(TAKT_TAG, "entprellt ${e.art} (60 s, gleiche Art/Sache) – Quelle ${e.quelle}, keine Protokollzeile")
        }
    }

    /** Soll-Abgleich #21 (6 h, Boot): nur einschalten, über den einen Pfad. */
    val abgleich: Abgleichlauf = Abgleichlauf(
        daten.soll, geraet, aenderungen, fakten, ::eigeneLaufzeit, gesundheit, verteiler::ereignis,
        { b -> ereignisse.befund(b) }, uhr,
        // M4-Dl.-2-Befund 6: DHCP liest kurz nach dem Start „aus“ – nachlesen, in der Boot-Frist ohne Meldung.
        // N-3 (Emulatortest Runde 3): ebenso die Eingabe-Freigabe – `getPermittedInputMethods`/
        // `getPermittedAccessibilityServices` lasen nach jedem Neustart erst „aus“ (Warnung nach jedem Neustart).
        Nachlesen(setOf(DHCP_ID, EINGABE_ID), warten = { ms -> Thread.sleep(ms) }),
        // #40: vom Netzweg ausgesetzte Soll-IDs (WLAN-Sperre ohne Mobilfunkweg) nie „reparieren“.
        ausgesetzt = { daten.besitz.liste(Besitzer.NETZWEG).getOrThrow().mapTo(sortedSetOf()) { KatalogId(it) } },
    )

    /** Kettenalarm #22 (6 h). */
    val kette: Kettenwaechter =
        Kettenwaechter(daten.protokoll::pruefen, gesundheit, verteiler::ereignis, { b -> ereignisse.befund(b) }, uhr)

    /** Paketlage der Leser: Dritt-App = nicht System, nicht Vigil, nicht in der Eingabe-Freigabe (Einstellungen). */
    private val paketlage: Paketlage = Paketlage(app) { daten.werte.lesen().eingabeFreigabe }

    /** Sicherheitsprotokoll des Device Owners (nur lesen, `:geraet`). */
    private val sicherheitsprotokolle: Sicherheitsprotokolle = Sicherheitsprotokolle(app)

    /** Ports und Senken der Wächter K-B: Grundlinien, Gesundheit, Pipeline (auf dem Strang). */
    private val waechterumgebung: Waechterumgebung =
        Waechterumgebung(daten.grundlinien, gesundheit, verteiler::ereignis, { b -> ereignisse.befund(b) }, uhr) { e ->
            // E-72: Rückmeldung „nicht entprellt“ für die Einmal-Schlüssel des Sicherheitsprotokoll-Wächters.
            verteiler.zaehlen(e)
            ereignisse.verarbeiten(e) !is Verarbeitung.Entprellt
        }

    /**
     * **F-Rufumleitung (1.1.0):** Umleitungs-Indikator je SIM-Abo (`TelephonyCallback`, Rückrufe statt Abfragen).
     * Lebensdauer = Prozess (den hält der Prozessanker am Leben); angemeldet im Betriebsstart nach der Selbstgewährung
     * von `READ_PHONE_STATE`, sonst bei jedem Wächterlauf erneut versucht ([Rufumleitungswache.abos]). Das Signal geht
     * entprellt über den Verteiler (Strang) an den Wächter.
     */
    val rufumleitung: Rufumleitungswache = Rufumleitungswache(
        app,
        signal = verteiler::einreihen,
        planen = { ms, a -> Handler(Looper.getMainLooper()).postDelayed(a, ms) },
    )

    /**
     * **F-Kamera/Mikrofon bei Sperre (1.1.0):** Belegung von Kamera und Mikrofon (`CameraManager.AvailabilityCallback`,
     * `AudioManager.AudioRecordingCallback` – nur Rückrufe), die Sperrphase aus Bildschirm aus/an und Entsperren (als
     * Signalleser **vor** dem Wächterbereich am Verteiler) und der Zeitgeber der nächsten Schwelle. Lebensdauer =
     * Prozess; angemeldet beim ersten Wächterlauf (Betriebsstart-Schritt „Wächter“). Kein Recht nötig.
     */
    val sensoren: Sensorwache = Sensorwache(app, verteiler::einreihen)

    /**
     * **F-Bildschirmübertragung (1.1.0):** Displays (`DisplayManager.DisplayListener`), Einordnung (`MediaRouter`,
     * `overlay_display_devices`), Vigils Fenster in einer Bildschirmaufnahme (`addScreenRecordingCallback`, Recht
     * `DETECT_SCREEN_RECORDING`), die Sperrphase (als Signalleser **vor** dem Wächterbereich) und der Zeitgeber für ein
     * noch junges Ziel. Lebensdauer = Prozess; angemeldet beim ersten Wächterlauf.
     */
    val uebertragung: Displaywache = Displaywache(app, verteiler::einreihen)

    /**
     * **F-WLAN-Wächter (1.1.0):** WLAN-Verbindungen (`NetworkCallback` auf `TRANSPORT_WIFI` – neben dem Standardnetz-
     * Rückruf des Ankers, der WLAN hinter einem VPN oder ohne Internet-Prüfung nicht sieht), nur Felder ohne
     * Standortrecht. Lebensdauer = Prozess; angemeldet beim ersten Wächterlauf (`ACCESS_NETWORK_STATE`).
     * **F-WLAN-Standortrecht (1.1.11):** mit „Netznamen prüfen“ (Einstellwert, vom Nutzer eingeschaltet) mit
     * `FLAG_INCLUDE_LOCATION_INFO`; 1.1.14 mit Namens-Schranke ([wlanwacheBauen]).
     */
    val wlan: Wlanwache = wlanwacheBauen(this, app)

    /** Die Wächter K-B (#1–#20): Leser aus `:waechter`, Bewerter aus `:kern`; Auslöser im `Waechterbereich`. */
    val waechter: Waechterbereich by lazy {
        Waechterbereich(
            waechterlaeufe(),
            paketEntfernt = { paket -> paketVergessen(paket) },
            paketInstalliert = { paket -> mobildatenErneuern(paket) },
        )
    }

    private fun waechterlaeufe(): List<Waechterlauf> =
        zugriffswaechter() + appwaechter() + systemwaechter() + fremdhandwaechter() + herkunftwaechter() + listOf(
            AdbWaechter(
                AdbLeser(app),
                waechterumgebung,
                einfuehrungFertig = { daten.einfuehrung.lesen().abgeschlossen },
                debuggingImSoll = { DEBUGGING in daten.soll.lesen().ids },
                abgleich = { abgleich.laufen() },
            ),
            Mengenwaechter(
                NUTZER_CA,
                Ereignisart.NUTZER_CA_NEU,
                NutzerCaLeser(app) { AndroidDpmZugriff.admin(app) },
                waechterumgebung,
            ) { e -> mapOf(SHA256 to e.schluessel, NAME to e.name) },
            sicherheitswaechter(),
            Mengenwaechter(
                STANDARD_APPS, Ereignisart.STANDARD_APP_GEAENDERT, StandardAppsLeser(app, paketlage), waechterumgebung,
            ) { e -> Mengenwaechter.standardNutzlast(e) + (ROLLE to e.schluessel.substringBefore('=')) },
        ) + rufumleitungswaechter() + eingriffswaechter() +
            // F-Kamera/Mikrofon bei Sperre (1.1.0): Belegung aus der Wache, Sperre, Anruf, stumm; Schwelle vormerken.
            SensorWaechter(SensorLeser(app, sensoren::stand), waechterumgebung, sensoren::vormerken) +
            // F-Bildschirmübertragung (1.1.0): Ziele aus der Wache, Sperre, N5 wirksam und im Soll.
            UebertragungWaechter(
                UebertragungLeser(app, uebertragung::stand),
                waechterumgebung,
                n5ImSoll = { BILDSCHIRMAUFNAHME_ID in daten.soll.lesen().ids },
                nachpruefen = uebertragung::vormerken,
            ) +
            // F-WLAN-Wächter (1.1.0): Verbindungen aus der Wache; die beiden WLAN-Richtlinien prüft er im Soll.
            // F-Netzprotokoll-Auswertung (1.1.0): Zustand im 6-h-Lauf; ausgewertet wird im Stapelpfad (Netzdienst).
            // F-WLAN-Standortrecht (1.1.11): der Leser mit Schalter, Recht und Standortfunktion (`Wlanortdienst`).
            WlanWaechter(wlanLeserBauen(this, app), waechterumgebung) { daten.soll.lesen().ids } + netzauswertung

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** der Wächter `NETZ_AUSWERTUNG` – in der Wächterliste (Zustand, Gesundheit,
     * Vertrauen mit PIN) und vom Stapelpfad (`Netzverkehrdienst.aufnehmen`) mit jedem abgeholten Stapel aufgerufen.
     * Stand, Drossel und Vertrauen in `waechter/netzverkehr.json` (E-14a); App-Daten nur für Pakete des Stapels.
     */
    val netzauswertung: NetzauswertungWaechter by lazy { netzauswertungBauen(this, app, paketlage, waechterumgebung) }

    /**
     * 16.10.2026: Installer-Herkunft und Tracker-Scan (beide über den einen App-Leser der App-Wächter) und
     * Bluetooth-Kopplung. Der Tracker-Scan arbeitet höchstens [Trackerscan.BUDGET_MS] je Lauf auf dem Strang; den
     * Rest setzt er eine Minute später fort ([trackerFortsetzen]), statt den Strang zu blockieren.
     */
    private fun herkunftwaechter(): List<Waechterlauf> = listOf(
        InstallerHerkunftWaechter(appquellen.leser, app.packageName, waechterumgebung),
        BluetoothWaechter(BluetoothLeser(app), waechterumgebung),
        TrackerWaechter(
            appquellen.leser, ApkTrackerScanner(), app.packageName, waechterumgebung, fortsetzen = ::trackerFortsetzen,
        ),
    )

    /**
     * **F-Rufumleitung (1.1.0):** Indikator aus der [rufumleitung]-Wache, SIM-Zustand und Keyguard; eine noch nicht
     * ruhige Entwarnung („aus“ kürzer als 5 min) prüft [rufumleitungNachpruefen] nach.
     */
    private fun rufumleitungswaechter(): List<Waechterlauf> {
        val leser = RufumleitungLeser(app, rufumleitung::abos)
        return listOf(RufumleitungWaechter(leser, waechterumgebung, ::rufumleitungNachpruefen))
    }

    private val rufumleitungGeplant = AtomicBoolean(false)

    /** F-Rufumleitung: einmal (nicht mehrfach) nach [ms] + 1 s auf dem Strang erneut prüfen (Entwarnung). */
    private fun rufumleitungNachpruefen(ms: Long) {
        if (!rufumleitungGeplant.compareAndSet(false, true)) return
        Handler(Looper.getMainLooper()).postDelayed({
            strang.einreihen {
                rufumleitungGeplant.set(false)
                waechter.laufen(Waechter.RUFUMLEITUNG)
            }
        }, ms + RUFUMLEITUNG_ZUGABE_MS)
    }

    /**
     * **F-Eingriffswerkzeuge (1.1.0):** derselbe App-Leser wie App-Prüfung, Installer-Herkunft und Tracker-Scan; je
     * neuer oder geänderter Nutzer-App Manifest-Metadaten und Zip-Verzeichnis ([ApkEingriffspruefer]), dazu der
     * Systembau. Höchstens [EingriffWaechter.BUDGET_MS] je Lauf auf dem Strang, den Rest setzt [eingriffFortsetzen]
     * eine Minute später fort.
     */
    private fun eingriffswaechter(): List<Waechterlauf> = listOf(
        EingriffWaechter(
            appquellen.leser, ApkEingriffspruefer(app), SystembauLeser(), app.packageName, waechterumgebung,
            fortsetzen = ::eingriffFortsetzen,
        ),
    )

    private val eingriffGeplant = AtomicBoolean(false)

    /** F-Eingriffswerkzeuge: Rückstand einmal (nicht mehrfach) eine Minute später auf dem Strang weiterprüfen. */
    private fun eingriffFortsetzen() {
        if (!eingriffGeplant.compareAndSet(false, true)) return
        Handler(Looper.getMainLooper()).postDelayed({
            strang.einreihen {
                eingriffGeplant.set(false)
                waechter.laufen(Waechter.EINGRIFFSWERKZEUGE)
            }
        }, TRACKER_PAUSE_MS)
    }

    private val trackerGeplant = AtomicBoolean(false)

    /** Tracker-Scan-Rückstand: einmal (nicht mehrfach) eine Minute später auf dem Strang weiterprüfen. */
    private fun trackerFortsetzen() {
        if (!trackerGeplant.compareAndSet(false, true)) return
        Handler(Looper.getMainLooper()).postDelayed({
            strang.einreihen {
                trackerGeplant.set(false)
                waechter.laufen(TRACKER_SCAN)
            }
        }, TRACKER_PAUSE_MS)
    }

    /** #1–#6: Bedienungshilfen, Benachrichtigungszugriff, Admins, Autofill, Overlay, Install-Erlaubnis. */
    private fun zugriffswaechter(): List<Waechterlauf> {
        val u = waechterumgebung
        val p = paketlage
        return listOf(
            Mengenwaechter(
                BEDIENUNGSHILFEN, Ereignisart.BEDIENUNGSHILFE_NEU, BedienungshilfenLeser(app, p), u, ::mitDetail,
            ),
            Mengenwaechter(BENACHRICHTIGUNGSZUGRIFF, Ereignisart.ZUGRIFF_NEU, BenachrichtigungszugriffLeser(app, p), u),
            Mengenwaechter(GERAETEADMINS, Ereignisart.GERAETEADMIN_NEU, GeraeteadminLeser(app, p), u, ::mitDetail),
            Mengenwaechter(AUTOFILL, Ereignisart.AUTOFILL_NEU, AutofillLeser(app, p), u),
            Mengenwaechter(OVERLAY, Ereignisart.OVERLAY_NEU, AppOpsLeser.overlay(app, p), u),
            Mengenwaechter(INSTALL_ERLAUBNIS, Ereignisart.APP_AUFFAELLIG, AppOpsLeser.installieren(app, p), u) { e ->
                Mengenwaechter.standardNutzlast(e) + (BEFUND to BEFUND_INSTALLIEREN)
            },
        )
    }

    /** BF-07: Regeln und Merker einer deinstallierten App sofort aus `apps.json` entfernen (auf dem Strang). */
    private fun paketVergessen(paket: String) {
        daten.apps.schreiben(Appbindung.vergessen(daten.apps.lesen(), paket)).getOrThrow()
    }

    /**
     * B-1 (Emulatortest Runde 2): nach Neuinstallation bzw. Update einer App mit Mobilfunkdaten-Sperre im Soll die
     * DPM-Liste über den Änderungspfad **neu schreiben** (Paket raus und wieder rein), damit Android die neue UID
     * sperrt. Verschärfend, Herkunft Reaktion, Prüfstelle L3 wie sonst; auf dem Strang (Signalleser).
     */
    private fun mobildatenErneuern(paket: String) {
        if (paket == app.packageName || paket !in daten.apps.lesen().mobildatenGesperrt) return
        aenderungen.ausfuehren(
            Auftrag.Mobildaten(paket, sperren = true, herkunft = Herkunft.REAKTION, erneuern = true),
            Freigabe.KEINE,
            fakten,
        )
    }

    /** Leser und Listen der App-Wächter #12–#15 (ein Leser für alle drei). */
    private val appquellen: Appquellen by lazy {
        Appquellen(AppLeser(app), { daten.apps.lesen() }, app.packageName, melder::mitteilen) { aendern ->
            // W-10: Vertrauen/Freigabe pflegen (Deinstalliertes vergessen, Signaturdigest nachtragen) – auf dem Strang.
            daten.apps.schreiben(aendern(daten.apps.lesen()))
        }
    }

    /**
     * #12 Zero-Trust, #13/#14 App-Prüfung, #15 Berechtigungs-Wächter. Pausieren und Rechte entziehen nur über den
     * Änderungspfad (Herkunft REAKTION, Prüfstelle L3); geschützt sind zusätzlich die Inhaber von SMS, Telefon und
     * Startbildschirm.
     */
    private fun appwaechter(): List<Waechterlauf> = listOf(
        ZeroTrustWaechter(
            appquellen,
            waechterumgebung,
            aktiv = { ZERO_TRUST_ID in daten.soll.lesen().ids },
            geschuetzt = ::rolleninhaber,
        ) { p -> aenderungen.ausfuehren(Auftrag.Pakete(setOf(p), true, Herkunft.REAKTION), Freigabe.KEINE, fakten) },
        AppPruefungWaechter(
            appquellen,
            waechterumgebung,
            AppAbgleich(
                ist = pakete,
                q = appquellen,
                u = waechterumgebung,
                verschaerfen = { a -> aenderungen.ausfuehren(a, Freigabe.KEINE, fakten) },
            ),
        ),
        BerechtigungsWaechter(appquellen, waechterumgebung, { BERECHTIGUNGS_ID in daten.soll.lesen().ids }) { p, r ->
            aenderungen.ausfuehren(Auftrag.Rechte(p, r, true, Herkunft.REAKTION), Freigabe.KEINE, fakten)
        },
    )

    /**
     * #16 Auto-Revoke (nur Zustand, E-17), #17 Kennungen, #18 Konten (GEFAHR nur mit `frp_policy` im Soll), #19
     * Datenträger (`usb_otg` im Soll ⇒ Soll-Abweichung + Abgleich), #20 Uhr (Hochwassermarke für die Export-Frische).
     */
    private fun systemwaechter(): List<Waechterlauf> = listOf(
        AutoRevokeWaechter(AutoRevokeLeser(app), waechterumgebung),
        KennungenWaechter(KennungenLeser(app), waechterumgebung),
        KontenWaechter(KontenLeser(app), waechterumgebung) { FRP_ID in daten.soll.lesen().ids },
        DatentraegerWaechter(
            DatentraegerLeser(app),
            waechterumgebung,
            otgImSoll = { USB_OTG_ID in daten.soll.lesen().ids },
            abgleich = { abgleich.laufen() },
        ),
        UhrWaechter(UhrLeser(app), daten.uhrmarke, waechterumgebung),
        PatchstandWaechter(
            leser = PatchstandLeser(app) { AndroidDpmZugriff.admin(app) },
            marke = { daten.uhrmarke.stand()?.markeMs },
            u = waechterumgebung,
            mitteilen = melder::mitteilen,
        ),
        BootintegritaetWaechter(
            leser = BootintegritaetLeser(daten.bootattestierung),
            ablage = daten.bootgrundlinie,
            u = waechterumgebung,
            mitteilen = melder::mitteilen,
        ),
    )

    /**
     * Gerät in fremder Hand (M5 Dl. 2): #32 Fehlversuchs-Schutz (Schwelle aus den Automatik-Werten), #33 Displaysperre
     * (`required_password_complexity` im Soll ⇒ zusätzlich Soll-Abweichung), #34 Biometrie-Kanarienvogel
     * (`vigil_kanarie`, getrennt vom Nachweis-Schlüssel), #35–#37 Boot-Spur (Merker-Anlass, Shutdown-Marke,
     * Vor-Neustart-Gegenprobe; `safe_boot` im Soll ⇒ belegter abgesicherter Start GEFAHR).
     */
    private fun fremdhandwaechter(): List<Waechterlauf> = listOf(
        FehlversuchsWaechter(daten.fehlversuche, { daten.werte.lesen().fehlversuchSchwelle }, waechterumgebung),
        DisplaysperreWaechter(SperrLeser(app), waechterumgebung, ::verlangteSperrstufe),
        BiometrieWaechter(daten.kanarie, { runCatching { system.biometrieKlasse3() }.getOrNull() }, waechterumgebung),
        BootspurWaechter(
            Bootspurquellen(
                leser = BootLeser(app),
                ablage = daten.bootspur,
                vigilNeustart = { daten.neustart.lesen() },
                vorNeustart = { sicherheitsprotokolle.vorNeustart()?.map { it.alsKern() } },
                paket = app.packageName,
                safeBootImSoll = { SAFE_BOOT_ID in daten.soll.lesen().ids },
            ),
            waechterumgebung,
        ),
    )

    /** Verlangte DPM-Stufe, wenn `required_password_complexity` im Soll steht (#33), sonst `null`. */
    private fun verlangteSperrstufe(): Int? {
        if (DisplaysperreWaechter.KOMPLEXITAET_ID !in daten.soll.lesen().ids) return null
        return when (daten.werte.lesen().komplexitaet) {
            Komplexitaet.NIEDRIG -> Sperrstufe.NIEDRIG
            Komplexitaet.MITTEL -> Sperrstufe.MITTEL
            Komplexitaet.HOCH -> Sperrstufe.HOCH
        }
    }

    /**
     * E-65: Lage einer vom System zurückgenommenen Restriktion (Sicherheitsprotokoll B-A) – Katalog-ID aus der
     * `Massnahmentabelle`; keine ID oder nicht im Soll ⇒ „nicht im Soll“, im Soll ⇒ gesetzt/fehlt laut Rücklesen;
     * Soll oder Gerät unlesbar ⇒ `null` (Warnung wie Warden).
     */
    private fun restriktionslage(schluessel: String): RestriktionLage? = runCatching {
        val id = massnahmen.idFuerRestriktion(schluessel)
        when {
            id == null || id !in daten.soll.lesen().ids -> RestriktionLage.NICHT_IM_SOLL
            else -> when (geraet.ist(id)) {
                true -> RestriktionLage.IM_SOLL_GESETZT
                false -> RestriktionLage.IM_SOLL_FEHLT
                null -> null
            }
        }
    }.getOrNull()

    /** E-71: Restriktionsschlüssel → „Klartextname (Katalog-ID)“; `null` = Vigil setzt ihn nie als Richtlinie. */
    private fun richtlinienname(schluessel: String): String? = massnahmen.idFuerRestriktion(schluessel)?.let { id ->
        val name = Richtlinientexte.zu(id)?.let { t -> runCatching { app.getString(t.name) }.getOrNull() }
        if (name == null) id.wert else "$name (${id.wert})"
    }

    /** SMS-, Telefon- und Startbildschirm-App: Zero-Trust pausiert sie nie (zusätzlich zu L3). */
    private fun rolleninhaber(): Set<String> = StandardAppsLeser(app, paketlage).lesen()
        .filter { it.schluessel.substringBefore('=') in GESCHUETZTE_ROLLEN }
        .mapNotNullTo(sortedSetOf()) { it.paket }

    /** #9/#10: Sicherheitsprotokoll; ein CA-Tag stößt den Nutzer-CA-Wächter #8 an. */
    private fun sicherheitswaechter(): Sicherheitslogwaechter = Sicherheitslogwaechter(
        Sicherheitslogquellen(
            holen = { sicherheitsprotokolle.laufend()?.map { it.alsKern() } },
            eigenesPaket = app.packageName,
            boot = zustand::boot,
            imSoll = { SICHERHEITSPROTOKOLL_ID in daten.soll.lesen().ids },
            lage = ::restriktionslage,
            caPruefen = { waechter.laufen(NUTZER_CA) },
            richtlinie = ::richtlinienname,
        ),
        // Entsperr-Chronik: die Ablage reicht die gesicherten Einträge zusätzlich an den Auswerter weiter.
        entsperrchronik.ablage(daten.sicherheitsprotokoll),
        waechterumgebung,
    )

    /**
     * Grundlinie eines Wächters übernehmen (Nutzer-CA „übernehmen“, Plan §5.1 #8) – nur mit **frischer PIN im selben
     * Vorgang** (E-49, `Nachweisstelle.mitPin`), auf dem Strang aufrufen. Oberfläche in Dl. 4.
     */
    fun grundlinieUebernehmen(w: Waechter, pin: CharArray): Pinantwort =
        nachweis.mitPin(pin) { waechter.uebernehmen(w, Waechterlauf.MIT_PIN) }

    /**
     * Einen Eintrag eines Wächters als bekannt bestätigen (Installer-Herkunft je App, 16.10.2026) – wie
     * [grundlinieUebernehmen] nur mit frischer PIN im selben Vorgang, auf dem Strang aufrufen.
     */
    fun eintragBestaetigen(w: Waechter, schluessel: String, pin: CharArray): Pinantwort =
        nachweis.mitPin(pin) { waechter.bestaetigen(w, schluessel, Waechterlauf.MIT_PIN) }

    /**
     * E-70: Wächter-Gesamtlauf (wie Dienststart/6 h, ohne die täglichen) auf dem Strang einreihen – nach dem
     * Einführungsabschluss, nach einem Stufenwechsel und auf „Jetzt prüfen“ (Wächter-Seite).
     */
    fun gesamtlaufEinreihen(anlass: String) = strang.einreihen { gesamtlauf(anlass) }

    /**
     * Gesamtlauf jetzt (auf dem Strang aufrufen; M7-Gesamttest Befund 1): zuerst der Betriebsstart, falls er noch auf
     * die Geräteverwaltung wartet ([einrichtung]), dann Soll-Abgleich, Nachprüfung offener Ausfälle (Kette,
     * Benachrichtigungen) und alle Wächter außer den täglichen ([Laufzeit.gesamtlauf]).
     */
    fun gesamtlauf(anlass: String): Gesamtlaufbericht {
        Log.i(TAG, einrichtung.versuchen(anlass))
        val g = laufzeit.gesamtlauf()
        val b = g.waechter
        runCatching { Log.i(TAG, "Auswege ($anlass): ${auswege.pruefen().text}") }
        Log.i(TAG, "Gesamtlauf ($anlass): ${b.size} Wächter, ${b.sumOf { it.ereignisse }} Ereignisse, " +
            "${b.count { it.ausfall != null } + g.ablaufAusfaelle} Ausfall; ${g.ablaeufe.joinToString()}")
        return g
    }

    /** Die vier Alarme (M5, Plan §2.8) – einzige `AlarmManager`-Stelle ist `laufzeit/alarm`. */
    val alarme: Alarme = Alarme(app)

    /**
     * Ports der Automaten #25–#31 (M5). [gesperrt] und [verbunden] sind Parameter, damit der Debug-Build am Emulator
     * (ohne Sperrbildschirm) einen eigenen Ausführer mit Debug-Fakt „gesperrt“ bauen kann; `src/main` nutzt immer die
     * echten Leser.
     */
    @Suppress("LongParameterList") // je Debug-Fakt ein Parameter (src/main nutzt nur die Vorgaben)
    fun automatikumgebung(
        gesperrt: () -> Boolean? = zustand::gesperrt,
        verbunden: () -> List<String> = { Usbkennung.verbunden(app) },
        sim: () -> Map<Int, Simzustand>? = funk::simZustaende,
        online: () -> Boolean? = funk::online,
        netzweg: () -> Netzweglage = funk::netzweg,
        funklage: () -> Funklage = funk::funklage,
    ): Automatikumgebung = Automatikumgebung(
        aenderungen = aenderungen,
        fakten = fakten,
        automatikNeustart = reaktionen::automatikNeustart,
        ereignis = verteiler::ereignis,
        befund = { b -> ereignisse.befund(b) },
        gesundheit = gesundheit,
        alarme = alarme,
        termine = daten.termine,
        zubehoer = daten.zubehoer,
        besitz = daten.besitz,
        lage = Lagequelle(
            soll = { daten.soll.lesen().ids },
            gesperrt = gesperrt,
            afu = zustand::afu,
            anruf = zustand::anrufAktiv,
            boot = zustand::boot,
            werte = { daten.werte.lesen() },
            usbAbschaltbar = zustand::usbAbschaltbar,
            verbunden = verbunden,
            naechsterTaeglich = { minute, wand -> Alarme.naechsterTermin(minute, wand) },
            sim = sim,
            online = online,
            netzweg = netzweg,
            funk = funklage,
        ),
        uhr = uhr,
        warten = { ms, aufgabe -> Handler(Looper.getMainLooper()).postDelayed({ strang.einreihen(aufgabe) }, ms) },
        netz = daten.netz,
        // #38: Reaktion nach der SIM-Frist – schon gemeldet und protokolliert, daher ohne Pipeline.
        nachreaktion = { e -> reaktionen.reagieren(e, gefaltet = false) },
        funkAus = funk::aus,
    )

    /** Automaten #25–#31 (M5 Dl. 1): hört am Verteiler, bekommt Alarme und Boot. */
    val automatik: AutomatikAusfuehrer by lazy { AutomatikAusfuehrer(automatikumgebung()) }

    /** Laufzeit (M4): Strang, Verteiler; Gesundheit, Takte, Boot-Abgleich und Wächter beim ersten Gebrauch. */
    val laufzeit: Laufzeit = Laufzeit(strang, verteiler) {
        Ablaeufe(
            gesundheit,
            Taktwaechter(abgleich, kette, dnswaechter) {
                ereignisse.abschliessen()
                // F1: fällige befristete Lockerungen im 6-h-Takt zurücknehmen (Netz unter dem Worker).
                Log.i(TAG, fristlauf.laufen())
                // #55 (M6 Dl. 2): Export-Erinnerung im 6-h-Takt (einmal je Fälligkeit, Kanal `bericht`).
                Log.i(TAG, export.erinnerungPruefen())
                // #67 (M6 Dl. 3): Ausweg-Bewerter im 6-h-Takt; #58: Netzprotokoll-Aufbewahrung ≤ 7 Tage.
                Log.i(TAG, "Auswege: ${auswege.pruefen().text}")
                // Auswerter „Netzverkehr“: Fenster 30 Tage/Obergrenzen, automatische Grundlinie nach der Lernphase.
                Log.i(TAG, runCatching {
                    netz.verkehr.pflegen()
                }.getOrElse { "Netzverkehr: ${it.javaClass.simpleName}" })
            },
            Bootabgleich(Bootschritte.vigil(bootumgebung()), gesundheit, { b -> ereignisse.befund(b) }, uhr),
            waechter,
            automatik,
            wochenbericht = { bericht.wochenlauf() },
            taeglich = { netz.bereinigen() },
            // #63 (M7): Ergebnis einer Selbstupdate-Session (Empfänger, auch im neuen Prozess).
            selbstupdate = { e -> update.ergebnis(e) },
            // M7-Gesamttest Befund 1: Ausfall „Benachrichtigungen“ endet, sobald Vigil wieder posten darf.
            melderBereit = melder::bereit,
            kanalprobe = melder::kanalproblem,
            // K-2 (1.1.3): ein Ausfall „Benachrichtigungen“ endet erst, wenn die Probe kein Hindernis mehr sieht.
            melderProbe = melder::probe,
            einrichtung = einrichtung,
        )
    }

    /**
     * **Betriebsstart erst mit Geräteverwaltung** (M7-Gesamttest Befund 1, `laufzeit/Einrichtung`): Selbstgewährung,
     * Betrieb, Kiosk, Automatik, Wächter, Auswege, Takte und Export-Erinnerung laufen erst, wenn Vigil Device Owner
     * mit aktivem Admin ist – vorher „Einrichtung läuft“ (kein Ausfall), Wiederholung bei `onEnabled`, auf „Jetzt
     * prüfen“, im 6-h-Lauf und nach den Nachfass-Fristen. Die Selbstgewährung steht **vorn**, damit ein Ausfall der
     * folgenden Schritte schon gemeldet werden kann.
     */
    val einrichtung: Einrichtung by lazy {
        Einrichtung(
            verwaltung = { Verwaltung(zugriff.istDeviceOwner(), zugriff.adminAktiv()) },
            gesundheit = gesundheit,
            schritte = betriebsstart(),
            nachfassen = { ms, a -> Handler(Looper.getMainLooper()).postDelayed({ strang.einreihen(a) }, ms) },
            log = { Log.i(TAG, it) },
        )
    }

    /** Die Schritte des Betriebsstarts in ihrer Reihenfolge (jeder einzeln bewertet, [Einrichtung]). */
    private fun betriebsstart(): List<Startschritt> {
        val selbst = Selbstgewaehrung(app)
        return listOf(
            // E-59, Inventur #61: das Benachrichtigungsrecht als Device Owner selbst gewähren – vor allem anderen.
            Startschritt("Benachrichtigungsrecht", Waechter.MELDER) {
                check(selbst.benachrichtigungen()) { "nicht selbst gewährt" }
                "selbst gewährt"
            },
            Startschritt("Bluetooth-Recht (E-67)") {
                check(selbst.bluetooth()) { "nicht selbst gewährt" }
                "selbst gewährt"
            },
            // F-Rufumleitung (1.1.0): READ_PHONE_STATE selbst gewähren, dann die Rückrufe je SIM-Abo anmelden.
            Startschritt("Telefonie-Recht (Rufumleitung)") {
                check(selbst.telefonie()) { "nicht selbst gewährt" }
                "selbst gewährt, ${if (rufumleitung.sicherstellen()) "angemeldet" else "nicht angemeldet"}"
            },
            // M7: Signatur-Selbstprüfung #59 (E-98), Prozessenden #60, Backup-Status.
            Startschritt("Betrieb") { betrieb.beimStart().joinToString(" | ") },
            // SA-11 (1.1.16): eine beim letzten Prozessende liegen gebliebene Update-Session sperrt sonst L7.
            Startschritt("Selbstupdate-Reste") {
                when (val n = installierer.verwaisteVerwerfen()) {
                    null -> "Sessions nicht lesbar"
                    0 -> "keine"
                    else -> "$n verwaiste Session(s) verworfen"
                }
            },
            // M6 Kiosk: Dienststart setzt fort (#48).
            Startschritt("Kiosk") { kiosk.fortsetzen("Dienststart") },
            // Automaten (M5): Dienststart = Lage angleichen, Termine heilen (#50, force-stop).
            Startschritt("Automatik") { automatik.boot() },
            // Core-M6 (1.0.2): hängende Reste eigener Laufzeit-Restriktionen (z. B. nach Freigabe beim Herunterfahren).
            Startschritt("Restriktions-Reste") { aenderungen.restriktionsResteBereinigen() },
            // Wächter K-B einmal gegen die Grundlinien, offene Ausfälle der Abläufe nachprüfen.
            Startschritt("Wächter") { laufzeit.dienststart() },
            Startschritt("Auswege") { auswege.pruefen().text },
            Startschritt("Takte") { Takte.planen(app) },
            Startschritt("Export-Erinnerung") { export.erinnerungPruefen() },
            // N1: Support-Meldung in gesperrten Einstellungen (immer an, scheitert nie).
            Startschritt("Support-Meldung") { support.anbringen("Dienststart") },
        )
    }

    private fun bootumgebung() = Bootumgebung(
        context = app,
        datenPruefen = ::datenGeprueft,
        selbsttest = ::selbsttestFuerBoot,
        soll = daten.soll,
        aenderungen = aenderungen,
        fakten = fakten,
        abgleich = abgleich,
        bootspur = ::bootspurImBoot,
        boot = zustand::boot,
        sicherheitsprotokolle = sicherheitsprotokolle,
        vorNeustart = daten.vorNeustart,
        verteiler = verteiler,
        uhr = uhr,
        sicherheit = waechter.lauf(Waechter.SICHERHEITSPROTOKOLL) as? Sicherheitslogwaechter,
        automatik = { automatik.boot() + "; " + aenderungen.restriktionsResteBereinigen() + "; " + fristlauf.laufen() },
        kiosk = { kiosk.fortsetzen("Neustart") },
        supportmeldung = { support.anbringen("Boot-Abgleich") },
        sicherheitsprotokollAn = { runCatching { SICHERHEITSPROTOKOLL_ID in daten.soll.lesen().ids }.getOrNull() },
    )

    /** Boot-Schritt „Boot-Spur“ (#35–#37): der Wächter bewertet den Übergang; Ausfall ⇒ Schritt gescheitert. */
    private fun bootspurImBoot(): String {
        val b = waechter.laufen(Waechter.BOOT_SPUR) ?: return "nicht verdrahtet"
        b.ausfall?.let { error(it) }
        return b.text
    }

    /** Ergebnis der Startroutine dieses Prozesses (`null` = noch nicht gelaufen). */
    @Volatile
    var startbericht: Startbericht? = null
        private set

    /** Startroutine auf dem Strang einreihen; Takte planen (KEEP). */
    fun starten() = strang.einreihen { startenAufStrang() }

    /**
     * Startroutine **jetzt** (auf dem Strang aufrufen; [VigilApplication] baut die Dienste in derselben Aufgabe, damit
     * nichts zwischen Bau und Startroutine läuft – ein früher Empfänger-Signal sieht schon den Selbsttest).
     */
    fun startenAufStrang() {
        startroutine()
        // M7-Gesamttest Befund 1: `onEnabled` (ADMIN_AKTIV) stößt den Betriebsstart an.
        verteiler.anmelden(einrichtung)
        // F-Kamera/Mikrofon bei Sperre (1.1.0): die Wache sieht Bildschirm aus/an und Entsperren **vor** den Wächtern.
        verteiler.anmelden(sensoren)
        // F-Bildschirmübertragung (1.1.0): ebenso die Displaywache (Sperrphase vor dem Wächterlauf).
        verteiler.anmelden(uebertragung)
        // Wächter K-B: Signale vom Verteiler, und einmal beim Dienststart gegen die Grundlinien (Plan §5.1).
        verteiler.anmelden(waechter)
        // Automaten (M5): Signale vom Verteiler; Dienststart = Lage angleichen, Termine heilen (#50, force-stop).
        verteiler.anmelden(automatik)
        // M6 Kiosk: Austritt ohne Nachweis ⇒ wieder anheften (#46), Wachhund (#47); Dienststart setzt fort (#48).
        verteiler.anmelden(kiosk.leser)
        // F1: beim Entsperren fällige befristete Lockerungen zurücknehmen (der Verteiler ruft auf dem Strang auf).
        verteiler.anmelden { e ->
            if (e.signal == Signal.ENTSPERRT) Log.i(TAG, fristlauf.laufen())
        }
        // W-11: onUserAdded ⇒ Protokollzeile mit Nutzeranzahl und GEFAHR-Meldung.
        verteiler.anmelden(nutzer.leser)
        // #58: onNetworkLogsAvailable ⇒ Stapel abholen (nur Metadaten, ≤ 7 Tage).
        verteiler.anmelden(netz.leser)
        // N1: Sprachwechsel ⇒ Support-Meldung neu; N14: Rückruf der Policy-Engine ⇒ Zeile und Soll-Abgleich.
        verteiler.anmelden(support.leser)
        verteiler.anmelden(
            Richtlinienrueckruf(
                { abgleich.laufen() },
                { b -> ereignisse.befund(b) },
                uhr,
                eigen = eigeneRichtlinien::eigen,
            ),
        )
        // B-5: „Uhrzeit automatisch einstellen“ abgeschaltet, `auto_time` im Soll ⇒ sofort Soll-Abgleich (API 35).
        verteiler.anmelden(
            Autozeitwache(
                autoZeitAus = { Settings.Global.getInt(app.contentResolver, Settings.Global.AUTO_TIME, 1) == 0 },
                imSoll = { AUTO_TIME_ID in daten.soll.lesen().ids },
                abgleich = { abgleich.laufen() },
                uhr = uhr,
                // C-1: ein in die 1-s-Pause gefallenes Abschalten nach der Pause einmal nachholen (auf dem Strang).
                nachholen = { ms, a -> Handler(Looper.getMainLooper()).postDelayed({ strang.einreihen(a) }, ms) },
            ),
        )
        // E-59: Kanäle anlegen (ohne Device Owner möglich).
        runCatching { Kanaele.anlegen(app) }.onFailure { Log.e(TAG, "Kanäle: ${it.javaClass.simpleName}") }
        // U-B1 (1.1.8): bei aktivem Kiosk den Prozessstart für den Wachhund (#47, K-06) jetzt zählen – vor dem
        // Betriebsstart, der im belasteten Lock Task länger dauern kann, als Android Vigil in einer Schleife leben
        // lässt.
        runCatching { kiosk.prozessstartFrueh() }
            .onSuccess { it?.let { t -> Log.i(TAG, "Wachhund (früh): $t") } }
            .onFailure { Log.e(TAG, "Wachhund (früh): ${it.javaClass.simpleName}") }
        // Betriebsstart (Selbstgewährung, Betrieb, Kiosk, Automatik, Wächter, Auswege, Takte, Export-Erinnerung) erst
        // mit Geräteverwaltung – sonst „Einrichtung läuft“ und Nachfassen (M7-Gesamttest Befund 1).
        runCatching { einrichtung.versuchen("Dienststart") }
            .onFailure { Log.e(TAG, "Betriebsstart: ${it.javaClass.simpleName}") }
    }

    /** Boot-Schritt 1: die Startroutine lief in diesem Prozess schon (sonst jetzt). */
    private fun datenGeprueft(): String {
        val b = startbericht ?: startroutine().first ?: error("Protokoll-Start gescheitert")
        return "Protokoll ${b.nachher.javaClass.simpleName}"
    }

    /** Boot-Schritt 2: Selbsttest nur, wenn er in diesem Prozess noch nicht bestanden ist; gescheitert ⇒ Fehler. */
    private fun selbsttestFuerBoot(): String {
        if (selbsttest.bestanden()) return "bestanden (Prozessstart)"
        val e = selbsttestAusfuehren()
        check(e == Selbsttestergebnis.Bestanden) { "Prüfstellen-Selbsttest gescheitert" }
        return "bestanden"
    }

    /** Nutzlast mit Komponente im Detail (Bedienungshilfe, Geräteadmin): Paket und Name wie üblich. */
    private fun mitDetail(e: Element): Map<String, String> =
        Mengenwaechter.standardNutzlast(e) + (DETAIL to e.schluessel)

    /**
     * Eigene Laufzeitwirkungen (Besitzlisten, M5) – der Soll-Abgleich meldet sie nie als „zuviel“. N-2: rohe
     * Restriktionsschlüssel der Besitzlisten (`no_change_wifi_state`) zählen auch als die Katalog-ID, die sie setzt
     * (`wifi_state`), sonst meldete der Abgleich bei stehender Diebstahl-Sperre „nicht im Soll: wifi_state“.
     */
    private fun eigeneLaufzeit(): Set<KatalogId> =
        SollAbgleich.besitzIds(daten.besitz.lesen().getOrThrow().values.flatten(), massnahmen::idFuerRestriktion)

    /**
     * Beim Start, vor allem anderen auf dem Strang: (1) Protokollkette prüfen (`DatenStart`, E-35/E-37) und das
     * Ergebnis in die Pipeline geben, (2) Prüfstellen-Selbsttest – bis er bestanden ist, verweigert der
     * Änderungspfad jede Verschärfung am Gerät.
     */
    fun startroutine(): Pair<Startbericht?, Selbsttestergebnis> {
        val bericht = runCatching { daten.start.pruefen() }
            .onFailure { Log.e(TAG, "Protokoll-Start gescheitert: ${it.javaClass.simpleName}") }.getOrNull()
        startbericht = bericht
        bericht?.let { b ->
            Log.i(TAG, "Protokoll beim Start: ${b.vorher} → ${b.nachher}")
            b.uebergang?.let { Log.i(TAG, "Protokoll beim Start: $it") }
            b.ereignis?.let { e ->
                if (bruchNeu(b.nachher)) {
                    ereignisse.verarbeiten(e)
                    // Bugfind N21: Marke erst nach der Zustellung setzen – sonst wiederholt eine
                    // fehlgeschlagene GEFAHR-Meldung sich nie.
                    runCatching { gesundheit.gemeldetSetzen(Waechter.PROTOKOLLKETTE, Kettenmerkmal.von(b.nachher)) }
                }
            }
            b.ausfall?.let(ereignisse::befund)
        }
        return bericht to selbsttestAusfuehren()
    }

    /**
     * E-61: Der Prozessstart nutzt dieselbe Bruch-Marke wie der 6-h-Lauf (`Kettenwaechter`) – `true`, wenn
     * dieser Bruch noch nicht gemeldet ist. Die Marke selbst setzt der Aufrufer **nach** der Zustellung
     * (Bugfind N21). Eine unlesbare Marke meldet lieber doppelt.
     */
    private fun bruchNeu(k: Kettenbefund): Boolean {
        val gemeldet = runCatching { gesundheit.gemeldet(Waechter.PROTOKOLLKETTE) }.getOrNull()
        return Kettenmerkmal.bruchMelden(k, gemeldet)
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

    /** M6 Dl. 3: Ausweg-Bewerter (#67) – Zustand, nie Ausfall. */
    val auswege: Auswegdienst by lazy { Auswegdienst(this, app) }

    /** N1: Support-Meldung (Dienststart, Boot-Abgleich, Sprachwechsel). */
    val support: Supportdienst by lazy { Supportdienst(app, AndroidSupportmeldung(app)) }

    /** M6 Dl. 3: Netzprotokoll (#58, E-14) – Abruf, Ablage ≤ 7 Tage, Anzeige. */
    val netz: Netzdienst by lazy { Netzdienst(this, app) }

    /** Auswerter: Entsperr-Chronik aus den Keyguard-Tags des Sicherheitsprotokolls (hängt an dessen Ablage). */
    val entsperrchronik: Entsperrdienst by lazy { Entsperrdienst(this) }

    /** M6 Dl. 3: Wochenbericht (#54). */
    val bericht: Berichtdienst by lazy { Berichtdienst(this) }

    /** M7: Selbstupdate aus Datei (#63) – Prüfung, Installation, Ergebnis. */
    val update: Updatedienst by lazy { Updatedienst(this, app, BuildConfig.VERSION_CODE.toLong()) }

    /** M7: Selbstprüfung (#59), Prozessenden (#60), Backup-Status, Seite Info. */
    val betrieb: Betriebsdienst by lazy { Betriebsdienst(this, app) }

    /** M6 Dl. 2: signierter Export, Prüfung, Export-Erinnerung (#55/#65). */
    val export: Exportdienst by lazy { Exportdienst(this) }

    /**
     * Signierter Export (M6 Dl. 2; Einführung, Seite Export, Debug) nach [oeffnen], danach `letzterExportWandMs`,
     * Zähler und eine Zeile SICHERHEIT. Auf dem Strang aufrufen. `false` = nichts gemerkt.
     */
    fun exportieren(oeffnen: () -> OutputStream?): Boolean = export.exportieren(oeffnen)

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
            // M6: die Restriktionen, die der laufende Kiosk selbst hält (L1 rechnet sie mit), und L2C.
            kioskEigene = daten.besitz.liste(Besitzer.KIOSK).getOrThrow().mapNotNullTo(sortedSetOf()) {
                runCatching { KatalogId(it) }.getOrNull()
            },
            notrufBestaetigt = daten.kiosk.lesen().getOrNull()?.notrufBestaetigt(LockTask.androidVersion()) == true,
            // E-96: Biometrie zählt für L2 nur mit Vigils gültigem Biometrie-Schlüssel.
            biometrieSchluessel = runCatching { daten.biometrie.gueltig() }.getOrNull(),
            // M7 (L7): offene Selbstupdate-Session ⇒ keine neue Installationssperre.
            selbstupdateOffen = installierer.offeneSitzungen()?.let { it > 0 },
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
        const val TAKT_TAG = "VigilTakt"
        const val TRACKER_PAUSE_MS = 60_000L

        /** F-Rufumleitung: Zugabe nach der Ruhezeit der Entwarnung (der Wächter soll sie sicher erreicht sehen). */
        const val RUFUMLEITUNG_ZUGABE_MS = 1_000L
        val DEBUGGING = KatalogId("debugging")
        val SICHERHEITSPROTOKOLL_ID = KatalogId("security_logging")
        const val BEFUND_INSTALLIEREN = "darf unbekannte Apps installieren"
        val ZERO_TRUST_ID = KatalogId("app_allowlist_suspension")

        /** B-5: „Automatische Zeit erzwingen“ – die Autozeitwache stellt sie nach einem Abschalten sofort her. */
        val AUTO_TIME_ID = KatalogId("auto_time")
        val BERECHTIGUNGS_ID = KatalogId("permission_guard")
        val GESCHUETZTE_ROLLEN = setOf("SMS", "Telefon", "Startbildschirm")
        val FRP_ID = KatalogId("frp_policy")
        val USB_OTG_ID = KatalogId("usb_otg")

        /** F-Bildschirmübertragung (1.1.0): N5 „Bildschirmaufnahme sperren“ im Soll ⇒ eine Stufe milder. */
        val BILDSCHIRMAUFNAHME_ID = KatalogId("screen_capture_disabled")
        val DHCP_ID = KatalogId("dhcp_hostname")
        val EINGABE_ID = KatalogId("accessibility_ime_allowlist")
        val SAFE_BOOT_ID = KatalogId("safe_boot")
    }
}

/**
 * **F-WLAN-Standortrecht (1.1.11):** der Leser des WLAN-Wächters mit Schalter „Netznamen prüfen“, Recht und
 * Standortfunktion ([Wlanortdienst], ohne Zustand) – hier statt in der Klasse (detekt-Grenze `LargeClass`).
 */
private fun wlanLeserBauen(d: Dienste, app: Context): WlanLeser = Wlanortdienst(app, d).leser

/**
 * **F-WLAN-Wächter (1.1.0):** die WLAN-Wache – mit „Netznamen prüfen“ mit `FLAG_INCLUDE_LOCATION_INFO`.
 * **F-WLAN-Hintergrund (1.1.14):** Namen aus Rückrufen nur, wenn Vigil sie jetzt nutzen darf
 * (`Wlanortdienst.namenNutzbar` – bei erteiltem „Immer zulassen“ und „Auch im Hintergrund prüfen“ aus nur, solange eine
 * Vigil-Seite sichtbar ist). Hier statt in der Klasse (detekt-Grenze `LargeClass`).
 */
private fun wlanwacheBauen(d: Dienste, app: Context): Wlanwache = Wlanwache(
    app,
    d.verteiler::einreihen,
    mitOrt = { d.daten.werte.lesen().wlanNetznamen },
    namenNutzbar = { Wlanortdienst(app, d).namenNutzbar() },
)

/**
 * **F-Netzprotokoll-Auswertung (1.1.0):** baut den Wächter `NETZ_AUSWERTUNG` für [Dienste.netzauswertung] – hier statt
 * in der Klasse, die an der detekt-Grenze `LargeClass` liegt. Bereitschaft aus dem Netzverkehrdienst (Soll und
 * Schalter), App-Daten über den einen [Paketlage]-Leser, Sperrlage aus dem [Sperrverlaufdienst] des Netzdienstes.
 */
private fun netzauswertungBauen(d: Dienste, app: Context, paketlage: Paketlage, u: Waechterumgebung) =
    NetzauswertungWaechter(
        d.daten.netzverkehr,
        { d.netz.verkehr.bereitschaft() },
        NetzappLeser(app, paketlage),
        d.netz.sperrverlauf::zuordnung,
        app.packageName,
        u,
    )

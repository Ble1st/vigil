package de.ble1st.vigil

import android.app.KeyguardManager
import android.content.Context
import android.net.Uri
import android.util.Log
import de.ble1st.vigil.daten.export.Exportleser
import de.ble1st.vigil.daten.schluessel.Biometriebereitschaft
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.kern.automatik.Automatikwerte
import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.automatik.Kiosk
import de.ble1st.vigil.kern.bericht.Berichtsform
import de.ble1st.vigil.kern.bericht.Exporterinnerung
import de.ble1st.vigil.kern.bericht.Exportgrund
import de.ble1st.vigil.kern.frist.Frist
import de.ble1st.vigil.kern.frist.Fristantwort
import de.ble1st.vigil.kern.frist.Fristanzeige
import de.ble1st.vigil.kern.frist.Fristbericht
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.KioskStrenge
import de.ble1st.vigil.kern.modell.PinNachweis
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.nutzer.Leihnutzerstart
import de.ble1st.vigil.kern.nutzer.Nutzerlage
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.kern.protokoll.Exportbefund
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.protokoll.Lesemarke
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Handneustart
import de.ble1st.vigil.kern.sicherheit.Nachweislage
import de.ble1st.vigil.kern.sicherheit.NotfallSetzung
import de.ble1st.vigil.kern.sicherheit.PinAenderung
import de.ble1st.vigil.kern.sicherheit.PinNeuMitCode
import de.ble1st.vigil.kern.sicherheit.PinSetzung
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.update.Updatepruefung
import de.ble1st.vigil.kern.update.Updateregeln
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.takt.Fristtakte
import de.ble1st.vigil.ui.Oberflaeche
import de.ble1st.vigil.ui.einstellungen.Betriebsbild
import de.ble1st.vigil.ui.einstellungen.Checklistenlage
import de.ble1st.vigil.ui.einstellungen.Codeserneuerung
import de.ble1st.vigil.ui.einstellungen.Eingabelage
import de.ble1st.vigil.ui.einstellungen.Einstellungslage
import de.ble1st.vigil.ui.einstellungen.Leihnutzerantwort
import de.ble1st.vigil.ui.einstellungen.Updatebild
import de.ble1st.vigil.ui.nachweis.Biometriezugang
import de.ble1st.vigil.ui.nachweis.Kachellage
import de.ble1st.vigil.ui.nachweis.Neustartantwort
import de.ble1st.vigil.ui.protokoll.Archivzeile
import de.ble1st.vigil.ui.protokoll.Entsperrlage
import de.ble1st.vigil.ui.protokoll.Exportbild
import de.ble1st.vigil.ui.protokoll.Netzverkehrlage
import de.ble1st.vigil.ui.protokoll.Sicherheitsprotokolllage
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.Schutzlage
import de.ble1st.vigil.ui.schutz.Stufenlogik
import de.ble1st.vigil.ui.start.Einfuehrungslage
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.Stufenvorschau
import de.ble1st.vigil.ui.waechter.Automatikstand
import de.ble1st.vigil.ui.waechter.Kioskbild
import de.ble1st.vigil.ui.waechter.Notfallantwort
import de.ble1st.vigil.ui.waechter.Waechterlage
import de.ble1st.vigil.ui.waechter.Wlanablehnung
import de.ble1st.vigil.ui.waechter.Wlananfragegedaechtnis
import de.ble1st.vigil.waechter.GeraetepruefungLeser
import de.ble1st.vigil.waechter.KontenLeser
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

/**
 * Die Implementierung des Oberflächen-Interfaces [Oberflaeche] (Plan §2.2) über die [Dienste]. Alles Blockierende
 * (Dateien, Keystore, PBKDF2, DPM) läuft auf dem **einen Strang** (`Dienste.strang`), nie auf dem Hauptfaden;
 * Aufträge gehen nur über `Aenderungen.ausfuehren`. Eine Ausnahme wird nie zur Oberfläche durchgereicht, sondern
 * zum vorsichtigen Wert (nicht lesbar, nicht gespeichert).
 */
@Suppress("TooManyFunctions") // je Methode des Oberflächen-Interfaces genau eine Weiterleitung
class Bedienung(
    private val d: Dienste,
    private val app: Context,
    // Termine heilt seit M6 Dl. 3 der Pfad selbst nach jedem Richtlinien-Auftrag (Dienste, `nachRichtlinie`).
    private val gesamtlauf: Gesamtlauf = Gesamtlauf(d::gesamtlaufEinreihen),
) : Oberflaeche {
    override val bildschirmschutz: Boolean get() = Fensterregeln.bildschirmschutz(app)

    /** M6-D2 Befund 2: jede Protokollzeile zählt hoch – die Startseite liest im Vordergrund neu. */
    private val lageZaehler = kotlinx.coroutines.flow.MutableStateFlow(0L)
    override val lageStand: kotlinx.coroutines.flow.StateFlow<Long> get() = lageZaehler

    /**
     * **AA-A1 (Emulator-Feature-Test 14, 1.1.15):** jeder Lauf des WLAN-Wächters zählt hoch (nach dem Schreiben der
     * Grundlinie, `Waechterbereich.nachLauf`) – die sichtbare WLAN-Seite liest neu, auch wenn der Lauf keine
     * Protokollzeile schrieb.
     */
    private val wlanZaehler = kotlinx.coroutines.flow.MutableStateFlow(0L)
    override val wlanStand: kotlinx.coroutines.flow.StateFlow<Long> get() = wlanZaehler

    init {
        d.daten.protokoll.beobachten { n -> lageZaehler.value = n }
        // SA-08 (Fehlertestlauf 12.11.2026): Zwischendateien eines früheren Prozesses wegräumen (keine Kopie läuft).
        d.strang.einreihen { Dateieingang.aufraeumen(eingang) }
        // Auf dem Strang anmelden: dort entsteht der Wächterbereich (Startroutine), nie auf dem Hauptfaden.
        d.strang.einreihen {
            d.waechter.nachLauf(Waechter.WLAN_SICHERHEIT) {
                wlanZaehler.value += 1
                Log.i(TAG, "WLAN-Seite: Lauf ${wlanZaehler.value} fertig – eine sichtbare WLAN-Seite liest neu")
            }
        }
    }

    private suspend fun <T> strang(sonst: T, block: () -> T): T = suspendCancellableCoroutine { k ->
        d.strang.einreihen {
            val r = runCatching(block)
            r.exceptionOrNull()?.let { Log.e(TAG, "Oberfläche: ${it.javaClass.simpleName}") }
            k.resume(r.getOrDefault(sonst))
        }
    }

    // --- Start ---

    override suspend fun lage(): Lage = strang(LAGE_UNLESBAR) {
        val soll = runCatching { d.daten.soll.lesen() }.getOrNull()
        val pin = d.daten.pin.lesen()
        val einf = runCatching { d.daten.einfuehrung.lesen() }.getOrNull()
        Lage(
            deviceOwner = d.zustand.deviceOwner(),
            einfuehrungOffen = einf?.abgeschlossen != true || soll?.einfuehrungOffen != false,
            stufe = soll?.wahl?.stufe,
            offen = soll?.offen?.size,
            letzterExportWandMs = d.daten.export.letzterExportWandMs(),
            protokoll = runCatching { d.daten.protokoll.pruefen() }.getOrNull(),
            adbSperreOffen = soll?.let { Stufenlogik.adbOffen(it.wahl, it.ids) } == true,
            codesUebrig = pin.getOrNull()?.let { it.codes?.uebrig ?: 0 },
            keineDisplaysperre = runCatching {
                d.daten.grundlinien.lesen().von(Waechter.DISPLAYSPERRE)?.bekannt?.contains(KEINE_SPERRE) == true
            }.getOrDefault(false),
            netzwegAusgesetzt = d.daten.besitz.lesen().getOrNull()?.get(Besitzer.NETZWEG)?.isNotEmpty() == true,
            offlineMinuten = runCatching { offlineMinuten() }.getOrNull(),
            ausfaelle = runCatching { d.gesundheit.stand() }.getOrNull()?.let { g ->
                Waechter.entries.filter { g.von(it).faellt }
            }.orEmpty(),
            exportFaellig = runCatching { d.export.faellig() != Exportgrund.KEINER }.getOrDefault(false),
            exportHinweis = runCatching { Exporterinnerung.hinweis(d.export.exportlage()) }.getOrNull(),
            schluesselFehlt = runCatching { d.export.schluesselFehlt() }.getOrDefault(false),
            // M6-Gesamttest Befund 1: der Ausweg-Bewerter wertet erst nach der Einführung (keine PIN, keine Codes).
            auswegPruefbar = if (einf?.abgeschlossen == true) {
                runCatching { d.auswege.ansehen().let { a -> a.pruefbar.takeIf { a.lagezeile != null } } }.getOrNull()
            } else {
                null
            },
            // E-99: roter Ausweg-Zustand färbt den Kopf der Startseite.
            auswegRot = einf?.abgeschlossen == true && runCatching { d.auswege.ansehen().stufe != null }
                .getOrDefault(false),
            fremdeSignatur = runCatching { d.betrieb.fremdeSignatur() }.getOrDefault(false),
        )
    }

    // --- Nachweis ---

    override suspend fun nachweislage(): Nachweislage =
        strang(Nachweislage(null, null, 0)) { d.nachweis.lage() }

    override suspend fun pinPruefen(pin: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.nachweis.pinPruefen(pin) }

    override suspend fun codePruefen(code: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.nachweis.codePruefen(code) }

    override suspend fun biometrieZugelassen(): Boolean = strang(false) { d.daten.biometrie.vorhanden() }

    override suspend fun biometrieVorbereiten(): Biometriezugang = strang<Biometriezugang>(Biometriezugang.Stoerung) {
        when (val b = d.daten.biometrie.vorbereiten()) {
            is Biometriebereitschaft.Bereit -> Biometriezugang.Bereit(b.mac)
            Biometriebereitschaft.Aus -> Biometriezugang.Aus
            Biometriebereitschaft.Stoerung -> Biometriezugang.Stoerung
            Biometriebereitschaft.Ungueltig -> {
                // E-36: Invalidierung ⇒ Biometrie-Nachweis aus, eine Zeile ins Protokoll (Kanarienvogel-Grundlage M5).
                d.nachweis.notieren("Biometrie-Schlüssel ungültig (Biometrie geändert) – Nachweis abgeschaltet")
                Biometriezugang.Ungueltig
            }
        }
    }

    override suspend fun biometrieBestanden(kryptoProbe: () -> Unit): Boolean =
        strang(false) { d.nachweis.biometrieBestanden(kryptoProbe) }

    override fun nachweisAusstellen(umfang: Set<KatalogId>, auftrag: Auftrag?): PinNachweis? =
        d.frischePin.nachweis(umfang, auftrag)

    override suspend fun ausfuehren(auftrag: Auftrag, freigabe: Freigabe): Ergebnis =
        strang<Ergebnis>(Ergebnis.Abgebrochen("Oberfläche: Ausnahme")) {
            d.aenderungen.ausfuehren(auftrag, freigabe, d.fakten)
        }.also { gesamtlauf.nachAuftrag(auftrag, it) }

    // --- F1: befristete Lockerung ---

    /** Wie [ausfuehren], aber vorgemerkt mit [frist]; danach plant der Takt die Rücknahme (`Fristtakte`). */
    override suspend fun befristetLockern(auftrag: Auftrag, freigabe: Freigabe, frist: Frist): Ergebnis =
        strang<Ergebnis>(Ergebnis.Abgebrochen("Oberfläche: Ausnahme")) {
            d.aenderungen.fristen.lockern(auftrag, freigabe, d.fakten, frist)
        }.also {
            gesamtlauf.nachAuftrag(auftrag, it)
            if (it is Ergebnis.Ausgefuehrt) fristTerminPlanen()
        }

    override suspend fun offeneFristen(): List<Fristanzeige>? =
        strang(null) { d.aenderungen.fristen.offene().getOrNull() }

    override suspend fun fristNachweisbedarf(nr: Long): Pair<Set<KatalogId>, Auftrag>? = strang(null) {
        val umfang = d.aenderungen.fristen.umfang(nr)
        val bindung = d.aenderungen.fristen.bindung(nr)
        if (umfang.isEmpty() || bindung == null) null else umfang to bindung
    }

    override suspend fun fristAbbrechen(nr: Long, freigabe: Freigabe): Fristantwort =
        strang<Fristantwort>(Fristantwort.Fehler("Oberfläche: Ausnahme")) {
            d.aenderungen.fristen.abbrechen(nr, freigabe)
        }

    override suspend fun fristVerlaengern(nr: Long, frist: Frist, freigabe: Freigabe): Fristantwort =
        strang<Fristantwort>(Fristantwort.Fehler("Oberfläche: Ausnahme")) {
            d.aenderungen.fristen.verlaengern(nr, frist, freigabe)
        }.also { if (it == Fristantwort.Erledigt) fristTerminPlanen() }

    override suspend fun fristJetztZuruecknehmen(nr: Long): Fristbericht =
        strang(Fristbericht(ausfall = "Oberfläche: Ausnahme")) {
            d.aenderungen.fristen.jetztZuruecknehmen(nr, d.fakten)
        }

    /** Nach einer neuen oder verlängerten Frist die verzögerte Einmal-Arbeit auf den nächsten Termin setzen. */
    private suspend fun fristTerminPlanen() {
        val ms = strang<Long?>(null) { d.fristlauf.naechsterTerminMs() } ?: return
        Fristtakte.planen(app, ms)
    }

    // --- Einführung ---

    override suspend fun einfuehrungslage(): Einfuehrungslage = strang(LAGE_EINF_UNLESBAR) {
        val pin = d.daten.pin.lesen().getOrNull()
        val einf = runCatching { d.daten.einfuehrung.lesen() }.getOrNull()
        val soll = runCatching { d.daten.soll.lesen() }.getOrNull()
        Einfuehrungslage(
            pinGesetzt = pin?.pin != null,
            codesVorhanden = pin?.codes != null,
            codesNotiert = einf?.codesNotiert == true,
            exportiert = d.daten.export.letzterExportWandMs() != null,
            stufe = soll?.wahl?.stufe,
            abgeschlossen = einf?.abgeschlossen == true,
            codesUebrig = pin?.codes?.uebrig ?: 0,
            biometrieMoeglich = runCatching { d.system.biometrieKlasse3() }.getOrDefault(false),
            biometrieAn = d.daten.biometrie.vorhanden(),
        )
    }

    override suspend fun pinSetzen(pin: CharArray, wiederholung: CharArray): PinSetzung =
        strang<PinSetzung>(PinSetzung.NichtSpeicherbar) { d.nachweis.pinSetzen(pin, wiederholung) }

    /** Ersetzen nur, solange die Anzeige nicht als „notiert“ bestätigt ist (sonst Codes neu nur in Einstellungen). */
    override suspend fun codesErzeugen(ersetzen: Boolean): List<String>? = strang(null) {
        val notiert = d.daten.einfuehrung.lesen().codesNotiert
        if (ersetzen && notiert) null else d.nachweis.codesErzeugen(ersetzen)
    }

    override suspend fun codesNotiert(): Boolean = strang(false) {
        val s = d.daten.einfuehrung.lesen()
        d.daten.einfuehrung.schreiben(s.copy(codesNotiert = true)).isSuccess
    }

    override suspend fun exportieren(ziel: Uri): Boolean =
        strang(false) {
            // S-11: „wt“ kürzt eine bestehende Zieldatei sicher (mit „w“ blieben bei manchen Providern alte Bytes
            // hinter dem neuen Inhalt stehen); lehnt ein Provider den Modus ab, bleibt der Rückfall auf „w“.
            d.exportieren {
                runCatching { app.contentResolver.openOutputStream(ziel, "wt") }.getOrNull()
                    ?: app.contentResolver.openOutputStream(ziel)
            }
        }

    override suspend fun vorschau(stufe: Stufe, adbSperre: Boolean): Stufenvorschau? = strang(null) {
        val soll = d.daten.soll.lesen()
        val frp = runCatching { d.werte().frpKonten.size }.getOrNull()
        val neu = Stufenlogik.adb(Profile.stufenwechsel(soll.wahl, stufe), adbSperre)
        val nachher = Profile.wirksam(neu, frp)
        Stufenvorschau(stufe, nachher - soll.ids, soll.ids - nachher, Auftrag.Wahl(neu, Herkunft.OBERFLAECHE))
    }

    // --- Schutz ---

    /** Soll, Rücklesen aller Katalog-IDs (DHCP bis 2 s), unterstützte IDs; `null` = Soll nicht lesbar. */
    override suspend fun schutzlage(): Schutzlage? = strang(null) {
        val soll = d.daten.soll.lesen()
        val ist = Katalog.ids.associateWith { id -> runCatching { d.geraet.ist(id) }.getOrNull() }
        Schutzlage(
            wahl = soll.wahl,
            soll = soll.ids,
            offen = soll.offen,
            ist = ist,
            unterstuetzt = runCatching { d.geraet.unterstuetzt() }.getOrDefault(emptySet()),
            frpKonten = runCatching { d.werte().frpKonten.size }.getOrNull(),
            hinweise = d.daten.oberflaeche.hinweise(),
        )
    }

    // --- Protokoll ---

    /** Alle Zeilen in einem Lesevorgang (die Seite hält sie als Cache je Ansicht); unlesbare Zeilen fallen weg. */
    override suspend fun protokollZeilen(): List<Kettenzeile>? = strang(null) {
        d.daten.protokollDatei.zeilen().filter { it.isNotEmpty() }.mapNotNull(Kette::lesen)
    }

    override suspend fun protokollBefund(): Kettenbefund? = strang(null) { d.daten.protokoll.pruefen() }

    /**
     * E-108/M1: „Protokoll löschen“ – endgültig, auch Archiv; nur mit frischer PIN im selben Vorgang
     * (`Nachweisstelle.mitPin`). Die nächste Zeile beginnt eine neue Kette.
     */
    override suspend fun protokollLoeschenMitPin(pin: CharArray): Pinantwort =
        strang(Pinantwort.NichtPruefbar) {
            d.nachweis.mitPin(pin) {
                d.daten.protokoll.loeschen()
                    .onFailure { Log.w(TAG, "Protokoll nicht löschbar: ${it.message.orEmpty()}") }
            }
        }

    // --- Einstellungen ---

    /** Die zuletzt mit PIN ersetzten Werte – einmal zurücknehmbar, falls der Auftrag dazu nicht lief. */
    @Volatile
    private var vorherigeWerte: Einstellwerte? = null

    override suspend fun einstellungslage(): Einstellungslage = strang(EINSTELLUNGEN_UNLESBAR) {
        val pin = d.daten.pin.lesen()
        Einstellungslage(
            hinweise = d.daten.oberflaeche.hinweise(),
            biometrieMoeglich = runCatching { d.system.biometrieKlasse3() }.getOrDefault(false),
            biometrieAn = d.daten.biometrie.vorhanden(),
            codesUebrig = pin.getOrNull()?.let { it.codes?.uebrig ?: 0 },
            werte = runCatching { d.daten.werte.lesen() }.getOrNull(),
            soll = runCatching { d.daten.soll.lesen().ids }.getOrDefault(emptySet()),
            letzterExportWandMs = d.daten.export.letzterExportWandMs(),
            version = version(),
            commit = BuildConfig.COMMIT,
            // C-5: nur der Name des Build-Typs (debug, release, r8test, updateProbe); den Text liefert die Seite Info.
            buildTyp = BuildConfig.BUILD_TYPE,
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE.toLong(),
            // E-54: Google-Konten des Geräts (als Device Owner sichtbar) nur als Orientierung für die Seite FRP-Konten.
            googleKonten = runCatching {
                KontenLeser(app).lesen().filter { it.typ == GOOGLE_KONTO }.map { it.name }.sorted()
            }.getOrDefault(emptyList()),
            // 0.9.7: Seite „Anzeige auf dem Sperrbildschirm“ – Device Owner? und Rücklesen beider Anzeige-IDs.
            deviceOwner = d.zustand.deviceOwner(),
            anzeigeIst = Einstellwerte.ANZEIGE_IDS.associateWith { id -> runCatching { d.geraet.ist(id) }.getOrNull() },
            // B-01: nach dem Lesen der Werte (oben) – ein ungültiger Anzeigetext gilt als leer, die Seite sagt es.
            anzeigeVerworfen = d.daten.werte.anzeigeVerworfen,
        )
    }

    override suspend fun hinweiseSetzen(an: Boolean): Boolean =
        strang(false) { d.daten.oberflaeche.hinweiseSetzen(an).isSuccess }

    override suspend fun pinAendern(alt: CharArray, neu: CharArray, wiederholung: CharArray): PinAenderung =
        strang<PinAenderung>(PinAenderung.NichtSpeicherbar) { d.nachweis.pinAendern(alt, neu, wiederholung) }

    override suspend fun codeVorpruefen(code: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.nachweis.codeVorpruefen(code) }

    override suspend fun pinMitCode(code: CharArray, neu: CharArray, wiederholung: CharArray): PinNeuMitCode =
        strang<PinNeuMitCode>(PinNeuMitCode.NichtSpeicherbar) { d.nachweis.pinMitCode(code, neu, wiederholung) }

    // --- N20: Gerät prüfen ---

    override suspend fun checklistenlage(): Checklistenlage? = strang(null) {
        val b = GeraetepruefungLeser(app).lesen()
        val erledigt = d.daten.checkliste.lesen().getOrNull()
            ?.filterValues { it.erledigt }?.mapValues { it.value.wandMs }
        Checklistenlage(b.passwoerterSichtbar, b.entwickleroptionen, b.usbDebugging, erledigt)
    }

    override suspend fun checklisteAbhaken(schluessel: String, erledigt: Boolean): Boolean =
        strang(false) { d.daten.checkliste.abhaken(schluessel, erledigt, d.uhr.wandMs()).isSuccess }

    // --- Kachel-Entschärfen ---

    /** Keyguard aktiv (auch ohne sichere Sperre) – dann nur der Hinweis „Erst Gerät entsperren“. */
    override fun geraetGesperrt(): Boolean =
        runCatching { app.getSystemService(KeyguardManager::class.java).isKeyguardLocked }.getOrDefault(true)

    override suspend fun kachellage(art: Kachelart): Kachellage =
        strang(Kachellage(Kachelstand.NICHT_VERFUEGBAR, null)) {
            Kachellage(d.kachelschalter.stand(art), runCatching { d.zustand.anrufAktiv() }.getOrNull())
        }

    /** Frische PIN im selben Vorgang (`Nachweisstelle.mitPin`), dann der eine Neustart-Weg mit Anruf-Regel. */
    override suspend fun neustartMitPin(pin: CharArray): Neustartantwort =
        strang(Neustartantwort(Pinantwort.NichtPruefbar, null)) {
            var neustart: Handneustart? = null
            val a = d.nachweis.mitPin(pin) { neustart = d.reaktionen.neustartVonHand("Kachel, mit PIN") }
            Neustartantwort(a, neustart)
        }

    /** E-55: Biometrie-Probe und Neustart in einem Strang-Schritt; nur bestandene Probe löst den Neustart-Weg aus. */
    override suspend fun neustartMitBiometrie(kryptoProbe: () -> Unit): Neustartantwort =
        strang(Neustartantwort(Pinantwort.NichtPruefbar, null)) {
            if (d.nachweis.biometrieBestanden(kryptoProbe)) {
                Neustartantwort(Pinantwort.Bestanden, d.reaktionen.neustartVonHand("Kachel, mit Biometrie"))
            } else {
                Neustartantwort(Pinantwort.NichtPruefbar, null)
            }
        }

    override suspend fun codesNeu(pin: CharArray): Codeserneuerung = strang(CODES_UNPRUEFBAR) {
        var codes: List<String>? = null
        val a = d.nachweis.mitPin(pin) { codes = d.nachweis.codesErzeugen(ersetzen = true) }
        Codeserneuerung(a, codes)
    }

    /** E-49: nur mit frischer PIN; Zulassen nur mit eingerichteter Class-3-Biometrie. */
    override suspend fun biometrieMitPin(pin: CharArray, an: Boolean): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) {
            d.nachweis.mitPin(pin) {
                val ok = when {
                    !an -> true.also { d.daten.biometrie.loeschenStill() }
                    d.system.biometrieKlasse3() -> d.daten.biometrie.erzeugen()
                    else -> false
                }
                if (ok) d.nachweis.notieren("Biometrie als Nachweis ${if (an) "zugelassen" else "abgeschaltet"}")
            }
        }

    override suspend fun werteMitPin(pin: CharArray, neu: Einstellwerte, basis: Einstellwerte?): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) {
            d.nachweis.mitPin(pin) {
                val alt = d.daten.werte.lesen()
                // B-07: nur das von der Seite geänderte Feld auf den frisch gelesenen Stand anwenden.
                val ziel = basis?.let { alt.mitAenderungen(it, neu) } ?: neu
                if (d.daten.werte.schreiben(ziel).isSuccess) {
                    vorherigeWerte = alt
                    d.nachweis.notieren(
                        "Maßnahmenwerte geändert: ${alt.betroffen(ziel).sorted()}${alt.anzeigevermerk(ziel)}",
                    )
                }
            }
        }

    override suspend fun werteZuruecknehmen(): Boolean = strang(false) {
        val alt = vorherigeWerte ?: return@strang false
        vorherigeWerte = null
        val ok = d.daten.werte.schreiben(alt).isSuccess
        if (ok) d.nachweis.notieren("Maßnahmenwerte zurückgenommen (Auftrag nicht ausgeführt)")
        ok
    }

    private fun version(): String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" }
    }.getOrDefault("?")

    /**
     * Biometrie als Nachweis zulassen (Schlüssel `vigil_biometrie` anlegen) – in Dl. 1 nur während der Einführung
     * (direkt nach dem PIN-Setzen); danach ab Dl. 2 in den Einstellungen mit frischer PIN.
     */
    override suspend fun biometrieSetzen(an: Boolean): Boolean = strang(false) {
        val offen = !d.daten.einfuehrung.lesen().abgeschlossen
        val ok = when {
            !offen -> false
            !an -> true.also { d.daten.biometrie.loeschenStill() }
            d.system.biometrieKlasse3() -> d.daten.biometrie.erzeugen()
            else -> false
        }
        if (ok) d.nachweis.notieren("Biometrie als Nachweis ${if (an) "zugelassen" else "abgeschaltet"}")
        ok
    }

    /** Abschluss nur, wenn jeder Pflichtschritt belegt ist (nie geraten). */
    override suspend fun abschliessen(): Boolean = strang(false) {
        val pin = d.daten.pin.lesen().getOrThrow()
        val einf = d.daten.einfuehrung.lesen()
        val fertig = pin.pin != null && (pin.codes?.uebrig ?: 0) > 0 && einf.codesNotiert &&
            d.daten.export.letzterExportWandMs() != null && d.daten.soll.lesen().wahl.stufe != null
        fertig && d.daten.einfuehrung.schreiben(einf.copy(abgeschlossen = true)).isSuccess &&
            d.nachweis.notieren("Einführung abgeschlossen").isSuccess
    }.also(gesamtlauf::nachAbschluss)

    // --- M4 Dl. 4: Wächter, Meldungen, Apps, Eingabe, Sicherheitsprotokoll ---

    private val lagen = Seitenlagen(d, app)

    override suspend fun waechterlage(): Waechterlage? =
        strang(null) { lagen.waechter().let { l -> l.copy(wlanOrt = l.wlanOrt?.let(wlananfrage::anwenden)) } }

    // --- F-WLAN-Standortrecht (1.1.11): „Netznamen prüfen“ ---

    /** Verschärfung: ohne PIN, nur mit dem vom Nutzer im Android-Dialog erteilten Recht (`Wlanortdienst`). */
    override suspend fun wlanNetznamenEinschalten(): Boolean = strang(false) { wlanort.einschalten() }

    /** Lockerung: nur mit frischer PIN im selben Vorgang (Invariante 1). */
    override suspend fun wlanNetznamenAusMitPin(pin: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.nachweis.mitPin(pin) { wlanort.ausschalten() } }

    override suspend fun wlanAuffrischen(): Boolean = strang(false) { wlanort.auffrischen() }

    /** Y-B5 (1.1.12): das Ergebnis der Standortrecht-Anfrage der WLAN-Seite – nur im Speicher dieses Prozesses. */
    override suspend fun wlanAnfrageMerken(ablehnung: Wlanablehnung?) = wlananfrage.merken(ablehnung)

    // --- F-WLAN-Hintergrund (1.1.14, Plan E-114): „Auch im Hintergrund prüfen“ ---

    /** Verschärfung: ohne PIN, nur mit dem vom Nutzer erteilten „Immer zulassen“ (`Wlanortdienst`). */
    override suspend fun wlanHintergrundEinschalten(): Boolean = strang(false) { wlanort.hintergrundEinschalten() }

    /** Lockerung: nur mit frischer PIN im selben Vorgang (Invariante 1). */
    override suspend fun wlanHintergrundAusMitPin(pin: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.nachweis.mitPin(pin) { wlanort.hintergrundAusschalten() } }

    /** Das Ergebnis der Anfrage „Immer zulassen“ – nur im Speicher dieses Prozesses (wie Y-B5). */
    override suspend fun wlanHintergrundAnfrageMerken(ablehnung: Wlanablehnung?) =
        wlananfrage.hintergrundMerken(ablehnung)

    private val wlananfrage = Wlananfragegedaechtnis()

    private val wlanort by lazy { Wlanortdienst(app, d) }

    override suspend fun gesamtlauf(): Int? =
        strang(null) { d.gesamtlauf("Jetzt prüfen").let { it.waechter.size + it.ablaeufe.size } }

    /** E-49: frische PIN im selben Vorgang (`Nachweisstelle.mitPin`), dann Grundlinie := Ist. */
    override suspend fun grundlinieUebernehmen(w: Waechter, pin: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.grundlinieUebernehmen(w, pin) }

    /** 16.10.2026: einen Eintrag (Installer-Herkunft je App) mit frischer PIN als bekannt bestätigen. */
    override suspend fun eintragBestaetigen(w: Waechter, schluessel: String, pin: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.eintragBestaetigen(w, schluessel, pin) }

    override suspend fun gelesen(): Set<Lesemarke> = strang(emptySet()) { d.daten.oberflaeche.gelesen() }

    override suspend fun gelesenSetzen(marken: Set<Lesemarke>): Boolean =
        strang(false) { d.daten.oberflaeche.gelesenSetzen(marken).isSuccess }

    /** B-6/I-3 (1.1.1): „Gelesen“ bzw. „Alle gelesen“ räumt die zugehörigen Mitteilungen aus der Leiste. */
    override suspend fun mitteilungenEntfernen(sachen: Set<String>?): Int = strang(0) { d.melder.entfernen(sachen) }

    override suspend fun appslage(): Appslage? = strang(null) { lagen.apps() }

    override suspend fun eingabelage(): Eingabelage? = strang(null) { lagen.eingabe() }

    override suspend fun sicherheitsprotokoll(): Sicherheitsprotokolllage? =
        strang(null) { lagen.sicherheitsprotokoll() }

    /** Offline-Marke dieses Boots (#39) in Minuten; `null` = online bzw. keine Marke. */
    private fun offlineMinuten(): Long? {
        val s = d.daten.netz.lesen()
        val seit = s.offlineSeitLaufMs ?: return null
        val lauf = d.uhr.laufMs()
        return if (s.boot == d.zustand.boot() && seit <= lauf) (lauf - seit) / MINUTE_MS else null
    }

    // --- M5 Dl. 4: Automatik ---

    override suspend fun automatikstand(): Automatikstand? = strang(null) {
        Automatikstand(
            soll = d.daten.soll.lesen().ids,
            werte = runCatching { d.daten.werte.lesen() }.getOrNull(),
            zubehoer = d.daten.zubehoer.lesen(),
            usbAbschaltbar = runCatching { d.zustand.usbAbschaltbar() }.getOrNull(),
            besitz = d.daten.besitz.lesen().getOrNull(),
            notfallGesetzt = d.daten.pin.lesen().getOrNull()?.let { it.notfall != null },
        )
    }

    /** Frische PIN, nur gültige Werte; geänderte Fristen/Uhrzeit/Schwellen planen ihre Termine neu (nie verschoben). */
    override suspend fun automatikMitPin(pin: CharArray, neu: Einstellwerte, basis: Einstellwerte?): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) {
            if (neu.mangel() != null) return@strang Pinantwort.NichtPruefbar
            d.nachweis.mitPin(pin) {
                val alt = d.daten.werte.lesen()
                // B-07: nur das geänderte Feld; ein mitgeänderter Anzeigetext bleibt im Protokoll sichtbar.
                val ziel = basis?.let { alt.mitAenderungen(it, neu) } ?: neu
                if (d.daten.werte.schreiben(ziel).isSuccess) {
                    d.nachweis.notieren(
                        "Automatik-Einstellungen geändert: ${Automatikwerte.unterschied(alt, ziel)}" +
                            alt.anzeigevermerk(ziel),
                    )
                    val plan = d.automatik.neuPlanen(Automatikwerte.neuZuPlanen(alt, ziel))
                    Log.i(TAKT, "Automatik-Einstellungen: $plan")
                }
            }
        }

    /** D1-3: nur AOA-Zubehör wird vertraut; frische PIN im selben Vorgang. */
    override suspend fun zubehoerVertrauen(pin: CharArray, schluessel: String): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) {
            val z = d.daten.zubehoer.lesen().firstOrNull { it.schluessel == schluessel }
                ?: return@strang Pinantwort.NichtPruefbar
            if (!z.istAoa) return@strang Pinantwort.NichtPruefbar
            d.nachweis.mitPin(pin) {
                if (d.daten.zubehoer.vertrauen(schluessel, true).getOrDefault(false)) {
                    d.nachweis.notieren("Zubehör vertraut: ${z.name}")
                }
            }
        }

    override suspend fun zubehoerEntfernen(schluessel: String): Boolean =
        strang(false) { d.daten.zubehoer.entfernen(schluessel).getOrDefault(false) }

    override suspend fun notfallMitPin(pin: CharArray, neu: CharArray, wiederholung: CharArray): Notfallantwort =
        strang(Notfallantwort(Pinantwort.NichtPruefbar, null)) {
            var setzung: NotfallSetzung? = null
            val a = d.nachweis.mitPin(pin) { setzung = d.nachweis.notfallSetzen(neu, wiederholung) }
            neu.fill('\u0000')
            wiederholung.fill('\u0000')
            Notfallantwort(a, setzung)
        }

    override suspend fun notfallEntfernen(pin: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.nachweis.mitPin(pin) { d.nachweis.notfallEntfernen() } }

    // --- M5 Dl. 4: Reaktionen ---

    // --- M6 Dl. 1: Kiosk ---

    override suspend fun kioskbild(): Kioskbild? = strang(null) {
        val s = d.daten.kiosk.lesen().getOrThrow()
        val f = runCatching { d.fakten.fakten() }.getOrNull()
        Kioskbild(
            deviceOwner = d.zustand.deviceOwner(),
            aktiv = s.aktiv,
            strenge = s.strenge,
            anlass = s.anlass,
            seitWandMs = s.seitWandMs,
            vorgabe = s.vorgabe,
            notrufBestaetigt = s.notrufBestaetigt(LockTask.androidVersion()),
            // Nur Erklärung (L2 mit den Fakten von jetzt); entscheidend urteilt der Pfad beim Start.
            vorschau = KioskStrenge.entries.associateWith { st ->
                f?.let {
                    val setzt = Kiosk.RESTRIKTIONEN - it.katalogAktiv
                    Pruefstelle.bewerten(Anfrage.KioskScharf(st, setzt, fremdApp = null, ueberKachel = false), it)
                }
            },
            lockTaskErlaubt = d.lockTask.lage().erlaubt,
        )
    }

    override suspend fun kioskVorgabeMitPin(pin: CharArray, strenge: KioskStrenge): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) {
            d.nachweis.mitPin(pin) {
                val s = d.daten.kiosk.lesen().getOrThrow()
                if (d.daten.kiosk.schreiben(s.copy(vorgabe = strenge)).isSuccess) {
                    // J-3 (1.1.2): Anzeigenamen statt der rohen Namen (Kiosk-Detailseite, beide Sprachen).
                    d.nachweis.notieren("Kiosk: Strenge der Kachel ${s.vorgabe.anzeigename} → ${strenge.anzeigename}")
                }
            }
        }

    /** L2C: nur mit frischer PIN; gilt nur unter der jetzigen Android-Hauptversion (Warden `NotrufBestaetigung`). */
    override suspend fun notrufMitPin(pin: CharArray, bestaetigt: Boolean): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) {
            d.nachweis.mitPin(pin) {
                val s = d.daten.kiosk.lesen().getOrThrow()
                val neu = if (bestaetigt) {
                    s.copy(notrufSdk = LockTask.androidVersion(), notrufWandMs = d.uhr.wandMs())
                } else {
                    s.copy(notrufSdk = null, notrufWandMs = null)
                }
                if (d.daten.kiosk.schreiben(neu).isSuccess) {
                    val text =
                        if (bestaetigt) "Notruf im Kiosk geprüft (L2C)" else "Notruf-Bestätigung zurückgenommen"
                    d.nachweis.notieren("Kiosk: $text")
                }
            }
        }

    override fun kioskZeigen() {
        runCatching { d.kiosk.zeigen() }.onFailure { Log.e(TAG, "Kiosk-Bildschirm: ${it.javaClass.simpleName}") }
    }

    override suspend fun reaktionsbelegung(): Belegung? = strang(null) { d.daten.reaktionen.lesen() }

    // --- M6 Dl. 3: Wochenbericht (#54) ---

    override suspend fun wochenberichte(): List<Berichtsform>? = strang(null) { d.bericht.berichte() }

    override suspend fun wochenberichtErstellen(): Berichtsform? = strang(null) { d.bericht.erstellen(vonHand = true) }

    // --- M6 Dl. 2: Export, ExportPruefen, E-38 ---

    override suspend fun exportbild(): Exportbild? = strang(null) {
        val s = d.daten.export.stand()
        val l = d.export.exportlage()
        Exportbild(
            letzterExportWandMs = s?.letzterExportWandMs,
            exporte = s?.exporte ?: 0,
            offeneZeilen = l.offeneZeilen,
            fuellstand = Exporterinnerung.fuellstand(l),
            grund = Exporterinnerung.grund(l),
            hinweis = Exporterinnerung.hinweis(l),
            schluesselFehlt = d.export.schluesselFehlt(),
            archive = d.daten.protokollDatei.archive().map { Archivzeile(it.name, it.length()) },
            kette = runCatching { d.daten.protokoll.pruefen() }.getOrNull(),
            ausweg = d.export.letzterAusweg?.toString(),
            schluesselId = d.daten.schluesselId(),
        )
    }

    /** Nur lesen (E-7): die Datei wird geprüft, nichts übernommen. */
    override suspend fun exportPruefen(quelle: Uri): Exportbefund? =
        // SA-08 (1.1.16): die gewählte Datei zuerst außerhalb des Strangs kopieren (Frist, Obergrenze), dann prüfen.
        // Fehlertestlauf 12.11.2026: Obergrenze der ZIP-Datei mit Spielraum über der entpackten Grenze des Exportlesers
        // (Kopfzeilen und Verzeichnis eines STORED-ZIP) – sonst würde eine zulässige Datei abgeschnitten.
        Dateieingang.kopie(eingang, "export-", Exportleser.HOECHST_BYTES + ZIP_SPIELRAUM, {
            app.contentResolver.openInputStream(quelle)
        }).let { kopie ->
            strang(null) {
                try {
                    d.export.pruefen { kopie?.datei?.inputStream() }
                } finally {
                    kopie?.datei?.delete()
                }
            }
        }

    override suspend fun schluesselNeuMitPin(pin: CharArray, wort: String): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.export.schluesselNeu(pin, wort) }

    // --- Update (M7, #63) ---

    override suspend fun updatebild(): Updatebild? = strang(null) { d.update.bild() }

    override suspend fun updatePruefen(quelle: Uri): Updatepruefung? =
        // SA-08 (1.1.16): wie exportPruefen – ein hängender Dateianbieter hält den Strang (alle Wächter) nicht mehr an.
        // Fehlertestlauf 12.11.2026: die Ablage übernimmt die lokale Kopie (Umbenennen), statt sie ein zweites Mal zu
        // kopieren – bis zu 100 MiB nicht doppelt auf /data und nicht noch einmal auf dem Strang.
        Dateieingang.kopie(eingang, "update-", Updateregeln.MAX_GROESSE, {
            app.contentResolver.openInputStream(quelle)
        }).let { kopie -> strang(null) { d.update.pruefenDatei(kopie) } }

    /** SA-08: private Zwischenablage der gewählten Dateien (nie gesichert, nach jeder Prüfung leer). */
    private val eingang: File get() = File(app.noBackupFilesDir, "eingang")

    override suspend fun updateInstallierenMitPin(pin: CharArray): Pinantwort =
        strang<Pinantwort>(Pinantwort.NichtPruefbar) { d.update.installierenMitPin(pin) }

    override suspend fun updateVerwerfen() = strang(Unit) { d.update.verwerfen() }

    // --- Info (M7, #59/#60, Backup, #62) ---

    override suspend fun betriebsbild(): Betriebsbild? = strang(null) { d.betrieb.bild() }

    // --- Auswerter: Netzverkehr und Entsperr-Chronik ---

    override suspend fun netzverkehr(): Netzverkehrlage? = strang(null) { d.netz.verkehr.lage() }

    /** Grundlinie nur mit frischer PIN im selben Vorgang (sie bestimmt, was künftig als „neu“ gilt). */
    override suspend fun netzGrundlinieMitPin(pin: CharArray): Pinantwort = strang(Pinantwort.NichtPruefbar) {
        d.nachweis.mitPin(pin) {
            d.netz.verkehr.grundlinieSetzen("PIN").onFailure { Log.w(TAG, "Grundlinie: ${it.javaClass.simpleName}") }
        }
    }

    /** „Domains aufzeichnen“ nur mit frischer PIN (an: mehr Daten über dich; aus: weniger Sicht). */
    override suspend fun netzAufzeichnenMitPin(pin: CharArray, an: Boolean): Pinantwort =
        strang(Pinantwort.NichtPruefbar) {
            d.nachweis.mitPin(pin) {
                d.netz.verkehr.aufzeichnenSetzen(an).onFailure { Log.w(TAG, "Aufzeichnen: ${it.javaClass.simpleName}") }
            }
        }

    override suspend fun entsperrlage(): Entsperrlage? = strang(null) { d.entsperrchronik.lage() }

    // --- Leihnutzer (ephemerer Nebennutzer) ---

    override suspend fun leihnutzerlage(): Nutzerlage = strang(Leihnutzerstart.UNLESBAR) { d.leihnutzer.lage() }

    /** Frische PIN im selben Vorgang (`Nachweisstelle.mitPin`), dann Anlegen/Wechseln (`kern/nutzer`). */
    override suspend fun leihnutzerMitPin(pin: CharArray, name: String): Leihnutzerantwort =
        strang(Leihnutzerantwort(Pinantwort.NichtPruefbar, null)) {
            val (a, e) = d.leihnutzer.startenMitPin(pin, name)
            Leihnutzerantwort(a, e)
        }

    private companion object {
        /** Fehlertestlauf 12.11.2026: Spielraum der ZIP-Datei über [Exportleser.HOECHST_BYTES] (entpackt) – 1 MiB. */
        private const val ZIP_SPIELRAUM: Long = 1L * 1024 * 1024

        const val TAG = "Vigil"
        const val TAKT = "VigilTakt"
        const val MINUTE_MS = 60_000L

        const val GOOGLE_KONTO = "com.google"

        /** Grundlinien-Schlüssel des Displaysperre-Wächters für „keine Sperre“ (`DisplaysperreBewerter`). */
        const val KEINE_SPERRE = "sicher=false"
        val LAGE_UNLESBAR = Lage(
            deviceOwner = true,
            einfuehrungOffen = true,
            stufe = null,
            offen = null,
            letzterExportWandMs = null,
            protokoll = null,
        )
        val CODES_UNPRUEFBAR = Codeserneuerung(Pinantwort.NichtPruefbar, null)
        val EINSTELLUNGEN_UNLESBAR = Einstellungslage(
            hinweise = true,
            biometrieMoeglich = false,
            biometrieAn = false,
            codesUebrig = null,
            werte = null,
            soll = emptySet(),
            letzterExportWandMs = null,
            version = "?",
            commit = "?",
        )
        val LAGE_EINF_UNLESBAR = Einfuehrungslage(
            pinGesetzt = false,
            codesVorhanden = false,
            codesNotiert = false,
            exportiert = false,
            stufe = null,
            abgeschlossen = false,
            codesUebrig = 0,
            biometrieMoeglich = false,
            biometrieAn = false,
        )
    }
}

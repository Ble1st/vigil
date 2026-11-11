package de.ble1st.vigil.daten

import android.content.Context
import de.ble1st.vigil.daten.export.Exporteur
import de.ble1st.vigil.daten.export.Schluesselbeleg
import de.ble1st.vigil.daten.protokoll.DatenProtokoll
import de.ble1st.vigil.daten.protokoll.DatenStart
import de.ble1st.vigil.daten.protokoll.JsonlProtokollDatei
import de.ble1st.vigil.daten.protokoll.Schluesselausweg
import de.ble1st.vigil.daten.schluessel.Attestierungspruefung
import de.ble1st.vigil.daten.schluessel.BiometrieSchluessel
import de.ble1st.vigil.daten.schluessel.Bootattestierung
import de.ble1st.vigil.daten.schluessel.KanarienSchluessel
import de.ble1st.vigil.daten.schluessel.KeystorePfeffer
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.daten.schluessel.Schluesselquelle
import de.ble1st.vigil.daten.schluessel.SicherZufall
import de.ble1st.vigil.daten.speicher.AppSpeicher
import de.ble1st.vigil.daten.speicher.BerichtSpeicher
import de.ble1st.vigil.daten.speicher.Besitzlisten
import de.ble1st.vigil.daten.speicher.Betriebsspeicher
import de.ble1st.vigil.daten.speicher.Bootgrundlinienspeicher
import de.ble1st.vigil.daten.speicher.Bootspur
import de.ble1st.vigil.daten.speicher.BremseSpeicher
import de.ble1st.vigil.daten.speicher.Checklistenspeicher
import de.ble1st.vigil.daten.speicher.DateiNeustartMerker
import de.ble1st.vigil.daten.speicher.DateiReaktionsSpeicher
import de.ble1st.vigil.daten.speicher.DateiSollSpeicher
import de.ble1st.vigil.daten.speicher.EinfuehrungSpeicher
import de.ble1st.vigil.daten.speicher.EntsperrSpeicher
import de.ble1st.vigil.daten.speicher.ExportSpeicher
import de.ble1st.vigil.daten.speicher.FehlversuchSpeicher
import de.ble1st.vigil.daten.speicher.FlutschutzSpeicher
import de.ble1st.vigil.daten.speicher.Fristspeicher
import de.ble1st.vigil.daten.speicher.GesundheitSpeicher
import de.ble1st.vigil.daten.speicher.GrundlinienSpeicher
import de.ble1st.vigil.daten.speicher.Hochwassermarke
import de.ble1st.vigil.daten.speicher.KioskSpeicher
import de.ble1st.vigil.daten.speicher.Merkerliste
import de.ble1st.vigil.daten.speicher.NetzSpeicher
import de.ble1st.vigil.daten.speicher.NetzprotokollSpeicher
import de.ble1st.vigil.daten.speicher.NetzverkehrSpeicher
import de.ble1st.vigil.daten.speicher.NotfallSpeicher
import de.ble1st.vigil.daten.speicher.OberflaechenSpeicher
import de.ble1st.vigil.daten.speicher.PinSpeicher
import de.ble1st.vigil.daten.speicher.Pruefsalzspeicher
import de.ble1st.vigil.daten.speicher.SicherheitsprotokollSpeicher
import de.ble1st.vigil.daten.speicher.SperrverlaufSpeicher
import de.ble1st.vigil.daten.speicher.Terminspeicher
import de.ble1st.vigil.daten.speicher.VorNeustartProtokoll
import de.ble1st.vigil.daten.speicher.WerteSpeicher
import de.ble1st.vigil.daten.speicher.Zubehoerliste
import de.ble1st.vigil.daten.update.Updatemarken
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Neubeginn
import java.io.File

/**
 * Ablageorte (Plan §2.7): [ce] = Credential-Encrypted-Speicher (`filesDir`, erst nach dem ersten Entsperren
 * lesbar) für alles außer dem Boot-Merker; [de] = Device-Protected-Speicher für den Neustart-Merker.
 */
data class DatenOrte(val ce: File, val de: File) {
    val protokoll: File get() = File(ce, "protokoll")
    val zustand: File get() = File(ce, "zustand")
    val sicherheit: File get() = File(ce, "sicherheit")
    val waechter: File get() = File(ce, "waechter")

    /**
     * #46–#48: der Kiosk-Zustand (CE, wie alle Zustände). **V-B1 (1.1.9):** auch der schnelle Lesepfad der
     * Kiosk-Fläche (`:app/Kiosklesefaden`, eigener Faden, nie der Strang) liest diese eine Datei – nur lesend.
     */
    val kiosk: File get() = File(zustand, "kiosk.json")

    companion object {
        fun aus(context: Context): DatenOrte =
            DatenOrte(context.filesDir, context.createDeviceProtectedStorageContext().filesDir)
    }
}

/**
 * Alle Speicher von `:daten` an einer Stelle gebaut (verdrahtet in `:app/Dienste`, M2 Dl. 2). Je Prozess
 * genau **eine** Instanz: Die Dateien sind über ihre Objekte synchronisiert, nicht über Prozesse.
 *
 * @param boot Neustartzähler (`Settings.Global.BOOT_COUNT`, −1 = unbekannt; liest `:geraet/AndroidGeraetezustand`).
 */
class Daten(orte: DatenOrte, quelle: Schluesselquelle, uhr: Uhr, boot: () -> Long) {
    val protokollDatei: JsonlProtokollDatei = JsonlProtokollDatei(orte.protokoll)

    /** `vigil_protokoll_sig` (E-45, ECDSA statt HMAC): erzeugen nur bei leerer Protokolldatei (nach dem Ausweg). */
    val protokollSchluessel: KeystoreProtokollSchluessel = KeystoreProtokollSchluessel(quelle) { protokollDatei.leer() }
    val protokoll: DatenProtokoll = DatenProtokoll(
        protokollDatei,
        protokollSchluessel,
        uhr,
        // „Protokoll löschen“ (E-108) entfernt auch das Netzprotokoll (Paketnamen, Ziele, Zeitpunkte) und die daraus
        // abgeleitete Auswertung „Netzverkehr“ (Domains je App, F-Netzprotokoll-Auswertung: Zähler, Etiketten,
        // Vertrauen) samt Sperrverlauf. Feature-Test 4 (1.1.4): der Löschvermerk nennt die, die Daten hatten.
        beimLoeschen = {
            val hatten = listOfNotNull(
                Neubeginn.NETZPROTOKOLL.takeIf { netzprotokoll.bytes() > 0 },
                Neubeginn.NETZVERKEHR.takeIf { netzverkehr.bytes() > 0 },
                Neubeginn.SPERRVERLAUF.takeIf { sperrverlauf.bytes() > 0 },
            )
            netzprotokoll.loeschen().mapCatching { netzverkehr.loeschen().getOrThrow() }
                .mapCatching { sperrverlauf.loeschen().getOrThrow() }
                .map { hatten }
        },
    )
    val start: DatenStart = DatenStart(protokoll, uhr)

    /**
     * E-38/E-45: Ausweg bei verlorenem oder veraltetem Protokollschlüssel (nur nach PIN und
     * Bestätigungswort, `:app/Exportdienst`). Löscht den alten HMAC-Schlüssel (vor E-45) **und** einen etwaigen
     * Signaturschlüssel – die neue Kette beginnt mit einem frischen Paar.
     */
    val ausweg: Schluesselausweg =
        Schluesselausweg(
            protokoll,
            {
                quelle.loeschen(KeystoreProtokollSchluessel.ALIAS_ALT)
                quelle.loeschen(KeystoreProtokollSchluessel.ALIAS)
            },
            uhr,
        )

    val soll: DateiSollSpeicher = DateiSollSpeicher(File(orte.zustand, "soll.json"))
    val reaktionen: DateiReaktionsSpeicher = DateiReaktionsSpeicher(File(orte.zustand, "reaktionen.json"))
    val besitz: Besitzlisten = Besitzlisten(File(orte.zustand, "besitz.json"))
    val geraetemerker: Merkerliste = Merkerliste(File(orte.zustand, "geraetemerker.json"))
    val einfuehrung: EinfuehrungSpeicher = EinfuehrungSpeicher(File(orte.zustand, "einfuehrung.json"))
    val export: ExportSpeicher = ExportSpeicher(File(orte.zustand, "export.json"))
    val exporteur: Exporteur = Exporteur(protokollDatei, protokollSchluessel) { Schluesselbeleg.datei(quelle) }

    /**
     * **SA-03 (1.1.16):** die ID des Protokollschlüssels (SHA-256 über den DER-`SubjectPublicKeyInfo`, wie `id` in
     * `schluessel.json`) für die Seite „Export“ – am PC bindet `--geraeteschluessel <ID>` einen Export an dieses
     * Gerät. `null` = kein öffentlicher Schlüssel lesbar. Wirft nie.
     */
    fun schluesselId(): String? = runCatching {
        idQuelle.oeffentlich(KeystoreProtokollSchluessel.ALIAS)?.let { Attestierungspruefung.wurzelSha256(it) }
    }.getOrNull()

    private val idQuelle: Schluesselquelle = quelle
    val werte: WerteSpeicher = WerteSpeicher(File(orte.zustand, "werte.json"))
    val oberflaeche: OberflaechenSpeicher = OberflaechenSpeicher(File(orte.zustand, "oberflaeche.json"))
    val apps: AppSpeicher = AppSpeicher(File(orte.zustand, "apps.json"))
    val termine: Terminspeicher = Terminspeicher(File(orte.zustand, "termine.json"))

    /** F1: Merker der befristeten Lockerungen (nur IDs und Zeiten). */
    val fristen: Fristspeicher = Fristspeicher(File(orte.zustand, "fristen.json"))
    val zubehoer: Zubehoerliste = Zubehoerliste(File(orte.zustand, "zubehoer.json"))

    /** N20: Checkliste „Gerät prüfen“ (nur Ja/Nein + Zeitstempel). */
    val checkliste: Checklistenspeicher = Checklistenspeicher(File(orte.zustand, "checkliste.json"))

    /** #46–#48: Vigil-Kiosk (aktiv, Strenge, Notruf-Bestätigung L2C, Wachhund-Marken; M6). */
    val kiosk: KioskSpeicher = KioskSpeicher(orte.kiosk)

    /** #54: die letzten 8 Wochenberichte (M6 Dl. 3). */
    val berichte: BerichtSpeicher = BerichtSpeicher(File(orte.zustand, "berichte.json"))

    /** M7: Selbstupdate-Marken (#63) und Betriebsmarken (Prozessenden #60, Selbstprüfung #59). */
    val updatemarken: Updatemarken = Updatemarken(File(orte.zustand, "update.json"))
    val betrieb: Betriebsspeicher = Betriebsspeicher(File(orte.zustand, "betrieb.json"))

    /** #38/#39/#41: SIM-Grundlinie und -Frist, Offline-Marke, Funk-Leerlauf (M5 Dl. 3). */
    val netz: NetzSpeicher = NetzSpeicher(File(orte.zustand, "netz.json"))

    val pin: PinSpeicher = PinSpeicher(File(orte.sicherheit, "pin.json"))
    val pfeffer: KeystorePfeffer = KeystorePfeffer(quelle) { pin.leer() }
    val bremse: BremseSpeicher = BremseSpeicher(File(orte.sicherheit, "bremse.json"))

    /** E-83: Notfall-Sperre bis zum Neustart (`BOOT_COUNT` des Auslösens). */
    val notfall: NotfallSpeicher = NotfallSpeicher(File(orte.sicherheit, "notfall.json"))
    val zufall: SicherZufall = SicherZufall()

    /** B-02: gerätelokaler Schlüssel der Prüfwerte (HMAC) – `:app/Dienste` reicht ihn an `:kern` `Pruefsalz`. */
    val pruefsalz: Pruefsalzspeicher = Pruefsalzspeicher(File(orte.zustand, "pruefsalz.json"), zufall)
    val biometrie: BiometrieSchluessel = BiometrieSchluessel()

    val ereignisstand: FlutschutzSpeicher = FlutschutzSpeicher(File(orte.waechter, "ereignisstand.json"), boot)
    val uhrmarke: Hochwassermarke = Hochwassermarke(File(orte.waechter, "uhr.json"))
    val gesundheit: GesundheitSpeicher = GesundheitSpeicher(File(orte.waechter, "gesundheit.json"))
    val bootspur: Bootspur = Bootspur(File(orte.waechter, "bootspur.json"))
    val fehlversuche: FehlversuchSpeicher = FehlversuchSpeicher(File(orte.waechter, "fehlversuche.json"))

    /** #34: Kanarienschlüssel `vigil_kanarie` (getrennt vom Nachweis-Schlüssel [biometrie]). */
    val kanarie: KanarienSchluessel = KanarienSchluessel()
    val vorNeustart: VorNeustartProtokoll = VorNeustartProtokoll(File(orte.waechter, "sicherheit_vor_neustart.json"))
    val grundlinien: GrundlinienSpeicher = GrundlinienSpeicher(File(orte.waechter, "grundlinien.json"))

    /** N12 Boot-Integrität: TOFU-Grundlinie (eigene Datei, nicht im Backup, nicht im Export). */
    val bootgrundlinie: Bootgrundlinienspeicher = Bootgrundlinienspeicher(File(orte.waechter, "bootgrundlinie.json"))

    /** N12: frische Key-Attestierung je Messung (kurzlebiger Schlüssel `vigil_boot_attest`). */
    val bootattestierung: Bootattestierung = Bootattestierung(zufall)
    val sicherheitsprotokoll: SicherheitsprotokollSpeicher =
        SicherheitsprotokollSpeicher(File(orte.waechter, "sicherheitsprotokoll.json"))

    /** #58 Netzprotokoll (E-14, Experte): Metadaten ≤ 7 Tage, keine Nutzdaten. */
    val netzprotokoll: NetzprotokollSpeicher = NetzprotokollSpeicher(File(orte.waechter, "netzprotokoll.jsonl"))

    val neustart: DateiNeustartMerker = DateiNeustartMerker(File(orte.de, "neustart.json"))

    // --- Auswerter (Netzverkehr, Entsperr-Chronik) ---

    /** Auswerter „Netzverkehr“: Domains je App aus dem Netzprotokoll, ≤ 30 Tage, verlässt das Gerät nie. */
    val netzverkehr: NetzverkehrSpeicher = NetzverkehrSpeicher(File(orte.waechter, "netzverkehr.json"))

    /**
     * F-Netzprotokoll-Auswertung (1.1.0): Sperrverlauf (gesperrt/entsperrt mit Wanduhr), ≤ 48 h, nur bei wirksamer
     * Auswertung, verlässt das Gerät nie.
     */
    val sperrverlauf: SperrverlaufSpeicher = SperrverlaufSpeicher(File(orte.waechter, "sperrverlauf.json"))

    /** Entsperr-Chronik aus dem Sicherheitsprotokoll (Keyguard-Tags), ≤ 30 Tage, ≤ 3 000 Einträge. */
    val entsperrungen: EntsperrSpeicher = EntsperrSpeicher(File(orte.waechter, "entsperrungen.json"))
}

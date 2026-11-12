package de.ble1st.vigil

import android.content.Context
import android.util.Log
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.geraet.Betriebslage
import de.ble1st.vigil.geraet.ErweiterterSchutzStand
import de.ble1st.vigil.kern.betrieb.ErweiterterSchutz
import de.ble1st.vigil.kern.betrieb.Integritaet
import de.ble1st.vigil.kern.betrieb.Integritaetsergebnis
import de.ble1st.vigil.kern.betrieb.Integritaetsfakten
import de.ble1st.vigil.kern.betrieb.Prozessenden
import de.ble1st.vigil.kern.betrieb.Signaturstatus
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.ui.einstellungen.Betriebsbild
import de.ble1st.vigil.ui.einstellungen.Speichertagging
import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import de.ble1st.vigil.waechter.MteLeser

/**
 * **Betriebsreife im Start-Ablauf** (M7): Signatur-Selbstprüfung #59 (E-98), Absturz-Erfassung #60 und Backup-Status;
 * dazu die Betriebslage der Seite `Info`. Läuft im Start-Ablauf **auf dem Strang** (nie auf dem Hauptfaden); jeder
 * Teil einzeln abgesichert.
 */
class Betriebsdienst(private val d: Dienste, app: Context) {
    private val lage = Betriebslage(app)
    private val quelle = AndroidSchluesselquelle(app)

    /** Letztes Ergebnis der Selbstprüfung dieses Prozesses (Startseite, Info). */
    @Volatile
    var integritaet: Integritaetsergebnis? = null
        private set

    /**
     * Erweiterter Schutz (Android 16, nur lesen): einmal gelesen beim Start, danach folgt der System-Callback (nur der
     * Zustand im Speicher und eine Logzeile – keine Protokollzeile, keine neue Ereignisart).
     */
    @Volatile
    private var schutz: ErweiterterSchutzStand? = null

    /**
     * Start-Ablauf: Zusammenfassung setzen, Selbstprüfung, Prozessenden, Backup-Status, Erweiterter Schutz. [vorab]
     * steht vorn (SA-11: das Ergebnis der Bereinigung verwaister Update-Sessions, vor allem anderen ausgewertet).
     */
    fun beimStart(vorab: String? = null): List<String> = listOfNotNull(vorab) + listOf(
        runCatching { "Prozess-Zusammenfassung: ${lage.zusammenfassungSetzen(BuildConfig.VERSION_CODE.toLong())}" },
        runCatching { integritaetPruefen().text },
        runCatching { prozessendenErfassen() },
        runCatching { "Backup-Dienst: ${backupText(d.zugriff.backupDienst())}" },
        runCatching { "Erweiterter Schutz: ${erweiterterSchutz().text}" },
    ).map { r -> r.getOrElse { "Ausfall (${it.javaClass.simpleName})" } }

    /** Aktueller Zustand des Erweiterten Schutzes; legt beim ersten Aufruf die Beobachtung an. */
    fun erweiterterSchutz(): ErweiterterSchutz {
        val s = schutz ?: synchronized(this) {
            schutz ?: ErweiterterSchutzStand(d.zugriff.erweiterterSchutz) { alt, neu ->
                Log.i(TAG, "Erweiterter Schutz: ${alt.text} → ${neu.text}")
            }.also { schutz = it }
        }
        return s.aktuell
    }

    /** #59: Selbstprüfung, Zeile ZUSTAND bei neuem Befund, GEFAHR/WARNUNG-Mitteilung einmal je Befund. */
    fun integritaetPruefen(): Integritaetsergebnis {
        val e = Integritaet.pruefen(fakten())
        integritaet = e
        // Zustandszeile einmal je Ergebnis (nicht bei jedem Prozessstart); Mitteilung nur bei einem Befund.
        val merkmal = "${e.signatur}|${e.merkmal}"
        val gemeldet = d.daten.betrieb.lesen().getOrNull()?.integritaetGemeldet
        if (merkmal != gemeldet) {
            befund("Selbstprüfung: ${e.text}")
            e.stufe?.let { stufe ->
                d.melder.mitteilen(Mitteilung(stufe, "integritaet", TITEL_INTEGRITAET, e.text, ziel = Meldeziel.INFO))
            }
            d.daten.betrieb.aendern { it.copy(integritaetGemeldet = merkmal) }
        }
        Log.i(TAG, "Selbstprüfung: ${e.signatur} ${e.text}")
        return e
    }

    /**
     * Hinterlegter Release-Fingerabdruck (E-98) – **die einzige Stelle**, die `BuildConfig.RELEASE_FINGERPRINT`
     * liest (Konsist M7); Verbraucher z. B. `Updatedienst` für die Lineage-Prüfung (E-103).
     */
    fun releaseFingerabdruck(): String = BuildConfig.RELEASE_FINGERPRINT

    fun fakten(): Integritaetsfakten = Integritaetsfakten(
        releaseBuild = BuildConfig.BUILD_TYPE == RELEASE,
        debuggable = lage.debuggable(),
        debugger = lage.debugger(),
        eigeneSigner = runCatching { d.installierer.installiert()?.zertifikate }.getOrNull(),
        erwartet = BuildConfig.RELEASE_FINGERPRINT,
    )

    /**
     * #60: neue auffällige Prozessenden seit der Marke – je Ende eine Zeile ZUSTAND (ohne Stacktrace), Absturz/ANR ⇒
     * Mitteilung WARNUNG höchstens einmal je 24 h. Die Marke rückt erst **nach** den Zeilen vor.
     */
    fun prozessendenErfassen(): String {
        val enden = lage.prozessenden() ?: return "Prozessenden nicht lesbar"
        val stand = d.daten.betrieb.lesen().getOrThrow()
        val jetzt = d.uhr.wandMs()
        val a = Prozessenden.auswerten(enden, stand.exitMarke, stand.letzteAbsturzMitteilung, jetzt)
        if (a.ausgelassen > 0) befund("${a.ausgelassen} ältere auffällige Prozessenden nicht einzeln protokolliert")
        val texte = a.meldungen.map { it.text(zeit(it.ende.zeitMs)) }
        texte.forEach(::befund)
        if (a.melden) {
            val letzte = a.meldungen.last { it.art.absturz }
            d.melder.mitteilen(
                Mitteilung(Meldestufe.WARNUNG, "prozessende", TITEL_ENDE, letzte.text(zeit(letzte.ende.zeitMs)),
                    ziel = Meldeziel.INFO),
            )
        }
        d.daten.betrieb.aendern { f ->
            f.copy(
                exitMarke = a.neueMarke ?: f.exitMarke,
                letzteAbsturzMitteilung = if (a.melden) jetzt else f.letzteAbsturzMitteilung,
                enden = f.enden + texte,
            )
        }.getOrThrow()
        return "Prozessenden: ${a.meldungen.size} neu, Mitteilung ${if (a.melden) "ja" else "nein"}"
    }

    /** Die rohen Prozessenden des Systems (Debug, Info); `null` = nicht lesbar. */
    fun enden(): List<de.ble1st.vigil.kern.betrieb.Prozessende>? = lage.prozessenden()

    /** Seite `Info`. */
    fun bild(): Betriebsbild {
        val e = integritaet ?: runCatching { Integritaet.pruefen(fakten()) }.getOrNull()
        return Betriebsbild(
            signatur = e?.signatur ?: Signaturstatus.UNLESBAR,
            integritaet = e?.befunde?.map { "${it.stufe.name}: ${it.text}" }.orEmpty(),
            fingerabdruckKurz = e?.eigenerKurz ?: "–",
            releaseKurz = Integritaet.normalisieren(BuildConfig.RELEASE_FINGERPRINT)?.let(Integritaet::kurz),
            backup = runCatching { d.zugriff.backupDienst() }.getOrNull(),
            keystoreStufe = runCatching { quelle.stufe(KeystoreProtokollSchluessel.ALIAS) }.getOrNull(),
            // V-02: gespeicherter Attestierungszustand (Attestierungsablage) – die Anzeige leitet nicht mehr
            // nur aus der Stufe ab, sonst täuscht TEE ohne Kette (z. B. Core-M6, HMAC) „attestiert“ vor.
            attestierung = runCatching { quelle.attestierungszustand(KeystoreProtokollSchluessel.ALIAS) }.getOrNull(),
            selbstschutz = runCatching { d.zugriff.selbstschutzTeile() }.getOrNull(),
            selbstschutzImSoll = runCatching { SELBSTSCHUTZ in d.daten.soll.lesen().ids }.getOrDefault(false),
            prozessenden = d.daten.betrieb.lesen().getOrNull()?.enden?.reversed().orEmpty(),
            erweiterterSchutz = runCatching { erweiterterSchutz() }.getOrDefault(ErweiterterSchutz.UNLESBAR),
            mte = runCatching { Speichertagging.valueOf(MteLeser().lesen().name) }
                .getOrDefault(Speichertagging.UNLESBAR),
        )
    }

    /** Startseite (E-98): Lage „Fremde Signatur“. */
    fun fremdeSignatur(): Boolean = integritaet?.signatur == Signaturstatus.FREMD

    private fun befund(text: String) {
        d.ereignisse.befund(Waechterbefund(QUELLE, Befundart.ZUSTAND, text, d.uhr.wandMs(), d.uhr.laufMs()))
    }

    private fun zeit(ms: Long): String =
        Zeitformat.datumZeit(ms)

    companion object {
        const val TITEL_INTEGRITAET: String = "Vigil-Selbstprüfung"
        const val TITEL_ENDE: String = "Vigil wurde unerwartet beendet"
        private const val QUELLE = "Betrieb"
        private const val RELEASE = "release"
        private const val TAG = "VigilBetrieb"
        private val SELBSTSCHUTZ = KatalogId("self_protection")

        fun backupText(an: Boolean?): String = when (an) {
            false -> "aus – gut"
            true -> "an – prüfen"
            null -> "nicht lesbar"
        }
    }
}

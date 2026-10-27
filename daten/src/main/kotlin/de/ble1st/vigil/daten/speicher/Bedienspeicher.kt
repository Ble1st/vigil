package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.bericht.Erinnerungsstand
import de.ble1st.vigil.kern.modell.Anzeigetexte
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.modell.Updatefenster
import de.ble1st.vigil.kern.protokoll.Lesemarke
import kotlinx.serialization.Serializable
import java.io.File

/**
 * Fortschritt der Einführung (M3), soweit er sich nicht aus PIN-, Export- und Soll-Speicher ergibt:
 *
 * @property codesNotiert der Nutzer hat bestätigt, die angezeigten Wiederherstellungscodes notiert zu haben (bis
 *   dahin darf die Einführung sie ersetzen – die Klartexte gibt es nur einmal).
 * @property abgeschlossen der letzte Schritt ist bestätigt.
 */
data class Einfuehrungsstand(val codesNotiert: Boolean = false, val abgeschlossen: Boolean = false)

/**
 * `zustand/einfuehrung.json`. Fehlt die Datei, ist nichts erledigt; eine **unlesbare** Datei wirft – der Aufrufer
 * zeigt dann die Einführung als offen (fail-closed: nie „fertig“ geraten).
 */
class EinfuehrungSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    fun lesen(): Einfuehrungsstand = speicher.lesen()?.let { Einfuehrungsstand(it.codesNotiert, it.abgeschlossen) }
        ?: Einfuehrungsstand()

    fun schreiben(stand: Einfuehrungsstand): Result<Unit> =
        speicher.schreiben(Form(stand.codesNotiert, stand.abgeschlossen))

    @Serializable
    internal data class Form(val codesNotiert: Boolean = false, val abgeschlossen: Boolean = false)
}

/**
 * `zustand/export.json`: Wanduhr des letzten erfolgreichen Exports (E-46; Fakt `letzterExportWandMs` für L1-Trio
 * und die Einführung, E-27). Fehlt die Datei = nie exportiert (`null`); unlesbar ⇒ ebenfalls `null` (der ältere,
 * strengere Wert – L1 verlangt dann einen neuen Export). **M6 Dl. 2:** dazu der Export-Zähler, die letzte
 * exportierte Laufnummer (Füllstand der Erinnerung #55) und der Stand der Erinnerung (einmal je Fälligkeit).
 */
class ExportSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    fun letzterExportWandMs(): Long? = runCatching { speicher.lesen()?.letzterExportWandMs }.getOrNull()

    /** Ganzer Stand; unlesbar ⇒ `null`. */
    fun stand(): Exportstand? = runCatching { speicher.lesen() ?: Form() }.getOrNull()?.let {
        Exportstand(it.letzterExportWandMs, it.exporte, it.bisN, Erinnerungsstand(it.erinnertFuer, it.erinnertWandMs))
    }

    /** Erfolgreicher Export um [wandMs] bis Laufnummer [bisN]; zählt mit. */
    fun merken(wandMs: Long, bisN: Long? = null): Result<Unit> = runCatching {
        val alt = runCatching { speicher.lesen() }.getOrNull() ?: Form()
        speicher.schreiben(alt.copy(letzterExportWandMs = wandMs, exporte = alt.exporte + 1, bisN = bisN)).getOrThrow()
    }

    /** E-38: die neue Kette beginnt bei Laufnummer 1 – „offene Zeilen“ zählen ab dort. */
    fun kettenNeuanfang(): Result<Unit> = runCatching {
        val alt = speicher.lesen() ?: Form()
        speicher.schreiben(alt.copy(bisN = 0L)).getOrThrow()
    }

    fun erinnert(s: Erinnerungsstand): Result<Unit> = runCatching {
        val alt = speicher.lesen() ?: Form()
        speicher.schreiben(alt.copy(erinnertFuer = s.faelligkeit, erinnertWandMs = s.erinnertWandMs)).getOrThrow()
    }

    @Serializable
    internal data class Form(
        val letzterExportWandMs: Long? = null,
        val exporte: Int = 0,
        val bisN: Long? = null,
        val erinnertFuer: String? = null,
        val erinnertWandMs: Long? = null,
    )
}

/** Stand der Exporte (M6 Dl. 2): letzter Export, Zähler, letzte exportierte Laufnummer, Erinnerung. */
data class Exportstand(
    val letzterExportWandMs: Long?,
    val exporte: Int,
    val bisN: Long?,
    val erinnerung: Erinnerungsstand,
)

/**
 * `zustand/werte.json`: die Maßnahmenwerte (E-43, [Einstellwerte]). Fehlt die Datei, gelten die Vorgaben; eine
 * **unlesbare** Datei wirft – die Maßnahmen lesen dann `null` (nicht lesbar), nie still die Vorgabe. Je Prozess
 * eine Instanz; der letzte gelesene oder geschriebene Wert wird gehalten (die Tabelle liest je Rücklesen).
 *
 * **B-01:** Die zwei Anzeigetexte (Organisationsname, Sperrbildschirm-Text) sind kosmetisch und werden beim Lesen
 * **tolerant** behandelt: Ein ungültiger Text (nach einer verschärften Regel, durch Dateischaden) wird bereinigt und,
 * wenn er danach immer noch ungültig ist, durch „leer“ (Systemstandard) ersetzt – er macht die Datei mit den
 * Sicherheitswerten (Fehlversuchs-Schwelle, Komplexität, DNS-Host …) nicht unlesbar. [anzeigeVerworfen] macht das
 * sichtbar (Zustandsanzeige auf der Seite „Anzeige auf dem Sperrbildschirm“). Die Sicherheitswerte bleiben
 * fail-closed.
 */
class WerteSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Volatile
    private var zuletzt: Einstellwerte? = null

    /** B-01: Beim letzten Lesen aus der Datei musste mindestens ein Anzeigetext durch „leer“ ersetzt werden. */
    @Volatile
    var anzeigeVerworfen: Boolean = false
        private set

    @Synchronized
    fun lesen(): Einstellwerte = zuletzt ?: laden().also { zuletzt = it }

    private fun laden(): Einstellwerte {
        val form = speicher.lesen() ?: return Einstellwerte().also { anzeigeVerworfen = false }
        return form.wert().also { anzeigeVerworfen = form.anzeigeUngueltig() }
    }

    /** Nur gültige Werte ([Einstellwerte.mangel] `null`); sonst Fehler, nichts gespeichert. */
    @Synchronized
    fun schreiben(w: Einstellwerte): Result<Unit> {
        val mangel = w.mangel()
        if (mangel != null) return Result.failure(IllegalArgumentException("Maßnahmenwert ungültig: $mangel"))
        return speicher.schreiben(Form.von(w)).onSuccess {
            zuletzt = w
            anzeigeVerworfen = false
        }
    }

    @Serializable
    internal data class Form(
        val starkeAuthStunden: Int,
        val sperrzeitSekunden: Int,
        val komplexitaet: String,
        val updateStartMinute: Int,
        val updateEndeMinute: Int,
        val dnsHost: String,
        val eingabeFreigabe: List<String> = emptyList(),
        val inaktivitaetMinuten: Int = Einstellwerte.INAKTIVITAET_STANDARD,
        val neustartMinute: Int = Einstellwerte.NEUSTART_STANDARD,
        val usbHardware: Boolean = false,
        val fehlversuchSchwelle: Int = Einstellwerte.FEHLVERSUCHE_STANDARD,
        val simNotschalter: Boolean = false,
        val offlineSchwellen: List<Int> = emptyList(),
        val funkAusWlan: Boolean = false,
        val funkAusBt: Boolean = false,
        val funkAusMinuten: Int = Einstellwerte.FUNK_AUS_STANDARD,
        /** V-2: Hotspot bei Sperre nicht beenden; fehlt in älteren Dateien ⇒ aus. */
        val hotspotBeiSperre: Boolean = false,
        /** N18: Mikrofon bei Sperre stummschalten; fehlt in älteren Dateien ⇒ aus. */
        val mikrofonBeiSperre: Boolean = false,
        /** Kamera bei Sperre abschalten (`kern/automatik/Kamerasperre`); fehlt in älteren Dateien ⇒ aus. */
        val kameraBeiSperre: Boolean = false,
        /** E-54 (M7 Dl. 2); fehlt in älteren Dateien ⇒ leer. */
        val frpKonten: List<String> = emptyList(),
        /**
         * 0.9.7 (Offen 22): Anzeigetexte – **Nutzerdaten im Klartext**, nur hier (interner Speicher, nicht im Backup,
         * nicht im Export, nie im Protokoll); fehlen in älteren Dateien ⇒ leer (Systemstandard).
         */
        val organisationsname: String = "",
        val sperrbildschirmText: String = "",
        /** F-WLAN-Standortrecht (1.1.11): „Netznamen prüfen“; fehlt in älteren Dateien ⇒ aus (wie bis 1.1.10). */
        val wlanNetznamen: Boolean = false,
        /** F-WLAN-Hintergrund (1.1.14): „Auch im Hintergrund prüfen“; fehlt in älteren Dateien ⇒ aus (wie 1.1.13). */
        val wlanHintergrund: Boolean = false,
    ) {
        /** B-01: Ist mindestens einer der Anzeigetexte in der Datei (auch nach Bereinigung) ungültig? */
        fun anzeigeUngueltig(): Boolean =
            Anzeigetexte.gelesenerName(organisationsname) == null ||
                Anzeigetexte.gelesenerText(sperrbildschirmText) == null

        fun wert(): Einstellwerte = Einstellwerte(
            starkeAuthStunden = starkeAuthStunden,
            sperrzeitSekunden = sperrzeitSekunden,
            komplexitaet = Komplexitaet.valueOf(komplexitaet),
            updatefenster = Updatefenster(updateStartMinute, updateEndeMinute),
            dnsHost = dnsHost,
            eingabeFreigabe = eingabeFreigabe.toSortedSet(),
            inaktivitaetMinuten = inaktivitaetMinuten,
            neustartMinute = neustartMinute,
            usbHardware = usbHardware,
            fehlversuchSchwelle = fehlversuchSchwelle,
            simNotschalter = simNotschalter,
            offlineSchwellen = offlineSchwellen.toSortedSet(),
            funkAusWlan = funkAusWlan,
            funkAusBt = funkAusBt,
            funkAusMinuten = funkAusMinuten,
            hotspotBeiSperre = hotspotBeiSperre,
            mikrofonBeiSperre = mikrofonBeiSperre,
            kameraBeiSperre = kameraBeiSperre,
            frpKonten = frpKonten,
            organisationsname = Anzeigetexte.gelesenerName(organisationsname).orEmpty(),
            sperrbildschirmText = Anzeigetexte.gelesenerText(sperrbildschirmText).orEmpty(),
            wlanNetznamen = wlanNetznamen,
            wlanHintergrund = wlanHintergrund,
        ).also { require(it.mangel() == null) { "Maßnahmenwert in der Datei ungültig: ${it.mangel()}" } }

        companion object {
            fun von(w: Einstellwerte) = Form(
                w.starkeAuthStunden,
                w.sperrzeitSekunden,
                w.komplexitaet.name,
                w.updatefenster.startMinute,
                w.updatefenster.endeMinute,
                w.dnsHost,
                w.eingabeFreigabe.sorted(),
                w.inaktivitaetMinuten,
                w.neustartMinute,
                w.usbHardware,
                w.fehlversuchSchwelle,
                w.simNotschalter,
                w.offlineSchwellen.sorted(),
                w.funkAusWlan,
                w.funkAusBt,
                w.funkAusMinuten,
                w.hotspotBeiSperre,
                w.mikrofonBeiSperre,
                w.kameraBeiSperre,
                w.frpKonten,
                w.organisationsname,
                w.sperrbildschirmText,
                w.wlanNetznamen,
                w.wlanHintergrund,
            )
        }
    }
}

/**
 * `zustand/oberflaeche.json`: Grundeinstellungen der Oberfläche ohne Sicherheitswirkung (Hinweise an/aus) und die
 * Laufnummern der **lokal als gelesen** markierten Meldungen (M4 Dl. 4; das Protokoll bleibt unberührt).
 * Fehlt oder unlesbar ⇒ Vorgabe (Hinweise an, nichts gelesen).
 */
class OberflaechenSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    private fun form(): Form = runCatching { speicher.lesen() }.getOrNull() ?: Form()

    fun hinweise(): Boolean = form().hinweise

    @Synchronized
    fun hinweiseSetzen(an: Boolean): Result<Unit> = speicher.schreiben(form().copy(hinweise = an))

    /**
     * Die Marken der als gelesen markierten Meldungen (Laufnummer **und** Zeit der Zeile, [Lesemarke]). Marken bis
     * 1.1.2 (nur Laufnummer, `gelesen`) gelten nicht mehr – nach „Protokoll löschen“ trafen sie neue Meldungen mit
     * derselben Laufnummer (Beobachtung Feature-Test 3); nach dem Update gelten die Meldungen einmal als ungelesen.
     */
    fun gelesen(): Set<Lesemarke> = form().marken.toSet()

    /** Höchstens [GELESEN_HOECHSTENS] Marken (die jüngsten Zeilen) – die Datei wächst nicht ohne Grenze. */
    @Synchronized
    fun gelesenSetzen(marken: Set<Lesemarke>): Result<Unit> = speicher.schreiben(
        form().copy(
            gelesen = emptyList(),
            marken = marken.sortedByDescending { it.wandMs }.take(GELESEN_HOECHSTENS).sortedBy { it.n },
        ),
    )

    /** @property gelesen Laufnummern bis 1.1.2 (nicht mehr gelesen, beim nächsten Schreiben geleert). */
    @Serializable
    internal data class Form(
        val hinweise: Boolean = true,
        val gelesen: List<Long> = emptyList(),
        val marken: List<Lesemarke> = emptyList(),
    )

    companion object {
        const val GELESEN_HOECHSTENS: Int = 2_000
    }
}

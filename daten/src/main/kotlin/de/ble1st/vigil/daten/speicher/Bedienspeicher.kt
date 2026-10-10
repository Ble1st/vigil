package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.kern.bericht.Erinnerungsstand
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.modell.Updatefenster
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
 */
class WerteSpeicher(datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Volatile
    private var zuletzt: Einstellwerte? = null

    @Synchronized
    fun lesen(): Einstellwerte = zuletzt ?: (speicher.lesen()?.wert() ?: Einstellwerte()).also { zuletzt = it }

    /** Nur gültige Werte ([Einstellwerte.mangel] `null`); sonst Fehler, nichts gespeichert. */
    @Synchronized
    fun schreiben(w: Einstellwerte): Result<Unit> {
        val mangel = w.mangel()
        if (mangel != null) return Result.failure(IllegalArgumentException("Maßnahmenwert ungültig: $mangel"))
        return speicher.schreiben(Form.von(w)).onSuccess { zuletzt = w }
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
        /** E-54 (M7 Dl. 2); fehlt in älteren Dateien ⇒ leer. */
        val frpKonten: List<String> = emptyList(),
    ) {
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
            frpKonten = frpKonten,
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
                w.frpKonten,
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

    fun gelesen(): Set<Long> = form().gelesen.toSet()

    /** Höchstens [GELESEN_HOECHSTENS] Laufnummern (die neuesten) – die Datei wächst nicht ohne Grenze. */
    @Synchronized
    fun gelesenSetzen(nr: Set<Long>): Result<Unit> =
        speicher.schreiben(form().copy(gelesen = nr.sortedDescending().take(GELESEN_HOECHSTENS).sorted()))

    @Serializable
    internal data class Form(val hinweise: Boolean = true, val gelesen: List<Long> = emptyList())

    companion object {
        const val GELESEN_HOECHSTENS: Int = 2_000
    }
}

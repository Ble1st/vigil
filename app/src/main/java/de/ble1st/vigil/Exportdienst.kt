package de.ble1st.vigil

import android.util.Log
import de.ble1st.vigil.daten.export.Exportbericht
import de.ble1st.vigil.daten.export.Exportleser
import de.ble1st.vigil.daten.protokoll.Auswegergebnis
import de.ble1st.vigil.daten.protokoll.DatenProtokoll
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.bericht.Exporterinnerung
import de.ble1st.vigil.kern.bericht.Exportgrund
import de.ble1st.vigil.kern.bericht.Exportlage
import de.ble1st.vigil.kern.bericht.Lagebericht
import de.ble1st.vigil.kern.bericht.Lagewaechter
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.protokoll.Exportbefund
import de.ble1st.vigil.kern.protokoll.Exportformat
import de.ble1st.vigil.kern.protokoll.Exportpruefung
import de.ble1st.vigil.kern.sicherheit.Bestaetigungswort
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.waechter.Waechter
import java.io.InputStream
import java.io.OutputStream

/**
 * **Export am Gerät** (M6 Dl. 2, Plan §4.6, Inventur #55/#65): signierter Export mit Lagebericht, Prüfung einer
 * Exportdatei (nur lesen, E-7), Export-Erinnerung (Kanal `bericht`, einmal je Fälligkeit). Alles auf dem Strang
 * aufrufen. Eigene Klasse, damit `Dienste` nicht weiter wächst.
 */
class Exportdienst(private val d: Dienste) {
    /** Letzter Export dieses Prozesses (Debug, Seite). */
    @Volatile
    var letzterBericht: Exportbericht? = null
        private set

    /**
     * Signierter Export nach [oeffnen] (SAF oder Debug-Datei): danach `letzterExportWandMs`, Zähler, letzte
     * exportierte Laufnummer und eine Zeile SICHERHEIT. `false` = nichts gemerkt.
     */
    fun exportieren(oeffnen: () -> OutputStream?): Boolean {
        val jetzt = d.uhr.wandMs()
        val lage = runCatching { lagebericht(jetzt) }
            .onFailure { Log.w(TAG, "Lagebericht nicht erstellt: ${it.javaClass.simpleName}") }.getOrNull()
        val bericht = runCatching { oeffnen() }.getOrNull()?.use { d.daten.exporteur.schreiben(it, lage, jetzt) }
            ?.onFailure { Log.w(TAG, "Export gescheitert: ${it.javaClass.simpleName}") }?.getOrNull()
            ?: return false
        letzterBericht = bericht
        val gemerkt = d.daten.export.merken(jetzt, bericht.bisN).isSuccess
        val signatur = if (bericht.signiert) "signiert" else "OHNE Signatur (Protokollschlüssel rechnet nicht)"
        // N-B1 (1.1.5): die Form baut `Exportformat.vermerk` – der Löschvermerk liest daraus den Exportanker.
        d.nachweis.notieren(
            Exportformat.vermerk(signatur, bericht.zeilen, bericht.bisN, bericht.archive, bericht.manifestSha256),
        )
        return gemerkt
    }

    /** Exportdatei aus [oeffnen] prüfen – liest nur; `null` = Datei nicht lesbar. */
    fun pruefen(oeffnen: () -> InputStream?): Exportbefund? {
        val dateien = runCatching { oeffnen() }.getOrNull()?.use { Exportleser.lesen(it) }
            ?.onFailure { Log.w(TAG, "Export nicht lesbar: ${it.message}") }?.getOrNull() ?: return null
        val heute = runCatching { d.daten.protokollDatei.zeilen() }.getOrDefault(emptyList())
        return Exportpruefung.pruefen(dateien, d.daten.protokoll.schluessel, heute)
    }

    /** Lage der Export-Erinnerung: letzter Export, offene Zeilen seit dem Export, Kürzungsgrenze. */
    fun exportlage(): Exportlage {
        val s = d.daten.export.stand()
        val kopfN = runCatching { d.daten.protokollDatei.kopf()?.n ?: 0L }.getOrNull()
        val offen = kopfN?.let { n -> maxOf(0L, n - (s?.bisN ?: 0L)) }
        return Exportlage(s?.letzterExportWandMs, d.uhr.wandMs(), offen, GRENZE)
    }

    /**
     * #55: einmal je Fälligkeit (entprellt 7 Tage) eine Benachrichtigung im Kanal `bericht`, Antippen öffnet die
     * Seite Export. Aufgerufen im 6-h-Lauf und beim Dienststart. Liefert eine Zeile fürs Log.
     */
    @Suppress("ReturnCount") // unlesbar, nichts fällig, nicht merkbar, gemeldet
    fun erinnerungPruefen(): String {
        // M6-D2 Befund 3: vor dem Abschluss der Einführung verlangt deren Schritt 3 den Export – keine zweite Meldung.
        if (runCatching { d.daten.einfuehrung.lesen().abgeschlossen }.getOrDefault(false) != true) {
            return EINFUEHRUNG_OFFEN
        }
        val l = exportlage()
        val s = d.daten.export.stand() ?: return "Export-Erinnerung: Stand nicht lesbar"
        if (!Exporterinnerung.melden(l, s.erinnerung)) {
            return "Export-Erinnerung: ${Exporterinnerung.grund(l)} – keine neue Fälligkeit"
        }
        // Erst merken, dann melden: lieber eine Erinnerung verpasst als jede 6 h eine (Lehre Warden-Flut).
        if (d.daten.export.erinnert(Exporterinnerung.gemeldet(l)).isFailure) return "Export-Erinnerung: nicht merkbar"
        d.melder.berichten(TITEL, Exporterinnerung.text(l), Meldeziel.EXPORT)
        return "Export-Erinnerung: ${Exporterinnerung.grund(l)} gemeldet"
    }

    /** Ergebnis des letzten E-38-Auswegs in diesem Prozess (Seite Export, Debug). */
    @Volatile
    var letzterAusweg: Auswegergebnis? = null
        private set

    /** E-38/E-45-Lage: Schlüssel signiert nicht bei nicht leerem Protokoll (Startseite „Achtung“, Seite Export). */
    fun schluesselFehlt(): Boolean = d.daten.ausweg.noetig()

    /**
     * **E-38/E-45:** neuer Protokollschlüssel – nur mit dem **Bestätigungswort** und **frischer PIN im selben
     * Vorgang** (`Nachweisstelle.mitPin`): alte Kette unprüfbar archiviert, die neue beginnt mit dem verketteten
     * Vermerk (Zeile SICHERHEIT). Danach ist das Protokoll wieder schreibbar (E-29). Falsches Wort ⇒ keine
     * PIN-Prüfung. Nach dem Update auf 0.9.3 (E-45) migriert derselbe Vorgang eine HMAC-Kette auf Signaturen.
     */
    fun schluesselNeu(pin: CharArray, wort: String): Pinantwort {
        if (!Bestaetigungswort.passt(wort)) {
            pin.fill('\u0000')
            return Pinantwort.NichtPruefbar
        }
        var ergebnis: Auswegergebnis? = null
        val a = d.nachweis.mitPin(pin) { ergebnis = d.daten.ausweg.ausfuehren() }
        ergebnis?.let { e ->
            letzterAusweg = e
            if (e is Auswegergebnis.Neu) d.daten.export.kettenNeuanfang()
            Log.i(TAG, "E-38 Schlüsselausweg: $e")
        }
        return a
    }

    /** Wird ein Export gerade empfohlen (Startseite)? */
    fun faellig(): Exportgrund = Exporterinnerung.grund(exportlage())

    /** `lagebericht.json`: Stufe, Soll, Wächter, Gesundheit, Version, Zeit, `BOOT_COUNT` – keine Gerätekennungen. */
    fun lagebericht(jetzt: Long): ByteArray {
        val soll = runCatching { d.daten.soll.lesen() }.getOrNull()
        val g = runCatching { d.gesundheit.stand() }.getOrNull()
        val l = Lagebericht(
            erstelltWandMs = jetzt,
            erstelltLaufMs = d.uhr.laufMs(),
            boot = d.zustand.boot(),
            version = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE.toLong(),
            commit = BuildConfig.COMMIT,
            android = LockTask.androidVersion(),
            deviceOwner = runCatching { d.zustand.deviceOwner() }.getOrNull(),
            stufe = soll?.wahl?.stufe?.name,
            zusatz = soll?.wahl?.zusatz?.map { it.name }?.sorted().orEmpty(),
            sollIds = soll?.ids?.map { it.wert }?.sorted().orEmpty(),
            offen = soll?.offen?.map { it.wert }?.sorted().orEmpty(),
            waechter = Waechter.entries.map { w ->
                val e = g?.von(w)
                Lagewaechter(w.name, e?.letzterLaufWandMs, e?.letzterErfolgWandMs, e?.ausfall)
            },
            kette = runCatching { d.daten.protokoll.pruefen().toString() }.getOrDefault("nicht lesbar"),
            protokollZeilen = runCatching { d.daten.protokollDatei.anzahl() }.getOrNull(),
            kioskAktiv = d.daten.kiosk.lesen().getOrNull()?.aktiv,
            exporte = d.daten.export.stand()?.exporte ?: 0,
        )
        return l.bytes()
    }

    companion object {
        private const val TAG = "Vigil"
        const val TITEL: String = "Protokoll exportieren"
        const val EINFUEHRUNG_OFFEN: String = "Export-Erinnerung: Einführung offen – keine Meldung"

        /** Kürzungsgrenze der Protokolldatei (`DatenProtokoll`: über 2 000 + 100 Zeilen wird gekürzt). */
        const val GRENZE: Int = DatenProtokoll.HOECHST_ZEILEN + DatenProtokoll.SPIELRAUM
    }
}

package de.ble1st.vigil

import android.content.Context
import android.util.Log
import de.ble1st.vigil.daten.update.Updateablage
import de.ble1st.vigil.daten.update.Updatemarken
import de.ble1st.vigil.geraet.Installierer
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.kern.update.Installstart
import de.ble1st.vigil.kern.update.Kopie
import de.ble1st.vigil.kern.update.Paketstand
import de.ble1st.vigil.kern.update.Selbstupdate
import de.ble1st.vigil.kern.update.Sitzungsergebnis
import de.ble1st.vigil.kern.update.Updatepruefung
import de.ble1st.vigil.kern.update.Updateumgebung
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.update.SelbstupdateEmpfaenger
import de.ble1st.vigil.ui.einstellungen.Updatebild
import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import java.io.File
import java.io.InputStream

/**
 * **Selbstupdate #63** in der Laufzeit (M7): verdrahtet `kern/update/Selbstupdate` (Regeln, Ablauf, zweimal Hash) mit
 * `:daten/Updateablage` (eigene Kopie, Hash 1), `:geraet/Installierer` (die einzige `PackageInstaller`-Stelle) und dem
 * Ergebnis-Empfänger in `:laufzeit`. Das Ergebnis schreibt eine Zeile SICHERHEIT (einmal je Session und Status),
 * setzt den Wächter `SELBSTUPDATE` (Erfolg grün, sonst Ausfall ⇒ Mitteilung WARNUNG über die Gesundheit) und meldet
 * einen Erfolg im Kanal `bericht` („Update installiert vc n“). Alles auf dem Strang aufrufen.
 */
class Updatedienst(private val d: Dienste, private val app: Context, private val laufenderVersionCode: Long) {
    val ablage: Updateablage = Updateablage(File(app.noBackupFilesDir, "selbstupdate"))
    private val marken: Updatemarken get() = d.daten.updatemarken

    val installierer: Installierer = d.installierer

    private val umgebung = object : Updateumgebung {
        override val eigenesPaket: String = installierer.eigenesPaket

        // E-103: hinterlegter Release-Fingerabdruck für die Lineage-Prüfung (gelesen nur in Betriebsdienst, E-98).
        override val erwarteterFingerabdruck: String
            get() = d.betrieb.releaseFingerabdruck()

        override fun installiert(): Paketstand? = installierer.installiert()

        override fun kandidat(): Paketstand? = installierer.archiv(ablage.datei)

        override fun kopieHash(): String? = ablage.hash()

        override fun deviceOwner(): Boolean = installierer.deviceOwner()

        override fun installSperre(): Boolean = installierer.installSperre()

        override fun verwerfen() = ablage.verwerfen()
    }

    val selbstupdate: Selbstupdate =
        Selbstupdate(umgebung, installierer.sitzung { ablage.datei }, d.daten.protokoll, d.uhr)

    /** Text des letzten „Installieren“ (Seite). */
    @Volatile
    var start: String? = null
        private set

    /**
     * Datei aus [oeffnen] übernehmen und prüfen (Seite: lokale Kopie aus `Dateieingang`, SA-08; Debug: Dateipfad).
     * Läuft auf dem Strang – [oeffnen] darf darum keinen fremden Dateianbieter lesen.
     */
    fun pruefen(oeffnen: () -> InputStream?): Updatepruefung =
        selbstupdate.pruefen { max -> ablage.kopieren(runCatching(oeffnen).getOrNull(), max) }

    /** Fehlertestlauf 12.11.2026: eine lokale Kopie aus `Dateieingang` übernehmen (Umbenennen) und prüfen. */
    internal fun pruefenDatei(eingang: Eingang?): Updatepruefung = selbstupdate.pruefen { max ->
        ablage.uebernehmen(eingang?.datei, eingang?.groesse ?: 0L, eingang?.sha256, max)
    }

    /** Installieren nach frischer PIN (`Nachweisstelle.mitPin`); das Ergebnis steht danach in [start]. */
    fun installierenMitPin(pin: CharArray): Pinantwort = d.nachweis.mitPin(pin) { installieren() }

    /** Installieren ohne PIN – nur für `mitPin` und den Debug-Build (Debug-Freigabe). */
    fun installieren(): Installstart {
        val s = selbstupdate.installieren()
        start = when (s) {
            is Installstart.Gestartet -> {
                runCatching { marken.gestartet(s.sessionId, s.ziel.versionCode, d.uhr.wandMs()) }
                "Installation gestartet (Session ${s.sessionId}) – Vigil startet gleich neu."
            }
            is Installstart.Verweigert -> "Verweigert: ${s.grund}"
            is Installstart.Abgebrochen -> "Abgebrochen: ${s.grund}"
        }
        Log.i(TAG, "Selbstupdate: $start")
        return s
    }

    fun verwerfen() {
        selbstupdate.verwerfen()
        start = null
    }

    /** Ergebnis vom Empfänger (auch im neuen Prozess nach dem Update): Protokoll, Wächter, Mitteilung. */
    fun ergebnis(e: Sitzungsergebnis): String {
        val text = e.text(laufenderVersionCode)
        val neu = marken.ergebnis(
            Updatemarken.Ergebnisform(e.sessionId, e.status.name, e.zielVersionCode, text, d.uhr.wandMs()),
        ).getOrDefault(true)
        if (!neu) return "Selbstupdate-Ergebnis schon verarbeitet: $text"
        d.daten.protokoll.eintragen(
            de.ble1st.vigil.kern.protokoll.Eintraege.text(
                de.ble1st.vigil.kern.protokoll.Eintragstyp.SICHERHEIT, d.uhr.wandMs(), d.uhr.laufMs(), text,
            ),
        )
        // N17: nur grün, wenn der laufende Prozess die gemeldete Version ist – ein Versions-Mismatch
        // (Protokoll: „laufende Version X statt Y“) ist ein Ausfall, keine Erfolgsmeldung.
        if (e.installiert(laufenderVersionCode)) {
            d.gesundheit.erfolg(Waechter.SELBSTUPDATE)
            val version = "${e.zielVersionName ?: "?"} (vc ${e.zielVersionCode})"
            d.melder.berichten(TITEL, "Update installiert: Version $version", Meldeziel.UPDATE)
        } else {
            // Ausfall ⇒ Mitteilung WARNUNG (Kanal `warnungen`) einmal je Ausfall, Antippen ⇒ Wächter-Detail.
            val grund = if (e.erfolg) {
                "Update gemeldet, aber laufende Version $laufenderVersionCode statt ${e.zielVersionCode}"
            } else {
                "Installation fehlgeschlagen: ${e.grund()}"
            }
            d.gesundheit.ausfall(Waechter.SELBSTUPDATE, grund)
        }
        return text
    }

    /** Was die Seite `Update` zeigt. */
    fun bild(): Updatebild {
        val m = marken.lesen().getOrNull()
        val letztes = m?.letztes?.let { "${it.text} (${zeit(it.wandMs)})" }
        val inst = runCatching { installierer.installiert() }.getOrNull()
        return Updatebild(
            versionName = inst?.versionName ?: "?",
            versionCode = inst?.versionCode ?: laufenderVersionCode,
            deviceOwner = runCatching { installierer.deviceOwner() }.getOrDefault(false),
            pruefung = selbstupdate.letzte,
            letztes = letztes,
            start = start,
            sitzungOffen = (installierer.offeneSitzungen() ?: 0) > 0,
        )
    }

    private fun zeit(ms: Long): String =
        Zeitformat.datumZeit(ms)

    companion object {
        const val TITEL: String = "Vigil-Update"
        private const val TAG = "VigilUpdate"

        /** Rücksender des Commits (nicht exportierter Empfänger in `:laufzeit`). */
        fun ruecksender(app: Context): (Int, Paketstand) -> android.content.IntentSender =
            { id, ziel -> SelbstupdateEmpfaenger.ruecksender(app, id, ziel) }
    }
}

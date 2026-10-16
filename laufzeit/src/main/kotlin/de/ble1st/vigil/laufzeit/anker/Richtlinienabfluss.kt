package de.ble1st.vigil.laufzeit.anker

import android.content.Context
import android.util.Log
import de.ble1st.vigil.daten.speicher.Richtlinienpuffer
import java.io.File

/**
 * **Abfluss des Direktstart-Puffers** (N14 Befund B-1): die vor der Entsperrung gepufferten Rückrufe der
 * Policy-Engine ([Richtlinienpuffer]) als normale Signale `RICHTLINIE` an den [Verteiler] geben – der
 * `Richtlinienrueckruf` bewertet sie dann wie jeden anderen Rückruf (Zustandszeile bei Fehler/Überstimmung, sofortiger
 * Soll-Abgleich, Schleifenschutz). Mit den **ursprünglichen** Zeitstempeln.
 *
 * Aufgerufen nur **auf dem Strang** und nur nach der Entsperrung: im Boot-Abgleich (Schritt „Richtlinien-Rückrufe aus
 * dem Direktstart“). Dessen Auslöser `BOOT_COMPLETED` sendet Android erst nach der Entsperrung und nach
 * `ACTION_USER_UNLOCKED` – hat der Prozess den Direktstart überlebt, sind die Leser (auch der `Richtlinienrueckruf`)
 * bis dahin über [Direktstart.nachEntsperren] angemeldet. Bewusst **nicht** im Empfänger selbst: ein Rückruf kurz
 * nach der Entsperrung könnte vor dieser Anmeldung auf dem Strang stehen, und die entnommenen Einträge gingen an
 * niemanden.
 */
object Richtlinienabfluss {
    private const val TAG = "VigilRichtlinie"

    /** Der Puffer im Device-Protected-Speicher (vor der Entsperrung les- und schreibbar). */
    fun puffer(context: Context): Richtlinienpuffer =
        Richtlinienpuffer(File(context.createDeviceProtectedStorageContext().filesDir, Richtlinienpuffer.DATEINAME))

    /** Entnehmen und verteilen; liefert den Schritttext. Unlesbar ⇒ wirft (gescheiterter Boot-Schritt). */
    fun abfliessen(puffer: Richtlinienpuffer, verteiler: Verteiler): String {
        val inhalt = puffer.entnehmen().getOrElse { throw IllegalStateException(it.message, it) }
        if (inhalt.eintraege.isEmpty() && inhalt.verworfen == 0) return "keine"
        inhalt.eintraege.forEach { e ->
            val zusatz = mapOf(
                RichtlinienEmpfaenger.ART to e.art,
                RichtlinienEmpfaenger.RICHTLINIE to RichtlinienEmpfaenger.name(e.richtlinie),
                RichtlinienEmpfaenger.ERGEBNIS_CODE to "${e.code}",
                DIREKTSTART to "ja",
            )
            verteiler.verteilen(Systemereignis(Signal.RICHTLINIE, e.wandMs, e.laufMs, zusatz))
        }
        val fehler = inhalt.eintraege.count { it.code != RichtlinienEmpfaenger.GESETZT }
        val luecke = if (inhalt.verworfen > 0) ", ${inhalt.verworfen} ältere verworfen (Grenze)" else ""
        val text = "${inhalt.eintraege.size} abgeflossen, davon $fehler nicht „gesetzt“$luecke"
        runCatching { Log.i(TAG, "Direktstart-Puffer: $text") }
        return text
    }

    /** Zusatz eines abgeflossenen Signals (nur zur Kennzeichnung im Logcat; die Bewertung ignoriert ihn). */
    const val DIREKTSTART: String = "direktstart"
}

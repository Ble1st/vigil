package de.ble1st.vigil.laufzeit.takt

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.ble1st.vigil.kern.aenderung.Aenderungen
import de.ble1st.vigil.kern.frist.Fristbericht
import de.ble1st.vigil.kern.frist.Fristmeldung
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.Laufzeit
import java.util.concurrent.TimeUnit

/**
 * **F1 – Rücknahme befristeter Lockerungen** als Lauf auf dem Strang: nimmt alle fälligen Merker über den einen
 * Änderungspfad zurück (`Aenderungen.fristen`, Verschärfung mit Herkunft REAKTION, durch die Prüfstelle).
 *
 * Aufgerufen vom [FristArbeit]-Worker (verzögerte Einmal-Arbeit), vom 6-h-Lauf, vom Boot-Abgleich und beim
 * Entsperren – **jeder** dieser Aufrufer ist nur ein Anstoß, die Fälligkeit entscheidet allein die Zeitregel des
 * Kerns (`Fristzeit`). Läuft auf dem Strang; wirft nie.
 */
class Fristlauf(private val aenderungen: Aenderungen, private val fakten: FaktenQuelle) {
    /** Fällige Merker zurücknehmen; liefert die Logzeile. */
    fun laufen(): String = runCatching { aenderungen.fristen.zuruecknehmenFaellige(fakten) }
        .map(::zeile)
        .getOrElse { "Fristen: Ausfall (${it.javaClass.simpleName})" }

    /** Wann der nächste Lauf nötig ist (ms ab jetzt); `null` = kein Merker offen oder nicht lesbar. */
    fun naechsterTerminMs(): Long? = runCatching { aenderungen.fristen.naechsterTerminMs() }.getOrNull()

    private fun zeile(b: Fristbericht): String = when {
        b.ausfall != null -> "Fristen: Ausfall (${b.ausfall})"
        b.fehler.isNotEmpty() -> "Fristen: ${b.zurueckgenommen.size} zurückgenommen, ${b.fehler.size} offen"
        else -> "Fristen: ${b.zurueckgenommen.size} zurückgenommen, ${b.offen} offen"
    }
}

/** Die Application stellt den [Fristlauf] bereit (neben `LaufzeitWirt`); `null` = nicht verdrahtet. */
interface FristWirt {
    val fristlauf: Fristlauf?
}

/**
 * Meldet die Ausfälle des Fristlaufs an die Wächter-Gesundheit: ein Ausfall wird mit jedem Lauf erneut gemeldet
 * (`ausfallWiederholt`, W-05), ein erfolgreicher Lauf beendet ihn.
 *
 * @property gesundheit Lieferant statt Wert: `Aenderungen` entsteht vor der Gesundheit (Initialisierungsreihenfolge).
 * @property waechter der Wächter, unter dem die Fristen laufen (Verdrahtung entscheidet; siehe Bericht F1).
 */
class GesundheitFristmeldung(private val gesundheit: () -> Gesundheit, private val waechter: Waechter) :
    Fristmeldung {
    override fun ausfall(grund: String) {
        gesundheit().ausfallWiederholt(waechter, grund)
    }

    override fun erfolg() {
        gesundheit().erfolg(waechter)
    }
}

/**
 * Planung der verzögerten Einmal-Arbeit [FristArbeit] (WorkManager nur hier, Plan §6.4 Regel 5). Kein neuer Alarm
 * (E-85: genau fünf). WorkManager läuft im Doze-Rhythmus: Die Rücknahme kann sich um die Wartungsfenster verzögern;
 * deshalb zusätzlich bei jedem 6-h-Lauf, beim Boot und – empfohlen – beim Entsperren ([Fristlauf.laufen]).
 */
object Fristtakte {
    const val NAME: String = "vigil_frist"

    /** Untergrenze der Verzögerung (verhindert enge Schleifen bei gescheiterter Rücknahme). */
    const val MIN_VERZOEGERUNG_MS: Long = 30_000L

    private const val LOG = "VigilFrist"

    /**
     * Plant die Arbeit in [inMs] (ersetzt eine wartende). `false` bei einem Fehler – der 6-h-Lauf bleibt das
     * Netz darunter. Von außerhalb der Arbeit (nach einer befristeten Lockerung, Boot).
     */
    fun planen(context: Context, inMs: Long): Boolean = einreihen(context, inMs, ExistingWorkPolicy.REPLACE)

    /**
     * Aus der laufenden Arbeit: hängt die nächste **hinter** die laufende (`APPEND_OR_REPLACE` – `REPLACE` würde die
     * laufende Arbeit selbst abbrechen).
     */
    internal fun nachplanen(context: Context, inMs: Long): Boolean =
        einreihen(context, inMs, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun einreihen(context: Context, inMs: Long, policy: ExistingWorkPolicy): Boolean = runCatching {
        val arbeit = OneTimeWorkRequestBuilder<FristArbeit>()
            .setInitialDelay(inMs.coerceAtLeast(MIN_VERZOEGERUNG_MS), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, arbeit)
    }.onFailure { Log.w(LOG, "Fristarbeit nicht geplant (${it.javaClass.simpleName})", it) }.isSuccess
}

/**
 * Verzögerte Einmal-Arbeit der Frist-Rücknahme: nimmt fällige Merker zurück und plant sich – solange Merker offen
 * sind – für den nächsten Termin neu ([Fristlauf.naechsterTerminMs]).
 */
class FristArbeit(context: Context, params: WorkerParameters) : VigilWorker(context, params) {
    override val name: String = "Frist-Rücknahme"

    override fun lauf(l: Laufzeit): String {
        val lauf = (applicationContext as? FristWirt)?.fristlauf
        val zeile = lauf?.laufen() ?: "Fristen: nicht verdrahtet"
        lauf?.naechsterTerminMs()?.let { Fristtakte.nachplanen(applicationContext, it) }
        return zeile
    }
}

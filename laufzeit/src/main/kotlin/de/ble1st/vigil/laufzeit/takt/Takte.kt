package de.ble1st.vigil.laufzeit.takt

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.laufzeit.Laufzeit
import de.ble1st.vigil.laufzeit.LaufzeitWirt
import de.ble1st.vigil.laufzeit.Wartergebnis
import java.util.concurrent.TimeUnit

/**
 * **Die drei Worker-Takte und die Boot-Arbeit** (Plan §2.8; Warden hatte 7 Alarmketten + JobScheduler, Inventur §5):
 * 6 h ([SechsStundenLauf]), 24 h ([TagesLauf]), 7 d ([WochenLauf]) – periodisch, keine Bedingungen; dazu die
 * beschleunigte Einmal-Arbeit [BootArbeit]. Die Alarme (Neustart-Termine, Funk-Auto-Aus, SIM-Frist) kommen in M5.
 * WorkManager nur hier (Plan §6.4 Regel 5). Der 6-h-Takt wird mit `UPDATE` geplant, 24 h und 7 d mit `KEEP` (ein
 * Neuplanen verschiebt nichts). **Periodische Arbeit kann nie expedited sein** (WorkManager lehnt es in `build()`
 * mit `IllegalArgumentException` ab); die Beschleunigung bei offenem Wächter-Ausfall ist deshalb eine zusätzliche
 * Einmal-Arbeit ([SECHS_STUNDEN_SCHNELL]).
 */
object Takte {
    const val SECHS_STUNDEN: String = "vigil_6h"
    const val TAG: String = "vigil_24h"
    const val WOCHE: String = "vigil_7d"
    const val BOOT: String = "vigil_boot"

    /** Beschleunigte Einmal-Arbeit des 6-h-Laufs bei offenem Wächter-Ausfall (der Takt selbst kann es nicht). */
    const val SECHS_STUNDEN_SCHNELL: String = "vigil_6h_schnell"
    const val ANLASS: String = "anlass"

    /**
     * Alle drei Takte planen (idempotent; Prozessstart und Boot-Abgleich). Liefert eine Kurzbeschreibung. **Wirft
     * nie** – ein Fehlschlag steht im Text; wer ihn auswerten will, nimmt [planung].
     */
    fun planen(context: Context, ausfallOffen: () -> Boolean = { ausfallOffen(context) }): String =
        planung(context, ausfallOffen).text

    /**
     * Wie [planen], mit Ergebnis-Flag. V-10: Der 6-h-Takt selbst ist **nie** expedited (WorkManager: „Periodic-
     * WorkRequests cannot be expedited“ – der Build wirft). **Solange ein Wächter-Ausfall offen ist**, läuft
     * stattdessen zusätzlich eine beschleunigte Einmal-Arbeit des 6-h-Laufs ([SECHS_STUNDEN_SCHNELL], `KEEP`: eine
     * noch wartende wird nicht verdoppelt; ohne Quota fällt sie auf normale Arbeit zurück, [sechsStundenPolicy]) –
     * expedited hat ein Kontingent, dauerhaft beschleunigt würde es nur erschöpfen. [ausfallOffen] entscheidet beim
     * Planen (Default: die Wächter-Gesundheit der Application); der periodische Takt läuft unverändert im normalen
     * Doze-Rhythmus weiter. Jeder Auftrag wird einzeln abgesichert (Build und Einreihen).
     */
    fun planung(context: Context, ausfallOffen: () -> Boolean = { ausfallOffen(context) }): Planung {
        val beschleunigt = runCatching(ausfallOffen).getOrDefault(false)
        val wm = runCatching { WorkManager.getInstance(context) }.getOrElse {
            Log.w(LOG, "Takte nicht geplant: WorkManager nicht verfügbar", it)
            return Planung(false, "Takte nicht geplant: WorkManager nicht verfügbar (${it.javaClass.simpleName})")
        }
        val fehler = mutableListOf<String>()
        fun versuch(name: String, einreihen: WorkManager.() -> Unit) {
            runCatching { wm.einreihen() }.onFailure {
                Log.w(LOG, "Takt $name nicht geplant", it)
                fehler += "$name (${it.javaClass.simpleName}${it.message?.let { m -> ": $m" }.orEmpty()})"
            }
        }
        versuch(SECHS_STUNDEN) {
            enqueueUniquePeriodicWork(
                SECHS_STUNDEN,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<SechsStundenLauf>(STUNDEN_6, TimeUnit.HOURS).build(),
            )
        }
        versuch(TAG) {
            enqueueUniquePeriodicWork(
                TAG,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<TagesLauf>(STUNDEN_24, TimeUnit.HOURS).build(),
            )
        }
        versuch(WOCHE) {
            enqueueUniquePeriodicWork(
                WOCHE,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WochenLauf>(TAGE_7, TimeUnit.DAYS).build(),
            )
        }
        if (beschleunigt) {
            versuch(SECHS_STUNDEN_SCHNELL) {
                val b = OneTimeWorkRequestBuilder<SechsStundenLauf>()
                val schnell = sechsStundenPolicy(true)?.let { b.setExpedited(it) } ?: b
                enqueueUniqueWork(SECHS_STUNDEN_SCHNELL, ExistingWorkPolicy.KEEP, schnell.build())
            }
        }
        val takt = if (beschleunigt) "6 h UPDATE + beschleunigter Lauf (Wächter-Ausfall offen)" else "6 h UPDATE"
        return if (fehler.isEmpty()) {
            Planung(true, "Takte geplant: $takt; 24 h, 7 d (KEEP)")
        } else {
            Planung(false, "Takte nicht vollständig geplant, gescheitert: ${fehler.joinToString("; ")}")
        }
    }

    /**
     * V-10: OutOfQuota-Policy der **zusätzlichen Einmal-Arbeit** des 6-h-Laufs – nur bei offenem Wächter-Ausfall
     * beschleunigt (sonst `null`: es gibt dann keine Einmal-Arbeit); nie dauerhaft expedited (Quota-Schonung; die
     * Doze-Verschiebung des periodischen Takts ohne Ausfall wird hingenommen und durch Boot-Abgleich, Empfänger und
     * „Jetzt prüfen“ kompensiert). Der periodische Takt bekommt nie eine Policy – er kann nicht expedited sein.
     */
    internal fun sechsStundenPolicy(beschleunigt: Boolean): OutOfQuotaPolicy? =
        if (beschleunigt) OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST else null

    /**
     * V-10: ist gerade ein Wächter-Ausfall offen? Liest die Wächter-Gesundheit über die Application
     * ([LaufzeitWirt]); nicht verdrahtet oder nicht lesbar ⇒ `false` (nie beschleunigt – der sichere Default).
     */
    internal fun ausfallOffen(context: Context): Boolean = runCatching {
        val gesundheit = (context.applicationContext as? LaufzeitWirt)?.laufzeit?.ablaeufe?.gesundheit
        gesundheit?.hatOffenenAusfall() == true
    }.getOrDefault(false)

    /** Boot-Abgleich als beschleunigte Einmal-Arbeit (ersetzt eine noch wartende). */
    fun bootAbgleich(context: Context, anlass: String) {
        val arbeit = OneTimeWorkRequestBuilder<BootArbeit>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(ANLASS to anlass))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(BOOT, ExistingWorkPolicy.REPLACE, arbeit)
    }

    private const val LOG = "VigilTakt"
    private const val STUNDEN_6 = 6L
    private const val STUNDEN_24 = 24L
    private const val TAGE_7 = 7L
}

/** Ergebnis von [Takte.planung]: [ok] = alle Aufträge eingereiht, [text] = Kurzbeschreibung bzw. Fehlschläge. */
data class Planung(val ok: Boolean, val text: String)

/** V-10: mindestens ein Wächter mit offenem Ausfall (ein Ausfall gilt bis zum nächsten erfolgreichen Lauf). */
internal fun Gesundheit.hatOffenenAusfall(): Boolean = stand().je.values.any { it.faellt }

/**
 * Gemeinsame Hülle der Vigil-Worker: holt die [Laufzeit] der Application und führt [lauf] **auf dem Strang** aus
 * (höchstens [FRIST_MS]; WorkManager gibt 10 min). Ohne Laufzeit (nicht verdrahtet) ⇒ `failure`.
 * `CoroutineWorker` (V-16): `doWork` ist suspend und ruft die suspend-Variante `strang.warten` – die frühere
 * `runBlocking`-Brücke auf dem Worker-Faden entfällt.
 */
abstract class VigilWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    abstract val name: String

    abstract fun lauf(l: Laufzeit): String

    /** Frist für [lauf] auf dem Strang (WorkManager gibt 10 min); in Tests überschreibbar. */
    protected open val fristMs: Long = FRIST_MS

    /**
     * Ausgang je Lauf: **Erfolg** ⇒ `success`; **Frist überschritten** (der Strang war belegt, [lauf] läuft dort
     * weiter) ⇒ `retry`, aber höchstens [MAX_VERSUCHE] Versuche (`runAttemptCount`), danach `failure` – sonst
     * stauten sich Wiederholungen endlos hinter einem hängenden Lauf; **Ausnahme** in [lauf] ⇒ `failure` mit Log
     * (ein deterministischer Fehler wird durch Wiederholen nicht besser; der periodische Takt läuft dennoch weiter).
     */
    @Suppress("ReturnCount") // kein Wirt, kein Betrieb (Leihnutzer), Lauf
    override suspend fun doWork(): Result {
        val wirt = applicationContext as? LaufzeitWirt ?: return Result.failure()
        // Leihnutzer: im Nebennutzer läuft kein Takt (es gibt nichts abzugleichen) – erledigt, kein Fehler.
        if (!wirt.betrieb) return Result.success()
        val l = wirt.laufzeit
        return when (val r = l.strang.wartenMitStatus(fristMs) { lauf(l) }) {
            is Wartergebnis.Fertig -> {
                Log.i(LOG, "$name: ${r.wert}")
                Result.success()
            }
            is Wartergebnis.Fehler -> {
                Log.e(LOG, "$name: gescheitert (${r.ursache.javaClass.simpleName})", r.ursache)
                Result.failure()
            }
            Wartergebnis.Frist -> if (runAttemptCount + 1 < MAX_VERSUCHE) {
                Log.w(LOG, "$name: Frist überschritten – Wiederholung (Versuch ${runAttemptCount + 1}/$MAX_VERSUCHE)")
                Result.retry()
            } else {
                Log.w(LOG, "$name: Frist überschritten – keine weitere Wiederholung")
                Result.failure()
            }
        }
    }

    private companion object {
        const val FRIST_MS = 9 * 60_000L
        const val MAX_VERSUCHE = 3
        const val LOG = "VigilTakt"
    }
}

/** 6 h: Soll-Abgleich (#21), Kettenprüfung (#22), Flutschutz abschließen; Hooks Wächter-Grundlinien, Termine. */
class SechsStundenLauf(context: Context, params: WorkerParameters) : VigilWorker(context, params) {
    override val name: String = "6-h-Lauf"

    override fun lauf(l: Laufzeit): String = l.sechsStunden()
}

/** 24 h: Hook Berechtigungs-Wächter (M4 Dl. 3), Auto-Revoke-Zustand (M6). */
class TagesLauf(context: Context, params: WorkerParameters) : VigilWorker(context, params) {
    override val name: String = "24-h-Lauf"

    override fun lauf(l: Laufzeit): String = l.tagesLauf()
}

/** 7 d: Wochenbericht (#54) – Benachrichtigung im Kanal `bericht` einmal je Woche. */
class WochenLauf(context: Context, params: WorkerParameters) : VigilWorker(context, params) {
    override val name: String = "Wochenlauf"

    override fun lauf(l: Laufzeit): String = l.wochenLauf()
}

/** Boot-Abgleich (#49) nach `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED`. */
class BootArbeit(context: Context, params: WorkerParameters) : VigilWorker(context, params) {
    override val name: String = "Boot-Abgleich"

    override fun lauf(l: Laufzeit): String = l.boot(inputData.getString(Takte.ANLASS) ?: "Neustart")
}

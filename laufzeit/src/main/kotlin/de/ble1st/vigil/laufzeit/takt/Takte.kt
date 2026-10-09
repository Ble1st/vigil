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
import de.ble1st.vigil.laufzeit.Laufzeit
import de.ble1st.vigil.laufzeit.LaufzeitWirt
import java.util.concurrent.TimeUnit

/**
 * **Die drei Worker-Takte und die Boot-Arbeit** (Plan §2.8; Warden hatte 7 Alarmketten + JobScheduler, Inventur §5):
 * 6 h ([SechsStundenLauf]), 24 h ([TagesLauf]), 7 d ([WochenLauf]) – periodisch, `KEEP` (ein Neuplanen verschiebt
 * nichts), keine Bedingungen; dazu die beschleunigte Einmal-Arbeit [BootArbeit]. Die Alarme (Neustart-Termine,
 * Funk-Auto-Aus, SIM-Frist) kommen in M5. WorkManager nur hier (Plan §6.4 Regel 5).
 */
object Takte {
    const val SECHS_STUNDEN: String = "vigil_6h"
    const val TAG: String = "vigil_24h"
    const val WOCHE: String = "vigil_7d"
    const val BOOT: String = "vigil_boot"
    const val ANLASS: String = "anlass"

    /** Alle drei Takte planen (idempotent; Prozessstart und Boot-Abgleich). Liefert eine Kurzbeschreibung. */
    fun planen(context: Context): String {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            SECHS_STUNDEN,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SechsStundenLauf>(STUNDEN_6, TimeUnit.HOURS).build(),
        )
        wm.enqueueUniquePeriodicWork(
            TAG,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TagesLauf>(STUNDEN_24, TimeUnit.HOURS).build(),
        )
        wm.enqueueUniquePeriodicWork(
            WOCHE,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WochenLauf>(TAGE_7, TimeUnit.DAYS).build(),
        )
        return "Takte 6 h, 24 h, 7 d geplant (KEEP)"
    }

    /** Boot-Abgleich als beschleunigte Einmal-Arbeit (ersetzt eine noch wartende). */
    fun bootAbgleich(context: Context, anlass: String) {
        val arbeit = OneTimeWorkRequestBuilder<BootArbeit>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(ANLASS to anlass))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(BOOT, ExistingWorkPolicy.REPLACE, arbeit)
    }

    private const val STUNDEN_6 = 6L
    private const val STUNDEN_24 = 24L
    private const val TAGE_7 = 7L
}

/**
 * Gemeinsame Hülle der Vigil-Worker: holt die [Laufzeit] der Application und führt [lauf] **auf dem Strang** aus
 * (höchstens [FRIST_MS]; WorkManager gibt 10 min). Ohne Laufzeit (nicht verdrahtet) ⇒ `failure`.
 * `CoroutineWorker` (V-16): `doWork` ist suspend und ruft die suspend-Variante `strang.warten` – die frühere
 * `runBlocking`-Brücke auf dem Worker-Faden entfällt.
 */
abstract class VigilWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    abstract val name: String

    abstract fun lauf(l: Laufzeit): String

    override suspend fun doWork(): Result {
        val l = (applicationContext as? LaufzeitWirt)?.laufzeit ?: return Result.failure()
        val text = l.strang.warten(FRIST_MS) { lauf(l) }
        Log.i(LOG, "$name: ${text ?: "Frist überschritten oder gescheitert"}")
        return if (text != null) Result.success() else Result.retry()
    }

    private companion object {
        const val FRIST_MS = 9 * 60_000L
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

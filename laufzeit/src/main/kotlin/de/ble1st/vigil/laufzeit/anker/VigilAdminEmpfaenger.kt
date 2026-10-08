package de.ble1st.vigil.laufzeit.anker

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import android.os.SystemClock
import android.os.UserHandle
import android.util.Log
import de.ble1st.vigil.laufzeit.LaufzeitWirt

/**
 * **Device-Admin-Rückrufe** (Plan §2.8, Inventur #53): `:app/VigilDeviceAdminReceiver` erbt von hier (sein
 * Komponentenname ist nach dem Provisioning fest). Jeder Rückruf wird **nur eingereiht** – als [Systemereignis] auf
 * den Strang; ausgewertet wird ab Dl. 2 (Sicherheitsprotokoll) bzw. M5 (Fehlversuche, Displaysperre, Kiosk, Übernahme).
 * Keine Logik, kein Binder-Aufruf auf dem Hauptfaden.
 */
abstract class VigilAdminEmpfaenger : DeviceAdminReceiver() {
    private fun einreihen(context: Context, signal: Signal, zusatz: Map<String, String> = emptyMap()) {
        val e = Systemereignis(signal, System.currentTimeMillis(), SystemClock.elapsedRealtime(), zusatz)
        // Nur einreihen: die Laufzeit (Dienste, Dateien, Keystore) entsteht erst auf dem Strang (ANR-Schutz).
        val wirt = context.applicationContext as? LaufzeitWirt
        if (wirt == null) {
            Log.w(TAG, "ohne Laufzeit: $signal")
            return
        }
        wirt.strang.einreihen { wirt.laufzeit.verteiler.verteilen(e) }
    }

    override fun onEnabled(context: Context, intent: Intent) = einreihen(context, Signal.ADMIN_AKTIV)

    override fun onPasswordFailed(context: Context, intent: Intent, user: UserHandle) =
        einreihen(context, Signal.PASSWORT_FALSCH)

    override fun onPasswordSucceeded(context: Context, intent: Intent, user: UserHandle) =
        einreihen(context, Signal.PASSWORT_RICHTIG)

    override fun onPasswordChanged(context: Context, intent: Intent, user: UserHandle) =
        einreihen(context, Signal.PASSWORT_GEAENDERT)

    override fun onSecurityLogsAvailable(context: Context, intent: Intent) =
        einreihen(context, Signal.SICHERHEITSPROTOKOLL)

    override fun onNetworkLogsAvailable(context: Context, intent: Intent, batchToken: Long, networkLogsCount: Int) =
        einreihen(
            context,
            Signal.NETZPROTOKOLL,
            mapOf(NETZ_ANZAHL to networkLogsCount.toString(), NETZ_TOKEN to batchToken.toString()),
        )

    override fun onLockTaskModeEntering(context: Context, intent: Intent, pkg: String) =
        einreihen(context, Signal.SPERRMODUS_EIN, mapOf("paket" to pkg))

    override fun onLockTaskModeExiting(context: Context, intent: Intent) = einreihen(context, Signal.SPERRMODUS_AUS)

    override fun onTransferOwnershipComplete(context: Context, bundle: PersistableBundle?) =
        einreihen(context, Signal.UEBERTRAGUNG_FERTIG)

    companion object {
        private const val TAG = "VigilAdmin"

        /** Zusatz des Signals `NETZPROTOKOLL` (#58): Anzahl und Batch-Token für `retrieveNetworkLogs`. */
        const val NETZ_ANZAHL: String = "anzahl"
        const val NETZ_TOKEN: String = "token"
    }
}

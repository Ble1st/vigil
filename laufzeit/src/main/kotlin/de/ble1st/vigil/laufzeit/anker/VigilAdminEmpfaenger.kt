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
        val verteiler = (context.applicationContext as? LaufzeitWirt)?.laufzeit?.verteiler
        if (verteiler != null) verteiler.einreihen(e) else Log.w(TAG, "ohne Laufzeit: $signal")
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
        einreihen(context, Signal.NETZPROTOKOLL, mapOf("anzahl" to networkLogsCount.toString()))

    override fun onLockTaskModeEntering(context: Context, intent: Intent, pkg: String) =
        einreihen(context, Signal.SPERRMODUS_EIN, mapOf("paket" to pkg))

    override fun onLockTaskModeExiting(context: Context, intent: Intent) = einreihen(context, Signal.SPERRMODUS_AUS)

    override fun onTransferOwnershipComplete(context: Context, bundle: PersistableBundle?) =
        einreihen(context, Signal.UEBERTRAGUNG_FERTIG)

    private companion object {
        const val TAG = "VigilAdmin"
    }
}

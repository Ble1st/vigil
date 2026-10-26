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
abstract class VigilAdminEmpfaenger : AdminNutzerEmpfaenger() {
    override fun onEnabled(context: Context, intent: Intent) = einreihen(context, Signal.ADMIN_AKTIV)

    /** W-02: Rollenverlust (`dpm remove-active-admin`, Werkseinstellung-Teilpfade) ist ein GEFAHR-Ereignis. */
    override fun onDisabled(context: Context, intent: Intent) = einreihen(context, Signal.ADMIN_DEAKTIVIERT)

    /** W-02: Der Versuch, die Verwaltung zu deaktivieren, wird gemeldet; die Rückfrage selbst bleibt ohne Text. */
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence? {
        einreihen(context, Signal.ADMIN_DEAKTIVIERUNG_ANGEFRAGT)
        return null
    }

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

    /**
     * N16: Android meldet ein wartendes Systemupdate (Device Owner, API 26); [receivedTime] ist die Wanduhr beim
     * ersten Eintreffen (`-1` = keins mehr). Der Patchstand-Wächter liest den Stand selbst (`getPendingSystemUpdate`).
     */
    override fun onSystemUpdatePending(context: Context, intent: Intent, receivedTime: Long) =
        einreihen(context, Signal.SYSTEMUPDATE, mapOf(UPDATE_SEIT to receivedTime.toString()))

    override fun onTransferOwnershipComplete(context: Context, bundle: PersistableBundle?) =
        einreihen(context, Signal.UEBERTRAGUNG_FERTIG)

    companion object {
        /** Zusatz des Signals `NETZPROTOKOLL` (#58): Anzahl und Batch-Token für `retrieveNetworkLogs`. */
        const val NETZ_ANZAHL: String = "anzahl"
        const val NETZ_TOKEN: String = "token"

        /** Zusatz des Signals `SYSTEMUPDATE` (N16): Wanduhr in ms, seit der das Update wartet. */
        const val UPDATE_SEIT: String = "seit"
    }
}

/**
 * Basis von [VigilAdminEmpfaenger] (hält dessen Rückrufe unter der Funktionsgrenze): das gemeinsame Einreihen und die
 * Rückrufe zu Nutzern und Passwort. Gleiche Regeln – nur einreihen, keine Logik, kein Binder-Aufruf.
 */
abstract class AdminNutzerEmpfaenger : DeviceAdminReceiver() {
    protected fun einreihen(context: Context, signal: Signal, zusatz: Map<String, String> = emptyMap()) {
        val e = Systemereignis(signal, System.currentTimeMillis(), SystemClock.elapsedRealtime(), zusatz)
        // V-B1 Nebenbefund (1.1.9): ein Rückruf zwischen Entsperrung und ACTION_USER_UNLOCKED (etwa der Lock Task der
        // Kiosk-Fläche gleich nach dem Neustart) holt den wartenden Prozessstart zuerst nach – sonst stünde sein
        // Signal vor der Startroutine und fände keine Leser. Sonst ohne Wirkung, nie blockierend. W-B3 (1.1.10): der
        // Device-Admin-Empfänger ist nicht directBootAware – Android stellt ihm erst ab RUNNING_UNLOCKING zu.
        Direktstart.nachholen(context, "Device-Admin-Rückruf", ceKomponente = true)
        // Nur einreihen: die Laufzeit (Dienste, Dateien, Keystore) entsteht erst auf dem Strang (ANR-Schutz).
        val wirt = context.applicationContext as? LaufzeitWirt
        if (wirt == null) {
            Log.w(TAG, "ohne Laufzeit: $signal")
            return
        }
        wirt.strang.einreihen { wirt.laufzeit.verteiler.verteilen(e) }
    }

    /** W-11: Ein neuer Nutzer oder ein neues Profil (auch Arbeits- oder Privatprofil) ist ein Fakt, kein Rauschen. */
    override fun onUserAdded(context: Context, intent: Intent, addedUser: UserHandle) =
        einreihen(context, Signal.NUTZER_NEU)

    override fun onPasswordFailed(context: Context, intent: Intent, user: UserHandle) =
        einreihen(context, Signal.PASSWORT_FALSCH)

    override fun onPasswordSucceeded(context: Context, intent: Intent, user: UserHandle) =
        einreihen(context, Signal.PASSWORT_RICHTIG)

    override fun onPasswordChanged(context: Context, intent: Intent, user: UserHandle) =
        einreihen(context, Signal.PASSWORT_GEAENDERT)
}

private const val TAG = "VigilAdmin"

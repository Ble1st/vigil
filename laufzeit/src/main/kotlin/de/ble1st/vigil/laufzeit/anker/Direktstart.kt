package de.ble1st.vigil.laufzeit.anker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * **Direktstart** (Direct Boot, N14 Befund B-1): Seit der [RichtlinienEmpfaenger] `directBootAware` ist, kann
 * Android den Prozess **vor** der ersten Entsperrung starten. Dann ist der Credential-Encrypted-Speicher gesperrt –
 * die Dienste (Protokoll, Soll, Keystore-Schlüssel, Strang-Arbeit) dürfen nicht entstehen, sonst scheitern sie oder
 * richten Schaden an (eine „fehlende“ Protokolldatei ist keine leere). Was in diesem Zustand laufen darf, ist allein
 * das Schreiben in den DE-Puffer ([RichtlinienEmpfaenger]).
 *
 * [nachEntsperren] verschiebt deshalb den Prozessstart der Application bis `ACTION_USER_UNLOCKED` (nur an
 * dynamisch registrierte Empfänger gesendet, daher hier und nicht im Manifest; Registrierung nur in `:laufzeit`,
 * Plan §6.4 Regel 5). Entsperrt ⇒ sofort, wie bisher.
 */
object Direktstart {
    private const val TAG = "VigilDirektstart"

    /** Ist der Nutzer entsperrt (CE-Speicher verfügbar)? Unlesbar ⇒ `false` (fail-closed: nichts aus dem CE). */
    fun entsperrt(context: Context): Boolean = runCatching {
        context.getSystemService(UserManager::class.java)?.isUserUnlocked == true
    }.getOrDefault(false)

    /**
     * [start] sofort (entsperrt) oder genau einmal beim ersten `ACTION_USER_UNLOCKED` – auf dem Hauptfaden wie
     * `Application.onCreate`. Entsperrt der Nutzer zwischen Prüfung und Anmeldung, fängt die zweite Prüfung es ab.
     */
    fun nachEntsperren(context: Context, start: () -> Unit) {
        if (entsperrt(context)) {
            start()
            return
        }
        Log.i(TAG, "Prozess im Direktstart: Start bis zur Entsperrung verschoben")
        val app = context.applicationContext
        val einmal = AtomicBoolean(false)
        val empfaenger = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.action != Intent.ACTION_USER_UNLOCKED || !einmal.compareAndSet(false, true)) return
                runCatching { app.unregisterReceiver(this) }
                Log.i(TAG, "Nutzer entsperrt: Prozessstart nachgeholt")
                start()
            }
        }
        app.registerReceiver(empfaenger, IntentFilter(Intent.ACTION_USER_UNLOCKED), Context.RECEIVER_NOT_EXPORTED)
        if (entsperrt(context) && einmal.compareAndSet(false, true)) {
            runCatching { app.unregisterReceiver(empfaenger) }
            start()
        }
    }
}

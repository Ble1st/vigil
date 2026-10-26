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
 *
 * **V-B1 Nebenbefund (Emulator-Feature-Test 9, 1.1.9): der verschobene Start kam zu spät.** Android entsperrt den
 * Nutzer, bindet sofort den Prozessanker (`VigilAdminService`, nicht `directBootAware`, Bindung „unlock-user“) und
 * startet den Startbildschirm – **erst danach** erreicht `ACTION_USER_UNLOCKED` den dynamischen Empfänger (Logcat
 * `emutest17/lc/k3-lauf1.log`: Anker gebunden 15:25:54,39, „Prozessstart nachgeholt“ 54,61). Die Signale des Ankers
 * (`ANKER_GEBUNDEN`, Netz, USB- und SIM-Grundlinie) standen so **vor** der Startroutine auf dem Strang und fanden noch
 * keine angemeldeten Leser – sie gingen verloren (der Wachhund sah die Ankerbindung im Boot-Weg nie: „schon früh
 * gezählt“ fehlte, bei ausgeschaltetem Kiosk fehlte der Zählschritt ganz). Im normalen Start reiht `onCreate` der
 * Application die Startroutine immer **zuerst** ein. [nachholen] stellt diese Reihenfolge auch im Direktstart her:
 * jede CE-Komponente, die nach der Entsperrung, aber vor dem Broadcast entsteht (Prozessanker, Device-Admin- und
 * Richtlinien-Empfänger, Kiosk-Fläche), holt den wartenden Start zuerst nach – genau einmal, danach ohne Wirkung.
 */
object Direktstart {
    private const val TAG = "VigilDirektstart"

    /** Der wartende Start (Direktstart, noch nicht entsperrt gemeldet) – `null` = keiner wartet. Nur Hauptfaden. */
    @Volatile
    private var offen: Offen? = null

    private class Offen(
        val app: Context,
        val einmal: AtomicBoolean,
        val empfaenger: BroadcastReceiver,
        val start: () -> Unit,
    )

    /** Ist der Nutzer entsperrt (CE-Speicher verfügbar)? Unlesbar ⇒ `false` (fail-closed: nichts aus dem CE). */
    fun entsperrt(context: Context): Boolean = runCatching {
        context.getSystemService(UserManager::class.java)?.isUserUnlocked == true
    }.getOrDefault(false)

    /**
     * [start] sofort (entsperrt) oder genau einmal beim ersten `ACTION_USER_UNLOCKED` – auf dem Hauptfaden wie
     * `Application.onCreate`. Entsperrt der Nutzer zwischen Prüfung und Anmeldung, fängt die zweite Prüfung es ab.
     * Bis dahin kann [nachholen] den Start vorziehen (V-B1, 1.1.9).
     */
    fun nachEntsperren(context: Context, start: () -> Unit) {
        if (entsperrt(context)) {
            start()
            return
        }
        Log.i(TAG, "Prozess im Direktstart: Start bis zur Entsperrung verschoben")
        val app = context.applicationContext
        lateinit var wartend: Offen
        val empfaenger = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.action != Intent.ACTION_USER_UNLOCKED) return
                ausfuehren(wartend, "Nutzer entsperrt: Prozessstart nachgeholt")
            }
        }
        wartend = Offen(app, AtomicBoolean(false), empfaenger, start)
        offen = wartend
        app.registerReceiver(empfaenger, IntentFilter(Intent.ACTION_USER_UNLOCKED), Context.RECEIVER_NOT_EXPORTED)
        if (entsperrt(context)) ausfuehren(wartend, null)
    }

    /**
     * **V-B1 (1.1.9):** Wartet ein Start und ist der Nutzer jetzt entsperrt, läuft er **sofort** ([wer] nennt im Log,
     * wer ihn vorzog) – bevor der Aufrufer etwas auf den Strang reiht. `true` = eben nachgeholt; `false` = nichts
     * wartete, schon gelaufen oder noch gesperrt (dann bleibt alles wie bisher: kein CE-Zugriff). Auf dem Hauptfaden
     * aufrufen (Komponenten-`onCreate`, `onReceive`), wie der Empfänger von `ACTION_USER_UNLOCKED`.
     */
    fun nachholen(context: Context, wer: String): Boolean {
        val o = offen
        return o != null && entsperrt(context) && ausfuehren(o, "Nutzer entsperrt: Prozessstart vor $wer nachgeholt")
    }

    /** [o] genau einmal ausführen und seinen Empfänger abmelden; [text] `null` = ohne Logzeile. */
    private fun ausfuehren(o: Offen, text: String?): Boolean {
        if (!o.einmal.compareAndSet(false, true)) return false
        if (offen === o) offen = null
        runCatching { o.app.unregisterReceiver(o.empfaenger) }
        text?.let { Log.i(TAG, it) }
        o.start()
        return true
    }
}

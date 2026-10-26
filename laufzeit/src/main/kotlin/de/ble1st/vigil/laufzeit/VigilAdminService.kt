package de.ble1st.vigil.laufzeit

import android.app.admin.DeviceAdminService
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.laufzeit.anker.Anker
import de.ble1st.vigil.laufzeit.anker.Direktstart
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * **Prozessanker** (Plan §2.8, Inventur #51/#52; E-4: nur `DeviceAdminService`, kein Vordergrunddienst): Das System
 * bindet diesen Dienst, solange Vigil Device Owner ist, und hält damit den Prozess am Leben. In [onCreate] meldet
 * er über den [Anker] alle dynamischen Empfänger und Beobachter an, in [onDestroy] wieder ab. Jeder Empfang geht
 * nur als [Systemereignis] an den `Verteiler` der [Laufzeit] (Strang) – keine Logik hier.
 */
class VigilAdminService : DeviceAdminService() {
    private var anker: Anker? = null

    /** Für Tests und Debug: wie viele Empfänger/Beobachter gerade angemeldet sind. */
    val angemeldet: Pair<Int, Int> get() = anker?.let { it.empfaengerZahl to it.beobachterZahl } ?: (0 to 0)

    override fun onCreate() {
        super.onCreate()
        // V-B1 Nebenbefund (1.1.9): im Direktstart bindet Android den Anker gleich nach der Entsperrung, vor
        // ACTION_USER_UNLOCKED – den wartenden Prozessstart zuerst nachholen, damit die Startroutine (und mit ihr die
        // Anmeldung der Leser) vor den Signalen dieses Ankers auf dem Strang steht. Sonst ohne Wirkung. W-B3 (1.1.10):
        // Android bindet ihn schon in RUNNING_UNLOCKING (isUserUnlocked() noch false) – der Anker ist nicht
        // directBootAware, dass er entsteht, belegt den offenen CE-Speicher.
        Direktstart.nachholen(this, "Prozessanker", ceKomponente = true)
        // Die Laufzeit (Dienste, Dateien, Keystore) entsteht erst auf dem Strang – nie hier auf dem Hauptfaden.
        val wirt = applicationContext as? LaufzeitWirt
        val ziel: (Systemereignis) -> Unit = if (wirt != null) {
            { e -> wirt.strang.einreihen { wirt.laufzeit.verteiler.verteilen(e) } }
        } else {
            { e -> Log.w(TAG, "ohne Laufzeit: ${e.signal}") }
        }
        // #37: Herunterfahren auf dem Strang abwarten (höchstens HERUNTERFAHREN_MS), sonst fehlt die Shutdown-Marke.
        // V-16: `strang.warten` ist suspend; der goAsync-Faden wartet mit einer Latch (kein `runBlocking`).
        val dringend: ((Systemereignis) -> Unit)? = wirt?.let { w ->
            { e ->
                // Die Shutdown-Marke zuerst und direkt auf diesem Faden: der Strang kann hinter blockierender Arbeit
                // stehen (Nachlesen, Netztests), und dann sprengte die 3-s-Frist den Wartevorgang vor der Marke.
                if (e.signal == Signal.HERUNTERFAHREN) {
                    val ok = runCatching { w.laufzeit.ablaeufe.waechter.herunterfahren() }.getOrDefault(false)
                    Log.i(TAG, "Shutdown-Marke direkt: ${if (ok) "gesetzt" else "nicht gesetzt"}")
                }
                val fertig = CountDownLatch(1)
                w.strang.einreihen {
                    try {
                        w.laufzeit.verteiler.verteilen(e)
                    } finally {
                        fertig.countDown()
                    }
                }
                fertig.await(HERUNTERFAHREN_MS, TimeUnit.MILLISECONDS)
            }
        }
        anker = Anker(ziel, dringend).also { it.anmelden(this) }
        // #47 Wachhund: nur die **erste** Bindung je Prozess zählt (M6-D1 Befund 2: beim Kiosk-Start/-Ende bindet das
        // System den Anker neu, ohne dass der Prozess neu startet – das ist kein Prozessstart).
        if (Prozessmarke.ersteBindung()) {
            ziel(Systemereignis(Signal.ANKER_GEBUNDEN, System.currentTimeMillis(), SystemClock.elapsedRealtime()))
        }
        Log.i(TAG, "Prozessanker gebunden: Empfänger/Beobachter ${angemeldet.first}/${angemeldet.second}")
    }

    override fun onDestroy() {
        anker?.abmelden(this)
        anker = null
        Log.i(TAG, "Prozessanker gelöst")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "VigilAnker"
        const val HERUNTERFAHREN_MS = 3_000L
    }
}

/**
 * **Prozessmarke des Wachhunds** (#47, M6-D1 Befund 2): `true` genau beim ersten Aufruf in diesem Prozess. Eine
 * statische Marke lebt so lange wie der Prozess (gleiche PID); ein neuer Prozess beginnt wieder mit `false`.
 */
object Prozessmarke {
    private val gebunden = java.util.concurrent.atomic.AtomicBoolean(false)

    fun ersteBindung(): Boolean = gebunden.compareAndSet(false, true)

    /** Nur für Tests: wie ein neuer Prozess. */
    internal fun zuruecksetzen() = gebunden.set(false)
}

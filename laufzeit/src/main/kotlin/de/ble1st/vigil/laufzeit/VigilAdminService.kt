package de.ble1st.vigil.laufzeit

import android.app.admin.DeviceAdminService
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.laufzeit.anker.Anker
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis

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
        val laufzeit = (applicationContext as? LaufzeitWirt)?.laufzeit
        val verteiler = laufzeit?.verteiler
        val ziel: (Systemereignis) -> Unit = verteiler?.let { v -> v::einreihen }
            ?: { e -> Log.w(TAG, "ohne Laufzeit: ${e.signal}") }
        // #37: Herunterfahren auf dem Strang abwarten (höchstens HERUNTERFAHREN_MS), sonst fehlt die Shutdown-Marke.
        val dringend: ((Systemereignis) -> Unit)? = laufzeit?.let { l ->
            { e -> l.strang.warten(HERUNTERFAHREN_MS) { l.verteiler.verteilen(e) } }
        }
        anker = Anker(ziel, dringend).also { it.anmelden(this) }
        // #47 Wachhund: jede Bindung zählt (nur bei aktivem Kiosk mehr als eine Zahl, kern/automatik/Wachhund).
        ziel(Systemereignis(Signal.ANKER_GEBUNDEN, System.currentTimeMillis(), SystemClock.elapsedRealtime()))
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

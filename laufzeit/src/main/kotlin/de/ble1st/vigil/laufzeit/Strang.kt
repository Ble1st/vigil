package de.ble1st.vigil.laufzeit

import android.util.Log
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Strang
import de.ble1st.vigil.kern.reaktion.Melder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * **Der eine Strang** (Plan §2.8, Warden `sentinel/RegelAusfuehrer.kt`): FIFO auf genau einem Hintergrundfaden
 * „VigilStrang“, nie der Hauptfaden. Alle Pipeline-, Änderungs- und Startaufgaben laufen hier nacheinander.
 * Eine Ausnahme in einer Aufgabe beendet den Strang nicht (sie wird geloggt, die nächste Aufgabe läuft).
 *
 * M2: ein `Executor` mit einem Faden; ab M4 ggf. `Dispatchers.Default.limitedParallelism(1)` – der Port bleibt.
 */
class EinStrang : Strang {
    private val faden: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, NAME) }

    override fun einreihen(aufgabe: () -> Unit) {
        faden.execute {
            runCatching(aufgabe).onFailure { Log.e(TAG, "Aufgabe gescheitert: ${it.javaClass.simpleName}", it) }
        }
    }

    private companion object {
        const val NAME = "VigilStrang"
        const val TAG = "VigilStrang"
    }
}

/**
 * Übergangs-Melder **bis M4** (Kanäle, `VISIBILITY_PRIVATE`): schreibt nur ins Logcat, keine Benachrichtigung,
 * kein Kanal (Plan §6.4 Regel 3 bleibt unberührt). Das Protokoll hat jedes Ereignis und jeden Ausfall ohnehin.
 */
class LogMelder : Melder {
    override fun melden(ereignis: Ereignis, stufe: Meldestufe) {
        Log.w(TAG, "Meldung $stufe: ${ereignis.art} (${ereignis.quelle})")
    }

    override fun ausfall(befund: Waechterbefund) {
        Log.w(TAG, "Ausfall: ${befund.quelle}: ${befund.text}")
    }

    private companion object {
        const val TAG = "VigilMelder"
    }
}

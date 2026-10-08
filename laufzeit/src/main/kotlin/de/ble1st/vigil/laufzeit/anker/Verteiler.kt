package de.ble1st.vigil.laufzeit.anker

import android.util.Log
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ports.Strang
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

/** Ein Leser (Wächter, ab Dl. 2/3) oder Automat (M5), der Systemereignisse auf dem Strang bekommt. */
fun interface Signalleser {
    fun empfangen(e: Systemereignis)
}

/**
 * **Verteiler** der System-Signale (Plan §2.5): Empfänger, Beobachter und DAR-Rückrufe tun nichts außer
 * [einreihen]; auf dem einen Strang zählt [verteilen] das Signal, schreibt eine Logzeile und gibt es an die
 * angemeldeten [Signalleser] weiter. Drei Signale erzeugen schon jetzt ihre Ereignisart (Plan §5.5):
 * `BILDSCHIRM_AUS` und `ENTSPERRT` hier, `GESTARTET` über [ereignis] aus dem Boot-Abgleich.
 *
 * @param erzeugen reicht ein Ereignis in die Pipeline (`Ereignisse.verarbeiten`, schon auf dem Strang).
 */
class Verteiler(private val strang: Strang, private val erzeugen: (Ereignis) -> Unit) {
    private val signale = ConcurrentHashMap<Signal, AtomicLong>()
    private val erzeugt = ConcurrentHashMap<Ereignisart, AtomicLong>()
    private val leser = CopyOnWriteArrayList<Signalleser>()

    fun anmelden(l: Signalleser) {
        leser += l
    }

    /** Von jedem Faden (Empfänger, Beobachter, Binder): nur einreihen. */
    fun einreihen(e: Systemereignis) = strang.einreihen { verteilen(e) }

    /** Auf dem Strang: zählen, loggen, Ereignisart erzeugen (falls eine), an die Leser geben. */
    fun verteilen(e: Systemereignis) {
        signale.getOrPut(e.signal) { AtomicLong() }.incrementAndGet()
        Log.i(TAG, "Signal ${e.signal}${if (e.zusatz.isEmpty()) "" else " ${e.zusatz}"}")
        when (e.signal) {
            Signal.BILDSCHIRM_AUS -> ereignis(Ereignis(Ereignisart.BILDSCHIRM_AUS, e.wandMs, e.laufMs, QUELLE))
            Signal.ENTSPERRT -> ereignis(Ereignis(Ereignisart.ENTSPERRT, e.wandMs, e.laufMs, QUELLE))
            else -> Unit
        }
        leser.forEach { l ->
            runCatching { l.empfangen(e) }.onFailure { Log.w(TAG, "Leser: ${it.javaClass.simpleName}") }
        }
    }

    /** Ein Ereignis in die Pipeline geben und zählen (auf dem Strang aufrufen). */
    fun ereignis(e: Ereignis) {
        zaehlen(e)
        erzeugen(e)
    }

    /** Nur zählen (wenn der Aufrufer die Pipeline selbst ruft, um ihr Ergebnis zu sehen – E-72). */
    fun zaehlen(e: Ereignis) {
        erzeugt.getOrPut(e.art) { AtomicLong() }.incrementAndGet()
    }

    /** Zähler je Signal (Debug, Tests). */
    fun signalzaehler(): Map<Signal, Long> = signale.mapValues { it.value.get() }

    /** Zähler je erzeugter Ereignisart (Debug, Tests). */
    fun ereigniszaehler(): Map<Ereignisart, Long> = erzeugt.mapValues { it.value.get() }

    companion object {
        const val QUELLE: String = "Systemsignal"
        private const val TAG = "VigilSignal"
    }
}

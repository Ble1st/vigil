package de.ble1st.vigil

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelschritt
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.laufzeit.kachel.Kachelbedienung

/**
 * Die [Kachelbedienung] der Kacheln in `:laufzeit` über die [Dienste]: Lesen und Verschärfen laufen auf dem einen
 * Strang (Binder, Dateien, Protokoll), nie in `onClick` auf dem Hauptfaden; die Rückrufe kommen auf dem Hauptfaden
 * zurück. Die Logik steht in `kern/aenderung/Kachelschalter`.
 */
class Kacheldienst(private val d: Dienste, private val app: Context) : Kachelbedienung {
    private val haupt = Handler(Looper.getMainLooper())

    override fun stand(art: Kachelart, fertig: (Kachelstand) -> Unit) = d.strang.einreihen {
        val s = runCatching { d.kachelschalter.stand(art) }.getOrDefault(Kachelstand.NICHT_VERFUEGBAR)
        haupt.post { fertig(s) }
    }

    override fun antippen(art: Kachelart, fertig: (Kachelschritt) -> Unit) = d.strang.einreihen {
        val s = runCatching { d.kachelschalter.antippen(art) }.getOrDefault(Kachelschritt.NichtVerfuegbar)
        if (s is Kachelschritt.Verschaerft) Log.i(TAG, "Kachel $art verschärft: ${s.ergebnis.javaClass.simpleName}")
        haupt.post { fertig(s) }
    }

    override fun entschaerfen(art: Kachelart): Intent = KachelEntschaerfenActivity.intent(app, art)

    private companion object {
        const val TAG = "Vigil"
    }
}

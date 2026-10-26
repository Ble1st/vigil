package de.ble1st.vigil

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelschritt
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.kern.ereignis.Waechterbefund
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
        if (s is Kachelschritt.Verschaerft) {
            Log.i(TAG, "Kachel $art verschärft: ${s.ergebnis.javaClass.simpleName}")
            gescheitert(s.ergebnis)?.let { grund -> warnen(art, grund) }
        }
        haupt.post { fertig(s) }
    }

    /**
     * E-57: Eine gescheiterte Kachel-Verschärfung (Selbsttest, Prüfstelle, Rücklesen …) wird als WARNUNG gemeldet
     * (Kanal `warnungen`) und steht im Protokoll – als Ausfall-Befund über die Pipeline, keine Ereignisart.
     */
    private fun warnen(art: Kachelart, grund: String) {
        val text = if (art == Kachelart.KIOSK) {
            "Kiosk über die Kachel verweigert: $grund"
        } else {
            "Sperren über die Kachel gescheitert: $grund"
        }
        d.ereignisse.befund(Waechterbefund(quelle(art), Befundart.AUSFALL, text, d.uhr.wandMs(), d.uhr.laufMs()))
    }

    override fun entschaerfen(art: Kachelart): Intent = KachelEntschaerfenActivity.intent(app, art)

    /**
     * M6: Kiosk über die Kachel eingeschaltet ⇒ der Kiosk-Bildschirm öffnet (er heftet an). U-B1 (1.1.8): als
     * Startbildschirm, sobald der Alias aktiv ist (`KioskActivity.zeigenIntent`) – dieselbe eine Fläche wie nach
     * „Home“.
     */
    override fun nachVerschaerfen(art: Kachelart): Intent? =
        if (art == Kachelart.KIOSK) KioskActivity.zeigenIntent(app) else null

    /** Leihnutzer-Kachel: die Seite „Leihnutzer“ (Meldeziel), dort Start mit PIN; P-B1 (1.1.6): Launcher-Form. */
    override fun leihnutzer(): Intent = MainActivity.intent(app, Meldeziel.LEIHNUTZER)

    private companion object {
        const val TAG = "Vigil"

        fun quelle(art: Kachelart): String = when (art) {
            Kachelart.USB_UEBERTRAGUNG -> "Kachel USB-Übertragung"
            Kachelart.NEUSTART -> "Kachel Neustart"
            Kachelart.KIOSK -> "Kachel Kiosk"
        }

        /** Grund, wenn die Verschärfung nicht bestätigt wirkt; `null` = gesetzt und rückgelesen. */
        fun gescheitert(e: Ergebnis): String? = when (e) {
            is Ergebnis.Ausgefuehrt -> if (e.sollBestaetigt) null else "Rücklesen bestätigt die Sperre nicht"
            is Ergebnis.Verweigert ->
                listOf(e.grund, e.codes.joinToString()).filter { it.isNotEmpty() }.joinToString(" – ")
            is Ergebnis.Abgebrochen -> e.grund
            is Ergebnis.BrauchtBestaetigung -> "Rückfrage der Prüfstelle (nur in der App möglich)"
            is Ergebnis.BrauchtFrischePin -> "PIN nötig (nur in der App möglich)"
        }
    }
}

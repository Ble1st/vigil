package de.ble1st.vigil

import android.content.Context
import android.util.Log
import de.ble1st.vigil.kern.aenderung.Kioskfortsetzung
import de.ble1st.vigil.kern.automatik.Kiosk
import de.ble1st.vigil.kern.automatik.Wachhund
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser

/**
 * **Kiosk-Betrieb** (M6, Inventur #46–#48) über die [Dienste]: Kiosk-Bildschirm zeigen, nach Neustart bzw.
 * Dienststart fortsetzen, Austritt ohne Nachweis, Wachhund. Die Regeln stehen in `kern/automatik/Kiosk` und
 * `kern/aenderung/Kioskpfad`; hier nur Verdrahtung. Auf dem Strang aufrufen (außer [zeigen]).
 */
class Kioskbetrieb(private val d: Dienste, private val app: Context) {
    /** Den Kiosk-Bildschirm zeigen (Reaktion, Kachel, Boot, Austritt) – er heftet in `onResume` an. */
    fun zeigen() = app.startActivity(KioskActivity.intent(app))

    /**
     * #48 / Dienststart / #47: Kiosk laut Zustand aktiv ⇒ Prüfstelle Kiosk-Boot, Freigabe/Restriktionen/Startbildschirm
     * nachziehen und den Kiosk-Bildschirm zeigen; ohne prüfbaren Ausstieg gelöst (Warden E-06) – Ausfall-Meldung.
     */
    fun fortsetzen(anlass: String): String = when (val f = d.aenderungen.kiosk.fortsetzen(d.fakten, anlass)) {
        Kioskfortsetzung.Aus -> "Kiosk aus"
        is Kioskfortsetzung.Unlesbar -> f.grund.also { d.gesundheit.ausfall(Waechter.KIOSK, it) }
        is Kioskfortsetzung.Geloest -> {
            d.gesundheit.ausfall(Waechter.KIOSK, "Kiosk nach $anlass gelöst: ${f.grund}")
            "gelöst: ${f.grund}"
        }
        is Kioskfortsetzung.Fortgesetzt -> {
            val gezeigt = runCatching { zeigen() }.isSuccess
            if (f.fehler.isEmpty()) d.gesundheit.erfolg(Waechter.KIOSK)
            "fortgesetzt (${f.strenge}${if (f.fehler.isEmpty()) "" else ", nicht wirksam ${f.fehler}"})" +
                if (gezeigt) ", Kiosk-Bildschirm gezeigt" else ", Kiosk-Bildschirm nicht startbar"
        }
    }

    /**
     * `onLockTaskModeExiting` (#46): Kiosk laut Zustand aktiv und **nicht** über den Pfad mit Nachweis beendet ⇒ sofort
     * wieder zeigen/anheften und eine WARNUNG (Ausfall-Befund, Kanal `warnungen`); Zustand unlesbar ⇒ nicht anheften
     * (Aussperrgefahr), Ausfall.
     */
    fun austritt(): String {
        val beendet = d.aenderungen.kiosk.austrittQuittieren()
        return when (Kiosk.nachAustritt(d.daten.kiosk.lesen(), beendet)) {
            Kiosk.Austritt.NICHTS -> "Kiosk regulär beendet"
            Kiosk.Austritt.UNLESBAR -> "Zustand nicht lesbar".also { d.gesundheit.ausfall(Waechter.KIOSK, it) }
            Kiosk.Austritt.WIEDER_ANHEFTEN -> {
                befund(Befundart.AUSFALL, "Kiosk ohne Nachweis verlassen – sofort wieder angeheftet")
                runCatching { zeigen() }
                "wieder angeheftet"
            }
        }
    }

    /**
     * #47 Wachhund: jede Bindung des Prozessankers zählt; 3 in 60 s im selben Boot ⇒ bei aktivem Kiosk Ausfall-Meldung
     * (WARNUNG) und Reparatur (fortsetzen), sonst nur eine Zustandszeile. Ohne neue Ereignisart.
     */
    fun wachhund(): String {
        val stand = d.daten.kiosk.lesen().getOrNull() ?: return "Kiosk-Zustand nicht lesbar"
        val boot = d.zustand.boot()
        val z = Wachhund.zaehlen(stand, boot, d.uhr.laufMs())
        // N15: ein Schreibfehler der Wachhund-Marke wird gemeldet (sonst läuft die 3-in-60-s-Erkennung ungesehen).
        d.daten.kiosk.schreiben(stand.copy(wachhundBoot = boot, wachhundLaufMs = z.marken))
            .onFailure { Log.w(TAG, "Wachhund-Marke nicht schreibbar: ${it.message.orEmpty()}") }
        val text = "Wachhund: ${Wachhund.SCHWELLE} Prozessstarts in 60 s"
        return when {
            !z.ausgeloest -> "Wachhund: ${z.marken.size} Prozessstart(s) in 60 s"
            stand.aktiv -> {
                d.gesundheit.ausfall(Waechter.KIOSK, "$text bei aktivem Kiosk")
                "$text bei aktivem Kiosk – ${fortsetzen("Wachhund")}"
            }
            else -> "$text (Kiosk aus, nur Zustand)".also { befund(Befundart.ZUSTAND, text) }
        }
    }

    /** Die Kiosk-Signale am Verteiler (auf dem Strang). */
    val leser: Signalleser = Signalleser { e ->
        when (e.signal) {
            Signal.SPERRMODUS_AUS -> Log.i(TAG, "Kiosk-Austritt: ${austritt()}")
            Signal.ANKER_GEBUNDEN -> Log.i(TAG, wachhund())
            else -> Unit
        }
    }

    private fun befund(art: Befundart, text: String) =
        d.ereignisse.befund(Waechterbefund(Waechter.KIOSK.titel, art, text, d.uhr.wandMs(), d.uhr.laufMs()))

    private companion object {
        const val TAG = "Vigil"
    }
}

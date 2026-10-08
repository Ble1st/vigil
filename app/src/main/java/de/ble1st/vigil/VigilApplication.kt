package de.ble1st.vigil

import android.app.Application
import de.ble1st.vigil.laufzeit.Sitzungsende

/**
 * Prozesswurzel: baut die [Dienste] genau einmal je Prozess und reiht die Startroutine auf dem einen Strang ein
 * (Protokollkette prüfen, Prüfstellen-Selbsttest; bis er bestanden ist, keine Verschärfung am Gerät). Nichts
 * Blockierendes auf dem Hauptfaden. Seit M3 meldet sie das Sitzungsende an (`FrischePin.verfallen`).
 * `VigilAdminService` und `VigilDeviceAdminReceiver` bleiben bis M4 Hüllen.
 */
class VigilApplication : Application() {
    lateinit var dienste: Dienste
        private set

    override fun onCreate() {
        super.onCreate()
        dienste = Dienste(this)
        // V-M3-06: Display aus oder Hintergrund beendet jede Frische – eine Sitzung ist nie Nachweis.
        Sitzungsende(dienste.frischePin::verfallen).anmelden(this)
        dienste.starten()
    }
}

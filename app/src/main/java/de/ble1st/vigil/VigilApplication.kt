package de.ble1st.vigil

import android.app.Application
import de.ble1st.vigil.laufzeit.Sitzungsende
import de.ble1st.vigil.laufzeit.kachel.KachelWirt
import de.ble1st.vigil.laufzeit.kachel.Kachelbedienung

/**
 * Prozesswurzel: baut die [Dienste] genau einmal je Prozess und reiht die Startroutine auf dem einen Strang ein
 * (Protokollkette prüfen, Prüfstellen-Selbsttest; bis er bestanden ist, keine Verschärfung am Gerät). Nichts
 * Blockierendes auf dem Hauptfaden. Seit M3 meldet sie das Sitzungsende an (`FrischePin.verfallen`).
 * `VigilAdminService` und `VigilDeviceAdminReceiver` bleiben bis M4 Hüllen.
 */
class VigilApplication : Application(), KachelWirt {
    lateinit var dienste: Dienste
        private set

    /** Die Kacheln in `:laufzeit` erreichen die Dienste nur über diese Schnittstelle (M3 Dl. 3). */
    override val kacheln: Kachelbedienung by lazy { Kacheldienst(dienste, this) }

    override fun onCreate() {
        super.onCreate()
        dienste = Dienste(this)
        // V-M3-06: Display aus oder Hintergrund beendet jede Frische – eine Sitzung ist nie Nachweis.
        Sitzungsende(dienste.frischePin::verfallen).anmelden(this)
        dienste.starten()
    }
}

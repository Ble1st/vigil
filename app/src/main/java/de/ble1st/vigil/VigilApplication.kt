package de.ble1st.vigil

import android.app.Application

/**
 * Prozesswurzel: baut die [Dienste] genau einmal je Prozess und reiht die Startroutine auf dem einen Strang ein
 * (Protokollkette prüfen, Prüfstellen-Selbsttest; bis er bestanden ist, keine Verschärfung am Gerät). Nichts
 * Blockierendes auf dem Hauptfaden. `VigilAdminService` und `VigilDeviceAdminReceiver` bleiben bis M4 Hüllen.
 */
class VigilApplication : Application() {
    lateinit var dienste: Dienste
        private set

    override fun onCreate() {
        super.onCreate()
        dienste = Dienste(this)
        dienste.starten()
    }
}

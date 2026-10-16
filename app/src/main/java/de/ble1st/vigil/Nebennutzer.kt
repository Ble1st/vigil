package de.ble1st.vigil

import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.util.Log
import de.ble1st.vigil.geraet.Leihnutzerschutz
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.kern.aenderung.Kachelschritt
import de.ble1st.vigil.kern.aenderung.Kachelstand
import de.ble1st.vigil.laufzeit.Laufzeit
import de.ble1st.vigil.laufzeit.VigilStrang
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.kachel.Kachelbedienung

/**
 * **Vigil im Leihnutzer** (Nebennutzer, dort nur Profile Owner): kein Betrieb – keine [Dienste], kein Protokoll, kein
 * Soll, keine Wächter, Takte oder Alarme (alles gehört dem Hauptnutzer; was hier liegt, verwirft Android beim
 * Abmelden). Es läuft nur der feste Grundschutz ([Leihnutzerschutz]) beim Prozessstart und bei `onEnabled`
 * (`ADMIN_AKTIV`), beides auf dem Strang. So stürzt nichts ab, wenn das System Prozessanker, Boot-Empfänger oder
 * Kacheln auch in diesem Nutzer startet, und nichts am Hauptnutzer-Soll ändert sich (eigener Speicher, nur lokale
 * Restriktionen des Leihnutzers).
 */
class Nebennutzer(private val app: Context, strang: VigilStrang) {
    private val schutz = Leihnutzerschutz(app)

    /** Minimale Laufzeit: der Verteiler kennt nur den Grundschutz; die Abläufe gibt es hier nicht. */
    val laufzeit: Laufzeit = Laufzeit(
        strang,
        Verteiler(strang) { e -> Log.i(TAG, "Leihnutzer: Ereignis ${e.art} verworfen (kein Betrieb)") }.also { v ->
            v.anmelden { e -> if (e.signal == Signal.ADMIN_AKTIV) einrichten("onEnabled") }
        },
    ) { error("Leihnutzer: kein Betrieb") }

    /** Kacheln im Leihnutzer: nicht verfügbar (kein Soll, kein Neustart, kein Kiosk, kein weiterer Leihnutzer). */
    val kacheln: Kachelbedienung = object : Kachelbedienung {
        override fun stand(art: Kachelart, fertig: (Kachelstand) -> Unit) = fertig(Kachelstand.NICHT_VERFUEGBAR)

        override fun antippen(art: Kachelart, fertig: (Kachelschritt) -> Unit) =
            fertig(Kachelschritt.NichtVerfuegbar)

        override fun entschaerfen(art: Kachelart): Intent = Intent(app, MainActivity::class.java)
    }

    /** Grundschutz setzen (Strang); jede Ausnahme bleibt hier – der Leihnutzer läuft auch ohne weiter. */
    fun einrichten(anlass: String) {
        val zeile = runCatching { schutz.einrichten() }.getOrElse { "Grundschutz: ${it.javaClass.simpleName}" }
        Log.i(TAG, "Leihnutzer ($anlass): $zeile")
    }

    companion object {
        private const val TAG = "VigilLeihnutzer"

        /** Läuft dieser Prozess in einem Nebennutzer? Lokal, ohne Binder (auch auf dem Hauptfaden zulässig). */
        fun erkennen(app: Context): Boolean =
            runCatching { !app.getSystemService(UserManager::class.java).isSystemUser }.getOrDefault(false)
    }
}

package de.ble1st.vigil

import android.app.Activity
import android.content.Context
import java.io.File

/**
 * **Nur Debug:** FLAG_SECURE ist wie im Release auf **jedem** Fenster an (E-50: Activities und Dialoge), lässt sich
 * für Emulator-Fotos aber global abschalten: `OberflaecheDebugReceiver` legt dazu die Marke [MARKE] an (`--es befehl
 * bildschirmschutz --ez an false`); wirksam beim nächsten Öffnen bzw. Fortsetzen einer Seite. Overlay-Ausblenden und
 * „Bedienungshilfen-sensibel“ bleiben immer an.
 */
object Fensterregeln {
    const val MARKE: String = "debug/bildschirmschutz_aus"

    fun bildschirmschutz(context: Context): Boolean = !File(context.filesDir, MARKE).exists()

    /** In `onCreate` (vor `setContent`) und `onResume` jeder Activity (Konsist „jede Activity nutzt Fensterregeln“). */
    fun anwenden(activity: Activity) = Fensterschutz.setzen(activity.window, bildschirmschutz(activity))
}

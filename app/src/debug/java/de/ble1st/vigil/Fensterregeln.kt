package de.ble1st.vigil

import android.content.Context
import java.io.File

/**
 * **Nur Debug:** FLAG_SECURE auf PIN-, Codes- und Nachweis-Seiten ist wie im Release **an**, lässt sich für
 * Emulator-Fotos aber abschalten: `OberflaecheDebugReceiver` legt dazu die Marke [MARKE] an (`--es befehl
 * bildschirmschutz --ez an false`). Overlay-Ausblenden und „Bedienungshilfen-sensibel“ bleiben immer an.
 */
object Fensterregeln {
    const val MARKE: String = "debug/bildschirmschutz_aus"

    fun bildschirmschutz(context: Context): Boolean = !File(context.filesDir, MARKE).exists()
}

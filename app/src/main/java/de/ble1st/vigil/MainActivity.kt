package de.ble1st.vigil

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * Die Haupt-Activity (Plan §3.3): alle Seiten über Navigation Compose. Sichere Fenster (FLAG_SECURE &
 * Co.) kommen mit M3; in M0 bleiben Bildschirmfotos für den Emulatortest möglich.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { VigilApp() }
    }
}

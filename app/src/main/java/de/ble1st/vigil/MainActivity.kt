package de.ble1st.vigil

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity

/**
 * Die Haupt-Activity (Plan §3.3): alle Seiten über Navigation Compose. `FragmentActivity`, weil `BiometricPrompt`
 * (androidx.biometric 1.1.0) eine braucht. Sichere Fenster setzen ab M3 die PIN-, Codes- und Nachweis-Seiten selbst
 * (`ui/nachweis/SichererBereich`); die übrigen Seiten bleiben in Dl. 1 fotografierbar.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val bedienung = (application as VigilApplication).dienste.bedienung
        setContent { VigilApp(bedienung) }
    }
}

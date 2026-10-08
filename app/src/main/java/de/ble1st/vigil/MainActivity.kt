package de.ble1st.vigil

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity

/**
 * Die Haupt-Activity (Plan §3.3): alle Seiten über Navigation Compose. `FragmentActivity`, weil `BiometricPrompt`
 * (androidx.biometric 1.1.0) eine braucht. **Sichere Fenster** (E-50): [Fensterregeln] vor dem Inhalt und bei jedem
 * Fortsetzen (der Debug-Schalter wirkt so nach Home + App); Dialoge setzen `sichereDialogEigenschaften()`.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Fensterregeln.anwenden(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val bedienung = (application as VigilApplication).dienste.bedienung
        setContent { VigilApp(bedienung) }
    }

    override fun onResume() {
        super.onResume()
        Fensterregeln.anwenden(this)
    }
}

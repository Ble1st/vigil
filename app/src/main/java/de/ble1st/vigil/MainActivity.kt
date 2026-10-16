package de.ble1st.vigil

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.ui.einstellungen.LeihnutzerGastSeite
import de.ble1st.vigil.ui.navigation.Meldungsziel

/**
 * Die Haupt-Activity (Plan §3.3): alle Seiten über Navigation Compose. `FragmentActivity`, weil `BiometricPrompt`
 * (androidx.biometric 1.1.0) eine braucht. **Sichere Fenster** (E-50): [Fensterregeln] vor dem Inhalt und bei jedem
 * Fortsetzen (der Debug-Schalter wirkt so nach Home + App); Dialoge setzen `sichereDialogEigenschaften()`.
 * Seit M4 öffnet das Antippen einer Benachrichtigung die passende Seite ([Meldeziel], auch bei laufender App).
 */
class MainActivity : FragmentActivity() {
    private var ziel by mutableStateOf<Meldungsziel?>(null)
    private var zaehler = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        Fensterregeln.anwenden(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) uebernehmen(intent)
        val anwendung = application as VigilApplication
        // Leihnutzer: Vigil hat hier keinen Betrieb – nur der Hinweis, was dieser Nutzer ist und wie es zurückgeht.
        if (anwendung.nebennutzer) {
            setContent { VigilTheme { LeihnutzerGastSeite() } }
            return
        }
        val bedienung = anwendung.dienste.bedienung
        setContent { VigilApp(bedienung, ziel) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        uebernehmen(intent)
    }

    override fun onResume() {
        super.onResume()
        Fensterregeln.anwenden(this)
    }

    private fun uebernehmen(intent: Intent?) {
        val z = intent?.getStringExtra(Meldeziel.EXTRA) ?: return
        intent.removeExtra(Meldeziel.EXTRA)
        ziel = Meldungsziel(z, ++zaehler)
    }
}

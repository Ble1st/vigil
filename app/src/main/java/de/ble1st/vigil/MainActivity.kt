package de.ble1st.vigil

import android.content.ComponentName
import android.content.Context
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
import de.ble1st.vigil.laufzeit.Appstart
import de.ble1st.vigil.ui.einstellungen.LeihnutzerGastSeite
import de.ble1st.vigil.ui.navigation.Meldungsziel

/**
 * Die Haupt-Activity (Plan §3.3): alle Seiten über Navigation Compose. `FragmentActivity`, weil `BiometricPrompt`
 * (androidx.biometric 1.1.0) eine braucht. **Sichere Fenster** (E-50): [Fensterregeln] vor dem Inhalt und bei jedem
 * Fortsetzen (der Debug-Schalter wirkt so nach Home + App); Dialoge setzen `sichereDialogEigenschaften()`.
 * Seit M4 öffnet das Antippen einer Benachrichtigung die passende Seite ([Meldeziel], auch bei laufender App).
 *
 * **P-B1 (Feature-Test 6, 1.1.6): genau eine Instanz.** Im Manifest `singleTask`: Launcher, Mitteilung, Kachel,
 * „Zuletzt verwendet“ und fremde Starts (`am start … ZIEL`) landen in **dieser** Instanz – ein Meldeziel über
 * [onNewIntent] (dort `meldezielOeffnen`: „Startseite → Ziel“), ein Start ohne Ziel lässt die offene Seite stehen.
 * Bis 1.1.5 (Standard-Startmodus) legte nach einer angetippten Mitteilung jeder Launcher-Start eine weitere Instanz
 * obenauf. Eigene Intents baut nur [intent] bzw. `Appstart` in `:laufzeit` (Launcher-Form).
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

    companion object {
        /** P-B1: der Intent auf diese Activity in Launcher-Form ([Appstart]), [ziel] = Meldeziel oder `null`. */
        fun intent(context: Context, ziel: String? = null): Intent =
            Appstart.intent(ComponentName(context, MainActivity::class.java), ziel)
    }
}

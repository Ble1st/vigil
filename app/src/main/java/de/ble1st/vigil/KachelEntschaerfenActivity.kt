package de.ble1st.vigil

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.aenderung.Kachelart
import de.ble1st.vigil.ui.nachweis.BildschirmschutzBereitstellen
import de.ble1st.vigil.ui.nachweis.KachelEntschaerfenSeite
import de.ble1st.vigil.ui.nachweis.KachelEntschaerfenViewModel

/**
 * **Entschärfen aus einer Kachel** (Plan §3.3, Warden `ui/tile/TileDisarmActivity`, Kachel-PIN-Fix f5e4d24): eine
 * schlanke Activity mit dem Inhalt aus `ui.nachweis` (`KachelEntschaerfenSeite`). Lockern (USB) und Neustart gibt
 * es nur mit **frischem** Nachweis – eine offene Sitzung zählt nie. Nicht exportiert (nur die eigene Kachel startet
 * sie per `PendingIntent`), nicht in „Zuletzt verwendet“, **nicht über der Displaysperre** (`showWhenLocked=false`;
 * startet sie dennoch bei gesperrtem Gerät, zeigt sie nur „Erst Gerät entsperren“). Sichere Fenster wie jede
 * Activity ([Fensterregeln]). Schließt sich nach Erfolg oder Abbruch.
 */
class KachelEntschaerfenActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Fensterregeln.anwenden(this)
        super.onCreate(savedInstanceState)
        val art = intent.getStringExtra(EXTRA_ART)?.let { n -> Kachelart.entries.firstOrNull { it.name == n } }
        if (art == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        val bedienung = (application as VigilApplication).dienste.bedienung
        setContent {
            VigilTheme {
                BildschirmschutzBereitstellen({ bedienung.bildschirmschutz }) {
                    // S-02: der Schlüssel hängt an der Kachelart – ein neuer Intent bekommt nie das ViewModel einer
                    // anderen Art (Neustart-Kachel vs. USB-Kachel).
                    val vm = viewModel(key = art.name) { KachelEntschaerfenViewModel(bedienung, art) }
                    KachelEntschaerfenSeite(vm) { ende ->
                        ende.text?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
                        finish()
                    }
                }
            }
        }
    }

    /**
     * S-02: Ein neuer Intent (zweite Kachel, während die Activity noch offen ist) ersetzt den alten – die Activity wird
     * mit der neuen Art neu aufgebaut, sonst entschärfte sie weiter die erste Art (Intent, Titel und ViewModel
     * gehörten zur alten Kachel). Eine ungültige Art schließt sie in [onCreate].
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onResume() {
        super.onResume()
        Fensterregeln.anwenden(this)
    }

    companion object {
        /** Name einer [Kachelart]; andere Werte schließen die Activity sofort (Allowlist). */
        const val EXTRA_ART: String = "de.ble1st.vigil.extra.KACHEL_ART"

        fun intent(context: Context, art: Kachelart): Intent =
            Intent(context, KachelEntschaerfenActivity::class.java).putExtra(EXTRA_ART, art.name)
    }
}

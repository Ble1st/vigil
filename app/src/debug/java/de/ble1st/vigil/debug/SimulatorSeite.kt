package de.ble1st.vigil.debug

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldekanal
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * **Nur Debug-Build:** Seite „Simulator (Debug)“ (Einstellungen → ganz unten). Je K-B-Ereignisart ein Knopf; der Fall
 * läuft auf dem Strang durch die echten Bewerter und die Pipeline ([Simulator]); die Seite zeigt die letzten
 * Ergebnisse (dieselbe Zeile steht im Logcat, Tag `VigilDebug`). Kanal/Meldung prüfen mit
 * `dumpsys notification --noredact`, Protokoll über die Seiten Meldungen/Protokoll.
 */
@Composable
fun SimulatorSeite(zurueck: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val d = (app as VigilApplication).dienste
    val sim = remember { Simulator(app, d) }
    val scope = rememberCoroutineScope()
    val zeilen = remember { mutableStateListOf<String>() }
    var laeuft by remember { mutableStateOf(false) }
    VigilSeite(titel = "Simulator (Debug)", zurueck = zurueck) {
        Text(
            "Synthetische Fälle durch die echten Bewerter und Automaten (alle 30 Arten). Gleiche Art binnen 60 s ⇒ " +
                "entprellt; höchstens 10 je Art und Stunde (Flutschutz). HINWEIS meldet nie (E-59). Die " +
                "Reaktionstabelle ist echt: steht dort ein Neustart (USB bei Sperre mit Forensik-Schutz, " +
                "Fehlversuch-Schwelle, Notfall-PIN), startet das Gerät neu.",
            style = MaterialTheme.typography.bodyMedium,
        )
        var gesperrt by remember { mutableStateOf(sim.gesperrt) }
        SchalterZeile(
            titel = "Debug-Fakt „gesperrt“",
            beschreibung = "Für USB bei Sperre und SIM entnommen (der Emulator hat keinen Sperrbildschirm).",
            an = gesperrt,
            onAenderung = {
                gesperrt = it
                sim.gesperrt = it
            },
            modifier = Modifier.testTag("sim_gesperrt"),
        )
        ListenAbschnitt(titel = "Ergebnisse") {
            if (zeilen.isEmpty()) Text("Noch nichts ausgelöst.", style = MaterialTheme.typography.bodyMedium)
            zeilen.take(ANZEIGE).forEach { Text(it, style = VigilTypo.code) }
        }
        sim.arten.forEach { art ->
            OutlinedButton(
                onClick = {
                    laeuft = true
                    scope.launch {
                        val z = suspendCancellableCoroutine { k ->
                            d.strang.einreihen { k.resume(sim.ausloesen(art)) }
                        }
                        zeilen.add(0, z)
                        laeuft = false
                    }
                },
                enabled = !laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("sim_${art.name}"),
            ) { Text(titel(art)) }
        }
    }
}

private fun titel(art: Ereignisart): String =
    "${art.name} (${erwarteteStufe(art)})" + if (art in Meldekanal.STUMM) " – stumm" else ""

private const val ANZEIGE = 8

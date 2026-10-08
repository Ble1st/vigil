package de.ble1st.vigil.ui.einstellungen

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.schutz.Wertzeile

/** Route `Info` (Plan §3.4; M3 Dl. 3 Grundfassung, Integrität/DO-Status/Absturzgründe folgen in M7). */
@Composable
fun InfoSeite(vm: EinstellungenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    InfoInhalt(z.lage, zurueck)
}

/** Version, versionCode, Commit, Build-Typ, Module, Lizenzen – ohne Zustand, ohne Geheimnis. */
@Composable
fun InfoInhalt(l: Einstellungslage?, zurueck: (() -> Unit)?) {
    VigilSeite(titel = stringResource(R.string.seite_info), zurueck = zurueck) {
        if (l == null) {
            Text(stringResource(R.string.einst_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        ListenAbschnitt(titel = stringResource(R.string.einst_info)) {
            Wertzeile(stringResource(R.string.info_version_name), l.versionName.ifEmpty { l.version })
            Trennlinie()
            Wertzeile(stringResource(R.string.info_version_code), l.versionCode.toString())
            Trennlinie()
            Wertzeile(stringResource(R.string.einst_commit), l.commit, code = true)
            Trennlinie()
            Wertzeile(stringResource(R.string.info_build), l.buildTyp)
        }
        ListenAbschnitt(titel = stringResource(R.string.info_module)) {
            Text(stringResource(R.string.info_module_text), style = MaterialTheme.typography.bodyMedium)
        }
        ListenAbschnitt(titel = stringResource(R.string.info_lizenzen)) {
            Text(stringResource(R.string.info_lizenzen_text), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

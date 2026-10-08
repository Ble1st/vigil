package de.ble1st.vigil.ui.nachweis

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.ui.R

/** Route `Nachweis` (Plan §3.4): „Mit PIN bestätigen“, Ergebnis als Satz. */
@Composable
fun NachweisSeite(vm: NachweisViewModel, zurueck: () -> Unit) {
    val erbracht by vm.erbracht.collectAsStateWithLifecycle()
    VigilSeite(titel = stringResource(R.string.seite_nachweis), zurueck = zurueck) {
        SichererBereich(vm.schutz)
        Text(stringResource(R.string.zweck_nachweis), style = MaterialTheme.typography.bodyLarge)
        if (erbracht) Text(stringResource(R.string.nachweis_bestanden), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = vm::pruefen, modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin)) {
            Text(stringResource(R.string.nachweis_titel))
        }
        LocalPinVergessenOeffnen.current?.let { vergessen ->
            TextButton(onClick = vergessen) { Text(stringResource(R.string.pin_vergessen_link)) }
        }
    }
    NachweisDialoge(vm.fluss, vm.schutz)
}

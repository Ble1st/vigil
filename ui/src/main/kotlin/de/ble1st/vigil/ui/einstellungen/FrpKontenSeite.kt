package de.ble1st.vigil.ui.einstellungen

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge

/** Seite „FRP-Konten“ (E-54, M7 Dl. 2) mit dem Einstellungs-ViewModel (Speichern mit frischer PIN). */
@Composable
fun FrpKontenSeite(vm: EinstellungenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    FrpKontenInhalt(z, zurueck, vm::wert)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * FRP-Konten (E-54): Werksreset-Schutz (`frp_policy`) wirkt nur mit mindestens einer **Google-Konto-ID**. Die Seite
 * zeigt die Google-Konten des Geräts (als Device Owner sichtbar; am Emulator ohne Play leer) zur Orientierung, nimmt
 * die Konto-ID von Hand an (FRP braucht die numerische ID, nicht die E-Mail) und speichert die Liste mit PIN als
 * Maßnahmenwert; steht `frp_policy` im Soll, setzt der Pfad die Richtlinie mit den neuen Konten neu.
 */
@Composable
fun FrpKontenInhalt(z: EinstellungenZustand, zurueck: (() -> Unit)?, uebernehmen: (Einstellwerte) -> Unit) {
    var eingabe by remember { mutableStateOf("") }
    var gewaehlt by remember { mutableStateOf<String?>(null) }
    VigilSeite(
        titel = stringResource(R.string.seite_frp_konten),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        Text(stringResource(R.string.frp_text), style = MaterialTheme.typography.bodyLarge)
        val l = z.lage
        val w = l?.werte
        if (w == null) {
            Text(
                stringResource(if (l == null) R.string.einst_laedt else R.string.werte_nicht_lesbar),
                style = MaterialTheme.typography.bodyLarge,
            )
            return@VigilSeite
        }
        ListenAbschnitt(titel = stringResource(R.string.frp_eingetragen)) {
            if (w.frpKonten.isEmpty()) {
                Text(stringResource(R.string.frp_keine), style = MaterialTheme.typography.bodyMedium)
            }
            w.frpKonten.forEachIndexed { i, id ->
                if (i > 0) Trennlinie()
                Text(id, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("frp_konto_$i"))
                OutlinedButton(
                    onClick = { uebernehmen(w.copy(frpKonten = w.frpKonten - id)) },
                    enabled = !z.laeuft,
                    modifier = Modifier.heightIn(min = VigilAbstand.trefferMin).testTag("frp_entfernen_$i"),
                ) { Text(stringResource(R.string.frp_entfernen, id)) }
            }
        }
        ListenAbschnitt(titel = stringResource(R.string.frp_geraet)) {
            if (l.googleKonten.isEmpty()) {
                Text(stringResource(R.string.frp_geraet_keine), style = MaterialTheme.typography.bodyMedium)
            }
            l.googleKonten.forEachIndexed { i, name ->
                if (i > 0) Trennlinie()
                Text(
                    name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = VigilAbstand.zeileEinzeilig)
                        .selectable(selected = gewaehlt == name, role = Role.RadioButton) { gewaehlt = name }
                        .testTag("frp_geraet_$i"),
                )
            }
        }
        ListenAbschnitt(titel = stringResource(R.string.frp_id_titel)) {
            gewaehlt?.let {
                Text(stringResource(R.string.frp_fuer_konto, it), style = MaterialTheme.typography.bodyMedium)
            }
            Text(stringResource(R.string.frp_id_hinweis), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = eingabe,
                onValueChange = { neu -> eingabe = neu.filter(Char::isDigit).take(Einstellwerte.FRP_ID_MAX) },
                label = { Text(stringResource(R.string.frp_id_feld)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("frp_id"),
            )
            val neu = w.copy(frpKonten = (w.frpKonten + eingabe).distinct())
            Button(
                onClick = {
                    uebernehmen(neu)
                    eingabe = ""
                },
                enabled = !z.laeuft && eingabe.isNotEmpty() && eingabe !in w.frpKonten && neu.mangel() == null,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("frp_speichern"),
            ) { Text(stringResource(R.string.frp_speichern)) }
        }
        Text(
            stringResource(if (Einstellwerte.FRP in l.soll) R.string.frp_wirkt else R.string.frp_wirkt_spaeter),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

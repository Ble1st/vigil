package de.ble1st.vigil.ui.nachweis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.PinPunkte
import de.ble1st.vigil.design.komponenten.PinZiffernblock
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.ui.R
import kotlinx.coroutines.launch

/** Zeigt den Dialog des [fluss] (PIN, Wort, Urteil) – nichts, solange keiner offen ist. */
@Composable
fun NachweisDialoge(fluss: Nachweisfluss, schutz: Boolean) {
    val z by fluss.dialog.collectAsState()
    when (val d = z) {
        null -> Unit
        is Dialogzustand.Pin -> PinDialog(d, fluss, schutz)
        is Dialogzustand.Wort -> WortDialog(d, fluss, schutz)
        is Dialogzustand.Verweigert -> UrteilDialog(d.codes, d.grund, fluss::abbrechen)
    }
}

/** PIN-Eingabe als Dialog mit eigenem sicheren Fenster. */
@Composable
fun PinDialog(d: Dialogzustand.Pin, fluss: Nachweisfluss, schutz: Boolean) {
    Dialog(onDismissRequest = fluss::abbrechen, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SichererBereich(schutz)
        PinInhalt(d, fluss)
    }
}

/** PIN-Eingabe mit Ziffernblock (keine Tastatur-App), Bremse „noch n s“, optional Biometrie. */
@Composable
fun PinInhalt(d: Dialogzustand.Pin, fluss: Nachweisfluss) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val titel = stringResource(R.string.nachweis_titel)
    val pinStatt = stringResource(R.string.nachweis_pin_statt)
    Surface(shape = VigilFormen.sehrGross, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(
            modifier = Modifier.padding(VigilAbstand.xl).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VigilAbstand.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                titel,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Text(stringResource(R.string.nachweis_text), style = MaterialTheme.typography.bodyLarge)
            PinPunkte(d.ziffern)
            Meldung(d)
            PinZiffernblock(
                onZiffer = fluss::ziffer,
                onLoeschen = fluss::loeschen,
                onBestaetigen = fluss::pinBestaetigen,
                bestaetigen = stringResource(R.string.nachweis_pruefen),
                aktiv = !d.pruefend && d.sperreRestS == 0L,
                bestaetigenAktiv = d.ziffern >= PinRegeln.MINDESTLAENGE,
            )
            if (d.biometrie) {
                OutlinedButton(onClick = {
                    scope.launch {
                        when (val b = fluss.biometrieVorbereiten()) {
                            is Biometriezugang.Bereit -> Biometrie.zeigen(context, b, titel, pinStatt, fluss)
                            Biometriezugang.Ungueltig -> fluss.biometrieUngueltig()
                            Biometriezugang.Aus, Biometriezugang.Stoerung -> fluss.biometrieErgebnis(null)
                        }
                    }
                }) { Text(stringResource(R.string.nachweis_biometrie)) }
            }
            TextButton(onClick = fluss::abbrechen) { Text(stringResource(R.string.abbrechen)) }
        }
    }
}

@Composable
private fun Meldung(d: Dialogzustand.Pin) {
    val text = when {
        d.sperreRestS > 0 -> stringResource(R.string.nachweis_gesperrt, d.sperreRestS)
        d.pruefend -> stringResource(R.string.nachweis_prueft)
        d.meldung == PinMeldung.FALSCH -> stringResource(R.string.nachweis_falsch, d.fehlversuche)
        d.meldung == PinMeldung.NICHT_PRUEFBAR -> stringResource(R.string.nachweis_nicht_pruefbar)
        d.meldung == PinMeldung.KEINE_PIN -> stringResource(R.string.nachweis_keine_pin)
        d.meldung == PinMeldung.BIOMETRIE_UNGUELTIG -> stringResource(R.string.nachweis_biometrie_ungueltig)
        d.meldung == PinMeldung.BIOMETRIE_GESCHEITERT -> stringResource(R.string.nachweis_biometrie_gescheitert)
        else -> null
    }
    if (text != null) {
        val stil = if (d.sperreRestS > 0) VigilTypo.countdown else MaterialTheme.typography.bodyLarge
        Text(text, style = stil, color = MaterialTheme.colorScheme.error)
    }
}

/** Rückfrage der Prüfstelle; bei L1/L7 mit Bestätigungswort (Groß/Klein egal). */
@Composable
fun WortDialog(d: Dialogzustand.Wort, fluss: Nachweisfluss, schutz: Boolean) {
    var eingabe by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = fluss::abbrechen,
        shape = VigilFormen.sehrGross,
        title = { Text(stringResource(R.string.wort_titel), style = MaterialTheme.typography.headlineSmall) },
        text = {
            SichererBereich(schutz)
            Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.m)) {
                Codetexte(d.codes)
                if (d.wortNoetig) {
                    Text(
                        stringResource(R.string.wort_text, BESTAETIGUNGSWORT),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    OutlinedTextField(
                        value = eingabe,
                        onValueChange = { eingabe = it },
                        singleLine = true,
                        isError = d.falsch,
                        label = { Text(stringResource(R.string.wort_feld)) },
                        supportingText = if (d.falsch) {
                            { Text(stringResource(R.string.wort_falsch)) }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false,
                        ),
                    )
                }
            }
        },
        confirmButton = {
            // Gefahr-Aktion: nie gefüllt, nie vorausgewählt (Plan §3.3 VigilDialog).
            OutlinedButton(onClick = { fluss.wortBestaetigen(eingabe) }) {
                Text(stringResource(R.string.wort_bestaetigen))
            }
        },
        dismissButton = { TextButton(onClick = fluss::abbrechen) { Text(stringResource(R.string.abbrechen)) } },
    )
}

/** Verweigert: je Code Titel und „was tun“; ohne Code der Grund des Pfads. */
@Composable
fun UrteilDialog(codes: List<Pruefcode>, grund: String, onSchliessen: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSchliessen,
        shape = VigilFormen.sehrGross,
        title = { Text(stringResource(R.string.urteil_titel), style = MaterialTheme.typography.headlineSmall) },
        text = { UrteilInhalt(codes, grund) },
        confirmButton = { Button(onClick = onSchliessen) { Text(stringResource(R.string.verstanden)) } },
    )
}

/** Inhalt des Urteil-Dialogs: je Code Titel, „was tun“ und der Code selbst; ohne Code der Grund. */
@Composable
fun UrteilInhalt(codes: List<Pruefcode>, grund: String) {
    Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.m)) {
        if (codes.isEmpty()) {
            Text(stringResource(R.string.urteil_ohne_code, grund), style = MaterialTheme.typography.bodyLarge)
        } else {
            Codetexte(codes)
        }
    }
}

@Composable
private fun Codetexte(codes: List<Pruefcode>) {
    codes.forEach { c ->
        val t = Urteiltexte.zu(c)
        Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            Text(stringResource(t.titel), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(t.tun), style = MaterialTheme.typography.bodyMedium)
            Text(c.name, style = VigilTypo.code, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

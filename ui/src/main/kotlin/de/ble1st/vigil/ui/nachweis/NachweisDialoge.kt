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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.kernText
import kotlinx.coroutines.launch

/** Weg zu „Codes neu erzeugen“ (bereitgestellt von der Navigation); `null` = nur der Hinweistext. */
val LocalCodesOeffnen = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Weg zu „PIN vergessen“ (E-51, bereitgestellt von der Navigation); `null` = kein Link (Entschärfen-Activity). */
val LocalPinVergessenOeffnen = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Zeigt den Dialog des [fluss] (PIN, Wort, Urteil, Code-Hinweis) – nichts, solange keiner offen ist. */
@Composable
fun NachweisDialoge(fluss: Nachweisfluss, schutz: Boolean) {
    val z by fluss.dialog.collectAsStateWithLifecycle()
    val hinweis by fluss.codeHinweis.collectAsStateWithLifecycle()
    when (val d = z) {
        null -> hinweis?.let { CodeHinweisDialog(it, LocalCodesOeffnen.current, fluss::hinweisSchliessen) }
        is Dialogzustand.Pin -> PinDialog(d, fluss, schutz)
        is Dialogzustand.Wort -> WortDialog(d, fluss, schutz)
        is Dialogzustand.Verweigert -> UrteilDialog(d.codes, d.grund, fluss::abbrechen)
    }
}

/**
 * PIN-Eingabe als Dialog mit eigenem sicheren Fenster – fensterfüllend ([PinFenster]), damit der Ziffernblock an
 * derselben Stelle steht wie auf den PIN-Seiten (M5-D2-Befund 6).
 */
@Composable
fun PinDialog(d: Dialogzustand.Pin, fluss: Nachweisfluss, schutz: Boolean) {
    Dialog(onDismissRequest = fluss::abbrechen, properties = sichereDialogEigenschaften(systembreite = false)) {
        SichererBereich(schutz)
        PinFenster { PinInhalt(d, fluss) }
    }
}

/**
 * PIN-Eingabe mit Ziffernblock (keine Tastatur-App), Bremse „noch n s“, optional Biometrie – als [PinFlaeche]; alles
 * Wechselnde (Code-Umschalter, Biometrie, „PIN vergessen“, Abbrechen) steht **über** dem Block fester Höhe.
 */
@Composable
fun PinInhalt(d: Dialogzustand.Pin, fluss: Nachweisfluss) {
    val titel = stringResource(R.string.nachweis_titel)
    if (d.code) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VigilAbstand.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PinKopf(titel)
            CodeEingabe(d, fluss)
            Wege(d, fluss, titel)
        }
        return
    }
    PinFlaeche(
        ziffern = d.ziffern,
        meldung = meldungstext(d),
        countdown = d.sperreRestS > 0,
        neutral = statusmeldung(d),
        bedienung = Ziffernbedienung(
            ziffer = fluss::ziffer,
            loeschen = fluss::loeschen,
            bestaetigen = fluss::pinBestaetigen,
            text = stringResource(R.string.nachweis_pruefen),
            aktiv = !d.pruefend && d.sperreRestS == 0L,
            bestaetigenAktiv = d.ziffern >= PinRegeln.MINDESTLAENGE,
        ),
    ) {
        PinKopf(titel)
        Wege(d, fluss, titel)
    }
}

@Composable
private fun PinKopf(titel: String) {
    Text(
        titel,
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.fillMaxWidth().semantics { heading() },
    )
    Text(stringResource(R.string.nachweis_text), style = MaterialTheme.typography.bodyLarge)
}

/** Code-Umschalter, Biometrie, „PIN vergessen“ und Abbrechen. */
@Composable
private fun Wege(d: Dialogzustand.Pin, fluss: Nachweisfluss, titel: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pinStatt = stringResource(R.string.nachweis_pin_statt)
    if (d.codeMoeglich) {
        TextButton(onClick = { fluss.codeModus(!d.code) }, modifier = Modifier.testTag("code_umschalter")) {
            Text(stringResource(if (d.code) R.string.code_pin_umschalter else R.string.code_umschalter))
        }
    }
    if (d.biometrie && !d.code) {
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
    LocalPinVergessenOeffnen.current?.let { vergessen ->
        TextButton(onClick = {
            fluss.abbrechen()
            vergessen()
        }) { Text(stringResource(R.string.pin_vergessen_link)) }
    }
    TextButton(onClick = fluss::abbrechen, modifier = Modifier.testTag("pin_abbrechen")) {
        Text(stringResource(R.string.abbrechen))
    }
}

/** „Wird geprüft …“ ist ein Status (neutrale Farbe), alles andere eine Fehler- oder Sperrmeldung. */
internal fun statusmeldung(d: Dialogzustand.Pin): Boolean = d.pruefend && d.sperreRestS <= 0

@Composable
private fun meldungstext(d: Dialogzustand.Pin): String? = when {
    d.sperreRestS > 0 -> stringResource(R.string.nachweis_gesperrt, d.sperreRestS)
    d.pruefend -> stringResource(R.string.nachweis_prueft)
    d.meldung == PinMeldung.FALSCH -> stringResource(R.string.nachweis_falsch, d.fehlversuche)
    d.meldung == PinMeldung.NICHT_PRUEFBAR -> stringResource(R.string.nachweis_nicht_pruefbar)
    d.meldung == PinMeldung.KEINE_PIN -> stringResource(R.string.nachweis_keine_pin)
    d.meldung == PinMeldung.BIOMETRIE_UNGUELTIG -> stringResource(R.string.nachweis_biometrie_ungueltig)
    d.meldung == PinMeldung.BIOMETRIE_GESCHEITERT -> stringResource(R.string.nachweis_biometrie_gescheitert)
    d.meldung == PinMeldung.CODE_FALSCH -> stringResource(R.string.code_falsch, d.fehlversuche)
    d.meldung == PinMeldung.CODE_KEINE -> stringResource(R.string.code_keine)
    else -> null
}

/** Meldungszeile der Code-Eingabe (fester Platz für zwei Zeilen, M4-Befund 14). */
@Composable
private fun Meldung(d: Dialogzustand.Pin) {
    val stil = if (d.sperreRestS > 0) VigilTypo.countdown else MaterialTheme.typography.bodyLarge
    Text(
        meldungstext(d).orEmpty(),
        style = stil,
        color = if (statusmeldung(d)) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        minLines = MELDUNG_ZEILEN,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag("pin_meldung"),
    )
}

/** Fester Platz der Meldungszeile im Code-Modus (Befund 14). */
private const val MELDUNG_ZEILEN = 2

/** Code statt PIN (Tastatur ohne Vorschläge; der Code wird beim Prüfen verbraucht). */
@Composable
private fun CodeEingabe(d: Dialogzustand.Pin, fluss: Nachweisfluss) {
    var eingabe by remember { mutableStateOf("") }
    Text(stringResource(R.string.code_text), style = MaterialTheme.typography.bodyLarge)
    OutlinedTextField(
        value = eingabe,
        onValueChange = { eingabe = it.take(CODE_MAX) },
        singleLine = true,
        label = { Text(stringResource(R.string.code_feld)) },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
        ),
        modifier = Modifier.testTag("code_feld"),
    )
    Meldung(d)
    Button(
        onClick = {
            fluss.codeBestaetigen(eingabe)
            eingabe = ""
        },
        enabled = !d.pruefend && d.sperreRestS == 0L && eingabe.isNotBlank(),
        modifier = Modifier.testTag("code_pruefen"),
    ) { Text(stringResource(R.string.code_pruefen)) }
}

/** Nach verbrauchtem Code: „noch n Codes“; bei 0 Warnung und Weg zu „Codes neu erzeugen“. */
@Composable
fun CodeHinweisDialog(uebrig: Int, codesOeffnen: (() -> Unit)?, onSchliessen: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSchliessen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        title = { Text(stringResource(R.string.code_hinweis_titel), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
                Text(stringResource(R.string.code_hinweis_rest, uebrig), style = MaterialTheme.typography.bodyLarge)
                when {
                    uebrig == 0 -> Text(
                        stringResource(R.string.code_hinweis_null),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    uebrig < CODES_KNAPP ->
                        Text(stringResource(R.string.code_hinweis_knapp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = {
            if (codesOeffnen != null && uebrig < CODES_KNAPP) {
                Button(onClick = {
                    onSchliessen()
                    codesOeffnen()
                }) { Text(stringResource(R.string.code_neu_erzeugen)) }
            } else {
                Button(onClick = onSchliessen) { Text(stringResource(R.string.verstanden)) }
            }
        },
        dismissButton = if (codesOeffnen != null && uebrig < CODES_KNAPP) {
            { TextButton(onClick = onSchliessen) { Text(stringResource(R.string.verstanden)) } }
        } else {
            null
        },
    )
}

/** Unter dieser Zahl übriger Codes rät Vigil zu neuen (Startseite und Code-Hinweis). */
const val CODES_KNAPP: Int = 2
private const val CODE_MAX = 32

/** Rückfrage der Prüfstelle; bei L1/L7 mit Bestätigungswort (Groß/Klein egal). */
@Composable
fun WortDialog(d: Dialogzustand.Wort, fluss: Nachweisfluss, schutz: Boolean) {
    var eingabe by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = fluss::abbrechen,
        properties = sichereDialogEigenschaften(),
        shape = VigilFormen.sehrGross,
        title = { Text(stringResource(R.string.wort_titel), style = MaterialTheme.typography.headlineSmall) },
        text = {
            SichererBereich(schutz)
            Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.m)) {
                // M5-Gesamttest Befund 3: im Wort-Dialog nur Klartext, kein interner Code.
                Codetexte(d.codes, mitCode = false)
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
        properties = sichereDialogEigenschaften(),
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
            // B-7: der Grund des Pfads ist deutscher Kern-Text – übersetzt, soweit bekannt.
            Text(stringResource(R.string.urteil_ohne_code, kernText(grund)), style = MaterialTheme.typography.bodyLarge)
        } else {
            Codetexte(codes)
        }
    }
}

@Composable
private fun Codetexte(codes: List<Pruefcode>, mitCode: Boolean = true) {
    codes.forEach { c ->
        val t = Urteiltexte.zu(c)
        Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            Text(stringResource(t.titel), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(t.tun), style = MaterialTheme.typography.bodyMedium)
            if (mitCode) Text(c.name, style = VigilTypo.code, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

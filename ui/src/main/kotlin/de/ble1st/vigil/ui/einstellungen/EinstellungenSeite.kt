package de.ble1st.vigil.ui.einstellungen

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.PinFlaeche
import de.ble1st.vigil.ui.nachweis.SichererBereich
import de.ble1st.vigil.ui.nachweis.Ziffernbedienung
import de.ble1st.vigil.ui.schutz.Wertzeile

/** Einstellungen mit ViewModel. */
@Composable
fun EinstellungenSeite(vm: EinstellungenViewModel, zurueck: () -> Unit, wege: Einstellungswege) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    // M6 Dl. 2: „Export“ führt auf die Seite Export (signierter Export, Prüfung, Archive).
    EinstellungenInhalt(z, zurueck, wege, vm::hinweise, vm::biometrie, wege.export)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Einstellungen (Plan §3.4): Grund (Darstellung folgt dem System, Hinweise, Sprache), Sicherheit (PIN ändern,
 * Codes, Biometrie mit PIN – E-49, Maßnahmenwerte), Protokoll (Export), Info (Version, Commit, Lizenz).
 */
@Composable
@Suppress("LongParameterList") // Zustand + je Bedienung ein Rückruf (Vorschau und Tests ohne ViewModel)
fun EinstellungenInhalt(
    z: EinstellungenZustand,
    zurueck: (() -> Unit)?,
    wege: Einstellungswege,
    hinweise: (Boolean) -> Unit,
    biometrie: (Boolean) -> Unit,
    exportieren: () -> Unit,
) {
    VigilSeite(
        titel = stringResource(R.string.seite_einstellungen),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        val l = z.lage
        if (l == null) {
            Text(stringResource(R.string.einst_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        ListenAbschnitt(titel = stringResource(R.string.einst_grund)) {
            Wertzeile(stringResource(R.string.einst_darstellung), stringResource(R.string.einst_darstellung_wert))
            Trennlinie()
            SchalterZeile(
                titel = stringResource(R.string.einst_hinweise),
                beschreibung = stringResource(R.string.einst_hinweise_text),
                an = l.hinweise,
                onAenderung = hinweise,
            )
            Trennlinie()
            Wertzeile(stringResource(R.string.einst_sprache), stringResource(R.string.einst_sprache_wert))
        }
        ListenAbschnitt(titel = stringResource(R.string.einst_sicherheit)) {
            NavigationsZeile(stringResource(R.string.seite_pin_aendern), onClick = wege.pinAendern)
            Trennlinie()
            NavigationsZeile(
                stringResource(R.string.einst_pin_pruefen),
                onClick = wege.pinPruefen,
                untertitel = stringResource(R.string.einst_pin_pruefen_text),
            )
            Trennlinie()
            NavigationsZeile(
                stringResource(R.string.seite_codes),
                onClick = wege.codes,
                untertitel = l.codesUebrig?.let { stringResource(R.string.einst_codes_uebrig, it) }
                    ?: stringResource(R.string.nicht_lesbar),
            )
            Trennlinie()
            if (l.biometrieMoeglich || l.biometrieAn) {
                SchalterZeile(
                    titel = stringResource(R.string.einst_biometrie),
                    beschreibung = stringResource(R.string.einst_biometrie_text),
                    an = l.biometrieAn,
                    aktiv = !z.laeuft,
                    onAenderung = biometrie,
                    modifier = Modifier.testTag("biometrie"),
                )
            } else {
                Text(stringResource(R.string.einst_biometrie_fehlt), style = MaterialTheme.typography.bodyMedium)
            }
            Trennlinie()
            NavigationsZeile(stringResource(R.string.seite_werte), onClick = wege.werte)
            Trennlinie()
            NavigationsZeile(
                stringResource(R.string.seite_frp_konten),
                onClick = wege.frpKonten,
                untertitel = stringResource(R.string.frp_untertitel, l.werte?.frpKonten?.size ?: 0),
            )
            Trennlinie()
            NavigationsZeile(
                stringResource(R.string.seite_anzeige),
                onClick = wege.anzeige,
                untertitel = stringResource(
                    if (l.werte?.organisationsname.isNullOrEmpty() && l.werte?.sperrbildschirmText.isNullOrEmpty()) {
                        R.string.anzeige_standard
                    } else {
                        R.string.anzeige_angepasst
                    },
                ),
            )
            Trennlinie()
            GeraetPruefenZeile(z.checklisteOffen, wege.geraetPruefen)
            Trennlinie()
            NavigationsZeile(
                stringResource(R.string.seite_leihnutzer),
                onClick = wege.leihnutzer,
                untertitel = stringResource(R.string.einst_leihnutzer_text),
                modifier = Modifier.testTag("einst_leihnutzer"),
            )
        }
        ListenAbschnitt(titel = stringResource(R.string.einst_protokoll)) {
            Wertzeile(
                stringResource(R.string.einst_letzter_export),
                l.letzterExportWandMs?.let(::datum) ?: stringResource(R.string.export_nie),
            )
            OutlinedButton(
                onClick = exportieren,
                enabled = !z.laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
            ) { Text(stringResource(R.string.einst_export)) }
        }
        ListenAbschnitt(titel = stringResource(R.string.einst_info)) {
            Wertzeile(stringResource(R.string.einst_version), l.version)
            Wertzeile(stringResource(R.string.einst_commit), l.commit, code = true)
            Trennlinie()
            NavigationsZeile(stringResource(R.string.seite_update), onClick = wege.update)
            Trennlinie()
            NavigationsZeile(stringResource(R.string.seite_info), onClick = wege.info)
            wege.zusatz.forEach { (titel, oeffnen) ->
                Trennlinie()
                NavigationsZeile(titel, onClick = oeffnen)
            }
        }
    }
}

/** N20: Erinnerung an offene Punkte direkt in der Zeile (kein eigener Wächter, keine Mitteilung). */
@Composable
private fun GeraetPruefenZeile(offen: Int?, oeffnen: () -> Unit) {
    NavigationsZeile(
        stringResource(R.string.seite_geraet_pruefen),
        onClick = oeffnen,
        untertitel = when (offen) {
            null -> stringResource(R.string.einst_geraet_pruefen_text)
            0 -> stringResource(R.string.checkliste_alles)
            else -> pluralStringResource(R.plurals.checkliste_offen, offen, offen)
        },
        modifier = Modifier.testTag("einst_geraet_pruefen"),
    )
}

/** Wiederherstellungscodes (Plan §3.4 `Codes`): neue Codes mit frischer PIN, Anzeige einmal, sicheres Fenster. */
@Composable
fun CodesSeite(vm: EinstellungenViewModel, zurueck: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    CodesInhalt(z, vm.bildschirmschutz, zurueck, vm::codesNeu, vm::codesNotiert)
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

@Composable
fun CodesInhalt(
    z: EinstellungenZustand,
    schutz: Boolean,
    zurueck: (() -> Unit)?,
    codesNeu: () -> Unit,
    codesNotiert: () -> Unit,
) {
    VigilSeite(
        titel = stringResource(R.string.seite_codes),
        zurueck = zurueck,
        rueckmeldung = z.meldung?.let { stringResource(it) },
    ) {
        SichererBereich(schutz)
        Text(stringResource(R.string.codes_text), style = MaterialTheme.typography.bodyLarge)
        z.lage?.codesUebrig?.let {
            Text(stringResource(R.string.codes_uebrig, it), style = MaterialTheme.typography.titleMedium)
        }
        val codes = z.codes
        if (codes == null) {
            Button(
                onClick = codesNeu,
                enabled = !z.laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("codes_neu"),
            ) { Text(stringResource(R.string.codes_neu)) }
            return@VigilSeite
        }
        VigilKarte { codes.forEach { Text(it, style = VigilTypo.zahl) } }
        var notiert by remember(codes) { mutableStateOf(false) }
        SchalterZeile(titel = stringResource(R.string.codes_notiert), an = notiert, onAenderung = { notiert = it })
        Button(
            onClick = codesNotiert,
            enabled = notiert,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
        ) { Text(stringResource(R.string.codes_fertig_knopf)) }
    }
}

/** PIN ändern bzw. PIN vergessen (E-51) mit ViewModel; Geheimnis-Bereich (PIN- und Code-Eingabe). */
@Composable
fun PinAendernSeite(vm: PinAendernViewModel, zurueck: () -> Unit) {
    val z by vm.stand.collectAsStateWithLifecycle()
    PinAendernInhalt(
        z,
        vm.bildschirmschutz,
        zurueck,
        Pineingabe(vm::ziffer, vm::loeschen, vm::weiter, vm::codeWeiter, vm::codeWeg),
    )
}

/** Bedienungen der PIN-Seite (Vorschau und Tests ohne ViewModel). */
class Pineingabe(
    val ziffer: (Char) -> Unit = {},
    val loeschen: () -> Unit = {},
    val weiter: () -> Unit = {},
    val codeWeiter: (String) -> Unit = {},
    val codeWeg: (Boolean) -> Unit = {},
)

@Composable
fun PinAendernInhalt(z: PinAendernZustand, schutz: Boolean, zurueck: (() -> Unit)?, e: Pineingabe) {
    val titel = if (z.mitCode) R.string.seite_pin_vergessen else R.string.seite_pin_aendern
    // M5-D2-Befund 6: mit Ziffernblock ohne Scrollen – der Block sitzt unten wie im PIN-Dialog (PinFlaeche).
    val ziffernblock = !z.fertig && z.phase != PinPhase.CODE
    VigilSeite(titel = stringResource(titel), zurueck = zurueck, scrollen = !ziffernblock) {
        SichererBereich(schutz)
        if (!ziffernblock) {
            Meldungen(z)
            if (z.fertig) {
                if (z.codesKnapp) {
                    Text(stringResource(R.string.pin_codes_knapp), style = MaterialTheme.typography.bodyLarge)
                }
                return@VigilSeite
            }
            Text(stringResource(schritt(z.phase)), style = MaterialTheme.typography.titleMedium)
            CodeFeld(z, e.codeWeiter)
            VergessenKnopf(z, e)
            return@VigilSeite
        }
        val meldung = when {
            z.sperreRestS > 0 -> stringResource(R.string.pin_alt_gesperrt, z.sperreRestS)
            else -> z.meldung?.let { stringResource(it, z.meldungZahl) }
        }
        PinFlaeche(
            ziffern = z.ziffern,
            meldung = meldung,
            countdown = z.sperreRestS > 0,
            bedienung = Ziffernbedienung(
                ziffer = e.ziffer,
                loeschen = e.loeschen,
                bestaetigen = e.weiter,
                text = stringResource(knopf(z)),
                aktiv = !z.laeuft && z.sperreRestS == 0L,
                bestaetigenAktiv = z.ziffern >= PinRegeln.MINDESTLAENGE,
            ),
        ) {
            Text(stringResource(schritt(z.phase)), style = MaterialTheme.typography.titleMedium)
            VergessenKnopf(z, e)
        }
    }
}

@Composable
private fun Meldungen(z: PinAendernZustand) {
    z.meldung?.let { m ->
        val farbe = if (z.fertig) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
        Text(stringResource(m, z.meldungZahl), style = MaterialTheme.typography.bodyLarge, color = farbe)
    }
    if (z.sperreRestS > 0) {
        Text(
            stringResource(R.string.pin_alt_gesperrt, z.sperreRestS),
            style = VigilTypo.countdown,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun VergessenKnopf(z: PinAendernZustand, e: Pineingabe) {
    // Hinweis Emulatortest 23.10.2026: „PIN vergessen?“ nur im ersten Schritt (alte PIN bzw. Code) – in „Neue PIN
    // eingeben“ ist die alte PIN schon bestätigt, der Link führte zurück an den Anfang.
    if (z.phase != PinPhase.ALT && z.phase != PinPhase.CODE) return
    TextButton(
        onClick = { e.codeWeg(!z.mitCode) },
        enabled = !z.laeuft,
        modifier = Modifier.testTag("pin_vergessen"),
    ) { Text(stringResource(if (z.mitCode) R.string.pin_vergessen_zurueck else R.string.pin_vergessen_link)) }
}

@StringRes
private fun schritt(p: PinPhase): Int = when (p) {
    PinPhase.ALT -> R.string.pin_alt
    PinPhase.CODE -> R.string.pin_code
    PinPhase.NEU -> R.string.pin_neu
    PinPhase.WIEDERHOLUNG -> R.string.pin_wdh
}

@StringRes
private fun knopf(z: PinAendernZustand): Int = when {
    z.phase != PinPhase.WIEDERHOLUNG -> R.string.weiter
    z.mitCode -> R.string.pin_neu_setzen_knopf
    else -> R.string.pin_aendern_knopf
}

/** Code-Eingabe ohne Vorschläge (wie im Nachweis-Dialog); geprüft wird erst mit der neuen PIN. */
@Composable
private fun CodeFeld(z: PinAendernZustand, weiter: (String) -> Unit) {
    var eingabe by remember { mutableStateOf("") }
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
        modifier = Modifier.fillMaxWidth().testTag("pin_code_feld"),
    )
    Button(
        onClick = {
            weiter(eingabe)
            eingabe = ""
        },
        enabled = !z.laeuft && z.sperreRestS == 0L && eingabe.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("pin_code_weiter"),
    ) { Text(stringResource(if (z.laeuft) R.string.pin_code_prueft else R.string.weiter)) }
    // Hinweis Emulatortest 23.10.2026: die Code-Prüfung (PBKDF2 je Code) dauert am Emulator 10–14 s – sichtbar
    // „wird geprüft“ statt eines leeren Felds ohne Rückmeldung.
    if (z.laeuft) {
        LinearProgressIndicator(Modifier.fillMaxWidth().testTag("pin_code_laeuft"))
        Text(
            stringResource(R.string.pin_code_prueft_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val CODE_MAX = 32

internal fun datum(wandMs: Long): String =
    Zeitformat.datumZeit(wandMs)

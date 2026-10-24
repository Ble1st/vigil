package de.ble1st.vigil.ui.start

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.sicherheit.PinRegeln
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge
import de.ble1st.vigil.ui.nachweis.PinFlaeche
import de.ble1st.vigil.ui.nachweis.SichererBereich
import de.ble1st.vigil.ui.nachweis.Ziffernbedienung
import de.ble1st.vigil.ui.protokoll.Exportname
import de.ble1st.vigil.ui.schutz.adbJetztText

/** Einführung mit ViewModel; [onFertig] nach dem Abschluss (zur Startseite). */
@Composable
fun EinfuehrungSeite(vm: EinfuehrungViewModel, onFertig: () -> Unit) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    LaunchedEffect(z.fertig) { if (z.fertig) onFertig() }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZIP)) { vm.exportieren(it) }
    EinfuehrungInhalt(
        z = z,
        schutz = vm.bildschirmschutz,
        aktionen = Einfuehrungsaktionen(
            ziffer = vm::ziffer,
            loeschen = vm::loeschen,
            pinWeiter = vm::pinWeiter,
            codesErzeugen = vm::codesErzeugen,
            codesNotiert = vm::codesNotiert,
            exportieren = { export.launch(Exportname.jetzt()) },
            waehlen = vm::waehlen,
            adbSperre = vm::adbSperre,
            anwenden = vm::anwenden,
            biometrie = vm::biometrie,
            abschliessen = vm::abschliessen,
        ),
    )
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/** Alle Bedienungen der Einführung (für Vorschau und Tests ohne ViewModel). */
class Einfuehrungsaktionen(
    val ziffer: (Char) -> Unit = {},
    val loeschen: () -> Unit = {},
    val pinWeiter: () -> Unit = {},
    val codesErzeugen: () -> Unit = {},
    val codesNotiert: () -> Unit = {},
    val exportieren: () -> Unit = {},
    val waehlen: (Stufe) -> Unit = {},
    val adbSperre: (Boolean) -> Unit = {},
    val anwenden: () -> Unit = {},
    val biometrie: (Boolean) -> Unit = {},
    val abschliessen: () -> Unit = {},
)

/**
 * Die Schritte der Einführung (Plan §3.4): kein Zurück (System-Zurück wird verschluckt, es gibt keinen
 * Zurück-Knopf), Fortschritt „Schritt n von 5“. PIN- und Codes-Schritt sind sichere Fenster.
 */
@Composable
fun EinfuehrungInhalt(z: EinfuehrungZustand, schutz: Boolean, aktionen: Einfuehrungsaktionen) {
    BackHandler(enabled = true) { }
    // M5-D2-Befund 6: der PIN-Schritt scrollt nicht – der Ziffernblock sitzt unten wie im PIN-Dialog (PinFlaeche).
    VigilSeite(
        titel = stringResource(R.string.seite_einfuehrung),
        zurueck = null,
        scrollen = z.schritt != Schritt.PIN,
    ) {
        val schritt = z.schritt
        if (schritt == null) {
            Text(stringResource(R.string.einf_laedt), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            Text(
                stringResource(R.string.einf_fortschritt, z.nummer, EinfuehrungViewModel.SCHRITTE),
                style = MaterialTheme.typography.labelLarge,
            )
            LinearProgressIndicator(
                progress = { z.nummer.toFloat() / EinfuehrungViewModel.SCHRITTE },
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.linieHoehe),
            )
        }
        when (schritt) {
            Schritt.PIN -> PinSchritt(z, schutz, aktionen)
            Schritt.CODES -> CodesSchritt(z, schutz, aktionen)
            Schritt.EXPORT -> ExportSchritt(z, aktionen)
            Schritt.STUFE -> StufenSchritt(z, aktionen)
            Schritt.ABSCHLUSS -> AbschlussSchritt(z, aktionen)
        }
    }
}

@Composable
private fun Kopf(titel: Int, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Text(stringResource(titel), style = MaterialTheme.typography.headlineSmall)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Meldung(z: EinfuehrungZustand) {
    z.meldung?.let {
        Text(stringResource(it), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun PinSchritt(z: EinfuehrungZustand, schutz: Boolean, a: Einfuehrungsaktionen) {
    SichererBereich(schutz)
    PinFlaeche(
        ziffern = z.pinZiffern,
        meldung = z.meldung?.let { stringResource(it) },
        bedienung = Ziffernbedienung(
            ziffer = a.ziffer,
            loeschen = a.loeschen,
            bestaetigen = a.pinWeiter,
            text = stringResource(if (z.pinZweite) R.string.einf_pin_setzen else R.string.weiter),
            aktiv = !z.laeuft,
            bestaetigenAktiv = z.pinZiffern >= PinRegeln.MINDESTLAENGE,
        ),
    ) {
        Kopf(R.string.einf_pin_titel, stringResource(R.string.einf_pin_text))
        Text(
            stringResource(if (z.pinZweite) R.string.einf_pin_zweite else R.string.einf_pin_erste),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun CodesSchritt(z: EinfuehrungZustand, schutz: Boolean, a: Einfuehrungsaktionen) {
    SichererBereich(schutz)
    Kopf(R.string.einf_codes_titel, stringResource(R.string.einf_codes_text))
    Meldung(z)
    val codes = z.codes
    if (codes == null) {
        Hauptknopf(stringResource(R.string.einf_codes_erzeugen), !z.laeuft, a.codesErzeugen)
        return
    }
    VigilKarte {
        codes.forEach { Text(it, style = VigilTypo.zahl) }
    }
    var notiert by remember(codes) { mutableStateOf(false) }
    SchalterZeile(
        titel = stringResource(R.string.einf_codes_notiert),
        an = notiert,
        onAenderung = { notiert = it },
    )
    Hauptknopf(stringResource(R.string.weiter), notiert && !z.laeuft, a.codesNotiert)
}

@Composable
private fun ExportSchritt(z: EinfuehrungZustand, a: Einfuehrungsaktionen) {
    Kopf(R.string.einf_export_titel, stringResource(R.string.einf_export_text))
    Meldung(z)
    Hauptknopf(stringResource(R.string.einf_export_knopf), !z.laeuft, a.exportieren)
}

@Composable
private fun StufenSchritt(z: EinfuehrungZustand, a: Einfuehrungsaktionen) {
    Kopf(R.string.einf_stufe_titel, stringResource(R.string.einf_stufe_text))
    Stufe.entries.forEach { s ->
        val v = z.vorschau[s]
        VigilKarte(
            modifier = Modifier.selectable(
                selected = z.gewaehlt == s,
                role = Role.RadioButton,
                onClick = { a.waehlen(s) },
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = z.gewaehlt == s, onClick = null)
                Text(stufenname(s), style = MaterialTheme.typography.titleMedium)
            }
            if (v != null) {
                Text(
                    stringResource(R.string.einf_stufe_vorschau, v.ein.size, v.aus.size),
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (z.gewaehlt == s) {
                    Text(v.ein.sorted().joinToString(" · ") { it.wert }, style = VigilTypo.code)
                }
            }
        }
    }
    SchalterZeile(
        titel = stringResource(R.string.schutz_adb_jetzt),
        beschreibung = stringResource(adbJetztText(z.adbSperre)),
        an = z.adbSperre,
        onAenderung = a.adbSperre,
        modifier = Modifier.testTag("adb_jetzt"),
    )
    z.ergebnis?.let { e ->
        Text(
            pluralStringResource(R.plurals.einf_stufe_ergebnis, e.schritte.size, e.schritte.size, e.abweichungen.size),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    val g = z.gewaehlt
    if (g != null) Hauptknopf(stringResource(R.string.einf_stufe_anwenden, stufenname(g)), !z.laeuft, a.anwenden)
}

@Composable
private fun AbschlussSchritt(z: EinfuehrungZustand, a: Einfuehrungsaktionen) {
    val l = z.lage ?: return
    Kopf(R.string.einf_abschluss_titel, stringResource(R.string.einf_abschluss_text, l.codesUebrig))
    if (l.biometrieMoeglich) {
        SchalterZeile(
            titel = stringResource(R.string.einf_biometrie),
            beschreibung = stringResource(R.string.einf_biometrie_text),
            an = l.biometrieAn,
            onAenderung = a.biometrie,
        )
    }
    Hauptknopf(stringResource(R.string.einf_abschliessen), !z.laeuft, a.abschliessen)
}

@Composable
private fun stufenname(s: Stufe): String =
    stringResource(if (s == Stufe.FESTUNG) R.string.stufe_festung else R.string.stufe_alltag)

@Composable
private fun Hauptknopf(text: String, aktiv: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = aktiv,
        modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
    ) { Text(text) }
}

private const val ZIP = "application/zip"

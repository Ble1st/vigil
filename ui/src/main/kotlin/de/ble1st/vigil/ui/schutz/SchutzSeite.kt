package de.ble1st.vigil.ui.schutz

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.AkzentBadge
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.SchalterZeile
import de.ble1st.vigil.design.komponenten.StatusAussage
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.profil.Profile
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.nachweis.NachweisDialoge

/** Stufen-Seite mit ViewModel (liest bei jeder Rückkehr neu). */
@Composable
fun SchutzSeite(
    vm: SchutzViewModel,
    zurueck: () -> Unit,
    onKatalog: () -> Unit,
    onApps: () -> Unit = {},
    onEingabe: () -> Unit = {},
) {
    LifecycleResumeEffect(vm) {
        vm.laden()
        onPauseOrDispose { }
    }
    val z by vm.stand.collectAsStateWithLifecycle()
    SchutzInhalt(
        z,
        zurueck,
        Schutzaktionen(
            stufe = vm::stufe,
            unterwegs = vm::unterwegs,
            adbSperre = vm::adbSperre,
            anwenden = vm::anwenden,
            einzeln = vm::einzeln,
            adbSetzen = vm::adbJetztSetzen,
            katalog = onKatalog,
            apps = onApps,
            eingabe = onEingabe,
        ),
    )
    NachweisDialoge(vm.fluss, vm.bildschirmschutz)
}

/**
 * Stufen-Seite (Plan §3.4 `Schutz` + `Vorschau`): aktuelle Stufe groß, Wahl Alltag/Festung, Zusatz Unterwegs,
 * „ADB-Sperre jetzt“ (E-48), **exakter Diff** vor dem Anwenden, Einzelschalter, Weg zum Katalog.
 */
@Composable
fun SchutzInhalt(z: SchutzZustand, zurueck: (() -> Unit)?, a: Schutzaktionen) {
    VigilSeite(titel = stringResource(R.string.seite_schutz), zurueck = zurueck) {
        val lage = z.lage
        val e = z.entwurf
        if (lage == null || e == null) {
            val text = if (z.gelesen) R.string.schutz_nicht_lesbar else R.string.schutz_laedt
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            return@VigilSeite
        }
        Aussage(lage)
        if (z.adbOffen) {
            StatusBanner(
                StatusStufe.HINWEIS,
                stringResource(R.string.schutz_adb_offen_titel),
                text = stringResource(R.string.schutz_adb_offen_text),
            )
            OutlinedButton(
                onClick = a.adbSetzen,
                enabled = !z.laeuft,
                modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin),
            ) { Text(stringResource(R.string.schutz_adb_setzen)) }
        }
        ListenAbschnitt(titel = stringResource(R.string.schutz_stufe_waehlen)) {
            Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.zwischenKarten)) {
                Stufe.entries.forEach { s -> StufenKarte(s, e.stufe == s, lage.wahl.stufe == s) { a.stufe(s) } }
            }
            SchalterZeile(
                titel = stringResource(R.string.schutz_unterwegs),
                beschreibung = stringResource(R.string.schutz_unterwegs_text).takeIf { lage.hinweise },
                an = e.unterwegs,
                onAenderung = a.unterwegs,
                modifier = Modifier.testTag("unterwegs"),
            )
            Trennlinie()
            SchalterZeile(
                titel = stringResource(R.string.schutz_adb_jetzt),
                beschreibung = stringResource(adbJetztText(e.adbSperre)).takeIf { lage.hinweise },
                an = e.adbSperre,
                onAenderung = a.adbSperre,
                modifier = Modifier.testTag("adb_jetzt"),
            )
        }
        Vorschau(z, a.anwenden)
        Einzelschalter(lage, !z.laeuft, a.einzeln)
        ListenAbschnitt {
            NavigationsZeile(titel = stringResource(R.string.schutz_alle_richtlinien), onClick = a.katalog)
            Trennlinie()
            NavigationsZeile(titel = stringResource(R.string.seite_apps), onClick = a.apps)
            Trennlinie()
            NavigationsZeile(titel = stringResource(R.string.seite_eingabe), onClick = a.eingabe)
        }
    }
}

@Composable
private fun Aussage(lage: Schutzlage) {
    val text = when (lage.wahl.stufe) {
        Stufe.FESTUNG -> R.string.schutz_aussage_festung
        Stufe.ALLTAG -> R.string.schutz_aussage_alltag
        null -> R.string.schutz_aussage_keine
    }
    val saetze = listOfNotNull(
        stringResource(R.string.schutz_satz_unterwegs).takeIf { Zusatz.UNTERWEGS in lage.wahl.zusatz },
        lage.offen.takeIf { it.isNotEmpty() }?.let { o ->
            stringResource(R.string.schutz_satz_offen, o.sorted().joinToString(", ") { it.wert })
        },
    )
    StatusAussage(
        aussage = stringResource(text),
        stufe = when {
            lage.offen.isNotEmpty() -> StatusStufe.WARNUNG
            lage.wahl.stufe == null -> StatusStufe.HINWEIS
            else -> StatusStufe.OK
        },
        satz = saetze.joinToString(" ").ifEmpty { null },
    )
}

@Composable
private fun StufenKarte(s: Stufe, gewaehlt: Boolean, aktuell: Boolean, onClick: () -> Unit) {
    VigilKarte(
        modifier = Modifier
            .testTag("stufe_${s.name}")
            .selectable(selected = gewaehlt, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s),
        ) {
            RadioButton(selected = gewaehlt, onClick = null)
            Text(
                stringResource(if (s == Stufe.FESTUNG) R.string.stufe_festung else R.string.stufe_alltag),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (aktuell) AkzentBadge(stringResource(R.string.schutz_aktuell))
        }
        Text(
            stringResource(if (s == Stufe.FESTUNG) R.string.schutz_festung_text else R.string.schutz_alltag_text),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Exakter Diff (Plan §3.3 `AenderungsVorschau`): an/aus mit Klartextnamen, aussperr-relevante IDs, PIN-Hinweis. */
@Composable
private fun Vorschau(z: SchutzZustand, anwenden: () -> Unit) {
    val d = z.diff ?: return
    VigilKarte(modifier = Modifier.testTag("vorschau")) {
        Text(stringResource(R.string.schutz_vorschau), style = MaterialTheme.typography.titleMedium)
        if (d.leer) {
            Text(stringResource(R.string.schutz_vorschau_leer), style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(
                stringResource(R.string.schutz_vorschau_zahlen, d.ein.size, d.aus.size),
                style = MaterialTheme.typography.bodyLarge,
            )
            IdListe(stringResource(R.string.schutz_vorschau_an), d.ein)
            IdListe(stringResource(R.string.schutz_vorschau_aus), d.aus)
            if (d.relevant.isNotEmpty()) {
                // M3-Befund 8: Klartextnamen statt Katalog-IDs.
                val namen = d.relevant.map { richtlinienName(it) }.joinToString(", ")
                Text(
                    stringResource(R.string.schutz_vorschau_relevant, namen),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (d.aus.isNotEmpty()) {
                Text(stringResource(R.string.schutz_vorschau_pin), style = MaterialTheme.typography.bodyMedium)
            }
        }
        z.ergebnis?.let { r ->
            Text(
                stringResource(R.string.schutz_ergebnis, r.schritte.size, r.abweichungen.size),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (z.abgebrochen) Text(stringResource(R.string.schutz_abgebrochen), style = MaterialTheme.typography.bodyLarge)
        Button(
            onClick = anwenden,
            enabled = !d.leer && !z.laeuft,
            modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("anwenden"),
        ) { Text(stringResource(R.string.schutz_anwenden)) }
    }
}

/** `forensik_schutz` und `usb_otg` außerhalb jeder Stufe (W1 §2.2); Aus verlangt der Pfad mit PIN. */
@Composable
private fun Einzelschalter(lage: Schutzlage, aktiv: Boolean, einzeln: (KatalogId, Boolean) -> Unit) {
    ListenAbschnitt(titel = stringResource(R.string.schutz_einzelschalter)) {
        Profile.EINZELSCHALTER.forEachIndexed { i, id ->
            if (i > 0) Trennlinie()
            val s = Standzeile.aus(lage, id)
            SchalterZeile(
                titel = richtlinienName(id),
                beschreibung = standText(s),
                an = s.sollAn,
                aktiv = aktiv,
                onAenderung = { einzeln(id, it) },
                modifier = Modifier.testTag("einzeln_${id.wert}"),
            )
        }
    }
}

/**
 * 0.8.1-Nachtest Befund 5: der Text unter „ADB-Sperre jetzt“ beschreibt den **aktuellen** Schalterzustand (an: Sperre
 * mit der Stufe samt Rückweg, Konzept „Aufheben stellt adb nicht her“; aus: adb bleibt vorerst offen). Einführung
 * (Stufen-Schritt) und Stufen-Seite nutzen denselben Text (E-48).
 */
@StringRes
internal fun adbJetztText(an: Boolean): Int =
    if (an) R.string.schutz_adb_jetzt_an_text else R.string.schutz_adb_jetzt_text

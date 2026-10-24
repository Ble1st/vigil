package de.ble1st.vigil.ui.suche

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.ui.R

/** Speichert den Suchzustand über Drehung und Zurück-Navigation (nur im Arbeitsspeicher, nie persistent). */
val SuchzustandSaver: Saver<Suchzustand, Any> = listSaver(
    save = {
        listOf(
            it.text,
            it.gruppen.joinToString(",") { g -> g.name },
            it.soll.name,
            it.nurAbweichend,
            it.nurAussperrRelevant,
            it.nurNichtUnterstuetzt,
        )
    },
    restore = {
        val werte = it.iterator()
        Suchzustand(
            text = werte.next() as String,
            gruppen = (werte.next() as String).split(',').filter { s -> s.isNotEmpty() }
                .map(Zuordnung::valueOf).toSet(),
            soll = SollFilter.valueOf(werte.next() as String),
            nurAbweichend = werte.next() as Boolean,
            nurAussperrRelevant = werte.next() as Boolean,
            nurNichtUnterstuetzt = werte.next() as Boolean,
        )
    },
)

/** Index je Sprachumgebung; wird bei Sprachwechsel neu gebaut. */
@Composable
fun rememberSuchindex(): RichtlinienIndex {
    val kontext = LocalContext.current
    val konfiguration = LocalConfiguration.current
    return remember(konfiguration) { Suchindex.bauen(kontext) }
}

/** Suchfeld (Tag `suche_feld`) mit „Suche leeren“; Beschriftung ist das Label, nicht nur ein Platzhalter. */
@Composable
fun SuchFeld(text: String, onText: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = text,
        onValueChange = onText,
        label = { Text(stringResource(R.string.suche_feld)) },
        singleLine = true,
        trailingIcon = if (text.isEmpty()) {
            null
        } else {
            {
                TextButton(
                    onClick = { onText("") },
                    modifier = Modifier.heightIn(min = VigilAbstand.trefferMin).testTag("suche_leeren"),
                ) { Text(stringResource(R.string.suche_leeren)) }
            }
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search,
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = VigilAbstand.trefferMin).testTag("suche_feld"),
    )
}

/**
 * Filter-Chips: Gruppe (Mehrfachauswahl), Soll an/aus (je ein Umschalter, gegenseitig ausschließend), Weicht ab,
 * Aussperrgefahr, Nicht unterstützt. [mitStand] = `false` deaktiviert die Zustandsfilter (Lage nicht lesbar).
 */
@Composable
fun SuchFilterChips(zustand: Suchzustand, onZustand: (Suchzustand) -> Unit, mitStand: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
        Text(stringResource(R.string.suche_filter), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            Zuordnung.entries.forEach { g ->
                Chip(
                    text = stringResource(Suchindex.gruppenName(g)),
                    gewaehlt = g in zustand.gruppen,
                    tag = "suche_gruppe_${g.name}",
                ) {
                    onZustand(zustand.gruppeUmschalten(g))
                }
            }
            Chip(
                stringResource(R.string.suche_chip_soll_an),
                zustand.soll == SollFilter.AN,
                "suche_soll_an",
                mitStand,
            ) { onZustand(zustand.sollUmschalten(SollFilter.AN)) }
            Chip(
                stringResource(R.string.suche_chip_soll_aus),
                zustand.soll == SollFilter.AUS,
                "suche_soll_aus",
                mitStand,
            ) { onZustand(zustand.sollUmschalten(SollFilter.AUS)) }
            Chip(
                stringResource(R.string.suche_chip_weicht_ab),
                zustand.nurAbweichend,
                "suche_weicht_ab",
                mitStand,
            ) { onZustand(zustand.copy(nurAbweichend = !zustand.nurAbweichend)) }
            Chip(
                stringResource(R.string.suche_chip_aussperr),
                zustand.nurAussperrRelevant,
                "suche_aussperr",
            ) { onZustand(zustand.copy(nurAussperrRelevant = !zustand.nurAussperrRelevant)) }
            Chip(
                stringResource(R.string.suche_chip_nicht_unterstuetzt),
                zustand.nurNichtUnterstuetzt,
                "suche_nicht_unterstuetzt",
                mitStand,
            ) { onZustand(zustand.copy(nurNichtUnterstuetzt = !zustand.nurNichtUnterstuetzt)) }
        }
    }
}

@Composable
private fun Chip(text: String, gewaehlt: Boolean, tag: String, aktiv: Boolean = true, onClick: () -> Unit) {
    FilterChip(
        selected = gewaehlt,
        onClick = onClick,
        enabled = aktiv,
        label = { Text(text) },
        modifier = Modifier.heightIn(min = VigilAbstand.trefferMin).testTag(tag),
    )
}

/** Trefferzahl als höfliche Live-Region (Tag `suche_anzahl`). */
@Composable
fun SuchTrefferzahl(treffer: Int, gesamt: Int) {
    Text(
        pluralStringResource(R.plurals.suche_anzahl, gesamt, treffer, gesamt),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("suche_anzahl"),
    )
}

/** Leerer Treffer: Hinweis und Knopf „Filter zurücksetzen“ (≥ 48 dp). */
@Composable
fun SuchLeer(zustand: Suchzustand, onZustand: (Suchzustand) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Text(
            stringResource(R.string.suche_keine_treffer),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("suche_leer"),
        )
        if (zustand.filterAktiv) {
            OutlinedButton(
                onClick = { onZustand(zustand.ohneFilter()) },
                modifier = Modifier.heightIn(min = VigilAbstand.trefferMin).testTag("suche_zuruecksetzen"),
            ) { Text(stringResource(R.string.suche_zuruecksetzen)) }
        }
    }
}

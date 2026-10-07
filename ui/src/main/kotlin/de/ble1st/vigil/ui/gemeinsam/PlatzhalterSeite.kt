package de.ble1st.vigil.ui.gemeinsam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.ui.R
import de.ble1st.vigil.ui.navigation.Seite

/**
 * Platzhalter einer Seite (M0): Titel, Zweck, Hinweis auf den Meilenstein, Verweise auf Folgeseiten.
 * Keine Fachlogik, keine Statusaussage (es gibt noch keinen Zustand, Plan §3.1 „wahrhaftig“).
 */
@Composable
fun PlatzhalterSeite(
    seite: Seite,
    onOeffnen: (Seite) -> Unit,
    zurueck: (() -> Unit)?,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    VigilSeite(titel = stringResource(seite.titel), zurueck = zurueck, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            Text(
                text = stringResource(seite.zweck),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.platzhalter, seite.meilenstein),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (seite.verweise.isNotEmpty()) {
            ListenAbschnitt(titel = stringResource(R.string.abschnitt_seiten)) {
                seite.verweise.forEachIndexed { i, ziel ->
                    if (i > 0) Trennlinie()
                    NavigationsZeile(titel = stringResource(ziel.titel), onClick = { onOeffnen(ziel) })
                }
            }
        }
    }
}

/** Platzhalter der Dialog-Route Nachweis. */
@Composable
fun NachweisPlatzhalter(onSchliessen: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = VigilFormen.sehrGross,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(VigilAbstand.xl),
            verticalArrangement = Arrangement.spacedBy(VigilAbstand.l),
        ) {
            Text(
                text = stringResource(Seite.NACHWEIS.titel),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(text = stringResource(Seite.NACHWEIS.zweck), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(R.string.platzhalter, Seite.NACHWEIS.meilenstein),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onSchliessen) { Text(stringResource(R.string.schliessen)) }
        }
    }
}

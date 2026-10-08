package de.ble1st.vigil.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.komponenten.ListenAbschnitt
import de.ble1st.vigil.design.komponenten.NavigationsZeile
import de.ble1st.vigil.design.komponenten.Trennlinie
import de.ble1st.vigil.design.komponenten.VigilSeite
import de.ble1st.vigil.ui.navigation.Seite

/**
 * **Testprobe** (seit M7 Dl. 1, vorher der Platzhalter aus M0 in `src/main`): Titel, Zweck, Meilenstein und Verweise
 * jeder Seite der Tabelle – für den 200-%-Schrift-Test aller Titel. In `src/main` gibt es keine Platzhalter mehr.
 */
@Composable
fun SeitenProbe(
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
                text = "Seite aus Meilenstein M${seite.meilenstein}.",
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

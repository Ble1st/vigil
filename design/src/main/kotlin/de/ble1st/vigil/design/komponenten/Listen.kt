package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.ble1st.vigil.design.R
import de.ble1st.vigil.design.VigilAbstand

/**
 * Grundkomponente 4 – Listen statt Karten (Plan §3.3, Vorbild Warden `WardenListen`): Abschnitt mit
 * Kopf, Zeilen mit Trennlinien.
 */
@Composable
fun ListenAbschnitt(
    modifier: Modifier = Modifier,
    titel: String? = null,
    inhalt: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (titel != null) AbschnittsKopf(titel)
        inhalt()
    }
}

/** Abschnittskopf in Akzentfarbe, als Überschrift ausgezeichnet. */
@Composable
fun AbschnittsKopf(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = VigilAbstand.s)
            .semantics { heading() },
    )
}

/** Linie zwischen Zeilen (Linien statt Rahmen). */
@Composable
fun Trennlinie(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, color = MaterialTheme.colorScheme.outlineVariant)
}

/** Zeile, die zu einer anderen Seite führt; ≥ 56 dp hoch, wächst mit der Schrift. */
@Composable
fun NavigationsZeile(
    titel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    untertitel: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (untertitel == null) VigilAbstand.zeileEinzeilig else VigilAbstand.zeileZweizeilig)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = VigilAbstand.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VigilAbstand.l),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            Text(text = titel, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (untertitel != null) {
                Text(
                    text = untertitel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.vigil_weiter),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(VigilAbstand.symbolBanner),
        )
    }
}

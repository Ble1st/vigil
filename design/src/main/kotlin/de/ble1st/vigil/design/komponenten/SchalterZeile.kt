package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import de.ble1st.vigil.design.VigilAbstand

/**
 * Grundkomponente 5 – Schalter als Zeile (Plan §3.3, Vorbild `RichtlinienZeile`): ganze Zeile bedienbar,
 * optional Badge (Risiko) und Folgezeile. Die Zeile entscheidet nichts: Abschwächen öffnet später
 * immer den Nachweis (Aufrufer).
 */
@Composable
fun SchalterZeile(
    titel: String,
    an: Boolean,
    onAenderung: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    beschreibung: String? = null,
    badge: (@Composable () -> Unit)? = null,
    aktiv: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = VigilAbstand.zeileEinzeilig)
            .toggleable(value = an, enabled = aktiv, role = Role.Switch, onValueChange = onAenderung)
            .padding(vertical = VigilAbstand.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VigilAbstand.l),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
            Text(text = titel, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (badge != null) badge()
            if (beschreibung != null) {
                Text(
                    text = beschreibung,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Semantik trägt die Zeile (toggleable); der Schalter selbst ist nur Anzeige.
        Switch(checked = an, onCheckedChange = null, enabled = aktiv)
    }
}

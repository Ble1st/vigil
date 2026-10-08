package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTheme

/**
 * Grundkomponente 6 – Karte (Plan §3.3): nur für Warnung, Fehler, Dialoginhalt, Aussperrgefahr, Vorschau,
 * Codes. Flach mit Linie, ohne Schatten.
 */
@Composable
fun VigilKarte(
    modifier: Modifier = Modifier,
    inhalt: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        // M7 Dl. 2: Karte als eine Einheit für TalkBack (Knöpfe darin bleiben eigene Fokusstellen).
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = VigilFormen.gross,
        color = VigilTheme.farben.karte,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(width = DUENN, color = MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(VigilAbstand.l),
            verticalArrangement = Arrangement.spacedBy(VigilAbstand.s),
            content = inhalt,
        )
    }
}

private val DUENN = androidx.compose.ui.unit.Dp.Hairline

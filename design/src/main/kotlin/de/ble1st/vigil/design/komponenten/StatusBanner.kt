package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTheme

/**
 * Grundkomponente 3 – Banner volle Breite (Eskalationsstufe 2+, Plan §3.2): 4-dp-Akzentstreifen,
 * 24-dp-Symbol, Statuswort, Titel, optional Text. Nie Farbe allein.
 */
@Composable
fun StatusBanner(
    stufe: StatusStufe,
    titel: String,
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    val f = VigilTheme.farben.status(stufe)
    Row(
        // M7 Dl. 2: Banner als Live-Region und eine Einheit (Statuswort + Titel + Text am Stück).
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .height(IntrinsicSize.Min)
            .clip(VigilFormen.mittel)
            .background(f.container),
    ) {
        Box(
            Modifier
                .width(VigilAbstand.xs)
                .fillMaxHeight()
                .background(f.badge),
        )
        Row(
            modifier = Modifier.padding(VigilAbstand.l),
            horizontalArrangement = Arrangement.spacedBy(VigilAbstand.m),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(stufe.symbol),
                contentDescription = null,
                tint = f.aufContainer,
                modifier = Modifier.size(VigilAbstand.symbolBanner),
            )
            Column(verticalArrangement = Arrangement.spacedBy(VigilAbstand.xs)) {
                Text(
                    text = stringResource(stufe.wort),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = f.aufContainer,
                )
                Text(
                    text = titel,
                    style = MaterialTheme.typography.titleMedium,
                    color = f.aufContainer,
                    modifier = Modifier.semantics { heading() },
                )
                if (text != null) {
                    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = f.aufContainer)
                }
            }
        }
    }
}

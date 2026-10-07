package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTheme

/**
 * Grundkomponente 7 – Badges (Plan §3.3, Vorbild `WardenBadges`): Status-Badge dunkel mit Weiß, Symbol
 * und Wort; Akzent-Badge tonal. `labelMedium`, nie kleiner.
 */
@Composable
fun StatusBadge(stufe: StatusStufe, modifier: Modifier = Modifier, text: String? = null) {
    val f = VigilTheme.farben
    Row(
        modifier = modifier
            .clip(VigilFormen.voll)
            .background(f.status(stufe).badge)
            .padding(horizontal = VigilAbstand.s, vertical = VigilAbstand.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VigilAbstand.xs),
    ) {
        Icon(
            painter = painterResource(stufe.symbol),
            contentDescription = null,
            tint = f.aufBadge,
            modifier = Modifier.size(BADGE_SYMBOL),
        )
        Text(
            text = text ?: stringResource(stufe.wort),
            style = MaterialTheme.typography.labelMedium,
            color = f.aufBadge,
        )
    }
}

/** Tonaler Hinweis-Badge in Akzentfarbe (z. B. „Experte“), keine Statusaussage. */
@Composable
fun AkzentBadge(text: String, modifier: Modifier = Modifier) {
    val f = VigilTheme.farben
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = f.aufTaste,
        modifier = modifier
            .clip(VigilFormen.voll)
            .background(f.taste)
            .padding(horizontal = VigilAbstand.s, vertical = VigilAbstand.xs),
    )
}

private val BADGE_SYMBOL = 16.dp

package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.design.VigilTypo

/**
 * Grundkomponente 2 – die eine große Aussage einer Seite („Geschützt.“), höchstens einmal je Bildschirm
 * (Plan §3.2/§3.3). Stufe OK/Hinweis: ohne Fläche, Symbol + Satz. Ab Warnung: als [StatusBanner].
 */
@Composable
fun StatusAussage(
    aussage: String,
    stufe: StatusStufe,
    modifier: Modifier = Modifier,
    satz: String? = null,
) {
    if (stufe.alsBanner) {
        StatusBanner(stufe = stufe, titel = aussage, text = satz, modifier = modifier)
        return
    }
    val farbe = VigilTheme.farben.status(stufe).akzent
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
        Icon(
            painter = painterResource(stufe.symbol),
            contentDescription = stringResource(stufe.wort),
            tint = farbe,
            modifier = Modifier.size(SYMBOL_GROESSE),
        )
        Text(
            text = aussage,
            style = VigilTypo.statusAussage,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        if (satz != null) {
            Text(
                text = satz,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val SYMBOL_GROESSE = 40.dp

package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.ble1st.vigil.design.R
import de.ble1st.vigil.design.VigilAbstand

/**
 * Grundkomponente 1 – jede Seite (Plan §3.3, Vorbild Warden `WardenSeite`): Kopfzeile hell wie die
 * Seite, ohne Schatten, Titel als Überschrift (TalkBack), wächst mit großer Schrift (keine feste Höhe).
 * Inhalt scrollt, ist höchstens 720 dp breit und endet an der Navigationsleiste (Insets).
 *
 * @param zurueck null = kein Zurück-Knopf (Startseite).
 * @param scrollen `false` = der Inhalt füllt die Seite ohne Scrollen (PIN-Seiten: der Ziffernblock sitzt unten an
 *   derselben Stelle wie im PIN-Dialog, M5-D2-Befund 6; der Inhalt scrollt dann selbst).
 */
@Composable
fun VigilSeite(
    titel: String,
    modifier: Modifier = Modifier,
    zurueck: (() -> Unit)? = null,
    scrollen: Boolean = true,
    inhalt: @Composable ColumnScope.() -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = VigilAbstand.kopfzeileMinHoehe)
                    .padding(horizontal = VigilAbstand.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (zurueck != null) {
                    IconButton(onClick = zurueck) {
                        Icon(
                            painter = painterResource(R.drawable.vigil_zurueck),
                            contentDescription = stringResource(R.string.vigil_zurueck),
                        )
                    }
                } else {
                    Spacer(Modifier.width(VigilAbstand.l))
                }
                Text(
                    text = titel,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = VigilAbstand.s, horizontal = VigilAbstand.xs)
                        .semantics { heading() },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (scrollen) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = VigilAbstand.inhaltMaxBreite)
                        .fillMaxWidth()
                        .then(if (scrollen) Modifier else Modifier.fillMaxSize())
                        .padding(horizontal = VigilAbstand.seitenrand, vertical = VigilAbstand.l),
                    verticalArrangement = Arrangement.spacedBy(VigilAbstand.xl),
                    content = inhalt,
                )
            }
        }
    }
}

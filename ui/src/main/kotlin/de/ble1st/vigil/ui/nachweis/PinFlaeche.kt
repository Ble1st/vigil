@file:Suppress("MatchingDeclarationName") // Bedienung + Fläche + Fenster gehören zusammen

package de.ble1st.vigil.ui.nachweis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTypo
import de.ble1st.vigil.design.komponenten.PinPunkte
import de.ble1st.vigil.design.komponenten.PinZiffernblock

/** Bedienung des Ziffernblocks einer [PinFlaeche]. */
class Ziffernbedienung(
    val ziffer: (Char) -> Unit,
    val loeschen: () -> Unit,
    val bestaetigen: () -> Unit,
    /** Beschriftung der Bestätigungstaste (Verb zuerst). */
    val text: String,
    val aktiv: Boolean,
    val bestaetigenAktiv: Boolean,
)

/**
 * **Die eine PIN-Fläche** aller PIN-Dialoge und PIN-Seiten (M5-D2-Befund 6: der Ziffernblock stand je Seite woanders –
 * App-Dialog, Kachel-Seite, Einführung, „PIN ändern“ –, ein Test mit festen Koordinaten traf andere Tasten). Aufbau:
 * oben [kopf], unten ein **Block fester Höhe** – PIN-Punkte, Meldung
 * auf festem Platz (zwei Zeilen, M4-Befund 14) und der Ziffernblock. Der Block sitzt immer am unteren Rand; Dialog
 * ([PinFenster]) und Seite (`VigilSeite(scrollen = false)`) haben denselben Abstand zum unteren Fensterrand, also steht
 * die „1“ überall an derselben Stelle. [neutral]: die Meldung ist ein Status („Wird geprüft …“), kein Fehler
 * (M6-D1 Befund 4).
 *
 * **B-8 (Emulatortest 23.10.2026):** Bei 200 % Schrift und großer Anzeigegröße war der feste Block höher als das
 * Fenster – der [kopf] bekam keine Höhe mehr („Abbrechen“ und „Mit Wiederherstellungscode“ fehlten), der Block wurde
 * unten abgeschnitten. Jetzt scrollt die **ganze** Fläche, wenn beides nicht passt; passt es, steht der Block wie
 * bisher am unteren Rand (eine füllende Lücke zwischen Kopf und Block, Mindesthöhe = Fensterhöhe).
 */
@Composable
fun PinFlaeche(
    ziffern: Int,
    meldung: String?,
    bedienung: Ziffernbedienung,
    modifier: Modifier = Modifier,
    countdown: Boolean = false,
    neutral: Boolean = false,
    kopf: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(VigilAbstand.l),
                content = kopf,
            )
            // Füllt bis zur Fensterhöhe (bei unbegrenzter Höhe zählt die Mindesthöhe); passt nichts, bleibt sie leer.
            Spacer(Modifier.weight(1f))
            PinBlock(ziffern, meldung, bedienung, countdown, neutral)
        }
    }
}

/** Der Block fester Höhe: PIN-Punkte, Meldung auf festem Platz und der Ziffernblock. */
@Composable
private fun PinBlock(
    ziffern: Int,
    meldung: String?,
    bedienung: Ziffernbedienung,
    countdown: Boolean,
    neutral: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = VigilAbstand.l).testTag("pin_block"),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PinPunkte(ziffern)
        Text(
            meldung.orEmpty(),
            style = if (countdown) VigilTypo.countdown else MaterialTheme.typography.bodyLarge,
            // M6-D1 Befund 4: „Wird geprüft …“ ist ein Status, kein Fehler – neutrale Farbe.
            color = if (neutral) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            minLines = MELDUNG_ZEILEN,
            maxLines = MELDUNG_ZEILEN,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("pin_meldung"),
        )
        PinZiffernblock(
            onZiffer = bedienung.ziffer,
            onLoeschen = bedienung.loeschen,
            onBestaetigen = bedienung.bestaetigen,
            bestaetigen = bedienung.text,
            aktiv = bedienung.aktiv,
            bestaetigenAktiv = bedienung.bestaetigenAktiv,
            modifier = Modifier.testTag("pin_ziffernblock"),
        )
    }
}

/**
 * Hülle einer [PinFlaeche] im **Dialogfenster**: füllt das Fenster, gleiche Ränder wie eine Seite (Seitenrand,
 * unten [VigilAbstand.l] über der Navigationsleiste) – damit liegt der Ziffernblock wie auf den PIN-Seiten.
 */
@Composable
fun PinFenster(inhalt: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier
                    .widthIn(max = VigilAbstand.inhaltMaxBreite)
                    .fillMaxSize()
                    .padding(horizontal = VigilAbstand.seitenrand, vertical = VigilAbstand.l),
            ) { inhalt() }
        }
    }
}

/** Fester Platz der Meldungszeile (M4-Befund 14). */
private const val MELDUNG_ZEILEN = 2

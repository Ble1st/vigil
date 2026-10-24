package de.ble1st.vigil.design.komponenten

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ble1st.vigil.design.R
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilTheme

/**
 * PIN-Punkte (Plan §3.3 `PinZiffernblock`): zeigt nur die **Zahl** der eingegebenen Ziffern, nie die Ziffern
 * selbst; TalkBack hört „n Ziffern eingegeben“.
 */
@Composable
fun PinPunkte(anzahl: Int, modifier: Modifier = Modifier) {
    val beschreibung = pluralStringResource(R.plurals.vigil_pin_ziffern, anzahl, anzahl)
    Row(
        modifier = modifier
            .heightIn(min = VigilAbstand.xl)
            .semantics { contentDescription = beschreibung },
        horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(anzahl) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(12.dp),
            ) {}
        }
    }
}

/**
 * Ziffernblock für PIN-Eingaben ohne Tastatur-App (Plan §3.3: „keine IME für PIN“ – eine fremde Tastatur sieht
 * die PIN nie). Tasten ≥ 64 dp hoch, tonale Akzentfläche (`taste`), runde Form. Unten links Löschen, unten rechts
 * die Bestätigung ([bestaetigen], Verb zuerst).
 *
 * **S-06 Tapjacking:** Solange der Ziffernblock sichtbar ist, verwirft die Ansicht Berührungen, wenn ein anderes
 * Fenster sie verdeckt (`filterTouchesWhenObscured`) – ein Overlay kann keine PIN „mittippen“.
 */
@Composable
fun PinZiffernblock(
    onZiffer: (Char) -> Unit,
    onLoeschen: () -> Unit,
    onBestaetigen: () -> Unit,
    bestaetigen: String,
    modifier: Modifier = Modifier,
    aktiv: Boolean = true,
    bestaetigenAktiv: Boolean = true,
) {
    val reihen = listOf("123", "456", "789")
    val ansicht = LocalView.current
    DisposableEffect(ansicht) {
        val vorher = ansicht.filterTouchesWhenObscured
        ansicht.filterTouchesWhenObscured = true
        onDispose { ansicht.filterTouchesWhenObscured = vorher }
    }
    Column(
        modifier = modifier.widthIn(max = 360.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(VigilAbstand.s),
    ) {
        reihen.forEach { reihe ->
            Row(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
                reihe.forEach { z -> Taste(z.toString(), aktiv, Modifier.weight(1f)) { onZiffer(z) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(VigilAbstand.s)) {
            LoeschTaste(aktiv, Modifier.weight(1f), onLoeschen)
            Taste("0", aktiv, Modifier.weight(1f)) { onZiffer('0') }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                // B-8 (Emulatortest 23.10.2026): bei 200 % Schrift **und** großer Anzeigegröße (Dichte 560) blieb für
                // die Beschriftung kaum Breite – „Verify“ wurde zu „Veri“ abgeschnitten, weil die kleinste Stufe in sp
                // mitwächst. Bei großer Schrift daher schmaler Innenrand und eine Untergrenze in dp (wächst nicht mit).
                val dichte = LocalDensity.current
                val gross = dichte.fontScale >= GROSSE_SCHRIFT
                val innen = if (gross) PaddingValues(horizontal = VigilAbstand.xs) else ButtonDefaults.ContentPadding
                Button(
                    onClick = onBestaetigen,
                    enabled = aktiv && bestaetigenAktiv,
                    contentPadding = innen,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VigilAbstand.pinTasteMinHoehe),
                ) {
                    // M3-Befund 6: bei 200 % Schrift nie umbrechen („Weite / r“) – eine Zeile, Schrift schrumpft.
                    val stil = MaterialTheme.typography.labelLarge
                    val klein = if (gross) with(dichte) { MIN_SCHRIFT_GROSS.toSp() } else MIN_SCHRIFT
                    Text(
                        bestaetigen,
                        style = stil,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = klein, maxFontSize = stil.fontSize),
                    )
                }
            }
        }
        Spacer(Modifier.heightIn(min = VigilAbstand.xs))
    }
}

/** Löschen als Symbol (kein Wortbruch bei 200 % Schrift), TalkBack sagt „Löschen“. */
@Composable
private fun LoeschTaste(aktiv: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val f = VigilTheme.farben
    Button(
        onClick = onClick,
        enabled = aktiv,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = f.taste, contentColor = f.aufTaste),
        modifier = modifier.heightIn(min = VigilAbstand.pinTasteMinHoehe),
    ) {
        Icon(
            painter = painterResource(R.drawable.vigil_zurueck),
            contentDescription = stringResource(R.string.vigil_pin_loeschen),
        )
    }
}

@Composable
private fun Taste(text: String, aktiv: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val f = VigilTheme.farben
    Button(
        onClick = onClick,
        enabled = aktiv,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = f.taste, contentColor = f.aufTaste),
        modifier = modifier.heightIn(min = VigilAbstand.pinTasteMinHoehe),
    ) { Text(text, style = MaterialTheme.typography.headlineSmall) }
}

/** Kleinste Schrift der Bestätigungstaste bei großer Systemschrift (noch lesbar, kein Umbruch). */
private val MIN_SCHRIFT = 10.sp

/** B-8: ab dieser Schriftgröße schmaler Innenrand der Bestätigungstaste und eine feste Untergrenze in dp. */
private const val GROSSE_SCHRIFT = 1.5f

/** B-8: kleinste Schrift der Bestätigungstaste bei großer Systemschrift – in dp, wächst mit der Schriftgröße nicht. */
private val MIN_SCHRIFT_GROSS = 10.dp

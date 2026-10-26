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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilAbstand
import de.ble1st.vigil.design.VigilFormen
import de.ble1st.vigil.design.VigilTheme

/**
 * Grundkomponente 7 – Badges (Plan §3.3, Vorbild `WardenBadges`): Status-Badge dunkel mit Weiß, Symbol
 * und Wort; Akzent-Badge tonal. `labelMedium`, nie kleiner. **L-B1 (Feature-Test 4, 1.1.4):** die Form wächst mit
 * mehrzeiligem Text ([plakettenform]).
 */
@Composable
fun StatusBadge(stufe: StatusStufe, modifier: Modifier = Modifier, text: String? = null) {
    val f = VigilTheme.farben
    val stil = MaterialTheme.typography.labelMedium
    Row(
        modifier = modifier
            .clip(plakettenform(stil))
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
            style = stil,
            color = f.aufBadge,
        )
    }
}

/**
 * **L-B1 (Feature-Test 4, 1.1.4): die Plakette wächst mit mehrzeiligem Text.** Einzeilig bleibt sie eine Pille (Ecken =
 * halbe Höhe, genau wie bisher [VigilFormen.voll]); bricht der Text um (langer Ausfallgrund, 200 % Schrift), wird sie
 * ein abgerundetes Rechteck mit den Ecken von [VigilFormen.mittel]. Das volle Oval schnitt bei fünf Zeilen die erste
 * und letzte Zeile an den Rundungen ab („A“ von „Ausfall“, „26“ von „26.10.2026“ auf der Wächterseite
 * „Benachrichtigungen“ mit zwei stummen Kanälen). Entschieden wird an der Höhe: ab dem [MEHRZEILIG_AB]-Fachen der
 * Höhe einer einzeiligen Plakette (zwei Zeilen sind immer darüber) – ohne Zustand, ohne zweiten Durchlauf.
 */
@Composable
private fun plakettenform(stil: TextStyle): Shape {
    val d = LocalDensity.current
    val einzeilig = with(d) {
        val zeile = when {
            stil.lineHeight.isSp -> stil.lineHeight.toPx()
            stil.fontSize.isSp -> stil.fontSize.toPx() * ZEILE_ZU_SCHRIFT
            else -> ERSATZ_ZEILE.toPx()
        }
        (VigilAbstand.xs * 2).toPx() + maxOf(BADGE_SYMBOL.toPx(), zeile)
    }
    val ecke = with(d) { MEHRZEILIG_ECKE.toPx() }
    return remember(einzeilig, ecke) { Plakettenform(einzeilig, ecke) }
}

/** L-B1: Pille bis zur Höhe einer Zeile, darüber abgerundetes Rechteck mit festen Ecken. */
private class Plakettenform(private val einzeiligPx: Float, private val eckePx: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val halb = size.minDimension / 2f
        val r = if (size.height < einzeiligPx * MEHRZEILIG_AB) halb else minOf(eckePx, halb)
        return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(r)))
    }

    override fun equals(other: Any?): Boolean =
        other is Plakettenform && other.einzeiligPx == einzeiligPx && other.eckePx == eckePx

    override fun hashCode(): Int = 31 * einzeiligPx.hashCode() + eckePx.hashCode()
}

/** L-B1: ab diesem Vielfachen der einzeiligen Höhe gilt eine Plakette als mehrzeilig. */
private const val MEHRZEILIG_AB = 1.5f

/** L-B1: Ecken einer mehrzeiligen Plakette – wie [VigilFormen.mittel] (12 dp, die halbe Höhe einer Zeile bei 100 %). */
private val MEHRZEILIG_ECKE = 12.dp

/** Zeilenhöhe aus der Schriftgröße, falls der Stil keine eigene Zeilenhöhe hat (Material-Typografie: ~1,2). */
private const val ZEILE_ZU_SCHRIFT = 1.2f
private val ERSATZ_ZEILE = 16.sp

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

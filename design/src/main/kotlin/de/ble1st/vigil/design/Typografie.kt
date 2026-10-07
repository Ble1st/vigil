package de.ble1st.vigil.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens

/**
 * Typografie (Plan §3.2): Systemschrift, alle Größen in sp, Silbentrennung an (deutsche Komposita bei
 * 200 % Schrift). M3-Skala unverändert außer `headlineSmall` halbfett.
 */
fun vigilTypografie(): Typography {
    val b = Typography()
    fun TextStyle.t() = copy(hyphens = Hyphens.Auto)
    return Typography(
        displayLarge = b.displayLarge.t(), displayMedium = b.displayMedium.t(), displaySmall = b.displaySmall.t(),
        headlineLarge = b.headlineLarge.t(), headlineMedium = b.headlineMedium.t(),
        headlineSmall = b.headlineSmall.t().copy(fontWeight = FontWeight.SemiBold),
        titleLarge = b.titleLarge.t(), titleMedium = b.titleMedium.t(), titleSmall = b.titleSmall.t(),
        bodyLarge = b.bodyLarge.t(), bodyMedium = b.bodyMedium.t(), bodySmall = b.bodySmall.t(),
        labelLarge = b.labelLarge.t(), labelMedium = b.labelMedium.t(), labelSmall = b.labelSmall.t(),
    )
}

/** Zusatzrollen neben der M3-Skala (Plan §3.2). */
object VigilTypo {
    /** Die eine große Statusaussage je Bildschirm („Geschützt.“): `displayMedium` 45 sp, normal. */
    val statusAussage: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Normal)

    /** Große Zahl mit tabellarischen Ziffern. */
    val zahl: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum")

    /** Countdown (PIN-Sperre) mit tabellarischen Ziffern. */
    val countdown: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum")

    /** Hashes, Urteil-Codes: Monospace, kopierbar. */
    val code: TextStyle
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
}

package de.ble1st.vigil.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LocalWaldFarben = staticCompositionLocalOf { WaldFarben.HELL }

/**
 * Theme jeder Vigil-Fläche (Plan §3.3). Hell/Dunkel folgt dem System; **keine dynamischen Farben**
 * (Material You aus, Statusfarben nie harmonisiert) – es gibt dafür bewusst keinen Parameter.
 */
@Composable
fun VigilTheme(
    dunkel: Boolean = isSystemInDarkTheme(),
    inhalt: @Composable () -> Unit,
) {
    val farben = if (dunkel) WaldFarben.DUNKEL else WaldFarben.HELL
    CompositionLocalProvider(LocalWaldFarben provides farben) {
        MaterialTheme(
            colorScheme = farbschema(farben),
            typography = vigilTypografie(),
            shapes = VigilFormen.m3,
            content = inhalt,
        )
    }
}

/** Zugriff auf die Vigil-Tokens neben `MaterialTheme`. */
object VigilTheme {
    val farben: WaldFarben
        @Composable @ReadOnlyComposable
        get() = LocalWaldFarben.current
}

/**
 * Jede M3-Rolle aus den Wald-Tokens, damit nichts aus der lila M3-Grundpalette durchscheint. Ein Akzent
 * für primary/secondary/tertiary (wenige Farben). `error` = Gefahr-Akzent.
 */
internal fun farbschema(f: WaldFarben): ColorScheme {
    val basis = if (f.dunkel) darkColorScheme() else lightColorScheme()
    return basis.copy(
        primary = f.akzent,
        onPrimary = f.aufAkzent,
        primaryContainer = f.taste,
        onPrimaryContainer = f.aufTaste,
        inversePrimary = f.inversAkzent,
        secondary = f.akzent,
        onSecondary = f.aufAkzent,
        secondaryContainer = f.taste,
        onSecondaryContainer = f.aufTaste,
        tertiary = f.akzent,
        onTertiary = f.aufAkzent,
        tertiaryContainer = f.taste,
        onTertiaryContainer = f.aufTaste,
        background = f.seite,
        onBackground = f.aufFlaeche,
        surface = f.seite,
        onSurface = f.aufFlaeche,
        surfaceVariant = f.linie,
        onSurfaceVariant = f.aufFlaecheGedaempft,
        // Flach: keine Tönung erhöhter Flächen mit dem Akzent.
        surfaceTint = f.seite,
        inverseSurface = f.invers,
        inverseOnSurface = f.aufInvers,
        error = f.gefahr.akzent,
        onError = if (f.dunkel) f.aufInvers else Color.White,
        errorContainer = f.gefahr.container,
        onErrorContainer = f.gefahr.aufContainer,
        outline = f.umriss,
        outlineVariant = f.linie,
        scrim = Color.Black,
        surfaceBright = f.flaecheHell,
        surfaceDim = f.flaecheGedimmt,
        surfaceContainerLowest = f.containerLowest,
        surfaceContainerLow = f.containerLow,
        surfaceContainer = f.container,
        surfaceContainerHigh = f.containerHigh,
        surfaceContainerHighest = f.containerHighest,
    )
}

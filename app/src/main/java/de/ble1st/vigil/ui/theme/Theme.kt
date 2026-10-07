package de.ble1st.vigil.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/** Feste Farbschemata: dynamische Farben (Material You) sind bewusst aus. */
private val HellesSchema = lightColorScheme()
private val DunklesSchema = darkColorScheme()

/** Material3-Theme von Vigil. */
@Composable
fun VigilTheme(
    dunkel: Boolean = isSystemInDarkTheme(),
    inhalt: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (dunkel) DunklesSchema else HellesSchema,
        content = inhalt
    )
}

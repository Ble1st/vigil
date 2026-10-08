package de.ble1st.vigil.ui.navigation

import androidx.compose.runtime.Composable

/**
 * Eine Zusatzseite, die nur der **Debug-Build** liefert (`:app/src/debug`, Plan §3.4 Zeile `Debug`); `:ui` kennt
 * ihren Inhalt nicht, der Release liefert keine (Konsist: kein Debug-Werkzeug in `src/main`). Erreichbar über die
 * Einstellungen.
 */
class Zusatzseite(val titel: String, val inhalt: @Composable (zurueck: () -> Unit) -> Unit) {
    companion object {
        fun route(i: Int): String = "zusatz/$i"
    }
}

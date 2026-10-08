package de.ble1st.vigil

import androidx.compose.runtime.Composable
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.Oberflaeche
import de.ble1st.vigil.ui.navigation.Meldungsziel
import de.ble1st.vigil.ui.navigation.VigilNavigation

/**
 * Wurzel der Oberfläche: Theme (hell/dunkel nach System, keine dynamischen Farben) + NavHost. Die
 * Verdrahtung von Hand (Plan §2.2) steht in [Dienste] (M2), gebaut von [VigilApplication].
 */
@Composable
fun VigilApp(bedienung: Oberflaeche, ziel: Meldungsziel? = null) {
    VigilTheme {
        VigilNavigation(bedienung, ziel = ziel)
    }
}

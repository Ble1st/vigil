package de.ble1st.vigil.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.navigation.Seite
import de.ble1st.vigil.ui.navigation.VigilNavigation
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Titel aller Seiten der Tabelle (Plan §3.4, über die [SeitenProbe]) hell und dunkel bei 200 % Schrift: Titel
 * sichtbar, kein Text
 * abgeschnitten. Und: jede Route ist im NavHost registriert.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class SeitenTest {
    @get:Rule
    val regel = createComposeRule()

    private val kontext = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun titel(s: Seite) = kontext.getString(s.titel)

    private fun alleSeitenBei200Prozent(dunkel: Boolean) {
        var aktuell by mutableStateOf(Seite.START)
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = 2f)) {
                VigilTheme(dunkel = dunkel) { SeitenProbe(seite = aktuell, onOeffnen = {}, zurueck = {}) }
            }
        }
        Seite.entries.filter { it != Seite.NACHWEIS }.forEach { s ->
            regel.runOnIdle { aktuell = s }
            regel.waitForIdle()
            assertTrue("Titel fehlt: ${s.name}", regel.onAllNodesWithText(titel(s)).fetchSemanticsNodes().isNotEmpty())
            regel.pruefeKeinAbgeschnittenerText()
        }
    }

    @Test fun hell200Prozent() = alleSeitenBei200Prozent(dunkel = false)

    @Test fun dunkel200Prozent() = alleSeitenBei200Prozent(dunkel = true)

    @Test
    fun jedeRouteIstImNavHostRegistriert() {
        lateinit var nav: NavHostController
        regel.setContent {
            nav = rememberNavController()
            VigilTheme(dunkel = false) { VigilNavigation(TestOberflaeche(), nav = nav) }
        }
        assertTrue(regel.onAllNodesWithText(titel(Seite.START)).fetchSemanticsNodes().isNotEmpty())
        Seite.entries.filter { it != Seite.START }.forEach { s ->
            regel.runOnIdle { nav.navigate(s.route) }
            regel.waitForIdle()
            val gefunden = regel.onAllNodesWithText(titel(s)).fetchSemanticsNodes()
            assertTrue("Route ohne Ziel: ${s.name}", gefunden.isNotEmpty())
            regel.runOnIdle { nav.popBackStack() }
            regel.waitForIdle()
        }
    }

    @Test
    fun `BF-09 - ein leerer Navigationsstapel zeigt wieder die Startseite statt einer leeren Oberflaeche`() {
        lateinit var nav: NavHostController
        regel.setContent {
            nav = rememberNavController()
            VigilTheme(dunkel = false) { VigilNavigation(TestOberflaeche(), nav = nav) }
        }
        regel.waitForIdle()
        regel.runOnIdle { nav.popBackStack() }
        regel.waitForIdle()
        assertTrue(regel.onAllNodesWithText(titel(Seite.START)).fetchSemanticsNodes().isNotEmpty())
    }
}

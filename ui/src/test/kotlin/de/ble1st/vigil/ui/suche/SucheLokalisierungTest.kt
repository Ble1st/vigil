package de.ble1st.vigil.ui.suche

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.schutz.KatalogInhalt
import de.ble1st.vigil.ui.schutz.SchutzZustand
import de.ble1st.vigil.ui.schutz.Schutzlage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Englische Sprachumgebung: Oberfläche englisch, „factory reset“ findet `factory_reset`. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h2400dp-xhdpi")
class SucheLokalisierungTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun vorhanden(tag: String) =
        regel.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `Suche englisch - Beschriftung, Treffer und Zaehlung`() {
        val z = SchutzZustand(
            lage = Schutzlage(
                wahl = Richtlinienwahl(Stufe.ALLTAG),
                soll = emptySet(),
                offen = emptySet(),
                ist = Katalog.ids.associateWith { false },
                unterstuetzt = Katalog.ids,
                frpKonten = 0,
            ),
            gelesen = true,
        )
        regel.setContent { VigilTheme(dunkel = false) { KatalogInhalt(z, {}) {} } }
        regel.waitForIdle()
        regel.onNodeWithText("Search policies").assertExists()
        regel.onNodeWithTag("suche_feld").performTextInput("factory reset")
        regel.waitForIdle()
        assertTrue(vorhanden("rl_factory_reset"))
        assertFalse(vorhanden("rl_cellular_2g"))
        regel.onNodeWithTag("suche_anzahl").assertExists()
        regel.onNodeWithText("Deviates").assertExists()
        regel.onNodeWithText("Block reset in Settings").assertExists()
    }
}

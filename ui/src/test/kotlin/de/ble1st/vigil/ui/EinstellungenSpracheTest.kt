package de.ble1st.vigil.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.einstellungen.EinstellungenInhalt
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.einstellungen.Einstellungswege
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * B-8 (Emulatortest Runde 2): Einstellungen › Sprache zeigte in der englischen Oberfläche „German“ – die englische
 * Übersetzung des festen Werts war falsch. Vigil hat keine eigene App-Sprache (keine `localeConfig`, kein
 * `setApplicationLocales`): die Oberfläche folgt dem System, wirksam ist die Sprache der gewählten Ressourcen. Die
 * Zeile nennt deshalb genau diese – je Ressourcensprache ihr eigener Name.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class SpracheBasis(private val erwartet: String, private val falsch: String) {
    @get:Rule
    val regel = createComposeRule()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    @Test
    fun `Sprachzeile nennt die wirksame Sprache der Oberflaeche`() {
        val z = EinstellungenViewModel(TestOberflaeche()).also { it.laden() }.stand.value
        regel.setContent { VigilTheme(dunkel = false) { EinstellungenInhalt(z, {}, Einstellungswege(), {}, {}) {} } }
        regel.onNodeWithText(erwartet).assertExists()
        regel.onNodeWithText(falsch, substring = true).assertDoesNotExist()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h2400dp-xhdpi")
class EinstellungenSpracheEnglischTest : SpracheBasis("follows the system (English)", "German")

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")
class EinstellungenSpracheDeutschTest : SpracheBasis("folgt dem System (Deutsch)", "English")

package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.ui.waechter.AutomatikInhalt
import de.ble1st.vigil.ui.waechter.AutomatikZustand
import de.ble1st.vigil.ui.waechter.Automatikbedienung
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TAG = "au_diebstahl_mikrofon"

/** Zustand der Seite Automatik (Testoberfläche) mit den Automatik-Werten [werte]. */
private fun zustand(werte: Einstellwerte): AutomatikZustand {
    val s = runBlocking { TestOberflaeche().apply { this.werte = werte }.automatikstand() }
    return AutomatikZustand(s, gelesen = true)
}

/** N18 auf der Seite Automatik (Deutsch): Schalter mit Text, Switch-Rolle, Standard aus, Ändern über `werte`. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
class AutomatikMikrofonTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `Schalter aus mit Text, Switch-Rolle, Klick gibt den Wert an die Bedienung`() {
        var neu: Einstellwerte? = null
        val b = Automatikbedienung(werte = { neu = it })
        regel.setContent { VigilTheme(dunkel = false) { AutomatikInhalt(zustand(Einstellwerte()), {}, {}, b) } }
        regel.onNodeWithTag(TAG).performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
            .assertHasClickAction()
            .assertIsEnabled()
        regel.onNodeWithText("Mikrofon bei Sperre stummschalten").assertExists()
        regel.onNodeWithText("Anrufe annehmen bleibt möglich", substring = true).assertExists()
        regel.onNodeWithText("Sprachassistent am Sperrbildschirm nicht", substring = true).assertExists()
        regel.onNodeWithTag(TAG).performClick()
        assertEquals(true, neu?.mikrofonBeiSperre)
    }

    @Test
    fun `an zeigt den Zustand, ohne Bereitschaft gesperrt`() {
        regel.setContent {
            VigilTheme(dunkel = true) {
                AutomatikInhalt(
                    zustand(Einstellwerte(mikrofonBeiSperre = true)).copy(laeuft = true),
                    {},
                    {},
                    Automatikbedienung(),
                )
            }
        }
        regel.onNodeWithTag(TAG).performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
            .assertIsNotEnabled()
    }
}

/** N18 auf Englisch: eigener Text, kein deutscher Rest. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class AutomatikMikrofonEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `englischer Titel und Hinweis auf Anrufe und Sprachassistent`() {
        regel.setContent {
            VigilTheme(dunkel = false) { AutomatikInhalt(zustand(Einstellwerte()), {}, {}, Automatikbedienung()) }
        }
        regel.onNodeWithTag(TAG).performScrollTo()
        regel.onNodeWithText("Mute the microphone when locked").assertExists()
        regel.onNodeWithText("Answering calls stays possible", substring = true).assertExists()
        regel.onNodeWithText("voice assistant on the lock screen does not", substring = true).assertExists()
        regel.onNodeWithText("Mikrofon", substring = true).assertDoesNotExist()
    }
}

package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.waechter.AutomatikInhalt
import de.ble1st.vigil.ui.waechter.AutomatikViewModel
import de.ble1st.vigil.ui.waechter.AutomatikZustand
import de.ble1st.vigil.ui.waechter.Automatikbedienung
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TAG = "au_diebstahl_kamera"

/** Zustand der Seite Automatik (Testoberfläche) mit den Automatik-Werten [werte]. */
private fun zustand(werte: Einstellwerte): AutomatikZustand {
    val s = runBlocking { TestOberflaeche().apply { this.werte = werte }.automatikstand() }
    return AutomatikZustand(s, gelesen = true)
}

/** Kamera bei Sperre auf der Seite Automatik (Deutsch): Schalter mit Text, Switch-Rolle, Standard aus. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
class AutomatikKameraTest {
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
        regel.onNodeWithText("Kamera bei Sperre abschalten").assertExists()
        regel.onNodeWithText("Videoanrufe bei gesperrtem Gerät gehen dann nicht", substring = true).assertExists()
        regel.onNodeWithText("bleibt die Kamera ohnehin aus", substring = true).assertExists()
        regel.onNodeWithTag(TAG).performClick()
        assertEquals(true, neu?.kameraBeiSperre)
        assertEquals(false, neu?.mikrofonBeiSperre)
    }

    @Test
    fun `an zeigt den Zustand, ohne Bereitschaft gesperrt`() {
        regel.setContent {
            VigilTheme(dunkel = true) {
                AutomatikInhalt(
                    zustand(Einstellwerte(kameraBeiSperre = true)).copy(laeuft = true),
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

/** Kamera bei Sperre auf Englisch: eigener Text, kein deutscher Rest. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class AutomatikKameraEnglischTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `englischer Titel und Hinweis auf Videoanrufe`() {
        regel.setContent {
            VigilTheme(dunkel = false) { AutomatikInhalt(zustand(Einstellwerte()), {}, {}, Automatikbedienung()) }
        }
        regel.onNodeWithTag(TAG).performScrollTo()
        regel.onNodeWithText("Turn off the camera when locked").assertExists()
        regel.onNodeWithText("video calls while locked then don't work", substring = true).assertExists()
        regel.onNodeWithText("Kamera", substring = true).assertDoesNotExist()
    }
}

/** Ändern nur mit PIN (wie `mikrofonBeiSperre`), über das ViewModel ohne Oberfläche. */
@OptIn(ExperimentalCoroutinesApi::class)
class AutomatikKameraPinTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"

    @Test
    fun `Kamera bei Sperre ein und aus nur mit PIN`() {
        val ui = TestOberflaeche().apply {
            wahl = Richtlinienwahl(Stufe.ALLTAG)
            nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
            nachweis.codesErzeugen(ersetzen = false)
        }
        val vm = AutomatikViewModel(ui).also { it.laden() }
        fun pinEingeben() {
            assertTrue(vm.fluss.dialog.value is Dialogzustand.Pin)
            pin.forEach(vm.fluss::ziffer)
            vm.fluss.pinBestaetigen()
        }
        val w = vm.stand.value.stand!!.werte!!
        assertFalse(w.kameraBeiSperre)
        vm.werte(w.copy(kameraBeiSperre = true))
        assertFalse(ui.werte!!.kameraBeiSperre)
        pinEingeben()
        assertTrue(ui.werte!!.kameraBeiSperre)
        assertEquals(R.string.au_gespeichert, vm.stand.value.meldung)
        vm.werte(ui.werte!!.copy(kameraBeiSperre = false))
        assertTrue(ui.werte!!.kameraBeiSperre)
        pinEingeben()
        assertFalse(ui.werte!!.kameraBeiSperre)
    }
}

/**
 * Roborazzi-Referenzbild des neuen Schalters (hell und dunkel). Die Seitenbilder (`SeitenBilderTest`, 1400 dp) enden
 * vor dem Abschnitt Diebstahl-Sperre – deshalb hier nur der Schalter selbst, ohne abgeschnittenen Text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h4000dp-mdpi")
class AutomatikKameraBildTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun `Schalter Kamera bei Sperre hell und dunkel`() {
        var dunkel by mutableStateOf(false)
        regel.setContent {
            VigilTheme(dunkel = dunkel) {
                AutomatikInhalt(zustand(Einstellwerte(kameraBeiSperre = true)), {}, {}, Automatikbedienung())
            }
        }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            regel.onNodeWithTag(TAG).captureRoboImage(
                "src/test/screenshots/automatik_kamera_${if (d) "dunkel" else "hell"}.png",
            )
        }
    }
}

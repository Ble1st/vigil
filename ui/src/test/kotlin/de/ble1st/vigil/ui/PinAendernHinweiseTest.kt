package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.einstellungen.PinAendernInhalt
import de.ble1st.vigil.ui.einstellungen.PinAendernZustand
import de.ble1st.vigil.ui.einstellungen.PinPhase
import de.ble1st.vigil.ui.einstellungen.Pineingabe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Hinweise aus dem Emulatortest vom 23.10.2026 (Runde 2): „PIN vergessen?“ steht nur im ersten Schritt (alte PIN bzw.
 * Code), und die 10–14 s lange Code-Prüfung zeigt „wird geprüft“ statt eines leeren Felds ohne Rückmeldung.
 */
@RunWith(RobolectricTestRunner::class)
class PinAendernHinweiseTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun zeigen(z: PinAendernZustand) =
        regel.setContent { VigilTheme(dunkel = false) { PinAendernInhalt(z, false, {}, Pineingabe()) } }

    @Test
    fun `PIN vergessen nur bei der alten PIN, nicht bei der neuen`() {
        zeigen(PinAendernZustand(phase = PinPhase.ALT))
        regel.onNodeWithTag("pin_vergessen").assertExists()
    }

    @Test
    fun `in Neue PIN eingeben kein PIN-vergessen-Link`() {
        zeigen(PinAendernZustand(phase = PinPhase.NEU))
        regel.onNodeWithTag("pin_vergessen").assertDoesNotExist()
    }

    @Test
    fun `nach dem Code in der Wiederholung kein Rueckweg-Link`() {
        zeigen(PinAendernZustand(phase = PinPhase.WIEDERHOLUNG, mitCode = true))
        regel.onNodeWithTag("pin_vergessen").assertDoesNotExist()
    }

    @Test
    fun `Code-Pruefung zeigt den Fortschritt`() {
        zeigen(PinAendernZustand(phase = PinPhase.CODE, mitCode = true, laeuft = true))
        regel.onNodeWithTag("pin_code_laeuft").assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.pin_code_prueft)).assertExists()
    }
}

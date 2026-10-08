package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.ui.waechter.ReaktionenInhalt
import de.ble1st.vigil.ui.waechter.ReaktionenZustand
import de.ble1st.vigil.ui.waechter.Reaktionsauswahl
import de.ble1st.vigil.ui.waechter.Reaktionsbedienung
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compose auf Robolectric (M5 Dl. 4): Reaktionen zeigen nur die erlaubte Menge, Hinweis „kein Löschen“. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h4000dp-xhdpi")
class M5ComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `Reaktionen - Notfall-PIN bietet nur Melden, Sperren, Neustart`() {
        val art = Ereignisart.NOTFALL_PIN
        val std = Reaktionstabelle.standard(art)
        val z = ReaktionenZustand(Belegung.STANDARD, gelesen = true, auswahl = Reaktionsauswahl(art, std, std))
        regel.setContent { VigilTheme(dunkel = false) { ReaktionenInhalt(z, {}, Reaktionsbedienung()) } }
        regel.onNodeWithTag("re_kein_loeschen").assertExists()
        regel.onNodeWithTag("reaktion_NOTFALL_PIN").assertExists()
        listOf("MELDEN", "SPERREN", "NEUSTART_BFU").forEach { regel.onNodeWithTag("re_aktion_$it").assertExists() }
        listOf("WLAN_AUS", "BT_AUS", "STUFE_ANHEBEN", "KIOSK_EIN").forEach {
            regel.onNodeWithTag("re_aktion_$it").assertDoesNotExist()
        }
        regel.onNodeWithTag("re_richtlinien").assertDoesNotExist()
        // Standardbelegung: kein „Standard wiederherstellen“.
        regel.onNodeWithTag("re_standard").assertDoesNotExist()
    }

    @Test
    fun `Reaktionen - SIM bietet Kiosk mit Hinweis ab M6, eigene Zeile hat Standard-Knopf`() {
        val art = Ereignisart.SIM_ENTNOMMEN_GESPERRT
        val b = Belegung.STANDARD.mit(art, Reaktionstabelle.standard(Ereignisart.ADB_AN))
        val z = ReaktionenZustand(b, gelesen = true, auswahl = Reaktionsauswahl(art, b.fuer(art), b.fuer(art)))
        regel.setContent { VigilTheme(dunkel = false) { ReaktionenInhalt(z, {}, Reaktionsbedienung()) } }
        regel.onNodeWithTag("re_aktion_KIOSK_EIN").assertExists()
        regel.onNodeWithTag("re_richtlinien").assertExists()
        regel.onNodeWithTag("re_standard").assertExists()
    }
}

package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.sicherheit.Bremsstand
import de.ble1st.vigil.ui.nachweis.Urteiltexte
import de.ble1st.vigil.ui.start.EinfuehrungSeite
import de.ble1st.vigil.ui.start.EinfuehrungViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Compose-UI auf Robolectric (Plan §6.1): Einführung in Pflichtreihenfolge ohne Zurück, Nachweis (falsche PIN ⇒
 * Bremse, richtige ⇒ Token für genau den Auftrag), Vollständigkeit der Urteiltexte.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
class OberflaecheComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int, vararg a: Any) = regel.activity.getString(id, *a)

    private fun tippen(pin: String, knopf: String) {
        pin.forEach { regel.onNodeWithText(it.toString()).performClick() }
        regel.onNodeWithText(knopf).performClick()
        regel.waitForIdle()
    }

    private fun zurueck() {
        regel.runOnUiThread { regel.activity.onBackPressedDispatcher.onBackPressed() }
        regel.waitForIdle()
    }

    @Test
    fun `Einfuehrung - Pflichtreihenfolge, Zurueck verboten`() {
        val ui = TestOberflaeche()
        val vm = EinfuehrungViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { EinfuehrungSeite(vm) {} } }
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.einf_fortschritt, 1, 5)).assertExists()

        zurueck()
        assertFalse(regel.activity.isFinishing)
        regel.onNodeWithText(text(R.string.einf_pin_erste)).assertExists()

        tippen("482915", text(R.string.weiter))
        regel.onNodeWithText(text(R.string.einf_pin_zweite)).assertExists()
        tippen("482915", text(R.string.einf_pin_setzen))
        regel.onNodeWithText(text(R.string.einf_fortschritt, 2, 5)).assertExists()

        zurueck()
        regel.onNodeWithText(text(R.string.einf_codes_titel)).assertExists()
        regel.onNodeWithText(text(R.string.einf_codes_erzeugen)).performClick()
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.weiter)).assertIsNotEnabled()
        regel.onNodeWithText(text(R.string.einf_codes_notiert)).performClick()
        regel.onNodeWithText(text(R.string.weiter)).assertIsEnabled().performClick()
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.einf_fortschritt, 3, 5)).assertExists()
        regel.onNodeWithText(text(R.string.einf_export_knopf)).assertExists()
        // Die Codes sind nach „notiert“ nirgends mehr im Zustand.
        assertEquals(null, vm.stand.value.codes)

        // Export (SAF) ersetzt: der Stand sagt „exportiert“, die Seite folgt beim Neulesen.
        ui.exportiert = true
        vm.laden()
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.einf_stufe_titel)).assertExists()
        zurueck()
        regel.onNodeWithText(text(R.string.einf_stufe_titel)).assertExists()
    }

    @Test
    fun `Nachweis - falsche PIN bremst, richtige gibt das Token fuer genau den Auftrag`() {
        val ui = TestOberflaeche()
        ui.nachweis.pinSetzen("482915".toCharArray(), "482915".toCharArray())
        ui.nachweis.codesErzeugen(false)
        ui.codesNotiert = true
        ui.exportiert = true
        val adb = KatalogId("debugging")
        ui.antworten = mutableListOf(
            Ergebnis.BrauchtFrischePin(setOf(adb)),
            Ergebnis.BrauchtFrischePin(setOf(adb)),
            Ergebnis.Ausgefuehrt(emptyList(), true),
        )
        val vm = EinfuehrungViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { EinfuehrungSeite(vm) {} } }
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.stufe_alltag)).performClick()
        regel.onNodeWithText(text(R.string.einf_stufe_anwenden, text(R.string.stufe_alltag))).performClick()
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.nachweis_titel)).assertExists()

        repeat(5) { tippen("000001", text(R.string.nachweis_pruefen)) }
        regel.onNodeWithText(text(R.string.nachweis_gesperrt, 30)).assertExists()
        assertEquals(1, ui.auftraege.size)

        ui.uhr.weiter(30_000)
        ui.bremse.stand = Bremsstand()
        regel.onNodeWithText(text(R.string.abbrechen)).performClick()
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.einf_stufe_anwenden, text(R.string.stufe_alltag))).performClick()
        regel.waitForIdle()
        tippen("482915", text(R.string.nachweis_pruefen))
        assertEquals(3, ui.auftraege.size)
        val n = requireNotNull(ui.auftraege.last().second.nachweis)
        assertEquals(setOf(adb), n.umfang)
        assertEquals(ui.auftraege.last().first, n.auftrag)
        regel.onNodeWithText(text(R.string.einf_abschluss_titel)).assertExists()
    }

    @Test
    fun `jeder der 19 Pruefcodes hat Titel und Was-tun-Text`() {
        assertEquals(19, Pruefcode.entries.size)
        val titel = Pruefcode.entries.map { text(Urteiltexte.zu(it).titel) }
        Pruefcode.entries.forEach { c ->
            val t = Urteiltexte.zu(c)
            assertTrue("Titel leer: $c", text(t.titel).isNotBlank())
            assertTrue("Was tun leer: $c", text(t.tun).length > 20)
        }
        assertEquals("Titel doppelt", titel.size, titel.toSet().size)
    }
}

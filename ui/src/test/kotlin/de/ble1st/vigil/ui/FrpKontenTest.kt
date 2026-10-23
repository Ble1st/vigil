package de.ble1st.vigil.ui

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Wertmangel
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.einstellungen.EinstellungenZustand
import de.ble1st.vigil.ui.einstellungen.FrpKontenInhalt
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * E-54 (M7 Dl. 2): FRP-Konten – Speichern nur mit PIN, danach steht die Konto-ID in den Maßnahmenwerten (daraus
 * entsteht `Fakten.frpKonten`); ungültige IDs fragen gar nicht erst nach der PIN; die Seite zeigt Gerätekonten und
 * nimmt nur Ziffern an.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
class FrpKontenTest {
    @get:Rule
    val regel = createComposeRule()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"
    private val id = "123456789012345678901"

    private fun ui() = TestOberflaeche().apply {
        wahl = Richtlinienwahl(Stufe.ALLTAG)
        nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        nachweis.codesErzeugen(ersetzen = false)
    }

    @Test
    fun `FRP-Konto speichern nur mit PIN`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.wert(Einstellwerte(frpKonten = listOf(id)))
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Pin)
        assertEquals(emptyList<String>(), ui.werte?.frpKonten)
        pin.forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertEquals(listOf(id), ui.werte?.frpKonten)
        assertEquals(R.string.werte_gespeichert, vm.stand.value.meldung)
    }

    @Test
    fun `falsche PIN speichert nichts, ungueltige ID fragt nicht`() {
        val ui = ui()
        val vm = EinstellungenViewModel(ui).also { it.laden() }
        vm.wert(Einstellwerte(frpKonten = listOf(id)))
        "999999".forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        vm.fluss.abbrechen()
        assertEquals(emptyList<String>(), ui.werte?.frpKonten)
        vm.wert(Einstellwerte(frpKonten = listOf("max@example.org")))
        assertNull(vm.fluss.dialog.value)
        assertEquals(R.string.werte_ungueltig, vm.stand.value.meldung)
    }

    @Test
    fun `Werte - Konto-ID nur Ziffern, ohne Doppelte, betrifft frp_policy`() {
        assertEquals(Wertmangel.FRP_KONTO, Einstellwerte(frpKonten = listOf("abc")).mangel())
        assertEquals(Wertmangel.FRP_KONTO, Einstellwerte(frpKonten = listOf(id, id)).mangel())
        assertNull(Einstellwerte(frpKonten = listOf(id)).mangel())
        assertEquals(setOf(Einstellwerte.FRP), Einstellwerte().betroffen(Einstellwerte(frpKonten = listOf(id))))
    }

    @Test
    fun `Seite - Geraetekonten sichtbar, Speichern erst mit Ziffern`() {
        val l = runBlocking { ui().einstellungslage() }.copy(googleKonten = listOf("max@example.org"))
        val gespeichert = mutableListOf<Einstellwerte>()
        regel.setContent {
            VigilTheme(dunkel = false) { FrpKontenInhalt(EinstellungenZustand(l), {}) { gespeichert += it } }
        }
        regel.onNodeWithText("max@example.org").assertExists()
        regel.onNodeWithTag("frp_speichern").performScrollTo().assertIsNotEnabled()
        regel.onNodeWithTag("frp_id").performScrollTo().performTextInput("12ab34")
        regel.onNodeWithTag("frp_speichern").performScrollTo().performClick()
        assertEquals(listOf(listOf("1234")), gespeichert.map { it.frpKonten })
    }
}

package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Ebene
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.schutz.KatalogSeite
import de.ble1st.vigil.ui.schutz.SchutzViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Katalog auf Robolectric: genau 26 Kern sichtbar, Experte eingeklappt (≤ 20), aufklappbar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
class SchutzComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun vorhanden(tag: String) =
        regel.onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `Katalog - 26 Kern sichtbar, Zusatz sichtbar, Experte eingeklappt und hoechstens 20`() {
        val ui = TestOberflaeche().apply { wahl = Richtlinienwahl(Stufe.ALLTAG) }
        val vm = SchutzViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { KatalogSeite(vm, {}) {} } }
        regel.waitForIdle()

        val kern = Katalog.auf(Ebene.KERN)
        val experte = Katalog.auf(Ebene.EXPERTE)
        assertEquals(26, kern.size)
        assertTrue(experte.size <= Katalog.EXPERTE_HOECHSTENS)
        kern.forEach { assertTrue("Kern fehlt: $it", vorhanden("rl_${it.wert}")) }
        Katalog.auf(Ebene.ZUSATZ).forEach { assertTrue("Zusatz fehlt: $it", vorhanden("rl_${it.wert}")) }
        experte.forEach { assertTrue("Experte sichtbar: $it", !vorhanden("rl_${it.wert}")) }

        regel.onNodeWithTag("experte_kopf").performScrollTo().performClick()
        regel.waitForIdle()
        experte.forEach { assertTrue("Experte fehlt nach Aufklappen: $it", vorhanden("rl_${it.wert}")) }
    }
}

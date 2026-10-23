package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.frist.Fristanzeige
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Ebene
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.ui.frist.FristViewModel
import de.ble1st.vigil.ui.schutz.KatalogSeite
import de.ble1st.vigil.ui.schutz.RichtlinieSeite
import de.ble1st.vigil.ui.schutz.SchutzSeite
import de.ble1st.vigil.ui.schutz.SchutzViewModel
import de.ble1st.vigil.ui.start.EinfuehrungSeite
import de.ble1st.vigil.ui.start.EinfuehrungViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Katalog auf Robolectric: genau 33 Kern sichtbar, Experte eingeklappt (≤ 20), aufklappbar; Schalter „ADB-Sperre jetzt“
 * mit zustandsabhängigem Text in Einführung und Stufen-Seite (0.8.1-Nachtest Befund 5).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")
class SchutzComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun vorhanden(tag: String) =
        regel.onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `Katalog - 33 Kern sichtbar, Zusatz sichtbar, Experte eingeklappt und hoechstens 20`() {
        val ui = TestOberflaeche().apply { wahl = Richtlinienwahl(Stufe.ALLTAG) }
        val vm = SchutzViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { KatalogSeite(vm, {}) {} } }
        regel.waitForIdle()

        val kern = Katalog.auf(Ebene.KERN)
        val experte = Katalog.auf(Ebene.EXPERTE)
        assertEquals(33, kern.size)
        assertTrue(experte.size <= Katalog.EXPERTE_HOECHSTENS)
        kern.forEach { assertTrue("Kern fehlt: $it", vorhanden("rl_${it.wert}")) }
        Katalog.auf(Ebene.ZUSATZ).forEach { assertTrue("Zusatz fehlt: $it", vorhanden("rl_${it.wert}")) }
        experte.forEach { assertTrue("Experte sichtbar: $it", !vorhanden("rl_${it.wert}")) }

        regel.onNodeWithTag("experte_kopf").performScrollTo().performClick()
        regel.waitForIdle()
        experte.forEach { assertTrue("Experte fehlt nach Aufklappen: $it", vorhanden("rl_${it.wert}")) }
    }

    @Test
    fun `BF-03 - Richtlinienseite liest nach Jetzt wieder einschalten Soll und Ist neu`() {
        val ui = TestOberflaeche().apply {
            wahl = Richtlinienwahl(Stufe.ALLTAG)
            offeneFristen = listOf(
                Fristanzeige(nr = 3L, ids = setOf(KatalogId("camera_dpm")), restMs = 600_000L, versuche = 0),
            )
        }
        val vm = SchutzViewModel(ui, ui)
        val fristen = FristViewModel(ui)
        regel.setContent {
            VigilTheme(dunkel = false) { RichtlinieSeite(vm, "camera_dpm", {}, null, fristen = fristen) }
        }
        regel.waitForIdle()
        val vorher = ui.schutzlageLesungen
        regel.onNodeWithTag("frist_jetzt_3").performScrollTo().performClick()
        regel.waitForIdle()
        assertEquals(listOf("jetzt 3"), ui.fristAktionen)
        assertTrue("Seite hat neu gelesen", ui.schutzlageLesungen > vorher)
    }

    private fun text(id: Int) = regel.activity.getString(id)

    /** Schalter „ADB-Sperre jetzt“: der Text darunter folgt dem Zustand (an ⇒ Sperre + Rückweg, aus ⇒ adb offen). */
    private fun adbTextFolgtDemSchalter() {
        regel.waitForIdle()
        regel.onNodeWithTag("adb_jetzt").performScrollTo().assertIsOn()
        regel.onNodeWithText(text(R.string.schutz_adb_jetzt_an_text)).assertExists()
        regel.onNodeWithText(text(R.string.schutz_adb_jetzt_text)).assertDoesNotExist()

        regel.onNodeWithTag("adb_jetzt").performClick()
        regel.waitForIdle()
        regel.onNodeWithTag("adb_jetzt").assertIsOff()
        regel.onNodeWithText(text(R.string.schutz_adb_jetzt_text)).assertExists()
        regel.onNodeWithText(text(R.string.schutz_adb_jetzt_an_text)).assertDoesNotExist()

        regel.onNodeWithTag("adb_jetzt").performClick()
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.schutz_adb_jetzt_an_text)).assertExists()
    }

    @Test
    fun `Nachtest 081 Befund 5 - Einfuehrung Stufen-Schritt, ADB-Text folgt dem Schalter`() {
        val pin = "482915"
        val ui = TestOberflaeche().apply {
            nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
            codesNotiert = true
            exportiert = true
        }
        checkNotNull(ui.nachweis.codesErzeugen(ersetzen = false))
        val vm = EinfuehrungViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { EinfuehrungSeite(vm) {} } }
        regel.waitForIdle()
        regel.onNodeWithText(text(R.string.einf_stufe_titel)).assertExists()
        adbTextFolgtDemSchalter()
        // Der Rückweg steht im An-Text (Aufheben stellt adb nicht her).
        assertTrue(text(R.string.schutz_adb_jetzt_an_text).contains("Rückweg"))
    }

    @Test
    fun `Nachtest 081 Befund 5 - Stufen-Seite, ADB-Text folgt dem Schalter`() {
        val ui = TestOberflaeche().apply { wahl = Richtlinienwahl(Stufe.ALLTAG) }
        val vm = SchutzViewModel(ui)
        regel.setContent { VigilTheme(dunkel = false) { SchutzSeite(vm, {}, onKatalog = {}) } }
        adbTextFolgtDemSchalter()
    }
}

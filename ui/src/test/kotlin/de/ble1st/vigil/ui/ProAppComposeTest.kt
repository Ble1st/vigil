package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Appzustand
import de.ble1st.vigil.ui.schutz.AppsInhalt
import de.ble1st.vigil.ui.schutz.AppsZustand
import de.ble1st.vigil.ui.schutz.Appsaktionen
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.Appslogik
import de.ble1st.vigil.ui.schutz.Appzeile
import de.ble1st.vigil.ui.schutz.apps.Appsfilter
import de.ble1st.vigil.ui.schutz.apps.Appsliste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pro-App-Menü: Mobilfunkdaten je App und „Browser härten“ (nur bei Chromium-Browsern) auf der Detailseite. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
class ProAppComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private val normal: Appzeile = M4Beispiele.app.copy(
        paket = "org.example.neu",
        pausiert = false,
        vonVigilPausiert = false,
        entzogen = emptySet(),
        mobildatenIst = false,
    )

    private val chrome: Appzeile = normal.copy(paket = "com.android.chrome", name = "Chrome", browserIst = false)

    private fun detail(app: Appzeile, a: Appsaktionen = Appsaktionen()) {
        val z = AppsZustand(Appslage(listOf(app), zeroTrustAn = true), gelesen = true, detail = app.paket)
        regel.setContent { VigilTheme(dunkel = false) { AppsInhalt(z, {}, a) } }
    }

    private fun zeileMit(tag: String, text: String) = regel.onNode(
        hasTestTag(tag) and hasAnyDescendant(hasText(text, substring = true)),
        useUnmergedTree = true,
    )

    @Test
    fun `Mobilfunkdaten - Zeile, Hinweis zum Heim-WLAN, Sperren ruft die Regel`() {
        val gesehen = mutableListOf<Triple<Appregel, String?, Appzustand>>()
        detail(normal, Appsaktionen(regel = { _, r, p, z -> gesehen += Triple(r, p, z) }))
        regel.onNodeWithTag("mobildaten_hinweis").performScrollTo()
        zeileMit("regel_MOBILDATEN", "Standard").assertExists()
        regel.onNodeWithTag("browser_hinweis").assertDoesNotExist()
        regel.onNodeWithTag("mobildaten_VERBOTEN").performScrollTo().performClick()
        assertEquals(listOf(Triple(Appregel.MOBILDATEN, null, Appzustand.VERBOTEN)), gesehen)
    }

    @Test
    fun `Mobilfunkdaten gesperrt - Gesperrt, Freigeben mit PIN, Abweichung als Chip`() {
        detail(normal.copy(mobildatenGesperrt = true, mobildatenIst = false))
        regel.onNodeWithTag("regel_MOBILDATEN").performScrollTo()
        zeileMit("regel_MOBILDATEN", "Gesperrt").assertExists()
        zeileMit("regel_MOBILDATEN", "mit PIN").assertExists()
        regel.onNodeWithTag("abweichung_regel_MOBILDATEN", useUnmergedTree = true).assertExists()
        regel.onNodeWithTag("mobildaten_STANDARD").assertExists()
    }

    @Test
    fun `Browser - nur bei Chromium, Haerten ruft die Regel, Hinweis nennt chrome-policy`() {
        val gesehen = mutableListOf<Appregel>()
        detail(chrome, Appsaktionen(regel = { _, r, _, _ -> gesehen += r }))
        regel.onNodeWithTag("browser_hinweis").performScrollTo()
        regel.onNode(hasTestTag("browser_hinweis") and hasText("chrome://policy", substring = true)).assertExists()
        regel.onNodeWithTag("browser_VERBOTEN").performScrollTo().performClick()
        assertEquals(listOf(Appregel.BROWSER), gesehen)
    }

    @Test
    fun `Browser gehaertet - Zustand Gehaertet und Zuruecknehmen mit PIN`() {
        detail(chrome.copy(browserGehaertet = true, browserIst = true))
        regel.onNodeWithTag("regel_BROWSER").performScrollTo()
        zeileMit("regel_BROWSER", "Gehärtet").assertExists()
        regel.onNodeWithTag("browser_STANDARD").performScrollTo()
        zeileMit("regel_BROWSER", "zurücknehmen").assertExists()
    }

    @Test
    fun `Sofortanzeige nach ausgefuehrtem Auftrag`() {
        val l = Appslage(listOf(normal, chrome), zeroTrustAn = true)
        val m = Appslogik.nach(l, Auftrag.Mobildaten(normal.paket, true, Herkunft.OBERFLAECHE)).apps.first()
        assertTrue(m.mobildatenGesperrt && m.mobildatenIst == true)
        val b = Appslogik.nach(l, Auftrag.Browser(chrome.paket, true, Herkunft.OBERFLAECHE)).apps.last()
        assertTrue(b.browserGehaertet && b.browserIst == true)
    }

    @Test
    fun `System-Apps - ohne Filter ausgeblendet, unter System, Pausiert und Abweichung sichtbar`() {
        val sys = normal.copy(paket = "com.google.android.youtube", system = true)
        val pausiert = sys.copy(paket = "com.example.werbung", pausiert = true, vonVigilPausiert = true)
        assertFalse(Appsliste.passt(sys, Appsfilter.ALLE))
        assertTrue(Appsliste.passt(sys, Appsfilter.SYSTEM))
        assertFalse(Appsliste.passt(normal, Appsfilter.SYSTEM))
        assertTrue(Appsliste.passt(pausiert, Appsfilter.PAUSIERT))
        assertFalse(Appsliste.passt(sys.copy(vertraut = true), Appsfilter.VERTRAUT))
        val abw = sys.copy(mobildatenGesperrt = true, mobildatenIst = false)
        assertTrue(Appsliste.passt(abw, Appsfilter.ABWEICHUNG))
        assertEquals(listOf(normal), Appsliste.gefiltert(listOf(normal, sys), Appsfilter.ALLE, ""))
    }

    @Test
    fun `System-App - Kennung, Warnhinweis vor dem Pausieren, kein Verweigern`() {
        detail(normal.copy(paket = "com.google.android.youtube", system = true))
        regel.onNodeWithTag("system_com.google.android.youtube").assertExists()
        regel.onNodeWithTag("system_hinweis").performScrollTo()
        regel.onNode(hasTestTag("system_hinweis") and hasText("Notruf", substring = true)).assertExists()
        regel.onNodeWithTag("pausieren").performScrollTo()
        regel.onNodeWithTag("regel_RECHT_CAMERA_VERBOTEN").assertDoesNotExist()
        regel.onNodeWithTag("system_rechte").performScrollTo()
    }
}

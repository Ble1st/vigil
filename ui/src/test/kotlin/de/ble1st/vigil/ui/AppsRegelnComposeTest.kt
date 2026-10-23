package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.waechter.Appregel
import de.ble1st.vigil.kern.waechter.Appzustand
import de.ble1st.vigil.ui.schutz.AppsInhalt
import de.ble1st.vigil.ui.schutz.AppsZustand
import de.ble1st.vigil.ui.schutz.Appsaktionen
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.Appzeile
import de.ble1st.vigil.ui.schutz.apps.Appsfilter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compose auf Robolectric: die Detailseite je App aus dem Register, Filter und Suche der Liste (Pro-App-Menü). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
class AppsRegelnComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private val normal: Appzeile = M4Beispiele.app.copy(
        paket = "org.example.neu",
        name = "Neue App",
        pausiert = false,
        vonVigilPausiert = false,
        befunde = emptySet(),
        gewaehrt = setOf(M4Beispiele.KAMERA, M4Beispiele.KONTAKTE),
        entzogen = emptySet(),
    )

    private fun detail(app: Appzeile, a: Appsaktionen = Appsaktionen()) {
        val z = AppsZustand(Appslage(listOf(app), zeroTrustAn = true), gelesen = true, detail = app.paket)
        regel.setContent { VigilTheme(dunkel = false) { AppsInhalt(z, {}, a) } }
    }

    private fun zeileMit(tag: String, text: String) = regel.onNode(
        hasTestTag(tag) and hasAnyDescendant(hasText(text, substring = true)),
        useUnmergedTree = true,
    )

    @Test
    fun `Detail - Regelzeilen aus dem Register, geerbt und ueberschrieben, Pausieren ohne PIN-Hinweis`() {
        detail(normal)
        regel.onNodeWithTag("regel_AUSFUEHREN").performScrollTo()
        zeileMit("regel_AUSFUEHREN", "Geerbt").assertExists()
        zeileMit("regel_AUSFUEHREN", "Standard").assertExists()
        regel.onNodeWithTag("regel_RECHT_CAMERA").assertExists()
        regel.onNodeWithTag("regel_RECHT_READ_CONTACTS").assertExists()
        regel.onNodeWithTag("regel_VERTRAUEN").assertExists()
        regel.onNodeWithTag("pausieren").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `Detail - Pausieren und Verweigern rufen die Regel mit Zielzustand auf`() {
        val gesehen = mutableListOf<Triple<Appregel, String?, Appzustand>>()
        detail(normal, Appsaktionen(regel = { _, r, p, z -> gesehen += Triple(r, p, z) }))
        regel.onNodeWithTag("pausieren").performScrollTo().performClick()
        regel.onNodeWithTag("regel_RECHT_READ_CONTACTS_VERBOTEN").performScrollTo().performClick()
        assertEquals(
            listOf(
                Triple(Appregel.AUSFUEHREN, null, Appzustand.VERBOTEN),
                Triple(Appregel.RECHT, M4Beispiele.KONTAKTE, Appzustand.VERBOTEN),
            ),
            gesehen,
        )
    }

    @Test
    fun `Detail - pausierte App zeigt Ueberschrieben und Zuruecksetzen, Abweichung als Chip`() {
        detail(M4Beispiele.app.copy(pausiert = false)) // Soll pausiert, Gerät meldet aktiv
        regel.onNodeWithTag("regel_AUSFUEHREN").performScrollTo()
        zeileMit("regel_AUSFUEHREN", "Überschrieben").assertExists()
        regel.onNodeWithTag("abweichung_regel_AUSFUEHREN", useUnmergedTree = true).assertExists()
        zeileMit("regel_AUSFUEHREN", "Zurücksetzen").assertExists()
        regel.onNodeWithTag("freigeben").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `Detail - geschuetzte App bietet kein Pausieren und kein Verweigern an`() {
        detail(normal.copy(geschuetzt = true))
        regel.onNodeWithTag("geschuetzt").performScrollTo().assertExists()
        regel.onNodeWithTag("pausieren").assertDoesNotExist()
        regel.onNodeWithTag("regel_RECHT_CAMERA_VERBOTEN").assertDoesNotExist()
    }

    @Test
    fun `Liste - Filterchips und Suchfeld, leeres Ergebnis wird gesagt`() {
        val gewaehlt = mutableListOf<Appsfilter>()
        val z = AppsZustand(M4Beispiele.apps, gelesen = true, suche = "gibt es nicht")
        regel.setContent {
            VigilTheme(dunkel = false) { AppsInhalt(z, {}, Appsaktionen(filter = { gewaehlt += it })) }
        }
        regel.onNodeWithTag("apps_suche").assertExists()
        regel.onNodeWithTag("apps_nichts_gefunden").assertExists()
        regel.onNodeWithTag("apps_filter_PAUSIERT").performClick()
        assertEquals(listOf(Appsfilter.PAUSIERT), gewaehlt)
    }

    @Test
    fun `Liste - Filter Pausiert zeigt nur die pausierte App`() {
        val z = AppsZustand(M4Beispiele.apps, gelesen = true, filter = Appsfilter.PAUSIERT)
        regel.setContent { VigilTheme(dunkel = false) { AppsInhalt(z, {}, Appsaktionen()) } }
        regel.onNodeWithTag("app_${M4Beispiele.app.paket}").assertExists()
        regel.onNodeWithTag("app_org.example.notizen").assertDoesNotExist()
    }
}

package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.schutz.AppsInhalt
import de.ble1st.vigil.ui.schutz.AppsZustand
import de.ble1st.vigil.ui.schutz.Appsaktionen
import de.ble1st.vigil.ui.schutz.EingabeInhalt
import de.ble1st.vigil.ui.waechter.WaechterInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Compose auf Robolectric (M4 Dl. 4): die Wächter-Seite zeigt den Ausfall **getrennt** vom Zustand; Apps hat für
 * Sensorrechte keinen Zurückgeben-Knopf; Eingabe: System-Tastatur nicht abschaltbar.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
class M4ComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `Waechter-Seite zeigt Ausfall getrennt vom Zustand`() {
        val z = WaechterZustand(M4Beispiele.waechter, gelesen = true)
        regel.setContent { VigilTheme(dunkel = false) { WaechterInhalt(z, {}, {}, {}, {}) } }
        fun mitText(tag: String, text: String) = regel.onNode(
            hasTestTag(tag) and hasAnyDescendant(hasText(text, substring = true)),
            useUnmergedTree = true,
        )
        // Bedienungshilfen: Zustand „in Ordnung“ UND getrennt davon der Ausfall – zwei eigene Badges.
        mitText("zustand_BEDIENUNGSHILFEN", "in Ordnung").assertExists()
        mitText("ausfall_BEDIENUNGSHILFEN", "Bedienungshilfen nicht lesbar").assertExists()
        mitText("zustand_BEDIENUNGSHILFEN", "Ausfall").assertDoesNotExist()
        // ADB: Zustand gemeldet, aber kein Ausfall – stattdessen die Prüfzeile.
        mitText("zustand_ADB", "gemeldet").assertExists()
        regel.onNodeWithTag("ausfall_ADB", useUnmergedTree = true).assertDoesNotExist()
        regel.onNodeWithTag("pruefung_ADB", useUnmergedTree = true).assertExists()
        // M5 Dl. 4: kein „kommt“ mehr – die Automaten stehen mit Zustand und Prüfung da.
        regel.onNodeWithText("SIM entnommen – kommt").assertDoesNotExist()
        regel.onNodeWithTag("zustand_SIM_NOTSCHALTER", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `Apps - zurueckgegebenes Sensorrecht zeigt Weg zu den App-Einstellungen`() {
        val zurueck = M4Beispiele.app.copy(entzogen = emptySet(), zurueckgegeben = setOf(M4Beispiele.KAMERA))
        val lage = M4Beispiele.apps.copy(apps = listOf(zurueck))
        val z = AppsZustand(lage, gelesen = true, detail = zurueck.paket)
        regel.setContent { VigilTheme(dunkel = false) { AppsInhalt(z, {}, Appsaktionen()) } }
        regel.onNodeWithTag("rechte_zurueck").assertDoesNotExist()
        // K-1 (1.1.3): das Recht mit Namen, nicht als Kennung.
        regel.onNodeWithTag("selbst_erteilen_hinweis").performScrollTo().assertTextContains("Kamera", true)
        regel.onNodeWithTag("app_einstellungen").performScrollTo().assertIsEnabled()
        regel.onNodeWithTag("freigeben").performScrollTo().assertIsEnabled()
    }

    @Test
    fun `Apps - Zurueckgeben-Knopf nennt auch Sensorrechte`() {
        val z = AppsZustand(M4Beispiele.apps, gelesen = true, detail = M4Beispiele.app.paket)
        regel.setContent { VigilTheme(dunkel = false) { AppsInhalt(z, {}, Appsaktionen()) } }
        regel.onNodeWithTag("rechte_zurueck").performScrollTo().assertTextContains("Kontakte lesen", true)
            .assertTextContains("Kamera", true)
        regel.onNodeWithTag("selbst_erteilen_hinweis").assertDoesNotExist()
    }

    @Test
    fun `Apps - Zero-Trust-Hinweisband, wenn aus`() {
        val z = AppsZustand(M4Beispiele.apps, gelesen = true)
        regel.setContent { VigilTheme(dunkel = false) { AppsInhalt(z, {}, Appsaktionen()) } }
        regel.onNodeWithTag("zt_aus").assertExists()
        regel.onNodeWithTag("app_de.ble1st.vigil.testapp").assertExists()
    }

    @Test
    fun `Eingabe - System-Tastatur nicht abschaltbar, Dritt-Dienst schaltbar, L4 sichtbar`() {
        regel.setContent {
            VigilTheme(dunkel = false) { EingabeInhalt(M4Beispiele.eingabe, emptySet(), false, {}) { _, _ -> } }
        }
        regel.onNodeWithTag("eingabe_system_com.android.inputmethod.latin").performScrollTo().assertIsNotEnabled()
        regel.onNodeWithTag("eingabe_system_com.android.talkback").performScrollTo().assertIsNotEnabled()
        regel.onNodeWithTag("eingabe_dritt_org.example.tastatur").performScrollTo().assertIsEnabled()
        regel.onNodeWithTag("l4_L4_IME_FEHLT").assertExists()
    }
}

package de.ble1st.vigil.design

import androidx.compose.material3.Text
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import de.ble1st.vigil.design.komponenten.StatusAussage
import de.ble1st.vigil.design.komponenten.StatusBanner
import de.ble1st.vigil.design.komponenten.VigilKarte
import de.ble1st.vigil.design.komponenten.VigilSeite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * M7 Dl. 2 (Barrierefreiheits-Abnahme) an den Grundkomponenten: Statusaussage und Banner sind Live-Regionen und
 * werden als eine Einheit gelesen, die Karte fasst ihren Inhalt zusammen, die Seite liest Kopf → Inhalt →
 * Rückmeldung (Fokus-Reihenfolge über `traversalIndex`).
 */
@RunWith(RobolectricTestRunner::class)
class BarrierefreiheitKomponentenTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun statusaussageUndBannerSindLiveRegionen() {
        regel.setContent {
            VigilTheme(dunkel = false) {
                androidx.compose.foundation.layout.Column {
                    StatusAussage("Geschützt.", StatusStufe.OK, satz = "Alles in Ordnung.")
                    StatusBanner(StatusStufe.GEFAHR, "Fremde Signatur", text = "Prüfen.")
                }
            }
        }
        listOf("Geschützt.", "Fremde Signatur").forEach { t ->
            val n = regel.onNodeWithText(t, substring = true).fetchSemanticsNode()
            assertEquals(t, LiveRegionMode.Polite, n.config.getOrNull(SemanticsProperties.LiveRegion))
        }
        // Eine Einheit: Satz und Aussage im selben (zusammengeführten) Knoten.
        val aussage = regel.onNodeWithText("Alles in Ordnung.").fetchSemanticsNode()
        val texte = aussage.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertTrue(texte.toString(), "Geschützt." in texte && "Alles in Ordnung." in texte)
    }

    @Test
    fun karteWirdAlsEinheitGelesen() {
        regel.setContent {
            VigilTheme(dunkel = false) {
                VigilKarte {
                    Text("Kopf")
                    Text("Erklärung")
                }
            }
        }
        val n = regel.onNodeWithText("Kopf").fetchSemanticsNode()
        val texte = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        assertEquals(listOf("Kopf", "Erklärung"), texte)
    }

    @Test
    fun seiteLiestKopfVorInhaltUndRueckmeldungZuletzt() {
        regel.setContent {
            VigilTheme(dunkel = false) {
                VigilSeite(titel = "Titel", zurueck = {}, rueckmeldung = "Gespeichert.") { Text("Inhalt") }
            }
        }
        val reihe = SemanticsMatcher.keyIsDefined(SemanticsProperties.TraversalIndex)
        val indizes = regel.onAllNodes(reihe, useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.TraversalIndex] }
        assertTrue("Kopf (-1) und Rückmeldung (+1) erwartet: $indizes", -1f in indizes && 1f in indizes)
        val rueck = regel.onNodeWithText("Gespeichert.").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, rueck.config.getOrNull(SemanticsProperties.LiveRegion))
    }
}

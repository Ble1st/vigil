package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstand
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.ui.waechter.WaechterDetailSeite
import de.ble1st.vigil.ui.waechter.WaechterViewModel
import de.ble1st.vigil.ui.waechter.zeit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * **AA-A1 (Emulator-Feature-Test 14, Anmerkung; umgesetzt in 1.1.15): die offene WLAN-Seite frischt bei einem
 * Verbindungswechsel selbst auf.** Bis 1.1.14 las die Seite nur nach einer neuen Protokollzeile (`lageStand`, E-97)
 * neu; der Lauf des WLAN-Wächters nach dem Trennen eines offenen Netzes bzw. nach einer neuen Verbindung schreibt aber
 * oft keine Zeile – die Seite zeigte nach `svc wifi disable` 60 s lang „Security: open“ und das alte „Connected since“,
 * erst „Check now“ oder erneutes Öffnen half. Jetzt zählt jeder Lauf des WLAN-Wächters
 * ([TestOberflaeche.wlanZaehler], wie `:app/Bedienung` nach `Waechterbereich.nachLauf`), und die **sichtbare**
 * WLAN-Seite liest danach sofort neu – ohne „Check now“, ohne Takt (ohne Lauf liest sie nichts), nur solange sie vorn
 * ist.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class WlanSeiteAuffrischenTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private val ui = TestOberflaeche()
    private val vm = WaechterViewModel(ui)

    /** Die Lage, wie der Lauf des WLAN-Wächters sie in die Grundlinie schreibt (nur die aktuelle Verbindung). */
    private fun lage(st: Wlanstand) {
        val namen = mapOf(WlanWaechter.STAND to st.text)
        val g = Grundlinie(namen.keys, emptySet(), namen, gesetztWandMs = T)
        ui.waechter = M4Beispiele.waechter.copy(grundlinien = Grundlinien(mapOf(Waechter.WLAN_SICHERHEIT.name to g)))
    }

    private fun offen(seit: Long) =
        Wlanstand(Wlansicherheit.OFFEN, Wlanband.GHZ_2, Wlanstandard.N, true, false, seit, false, false, true)

    private fun texte(): List<String> {
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    /** Ein Lauf des WLAN-Wächters ist fertig (Rückruf der Wache → 2 s → Lauf → Grundlinie geschrieben). */
    private fun laufFertig() = regel.runOnIdle { ui.wlanZaehler.value += 1 }

    @Test
    fun `AA-A1 - getrennt und neu verbunden bei sichtbarer Seite - neu gelesen ohne Check now und ohne Takt`() {
        lage(offen(T - STUNDE))
        regel.setContent { VigilTheme(dunkel = false) { WaechterDetailSeite(vm, Waechter.WLAN_SICHERHEIT.name, {}) } }
        val vorher = texte()
        assertTrue(vorher.toString(), "Security: open" in vorher)
        assertTrue(vorher.toString(), "Connected since ${zeit(T - STUNDE)}" in vorher)
        // `svc wifi disable`: die Wache meldet „getrennt“, der Lauf schreibt die Grundlinie „keine Verbindung“ …
        lage(Wlanstand())
        val gelesen = ui.lagelesungen
        // … ohne Lauf liest die Seite nichts – kein Takt (60 s wie im Feature-Test 14).
        regel.mainClock.advanceTimeBy(60_000L)
        assertEquals("kein Abfragen im Takt", gelesen, ui.lagelesungen)
        assertTrue("vor dem Lauf noch der alte Stand", "Security: open" in texte())
        // Der Lauf ist fertig: die Seite liest sofort neu.
        laufFertig()
        val getrennt = texte()
        assertTrue(getrennt.toString(), "No Wi-Fi connection." in getrennt)
        assertFalse(getrennt.toString(), getrennt.any { it.startsWith("Connected since") })
        // `svc wifi enable`: eine neue Verbindung mit neuem Beginn.
        lage(offen(T))
        laufFertig()
        val neu = texte()
        assertTrue(neu.toString(), "Security: open" in neu && "Connected since ${zeit(T)}" in neu)
        assertFalse("nicht der alte Beginn", "Connected since ${zeit(T - STUNDE)}" in neu)
        // Ohne „Check now“ und ohne neue Protokollzeile (lageStand unverändert).
        assertEquals(0, ui.gesamtlaeufe)
        assertEquals(0L, ui.lageZaehler.value)
    }

    @Test
    fun `AA-A1 - nur solange die Seite sichtbar ist, danach liest sie beim Wiedererscheinen`() {
        lage(offen(T - STUNDE))
        regel.setContent { VigilTheme(dunkel = false) { WaechterDetailSeite(vm, Waechter.WLAN_SICHERHEIT.name, {}) } }
        texte()
        regel.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        val gelesen = ui.lagelesungen
        lage(Wlanstand())
        laufFertig()
        regel.waitForIdle()
        assertEquals("nicht sichtbar: kein Neulesen", gelesen, ui.lagelesungen)
        regel.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue("wieder sichtbar: gelesen (wie bisher beim Öffnen)", "No Wi-Fi connection." in texte())
    }

    private companion object {
        const val T = M4Beispiele.T
        const val STUNDE = 3_600_000L
    }
}

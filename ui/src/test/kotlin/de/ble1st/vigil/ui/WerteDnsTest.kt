package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.ui.einstellungen.DnsListe
import de.ble1st.vigil.ui.einstellungen.EinstellungenZustand
import de.ble1st.vigil.ui.einstellungen.WerteInhalt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #68 / E-43: der Dialog des DNS-Werts ist eine **Anbieterliste** – bekannte DoT-Anbieter als Radio-Auswahl,
 * „Eigene Adresse“ mit Eingabefeld (aktiv, sobald der Host kein bekannter Anbieter ist). „Übernehmen“ nur bei
 * geändertem, gültigem Host; ein ungültiger Host sperrt es (ViewModel-Test in `EinstellungenTest`).
 *
 * **Robolectric-Limitation:** Textfelder **in einem Dialog** erreichen nie den Idle-Zustand (jede Interaktion
 * scheitert an `AppNotIdleException`; außerhalb von Dialogen funktioniert es – verifiziert mit einer
 * Varianten-Matrix). Daher testet dieser Test die Liste (`DnsListe`) direkt und den Dialog nur ohne Feld.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp-xhdpi")
class WerteDnsTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private fun zustand(werte: Einstellwerte = Einstellwerte()): EinstellungenZustand {
        val ui = TestOberflaeche().apply { this.werte = werte }
        return EinstellungenZustand(runBlocking { ui.einstellungslage() })
    }

    /** Seite aufbauen und den DNS-Dialog öffnen (Vorgabe-Host ist „dns.quad9.net“, Anbieter 0). */
    private fun dialog(werte: Einstellwerte = Einstellwerte(), uebernehmen: (Einstellwerte) -> Unit = {}) {
        regel.setContent {
            VigilTheme(dunkel = false) { WerteInhalt(zustand(werte), {}, uebernehmen) }
        }
        regel.onNodeWithTag("wert_DNS").performClick()
    }

    /** Die Anbieterliste direkt (ohne Dialog – Felder in Dialogen idlen unter Robolectric nie), stateful wie `neu`. */
    private fun liste(anfang: Einstellwerte = Einstellwerte(), onWert: (Einstellwerte) -> Unit = {}) {
        val state = mutableStateOf(anfang)
        regel.setContent {
            VigilTheme(dunkel = false) {
                Column {
                    DnsListe(state.value) {
                        state.value = it
                        onWert(it)
                    }
                }
            }
        }
    }

    @Test
    fun `dialog - bekannter Anbieter ausgewaehlt, uebernehmen mit neuem Host`() {
        val gespeichert = mutableListOf<Einstellwerte>()
        dialog { gespeichert += it }
        regel.onNodeWithTag("wert_uebernehmen").assertIsNotEnabled()
        regel.onNodeWithTag("wert_dns_anbieter_1").performScrollTo().performClick()
        regel.onNodeWithTag("wert_uebernehmen").assertIsEnabled()
        regel.onNodeWithTag("wert_uebernehmen").performClick()
        assertEquals("1dot1dot1dot1.cloudflare-dns.com", gespeichert.single().dnsHost)
    }

    @Test
    fun `liste - eigener Host vorausgewaehlt, ungueltig zeigt Fehler, gueltig wird normalisiert`() {
        val werte = mutableListOf<Einstellwerte>()
        liste(Einstellwerte(dnsHost = "dns.example.org")) { werte += it }
        regel.onNodeWithTag("wert_dns_feld").assertExists()
        regel.onNodeWithTag("wert_dns_feld").performTextClearance()
        regel.onNodeWithTag("wert_dns_feld").performTextInput("kein host")
        regel.onNodeWithText(regel.activity.getString(R.string.werte_ungueltig)).assertExists()
        assertEquals("kein host", werte.last().dnsHost)
        regel.onNodeWithTag("wert_dns_feld").performTextClearance()
        regel.onNodeWithTag("wert_dns_feld").performTextInput("  DNS.Andere.Example ")
        assertEquals("dns.andere.example", werte.last().dnsHost)
    }

    @Test
    fun `liste - bekannter Host ohne Feld, eigene Adresse zeigt Feld, Anbieter setzt Host`() {
        val werte = mutableListOf<Einstellwerte>()
        liste { werte += it }
        regel.onNodeWithTag("wert_dns_feld").assertDoesNotExist()
        regel.onNodeWithTag("wert_dns_eigene").performClick()
        regel.onNodeWithTag("wert_dns_feld").assertExists()
        regel.onNodeWithTag("wert_dns_feld").performTextClearance()
        regel.onNodeWithTag("wert_dns_feld").performTextInput("dns.example.org")
        assertEquals("dns.example.org", werte.last().dnsHost)
        regel.onNodeWithTag("wert_dns_anbieter_2").performClick()
        assertEquals("dns.google", werte.last().dnsHost)
        regel.onNodeWithTag("wert_dns_feld").assertDoesNotExist()
    }

    @Test
    fun `liste - hinweis zum Pruefmechanismus ist sichtbar`() {
        liste()
        regel.onNodeWithText(regel.activity.getString(R.string.werte_dns_hinweis)).assertExists()
    }
}

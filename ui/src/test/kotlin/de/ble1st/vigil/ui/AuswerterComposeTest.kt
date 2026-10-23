package de.ble1st.vigil.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.auswertung.Appverkehr
import de.ble1st.vigil.kern.auswertung.Domainspur
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.EntsperrTagInhalt
import de.ble1st.vigil.ui.protokoll.EntsperrchronikInhalt
import de.ble1st.vigil.ui.protokoll.EntsperrchronikZustand
import de.ble1st.vigil.ui.protokoll.Entsperrlage
import de.ble1st.vigil.ui.protokoll.NetzverkehrAbhaengigkeiten
import de.ble1st.vigil.ui.protokoll.NetzverkehrAppInhalt
import de.ble1st.vigil.ui.protokoll.NetzverkehrInhalt
import de.ble1st.vigil.ui.protokoll.NetzverkehrViewModel
import de.ble1st.vigil.ui.protokoll.NetzverkehrZustand
import de.ble1st.vigil.ui.protokoll.Netzverkehraktionen
import de.ble1st.vigil.ui.protokoll.Netzverkehrlage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.time.ZoneId

/** Auswerter-Seiten: App-Liste, Detail mit Filter „nur neue“, Zustand „aus“, Grundlinie nur mit PIN, Chronik. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")
class AuswerterComposeTest {
    @get:Rule
    val regel = createComposeRule()

    private val zone: ZoneId = ZoneId.of("Europe/Berlin")

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    @Test
    fun `Liste zeigt App-Namen, Zaehler und oeffnet das Detail`() {
        var geoeffnet: String? = null
        regel.setContent {
            VigilTheme {
                NetzverkehrInhalt(
                    NetzverkehrZustand(Auswerterbeispiele.netzlage(), gelesen = true),
                    {},
                    Netzverkehraktionen(app = { geoeffnet = it }),
                    zone,
                )
            }
        }
        regel.onNodeWithText("Firefox").performScrollTo().assertIsDisplayed()
        regel.onNode(hasText("4 Domains · davon 2 neu · 1 Verbindung ohne Namen")).assertIsDisplayed()
        regel.onNodeWithTag("nv_neu_gesamt").assertIsDisplayed()
        regel.onNodeWithText("Firefox").performClick()
        assertEquals(Auswerterbeispiele.BROWSER, geoeffnet)
    }

    @Test
    fun `B-5 - gemeinsame UID zeigt den ersten App-Namen mit Zahl der weiteren, das Detail alle Pakete`() {
        val uid = "com.google.uid.shared:10144"
        val basis = Auswerterbeispiele.netzlage()
        val spur = Domainspur(erstmalsMs = 1_000L, zuletztMs = 2_000L, anzahl = 3)
        val lage = basis.copy(
            stand = basis.stand!!.let { it.copy(apps = it.apps + (uid to Appverkehr(mapOf("g.example" to spur)))) },
            namen = basis.namen + (uid to "Google Play-Dienste"),
            gemeinsam = mapOf(uid to listOf("com.google.android.gms", "com.google.android.gsf", "com.google.x")),
        )
        regel.setContent {
            VigilTheme { NetzverkehrInhalt(NetzverkehrZustand(lage, gelesen = true), {}, Netzverkehraktionen(), zone) }
        }
        regel.onNodeWithText("Google Play-Dienste (+2 weitere)").performScrollTo().assertIsDisplayed()
        assertEquals(0, regel.onAllNodes(hasText(uid)).fetchSemanticsNodes().size)
    }

    @Test
    fun `B-5 - Detail einer gemeinsamen UID nennt alle Pakete`() {
        val uid = "com.google.uid.shared:10144"
        val lage = Auswerterbeispiele.netzlage().copy(gemeinsam = mapOf(uid to listOf("com.a", "com.b")))
        regel.setContent {
            VigilTheme { NetzverkehrAppInhalt(NetzverkehrZustand(lage, gelesen = true), uid, {}, {}, zone) }
        }
        regel.onNodeWithTag("nv_uid_pakete").assert(hasText("com.a, com.b", substring = true))
        regel.onNodeWithText("com.a (+1 weitere)").assertExists()
    }

    @Test
    fun `ohne Netzprotokoll im Soll der Hinweis mit Weg zur Richtlinie`() {
        var richtlinie = false
        regel.setContent {
            VigilTheme {
                NetzverkehrInhalt(
                    NetzverkehrZustand(
                        Auswerterbeispiele.netzlage(imSoll = false, aufzeichnen = false),
                        gelesen = true,
                    ),
                    {},
                    Netzverkehraktionen(richtlinie = { richtlinie = true }),
                    zone,
                )
            }
        }
        regel.onNodeWithTag("nv_aus").assertIsDisplayed()
        regel.onNodeWithTag("nv_richtlinie").performClick()
        assertTrue(richtlinie)
    }

    @Test
    fun `Detail filtert auf neue Domains`() {
        var z by mutableStateOf(
            NetzverkehrZustand(Auswerterbeispiele.netzlage(), gelesen = true),
        )
        regel.setContent {
            VigilTheme {
                NetzverkehrAppInhalt(z, Auswerterbeispiele.BROWSER, {}, { an -> z = z.copy(nurNeue = an) }, zone)
            }
        }
        regel.onNodeWithTag("nv_domain_example.org").assertIsDisplayed()
        regel.onNodeWithTag("nv_nur_neue").performClick()
        regel.onNodeWithTag("nv_domain_tracker.example.com").assertIsDisplayed()
        assertEquals(0, regel.onAllNodes(hasText("example.org")).fetchSemanticsNodes().size)
    }

    /** Grundlinie nur nach bestandener PIN (echte Nachweisstelle der TestOberflaeche). */
    @Test
    fun `Grundlinie verlangt die PIN, danach liest die Seite neu`() {
        val ui = TestOberflaeche()
        ui.nachweis.pinSetzen("482915".toCharArray(), "482915".toCharArray())
        var gesetzt = 0
        var gelesen = 0
        val abh = object : NetzverkehrAbhaengigkeiten, NachweisAbhaengigkeiten by ui {
            override suspend fun netzverkehr(): Netzverkehrlage {
                gelesen++
                return Auswerterbeispiele.netzlage()
            }

            override suspend fun netzGrundlinieMitPin(pin: CharArray): Pinantwort =
                ui.nachweis.mitPin(pin) { gesetzt++ }
        }
        val vm = NetzverkehrViewModel(abh)
        vm.laden()
        vm.grundlinie()
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Pin)
        "000000".forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertEquals(0, gesetzt)
        vm.fluss.abbrechen()
        vm.grundlinie()
        "482915".forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertEquals(1, gesetzt)
        assertNull(vm.fluss.dialog.value)
        assertEquals(2, gelesen)
    }

    @Test
    fun `Chronik zeigt Tage mit Nacht- und Fehlversuch-Markierung, Detail die Eintraege`() {
        var tag: Long? = null
        val lage = Entsperrlage(true, Auswerterbeispiele.entsperrungen())
        regel.setContent {
            VigilTheme {
                EntsperrchronikInhalt(EntsperrchronikZustand(lage, gelesen = true), {}, { tag = it }, {}, zone)
            }
        }
        regel.onNodeWithText("1 nachts").assertIsDisplayed()
        regel.onNodeWithText("2 Fehlversuche").assertIsDisplayed()
        regel.onNode(hasText("3 Entsperrungen · erste 00:32, letzte 11:40")).assertIsDisplayed()
        regel.onNodeWithTag("ec_tag_${Auswerterbeispiele.TAG}").performClick()
        assertEquals(Auswerterbeispiele.TAG, tag)
    }

    @Test
    fun `Tagesdetail markiert Fehlversuche und nennt die Methode`() {
        val lage = Entsperrlage(true, Auswerterbeispiele.entsperrungen())
        regel.setContent {
            VigilTheme {
                EntsperrTagInhalt(EntsperrchronikZustand(lage, gelesen = true), Auswerterbeispiele.TAG, {}, zone)
            }
        }
        regel.onNodeWithText("00:32:00 · Entsperrt").assertIsDisplayed()
        assertEquals(2, regel.onAllNodes(hasText("Fehlversuch")).fetchSemanticsNodes().size)
        assertEquals(1, regel.onAllNodes(hasText("nachts")).fetchSemanticsNodes().size)
    }

    @Test
    fun `ohne Sicherheitsprotokoll im Soll der Hinweis`() {
        regel.setContent {
            VigilTheme {
                val z = EntsperrchronikZustand(Entsperrlage(false, emptyList()), gelesen = true)
                EntsperrchronikInhalt(z, {}, {}, {}, zone)
            }
        }
        regel.onNodeWithTag("ec_aus").assertIsDisplayed()
        regel.onNodeWithTag("ec_richtlinie").assertIsDisplayed()
    }
}

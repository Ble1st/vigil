package de.ble1st.vigil.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.einstellungen.Betriebsbild
import de.ble1st.vigil.ui.einstellungen.ChecklisteAbhaengigkeiten
import de.ble1st.vigil.ui.einstellungen.ChecklisteViewModel
import de.ble1st.vigil.ui.einstellungen.ChecklisteZustand
import de.ble1st.vigil.ui.einstellungen.Checklistenlage
import de.ble1st.vigil.ui.einstellungen.EinstellungenInhalt
import de.ble1st.vigil.ui.einstellungen.EinstellungenViewModel
import de.ble1st.vigil.ui.einstellungen.Einstellungswege
import de.ble1st.vigil.ui.einstellungen.GeraetPruefenInhalt
import de.ble1st.vigil.ui.einstellungen.InfoInhalt
import de.ble1st.vigil.ui.einstellungen.Pruefpunkt
import de.ble1st.vigil.ui.einstellungen.Speichertagging
import de.ble1st.vigil.ui.einstellungen.einstellungenOeffnen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** N20 „Gerät prüfen“: Zählung (fail-closed), Abhaken, Fehlerzustände, Einstellungen-Zeile, MTE-Zeile auf Info. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2400dp-xhdpi")
class ChecklisteTest {
    @get:Rule
    val regel = createComposeRule()

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    /** Checkliste im Speicher; [speichertOk] = false spielt „nicht gespeichert“. */
    private class Liste(
        var passwoerter: Boolean? = true,
        var entwickler: Boolean? = false,
        var adb: Boolean? = true,
        var erledigt: MutableMap<String, Long>? = mutableMapOf(),
        var speichertOk: Boolean = true,
    ) : ChecklisteAbhaengigkeiten {
        override suspend fun checklistenlage() = Checklistenlage(passwoerter, entwickler, adb, erledigt?.toMap())

        override suspend fun checklisteAbhaken(schluessel: String, erledigt: Boolean): Boolean {
            if (!speichertOk) return false
            val m = this.erledigt ?: mutableMapOf<String, Long>().also { this.erledigt = it }
            if (erledigt) m[schluessel] = 1_760_000_000_000L else m.remove(schluessel)
            return true
        }
    }

    @Test
    fun `offen zaehlt Befunde und nicht abgehakte Punkte, nicht lesbar zaehlt mit, ADB nicht`() {
        val alle = Pruefpunkt.entries.size
        assertEquals(1 + alle, Checklistenlage(true, false, true, emptyMap()).offen)
        assertEquals(2 + alle, Checklistenlage(null, null, null, null).offen)
        val fertig = Pruefpunkt.entries.associate { it.schluessel to 1L }
        assertEquals(0, Checklistenlage(false, false, true, fertig).offen)
        assertEquals(1, Checklistenlage(false, null, false, fertig).offen)
    }

    @Test
    fun `Schluessel sind stabil und eindeutig`() {
        assertEquals(
            listOf(
                "sim_pin",
                "theft_detection_lock",
                "offline_device_lock",
                "identity_check",
                "play_protect",
                "codes_verwahrt",
            ),
            Pruefpunkt.entries.map { it.schluessel },
        )
    }

    @Test
    fun `ViewModel - abhaken speichert und liest neu, Fehler meldet`() {
        val liste = Liste()
        val vm = ChecklisteViewModel(liste).also { it.laden() }
        assertEquals(1 + Pruefpunkt.entries.size, vm.stand.value.lage?.offen)
        vm.abhaken(Pruefpunkt.SIM_PIN, true)
        assertEquals(Pruefpunkt.entries.size, vm.stand.value.lage?.offen)
        assertNull(vm.stand.value.meldung)
        liste.speichertOk = false
        vm.abhaken(Pruefpunkt.PLAY_PROTECT, true)
        assertEquals(R.string.checkliste_speichern_fehler, vm.stand.value.meldung)
        vm.oeffnenFehlgeschlagen()
        assertEquals(R.string.checkliste_oeffnen_fehler, vm.stand.value.meldung)
    }

    @Test
    fun `Seite - Stand, Befunde, Abhaken und Oeffnen`() {
        val liste = Liste()
        val geoeffnet = mutableListOf<String>()
        val vm = ChecklisteViewModel(liste).also { it.laden() }
        regel.setContent {
            VigilTheme(dunkel = false) {
                val z by vm.stand.collectAsState()
                GeraetPruefenInhalt(z, {}, vm::abhaken) { geoeffnet += it }
            }
        }
        regel.onNodeWithTag("checkliste_stand").assert(hasText("7 Punkte offen", substring = true))
        regel.onNodeWithTag("befund_passwoerter").assert(hasText("an"))
        regel.onNodeWithTag("befund_entwickler").assert(hasText("aus"))
        regel.onNodeWithTag("punkt_sim_pin").performScrollTo().assertIsOff().performClick()
        regel.onNodeWithTag("punkt_sim_pin").assertIsOn()
        regel.onNodeWithTag("checkliste_stand").assert(hasText("6 Punkte offen", substring = true))
        regel.onNodeWithText("Abgehakt am", substring = true).assertExists()
        // Knöpfe tragen den Punkt in der Beschreibung (TalkBack unterscheidet die gleich beschrifteten Knöpfe).
        regel.onNode(hasContentDescription("SIM-PIN aktiv: in den Einstellungen öffnen")).performScrollTo()
            .performClick()
        assertEquals(listOf(android.provider.Settings.ACTION_SECURITY_SETTINGS), geoeffnet)
        // Entwickleroptionen sind aus ⇒ kein Knopf; die Codes haben keinen Einstellungs-Intent.
        regel.onAllNodes(hasContentDescription("Entwickleroptionen: in den Einstellungen öffnen")).assertCountEquals(0)
        regel.onAllNodes(hasContentDescription("Wiederherstellungscodes verwahrt", substring = true))
            .assertCountEquals(0)
    }

    @Test
    fun `Seite - nicht lesbar und Speicher unlesbar`() {
        var z by mutableStateOf(ChecklisteZustand(gelesen = true))
        regel.setContent { VigilTheme(dunkel = false) { GeraetPruefenInhalt(z, {}, { _, _ -> }) {} } }
        regel.onNodeWithTag("checkliste_leer").assert(hasText("nicht lesbar"))
        z = ChecklisteZustand(Checklistenlage(null, null, null, null), gelesen = true)
        regel.onNodeWithTag("befund_passwoerter").assert(hasText("nicht lesbar"))
        regel.onNodeWithText("Die gespeicherten Haken sind nicht lesbar", substring = true).assertExists()
        regel.onNodeWithTag("checkliste_stand").assert(hasText("8 Punkte offen", substring = true))
    }

    @Test
    fun `Einstellungen-Zeile zeigt die offenen Punkte`() {
        val ui = TestOberflaeche()
        val liste = Liste(passwoerter = false)
        val vm = EinstellungenViewModel(ui, checkliste = liste).also { it.laden() }
        assertEquals(Pruefpunkt.entries.size, vm.stand.value.checklisteOffen)
        var geoeffnet = false
        val z = vm.stand.value
        regel.setContent {
            VigilTheme(dunkel = false) {
                EinstellungenInhalt(z, {}, Einstellungswege(geraetPruefen = { geoeffnet = true }), {}, {}) {}
            }
        }
        regel.onNodeWithTag("einst_geraet_pruefen").performScrollTo()
            .assert(hasText("6 Punkte offen", substring = true)).performClick()
        assertEquals(true, geoeffnet)
        // Ohne Checkliste (Vorgabe) bleibt die Zeile beim Erklärtext.
        assertNull(EinstellungenViewModel(ui).also { it.laden() }.stand.value.checklisteOffen)
    }

    @Test
    fun `Info zeigt MTE`() {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        val b = Betriebsbild(
            signatur = de.ble1st.vigil.kern.betrieb.Signaturstatus.KEIN_FINGERABDRUCK,
            integritaet = emptyList(),
            fingerabdruckKurz = "AB",
            releaseKurz = null,
            backup = false,
            keystoreStufe = "TEE",
            selbstschutz = null,
            selbstschutzImSoll = false,
            prozessenden = emptyList(),
            mte = Speichertagging.NICHT_UNTERSTUETZT,
        )
        regel.setContent { VigilTheme(dunkel = false) { InfoInhalt(l, {}, b) } }
        regel.onNodeWithText("Speicher-Tagging (MTE)").performScrollTo().assertExists()
        regel.onNodeWithText("nicht unterstützt").assertExists()
        assertEquals(Speichertagging.UNLESBAR, b.copy(mte = Speichertagging.UNLESBAR).mte)
    }

    @Test
    fun `Einstellungen oeffnen - fehlende Activity wird false, kein Absturz`() {
        val k = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(k).checkActivities(true)
        assertFalse(einstellungenOeffnen(k, "de.ble1st.vigil.GIBT_ES_NICHT"))
    }
}

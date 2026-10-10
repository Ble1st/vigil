package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.betrieb.Signaturstatus
import de.ble1st.vigil.kern.waechter.Schluesselattestierung
import de.ble1st.vigil.ui.einstellungen.Betriebsbild
import de.ble1st.vigil.ui.einstellungen.InfoInhalt
import de.ble1st.vigil.ui.protokoll.ExportInhalt
import de.ble1st.vigil.ui.protokoll.ExportViewModel
import de.ble1st.vigil.ui.protokoll.ExportZustand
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
 * V-02 Schlüssel-Attestierung: Anzeige im Bereich Betrieb (Info) und im Stand (Export) – Software (Emulator)
 * ist „nicht attestierbar“, TEE/StrongBox „attestiert".
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h4000dp-xhdpi")
class V02AttestierungTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun inhalt(block: @androidx.compose.runtime.Composable () -> Unit) =
        regel.setContent { VigilTheme(dunkel = false) { block() } }

    @Test
    fun `Info - Software-Keystore (Emulator) zeigt nicht attestierbar`() {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        inhalt { InfoInhalt(l, {}, v02Betriebsbild("SOFTWARE")) }
        regel.onNodeWithText(regel.activity.getString(R.string.info_attestierung)).assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.info_attest_nicht)).assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.info_attest_attestiert)).assertDoesNotExist()
    }

    @Test
    fun `Info - TEE-Keystore zeigt attestiert`() {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        inhalt { InfoInhalt(l, {}, v02Betriebsbild("TEE")) }
        regel.onNodeWithText(regel.activity.getString(R.string.info_attest_attestiert)).assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.info_attest_nicht)).assertDoesNotExist()
    }

    @Test
    fun `Export - Stand zeigt nicht attestierbar bei Software`() {
        val z = ExportZustand(
            bild = M6Beispiele.exportbild,
            attestierung = Schluesselattestierung.NICHT_ATTESTIERBAR,
            gelesen = true,
        )
        inhalt { ExportInhalt(z, {}, {}, {}, {}) }
        regel.onNodeWithText(regel.activity.getString(R.string.ex_attestierung)).assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.ex_attest_nicht)).assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.ex_attest_attestiert)).assertDoesNotExist()
    }

    @Test
    fun `Export - Stand zeigt attestiert bei Hardware`() {
        val z = ExportZustand(
            bild = M6Beispiele.exportbild,
            attestierung = Schluesselattestierung.ATTESTIERT,
            gelesen = true,
        )
        inhalt { ExportInhalt(z, {}, {}, {}, {}) }
        regel.onNodeWithText(regel.activity.getString(R.string.ex_attest_attestiert)).assertExists()
        regel.onNodeWithText(regel.activity.getString(R.string.ex_attest_nicht)).assertDoesNotExist()
    }
}

/** V-02: ExportViewModel leitet die Attestierung aus dem Betriebsbild (Keystore-Stufe) ab. */
@OptIn(ExperimentalCoroutinesApi::class)
class V02ExportViewModelTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    @Test
    fun `ExportViewModel - Attestierung aus dem Betriebsbild (Software, StrongBox, unlesbar)`() {
        val ui = TestOberflaeche()
        ui.exportbildWert = M6Beispiele.exportbild
        val vm = ExportViewModel(ui)
        ui.betriebsbild = v02Betriebsbild("SOFTWARE")
        vm.laden()
        assertEquals(Schluesselattestierung.NICHT_ATTESTIERBAR, vm.stand.value.attestierung)
        ui.betriebsbild = v02Betriebsbild("STRONGBOX")
        vm.laden()
        assertEquals(Schluesselattestierung.ATTESTIERT, vm.stand.value.attestierung)
        ui.betriebsbild = null
        vm.laden()
        assertEquals(Schluesselattestierung.UNBEKANNT, vm.stand.value.attestierung)
    }
}

private fun v02Betriebsbild(stufe: String?) = Betriebsbild(
    signatur = Signaturstatus.KEIN_FINGERABDRUCK,
    integritaet = emptyList(),
    fingerabdruckKurz = "AB:AB",
    releaseKurz = null,
    backup = false,
    keystoreStufe = stufe,
    selbstschutz = false to false,
    selbstschutzImSoll = false,
    prozessenden = emptyList(),
)

package de.ble1st.vigil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.waechter.Bluetoothkennung
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Herkunftsbefund
import de.ble1st.vigil.kern.waechter.Herkunftsmerkmal
import de.ble1st.vigil.kern.waechter.Scanstatus
import de.ble1st.vigil.kern.waechter.Trackermerkmal
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.waechter.Herkunftsanzeige
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Detailseiten Installer-Herkunft, Bluetooth-Kopplung, Tracker-Scan (16.10.2026): Bilder hell/dunkel und Zustand. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1400dp-mdpi")
class HerkunftBilderTest {
    @get:Rule
    val regel = createComposeRule()

    private fun bild(name: String, inhalt: @Composable () -> Unit) {
        var dunkel by mutableStateOf(false)
        regel.setContent { VigilTheme(dunkel = dunkel) { inhalt() } }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            regel.onRoot().captureRoboImage("src/test/screenshots/${name}_${if (d) "dunkel" else "hell"}.png")
        }
    }

    private val installer = Grundlinie(
        setOf("com.example.chat", "org.example.notizen", "net.example.spiel"),
        setOf("com.example.chat", "net.example.spiel"),
        mapOf(
            "com.example.chat" to Herkunftsmerkmal(
                "org.fdroid.fdroid",
                jetzt = "com.example.fremdinstaller",
                gemeldet = setOf(Herkunftsbefund.GEWECHSELT),
            ).text,
            "net.example.spiel" to Herkunftsmerkmal(null, gemeldet = setOf(Herkunftsbefund.FREMD)).text,
            "org.example.notizen" to Herkunftsmerkmal("com.aurora.store", bestaetigt = true).text,
        ),
        gesetztWandMs = M4Beispiele.T,
    )

    private val bt = listOf("00:1A:7D:DA:71:13", "F0:99:B6:12:34:56").map(Bluetoothkennung::schluessel)
    private val bluetooth = Grundlinie(
        setOf(bt[0]),
        setOf(bt[1]),
        bt.associateWith(Bluetoothkennung::anzeige),
        gesetztWandMs = M4Beispiele.T,
    )

    private val tracker = Grundlinie(
        setOf("com.example.chat", "org.example.notizen", "net.example.spiel", "com.example.gross"),
        namen = mapOf(
            "com.example.chat" to Trackermerkmal("1:-", Scanstatus.GEPRUEFT, setOf("sentry")).text,
            "net.example.spiel" to
                Trackermerkmal("1:-", Scanstatus.GEPRUEFT, setOf("appsflyer", "google_admob", "unity_ads")).text,
            "org.example.notizen" to Trackermerkmal("1:-", Scanstatus.GEPRUEFT).text,
            "com.example.gross" to Trackermerkmal("1:-", Scanstatus.ZU_GROSS).text,
        ),
        gesetztWandMs = M4Beispiele.T,
    )

    private val zustand = WaechterZustand(
        M4Beispiele.waechter.copy(
            grundlinien = Grundlinien(
                mapOf(
                    Waechter.INSTALLER_HERKUNFT.name to installer,
                    Waechter.BLUETOOTH_KOPPLUNG.name to bluetooth,
                    Waechter.TRACKER_SCAN.name to tracker,
                ),
            ),
            uebernehmbar = setOf(Waechter.BLUETOOTH_KOPPLUNG),
        ),
        gelesen = true,
        zeilen = emptyList(),
    )

    @Test fun installerDetail() = bild("waechter_installer") {
        WaechterDetailInhalt(zustand, Waechter.INSTALLER_HERKUNFT.name, {}, {}, {})
    }

    @Test fun bluetoothDetail() = bild("waechter_bluetooth") {
        WaechterDetailInhalt(zustand, Waechter.BLUETOOTH_KOPPLUNG.name, {}, {}, {})
    }

    @Test fun trackerDetail() = bild("waechter_tracker") {
        WaechterDetailInhalt(zustand, Waechter.TRACKER_SCAN.name, {}, {}, {})
    }

    @Test
    fun `Bestaetigen je App ruft das Paket, Zustand Wechsel = WARNUNG, Tracker = HINWEIS`() {
        var bestaetigt: Pair<Waechter, String>? = null
        regel.setContent {
            VigilTheme {
                WaechterDetailInhalt(zustand, Waechter.INSTALLER_HERKUNFT.name, {}, {}, {}) { w, p ->
                    bestaetigt = w to p
                }
            }
        }
        regel.onNodeWithTag("bestaetigen_net.example.spiel").performScrollTo().performClick()
        assertEquals(Waechter.INSTALLER_HERKUNFT to "net.example.spiel", bestaetigt)
        assertEquals(StatusStufe.WARNUNG, Herkunftsanzeige.installerZustand(installer).stufe)
        val nurFremd = installer.copy(gemeldet = setOf("net.example.spiel"))
        assertEquals(StatusStufe.HINWEIS, Herkunftsanzeige.installerZustand(nurFremd).stufe)
        assertEquals(StatusStufe.HINWEIS, zustand.zustand(Waechter.TRACKER_SCAN).stufe)
        assertEquals(2, zustand.zustand(Waechter.TRACKER_SCAN).zahl)
    }
}

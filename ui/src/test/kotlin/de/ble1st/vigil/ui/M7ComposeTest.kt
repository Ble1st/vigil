package de.ble1st.vigil.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.betrieb.Signaturstatus
import de.ble1st.vigil.kern.update.Paketstand
import de.ble1st.vigil.kern.update.Updatelage
import de.ble1st.vigil.kern.update.Updateregeln
import de.ble1st.vigil.ui.einstellungen.Betriebsbild
import de.ble1st.vigil.ui.einstellungen.InfoInhalt
import de.ble1st.vigil.ui.einstellungen.UpdateInhalt
import de.ble1st.vigil.ui.einstellungen.UpdateZustand
import de.ble1st.vigil.ui.einstellungen.Updatebild
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compose auf Robolectric (M7 Dl. 1): Seite Update (Regeln im Klartext, Installieren nur bei Erlaubnis) und Info. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h4000dp-xhdpi")
class M7ComposeTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private fun inhalt(block: @androidx.compose.runtime.Composable () -> Unit) =
        regel.setContent { VigilTheme(dunkel = false) { block() } }

    private val inst = Paketstand("de.ble1st.vigil", 7, "0.7.0", setOf("AA"))

    private fun pruefung(vc: Long) = Updateregeln.pruefen(
        Updatelage(
            "de.ble1st.vigil", inst, inst.copy(versionCode = vc, versionName = "x"), 10, "AB".repeat(32), true, false,
        ),
    )

    private fun bild(vc: Long?) =
        Updatebild("0.7.0", 7, true, vc?.let(::pruefung), letztes = null, start = null, sitzungOffen = false)

    @Test
    fun `Update - erlaubte Datei zeigt jede Regel und Installieren`() {
        var installiert = 0
        inhalt { UpdateInhalt(UpdateZustand(bild(8), gelesen = true), {}, {}, { installiert++ }, {}) }
        regel.onNodeWithTag("up_urteil").assertExists()
        regel.onNodeWithText("Alle Regeln erfüllt").assertExists()
        regel.onNodeWithText("Neuere Version", substring = true).assertTextContains("(8)", substring = true)
        regel.onNodeWithTag("up_installieren").performScrollTo().performClick()
        assertEquals(1, installiert)
    }

    @Test
    fun `Update - Downgrade verweigert mit Klartext, kein Installieren-Knopf`() {
        inhalt { UpdateInhalt(UpdateZustand(bild(6), gelesen = true), {}, {}, {}, {}) }
        regel.onNodeWithText("Verweigert").assertExists()
        regel.onNodeWithText("Downgrade", substring = true).assertExists()
        regel.onNodeWithTag("up_installieren").assertDoesNotExist()
    }

    @Test
    fun `Update - waehrend einer Pruefung ist APK waehlen gesperrt`() {
        inhalt { UpdateInhalt(UpdateZustand(bild(8), gelesen = true, laeuft = true), {}, {}, {}, {}) }
        regel.onNodeWithTag("up_waehlen").assertIsNotEnabled()
    }

    @Test
    fun `Info - Signaturstatus, Release-Fingerabdruck, Backup, Prozessenden`() {
        val l = runBlocking { TestOberflaeche().einstellungslage() }
        val b = Betriebsbild(
            signatur = Signaturstatus.KEIN_FINGERABDRUCK,
            integritaet = emptyList(),
            fingerabdruckKurz = "AB:AB:AB:AB … AB:AB:AB:AB",
            releaseKurz = null,
            backup = false,
            keystoreStufe = "TEE",
            selbstschutz = false to false,
            selbstschutzImSoll = false,
            prozessenden = listOf("Prozessende: App reagierte nicht (ANR) am heute, versionCode 7"),
        )
        inhalt { InfoInhalt(l, {}, b) }
        regel.onNodeWithTag("info_signatur").assertExists()
        regel.onNodeWithText("kein Release-Fingerabdruck hinterlegt").assertExists()
        regel.onNodeWithText("aus – gut").assertExists()
        regel.onNodeWithText("ANR", substring = true).assertExists()
        regel.onNodeWithText("nein – kein Release-Fingerabdruck hinterlegt").assertExists()
    }
}

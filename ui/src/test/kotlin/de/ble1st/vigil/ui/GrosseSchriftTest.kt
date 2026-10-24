package de.ble1st.vigil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.nachweis.LocalPinVergessenOeffnen
import de.ble1st.vigil.ui.nachweis.Nachweisfluss
import de.ble1st.vigil.ui.nachweis.PinFenster
import de.ble1st.vigil.ui.nachweis.PinInhalt
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.StartInhalt
import de.ble1st.vigil.ui.start.StartViewModel
import de.ble1st.vigil.ui.start.StartZustand
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * **B-8 (Emulatortest 23.10.2026):** Schrift 200 % **und** große Anzeigegröße (`wm density 560` auf 1080 px Breite =
 * 308 dp × 686 dp). Im PIN-Dialog wurde „Verify“ zu „Veri“ abgeschnitten, „Cancel“ und „With recovery code“ waren gar
 * nicht mehr im Baum; auf der Startseite brach „23.10.2026, 21:23“ mitten in der Zahl um. Hier dieselbe Geometrie in
 * dp (mdpi, englisch wie im Befund): alle Wege des PIN-Dialogs erreichbar (scrollbar), kein Text abgeschnitten, kein
 * Umbruch mitten im Wort. Referenzbilder `pin_200_eng.png`, `pin_200_eng_unten.png`, `start_200_eng.png`
 * (`./gradlew :ui:recordRoborazziDebug`).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w308dp-h686dp-mdpi")
class GrosseSchriftTest {
    @get:Rule
    val regel = createComposeRule()

    private fun gross(inhalt: @Composable () -> Unit) {
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = 2f)) {
                VigilTheme(dunkel = false) { inhalt() }
            }
        }
        regel.zeichneFrame()
    }

    @Test
    fun `PIN-Dialog bei 200 Prozent und enger Anzeige - Abbrechen und Code-Weg erreichbar, nichts abgeschnitten`() {
        val fluss = Nachweisfluss(TestOberflaeche(), MainScope()) { _: Ergebnis? -> }
        gross {
            CompositionLocalProvider(LocalPinVergessenOeffnen provides {}) {
                PinFenster { PinInhalt(Dialogzustand.Pin(ziffern = 2, codeMoeglich = true), fluss) }
            }
        }
        regel.pruefeKeinAbgeschnittenerText()
        regel.onRoot().captureRoboImage("src/test/screenshots/pin_200_eng.png")
        listOf("code_umschalter", "pin_abbrechen", "pin_ziffernblock").forEach { tag ->
            regel.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
        // Unten: der Ziffernblock samt „Verify“ (nicht mehr „Veri“).
        regel.zeichneFrame()
        regel.onRoot().captureRoboImage("src/test/screenshots/pin_200_eng_unten.png")
    }

    @Test
    fun `Startseite bei 200 Prozent und enger Anzeige - Wert unter der Beschriftung, kein Wortbruch`() {
        val lage = Lage(true, false, Stufe.FESTUNG, 0, 1_792_782_180_000L, Kettenbefund.Intakt(42), codesUebrig = 5)
        gross { StartInhalt(StartZustand(lage, StartViewModel.aussage(lage))) {} }
        regel.pruefeKeinAbgeschnittenerText()
        pruefeKeinWortbruch()
        regel.onRoot().captureRoboImage("src/test/screenshots/start_200_eng.png")
    }

    /** Kein Zeilenumbruch zwischen zwei Buchstaben oder Ziffern („23.10.2 / 026“, „devia- / tions“). */
    private fun pruefeKeinWortbruch() {
        val knoten = regel.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        knoten.forEach { k ->
            val ergebnisse = mutableListOf<TextLayoutResult>()
            k.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(ergebnisse)
            ergebnisse.forEach { r ->
                val t = r.layoutInput.text.text
                (0 until r.lineCount - 1).forEach { i ->
                    val ende = r.getLineEnd(i)
                    val mitten = ende in 1 until t.length && t[ende - 1].isLetterOrDigit() && t[ende].isLetterOrDigit()
                    assertFalse("Umbruch mitten im Wort: „$t“ nach „${t.substring(0, ende)}“", mitten)
                }
            }
        }
    }
}

package de.ble1st.vigil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.ui.schutz.KatalogInhalt
import de.ble1st.vigil.ui.schutz.SchutzZustand
import de.ble1st.vigil.ui.schutz.Stufenlogik
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.StartInhalt
import de.ble1st.vigil.ui.start.StartViewModel
import de.ble1st.vigil.ui.start.StartZustand
import de.ble1st.vigil.ui.waechter.WaechterInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Roborazzi-Referenzbilder der Seiten auf großem Bildschirm (V-09: ab sw600dp ignoriert Android 17
 * Orientation- und Resizability-Beschränkungen): Start, Katalog und Wächter, hell und dunkel – die drei
 * Seiten, die der Bericht nennt. Vorlage ist SeitenBilderTest (Telefon); hier mit sw600dp. Der
 * Qualifier ergänzt `w600dp-h960dp-mdpi`: Robolectric setzt die Display-Maße nur über w/h-Qualifier,
 * ein nacktes sw600dp zeichnet sonst weiterhin 320x470 (Telefonbreite) – siehe QualifierParser in
 * Robolectric. `de-` vorn: @Config-Qualifier verdrängen das globale `qualifiers=de` aus
 * robolectric.properties (V-11) – ohne das Präfix rendern die Tests mit values-en englisch statt deutsch.
 * Aufnehmen: `./gradlew :ui:recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-sw600dp-w600dp-h960dp-mdpi")
class SeitenBilderGrossTest {
    @get:Rule
    val regel = createComposeRule()

    private fun bild(name: String, inhalt: @Composable () -> Unit) {
        var dunkel by mutableStateOf(false)
        regel.setContent { VigilTheme(dunkel = dunkel) { inhalt() } }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            regel.onRoot().captureRoboImage("src/test/screenshots/${name}_sw600dp_${if (d) "dunkel" else "hell"}.png")
        }
    }

    private val lage =
        Lage(true, false, Stufe.FESTUNG, 0, 1_760_000_000_000L, Kettenbefund.Intakt(42), codesUebrig = 5)

    private fun start(l: Lage) = StartZustand(l, StartViewModel.aussage(l))

    private fun schutz(): SchutzZustand {
        val ui = TestOberflaeche().apply { wahl = Richtlinienwahl(Stufe.FESTUNG) }
        val l = checkNotNull(runBlocking { ui.schutzlage() })
        return SchutzZustand(l, true, Stufenlogik.entwurf(l.wahl).copy(stufe = Stufe.ALLTAG, adbSperre = false))
    }

    private val waechterZustand =
        WaechterZustand(M4Beispiele.waechter, gelesen = true, zeilen = M4Beispiele.zeilen)

    @Test fun startGeschuetzt() = bild("start") { StartInhalt(start(lage)) {} }

    @Test fun katalog() = bild("katalog") { KatalogInhalt(schutz(), {}) {} }

    @Test fun waechter() = bild("waechter") { WaechterInhalt(waechterZustand, {}, {}, {}, {}) }
}

package de.ble1st.vigil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.ui.schutz.AppsInhalt
import de.ble1st.vigil.ui.schutz.AppsZustand
import de.ble1st.vigil.ui.schutz.Appsaktionen
import de.ble1st.vigil.ui.schutz.Appslage
import de.ble1st.vigil.ui.schutz.apps.Appsfilter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Roborazzi-Referenzbild der Detailseite eines **Chromium-Browsers** (Pro-App-Menü: Mobilfunkdaten gesperrt,
 * Browser gehärtet) hell und dunkel; kein abgeschnittener Text. Eigene Klasse, damit `SeitenBilderTest` unberührt
 * bleibt.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h2000dp-mdpi")
class ProAppBilderTest {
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

    @Test fun browserDetail() = bild("app_detail_browser") {
        val chrome = M4Beispiele.app.copy(
            paket = "com.android.chrome",
            name = "Chrome",
            pausiert = false,
            vonVigilPausiert = false,
            befunde = emptySet(),
            entzogen = emptySet(),
            mobildatenGesperrt = true,
            mobildatenIst = true,
            browserGehaertet = true,
            browserIst = true,
        )
        AppsInhalt(AppsZustand(Appslage(listOf(chrome), true), true, detail = chrome.paket), {}, Appsaktionen())
    }

    @Test fun systemListe() = bild("apps_system") {
        val sys = M4Beispiele.app.copy(
            pausiert = false,
            vonVigilPausiert = false,
            befunde = emptySet(),
            entzogen = emptySet(),
            system = true,
        )
        val lage = Appslage(
            listOf(
                sys.copy(paket = "com.android.chrome", name = "Chrome"),
                sys.copy(
                    paket = "com.google.android.youtube",
                    name = "YouTube",
                    pausiert = true,
                    vonVigilPausiert = true,
                ),
                M4Beispiele.app,
            ),
            true,
        )
        AppsInhalt(AppsZustand(lage, true, filter = Appsfilter.SYSTEM), {}, Appsaktionen())
    }
}

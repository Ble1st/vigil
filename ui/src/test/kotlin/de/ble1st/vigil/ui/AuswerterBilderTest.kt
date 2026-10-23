package de.ble1st.vigil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.auswertung.Entsperrart
import de.ble1st.vigil.kern.auswertung.Entsperrmethode
import de.ble1st.vigil.kern.auswertung.Entsperrung
import de.ble1st.vigil.kern.auswertung.Netzverkehr
import de.ble1st.vigil.kern.auswertung.Netzverkehrstand
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import de.ble1st.vigil.ui.protokoll.EntsperrTagInhalt
import de.ble1st.vigil.ui.protokoll.EntsperrchronikInhalt
import de.ble1st.vigil.ui.protokoll.EntsperrchronikZustand
import de.ble1st.vigil.ui.protokoll.Entsperrlage
import de.ble1st.vigil.ui.protokoll.NetzverkehrAppInhalt
import de.ble1st.vigil.ui.protokoll.NetzverkehrInhalt
import de.ble1st.vigil.ui.protokoll.NetzverkehrZustand
import de.ble1st.vigil.ui.protokoll.Netzverkehraktionen
import de.ble1st.vigil.ui.protokoll.Netzverkehrlage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/** Auswerter: Roborazzi-Referenzbilder hell/dunkel für Netzverkehr (Liste, Detail) und Entsperr-Chronik (Tage, Tag). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1400dp-mdpi")
class AuswerterBilderTest {
    @get:Rule
    val regel = createComposeRule()

    private val zone: ZoneId = ZoneId.of("Europe/Berlin")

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

    @Test fun netzverkehrListe() = bild("netzverkehr") {
        val z = NetzverkehrZustand(Auswerterbeispiele.netzlage(), gelesen = true)
        NetzverkehrInhalt(z, {}, Netzverkehraktionen(), zone)
    }

    @Test fun netzverkehrDetail() = bild("netzverkehr_app") {
        NetzverkehrAppInhalt(
            NetzverkehrZustand(Auswerterbeispiele.netzlage(), gelesen = true),
            Auswerterbeispiele.BROWSER,
            {},
            {},
            zone,
        )
    }

    @Test fun entsperrchronikTage() = bild("entsperrchronik") {
        EntsperrchronikInhalt(
            EntsperrchronikZustand(Entsperrlage(true, Auswerterbeispiele.entsperrungen()), gelesen = true),
            {},
            {},
            {},
            zone,
        )
    }

    @Test fun entsperrchronikTag() = bild("entsperr_tag") {
        EntsperrTagInhalt(
            EntsperrchronikZustand(Entsperrlage(true, Auswerterbeispiele.entsperrungen()), gelesen = true),
            Auswerterbeispiele.TAG,
            {},
            zone,
        )
    }
}

/** Gemeinsame Beispiele der Auswerter-Tests (feste Zeiten, Ortszeit Europe/Berlin = UTC + 2 im Oktober). */
internal object Auswerterbeispiele {
    const val BROWSER = "org.mozilla.firefox"
    const val WETTER = "com.example.wetter"
    const val TAG_MS = 24L * 60 * 60 * 1000
    private const val STUNDE = 60L * 60 * 1000

    /** 15.10.2026, 00:00 UTC (Tagesnummer 20 741). */
    const val TAG = 20_741L
    private const val MITTERNACHT = TAG * TAG_MS
    const val JETZT = MITTERNACHT + 12 * STUNDE

    private fun dns(paket: String, name: String, t: Long) = Netzeintrag(t, paket, Netzeintrag.DNS, name)

    /** Zwei Apps, Grundlinie von Hand am Vortag, danach zwei neue Domains im Browser, Verbindungen ohne Namen. */
    fun netzstand(): Netzverkehrstand {
        val vorher = Netzverkehr.aufnehmen(
            Netzverkehrstand(),
            listOf(
                dns(BROWSER, "example.org", JETZT - 3 * TAG_MS),
                dns(BROWSER, "cdn.example.net", JETZT - 3 * TAG_MS + STUNDE),
                dns("com.example.wetter", "api.wetter.example", JETZT - 2 * TAG_MS),
            ),
            JETZT - 2 * TAG_MS,
        )
        val g = Netzverkehr.grundlinieSetzen(vorher, JETZT - TAG_MS)
        return Netzverkehr.aufnehmen(
            g,
            listOf(
                dns(BROWSER, "example.org", JETZT - STUNDE),
                dns(BROWSER, "tracker.example.com", JETZT - 2 * STUNDE),
                dns(BROWSER, "neu.example.de", JETZT - 3 * STUNDE),
                Netzeintrag(JETZT - STUNDE, BROWSER, Netzeintrag.VERBINDUNG, "192.0.2.1", 443, ohneName = true),
                Netzeintrag(JETZT - STUNDE, WETTER, Netzeintrag.VERBINDUNG, "192.0.2.2", 443, ohneName = true),
            ),
            JETZT,
        )
    }

    fun netzlage(imSoll: Boolean? = true, aufzeichnen: Boolean = true) = Netzverkehrlage(
        imSoll = imSoll,
        aufzeichnen = aufzeichnen,
        ausdruecklich = false,
        stand = netzstand(),
        namen = mapOf(BROWSER to "Firefox", "com.example.wetter" to "Wetter"),
    )

    /** Zwei Tage: am 15.10. zwei Fehlversuche, eine Entsperrung nachts (00:30 Ortszeit), zwei am Tag; 14.10. eine. */
    fun entsperrungen(): List<Entsperrung> = listOf(
        // 14.10., 18:00 Ortszeit
        Entsperrung(MITTERNACHT - 8 * STUNDE, Entsperrart.VERSUCH_OK, Entsperrmethode.BIOMETRIE),
        Entsperrung(MITTERNACHT - 8 * STUNDE + 300, Entsperrart.ENTSPERRT, Entsperrmethode.BIOMETRIE),
        // 15.10., 00:30–00:40 Ortszeit (14.10. 22:30 UTC): zwei Fehlversuche, dann PIN, entsperrt 00:32
        Entsperrung(MITTERNACHT - 90 * 60_000, Entsperrart.VERSUCH_FEHLGESCHLAGEN, Entsperrmethode.PIN),
        Entsperrung(MITTERNACHT - 89 * 60_000, Entsperrart.VERSUCH_FEHLGESCHLAGEN, Entsperrmethode.PIN),
        Entsperrung(MITTERNACHT - 88 * 60_000, Entsperrart.VERSUCH_OK, Entsperrmethode.PIN),
        Entsperrung(MITTERNACHT - 88 * 60_000 + 300, Entsperrart.ENTSPERRT, Entsperrmethode.PIN),
        Entsperrung(MITTERNACHT - 80 * 60_000, Entsperrart.GESPERRT),
        // 15.10., 09:15 und 11:40 Ortszeit
        Entsperrung(MITTERNACHT + 7 * STUNDE + 15 * 60_000, Entsperrart.ENTSPERRT, Entsperrmethode.BIOMETRIE),
        Entsperrung(MITTERNACHT + 9 * STUNDE + 40 * 60_000, Entsperrart.ENTSPERRT, Entsperrmethode.UNBEKANNT),
    )
}

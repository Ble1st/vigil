package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.kern.waechter.Wlanortstand
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstand
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.waechter.Erklaerdialog
import de.ble1st.vigil.ui.waechter.Netzname
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import de.ble1st.vigil.ui.waechter.Waechterwege
import de.ble1st.vigil.ui.waechter.WlanOrtKarte
import de.ble1st.vigil.ui.waechter.Wlanablehnung
import de.ble1st.vigil.ui.waechter.Wlananfragegedaechtnis
import de.ble1st.vigil.ui.waechter.Wlananzeige
import de.ble1st.vigil.ui.waechter.Wlanortlage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/** Deutsche Wörter (wie `WlanStandortUiTest`) – in englischen Texten darf keines stehen. */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(WLAN\\w*|Netz\\w*|Standort\\w*|Recht\\w*|prüf\\w*|eingeschaltet|ausgeschaltet|einschalten|" +
        "ausschalten|gespeichert\\w*|Grundlinie|gelöscht|Wächter|Protokoll\\w*|bleiben|wieder|aktiv|fehlt|weiter|" +
        "ohne|mit|nicht|und|oder|nur|kein\\w*|der|das|ein|eine|ja|nein|aus)\\b",
)

private fun ohneDeutsch(texte: Collection<String>) {
    val reste = texte.filter { DEUTSCH.find(it) != null }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private const val K = "a1b2c3d4e5f60718"
private val WLAN = Waechter.WLAN_SICHERHEIT.name

/** Die Lagen der Karte (Schalter, genau, ungefähr, Standortfunktion). */
private val ohneRechtAus = Wlanortlage(gewuenscht = false, genau = false, ungefaehr = false, standortAn = true)
private val erteiltAus = Wlanortlage(false, true, true, true)
private val ungefaehrAus = Wlanortlage(false, false, true, true)
private val standortAus = Wlanortlage(true, true, true, false)
private val ohneRecht = Wlanortlage(true, false, false, true)
private val nurUngefaehr = Wlanortlage(true, false, true, true)
private val aktivOhneName = Wlanortlage(true, true, true, true)
private val aktiv = Wlanortlage(true, true, true, true, Netzname("AndroidWifi"), K)

/** Grundlinie: offene Verbindung ohne lesbaren Namen, auf Wunsch mit Betriebsart. */
private fun grundlinie(betrieb: Wlanortbetrieb? = null): Grundlinie {
    val namen = mutableMapOf(
        WlanWaechter.STAND to Wlanstand(
            Wlansicherheit.OFFEN, Wlanband.GHZ_2, Wlanstandard.N, true, false, M4Beispiele.T - 300_000L,
        ).text,
    )
    betrieb?.let { namen[WlanWaechter.ORT] = Wlanortstand(it).text }
    return Grundlinie(namen.keys, emptySet(), namen, gesetztWandMs = M4Beispiele.T - 240 * 3_600_000L)
}

private fun zustand(o: Wlanortlage?, g: Grundlinie = grundlinie()) = WaechterZustand(
    M4Beispiele.waechter.copy(grundlinien = Grundlinien(mapOf(WLAN to g)), wlanOrt = o),
    gelesen = true,
    zeilen = emptyList(),
)

@Composable
private fun Karte(o: Wlanortlage, wege: Waechterwege = Waechterwege()) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(16.dp)) { WlanOrtKarte(o, false, wege) }
    }
}

/**
 * **Feature-Test 12 (1.1.12), Texte je Lage:** Y-B2 (Grund „Netzname nicht lesbar“ und Wächterzustand je Lage), Y-B4
 * (der erklärende Dialog passt zur Lage), Y-B3 (Rückmeldung, Protokollzeile, Karte und Dialog sagen, was gelöscht ist
 * und was im Protokoll bleibt), Y-B5 (Gedächtnis der Ablehnung) – englisch ohne deutsche Reste, deutsch wörtlich.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class FeatureTestZwoelfTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private var aktuell by mutableStateOf<@Composable () -> Unit>({})
    private var gesetzt = false

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        if (!gesetzt) {
            regel.setContent { VigilTheme(dunkel = false) { aktuell() } }
            gesetzt = true
        }
        regel.runOnIdle { aktuell = inhalt }
        regel.waitForIdle()
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    private fun name(o: Wlanortlage): String = texte { WaechterDetailInhalt(zustand(o), WLAN, {}, {}, {}) }
        .single { it.startsWith("Network name:") }

    @Test
    fun `Y-B2 - Netzname nicht lesbar nennt je Lage den richtigen Grund, englisch`() {
        val ohneRechtText = "Network name: not readable – without location permission Android does not hand it out."
        assertEquals(ohneRechtText, name(ohneRechtAus))
        assertEquals(ohneRechtText, name(ohneRecht))
        assertEquals(
            "Network name: not read – “Check network names” is off, so Vigil does not use the location permission.",
            name(erteiltAus),
        )
        assertEquals(
            "Network name: not readable – with location switched off Android does not hand it out.",
            name(standortAus),
        )
        val ungefaehrText = "Network name: not readable – with only approximate location Android does not hand it out."
        assertEquals(ungefaehrText, name(nurUngefaehr))
        assertEquals(ungefaehrText, name(ungefaehrAus))
        assertEquals(
            "Network name: not readable right now – Android hands it out only while Vigil is open.",
            name(aktivOhneName),
        )
        // Ohne Lage (nicht lesbar): wie bisher.
        val ohneLage = texte { WaechterDetailInhalt(zustand(null), WLAN, {}, {}, {}) }
        assertEquals(ohneRechtText, ohneLage.single { it.startsWith("Network name:") })
        ohneDeutsch(listOf(erteiltAus, standortAus, nurUngefaehr, aktivOhneName).map(::name))
    }

    @Test
    fun `Y-B2 - Waechterzustand nennt den Grund - Recht fehlt, nur ungefaehr, Standortfunktion aus`() {
        val recht = grundlinie(Wlanortbetrieb.OHNE_RECHT)
        assertEquals(R.string.w_zustand_wl_ort, Wlananzeige.zustand(recht, ohneRecht).text)
        assertEquals(R.string.w_zustand_wl_ort_ungefaehr, Wlananzeige.zustand(recht, nurUngefaehr).text)
        assertEquals(R.string.w_zustand_wl_ort, Wlananzeige.zustand(recht).text)
        assertEquals(
            R.string.w_zustand_wl_ort_standort,
            Wlananzeige.zustand(grundlinie(Wlanortbetrieb.STANDORT_AUS), standortAus).text,
        )
        val t = texte {
            WaechterDetailInhalt(zustand(standortAus, grundlinie(Wlanortbetrieb.STANDORT_AUS)), WLAN, {}, {}, {})
        }
        assertTrue(t.toString(), "State: Checking network names is on, but not possible (location switched off)" in t)
        val u = texte { WaechterDetailInhalt(zustand(nurUngefaehr, recht), WLAN, {}, {}, {}) }
        val ungefaehr = "State: Checking network names is on, but not possible (only approximate location granted)"
        assertTrue(u.toString(), ungefaehr in u)
        val en = ressourcen(Locale.ENGLISH)
        val zeilen = listOf(
            R.string.w_zustand_wl_ort, R.string.w_zustand_wl_ort_ungefaehr, R.string.w_zustand_wl_ort_standort,
        ).map(en::getString)
        assertEquals(
            listOf(
                "Checking network names is on, but not possible (location permission missing)",
                "Checking network names is on, but not possible (only approximate location granted)",
                "Checking network names is on, but not possible (location switched off)",
            ),
            zeilen,
        )
        assertTrue(zeilen.none { "location missing" in it })
    }

    @Test
    fun `Y-B4 - der erklaerende Dialog passt zur Lage, mit erteiltem Recht kein Danach fragt Android`() {
        val zurueck = "Switching off in Vigil needs the PIN – Vigil then deletes the network check values from the " +
            "watchdog; reports in the log keep their network ID. You can revoke the permission only in the app " +
            "settings."
        val fragen = "Next, Android asks: confirm “Precise” and “While using the app” there."
        val e = texte { Erklaerdialog(erteilt = true, abbrechen = {}, weiter = {}) }
        assertTrue(e.toString(), e.any { it.startsWith("The precise location permission is already granted") })
        assertFalse(e.toString(), fragen in e || e.any { "Android asks" in it })
        assertTrue(e.toString(), "Switch on" in e && zurueck in e)
        val f = texte { Erklaerdialog(erteilt = false, abbrechen = {}, weiter = {}) }
        assertTrue(f.toString(), fragen in f && "Continue to Android’s request" in f && zurueck in f)
        val n = texte { Erklaerdialog(erteilt = false, abbrechen = {}, nichtMehr = true, weiter = {}) }
        assertTrue(n.toString(), n.any { it.startsWith("Android no longer asks (“Don’t ask again”). Grant the") })
        assertTrue(n.toString(), "Open app settings (location permission)" in n && fragen !in n)
        ohneDeutsch(e + f + n)
    }

    @Test
    fun `Y-B4 - mit erteiltem Recht schaltet Einschalten im Dialog sofort ein, ohne Android-Abfrage`() {
        var ein = 0
        var fragen = 0
        regel.setContent {
            VigilTheme(dunkel = false) {
                Karte(erteiltAus, Waechterwege(wlanEin = { ein++ }, wlanAnfrage = { fragen++ }))
            }
        }
        regel.onNodeWithTag("wl_ort_ein").performClick()
        regel.onNodeWithTag("wl_ort_weiter").performClick()
        regel.waitForIdle()
        assertEquals(1, ein)
        assertEquals(0, fragen)
    }

    @Test
    fun `Y-B3 - Karte, Rueckmeldung, Protokollzeile - was geloescht ist und was im Protokoll bleibt`() {
        val t = texte { Karte(aktiv) }
        val hinweis = t.single { it.startsWith("Switching off loosens the monitoring") }
        assertTrue(hinweis, "deletes every network check value from the watchdog" in hinweis)
        val was = "history, saved networks, trusted networks and the network ID of recent connections"
        assertTrue(hinweis, was in hinweis)
        assertTrue(hinweis, "Reports and lines in the log keep their network ID" in hinweis)
        assertTrue(hinweis, "Vigil cannot revoke the permission itself" in hinweis)
        val en = ressourcen(Locale.ENGLISH)
        assertEquals(
            "Checking network names switched off – network check values deleted from the watchdog; the log keeps " +
                "its entries.",
            en.getString(R.string.w_wl_ort_aus_ok),
        )
        val neu = "WLAN-Netznamen prüfen ausgeschaltet (mit PIN) – Prüfwerte der Netze im Wächter gelöscht, " +
            "Protokolleinträge bleiben"
        assertEquals(
            "Checking Wi-Fi network names switched off (with PIN) – network check values deleted from the watchdog, " +
                "log entries stay",
            englisch(neu),
        )
        // Die Zeile von 1.1.11 steht in alten Protokollen und bleibt übersetzbar.
        assertEquals(
            "Checking Wi-Fi network names switched off (with PIN) – network check values deleted",
            englisch("WLAN-Netznamen prüfen ausgeschaltet (mit PIN) – Prüfwerte der Netze gelöscht"),
        )
        ohneDeutsch(t.filterNot { "AndroidWifi" in it } + englisch(neu) + en.getString(R.string.w_wl_ort_aus_ok))
        val de = ressourcen(Locale.GERMAN)
        assertEquals(neu, Kernuebersetzung.uebersetzen(neu, { r, a -> de.getString(r, *a) }))
    }

    @Test
    fun `deutsch woertlich - alle neuen und geaenderten Texte`() {
        val de = ressourcen(Locale.GERMAN)
        val erwartet = mapOf(
            R.string.w_zustand_wl_ort to "Netznamen prüfen eingeschaltet, aber nicht möglich (Standortrecht fehlt)",
            R.string.w_zustand_wl_ort_ungefaehr to
                "Netznamen prüfen eingeschaltet, aber nicht möglich (nur ungefährer Standort erteilt)",
            R.string.w_zustand_wl_ort_standort to
                "Netznamen prüfen eingeschaltet, aber nicht möglich (Standortfunktion aus)",
            R.string.w_wl_name_nicht to "Netzname: nicht lesbar – ohne Standortrecht gibt Android ihn nicht heraus.",
            R.string.w_wl_name_standort_aus to
                "Netzname: nicht lesbar – bei ausgeschalteter Standortfunktion gibt Android ihn nicht heraus.",
            R.string.w_wl_name_ungefaehr to
                "Netzname: nicht lesbar – mit nur ungefährem Standort gibt Android ihn nicht heraus.",
            R.string.w_wl_name_aus_recht to
                "Netzname: nicht gelesen – „Netznamen prüfen“ ist aus, Vigil nutzt das Standortrecht nicht.",
            R.string.w_wl_ort_dialog_fragen to
                "Danach fragt Android: bestätige dort „Genau“ und „Bei Nutzung der App“.",
            R.string.w_wl_ort_dialog_erteilt to "Das genaue Standortrecht ist schon erteilt – Android fragt nicht " +
                "noch einmal; „Einschalten“ schaltet die Prüfung sofort ein.",
            R.string.w_wl_ort_dialog_nicht_mehr to "Android fragt nicht mehr nach („Nicht mehr fragen“). Erteile das " +
                "Recht in den App-Einstellungen (Standort: „Nur während der Nutzung der App zulassen“, „Genauen " +
                "Standort verwenden“) und schalte danach hier ein.",
            R.string.w_wl_ort_dialog_zurueck to "Ausschalten in Vigil mit PIN – Vigil löscht dabei die Prüfwerte der " +
                "Netze im Wächter; Meldungen im Protokoll behalten ihre Netzkennung. Das Recht entziehen kannst du " +
                "nur in den App-Einstellungen.",
            R.string.w_wl_ort_aus_ok to "Netznamen prüfen ausgeschaltet – Prüfwerte der Netze im Wächter gelöscht; " +
                "das Protokoll behält seine Einträge.",
            R.string.w_wl_ort_aus_hinweis to "Ausschalten lockert die Überwachung und braucht die PIN; „Auch im " +
                "Hintergrund prüfen“ schaltet sich mit aus. Vigil löscht " +
                "dabei jeden Prüfwert der Netze im Wächter – Verlauf, gespeicherte WLANs, vertraute Netze und die " +
                "Netzkennung der letzten Verbindungen; die Verbindungen bleiben ohne Kennung in der Liste, gemeldet " +
                "wird weiter höchstens einmal je 24 Stunden je Sicherheitsart. Meldungen und Zeilen im Protokoll " +
                "behalten ihre Netzkennung – das Protokoll lässt sich nicht nachträglich ändern. Das Recht selbst " +
                "kann Vigil nicht entziehen – das geht nur in den App-Einstellungen.",
        )
        erwartet.forEach { (r, t) -> assertEquals(t, de.getString(r)) }
    }

    @Test
    fun `Y-B5 - Gedaechtnis der Ablehnung - nur ohne Recht, vergisst bei erteiltem Recht`() {
        val g = Wlananfragegedaechtnis()
        assertNull(g.anwenden(ohneRechtAus).ablehnung)
        g.merken(Wlanablehnung.DAUERHAFT)
        assertEquals(Wlanablehnung.DAUERHAFT, g.anwenden(ohneRechtAus).abgelehnt)
        // Nur ungefähr erteilt: kein „abgelehnt“ mehr (die Karte erklärt den genauen Standort), vergessen.
        assertNull(g.anwenden(ungefaehrAus).abgelehnt)
        assertNull(g.anwenden(ohneRechtAus).ablehnung)
        g.merken(Wlanablehnung.ABGELEHNT)
        assertNull(g.anwenden(erteiltAus).ablehnung)
        assertNull(g.anwenden(ohneRechtAus).ablehnung)
        // Die Lage selbst zeigt eine Ablehnung nie bei erteiltem Recht.
        assertNull(erteiltAus.copy(ablehnung = Wlanablehnung.ABGELEHNT).abgelehnt)
    }
}

/** Wie `WlanStandortUiTest.dialogFrame`: ein Frame, die Dialog-Ansicht neu zeichnen, noch ein Frame. */
private fun ComposeContentTestRule.dialogFrame() {
    fun frame() {
        waitForIdle()
        mainClock.autoAdvance = false
        mainClock.advanceTimeByFrame()
        mainClock.autoAdvance = true
        waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16L))
        waitForIdle()
    }
    frame()
    val ansicht = (onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view
    runOnIdle { ansicht.invalidate() }
    frame()
}

/** Feature-Test 12 (1.1.12): Bild des erklärenden Dialogs bei schon erteiltem Recht (Y-B4, de). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1100dp-mdpi")
class FeatureTestZwoelfDialogBildTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun dialogErteilt() {
        regel.setContent { VigilTheme(dunkel = false) { Erklaerdialog(erteilt = true, abbrechen = {}, weiter = {}) } }
        regel.dialogFrame()
        regel.onNode(isDialog()).captureRoboImage("src/test/screenshots/waechter_wlan_ort_dialog_erteilt.png")
    }
}

/** Feature-Test 12 (1.1.12): Bild der Karte nach „Nicht mehr fragen“ (Y-B5, en). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h3600dp-mdpi")
class FeatureTestZwoelfBildTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun karteNichtMehrFragen() {
        regel.setContent {
            VigilTheme(dunkel = false) { Karte(ohneRechtAus.copy(ablehnung = Wlanablehnung.DAUERHAFT)) }
        }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onNodeWithTag("wl_ort").captureRoboImage("src/test/screenshots/waechter_wlan_ort_nicht_mehr_en.png")
    }
}

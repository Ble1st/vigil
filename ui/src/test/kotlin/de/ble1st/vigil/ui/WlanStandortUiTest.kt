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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.ereignis.BEFUND
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.FRUEHER
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NETZ
import de.ble1st.vigil.kern.ereignis.SICHERHEIT
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanbefund
import de.ble1st.vigil.kern.waechter.Wlankonfigmerkmal
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.kern.waechter.Wlanortstand
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstand
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.gemeinsam.Meldetextlokal
import de.ble1st.vigil.ui.waechter.Benachrichtigungstexte
import de.ble1st.vigil.ui.waechter.Detailfelder
import de.ble1st.vigil.ui.waechter.Erklaerdialog
import de.ble1st.vigil.ui.waechter.Netzname
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import de.ble1st.vigil.ui.waechter.Waechterwege
import de.ble1st.vigil.ui.waechter.WlanOrtKarte
import de.ble1st.vigil.ui.waechter.Wlananzeige
import de.ble1st.vigil.ui.waechter.Wlanortlage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

/** Deutsche Wörter der neuen Texte (zusätzlich zu Umlauten und Allerweltswörtern). */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(WLAN\\w*|Netz\\w*|Standort\\w*|Recht\\w*|prüf\\w*|eingeschaltet|ausgeschaltet|einschalten|" +
        "ausschalten|gespeichert\\w*|Grundlinie|übernommen|untergeschoben\\w*|Zwilling\\w*|feste\\w*|Gerät\\w*|" +
        "lesbar|Prüfwert\\w*|gelöscht|wieder|aktiv|fehlt|weiter|ohne|mit|nicht|und|oder|nur|kein\\w*|der|das|" +
        "ein|eine|ja|nein|aus)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private const val T = M4Beispiele.T
private val WLAN = Waechter.WLAN_SICHERHEIT.name
private const val K = "a1b2c3d4e5f60718"

private val aus = Wlanortlage(gewuenscht = false, genau = false, ungefaehr = false, standortAn = true)
private val aktiv = Wlanortlage(true, true, true, true, Netzname("AndroidWifi"), K)
private val standortAus = Wlanortlage(true, true, true, false)
private val ohneRecht = Wlanortlage(true, false, false, true)
private val ungefaehr = Wlanortlage(true, false, true, true)
private val erteiltAus = Wlanortlage(false, true, true, true)

/** Grundlinie mit Verbindung (offen) und – auf Wunsch – gespeicherten WLANs samt Betriebsart. */
private fun grundlinie(konfig: Boolean = false, betrieb: Wlanortbetrieb? = null, lesbar: Boolean = true): Grundlinie {
    val namen = mutableMapOf(
        WlanWaechter.STAND to Wlanstand(
            Wlansicherheit.OFFEN, Wlanband.GHZ_2, Wlanstandard.N, true, false, T - 300_000L, lesbar, false, false,
            K.takeIf { lesbar },
        ).text,
    )
    if (konfig) {
        namen[WlanWaechter.KONFIG + "$K-p"] = Wlankonfigmerkmal(T - 3_600_000L, grundlinie = true).text
        namen[WlanWaechter.KONFIG + "$K-o"] = Wlankonfigmerkmal(T - 3_600_000L, grundlinie = true).text
        namen[WlanWaechter.KONFIG + "0f0f0f0f0f0f0f0f-o"] =
            Wlankonfigmerkmal(T - 60_000L, grundlinie = false, festeMac = true, stufe = Meldestufe.GEFAHR).text
        namen[WlanWaechter.KONFIG_GRUNDLINIE] = "${T - 3_600_000L}"
        namen[WlanWaechter.KONFIG_GELESEN] = "${T - 60_000L}"
    }
    betrieb?.let { namen[WlanWaechter.ORT] = Wlanortstand(it).text }
    return Grundlinie(namen.keys, emptySet(), namen, gesetztWandMs = T - 240 * 3_600_000L)
}

private fun zustand(o: Wlanortlage?, g: Grundlinie = grundlinie(), laeuft: Boolean = false) = WaechterZustand(
    M4Beispiele.waechter.copy(grundlinien = Grundlinien(mapOf(Waechter.WLAN_SICHERHEIT.name to g)), wlanOrt = o),
    gelesen = true,
    zeilen = emptyList(),
    laeuft = laeuft,
)

/** Die Karte allein (mit Rand, auf dem Seitenhintergrund des Themas) – für die Bilder und Abläufe. */
@Composable
private fun Karte(o: Wlanortlage, wege: Waechterwege = Waechterwege()) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(16.dp)) { WlanOrtKarte(o, false, wege) }
    }
}

/**
 * Wie `zeichneFrame`, aber für das Dialogfenster (zwei Wurzeln: `onRoot` gäbe es nicht eindeutig): ein Frame, die
 * Ansicht des Dialogs neu zeichnen, noch ein Frame – sonst bleibt das erste Bild einer Klasse mitunter leer.
 */
private fun ComposeContentTestRule.dialogFrame() {
    fun frame() {
        waitForIdle()
        mainClock.autoAdvance = false
        mainClock.advanceTimeByFrame()
        mainClock.autoAdvance = true
        waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MS))
        waitForIdle()
    }
    frame()
    val ansicht = (onNode(isDialog()).fetchSemanticsNode().root as ViewRootForTest).view
    runOnIdle { ansicht.invalidate() }
    frame()
}

private const val FRAME_MS = 16L

/** Kein abgeschnittener Text in allen Fenstern (auch im Dialog) – wie `pruefeKeinAbgeschnittenerText`. */
private fun ComposeContentTestRule.ohneAbschneiden() {
    val knoten = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
    assertTrue("keine Textknoten", knoten.isNotEmpty())
    knoten.forEach { k ->
        val r = mutableListOf<TextLayoutResult>()
        k.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r)
        r.forEach { l ->
            val t = l.layoutInput.text.text
            assertFalse("Zeilen begrenzt: „$t“", l.multiParagraph.didExceedMaxLines)
            assertFalse("Ellipse: „$t“", (0 until l.lineCount).any { l.isLineEllipsized(it) })
            assertTrue("abgeschnitten: „$t“", k.size.height + 1 >= l.multiParagraph.height)
        }
    }
}

/** F-WLAN-Standortrecht (1.1.11): Bilder (de) der Karte und der Seite mit Netzname, auch bei 200 % Schrift. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h3600dp-mdpi")
class WlanStandortBilderTest {
    @get:Rule
    val regel = createComposeRule()

    private fun karte(name: String, o: Wlanortlage, schrift: Float = 1f, dunkel: Boolean = false) {
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = schrift)) {
                VigilTheme(dunkel = dunkel) { Karte(o) }
            }
        }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onNodeWithTag("wl_ort").captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun karteAusHell() = karte("waechter_wlan_ort_aus_hell", aus)

    @Test fun karteAusDunkel() = karte("waechter_wlan_ort_aus_dunkel", aus, dunkel = true)

    @Test fun karteStandortAus() = karte("waechter_wlan_ort_standort_aus", standortAus)

    @Test fun karteAus200() = karte("waechter_wlan_ort_aus_200", aus, schrift = 2f)

    @Test fun karteAktiv200() = karte("waechter_wlan_ort_aktiv_200", aktiv, schrift = 2f)

    @Test
    fun seiteAktiv() {
        var dunkel by mutableStateOf(false)
        regel.setContent {
            VigilTheme(dunkel = dunkel) {
                WaechterDetailInhalt(zustand(aktiv, grundlinie(konfig = true)), WLAN, {}, {}, {})
            }
        }
        listOf(false, true).forEach { d ->
            regel.runOnIdle { dunkel = d }
            regel.zeichneFrame()
            regel.pruefeKeinAbgeschnittenerText()
            val name = "waechter_wlan_aktiv_${if (d) "dunkel" else "hell"}"
            regel.onRoot().captureRoboImage("src/test/screenshots/$name.png")
        }
    }
}

/** F-WLAN-Standortrecht (1.1.11): Bilder (en) der Karte, auch bei 200 % Schrift. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h3600dp-mdpi")
class WlanStandortBilderEnglischTest {
    @get:Rule
    val regel = createComposeRule()

    private fun zeigen(schrift: Float, inhalt: @Composable () -> Unit) {
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = schrift)) {
                VigilTheme(dunkel = false) { inhalt() }
            }
        }
    }

    private fun karte(name: String, o: Wlanortlage, schrift: Float = 1f) {
        zeigen(schrift) { Karte(o) }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onNodeWithTag("wl_ort").captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun karteAusEn() = karte("waechter_wlan_ort_aus_en", aus)

    @Test fun karteAktivEn() = karte("waechter_wlan_ort_aktiv_en", aktiv)

    @Test fun karteAus200En() = karte("waechter_wlan_ort_aus_200_en", aus, schrift = 2f)
}

/**
 * Der erklärende Dialog als eigenes Fenster (kleineres Fenster, damit das Bild nur den Dialog zeigt). Die Schriftgröße
 * 200 % kommt über die Konfiguration (`RuntimeEnvironment.setFontScale`) – ein Dialog liest seine Dichte aus dem
 * eigenen Fenster, ein überschriebenes `LocalDensity` erreicht ihn nicht.
 */
private fun ComposeContentTestRule.dialogBild(name: String, schrift: Float) {
    RuntimeEnvironment.setFontScale(schrift)
    setContent { VigilTheme(dunkel = false) { Erklaerdialog(erteilt = false, abbrechen = {}, weiter = {}) } }
    dialogFrame()
    ohneAbschneiden()
    onNode(isDialog()).captureRoboImage("src/test/screenshots/$name.png")
}

/** F-WLAN-Standortrecht (1.1.11): Bild des erklärenden Dialogs (de), auch bei 200 % Schrift. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1100dp-mdpi")
class WlanStandortDialogBildTest {
    @get:Rule
    val regel = createComposeRule()

    @Test fun dialog() = regel.dialogBild("waechter_wlan_ort_dialog", 1f)

    @Test fun dialog200() = regel.dialogBild("waechter_wlan_ort_dialog_200", 2f)
}

/** F-WLAN-Standortrecht (1.1.11): Bild des erklärenden Dialogs (en), auch bei 200 % Schrift. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h1100dp-mdpi")
class WlanStandortDialogBildEnglischTest {
    @get:Rule
    val regel = createComposeRule()

    @Test fun dialog() = regel.dialogBild("waechter_wlan_ort_dialog_en", 1f)

    @Test fun dialog200() = regel.dialogBild("waechter_wlan_ort_dialog_200_en", 2f)
}

/**
 * F-WLAN-Standortrecht (1.1.11): Abläufe der Karte (erst der erklärende Dialog, dann einschalten; Ausschalten über den
 * PIN-Weg; je Lage der richtige Weg), Zustand und englische Texte ohne deutsche Reste.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class WlanStandortAblaufTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    /** Der Inhalt der einen Compose-Fläche (je Test nur ein `setContent`). */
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

    private fun vorhanden(tag: String): Boolean =
        regel.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag)).fetchSemanticsNodes()
            .isNotEmpty()

    @Test
    fun `Einschalten - erst der erklaerende Dialog, Abbrechen tut nichts, mit erteiltem Recht direkt ein`() {
        var ein = 0
        var o by mutableStateOf(erteiltAus)
        regel.setContent { VigilTheme(dunkel = false) { Karte(o, Waechterwege(wlanEin = { ein++ })) } }
        regel.onNodeWithTag("wl_ort_ein").performClick()
        assertTrue(vorhanden("wl_ort_dialog"))
        assertEquals(0, ein)
        regel.onNodeWithTag("wl_ort_abbrechen").performClick()
        assertFalse(vorhanden("wl_ort_dialog"))
        assertEquals(0, ein)
        regel.onNodeWithTag("wl_ort_ein").performClick()
        regel.onNodeWithTag("wl_ort_weiter").performClick()
        assertEquals(1, ein)
        // Recht noch erteilt, Funktion aus: der Weg zum Entziehen in den App-Einstellungen.
        assertTrue(vorhanden("wl_ort_app"))
        regel.runOnIdle { o = aus }
        assertFalse(vorhanden("wl_ort_app"))
    }

    @Test
    fun `je Lage der Weg - aktiv ausschalten mit PIN, Standort aus, Recht fehlt, nur ungefaehr`() {
        var ausPin = 0
        var o by mutableStateOf(aktiv)
        regel.setContent { VigilTheme(dunkel = false) { Karte(o, Waechterwege(wlanAus = { ausPin++ })) } }
        assertFalse(vorhanden("wl_ort_ein"))
        regel.onNodeWithTag("wl_ort_aus").performClick()
        assertEquals(1, ausPin)
        regel.runOnIdle { o = standortAus }
        assertTrue(vorhanden("wl_ort_standort") && vorhanden("wl_ort_aus"))
        regel.runOnIdle { o = ohneRecht }
        assertTrue(vorhanden("wl_ort_app") && vorhanden("wl_ort_aus") && !vorhanden("wl_ort_standort"))
        regel.runOnIdle { o = ungefaehr }
        assertTrue(vorhanden("wl_ort_app"))
    }

    @Test
    fun `Karte und Dialog - alle Lagen englisch, ehrlich zu Nutzen, Kosten und Vordergrund`() {
        val alle = listOf(aus, aktiv, standortAus, ohneRecht, ungefaehr, erteiltAus).flatMap { o ->
            texte { Karte(o) }.map { "$o" to it }
        }
        pruefeAlle(alle)
        val t = alle.map { it.second }
        assertTrue(t.toString(), "Check network names (location permission)" in t)
        assertTrue(t.toString(), "In Vigil: off" in t && "In Vigil: on" in t)
        assertTrue(t.toString(), "Location permission: precise, granted" in t)
        assertTrue(t.toString(), "Location permission: not granted" in t)
        assertTrue(t.toString(), "Location permission: only approximate" in t && "Location: off" in t)
        assertTrue(t.toString(), "Network name readable: yes" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Without the second step “Also check in the background”") })
        assertTrue(t.toString(), t.any { it.startsWith("Location is off – without it Android hands out no") })
        assertTrue(t.toString(), "Open location settings" in t && "Open app settings (location permission)" in t)
        assertTrue(t.toString(), "Switch off checking network names (with PIN)" in t)
        assertTrue(t.toString(), t.any { "Vigil cannot revoke the permission itself" in it })
        val d = texte { Erklaerdialog(erteilt = false, abbrechen = {}, weiter = {}) }
        pruefeAlle(d.map { it to it })
        assertTrue(d.toString(), "Check network names?" in d && "Continue to Android’s request" in d)
        assertTrue(d.toString(), d.any { it.startsWith("Cost: location must be switched on for the whole device") })
        assertTrue(d.toString(), d.any { "uses more battery" in it && "app with location access" in it })
        assertTrue(d.toString(), d.any { it.startsWith("Data: Vigil stores network names only as a check value") })
        assertTrue(d.toString(), d.any { "BSSID" in it })
        val e = texte { Erklaerdialog(erteilt = true, abbrechen = {}, weiter = {}) }
        assertTrue(e.toString(), "Switch on" in e)
    }

    @Test
    fun `Detailseite aktiv - Netzname live nur angezeigt, gespeicherte WLANs in Zahlen, englisch`() {
        val t = texte {
            WaechterDetailInhalt(zustand(aktiv, grundlinie(konfig = true)), WLAN, {}, {}, {})
        }
        pruefeAlle(t.filterNot { "AndroidWifi" in it }.map { it to it })
        assertTrue(t.toString(), "Network name: “AndroidWifi” · check value ‹$K› – only shown, never stored." in t)
        assertTrue(t.toString(), t.any { it.startsWith("3 saved networks (last read ") })
        assertTrue(t.toString(), "Without a password (open, WEP, OWE): 2 · with fixed device MAC: 1" in t)
        assertTrue(t.toString(), "1 planted network reported, still saved." in t)
        assertTrue(t.toString(), t.any { it.startsWith("1 network without a password carries the name of a secured") })
        assertTrue(t.toString(), t.any { it.startsWith("Baseline of saved networks: ") })
        assertTrue(t.toString(), "State: 1 planted Wi-Fi network saved" in t)
        // Ohne Funktion: ehrlich „nicht lesbar“, Name nicht lesbar.
        val ohne = texte { WaechterDetailInhalt(zustand(aus, grundlinie(lesbar = false)), WLAN, {}, {}, {}) }
        assertTrue(ohne.toString(), ohne.any { it.startsWith("Not readable: Android hands out the list of saved") })
        assertTrue(ohne.toString(), ohne.any { it.startsWith("Network name: not readable – without location") })
        // Aktiv, aber gerade im Hintergrund gelesen: „nur solange Vigil geöffnet ist“.
        val still = texte {
            WaechterDetailInhalt(zustand(aktiv.copy(netzname = null, netzschluessel = null)), WLAN, {}, {}, {})
        }
        assertTrue(still.toString(), still.any { it.startsWith("Network name: not readable right now") })
    }

    @Test
    fun `Zustand - eingeschraenkt HINWEIS, untergeschobenes WLAN WARNUNG vor allem anderen`() {
        assertEquals(StatusStufe.WARNUNG, Wlananzeige.zustand(grundlinie(konfig = true)).stufe)
        assertEquals(1, Wlananzeige.zustand(grundlinie(konfig = true)).zahl)
        val ohne = Wlananzeige.zustand(grundlinie(betrieb = Wlanortbetrieb.OHNE_RECHT))
        assertEquals(StatusStufe.HINWEIS, ohne.stufe)
        assertEquals(R.string.w_zustand_wl_ort, ohne.text)
        val standort = Wlananzeige.zustand(grundlinie(betrieb = Wlanortbetrieb.STANDORT_AUS))
        // Y-B2 (1.1.12): eigener Grund für „Standortfunktion aus“ (bis 1.1.11 derselbe Text wie „Recht fehlt“).
        assertEquals(R.string.w_zustand_wl_ort_standort, standort.text)
        val aktivZustand = Wlananzeige.zustand(grundlinie(betrieb = Wlanortbetrieb.AKTIV))
        assertEquals(R.string.w_zustand_wl_verbunden, aktivZustand.text)
    }

    @Test
    fun `Zustandszeilen und Sicherheitszeilen englisch, deutsch woertlich`() {
        val zeilen = listOf(
            "Netznamen prüfen: Standortrecht fehlt – Vigil prüft ohne Netznamen weiter",
            "Netznamen prüfen: Standortfunktion aus – Vigil prüft ohne Netznamen weiter",
            "Netznamen prüfen: wieder aktiv",
            "Gespeicherte WLANs als Grundlinie übernommen: 3",
            "Neues gespeichertes WLAN mit fester Geräte-MAC: Netz ‹$K›",
            "WLAN-Netznamen prüfen eingeschaltet (Standortrecht vom Nutzer erteilt)",
            "WLAN-Netznamen prüfen ausgeschaltet (mit PIN) – Prüfwerte der Netze gelöscht",
            "WLAN-Netznamen prüfen ausgeschaltet (mit PIN)",
        )
        pruefeAlle(zeilen.map { it to englisch(it) })
        assertEquals(
            "Checking network names: location permission missing – Vigil keeps checking without network names",
            englisch(zeilen[0]),
        )
        assertEquals("Saved Wi-Fi networks taken as baseline: 3", englisch(zeilen[3]))
        assertEquals("New saved Wi-Fi network with fixed device MAC: network ‹$K›", englisch(zeilen[4]))
        assertEquals(
            "Checking Wi-Fi network names switched off (with PIN) – network check values deleted",
            englisch(zeilen[6]),
        )
        val de = ressourcen(Locale.GERMAN)
        zeilen.forEach { assertEquals(it, Kernuebersetzung.uebersetzen(it, { r, a -> de.getString(r, *a) })) }
    }

    @Test
    fun `Meldung untergeschobenes WLAN - englisch in Benachrichtigung und Detail, deutsch woertlich, ohne Namen`() {
        val e = Ereignis(
            Ereignisart.WLAN_ZWILLING, T, 1, Waechter.WLAN_SICHERHEIT.titel,
            mapOf(
                BEFUND to Wlanbefund.KONFIGURATION.text, SICHERHEIT to Wlansicherheit.OFFEN.text,
                FRUEHER to Wlansicherheit.PSK.text, NETZ to K,
            ),
            Meldestufe.GEFAHR,
        )
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        assertEquals(Meldetexte.fuer(e), Benachrichtigungstexte.meldung(de, e))
        assertEquals(Meldetexte.fuer(e).text, Meldetextlokal.text(e, { r, a -> de.getString(r, *a) }) { it })
        assertEquals(Meldetexte.fuer(e).wasTun, de.getString(Meldetextlokal.wasTun(e)))
        val m = Benachrichtigungstexte.meldung(en, e)
        assertEquals("Possible Wi-Fi evil twin", m.titel)
        assertEquals(
            "A newly saved Wi-Fi network without a password carries the name of a secured network (secured: " +
                "WPA/WPA2-Personal, new: open). Pattern of an “evil twin”: Android connects to this entry by " +
                "itself as soon as an access point broadcasts the name without a password – even while the device " +
                "is locked.",
            m.text,
        )
        assertTrue(m.wasTun, m.wasTun.startsWith("In the Wi-Fi settings under “Saved networks”"))
        val z = Detailfelder.zeilen(e, en, ::englisch)
        val befund = "Finding: newly saved network without a password with the name of a secured network"
        assertTrue(z.toString(), befund in z)
        assertTrue(z.toString(), "Seen before: WPA/WPA2-Personal" in z && "Network ID (check value): $K" in z)
        pruefeAlle((listOfNotNull(m.titel, m.text, m.wasTun) + z).map { it to it })
    }
}

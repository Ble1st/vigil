package de.ble1st.vigil.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Neubeginn
import de.ble1st.vigil.kern.protokoll.Vorkette
import de.ble1st.vigil.kern.waechter.Gesundheitseintrag
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.gemeinsam.Kernaltform
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.navigation.Seite
import de.ble1st.vigil.ui.navigation.VigilNavigation
import de.ble1st.vigil.ui.protokoll.ProtokollInhalt
import de.ble1st.vigil.ui.protokoll.ProtokollZustand
import de.ble1st.vigil.ui.protokoll.Protokollaktionen
import de.ble1st.vigil.ui.start.Lage
import de.ble1st.vigil.ui.start.StartInhalt
import de.ble1st.vigil.ui.start.StartViewModel
import de.ble1st.vigil.ui.start.StartZustand
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterZustand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

/** Englische Anzeige eines deutschen Kern-Texts (wie `kernText` in englischer Oberfläche). */
private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/** Deutsche Anzeige eines Kern-Texts (nur die Altform umgeschrieben). */
private fun deutsch(t: String): String = Kernaltform.umschreiben(t)

private const val HASH = "f36637a9a9b32b63939f1ea2576f6f7721b8c73413467cdd490c8c196fc3306f"

/**
 * **Feature-Test 4 (1.1.4), Sprache:** Rechte in fester Folge (Wochenbericht: ein Sachverhalt, eine Zeile), der
 * Löschvermerk nach „Protokoll löschen“ und der Debug-Ausfall in beiden Sprachen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class FeatureTestVierTest {
    @Test
    fun `Rechte - jede gespeicherte Form in derselben Folge, beide Sprachen`() {
        val formen = listOf(
            "Rechte entzogen: p (CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)",
            "Rechte entzogen: p (Benachrichtigungen, Kamera, Mikrofon)",
            "Rechte entzogen: p (Kamera, Benachrichtigungen, Mikrofon)",
        )
        formen.forEach {
            assertEquals(it, "Rechte entzogen: p (Kamera, Benachrichtigungen, Mikrofon)", deutsch(it))
            assertEquals(it, "Permissions revoked: p (Camera, Notifications, Microphone)", englisch(it))
        }
    }

    @Test
    fun `Neubeginn - englisch ohne deutsche Reste, deutsch wortgleich`() {
        val b = Vorkette(1097, 1098L, HASH, 0, listOf(Neubeginn.NETZPROTOKOLL, Neubeginn.NETZVERKEHR))
        val de = Neubeginn.text(b.copy(weitere = b.weitere + Neubeginn.SPERRVERLAUF))
        assertEquals(
            "Protokoll gelöscht (vorherige Kette: Zeilen 1097, letzte Laufnummer 1098, Kopf-Hash $HASH, " +
                "archivierte Ketten 0) – mit gelöscht: Netzprotokoll, Auswertung „Netzverkehr“, Sperrverlauf",
            de,
        )
        assertEquals(de, deutsch(de))
        assertEquals(
            "Log deleted (previous chain: entries 1097, last entry number 1098, head hash $HASH, archived chains 0) " +
                "– also deleted: network log, “Network traffic” analysis, lock history",
            englisch(de),
        )
        assertEquals(
            "Log deleted (previous chain: entries 3, last entry number 3, head hash $HASH, archived chains 1)",
            englisch(Neubeginn.text(Vorkette(3, 3L, HASH, 1))),
        )
        assertEquals("Log deleted (previous chain not readable)", englisch(Neubeginn.UNLESBAR))
    }

    @Test
    fun `Debug-Ausfall der Uhr - englische Fassung, auch mit Zusatz der nicht gezeigten Mitteilung`() {
        val debug = "Debug: provozierter Ausfall (ausfall_test, E-84)"
        assertEquals("Debug: provoked failure (ausfall_test, E-84)", englisch(debug))
        assertEquals(
            "Debug: provoked failure (ausfall_test, E-84) – notification not shown: channel “Warnings” muted",
            englisch("$debug – Mitteilung nicht angezeigt: Kanal „Warnungen“ stummgeschaltet"),
        )
        assertEquals(debug, deutsch(debug))
    }
}

/**
 * **Feature-Test 4 (1.1.4), §16 „Statusbanner fehlt“:** Ursache war kein fehlendes Banner, sondern der gemerkte
 * Scroll-Stand der Startseite – nach der Rückkehr von einer anderen Seite stand sie wieder unten, das Banner lag
 * oberhalb des sichtbaren Bereichs, und der Barrierefreiheitsbaum meldete seine Texte als unsichtbar (im
 * `uiautomator`-Abzug fehlten sie). Geprüft wird hier der Baum, den TalkBack und `uiautomator` lesen
 * ([AccessibilityNodeInfo]): Titel und Satz des Banners sichtbar – nach dem Laden, nach einer Neuzusammensetzung,
 * nach der Rückkehr von einer anderen Seite und nach einem Sprachwechsel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h640dp-xxhdpi")
class FeatureTestVierStartTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private val lage = Lage(
        true, false, Stufe.FESTUNG, 0, 1_760_000_000_000L, Kettenbefund.Intakt(42), codesUebrig = 5,
        ausfaelle = listOf(Waechter.BOOT_INTEGRITAET),
    )

    private val en = listOf(
        "Attention – a watchdog failed.",
        "At least one watchdog could not check. What it sees is currently unknown.",
    )
    private val de = listOf(
        "Achtung – Wächter ausgefallen.",
        "Mindestens ein Wächter konnte nicht prüfen. Was er sieht, ist gerade unbekannt.",
    )

    private fun barrierefrei() {
        val am = regel.activity.getSystemService(AccessibilityManager::class.java)
        shadowOf(am).setEnabled(true)
        shadowOf(am).setTouchExplorationEnabled(true)
    }

    /** Alle Knoten des Barrierefreiheitsbaums (wie `uiautomator` sie erfragt). */
    private fun knoten(): List<AccessibilityNodeInfo> {
        val view = (regel.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val provider = checkNotNull(view.accessibilityNodeProvider)
        return regel.onAllNodes(SemanticsMatcher("alle") { true }, useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { provider.createAccessibilityNodeInfo(it.id) }
    }

    /**
     * Das Banner im Baum: Titel und Satz als Knoten, die `uiautomator` und TalkBack lesen – vorhanden, sichtbar, mit
     * Fläche (Compose 1.12 legt den Text eines zusammengefassten Knotens in seine Kind-Knoten; liegen sie außerhalb des
     * sichtbaren Bereichs, fehlen sie bzw. gelten als unsichtbar – genau das zeigte der Abzug des Testers).
     */
    private fun bannerSichtbar(teile: List<String>) {
        regel.waitForIdle()
        val alle = knoten()
        val baum = alle.joinToString("\n") { "${it.className} „${it.text}“ sichtbar=${it.isVisibleToUser}" }
        teile.forEach { t ->
            val k = alle.firstOrNull { it.text?.toString() == t }
            assertNotNull("„$t“ fehlt im Baum:\n$baum", k)
            assertTrue("„$t“ unsichtbar:\n$baum", k!!.isVisibleToUser)
            val r = Rect()
            k.getBoundsInScreen(r)
            assertTrue("„$t“ ohne Fläche: $r", r.height() > 0)
        }
    }

    @Test
    fun `Banner nach dem Laden und nach einer Neuzusammensetzung im Baum`() {
        barrierefrei()
        var z by mutableStateOf(StartZustand())
        regel.setContent { VigilTheme(dunkel = false) { StartInhalt(z) {} } }
        regel.runOnIdle { z = StartZustand(lage, StartViewModel.aussage(lage)) }
        bannerSichtbar(en)
        val anders = lage.copy(codesUebrig = 2, offen = 1)
        regel.runOnIdle { z = StartZustand(anders, StartViewModel.aussage(anders)) }
        bannerSichtbar(en)
    }

    /**
     * Der Weg des Testers: Startseite nach unten scrollen (dabei verschwindet das Banner zu Recht), eine andere Seite
     * öffnen, zurück – die Startseite beginnt wieder oben, das Banner ist zu sehen. Bis 1.1.3 stand sie wieder unten.
     */
    @Test
    fun `Rueckkehr zur Startseite beginnt oben - Banner sichtbar`() {
        barrierefrei()
        val ui = TestOberflaeche().apply {
            stufe = Stufe.FESTUNG
            abgeschlossen = true
            ausfaelle = listOf(Waechter.BOOT_INTEGRITAET)
        }
        lateinit var nav: NavHostController
        regel.setContent {
            nav = rememberNavController()
            VigilTheme(dunkel = false) { VigilNavigation(ui, nav = nav) }
        }
        bannerSichtbar(en)
        val scroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        regel.onNode(scroll).performTouchInput { swipeUp() }
        regel.waitForIdle()
        val stand = regel.onNode(scroll).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("Startseite ließ sich nicht scrollen", stand.value() > 0f)
        regel.runOnIdle { nav.navigate(Seite.MELDUNGEN.route) }
        regel.waitForIdle()
        regel.runOnIdle { nav.popBackStack() }
        bannerSichtbar(en)
        val oben = regel.onNode(scroll).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertEquals(0f, oben.value(), 0f)
    }

    @Test
    fun `Banner nach einem Sprachwechsel im Baum`() {
        barrierefrei()
        var deutsch by mutableStateOf(false)
        regel.setContent {
            Sprache(if (deutsch) Locale.GERMAN else Locale.ENGLISH) {
                VigilTheme(dunkel = false) { StartInhalt(StartZustand(lage, StartViewModel.aussage(lage))) {} }
            }
        }
        bannerSichtbar(en)
        regel.runOnIdle { deutsch = true }
        bannerSichtbar(de)
        regel.runOnIdle { deutsch = false }
        bannerSichtbar(en)
    }

    /** Oberflächen-Sprache [sprache] für [inhalt] (Konfiguration, Kontext, Ressourcen) – wie nach einem Wechsel. */
    @Composable
    private fun Sprache(sprache: Locale, inhalt: @Composable () -> Unit) {
        val basis = LocalContext.current
        val aktuell = LocalConfiguration.current
        val konf = remember(sprache, aktuell) { Configuration(aktuell).apply { setLocale(sprache) } }
        val kontext = remember(konf) { basis.createConfigurationContext(konf) }
        CompositionLocalProvider(
            LocalConfiguration provides konf,
            LocalContext provides kontext,
            LocalResources provides kontext.resources,
            content = inhalt,
        )
    }
}

/**
 * **Feature-Test 4 (1.1.4):** der Löschvermerk steht auf der Seite „Protokoll“ in der Sprache der Oberfläche (die
 * übrigen Sicherheitszeilen ohne Vorlage bleiben wörtlich).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h2000dp-xhdpi")
class FeatureTestVierProtokollTest {
    @get:Rule
    val regel = createComposeRule()

    @Test
    fun `Neubeginn als erste Zeile - englisch auf der Seite Protokoll`() {
        val vermerk = Neubeginn.text(Vorkette(3, 3L, HASH, 0, listOf(Neubeginn.SPERRVERLAUF)))
        val zeilen = listOf(
            Beispielprotokoll.zeile(1, Eintragstyp.SICHERHEIT, vermerk),
            Beispielprotokoll.zeile(2, Eintragstyp.SICHERHEIT, "PIN gesetzt"),
        )
        val z = ProtokollZustand(zeilen, true, Kettenbefund.Intakt(2))
        regel.setContent { VigilTheme(dunkel = false) { ProtokollInhalt(z, {}, Protokollaktionen()) } }
        regel.onNodeWithText("Log deleted (previous chain: entries 3, last entry number 3", substring = true)
            .assertExists()
        regel.onNodeWithText("PIN gesetzt").assertExists()
    }
}

/**
 * **L-B1 (Feature-Test 4, 1.1.4): die Plakette bei 200 % Schrift mit dem langen Zwei-Kanal-Ausfall** – Wächterseite
 * „Benachrichtigungen“, deutsch fünf und englisch vier Zeilen. Bis 1.1.3 ein volles Oval: die erste und letzte Zeile
 * lagen in den Rundungen („A“ von „Ausfall“, „26“ von „26.10.2026“). Jetzt ein abgerundetes Rechteck; einzeilige
 * Plaketten bleiben Pillen (die bestehenden Referenzbilder unverändert). Bild je Sprache nur von der Plakette.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeatureTestVierBilderTest {
    @get:Rule
    val regel = createComposeRule()

    private fun bild(name: String) {
        val gesundheit = Gesundheitsstand(
            M4Beispiele.waechter.gesundheit.je + (
                Waechter.MELDER.name to Gesundheitseintrag(
                    1L, 1L, "Kanal „Gefahr“ stummgeschaltet; Kanal „Warnungen“ stummgeschaltet", 1_792_970_160_000L,
                )
                ),
        )
        val lage = M4Beispiele.waechter.copy(gesundheit = gesundheit)
        val z = WaechterZustand(lage, gelesen = true, zeilen = emptyList())
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = 2f)) {
                VigilTheme(dunkel = false) { WaechterDetailInhalt(z, Waechter.MELDER.name, {}, {}, {}) }
            }
        }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onNodeWithTag("ausfall_MELDER").captureRoboImage("src/test/screenshots/plakette_ausfall_200_$name.png")
    }

    @Test
    @Config(qualifiers = "de-w411dp-h4000dp-xxhdpi")
    fun deutsch() = bild("de")

    @Test
    @Config(qualifiers = "en-w411dp-h4000dp-xxhdpi")
    fun englisch() = bild("en")
}

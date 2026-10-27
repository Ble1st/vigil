package de.ble1st.vigil.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.ble1st.vigil.design.StatusStufe
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.waechter.Grundlinie
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.WlanWaechter
import de.ble1st.vigil.kern.waechter.Wlanband
import de.ble1st.vigil.kern.waechter.Wlanhintergrund
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.kern.waechter.Wlanortstand
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanstand
import de.ble1st.vigil.kern.waechter.Wlanstandard
import de.ble1st.vigil.ui.gemeinsam.Kernuebersetzung
import de.ble1st.vigil.ui.nachweis.Dialogzustand
import de.ble1st.vigil.ui.waechter.Hintergrunddialog
import de.ble1st.vigil.ui.waechter.Netzname
import de.ble1st.vigil.ui.waechter.WaechterDetailInhalt
import de.ble1st.vigil.ui.waechter.WaechterViewModel
import de.ble1st.vigil.ui.waechter.WaechterZustand
import de.ble1st.vigil.ui.waechter.Waechterwege
import de.ble1st.vigil.ui.waechter.WlanOrtKarte
import de.ble1st.vigil.ui.waechter.Wlanablehnung
import de.ble1st.vigil.ui.waechter.Wlananfragegedaechtnis
import de.ble1st.vigil.ui.waechter.Wlananzeige
import de.ble1st.vigil.ui.waechter.Wlanortlage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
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

// ---------------------------------------------------------------------------------------------------------------
// F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026 „Standortrecht im Hintergrund genehmigt“, Plan E-114):
// die zweite Stufe „Auch im Hintergrund prüfen“ auf der WLAN-Karte – Bilder der Lagen (de/en, hell/dunkel, 200 %),
// der erklärende Dialog, die Abläufe (zwei Stufen, Einstellungsseite, PIN beim Ausschalten, Kiosk) und die Texte.
// ---------------------------------------------------------------------------------------------------------------

private val Kontext: Context get() = ApplicationProvider.getApplicationContext()

private fun ressourcen(sprache: Locale): Resources =
    Kontext.createConfigurationContext(Configuration(Kontext.resources.configuration).apply { setLocale(sprache) })
        .resources

private fun englisch(t: String): String = Kernuebersetzung.uebersetzen(t, { r, a -> Kontext.getString(r, *a) })

/** Deutsche Wörter der neuen Texte (zusätzlich zu Umlauten und Allerweltswörtern). */
private val DEUTSCH = Regex(
    "[äöüßÄÖÜ]|\\b(WLAN\\w*|Netz\\w*|Standort\\w*|Recht\\w*|prüf\\w*|Hintergrund\\w*|Vordergrund\\w*|Immer|" +
        "zulassen|eingeschaltet|ausgeschaltet|einschalten|ausschalten|gespeichert\\w*|Einstellung\\w*|erteilt|" +
        "fehlt|weiter|wieder|aktiv|ohne|mit|nicht|und|oder|nur|kein\\w*|der|das|die|ein|eine|ja|nein|aus|auch)\\b",
)

private fun pruefeAlle(paare: Collection<Pair<String, String>>) {
    val reste = paare.filter { DEUTSCH.find(it.second) != null }.map { "„${it.second}“ ⇐ „${it.first}“" }.distinct()
    assertTrue("${reste.size} deutsche Reste:\n" + reste.joinToString("\n"), reste.isEmpty())
}

private const val K = "a1b2c3d4e5f60718"

/** Netznamen prüfen aktiv (genau, Standortfunktion an), Name lesbar; die zweite Stufe je Lage. */
private val vordergrund = Wlanortlage(true, true, true, true, Netzname("AndroidWifi"), K)
private val hintergrundAktiv = vordergrund.copy(hintergrundGewuenscht = true, hintergrundRecht = true)
private val entzogen = vordergrund.copy(hintergrundGewuenscht = true, hintergrundRecht = false)
private val ausMitRecht = vordergrund.copy(hintergrundRecht = true)
private val abgelehnt = vordergrund.copy(hintergrundAblehnung = Wlanablehnung.ABGELEHNT)
private val dauerhaft = vordergrund.copy(hintergrundAblehnung = Wlanablehnung.DAUERHAFT)
private val kiosk = vordergrund.copy(kiosk = true)
private val kioskEntzogen = entzogen.copy(kiosk = true)
private val ruht = Wlanortlage(true, true, true, false, hintergrundGewuenscht = true, hintergrundRecht = true)
private val netznamenAus = Wlanortlage(false, true, true, true, hintergrundRecht = true)

private val ALLE = listOf(
    vordergrund, hintergrundAktiv, entzogen, ausMitRecht, abgelehnt, dauerhaft, kiosk, kioskEntzogen, ruht,
)

/** Grundlinie mit offener Verbindung und – auf Wunsch – dem Stand der zweiten Stufe. */
private fun grundlinie(h: Wlanhintergrund? = null): Grundlinie {
    val t = M4Beispiele.T
    val namen = mutableMapOf(
        WlanWaechter.STAND to Wlanstand(
            Wlansicherheit.PSK, Wlanband.GHZ_2, Wlanstandard.N, true, false, t - 300_000L, true, false, false, K,
        ).text,
    )
    h?.let { namen[WlanWaechter.ORT] = Wlanortstand(Wlanortbetrieb.AKTIV, hintergrund = it).text }
    return Grundlinie(namen.keys, emptySet(), namen, gesetztWandMs = t - 240 * 3_600_000L)
}

private fun zustand(o: Wlanortlage?, g: Grundlinie = grundlinie()) = WaechterZustand(
    M4Beispiele.waechter.copy(grundlinien = Grundlinien(mapOf(Waechter.WLAN_SICHERHEIT.name to g)), wlanOrt = o),
    gelesen = true,
    zeilen = emptyList(),
)

@Composable
private fun Karte(o: Wlanortlage, wege: Waechterwege = Waechterwege()) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(16.dp)) { WlanOrtKarte(o, false, wege) }
    }
}

/** F-WLAN-Hintergrund (1.1.14): Bilder (de) der Karte je Lage, hell/dunkel, 200 %, und der Seite. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h3600dp-mdpi")
class WlanHintergrundBilderTest {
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

    @Test fun nurVordergrund() = karte("waechter_wlan_hg_aus", vordergrund)

    @Test fun nurVordergrundDunkel() = karte("waechter_wlan_hg_aus_dunkel", vordergrund, dunkel = true)

    @Test fun auchImHintergrund() = karte("waechter_wlan_hg_aktiv", hintergrundAktiv)

    @Test fun auchImHintergrundDunkel() = karte("waechter_wlan_hg_aktiv_dunkel", hintergrundAktiv, dunkel = true)

    @Test fun auchImHintergrund200() = karte("waechter_wlan_hg_aktiv_200", hintergrundAktiv, schrift = 2f)

    @Test fun entzogen() = karte("waechter_wlan_hg_entzogen", entzogen)

    @Test fun ausMitRecht() = karte("waechter_wlan_hg_aus_recht", ausMitRecht)

    @Test fun dauerhaft() = karte("waechter_wlan_hg_dauerhaft", dauerhaft)

    @Test fun kiosk() = karte("waechter_wlan_hg_kiosk", kiosk)

    @Test fun ruht() = karte("waechter_wlan_hg_ruht", ruht)

    @Test
    fun seite() {
        regel.setContent {
            VigilTheme(dunkel = false) {
                WaechterDetailInhalt(zustand(hintergrundAktiv, grundlinie(Wlanhintergrund.AKTIV)), WLAN, {}, {}, {})
            }
        }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onRoot().captureRoboImage("src/test/screenshots/waechter_wlan_hg_seite.png")
    }
}

/** F-WLAN-Hintergrund (1.1.14): Bilder (en) der Karte, auch bei 200 % Schrift. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h3600dp-mdpi")
class WlanHintergrundBilderEnglischTest {
    @get:Rule
    val regel = createComposeRule()

    private fun karte(name: String, o: Wlanortlage, schrift: Float = 1f) {
        regel.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = schrift)) {
                VigilTheme(dunkel = false) { Karte(o) }
            }
        }
        regel.zeichneFrame()
        regel.pruefeKeinAbgeschnittenerText()
        regel.onNodeWithTag("wl_ort").captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun nurVordergrund() = karte("waechter_wlan_hg_aus_en", vordergrund)

    @Test fun auchImHintergrund() = karte("waechter_wlan_hg_aktiv_en", hintergrundAktiv)

    @Test fun entzogen() = karte("waechter_wlan_hg_entzogen_en", entzogen)

    @Test fun kioskEntzogen() = karte("waechter_wlan_hg_kiosk_en", kioskEntzogen)

    @Test fun abgelehnt200() = karte("waechter_wlan_hg_abgelehnt_200_en", abgelehnt, schrift = 2f)
}

private const val FRAME_MS = 16L

private val WLAN = Waechter.WLAN_SICHERHEIT.name

/** Wie `dialogFrame` in `WlanStandortUiTest`: ein Frame, die Dialogansicht neu zeichnen, noch ein Frame. */
private fun ComposeContentTestRule.hintergrundDialogBild(name: String, schrift: Float, erteilt: Boolean = false) {
    RuntimeEnvironment.setFontScale(schrift)
    setContent { VigilTheme(dunkel = false) { Hintergrunddialog(erteilt, {}) {} } }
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
    onNode(isDialog()).captureRoboImage("src/test/screenshots/$name.png")
}

/** F-WLAN-Hintergrund (1.1.14): der erklärende Dialog (de), auch bei 200 % und mit schon erteiltem Recht. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w411dp-h1100dp-mdpi")
class WlanHintergrundDialogBildTest {
    @get:Rule
    val regel = createComposeRule()

    @Test fun dialog() = regel.hintergrundDialogBild("waechter_wlan_hg_dialog", 1f)

    @Test fun dialog200() = regel.hintergrundDialogBild("waechter_wlan_hg_dialog_200", 2f)

    @Test fun dialogErteilt() = regel.hintergrundDialogBild("waechter_wlan_hg_dialog_erteilt", 1f, erteilt = true)
}

/** F-WLAN-Hintergrund (1.1.14): der erklärende Dialog (en), auch bei 200 %. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h1100dp-mdpi")
class WlanHintergrundDialogBildEnglischTest {
    @get:Rule
    val regel = createComposeRule()

    @Test fun dialog() = regel.hintergrundDialogBild("waechter_wlan_hg_dialog_en", 1f)

    @Test fun dialog200() = regel.hintergrundDialogBild("waechter_wlan_hg_dialog_200_en", 2f)
}

/** Die Einstellungsseite von Android als Test-Doppel: antwortet sofort mit [antwort] und merkt sich die Anfragen. */
private class Einstellungsseite(var antwort: Boolean) : ActivityResultRegistry() {
    val anfragen = mutableListOf<Pair<ActivityResultContract<*, *>, Any?>>()

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        anfragen += contract to input
        dispatchResult(requestCode, antwort)
    }
}

/**
 * F-WLAN-Hintergrund (1.1.14): die Abläufe der zweiten Stufe – erst der erklärende Dialog, dann allein
 * `ACCESS_BACKGROUND_LOCATION` (ab API 30 öffnet Android damit seine Einstellungsseite); abgelehnt bzw. nur „Bei
 * Nutzung der App“ ⇒ nichts eingeschaltet, Hinweis; erteilt ⇒ einschalten (ohne PIN); ausschalten nur über den
 * PIN-Weg; Kiosk ⇒ „erst Kiosk beenden“; alle Texte englisch ohne deutsche Reste.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class WlanHintergrundAblaufTest {
    @get:Rule
    val regel = createAndroidComposeRule<ComponentActivity>()

    private val seite = Einstellungsseite(antwort = false)
    private val besitzer = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = seite
    }
    private var aktuell by mutableStateOf<@Composable () -> Unit>({})
    private var gesetzt = false

    private fun zeigen(inhalt: @Composable () -> Unit) {
        if (!gesetzt) {
            regel.setContent {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides besitzer) {
                    VigilTheme(dunkel = false) { aktuell() }
                }
            }
            gesetzt = true
        }
        regel.runOnIdle { aktuell = inhalt }
        regel.waitForIdle()
    }

    private fun texte(inhalt: @Composable () -> Unit): List<String> {
        zeigen(inhalt)
        return regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
    }

    private fun vorhanden(tag: String): Boolean =
        regel.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag)).fetchSemanticsNodes()
            .isNotEmpty()

    @Test
    fun `zwei Stufen - nur mit Netznamen pruefen, erst Dialog, dann allein Immer zulassen, abgelehnt nichts an`() {
        var ein = 0
        val anfragen = mutableListOf<Wlanablehnung?>()
        val wege = Waechterwege(hintergrundEin = { ein++ }, hintergrundAnfrage = { anfragen += it })
        zeigen { Karte(netznamenAus, wege) }
        assertFalse("ohne „Netznamen prüfen“ keine zweite Stufe", vorhanden("wl_hg") || vorhanden("wl_hg_ein"))
        zeigen { Karte(vordergrund, wege) }
        regel.onNodeWithTag("wl_hg_ein").performClick()
        assertTrue(vorhanden("wl_hg_dialog"))
        regel.onNodeWithTag("wl_hg_abbrechen").performClick()
        assertFalse(vorhanden("wl_hg_dialog"))
        assertTrue("Abbrechen fragt nichts an", seite.anfragen.isEmpty())
        // Weiter ⇒ Android (Einstellungsseite): nur „Bei Nutzung der App“ gewählt bzw. Zurück.
        shadowOf(regel.activity.packageManager)
            .setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_BACKGROUND_LOCATION, true)
        regel.onNodeWithTag("wl_hg_ein").performClick()
        regel.onNodeWithTag("wl_hg_weiter").performClick()
        regel.waitForIdle()
        val (vertrag, eingabe) = seite.anfragen.single()
        assertTrue(vertrag is ActivityResultContracts.RequestPermission)
        assertEquals("allein, nie mit dem genauen Recht", Manifest.permission.ACCESS_BACKGROUND_LOCATION, eingabe)
        assertEquals(listOf<Wlanablehnung?>(Wlanablehnung.ABGELEHNT), anfragen)
        assertEquals(0, ein)
        // „Immer zulassen“ gewählt ⇒ einschalten (Verschärfung, ohne PIN).
        seite.antwort = true
        regel.onNodeWithTag("wl_hg_ein").performClick()
        regel.onNodeWithTag("wl_hg_weiter").performClick()
        regel.waitForIdle()
        assertEquals(2, seite.anfragen.size)
        assertEquals(listOf(Wlanablehnung.ABGELEHNT, null), anfragen)
        assertEquals(1, ein)
    }

    @Test
    fun `schon erteilt sofort ein, Android oeffnet nicht mehr - App-Einstellungen statt Anfrage`() {
        var ein = 0
        val wege = Waechterwege(hintergrundEin = { ein++ })
        zeigen { Karte(ausMitRecht, wege) }
        assertTrue("Recht erteilt, in Vigil aus: der Weg zum Zurücknehmen", vorhanden("wl_hg_app"))
        regel.onNodeWithTag("wl_hg_ein").performClick()
        regel.onNodeWithTag("wl_hg_weiter").performClick()
        assertEquals(1, ein)
        assertTrue(seite.anfragen.isEmpty())
        zeigen { Karte(dauerhaft, wege) }
        regel.onNodeWithTag("wl_hg_ein").performClick()
        regel.onNodeWithTag("wl_hg_weiter").performClick()
        regel.waitForIdle()
        assertTrue("keine Anfrage, die nie erschiene", seite.anfragen.isEmpty())
        val i: Intent? = shadowOf(regel.activity).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, i?.action)
        assertEquals(1, ein)
    }

    @Test
    fun `je Lage - aktiv ausschalten ueber den PIN-Weg, entzogen App-Einstellungen, ruht, Kiosk ehrlich`() {
        var aus = 0
        val wege = Waechterwege(hintergrundAus = { aus++ })
        zeigen { Karte(hintergrundAktiv, wege) }
        assertFalse(vorhanden("wl_hg_ein"))
        regel.onNodeWithTag("wl_hg_aus").performClick()
        assertEquals(1, aus)
        zeigen { Karte(entzogen, wege) }
        assertTrue(vorhanden("wl_hg_app") && vorhanden("wl_hg_aus") && !vorhanden("wl_hg_ein"))
        zeigen { Karte(ruht, wege) }
        assertTrue(vorhanden("wl_hg_aus") && !vorhanden("wl_hg_ein") && !vorhanden("wl_hg_app"))
        // Kiosk: die Einstellungsseite ist nicht erreichbar – kein Knopf dorthin, ehrlich „erst Kiosk beenden“.
        val k = texte { Karte(kiosk, wege) }
        assertFalse(vorhanden("wl_hg_ein") || vorhanden("wl_hg_app"))
        assertTrue(k.toString(), "Android’s settings page cannot be reached in the kiosk – end the kiosk first, " +
            "then continue here." in k)
        val ke = texte { Karte(kioskEntzogen, wege) }
        assertFalse(vorhanden("wl_hg_app"))
        assertEquals(1, ke.count { it.startsWith("Android’s settings page cannot be reached in the kiosk") })
        // Recht schon erteilt: Einschalten braucht die Seite nicht – auch im Kiosk möglich.
        zeigen { Karte(ausMitRecht.copy(kiosk = true), wege) }
        assertTrue(vorhanden("wl_hg_ein") && !vorhanden("wl_hg_app"))
    }

    @Test
    fun `Karte und Dialog - alle Lagen englisch, ehrlich zu Nutzen, Kosten, Erinnerung und Rueckweg`() {
        val alle = ALLE.flatMap { o -> texte { Karte(o) }.filterNot { "AndroidWifi" in it }.map { "$o" to it } }
        pruefeAlle(alle)
        val t = alle.map { it.second }.toSet()
        assertTrue(t.toString(), "Also check in the background (location “Allow all the time”)" in t)
        assertTrue(t.toString(), "In the background, in Vigil: off" in t && "In the background, in Vigil: on" in t)
        assertTrue(t.toString(), "“Allow all the time” granted: yes" in t && "“Allow all the time” granted: no" in t)
        // AC-A1 (1.1.15): Android kann erinnern – ob und wie oft, entscheidet Android (kein „regelmäßig“ mehr).
        assertTrue(t.toString(), t.any { "Android may remind you of this with a notification" in it })
        assertTrue(t.toString(), t.any { "whether and how often is up to Android" in it && "privacy dashboard" in it })
        assertTrue(t.toString(), t.none { "regularly" in it || "every access" in it })
        assertTrue(t.toString(), t.any { it.startsWith("“Allow all the time” is missing (taken back in Android") })
        assertTrue(t.toString(), t.any { it.startsWith("“Allow all the time” is still granted, but Vigil uses") })
        assertTrue(t.toString(), "Stop checking in the background (with PIN)" in t)
        assertTrue(t.toString(), "Also check in the background …" in t)
        assertTrue(t.toString(), t.any { it.startsWith("Without the second step “Also check in the background”") })
        assertTrue(t.toString(), t.any { it.startsWith("With “Allow all the time” Android hands out the names even") })
        assertTrue(t.toString(), "Paused while checking network names is not possible (see above)." in t)
        val d = texte { Hintergrunddialog(erteilt = false, abbrechen = {}) {} }
        pruefeAlle(d.map { it to it })
        assertTrue(d.toString(), "Also check in the background?" in d && "Continue to the settings page" in d)
        assertTrue(d.toString(), d.any { it.startsWith("Cost: Android may remind you with a notification") })
        assertTrue(d.toString(), d.any { "whether and how often is up to Android" in it })
        assertTrue(d.toString(), d.any { "The privacy dashboard shows the accesses." in it })
        assertTrue(d.toString(), d.none { "regularly" in it || "every access" in it })
        assertTrue(d.toString(), d.any { it.startsWith("Next, Android opens its location settings page for Vigil") })
        assertTrue(d.toString(), d.any { it.startsWith("Switching off in Vigil needs the PIN") })
        assertTrue(d.toString(), d.any { "no location, no BSSID" in it })
        val e = texte { Hintergrunddialog(erteilt = true, abbrechen = {}) {} }
        assertTrue(e.toString(), "Switch on" in e && e.any { it.startsWith("“Allow all the time” is already granted") })
        val n = texte { Hintergrunddialog(erteilt = false, abbrechen = {}, nichtMehr = true) {} }
        assertTrue(n.toString(), "Open app settings (location permission)" in n)
    }

    /**
     * **AC-A1 (Emulator-Feature-Test 15, 1.1.15):** Karte und Dialog versprechen keine regelmäßige Erinnerung mehr –
     * Android **kann** erinnern, ob und wie oft entscheidet Android (am Emulator kam sie nie: Vigils Zugriffe zählen
     * als `top`/`fg`, `LocationAccessCheck` zählt nur Hintergrundzugriffe); die Datenschutz-Übersicht zeigt die
     * Zugriffe.
     */
    @Test
    fun `AC-A1 Erinnerungssatz ehrlich - Android kann erinnern, ob und wie oft entscheidet Android, en und de`() {
        val en = ressourcen(Locale.ENGLISH)
        val de = ressourcen(Locale.GERMAN)
        listOf(R.string.w_wl_hg_aktiv, R.string.w_wl_hg_dialog_kosten).forEach { r ->
            val e = en.getString(r)
            val d = de.getString(r)
            assertTrue(e, "may remind you" in e && "with a notification" in e)
            assertTrue(e, "whether and how often is up to Android" in e)
            assertTrue(e, "The privacy dashboard shows the accesses." in e)
            assertTrue(d, "kann dich mit einer Mitteilung daran erinnern" in d)
            assertTrue(d, "ob und wie oft, entscheidet Android" in d)
            assertTrue(d, "Die Datenschutz-Übersicht zeigt die Zugriffe." in d)
            assertFalse(e, "regularly" in e || "every access" in e || "reminds you" in e)
            assertFalse(d, "regelmäßig" in d || "jeden Zugriff" in d || "erinnert dich" in d)
        }
    }

    @Test
    fun `Detailseite - Netzname mit zweiter Stufe, Grenzen ehrlich, Zustand bei Entzug ein Hinweis`() {
        val t = texte {
            WaechterDetailInhalt(zustand(hintergrundAktiv, grundlinie(Wlanhintergrund.AKTIV)), WLAN, {}, {}, {})
        }
        pruefeAlle(t.filterNot { "AndroidWifi" in it }.map { it to it })
        assertTrue(t.toString(), "Network name: “AndroidWifi” · check value ‹$K› – only shown, never stored." in t)
        assertTrue(t.toString(), t.any { "In the background, too, Vigil only reads when something happens" in it })
        val still = texte {
            val ohneName = hintergrundAktiv.copy(netzname = null, netzschluessel = null)
            WaechterDetailInhalt(zustand(ohneName), WLAN, {}, {}, {})
        }
        assertTrue(still.toString(), "Network name: not read yet – Android delivers it with the next callback of " +
            "the connection." in still)
        val z = Wlananzeige.zustand(grundlinie(Wlanhintergrund.ENTZOGEN))
        assertEquals(StatusStufe.HINWEIS, z.stufe)
        assertEquals(R.string.w_zustand_wl_hg_entzogen, z.text)
        assertEquals(R.string.w_zustand_wl_keine, Wlananzeige.zustand(grundlinie(Wlanhintergrund.AKTIV)).text)
        assertEquals(R.string.w_zustand_wl_keine, Wlananzeige.zustand(grundlinie(Wlanhintergrund.AUS)).text)
    }

    @Test
    fun `Zustands- und Sicherheitszeilen englisch, deutsch woertlich, ohne Namen`() {
        val zeilen = listOf(
            "Netznamen im Hintergrund: „Immer zulassen“ fehlt – Vigil prüft Netznamen nur im Vordergrund",
            "Netznamen im Hintergrund: wieder aktiv",
            "WLAN-Netznamen auch im Hintergrund prüfen eingeschaltet („Immer zulassen“ vom Nutzer erteilt)",
            "WLAN-Netznamen im Hintergrund prüfen ausgeschaltet (mit PIN) – Vigil nutzt Netznamen nur im Vordergrund",
            "WLAN-Netznamen im Hintergrund prüfen mit „Netznamen prüfen“ ausgeschaltet",
        )
        pruefeAlle(zeilen.map { it to englisch(it) })
        assertEquals(
            "Network names in the background: “Allow all the time” missing – Vigil checks network names only in " +
                "the foreground",
            englisch(zeilen[0]),
        )
        assertEquals("Network names in the background: active again", englisch(zeilen[1]))
        val de = ressourcen(Locale.GERMAN)
        zeilen.forEach { assertEquals(it, Kernuebersetzung.uebersetzen(it, { r, a -> de.getString(r, *a) })) }
    }

    @Test
    fun `Gedaechtnis - Ablehnung der zweiten Stufe uebersteht den Neuaufbau, mit Recht vergessen`() {
        val g = Wlananfragegedaechtnis()
        g.hintergrundMerken(Wlanablehnung.DAUERHAFT)
        assertEquals(Wlanablehnung.DAUERHAFT, g.anwenden(vordergrund).hintergrundAbgelehnt)
        assertNull("die erste Stufe bleibt unberührt", g.anwenden(vordergrund).ablehnung)
        assertNull(g.anwenden(ausMitRecht).hintergrundAbgelehnt)
        assertNull("mit Recht vergessen", g.anwenden(vordergrund).hintergrundAbgelehnt)
    }
}

/**
 * F-WLAN-Hintergrund (1.1.14): das ViewModel – einschalten ohne PIN nur mit „Immer zulassen“, ausschalten nur mit
 * frischer PIN (falsche PIN ⇒ bleibt an), Rückmeldungen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WlanHintergrundViewModelTest {
    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun zurueck() = Dispatchers.resetMain()

    private val pin = "482915"

    private fun ui() = TestOberflaeche().apply {
        nachweis.pinSetzen(pin.toCharArray(), pin.toCharArray())
        nachweis.codesErzeugen(ersetzen = false)
    }

    @Test
    fun `einschalten ohne PIN nur mit Immer zulassen, ausschalten nur mit frischer PIN`() {
        val ui = ui()
        val vm = WaechterViewModel(ui).also { it.laden() }
        vm.wlanHintergrundEinschalten()
        assertFalse(ui.hintergrundAn)
        assertEquals(R.string.w_wl_hg_fehler, vm.stand.value.meldung)
        ui.hintergrundRecht = true
        vm.wlanHintergrundEinschalten()
        assertTrue("kein PIN-Dialog fürs Einschalten", vm.fluss.dialog.value !is Dialogzustand.Pin)
        assertTrue(ui.hintergrundAn)
        assertEquals(R.string.w_wl_hg_an_ok, vm.stand.value.meldung)
        // Ausschalten lockert: PIN-Dialog; falsche PIN ⇒ bleibt an.
        vm.wlanHintergrundAusschalten()
        assertTrue(vm.fluss.dialog.value is Dialogzustand.Pin)
        "111111".forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertTrue(ui.hintergrundAn)
        vm.fluss.abbrechen()
        vm.wlanHintergrundAusschalten()
        pin.forEach(vm.fluss::ziffer)
        vm.fluss.pinBestaetigen()
        assertFalse(ui.hintergrundAn)
        assertEquals(R.string.w_wl_hg_aus_ok, vm.stand.value.meldung)
    }
}

package de.ble1st.vigil.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.navigation.VigilNavigation
import de.ble1st.vigil.ui.navigation.meldezielOeffnen
import de.ble1st.vigil.ui.waechter.WaechterDetail
import de.ble1st.vigil.ui.waechter.Wlanortlage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Der Android-Rechtedialog als Test-Doppel: antwortet sofort mit „Nicht zulassen“ (Robolectric zeigt keinen). */
private class Ablehnung : ActivityResultRegistry() {
    var anfragen = 0

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        anfragen++
        dispatchResult(
            requestCode,
            mapOf(
                Manifest.permission.ACCESS_FINE_LOCATION to false,
                Manifest.permission.ACCESS_COARSE_LOCATION to false,
            ),
        )
    }
}

/**
 * **Y-B5 (Feature-Test 12, 1.1.12):** der Hinweis „Standortrecht abgelehnt“ mit „Erneut fragen“ bzw. „Android fragt
 * nicht mehr“ übersteht den Neuaufbau der Oberfläche – mit der echten Navigation, einer echten Neuerstellung der
 * Activity (Konfigurationsänderung wie der Sprachwechsel) und danach dem erneuten Öffnen der WLAN-Seite über ein
 * Meldeziel, wie
 * der Tester es tat (`cmd locale set-app-locales …`, dann `am start … ZIEL Waechter/WLAN_SICHERHEIT`: das Meldeziel
 * ersetzt alles über der Startseite, O-4, die Seite entsteht neu). Bis 1.1.11 stand die Ablehnung nur im Zustand der
 * Karte und war danach weg. Mit erteiltem Recht verschwindet der Hinweis.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h4000dp-xhdpi")
class FeatureTestZwoelfNeuaufbauTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val ui = TestOberflaeche().apply { waechter = waechter?.copy(wlanOrt = AUS) }
    private val anfrage = Ablehnung()
    private val besitzer = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = anfrage
    }
    private var nav: NavHostController? = null

    /** Jede (neu erstellte) Activity zeigt die ganze Oberfläche – wie `MainActivity.onCreate`. */
    private val rueckruf = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(a: Activity, b: Bundle?) {
            (a as? ComponentActivity)?.setContent {
                val n = rememberNavController()
                nav = n
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides besitzer) {
                    VigilTheme(dunkel = false) { VigilNavigation(ui, nav = n) }
                }
            }
        }

        override fun onActivityStarted(a: Activity) = Unit

        override fun onActivityResumed(a: Activity) = Unit

        override fun onActivityPaused(a: Activity) = Unit

        override fun onActivityStopped(a: Activity) = Unit

        override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit

        override fun onActivityDestroyed(a: Activity) = Unit
    }

    @Before
    fun anmelden() = app.registerActivityLifecycleCallbacks(rueckruf)

    @After
    fun abmelden() = app.unregisterActivityLifecycleCallbacks(rueckruf)

    private fun vorhanden(tag: String): Boolean =
        regel.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag)).fetchSemanticsNodes()
            .isNotEmpty()

    private fun texte(): List<String> =
        regel.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }

    /** Wie `am start … ZIEL Waechter/WLAN_SICHERHEIT` (`MainActivity.onNewIntent` → `meldezielOeffnen`). */
    private fun wlanSeiteOeffnen() {
        regel.runOnIdle { checkNotNull(nav).meldezielOeffnen(WaechterDetail(Waechter.WLAN_SICHERHEIT.name)) }
        regel.waitForIdle()
    }

    /** „Switch on checking network names …“ → „Continue to Android’s request“ → Android: „Don’t allow“. */
    private fun einschaltenUndAblehnen(androidFragtNochEinmal: Boolean) {
        shadowOf(app.packageManager)
            .setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION, androidFragtNochEinmal)
        regel.onNodeWithTag("wl_ort_ein").performClick()
        regel.onNodeWithTag("wl_ort_weiter").performClick()
        regel.waitForIdle()
    }

    /** Konfigurationsänderung (Sprache, Drehen) und danach die Seite neu öffnen – beides wie im Feature-Test 12. */
    private fun neuaufbau(s: ActivityScenario<ComponentActivity>) {
        s.recreate()
        regel.waitForIdle()
        assertTrue("WLAN-Seite nach dem Neuaufbau", vorhanden("wl_ort"))
        wlanSeiteOeffnen()
    }

    @Test
    fun `Y-B5 - abgelehnt, dann Neuaufbau und erneutes Oeffnen - Hinweis und Erneut fragen bleiben`() {
        ActivityScenario.launch(ComponentActivity::class.java).use { s ->
            regel.waitForIdle()
            wlanSeiteOeffnen()
            einschaltenUndAblehnen(androidFragtNochEinmal = true)
            assertEquals(1, anfrage.anfragen)
            val hinweis = "Location permission denied – Vigil keeps checking without network names."
            assertTrue("vor dem Neuaufbau", hinweis in texte() && vorhanden("wl_ort_nochmal"))
            neuaufbau(s)
            assertTrue("nach Neuaufbau und erneutem Öffnen: ${texte()}", hinweis in texte())
            assertTrue(vorhanden("wl_ort_nochmal") && vorhanden("wl_ort_app"))
            // „Ask again“ fragt Android direkt (ohne den erklärenden Dialog).
            regel.onNodeWithTag("wl_ort_nochmal").performClick()
            regel.waitForIdle()
            assertEquals(2, anfrage.anfragen)
        }
    }

    @Test
    fun `Y-B5 - nicht mehr fragen bleibt nach Neuaufbau, Dialog oeffnet App-Einstellungen, Recht erteilt loescht`() {
        ActivityScenario.launch(ComponentActivity::class.java).use { s ->
            regel.waitForIdle()
            wlanSeiteOeffnen()
            einschaltenUndAblehnen(androidFragtNochEinmal = false)
            val dauerhaft = "Android no longer asks (“Don’t ask again”). You can only grant it in the app settings now."
            assertTrue(dauerhaft in texte() && !vorhanden("wl_ort_nochmal"))
            neuaufbau(s)
            assertTrue("nach Neuaufbau und erneutem Öffnen: ${texte()}", dauerhaft in texte())
            assertFalse(vorhanden("wl_ort_nochmal"))
            // Y-B4: der erklärende Dialog sagt nicht „Next, Android asks“, sein Knopf öffnet die App-Einstellungen.
            regel.onNodeWithTag("wl_ort_ein").performClick()
            val d = texte()
            assertTrue(d.toString(), d.any { it.startsWith("Android no longer asks (“Don’t ask again”). Grant the") })
            assertFalse(d.toString(), d.any { it.startsWith("Next, Android asks") })
            assertTrue(d.toString(), "Open app settings (location permission)" in d)
            regel.onNodeWithTag("wl_ort_weiter").performClick()
            regel.waitForIdle()
            assertEquals("keine Android-Abfrage mehr", 1, anfrage.anfragen)
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity?.action)
            // Der Nutzer erteilt das Recht in den App-Einstellungen: der Hinweis verschwindet …
            ui.waechter = ui.waechter?.copy(wlanOrt = AUS.copy(genau = true, ungefaehr = true))
            wlanSeiteOeffnen()
            assertFalse(texte().toString(), texte().any { it.startsWith("Location permission denied") })
            // … und kommt nach einem späteren Entzug nicht von selbst zurück.
            ui.waechter = ui.waechter?.copy(wlanOrt = AUS)
            wlanSeiteOeffnen()
            assertFalse(texte().toString(), texte().any { it.startsWith("Location permission denied") })
            assertFalse(texte().toString(), dauerhaft in texte())
        }
    }

    private companion object {
        val AUS = Wlanortlage(gewuenscht = false, genau = false, ungefaehr = false, standortAn = true)
    }
}

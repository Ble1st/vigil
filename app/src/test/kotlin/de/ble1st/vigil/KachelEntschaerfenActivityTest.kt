package de.ble1st.vigil

import android.Manifest
import android.app.KeyguardManager
import android.view.WindowManager
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.aenderung.Kachelart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * `KachelEntschaerfenActivity` unter Robolectric: Bei gesperrtem Gerät (Keyguard) zeigt sie nur „Erst Gerät
 * entsperren“ – keine PIN-Abfrage; ihr Fenster ist sicher (E-50); eine fremde Kachelart schließt sie sofort.
 */
@RunWith(AndroidJUnit4::class)
class KachelEntschaerfenActivityTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()

    @Before
    fun berechtigung() = shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)

    @Test
    fun `gesperrtes Geraet - nur der Hinweis, keine PIN-Abfrage, sicheres Fenster`() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        ActivityScenario.launch<KachelEntschaerfenActivity>(
            KachelEntschaerfenActivity.intent(app, Kachelart.USB_UEBERTRAGUNG),
        ).use { s ->
            regel.waitForIdle()
            regel.onNodeWithText(app.getString(de.ble1st.vigil.ui.R.string.kachel_gesperrt)).assertExists()
            regel.onNodeWithText(app.getString(de.ble1st.vigil.ui.R.string.nachweis_titel)).assertDoesNotExist()
            s.onActivity { a ->
                val flags = a.window.attributes.flags
                assertTrue("FLAG_SECURE", flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            }
        }
    }

    @Test
    fun `unbekannte Kachelart schliesst sofort`() {
        val intent = KachelEntschaerfenActivity.intent(app, Kachelart.NEUSTART)
            .putExtra(KachelEntschaerfenActivity.EXTRA_ART, "ALLES_AUS")
        ActivityScenario.launch<KachelEntschaerfenActivity>(intent).use { s ->
            assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, s.state)
        }
    }

    @Test
    fun `S-02 ein neuer Intent ersetzt die Kachelart der offenen Activity`() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        val c = Robolectric.buildActivity(
            KachelEntschaerfenActivity::class.java,
            KachelEntschaerfenActivity.intent(app, Kachelart.NEUSTART),
        ).setup()
        c.newIntent(KachelEntschaerfenActivity.intent(app, Kachelart.USB_UEBERTRAGUNG))
        assertEquals(
            Kachelart.USB_UEBERTRAGUNG.name,
            c.get().intent.getStringExtra(KachelEntschaerfenActivity.EXTRA_ART),
        )
    }
}

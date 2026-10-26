package de.ble1st.vigil

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.kern.ereignis.Meldeziel
import de.ble1st.vigil.laufzeit.Appstart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * **P-B1 (Feature-Test 6, 1.1.6), Manifest und Intents:** genau eine `MainActivity` – `singleTask` in der Affinität des
 * Pakets, die einzige Launcher-Activity; Mitteilungen, Kacheln und der Launcher sprechen sie mit **einer** Intent-Form
 * an ([Appstart]: `ACTION_MAIN` + `CATEGORY_LAUNCHER` + Komponente, ohne Paket). Bis 1.1.5 Standard-Startmodus und der
 * Mitteilungs-Intent mit Paket – nach einer angetippten Mitteilung stapelte jeder Launcher-Start eine Instanz mehr.
 */
@RunWith(AndroidJUnit4::class)
class FeatureTestSechsManifestTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val haupt = ComponentName(app, MainActivity::class.java)

    /** So startet der Launcher (Launcher3: `Intent.makeMainActivity` mit eigenen Flags). */
    private fun launcher() = Intent.makeMainActivity(haupt)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    @Test
    fun `MainActivity - singleTask in der Paket-Affinitaet, in Zuletzt verwendet, einzige Launcher-Activity`() {
        val info = app.packageManager.getActivityInfo(haupt, 0)
        assertEquals("launchMode", ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode)
        assertEquals("taskAffinity", app.packageName, info.taskAffinity)
        assertEquals("nicht aus „Zuletzt verwendet“", 0, info.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS)
        assertTrue(info.exported)
        val start = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.packageName)
        val eintraege = app.packageManager.queryIntentActivities(start, 0).map { it.activityInfo.name }
        assertEquals(listOf(MainActivity::class.java.name), eintraege)
        assertEquals(haupt, Appstart.hauptActivity(app))
        // Kiosk und Entschärfen bleiben eigene Tasks (singleTask, leere Affinität – S-04).
        listOf(KioskActivity::class.java, KachelEntschaerfenActivity::class.java).forEach { c ->
            val k = app.packageManager.getActivityInfo(ComponentName(app, c), 0)
            assertEquals(c.simpleName, ActivityInfo.LAUNCH_SINGLE_TASK, k.launchMode)
            assertNotEquals(c.simpleName, app.packageName, k.taskAffinity)
        }
    }

    @Test
    fun `eine Intent-Form - Mitteilung, Kachel Leihnutzer und Launcher stimmen ueberein, ohne Paket`() {
        val mitteilung = Appstart.intent(app, Meldeziel.MELDUNGEN)
        val leihnutzer = checkNotNull(app.kacheln.leihnutzer())
        val eigen = MainActivity.intent(app, Meldeziel.EXPORT)
        listOf(mitteilung, leihnutzer, eigen, Appstart.intent(app)).forEach { i ->
            assertTrue("$i", i.filterEquals(launcher()))
            assertNull("kein Paket: $i", i.`package`)
            assertEquals(haupt, i.component)
            assertEquals(Appstart.FLAGS, i.flags)
        }
        assertEquals(Meldeziel.MELDUNGEN, mitteilung.getStringExtra(Meldeziel.EXTRA))
        assertEquals(Meldeziel.LEIHNUTZER, leihnutzer.getStringExtra(Meldeziel.EXTRA))
        assertFalse(Appstart.intent(app).hasExtra(Meldeziel.EXTRA))
        // Die Ursache bis 1.1.5: der Intent aus getLaunchIntentForPackage trägt das Paket – für Android ein anderer
        // Intent als der des Launchers (Task.isSameIntentFilter).
        val alt = checkNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
        assertEquals(app.packageName, alt.`package`)
        assertFalse(alt.filterEquals(launcher()))
    }
}

/**
 * **P-B1 (Feature-Test 6, 1.1.6), die eine Instanz:** ein Meldeziel kommt über `onNewIntent` in der bestehenden
 * `MainActivity` an und navigiert dort (O-4: „Startseite → Ziel“), ein Launcher-Start ohne Ziel lässt die offene Seite
 * stehen, ein fremder Start (`am start … ZIEL`, ohne `ACTION_MAIN`) ebenso über `onNewIntent`. Ein Zurück führt zur
 * Startseite, danach hat die Navigation nichts mehr zurückzunehmen – das nächste Zurück verlässt die App.
 */
@RunWith(AndroidJUnit4::class)
class FeatureTestSechsNavigationTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val haupt = ComponentName(app, MainActivity::class.java)

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        // Mit Device Owner zeigt die Startseite „Vigil“ (ohne: „Nicht verwaltet“ – ebenfalls die Startseite).
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        shadowOf(dpm).setDeviceOwner(AndroidDpmZugriff.admin(app))
    }

    /** Strang (Lagen der Seiten), Hauptfaden und Compose abwarten. */
    private fun ruhe() {
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen { fertig.countDown() }
        assertTrue("Strang hängt", fertig.await(30, TimeUnit.SECONDS))
        shadowOf(Looper.getMainLooper()).idle()
        regel.waitForIdle()
    }

    /** Überschrift der sichtbaren Seite: die erste Überschrift im Baum (Kopfzeile von `VigilSeite`, vor dem Inhalt). */
    private fun seite(): String = regel.onAllNodes(isHeading()).fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.Text].joinToString("") }
        .first()

    @Test
    fun `Meldeziel ueber onNewIntent in derselben Instanz, Startseite darunter, ein Zurueck zur Startseite`() {
        val c = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(app)).setup()
        ruhe()
        val a = c.get()
        val start = app.getString(de.ble1st.vigil.ui.R.string.seite_start)
        assertEquals(start, seite())
        // Mitteilung angetippt (Launcher-Form mit Ziel).
        c.newIntent(Appstart.intent(app, Meldeziel.MELDUNGEN))
        ruhe()
        assertSame(a, c.get())
        assertEquals(app.getString(de.ble1st.vigil.ui.R.string.seite_meldungen), seite())
        // Launcher-Start ohne Ziel: die offene Seite bleibt.
        c.newIntent(MainActivity.intent(app))
        ruhe()
        assertEquals(app.getString(de.ble1st.vigil.ui.R.string.seite_meldungen), seite())
        // Fremder Start wie `am start -f 0x34000000 -n …/.MainActivity --es …ZIEL Export` (ohne ACTION_MAIN).
        val fremd = Intent().setComponent(haupt).putExtra(Meldeziel.EXTRA, Meldeziel.EXPORT).addFlags(Appstart.FLAGS)
        c.newIntent(fremd)
        ruhe()
        assertEquals(app.getString(de.ble1st.vigil.ui.R.string.seite_export), seite())
        // Ein Zurück: die Startseite (O-4); danach hält die Navigation kein Zurück mehr – das nächste verlässt die App.
        a.onBackPressedDispatcher.onBackPressed()
        ruhe()
        assertEquals(start, seite())
        assertFalse("Navigation hält noch ein Zurück", a.onBackPressedDispatcher.hasEnabledCallbacks())
        assertFalse(a.isFinishing)
    }
}

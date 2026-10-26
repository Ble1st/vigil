package de.ble1st.vigil

import android.Manifest
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.os.Looper
import android.view.WindowManager
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.geraet.AndroidDpmZugriff
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.modell.KioskStrenge
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * M6 Dl. 1: `KioskActivity` unter Robolectric – heftet nur bei aktivem Kiosk **und** erlaubtem Lock Task an; ohne
 * aktiven Kiosk schließt sie sich; ein Austritt ohne Nachweis (`onLockTaskModeExiting` ⇒ `Kioskbetrieb.austritt`)
 * startet sie sofort wieder, die dann neu anheftet. Der Notruf-Knopf ist sichtbar, das Fenster sicher.
 */
@RunWith(AndroidJUnit4::class)
class KioskActivityTest {
    @get:Rule
    val regel = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val am get() = app.getSystemService(ActivityManager::class.java)

    @Before
    fun vorbereiten() {
        shadowOf(app).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        strangLeer()
    }

    @After
    fun aufraeumen() {
        app.dienste.daten.kiosk.schreiben(Kioskstand())
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
    }

    private fun strangLeer() {
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen { fertig.countDown() }
        assertTrue("Strang hängt", fertig.await(30, TimeUnit.SECONDS))
        // V-B1 (1.1.9): die Fläche liest auf dem Kiosk-Lesefaden – auch ihn leer laufen lassen.
        lesefadenLeer()
    }

    /**
     * `onResume` liest den Zustand auf dem Kiosk-Lesefaden (V-B1, 1.1.9; bis 1.1.8 auf dem Strang) und entscheidet
     * danach auf dem Hauptfaden: Strang, Lesefaden und Hauptfaden abwarten.
     */
    private fun entscheidungAbwarten() {
        strangLeer()
        shadowOf(Looper.getMainLooper()).idle()
        regel.waitForIdle()
    }

    private fun lockTaskErlauben() {
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        val admin = AndroidDpmZugriff.admin(app)
        shadowOf(dpm).setDeviceOwner(admin)
        dpm.setLockTaskPackages(admin, arrayOf(app.packageName))
    }

    private fun aktiv() = app.dienste.daten.kiosk.schreiben(Kioskstand(aktiv = true, strenge = KioskStrenge.STRENG))

    @Test
    fun `aktiver Kiosk und Lock Task erlaubt - startLockTask, Notruf sichtbar, sicheres Fenster`() {
        aktiv()
        lockTaskErlauben()
        ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use { s ->
            entscheidungAbwarten()
            assertEquals(ActivityManager.LOCK_TASK_MODE_LOCKED, am.lockTaskModeState)
            regel.onNodeWithTag("kf_notruf").assertExists()
            regel.onNodeWithTag("kf_beenden").assertExists()
            s.onActivity { a ->
                assertTrue("FLAG_SECURE", a.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            }
        }
    }

    @Test
    fun `Lock Task nicht erlaubt - kein Anheften (kein normales Bildschirm-Anheften)`() {
        aktiv()
        ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use {
            entscheidungAbwarten()
            assertEquals(ActivityManager.LOCK_TASK_MODE_NONE, am.lockTaskModeState)
        }
    }

    @Test
    fun `Kiosk aus - die Activity schliesst sich ohne Anheften`() {
        lockTaskErlauben()
        ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use { s ->
            entscheidungAbwarten()
            // Robolectric führt finish() aus onResume nicht bis DESTROYED – es reicht „schließt sich“.
            if (s.state != Lifecycle.State.DESTROYED) s.onActivity { a -> assertTrue("finish()", a.isFinishing) }
            assertEquals(ActivityManager.LOCK_TASK_MODE_NONE, am.lockTaskModeState)
        }
    }

    @Test
    fun `Austritt ohne Nachweis - Kiosk-Bildschirm sofort wieder, der neu anheftet`() {
        aktiv()
        lockTaskErlauben()
        val ergebnis = app.dienste.kiosk.austritt()
        assertEquals("wieder angeheftet", ergebnis)
        val gestartet = shadowOf(app).nextStartedActivity
        assertEquals(KioskActivity::class.java.name, gestartet.component?.className)
        ActivityScenario.launch<KioskActivity>(gestartet).use {
            entscheidungAbwarten()
            assertEquals(ActivityManager.LOCK_TASK_MODE_LOCKED, am.lockTaskModeState)
        }
    }

    @Test
    fun `Austritt bei Kiosk aus - nichts`() {
        assertEquals("Kiosk regulär beendet", app.dienste.kiosk.austritt())
    }

    /**
     * **V-B1 (Emulator-Feature-Test 9, 1.1.9) – umgekehrt.** Bis 1.1.8 stand hier „solange der Strang hängt, wird nicht
     * angeheftet“ als Erwartung: genau das war V-B1 (nach einem Neustart hing der Strang 9…25 s an der Start-Arbeit,
     * die Fläche war sichtbar, der Lock Task `NONE`). Jetzt: auch bei blockiertem Strang liest die Fläche auf dem
     * Kiosk-Lesefaden (nicht auf dem Hauptfaden, nicht auf dem Strang) und heftet an; der Hauptfaden hält nie an.
     */
    @Test
    fun `onResume liest den Kiosk-Zustand weder auf dem Hauptfaden noch auf dem Strang`() {
        aktiv()
        lockTaskErlauben()
        // Strang blockieren (wie die Start-Arbeit nach einem Neustart): die Fläche heftet trotzdem an.
        val frei = CountDownLatch(1)
        app.dienste.strang.einreihen { frei.await(30, TimeUnit.SECONDS) }
        try {
            ActivityScenario.launch<KioskActivity>(KioskActivity.intent(app)).use { s ->
                lesefadenLeer()
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals("angeheftet, obwohl der Strang hängt", 1L, frei.count)
                assertEquals(ActivityManager.LOCK_TASK_MODE_LOCKED, am.lockTaskModeState)
                s.onActivity { a -> assertTrue("läuft weiter", !a.isFinishing) }
                frei.countDown()
                entscheidungAbwarten()
                assertEquals(ActivityManager.LOCK_TASK_MODE_LOCKED, am.lockTaskModeState)
            }
        } finally {
            frei.countDown()
        }
    }

    @Test
    fun `Kioskanheftung - nur aktiv und erlaubt`() {
        var angeheftet = 0
        fun a(aktiv: Boolean?, erlaubt: Boolean, imLock: Boolean) =
            Kioskanheftung({ erlaubt }, { imLock }) { angeheftet++ }.fortsetzen(aktiv)
        assertEquals(Anheftung.BEENDEN, a(false, true, false))
        assertEquals(Anheftung.BEENDEN, a(false, true, true))
        assertEquals(Anheftung.SCHON, a(true, true, true))
        assertEquals(Anheftung.NICHT_ERLAUBT, a(true, false, false))
        assertEquals(0, angeheftet)
        assertEquals(Anheftung.ANGEHEFTET, a(true, true, false))
        assertEquals(1, angeheftet)
    }

    @Test
    fun `K-02 unlesbarer Zustand beendet nie - halten, anheften oder offen lassen`() {
        var angeheftet = 0
        fun a(erlaubt: Boolean, imLock: Boolean) =
            Kioskanheftung({ erlaubt }, { imLock }) { angeheftet++ }.fortsetzen(null)
        // Schon im Lock Task: nichts tun – insbesondere kein finish() (das beendete den Lock Task).
        assertEquals(Anheftung.SCHON, a(erlaubt = true, imLock = true))
        assertEquals(Anheftung.SCHON, a(erlaubt = false, imLock = true))
        assertEquals(0, angeheftet)
        // Freigabeliste steht, aber nicht angeheftet: fail-closed anheften.
        assertEquals(Anheftung.ANGEHEFTET, a(erlaubt = true, imLock = false))
        assertEquals(1, angeheftet)
        // Kein Lock Task möglich: Fläche bleibt offen (Ausfall wird gemeldet), nie BEENDEN.
        assertEquals(Anheftung.UNLESBAR, a(erlaubt = false, imLock = false))
        assertEquals(1, angeheftet)
        listOf(true, false).forEach { e ->
            listOf(true, false).forEach { l ->
                assertTrue("erlaubt=$e imLock=$l", a(e, l) != Anheftung.BEENDEN)
            }
        }
    }

    @Test
    fun `K-03 Kiosk aus und kein Alias - nichts aufzuraeumen`() {
        assertEquals(false, app.dienste.kiosk.startbildschirmAufraeumen())
    }
}

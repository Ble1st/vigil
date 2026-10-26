package de.ble1st.vigil.geraet

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.modell.KioskStrenge
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** E-90: der Sperrbildschirm (und mit ihm die Notruf-Taste) bleibt in jeder Kiosk-Strenge erhalten. */
class LockTaskTest {
    @Test
    fun `E-90 jede Strenge enthaelt KEYGUARD`() {
        KioskStrenge.entries.forEach { s ->
            val m = LockTask.merkmale(s)
            assertTrue("$s ohne KEYGUARD: $m", m and DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD != 0)
        }
        assertEquals(DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD, LockTask.merkmale(KioskStrenge.STRENG))
    }
}

/** K-05: Vigil-Benachrichtigungen dürfen im Lock Task keine App-Oberfläche in den Task holen. */
class LockTaskK05Test {
    private val block = DevicePolicyManager.LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK
    private val benachrichtigungen = DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS

    @Test
    fun `K-05 jede Strenge mit Benachrichtigungen blockt Activity-Starts im Task, STRENG hat beides nicht`() {
        KioskStrenge.entries.forEach { s ->
            val m = LockTask.merkmale(s)
            val mitBenachrichtigung = m and benachrichtigungen != 0
            assertEquals("$s: Merkmale $m", mitBenachrichtigung, m and block != 0)
        }
        assertEquals(0, LockTask.merkmale(KioskStrenge.STRENG) and benachrichtigungen)
        assertTrue(LockTask.merkmale(KioskStrenge.STANDARD) and block != 0)
        assertTrue(LockTask.merkmale(KioskStrenge.SCHNELL) and block != 0)
    }

    @Test
    fun `K-05 HOME bleibt bei Benachrichtigungen und Uebersicht gesetzt (sonst IllegalArgumentException)`() {
        KioskStrenge.entries.forEach { s ->
            val m = LockTask.merkmale(s)
            if (m and benachrichtigungen != 0) {
                assertTrue("$s ohne HOME", m and DevicePolicyManager.LOCK_TASK_FEATURE_HOME != 0)
            }
        }
    }
}

/**
 * Die echte Hülle unter Robolectric, **ohne Device Owner** (fail-closed): nichts wird freigegeben oder gesetzt, nie
 * eine Ausnahme nach außen. Der Erfolgsweg (Freigabe, Merkmale, Rücklesen) braucht einen Device Owner und bleibt
 * dem Emulatortest überlassen.
 */
@RunWith(AndroidJUnit4::class)
class LockTaskOhneDeviceOwnerTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val lockTask = LockTask(app)

    @Test
    fun `vorbereiten ohne Device Owner scheitert mit Grund, ohne zu werfen`() {
        assertFalse(lockTask.deviceOwner())
        val r = lockTask.vorbereiten(KioskStrenge.STRENG)
        assertTrue(r.isFailure)
        assertTrue(r.exceptionOrNull()?.message.orEmpty().contains("Device Owner"))
    }

    @Test
    fun `Startbildschirm ein und aus liefern ein Ergebnis statt einer Ausnahme, lage ist lesbar`() {
        // Ob der Alias unter Robolectric existiert, ist hier egal – verlangt ist: nie eine Ausnahme nach außen.
        lockTask.startbildschirm(true)
        lockTask.startbildschirm(false)
        lockTask.freigeben()
        lockTask.lage()
        LockTask.erlaubt(app)
    }
}

/**
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7):** `sperreLoesen` lässt die Fläche lösen und wartet (auf dem Strang) auf
 * `LOCK_TASK_MODE_NONE`; der nachgebildete Zustand wechselt hier verzögert in einem anderen Faden. Auf dem Hauptfaden
 * wird nie gewartet (dort löst die Fläche).
 */
@RunWith(AndroidJUnit4::class)
class LockTaskSperreTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val am get() = app.getSystemService(ActivityManager::class.java)

    @After
    fun aufraeumen() = shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)

    /** [f] auf einem eigenen Faden (wie der Strang) ausführen. */
    private fun imStrang(f: () -> Result<Unit>): Result<Unit> {
        var r: Result<Unit>? = null
        val t = Thread { r = f() }
        t.start()
        t.join(10_000)
        return checkNotNull(r)
    }

    @Test
    fun `schon frei - Erfolg ohne Anforderung`() {
        var angefordert = 0
        val l = LockTask(app, flaecheLoesen = { angefordert++ > -1 })
        assertTrue(imStrang(l::sperreLoesen).isSuccess)
        assertTrue(imStrang(l::sperreFrei).isSuccess)
        assertEquals(0, angefordert)
    }

    @Test
    fun `gesperrt - die Flaeche loest, NONE kommt verzoegert, erst dann Erfolg`() {
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
        var angefordert = 0
        val l = LockTask(app, flaecheLoesen = {
            angefordert++
            Thread {
                Thread.sleep(300)
                shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
            }.start()
            true
        })
        val vorher = System.nanoTime()
        assertTrue(imStrang(l::sperreLoesen).isSuccess)
        assertTrue("gewartet", System.nanoTime() - vorher >= 250_000_000L)
        assertEquals(1, angefordert)
    }

    @Test
    fun `gesperrt ohne Flaeche - sofort Fehler, auf dem Hauptfaden nie warten`() {
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_LOCKED)
        val ohne = LockTask(app)
        val r = imStrang(ohne::sperreLoesen)
        assertTrue(r.exceptionOrNull()?.message.orEmpty().contains("keine Kiosk-Fläche"))
        // Robolectric-Testfaden = Hauptfaden: kein Warten, kein Hängen – nur ein schon freier Zustand zählt.
        val mit = LockTask(app, flaecheLoesen = { true })
        assertFalse(mit.sperreLoesen().isSuccess)
        assertFalse(mit.sperreFrei().isSuccess)
        shadowOf(am).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_NONE)
        assertTrue(mit.sperreLoesen().isSuccess)
    }
}

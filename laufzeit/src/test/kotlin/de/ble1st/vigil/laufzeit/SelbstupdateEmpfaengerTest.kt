package de.ble1st.vigil.laufzeit

import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.laufzeit.update.SelbstupdateEmpfaenger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Ergebnis-Empfänger des Selbstupdates (#63, M7) **reiht nur ein**: kehrt sofort zurück, die Laufzeit entsteht erst auf
 * dem Strang; `STATUS_PENDING_USER_ACTION` verwirft die Session (nie ein Bestätigungsdialog).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = LangsamerWirt::class)
class SelbstupdateEmpfaengerTest {
    private val app = ApplicationProvider.getApplicationContext<LangsamerWirt>()

    private fun ergebnis(status: Int, session: Int) = Intent(app, SelbstupdateEmpfaenger::class.java)
        .putExtra(PackageInstaller.EXTRA_STATUS, status)
        .putExtra(PackageInstaller.EXTRA_SESSION_ID, session)

    @Test
    fun `Empfaenger kehrt unter 100 ms zurueck, Arbeit auf dem Strang`() {
        val beginn = System.nanoTime()
        SelbstupdateEmpfaenger().onReceive(app, ergebnis(PackageInstaller.STATUS_SUCCESS, 3))
        val ms = (System.nanoTime() - beginn) / 1_000_000L
        assertTrue("onReceive dauerte $ms ms", ms < 100)
        val fertig = CountDownLatch(1)
        app.strang.einreihen { fertig.countDown() }
        assertTrue(fertig.await(10, TimeUnit.SECONDS))
        assertEquals(false, app.aufHauptfaden)
    }

    @Test
    fun `Nutzeraktion verlangt - Session verworfen statt Dialog`() {
        val pi = app.packageManager.packageInstaller
        val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        assertEquals(1, pi.mySessions.size)
        SelbstupdateEmpfaenger().onReceive(app, ergebnis(PackageInstaller.STATUS_PENDING_USER_ACTION, id))
        // Befund 9: das Verwerfen läuft auf dem Strang (nicht mehr synchron im Empfänger) – dort abwarten.
        val fertig = CountDownLatch(1)
        app.strang.einreihen { fertig.countDown() }
        assertTrue(fertig.await(10, TimeUnit.SECONDS))
        assertEquals(0, pi.mySessions.size)
    }
}

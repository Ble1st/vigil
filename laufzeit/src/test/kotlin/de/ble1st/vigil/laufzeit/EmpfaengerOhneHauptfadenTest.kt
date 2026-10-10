package de.ble1st.vigil.laufzeit

import android.app.Application
import android.app.admin.DeviceAdminReceiver
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.anker.VigilAdminEmpfaenger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Eine Application, deren Laufzeit teuer ist (wie die echten Dienste) und die mitschreibt, wo sie gebaut wurde. */
class LangsamerWirt : Application(), LaufzeitWirt {
    override val strang: VigilStrang = VigilStrang()

    @Volatile
    var aufHauptfaden: Boolean? = null

    override val laufzeit: Laufzeit by lazy {
        aufHauptfaden = Looper.myLooper() == Looper.getMainLooper()
        Thread.sleep(BAU_MS)
        Laufzeit(strang, Verteiler({ it() }) { }) { error("nicht gebraucht") }
    }

    companion object {
        const val BAU_MS = 300L
    }
}

/** Empfänger stehen nicht im Weg (M5-Gesamttest Befund 2, M6-D1 Befund 3/2). */
@RunWith(AndroidJUnit4::class)
@Config(application = LangsamerWirt::class)
class EmpfaengerOhneHauptfadenTest {
    private val app = ApplicationProvider.getApplicationContext<LangsamerWirt>()

    private class Empfaenger : VigilAdminEmpfaenger()

    @Test
    fun `Device-Admin-Empfaenger kehrt unter 100 ms zurueck, Laufzeit entsteht auf dem Strang, ohne WorkManager`() {
        val beginn = System.nanoTime()
        Empfaenger().onReceive(app, Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED))
        val ms = (System.nanoTime() - beginn) / 1_000_000L
        assertTrue("onReceive dauerte $ms ms", ms < 100)
        assertFalse("WorkManager beim Empfänger-Aufruf initialisiert", WorkManager.isInitialized())
        val fertig = CountDownLatch(1)
        app.strang.einreihen { fertig.countDown() }
        assertTrue(fertig.await(10, TimeUnit.SECONDS))
        assertEquals(false, app.aufHauptfaden)
        assertEquals(1L, app.laufzeit.verteiler.signalzaehler()[Signal.ADMIN_AKTIV])
    }

    @Test
    fun `Wachhund - Neubindung ohne Prozessneustart zaehlt nicht`() {
        Prozessmarke.zuruecksetzen()
        assertTrue("erste Bindung im Prozess", Prozessmarke.ersteBindung())
        assertFalse("Neubindung (Kiosk-Start/-Ende, gleiche PID)", Prozessmarke.ersteBindung())
        assertFalse(Prozessmarke.ersteBindung())
    }
}

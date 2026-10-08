package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import de.ble1st.vigil.kern.modell.KioskStrenge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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

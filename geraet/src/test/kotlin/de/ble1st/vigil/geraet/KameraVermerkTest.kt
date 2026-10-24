package de.ble1st.vigil.geraet

import android.app.Application
import android.app.admin.DevicePolicyManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * N-1 (Emulatortest Runde 3): Vor `setCameraDisabled` vermerkt der Gerätezugriff **beide** Kennungen der Kamera –
 * `cameraDisabled` und `userRestriction_no_camera` (so meldet API 35 den Rückruf eines Device Owners). Sonst schrieb
 * jede Rücknahme der Diebstahl-Sperre eine Zustandszeile für die Kamera.
 */
@RunWith(AndroidJUnit4::class)
class KameraVermerkTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `Kamera setzen vermerkt cameraDisabled und userRestriction_no_camera vor dem Aufruf`() {
        val admin = AndroidDpmZugriff.admin(app)
        val schatten = shadowOf(app.getSystemService(DevicePolicyManager::class.java))
        schatten.setActiveAdmin(admin)
        schatten.setDeviceOwner(admin)
        val vermerkt = mutableListOf<String>()
        val z = AndroidDpmZugriff(app) { vermerkt += it }

        z.kameraAusSetzen(true)

        assertEquals(listOf("cameraDisabled", "userRestriction_no_camera"), vermerkt)
        assertTrue(z.kameraAus())
    }

    @Test
    fun `Nutzer-Restriktion vermerkt genau userRestriction_schluessel`() {
        val admin = AndroidDpmZugriff.admin(app)
        val schatten = shadowOf(app.getSystemService(DevicePolicyManager::class.java))
        schatten.setActiveAdmin(admin)
        schatten.setDeviceOwner(admin)
        val vermerkt = mutableListOf<String>()
        val z = AndroidDpmZugriff(app) { vermerkt += it }

        z.restriktionSetzen("no_config_wifi", true)

        assertEquals(listOf("userRestriction_no_config_wifi"), vermerkt)
    }

    @Test
    fun `B-6 Kiosk aus vermerkt lockTask und persistentPreferredActivity vor dem Aufruf`() {
        val admin = AndroidDpmZugriff.admin(app)
        val schatten = shadowOf(app.getSystemService(DevicePolicyManager::class.java))
        schatten.setActiveAdmin(admin)
        schatten.setDeviceOwner(admin)
        val vermerkt = mutableListOf<String>()
        val l = LockTask(app) { vermerkt += it }

        l.freigeben()
        l.startbildschirm(false)

        assertEquals(listOf("lockTask", "persistentPreferredActivity"), vermerkt)
    }
}

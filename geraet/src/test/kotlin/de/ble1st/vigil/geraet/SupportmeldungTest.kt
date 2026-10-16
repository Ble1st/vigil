package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** N1: kurze Meldung höchstens 200 Zeichen. */
class SupportmeldungBegrenzenTest {
    @Test
    fun `kurzer Text bleibt, langer wird an der Wortgrenze auf 200 Zeichen gekuerzt`() {
        assertEquals("Gesperrt durch Vigil.", Supportmeldung.begrenzen("  Gesperrt durch Vigil. "))
        val lang = "Wort ".repeat(60)
        val k = Supportmeldung.begrenzen(lang)
        assertTrue("Länge ${k.length}", k.length <= Supportmeldung.MAX_KURZ)
        assertTrue(k.endsWith("Wort…"))
        val ohneLeerzeichen = Supportmeldung.begrenzen("x".repeat(300))
        assertEquals(Supportmeldung.MAX_KURZ, ohneLeerzeichen.length)
    }
}

/** N1 unter Robolectric: mit aktivem Admin angebracht und rückgelesen, ohne Admin abgelehnt (nie eine Ausnahme). */
@RunWith(AndroidJUnit4::class)
class SupportmeldungAndroidTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)

    @Test
    fun `mit aktivem Admin angebracht und rueckgelesen`() {
        shadowOf(dpm).setActiveAdmin(AndroidDpmZugriff.admin(app))
        val r = AndroidSupportmeldung(app).anbringen("Gesperrt durch Vigil.", "Lang.")
        assertTrue(r.text(), r.angebracht)
        assertEquals(true, r.bestaetigt)
        assertEquals("Gesperrt durch Vigil.", dpm.getShortSupportMessage(AndroidDpmZugriff.admin(app)).toString())
        assertEquals("Lang.", dpm.getLongSupportMessage(AndroidDpmZugriff.admin(app)).toString())
    }

    @Test
    fun `ohne Admin nicht angebracht, mit Grund`() {
        val r = AndroidSupportmeldung(app).anbringen("Gesperrt durch Vigil.", "Lang.")
        assertFalse(r.angebracht)
        assertEquals("SecurityException", r.grund)
    }
}

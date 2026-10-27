package de.ble1st.vigil

import android.Manifest
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114):** der echte `Wlanortdienst` hinter der
 * `Bedienung` unter Robolectric – die zweite Stufe lässt sich nur mit „Netznamen prüfen“, genauem Recht und vom
 * Nutzer erteiltem „Immer zulassen“ einschalten (Vigil gewährt sich nichts), ausschalten nur mit frischer PIN; das
 * Ausschalten von „Netznamen prüfen“ schaltet sie mit aus; die Namens-Schranke hält „nur im Vordergrund“, auch wenn
 * das Recht noch erteilt ist. (Die Sicherheitszeilen schreibt Robolectric ohne Keystore nicht – ihre Texte prüfen
 * `WlanHintergrundAblaufTest` und der Emulatortest.)
 */
@RunWith(AndroidJUnit4::class)
class WlanHintergrundDienstTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val d get() = app.dienste
    private val b get() = d.bedienung

    private fun <T> aufStrang(aktion: () -> T): T {
        var ergebnis: Result<T>? = null
        val fertig = CountDownLatch(1)
        d.strang.einreihen {
            ergebnis = runCatching(aktion)
            fertig.countDown()
        }
        assertTrue("Strang hängt", fertig.await(30, TimeUnit.SECONDS))
        return checkNotNull(ergebnis).getOrThrow()
    }

    private fun erteilen(vararg rechte: String) = shadowOf(app).grantPermissions(*rechte)

    @Test
    fun `einschalten nur mit Netznamen pruefen und vom Nutzer erteiltem Immer zulassen, ohne PIN`() {
        assertFalse("ohne „Netznamen prüfen“", runBlocking { b.wlanHintergrundEinschalten() })
        erteilen(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(runBlocking { b.wlanNetznamenEinschalten() })
        assertFalse("ohne „Immer zulassen“", runBlocking { b.wlanHintergrundEinschalten() })
        assertFalse(d.daten.werte.lesen().wlanHintergrund)
        // Vigil gewährt sich das Recht nie selbst – auch nicht durch den Versuch einzuschalten.
        assertNotEquals(
            PackageManager.PERMISSION_GRANTED,
            app.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
        )
        erteilen(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertTrue(runBlocking { b.wlanHintergrundEinschalten() })
        assertTrue(d.daten.werte.lesen().wlanHintergrund)
        assertTrue(runBlocking { b.wlanHintergrundEinschalten() }) // schon an: nur neu anmelden
        val lage = checkNotNull(runBlocking { b.waechterlage() }?.wlanOrt)
        assertTrue(lage.hintergrundGewuenscht && lage.hintergrundRecht)
        assertTrue("Immer zulassen + Stufe an: Namen auch im Hintergrund", Wlanortdienst(app, d).namenNutzbar())
    }

    @Test
    fun `ausschalten nur mit frischer PIN, danach Namen nur im Vordergrund trotz erteiltem Recht`() {
        erteilen(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        )
        assertTrue(runBlocking { b.wlanNetznamenEinschalten() })
        assertTrue(runBlocking { b.wlanHintergrundEinschalten() })
        // Ohne gültige PIN (hier ist keine gesetzt) bleibt die Stufe an.
        val a = runBlocking { b.wlanHintergrundAusMitPin("482915".toCharArray()) }
        assertNotEquals(Pinantwort.Bestanden, a)
        assertTrue(d.daten.werte.lesen().wlanHintergrund)
        // Der Schritt selbst (wie nach bestandener PIN): aus, eine Zeile, Namen nur noch im Vordergrund.
        aufStrang { Wlanortdienst(app, d).hintergrundAusschalten() }
        assertFalse(d.daten.werte.lesen().wlanHintergrund)
        assertTrue(d.daten.werte.lesen().wlanNetznamen)
        val recht = app.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertTrue("noch erteilt", recht == PackageManager.PERMISSION_GRANTED)
        assertFalse("keine Vigil-Seite sichtbar: Namen nicht nutzen", Wlanortdienst(app, d).namenNutzbar())
    }

    @Test
    fun `Netznamen pruefen ausschalten schaltet die zweite Stufe mit aus`() {
        erteilen(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        )
        assertTrue(runBlocking { b.wlanNetznamenEinschalten() })
        assertTrue(runBlocking { b.wlanHintergrundEinschalten() })
        aufStrang { Wlanortdienst(app, d).ausschalten() }
        val w = d.daten.werte.lesen()
        assertFalse(w.wlanNetznamen)
        assertFalse(w.wlanHintergrund)
        // Ohne „Immer zulassen“ entscheidet wieder Android allein (wie 1.1.13).
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertTrue(Wlanortdienst(app, d).namenNutzbar())
    }
}

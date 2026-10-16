package de.ble1st.vigil.waechter

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** N20 „Gerät prüfen“ und MTE-Anzeige: Leser gegen Robolectric-Settings, MTE-Bewertung rein. */
@RunWith(AndroidJUnit4::class)
class GeraetepruefungTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val cr = app.contentResolver

    @Test
    fun `Passwoerter anzeigen - nie gesetzt gilt wie im System als an`() {
        assertEquals(true, GeraetepruefungLeser(app).lesen().passwoerterSichtbar)
    }

    @Test
    fun `Befunde folgen den Einstellungen`() {
        Settings.System.putInt(cr, Settings.System.TEXT_SHOW_PASSWORD, 0)
        Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
        Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 0)
        assertEquals(Geraetebefunde(false, true, false), GeraetepruefungLeser(app).lesen())
        Settings.System.putInt(cr, Settings.System.TEXT_SHOW_PASSWORD, 1)
        Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
        Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 1)
        assertEquals(Geraetebefunde(true, false, true), GeraetepruefungLeser(app).lesen())
    }

    @Test
    fun `MTE - Richtlinie vor CPU, CPU-Merkmal mte, sonst nicht unterstuetzt oder nicht lesbar`() {
        val arm = listOf("arm64-v8a")
        val mitMte = "processor\t: 0\nFeatures\t: fp asimd aes mte mte3 bti\nCPU part\t: 0xd41\n"
        val ohneMte = "processor\t: 0\nFeatures\t: fp asimd evtstrm aes pmull sha1 sha2 crc32 atomics\n"
        assertEquals(Mtestand.ERZWUNGEN, MteLeser.bewerten(true, mitMte, arm))
        assertEquals(Mtestand.UNTERSTUETZT, MteLeser.bewerten(false, mitMte, arm))
        assertEquals(Mtestand.UNTERSTUETZT, MteLeser.bewerten(null, mitMte, arm))
        assertEquals(Mtestand.NICHT_UNTERSTUETZT, MteLeser.bewerten(false, ohneMte, arm))
        // „mte“ nur als Wortteil zählt nicht.
        assertEquals(Mtestand.NICHT_UNTERSTUETZT, MteLeser.bewerten(null, "Features : fp mtextra", arm))
        assertEquals(Mtestand.NICHT_UNTERSTUETZT, MteLeser.bewerten(null, null, listOf("x86_64")))
        assertEquals(Mtestand.UNLESBAR, MteLeser.bewerten(null, null, arm))
        assertEquals(Mtestand.UNLESBAR, MteLeser.bewerten(null, "processor : 0\n", arm))
    }

    @Test
    fun `MTE-Leser - eingespeiste Quellen, Ausnahmen werden nicht lesbar`() {
        val l = MteLeser(richtlinie = { null }, cpuinfo = { "Features : fp asimd" }, abis = { listOf("arm64-v8a") })
        assertEquals(Mtestand.NICHT_UNTERSTUETZT, l.lesen())
        // Robolectric: der echte Leser stürzt nie ab, er liefert einen der vier Stände.
        MteLeser().lesen()
    }
}

package de.ble1st.vigil.waechter

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.Adbstand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Leser #1, #2, #7 gegen Robolectric-Settings (Shadow-Settings, Plan §6.1 „Leser gegen Shadows“). */
@RunWith(AndroidJUnit4::class)
class LeserTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val cr = app.contentResolver

    private fun systemApp(paket: String) {
        val info = ApplicationInfo().apply {
            packageName = paket
            flags = ApplicationInfo.FLAG_SYSTEM
        }
        shadowOf(app.packageManager).installPackage(
            PackageInfo().apply {
                packageName = paket
                applicationInfo = info
            },
        )
    }

    @Test
    fun `Standard-Apps - Vigils Kiosk-Alias als Startbildschirm zaehlt nicht, der eigentliche Launcher bleibt`() {
        val eigen = "de.ble1st.vigil"
        val launcher = "com.google.android.apps.nexuslauncher"
        val kandidaten = listOf(eigen to 10, "android" to 5, launcher to 0)
        assertEquals(launcher, StandardAppsLeser.startbildschirm(eigen, kandidaten, eigen))
        assertEquals(launcher, StandardAppsLeser.startbildschirm(launcher, kandidaten, eigen))
        assertEquals(null, StandardAppsLeser.startbildschirm(eigen, listOf(eigen to 1), eigen))
    }

    @Test
    fun `Bedienungshilfen - Komponenten, System und Freigabe nicht fremd, unbekannt fremd`() {
        systemApp("com.android.talkback")
        Settings.Secure.putString(
            cr,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "com.android.talkback/.TalkBack:com.evil.spy/com.evil.spy.Dienst::com.frei/.Hilfe",
        )
        val l = BedienungshilfenLeser(app, Paketlage(app) { setOf("com.frei") }).lesen()
        assertEquals(
            listOf(
                "com.android.talkback/com.android.talkback.TalkBack",
                "com.evil.spy/com.evil.spy.Dienst",
                "com.frei/com.frei.Hilfe",
            ),
            l.map { it.schluessel },
        )
        assertEquals(listOf(false, true, false), l.map { it.fremd })
        assertEquals("com.evil.spy", l[1].paket)
    }

    @Test
    fun `Bedienungshilfen - leer oder nicht gesetzt ergibt eine leere Liste`() {
        Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
        assertTrue(BedienungshilfenLeser(app, Paketlage(app)).lesen().isEmpty())
    }

    @Test
    fun `Benachrichtigungszugriff - je Paket ein Element, Vigil selbst nicht fremd`() {
        Settings.Secure.putString(
            cr,
            BenachrichtigungszugriffLeser.BENACHRICHTIGUNGSZUGRIFF,
            "com.mitleser/.L:com.mitleser/.Zweiter:${app.packageName}/.Eigen",
        )
        val l = BenachrichtigungszugriffLeser(app, Paketlage(app)).lesen()
        assertEquals(listOf("com.mitleser", app.packageName), l.map { it.schluessel })
        assertEquals(listOf(true, false), l.map { it.fremd })
    }

    @Test
    fun `ADB - beide Schalter gelesen`() {
        Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 1)
        Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
        assertEquals(Adbstand(adb = true, entwickler = false), AdbLeser(app).lesen())
        Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 0)
        assertFalse(AdbLeser(app).lesen().adb)
    }

    @Test
    fun `Komponenten - Kurzform, Leerabschnitte, Eintrag ohne Schraegstrich`() {
        assertEquals(
            listOf("a.b" to "a.b/a.b.C", "x" to "x"),
            Komponenten.zerlegen(" a.b/.C ::x:a.b/a.b.C"),
        )
        assertTrue(Komponenten.zerlegen(null).isEmpty())
    }
}

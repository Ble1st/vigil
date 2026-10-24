package de.ble1st.vigil.waechter

import android.accounts.Account
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Kennung
import de.ble1st.vigil.kern.waechter.Konto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Leser #12–#20 gegen Robolectric-Shadows (Plan §6.1 „Leser gegen Shadows“): nur lesen, unlesbar ⇒ `null`. */
@RunWith(AndroidJUnit4::class)
class SystemleserTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `Kennungen - Geraetename und DNS aus Settings Global, unlesbares bleibt null`() {
        Settings.Global.putString(app.contentResolver, Settings.Global.DEVICE_NAME, "Pixel von Gerd")
        Settings.Global.putString(app.contentResolver, "private_dns_mode", "hostname")
        val k = KennungenLeser(app).lesen()
        assertEquals("Pixel von Gerd", k[Kennung.GERAETENAME])
        assertEquals("hostname", k[Kennung.DNS_MODUS])
        assertEquals(Kennung.entries.toSet(), k.keys)
    }

    @Test
    fun `Konten - Typ und Name aus dem AccountManager`() {
        shadowOf(android.accounts.AccountManager.get(app)).addAccount(Account("gerd@example.org", "com.google"))
        assertEquals(listOf(Konto("com.google", "gerd@example.org")), KontenLeser(app).lesen())
    }

    @Test
    fun `Uhr - Wand, Lauf und Boot, Netzzeit nur wenn vorhanden`() {
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
        val p = UhrLeser(app).lesen()
        assertEquals(7L, p.boot)
        assertTrue(p.wandMs > 0)
    }

    @Test
    fun `Datentraeger und Auto-Revoke lesen ohne Ausnahme`() {
        assertNotNull(DatentraegerLeser(app).lesen())
        val a = AutoRevokeLeser(app).lesen()
        assertNull("globaler Schalter ist nicht öffentlich lesbar (E-17)", a.systemAktiv)
    }

    @Test
    fun `Apps - Dritt-App mit Kamera, ohne Installer ist Sideload, System-App erkannt`() {
        val pm = shadowOf(app.packageManager)
        pm.installPackage(
            PackageInfo().apply {
                packageName = "org.example.spiel"
                applicationInfo = ApplicationInfo().apply { packageName = "org.example.spiel" }
                requestedPermissions = arrayOf("android.permission.CAMERA")
                requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
            },
        )
        pm.installPackage(
            PackageInfo().apply {
                packageName = "com.android.sys"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.android.sys"
                    flags = ApplicationInfo.FLAG_SYSTEM
                }
            },
        )
        val apps = AppLeser(app).lesen().associateBy { it.paket }
        val spiel = apps.getValue("org.example.spiel")
        assertFalse(spiel.system)
        assertEquals(Appquelle.SIDELOAD, spiel.quelle)
        assertFalse(spiel.startsymbol)
        assertTrue(apps.getValue("com.android.sys").system)
        // B-2: vorinstallierte System-App ohne Installer ist „vorinstalliert“, nicht „von Hand installiert“.
        assertEquals(Appquelle.SYSTEM, apps.getValue("com.android.sys").quelle)
    }

    @Test
    fun `B-2 Quelle - System-App ohne Installer vorinstalliert, mit Store-Update Store, Dritt-App unveraendert`() {
        assertEquals(Appquelle.SYSTEM, AppLeser.quelleVon(system = true, installer = null, datei = false))
        assertEquals(Appquelle.SYSTEM, AppLeser.quelleVon(true, "com.android.shell", false))
        assertEquals(Appquelle.STORE, AppLeser.quelleVon(true, "com.android.vending", false))
        assertEquals(Appquelle.ANDERE, AppLeser.quelleVon(true, "com.example.umzug", false))
        assertEquals(Appquelle.SIDELOAD, AppLeser.quelleVon(false, null, false))
        assertEquals(Appquelle.SIDELOAD, AppLeser.quelleVon(false, "com.android.vending", datei = true))
        assertEquals(Appquelle.STORE, AppLeser.quelleVon(false, "org.fdroid.fdroid", false))
    }
}

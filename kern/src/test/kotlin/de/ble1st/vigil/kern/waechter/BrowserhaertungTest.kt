package de.ble1st.vigil.kern.waechter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Das feste Browser-Profil (Managed Configuration) als reine Werte: Inhalt, Typen, Zusammenführen, Abweichungen. */
class BrowserhaertungTest {
    @Test
    fun `Profil - feste Werte, nur Boolean Int String, keine bewusst ausgelassenen Schluessel`() {
        val p = Browserhaertung.CHROME_PROFIL
        assertTrue(p.values.all { it is Boolean || it is Int || it is String })
        assertEquals(false, p["PasswordManagerEnabled"])
        assertEquals(0, p["BrowserSignin"])
        assertEquals(true, p["SyncDisabled"])
        assertEquals("force_enabled", p["HttpsOnlyMode"])
        assertEquals("automatic", p["DnsOverHttpsMode"])
        assertEquals(3, p["DefaultGeolocationSetting"])
        assertEquals(2, p["DefaultNotificationsSetting"])
        assertEquals(true, p["BlockThirdPartyCookies"])
        assertEquals(true, p["SitePerProcessAndroid"])
        assertEquals(2, p["DeveloperToolsAvailability"])
        val nie = listOf(
            "IncognitoModeAvailability", "SafeBrowsingEnabled", "SafeBrowsingProtectionLevel", "TranslateEnabled",
            "AlwaysOpenPdfExternally", "WebRtcIpHandling", "ThirdPartyBlockingEnabled", "DnsOverHttpsTemplates",
        )
        assertTrue(nie.none { it in p }) { "${nie.filter { it in p }}" }
        assertTrue(Browserhaertung.EDGE_PROFIL.keys.all { it in p }) { "Edge nur gemeinsame Schlüssel" }
        assertTrue(Browserhaertung.AM_GERAET_ZU_PRUEFEN.all { it in p })
    }

    @Test
    fun `nur Chromium-Browser, Firefox nie`() {
        assertEquals(9, Browserhaertung.PAKETE.size)
        assertNull(Browserhaertung.profil("org.mozilla.firefox"))
        assertNull(Browserhaertung.profil("org.mozilla.fennec_fdroid"))
        assertEquals(Browserhaertung.EDGE_PROFIL, Browserhaertung.profil("com.microsoft.emmx"))
        assertEquals(Browserhaertung.CHROME_PROFIL, Browserhaertung.profil("app.vanadium.browser"))
    }

    @Test
    fun `Haerten und Zuruecknehmen behalten fremde Schluessel`() {
        val p = Browserhaertung.CHROME_PROFIL
        val ist = mapOf("Fremd" to "a", "SyncDisabled" to false)
        val hart = Browserhaertung.haerten(ist, p)
        assertEquals("a", hart["Fremd"])
        assertEquals(true, hart["SyncDisabled"])
        assertTrue(Browserhaertung.abweichungen(hart, p).isEmpty())
        assertEquals(mapOf("Fremd" to "a"), Browserhaertung.zuruecknehmen(hart, p))
        assertEquals(emptyMap<String, Any>(), Browserhaertung.zuruecknehmen(p, p))
    }

    @Test
    fun `Abweichung - fehlend, anderer Wert, anderer Typ`() {
        val p = Browserhaertung.CHROME_PROFIL
        val ist = p - "SyncDisabled" + ("BrowserSignin" to 1) + ("DefaultNotificationsSetting" to 2L)
        assertEquals(
            setOf("BrowserSignin", "DefaultNotificationsSetting", "SyncDisabled"),
            Browserhaertung.abweichungen(ist, p),
        )
        assertEquals(false, Browserhaertung.gehaertet("com.android.chrome", ist))
        assertEquals(true, Browserhaertung.restVorhanden("com.android.chrome", ist))
        assertEquals(false, Browserhaertung.restVorhanden("com.android.chrome", mapOf("Fremd" to 1)))
        assertFalse(Browserhaertung.unterstuetzt("org.a"))
    }
}

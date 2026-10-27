package de.ble1st.vigil.waechter

import android.Manifest
import android.app.Application
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.kern.waechter.Wlanhintergrund
import de.ble1st.vigil.kern.waechter.Wlanortbetrieb
import de.ble1st.vigil.kern.waechter.Wlanrueckrufe
import de.ble1st.vigil.kern.waechter.Wlansicherheit
import de.ble1st.vigil.kern.waechter.Wlanverbindung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * **F-WLAN-Standortrecht (1.1.11):** der Leser gegen Robolectric – Sicherheitsart je Konfiguration, Zusammenfassen je
 * `networkId`, Betriebsart aus Schalter, Recht und Standortfunktion, gespeicherte WLANs nur bei aktiver Funktion (eine
 * leere Liste gilt als nicht lesbar), Netzname und `networkId` der Verbindungen nur bei aktiver Funktion.
 */
@RunWith(AndroidJUnit4::class)
@Suppress("DEPRECATION") // WifiConfiguration/addNetwork: so liefert Android die gespeicherten Netze
class WlanLeserTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private var gewuenscht = false
    private var standortAn: Boolean? = true
    private var rueckrufe = Wlanrueckrufe(emptyList())
    private var hintergrund = false
    private var nutzbar = true

    private fun leser() = WlanLeser(app, { rueckrufe }, { gewuenscht }, { standortAn }, { hintergrund }, { nutzbar })

    private fun konfig(ssid: String, typ: Int): WifiConfiguration = WifiConfiguration().apply {
        SSID = "\"$ssid\""
        setSecurityParams(typ)
    }

    private fun erteilen() =
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_WIFI_STATE)

    @Test
    fun `Sicherheitsart je Eintrag aus den Schluesselverwaltungen`() {
        mapOf(
            WifiConfiguration.SECURITY_TYPE_OPEN to Wlansicherheit.OFFEN,
            WifiConfiguration.SECURITY_TYPE_WEP to Wlansicherheit.WEP,
            WifiConfiguration.SECURITY_TYPE_OWE to Wlansicherheit.OWE,
            WifiConfiguration.SECURITY_TYPE_PSK to Wlansicherheit.PSK,
            WifiConfiguration.SECURITY_TYPE_SAE to Wlansicherheit.SAE,
            WifiConfiguration.SECURITY_TYPE_EAP to Wlansicherheit.EAP,
            WifiConfiguration.SECURITY_TYPE_EAP_WPA3_ENTERPRISE to Wlansicherheit.EAP,
            WifiConfiguration.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT to Wlansicherheit.EAP_192,
            WifiConfiguration.SECURITY_TYPE_WAPI_PSK to Wlansicherheit.WAPI_PSK,
            WifiConfiguration.SECURITY_TYPE_WAPI_CERT to Wlansicherheit.WAPI_CERT,
        ).forEach { (typ, s) -> assertEquals("Typ $typ", s, WlanLeser.sicherheit(konfig("x", typ))) }
    }

    @Test
    fun `je networkId eine Konfiguration - Auto-Upgrade zusammengefasst, feste MAC, Name nur im Speicher`() {
        val psk = konfig("VigilTest", WifiConfiguration.SECURITY_TYPE_PSK).apply { networkId = 5 }
        val sae = konfig("VigilTest", WifiConfiguration.SECURITY_TYPE_SAE).apply { networkId = 5 }
        val offen = konfig("VigilTest", WifiConfiguration.SECURITY_TYPE_OPEN).apply {
            networkId = 6
            macRandomizationSetting = WifiConfiguration.RANDOMIZATION_NONE
        }
        val k = WlanLeser.zusammenfassen(listOf(psk, sae, offen)).associateBy { it.netzId }
        assertEquals(setOf(Wlansicherheit.PSK, Wlansicherheit.SAE), k.getValue(5).sicherheiten)
        assertEquals(Wlansicherheit.PSK, k.getValue(5).schwaechste)
        assertEquals(Wlansicherheit.OFFEN, k.getValue(6).schwaechste)
        assertEquals(true, k.getValue(6).festeMac)
        assertEquals(Wlaneinordnung.schluessel("VigilTest"), k.getValue(6).schluessel)
        assertFalse("VigilTest" in k.values.toString())
    }

    @Test
    fun `Betriebsart - aus, ohne Recht, Standortfunktion aus, aktiv - gespeicherte WLANs nur aktiv und nicht leer`() {
        assertEquals(Wlanortbetrieb.AUS, leser().ort().betrieb)
        gewuenscht = true
        assertEquals(Wlanortbetrieb.OHNE_RECHT, leser().ort().betrieb)
        assertNull(leser().ort().konfigurationen)
        erteilen()
        standortAn = false
        assertEquals(Wlanortbetrieb.STANDORT_AUS, leser().ort().betrieb)
        assertNull(leser().ort().konfigurationen)
        standortAn = true
        assertEquals(Wlanortbetrieb.AKTIV, leser().ort().betrieb)
        // Leere Liste (so antwortet Android im Hintergrund) ⇒ nicht lesbar, nie „alle vergessen“.
        assertNull(leser().ort().konfigurationen)
        val wm = app.getSystemService(WifiManager::class.java)
        wm.addNetwork(konfig("AndroidWifi", WifiConfiguration.SECURITY_TYPE_OPEN))
        wm.addNetwork(konfig("VigilTest", WifiConfiguration.SECURITY_TYPE_PSK))
        val k = checkNotNull(leser().ort().konfigurationen)
        assertEquals(2, k.size)
        assertEquals(
            setOf(Wlaneinordnung.schluessel("AndroidWifi"), Wlaneinordnung.schluessel("VigilTest")),
            k.map { it.schluessel }.toSet(),
        )
        // Schalter aus ⇒ nichts gelesen, auch mit Recht.
        gewuenscht = false
        assertNull(leser().ort().konfigurationen)
    }

    @Test
    fun `Netzname und networkId der Verbindungen nur bei aktiver Funktion - sonst wie bis 1_1_10`() {
        val v = Wlanverbindung(1, Wlansicherheit.OFFEN, 0, ssid = "\"AndroidWifi\"", netzId = 0)
        rueckrufe = Wlanrueckrufe(listOf(v), listOf(v.copy(netz = 2, endeLaufMs = 5)))
        val aus = checkNotNull(leser().lesen())
        assertNull(aus.verbindungen.orEmpty().single().ssid)
        assertNull(aus.verbindungen.orEmpty().single().netzId)
        assertNull(aus.getrennt.single().ssid)
        assertEquals(Wlanortbetrieb.AUS, aus.ort?.betrieb)
        gewuenscht = true
        erteilen()
        val an = checkNotNull(leser().lesen())
        assertEquals(Wlanortbetrieb.AKTIV, an.ort?.betrieb)
        assertEquals(Wlaneinordnung.schluessel("AndroidWifi"), an.verbindungen.orEmpty().single().schluessel)
        assertEquals(0, an.verbindungen.orEmpty().single().netzId)
        assertTrue(an.getrennt.single().ssid != null)
    }

    /**
     * **F-WLAN-Hintergrund (1.1.14, Plan E-114):** Schalter und „Immer zulassen“ (`ACCESS_BACKGROUND_LOCATION`, nur vom
     * Nutzer erteilt) gehen in die Lage; die gespeicherten WLANs liest der Leser nur, wenn Vigil Namen jetzt nutzen
     * darf.
     */
    @Test
    fun `zweite Stufe - Schalter und Immer zulassen in der Lage, gespeicherte WLANs nur bei nutzbaren Namen`() {
        gewuenscht = true
        erteilen()
        app.getSystemService(WifiManager::class.java)
            .addNetwork(konfig("VigilTest", WifiConfiguration.SECURITY_TYPE_PSK))
        assertEquals(Wlanhintergrund.AUS, leser().ort().hintergrund)
        assertEquals(false, leser().ort().hintergrundRecht)
        hintergrund = true
        assertEquals(Wlanhintergrund.ENTZOGEN, leser().ort().hintergrund)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertEquals(Wlanhintergrund.AKTIV, leser().ort().hintergrund)
        assertEquals(1, leser().ort().konfigurationen?.size)
        // Recht noch erteilt, zweite Stufe in Vigil aus und keine Vigil-Seite sichtbar: nichts gelesen.
        hintergrund = false
        nutzbar = false
        assertEquals(Wlanortbetrieb.AKTIV, leser().ort().betrieb)
        assertNull(leser().ort().konfigurationen)
        nutzbar = true
        assertEquals(1, leser().ort().konfigurationen?.size)
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertEquals(false, leser().ort().hintergrundRecht)
    }
}

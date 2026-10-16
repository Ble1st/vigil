package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.os.UserManager
import de.ble1st.vigil.kern.modell.KatalogId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die Maßnahmen der Feature-Recherche 16.10.2026 (N2, N3, N5–N11, N21) gegen die echte Tabelle ohne Gerät: Ist immer
 * gelesen (nie Schreiberfolg), unlesbar ⇒ `null`, Fremdrestriktionen und -bits bleiben, NFC (N7) blockiert nie.
 */
class MassnahmenRechercheTest {
    private val z = FakeDpmZugriff()
    private val tabelle = Massnahmentabelle(z, { Massnahmenwerte() }, FakeGeraetemerker(), laufMs = { 1_000_000 })

    private fun m(id: String) = checkNotNull(tabelle.finde(KatalogId(id))) { id }

    @Test
    fun `E-65 - jeder neue Restriktionsschluessel fuehrt zu seiner Katalog-ID`() {
        val neu = mapOf(
            "disallow_config_default_apps" to "default_apps_locked",
            "no_config_vpn" to "vpn_config_locked",
            "no_content_capture" to "content_capture_disabled",
            "no_assist_content" to "content_capture_disabled",
            "no_wifi_direct" to "nearfield_radio_disabled",
            "no_ultra_wideband_radio" to "nearfield_radio_disabled",
            "no_near_field_communication_radio" to "nearfield_radio_disabled",
            "no_add_wifi_config" to "add_wifi_config_locked",
            "no_network_reset" to "network_reset_locked",
            "no_sim_globally" to "sim_globally_locked",
        )
        neu.forEach { (schluessel, id) ->
            assertEquals(schluessel, KatalogId(id), tabelle.idFuerRestriktion(schluessel))
        }
    }

    @Test
    fun `N2 N3 N8 N9 N10 setzen genau ihren Schluessel und lassen Fremdrestriktionen stehen`() {
        z.restriktionen += "no_sms"
        val je = mapOf(
            "default_apps_locked" to UserManager.DISALLOW_CONFIG_DEFAULT_APPS,
            "vpn_config_locked" to UserManager.DISALLOW_CONFIG_VPN,
            "add_wifi_config_locked" to UserManager.DISALLOW_ADD_WIFI_CONFIG,
            "network_reset_locked" to UserManager.DISALLOW_NETWORK_RESET,
            "sim_globally_locked" to UserManager.DISALLOW_SIM_GLOBALLY,
        )
        je.forEach { (id, schluessel) ->
            assertTrue(id, m(id).setzen(true).isSuccess)
            assertEquals(id, setOf("no_sms", schluessel), z.restriktionen.toSet())
            assertEquals(id, true, m(id).ist())
            assertTrue(id, m(id).setzen(false).isSuccess)
            assertEquals(id, setOf("no_sms"), z.restriktionen.toSet())
            assertEquals(id, false, m(id).ist())
        }
        z.lesenWirft = true
        je.keys.forEach { assertNull("$it: unlesbar ⇒ null (fail-closed)", m(it).ist()) }
    }

    @Test
    fun `N8 und N10 nur mit WLAN bzw eSIM-Hardware unterstuetzt`() {
        z.funktionen -= "android.hardware.telephony.euicc"
        assertFalse(m("sim_globally_locked").unterstuetzt())
        z.funktionen -= "android.hardware.wifi"
        assertFalse(m("add_wifi_config_locked").unterstuetzt())
        assertTrue(m("network_reset_locked").unterstuetzt())
    }

    @Test
    fun `N6 content_capture_disabled verlangt Inhaltserfassung und Assist-Inhalt`() {
        val c = m("content_capture_disabled")
        assertTrue(c.setzen(true).isSuccess)
        assertEquals(
            setOf(UserManager.DISALLOW_CONTENT_CAPTURE, UserManager.DISALLOW_ASSIST_CONTENT),
            z.restriktionen.toSet(),
        )
        assertEquals(true, c.ist())
        z.restriktionen -= UserManager.DISALLOW_ASSIST_CONTENT
        assertEquals("nur ein Schlüssel ist nicht „an“", false, c.ist())
        assertTrue(c.setzen(false).isSuccess)
        assertTrue(z.restriktionen.isEmpty())
    }

    @Test
    fun `N7 Nahfeld - Kern Wi-Fi Direct und UWB, NFC fehlertolerant, nur Gelesenes zaehlt`() {
        val n = m("nearfield_radio_disabled")
        assertTrue(n.setzen(true).isSuccess)
        assertEquals(
            setOf(UserManager.DISALLOW_WIFI_DIRECT, UserManager.DISALLOW_ULTRA_WIDEBAND_RADIO,
                Massnahmentabelle.NFC_RESTRIKTION),
            z.restriktionen.toSet(),
        )
        assertEquals(true, n.ist())
        assertTrue(n.setzen(false).isSuccess)
        assertTrue(z.restriktionen.isEmpty())
        assertEquals(false, n.ist())

        // Flag aus: Android verwirft den NFC-Schlüssel still – die ID wird trotzdem „an“ (Kern gelesen gesetzt).
        z.restriktionVerworfen += Massnahmentabelle.NFC_RESTRIKTION
        assertTrue(n.setzen(true).isSuccess)
        assertFalse(Massnahmentabelle.NFC_RESTRIKTION in z.restriktionen)
        assertEquals(true, n.ist())
        assertTrue(n.setzen(false).isSuccess)
        assertEquals(false, n.ist())

        // Android lehnt NFC mit Ausnahme ab: blockiert die ID nicht, beim Ausschalten kein Fehler.
        z.restriktionVerworfen.clear()
        z.restriktionAbgelehnt += Massnahmentabelle.NFC_RESTRIKTION
        assertTrue(n.setzen(true).isSuccess)
        assertEquals(true, n.ist())
        assertTrue(n.setzen(false).isSuccess)
        assertEquals(false, n.ist())

        // Ein Kernschlüssel fehlt ⇒ „aus“ (Abweichung), Fremdrestriktionen bleiben.
        z.restriktionAbgelehnt.clear()
        z.restriktionen += "no_sms"
        assertTrue(n.setzen(true).isSuccess)
        z.restriktionen -= UserManager.DISALLOW_ULTRA_WIDEBAND_RADIO
        assertEquals(false, n.ist())
        assertTrue(n.setzen(false).isSuccess)
        assertEquals(setOf("no_sms"), z.restriktionen.toSet())
        z.lesenWirft = true
        assertNull(n.ist())
    }

    @Test
    fun `N7 Ausschalten scheitert laut, wenn ein gesetztes NFC nicht fallen will`() {
        val n = m("nearfield_radio_disabled")
        assertTrue(n.setzen(true).isSuccess)
        z.restriktionAbgelehnt += Massnahmentabelle.NFC_RESTRIKTION
        assertTrue("kein stilles „aus“ mit stehender NFC-Sperre", n.setzen(false).isFailure)
        assertTrue(Massnahmentabelle.NFC_RESTRIKTION in z.restriktionen)
    }

    @Test
    fun `N5 screen_capture_disabled liest den Geraetewert`() {
        val b = m("screen_capture_disabled")
        assertTrue(b.setzen(true).isSuccess)
        assertTrue(z.bildschirmaufnahme)
        assertEquals(true, b.ist())
        z.bildschirmaufnahme = false
        assertEquals("fremd zurückgenommen ⇒ aus", false, b.ist())
        z.lesenWirft = true
        assertNull(b.ist())
    }

    @Test
    fun `N21 backup_service_disabled - Ist ist das gelesene isBackupServiceEnabled, unlesbar null`() {
        val b = m("backup_service_disabled")
        z.backup = false
        assertEquals("Device-Owner-Standard (Backup aus) ist gelesen „an“", true, b.ist())
        assertTrue(b.setzen(false).isSuccess)
        assertTrue("aus gibt den Dienst frei", z.backup)
        assertEquals(false, b.ist())
        assertTrue(b.setzen(true).isSuccess)
        assertFalse(z.backup)
        assertEquals(true, b.ist())
        z.backupUnlesbar = true
        assertNull("nie Schreiberfolg als Ist", b.ist())
        z.backupUnlesbar = false
        z.lesenWirft = true
        assertNull(b.ist())
    }

    @Test
    fun `N11 sichere Benachrichtigungen - eigenes Bit neben UNREDACTED, Fremdbits bleiben`() {
        z.keyguard = DevicePolicyManager.KEYGUARD_DISABLE_WIDGETS_ALL
        val n = m("keyguard_secure_notifications_disabled")
        val h = m("keyguard_hide_notifications")
        assertTrue(h.setzen(true).isSuccess)
        assertTrue(n.setzen(true).isSuccess)
        assertEquals(true, n.ist())
        assertTrue(n.setzen(false).isSuccess)
        assertEquals(false, n.ist())
        assertEquals("UNREDACTED bleibt eigene Richtlinie", true, h.ist())
        assertEquals(
            DevicePolicyManager.KEYGUARD_DISABLE_WIDGETS_ALL or
                DevicePolicyManager.KEYGUARD_DISABLE_UNREDACTED_NOTIFICATIONS,
            z.keyguard,
        )
    }
}

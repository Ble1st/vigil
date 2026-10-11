package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.os.UserManager
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Updatefenster
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.ports.Massnahmenluecken
import de.ble1st.vigil.kern.selbsttest.Selbsttest
import de.ble1st.vigil.kern.selbsttest.Selbsttestergebnis
import de.ble1st.vigil.kern.waechter.SollAbgleich
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Die echte Maßnahmen-Tabelle ohne Gerät (Plan §6.4 Regel 4): jede Katalog-ID genau eine Maßnahme, Richtung
 * „an = Verschärfung“, Rücklesen frisch vom System, Fehlerbilder (DHCP ohne Rückruf, Android lehnt ab, Hardware).
 */
class MassnahmenTest {
    private val z = FakeDpmZugriff()
    private val merker = FakeGeraetemerker()
    private var werte = Massnahmenwerte(eingabeFreigabe = setOf("com.touchtype.swiftkey"), frpKonten = listOf("123456"))

    // N3: Laufuhr injizieren – der Default (SystemClock.elapsedRealtime) ist im JVM-Test nicht aufrufbar.
    private val tabelle = Massnahmentabelle(z, { werte }, merker, laufMs = { 1_000_000 })

    private fun m(id: String) = checkNotNull(tabelle.finde(KatalogId(id))) { id }

    @Test
    fun `jede Katalog-ID hat genau eine Massnahme mit passender Wirkungsart`() {
        val luecken = Massnahmenluecken.pruefen(tabelle)
        assertTrue(luecken.toString(), luecken.vollstaendig)
        assertEquals(51, tabelle.alle().size)
        assertEquals(Katalog.ids, tabelle.alle().map { it.id }.toSet())
        val je = tabelle.alle().groupingBy { it.wirkung }.eachCount()
        assertEquals(mapOf(Wirkungsart.RESTRIKTION to 18, Wirkungsart.KEYGUARD_BIT to 4,
            Wirkungsart.DPM_METHODE to 20, Wirkungsart.APP_LOGIK to 9), je)
    }

    @Test
    fun `E-65 Restriktion zu Katalog-ID fuer jede Restriktions-Massnahme`() {
        val restriktionen = tabelle.alle().filter { it.wirkung == Wirkungsart.RESTRIKTION }
        assertEquals(18, restriktionen.size)
        assertEquals(KatalogId("usb_file_transfer"), tabelle.idFuerRestriktion("no_usb_file_transfer"))
        assertEquals(KatalogId("cellular_2g"), tabelle.idFuerRestriktion("no_cellular_2g"))
        assertEquals(KatalogId("location_enforce"), tabelle.idFuerRestriktion("no_config_location"))
        assertEquals(KatalogId("thread_network"), tabelle.idFuerRestriktion("no_thread_network"))
        assertEquals(null, tabelle.idFuerRestriktion("no_install_unknown_sources_globally"))
    }

    @Test
    fun `der Pruefstellen-Selbsttest besteht mit der echten Tabelle`() {
        assertEquals(Selbsttestergebnis.Bestanden, Selbsttest.ausfuehren(tabelle))
    }

    @Test
    fun `fuer jede ID verschaerft Ziel true und Ziel false lockert, Ruecklesen bestaetigt beides`() {
        tabelle.alle().forEach { m ->
            assertTrue("${m.id} unterstützt", m.unterstuetzt())
            assertFalse("${m.id} anfangs aus", m.ist() == true)
            assertTrue("${m.id} an", m.setzen(true).isSuccess)
            assertEquals("${m.id} rückgelesen an", true, m.ist())
            assertTrue("${m.id} aus", m.setzen(false).isSuccess)
            assertEquals("${m.id} rückgelesen aus", false, m.ist())
        }
    }

    @Test
    fun `Restriktionen setzen genau ihren Schluessel`() {
        m("usb_file_transfer").setzen(true)
        m("usb_otg").setzen(true)
        m("config_date_time").setzen(true)
        assertEquals(
            setOf(UserManager.DISALLOW_USB_FILE_TRANSFER, UserManager.DISALLOW_MOUNT_PHYSICAL_MEDIA,
                UserManager.DISALLOW_CONFIG_DATE_TIME),
            z.restriktionen,
        )
        m("usb_otg").setzen(false)
        val rest = setOf(UserManager.DISALLOW_USB_FILE_TRANSFER, UserManager.DISALLOW_CONFIG_DATE_TIME)
        assertEquals(rest, z.restriktionen)
    }

    @Test
    fun `V-04 Thread-Netzwerk - Restriktion erst ab API 36, sonst nicht unterstuetzt`() {
        val t = m("thread_network")
        assertTrue(t.unterstuetzt())
        assertTrue(t.setzen(true).isSuccess)
        assertTrue(UserManager.DISALLOW_THREAD_NETWORK in z.restriktionen)
        assertEquals(true, t.ist())
        assertTrue(t.setzen(false).isSuccess)
        assertEquals(false, t.ist())
        z.threadNetzwerkUnterstuetztWert = false
        assertFalse("API 35: wirkungslose Restriktion nicht als unterstuetzt melden", t.unterstuetzt())
    }

    @Test
    fun `V-06 App-Funktionen - DPM-Richtlinie erst ab API 36, sonst nicht unterstuetzt`() {
        val a = m("app_functions")
        assertTrue(a.unterstuetzt())
        assertTrue(a.setzen(true).isSuccess)
        assertTrue(z.appFunktionen)
        assertEquals(true, a.ist())
        assertTrue(a.setzen(false).isSuccess)
        assertFalse(z.appFunktionen)
        assertEquals(false, a.ist())
        z.appFunktionenUnterstuetztWert = false
        assertFalse("API 35: nicht vorhanden", a.unterstuetzt())
    }

    @Test
    fun `Keyguard-Bits ueberschneiden sich nicht und lassen fremde Bits stehen`() {
        val bits = Massnahmentabelle.KEYGUARD_BITS.values.toList()
        bits.forEachIndexed { i, a -> bits.drop(i + 1).forEach { b -> assertEquals(0, a and b) } }
        z.keyguard = DevicePolicyManager.KEYGUARD_DISABLE_TRUST_AGENTS
        m("biometric_lockdown").setzen(true)
        m("keyguard_disable_shortcuts").setzen(true)
        m("biometric_lockdown").setzen(false)
        assertEquals(
            DevicePolicyManager.KEYGUARD_DISABLE_TRUST_AGENTS or DevicePolicyManager.KEYGUARD_DISABLE_SHORTCUTS_ALL,
            z.keyguard,
        )
        z.keyguard = DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT
        assertEquals("nur ein Teil der Biometrie-Bits ist nicht „an“", false, m("biometric_lockdown").ist())
    }

    @Test
    fun `DHCP ruecklesen nur nach Rueckruf, sonst ungeprueft`() {
        val d = m("dhcp_hostname")
        assertTrue(d.setzen(true).isSuccess)
        assertEquals(Massnahmentabelle.DHCP_BEIDE, z.dhcp)
        assertEquals(true, d.ist())
        z.dhcpAntwortet = false
        assertNull("kein Rückruf ⇒ null (ungeprüft)", d.ist())
        z.dhcpAntwortet = true
        z.dhcp = 1
        assertEquals("nur offene Netze reicht nicht", false, d.ist())
        z.hauptfaden = true
        assertNull("nie auf dem Hauptfaden warten", d.ist())
    }

    @Test
    fun `Eingabeliste mit Freigabe, Ablehnung nimmt beide Listen zurueck`() {
        val e = m("accessibility_ime_allowlist")
        assertTrue(e.setzen(true).isSuccess)
        assertEquals(listOf("com.touchtype.swiftkey"), z.eingabe.tastaturen)
        e.setzen(false)
        z.eingabeAbgelehnt = true
        assertTrue(e.setzen(true).isFailure)
        assertEquals(Eingabelisten(null, null), z.eingabe)
        assertEquals(false, e.ist())
    }

    @Test
    fun `Hardware und Plattform entscheiden ueber unterstuetzt`() {
        z.funktionen.remove("android.hardware.telephony")
        assertFalse(m("cellular_2g").unterstuetzt())
        z.usbAbschaltbarWert = false
        assertFalse(m("usb_data_signaling").unterstuetzt())
        assertTrue("trotzdem gesetzt ⇒ Fehler", m("usb_data_signaling").setzen(true).isFailure)
        z.frpUnterstuetztWert = false
        assertFalse(m("frp_policy").unterstuetzt())
        z.threadNetzwerkUnterstuetztWert = false
        assertFalse(m("thread_network").unterstuetzt())
        z.appFunktionenUnterstuetztWert = false
        assertFalse(m("app_functions").unterstuetzt())
        z.funktionen.clear()
        assertFalse(m("dhcp_hostname").unterstuetzt())
        assertTrue(m("debugging").unterstuetzt())
    }

    @Test
    fun `Werte gehen in die Setzer ein`() {
        m("frp_policy").setzen(true)
        assertEquals(listOf("123456"), z.frpKonten)
        m("strong_auth_timeout").setzen(true)
        assertEquals(werte.starkeAuthMs, z.starkeAuth)
        m("max_time_to_lock").setzen(true)
        assertEquals(60_000L, z.sperrzeit)
        m("system_updates").setzen(true)
        assertEquals(werte.update, z.update)
        m("required_password_complexity").setzen(true)
        assertEquals(DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH, z.komplex)
    }

    @Test
    fun `Ruecklesen vergleicht den genauen Wert - Zeit, Komplexitaet, Fenster, DNS, Eingabe (E-43)`() {
        val ids = Einstellwerte.IDS.map { it.wert }
        ids.forEach { assertTrue(it, m(it).setzen(true).isSuccess) }
        ids.forEach { assertEquals("$it mit gleichem Wert", true, m(it).ist()) }

        // Ein anderer eingestellter Wert: das Gerät hat noch den alten ⇒ „aus“ (Abweichung), nie „an“.
        val e = Einstellwerte(
            starkeAuthStunden = 8,
            sperrzeitSekunden = 30,
            komplexitaet = Komplexitaet.MITTEL,
            updatefenster = Updatefenster(0, 120),
            dnsHost = "dns.example.org",
            eingabeFreigabe = setOf("org.example.tastatur"),
        )
        werte = Massnahmenwerte.aus(e)
        ids.forEach { assertEquals("$it mit anderem Wert", false, m(it).ist()) }

        // Neu setzen übernimmt genau den neuen Wert.
        ids.forEach { assertTrue(it, m(it).setzen(true).isSuccess) }
        ids.forEach { assertEquals("$it neu gesetzt", true, m(it).ist()) }
        assertEquals(8 * 3_600_000L, z.starkeAuth)
        assertEquals(30_000L, z.sperrzeit)
        assertEquals(DevicePolicyManager.PASSWORD_COMPLEXITY_MEDIUM, z.komplex)
        assertEquals("dns.example.org", z.dnsAnbieter)

        // Ein fremder Wert am Gerät (z. B. von Hand oder durch eine andere App) ist ebenfalls keine Bestätigung.
        z.sperrzeit = 45_000L
        z.komplex = DevicePolicyManager.PASSWORD_COMPLEXITY_HIGH
        assertEquals(false, m("max_time_to_lock").ist())
        assertEquals(false, m("required_password_complexity").ist())
    }

    @Test
    fun `automatische Zeit und Zeitzone und App-Logik leben im Geraetemerker`() {
        val a = m("auto_time")
        a.setzen(true)
        assertEquals(setOf("auto_time"), merker.merker)
        a.setzen(false)
        assertTrue("API 35: die Zeit bleibt automatisch, Vigil erzwingt nur nicht mehr", z.autoZeit)
        assertEquals(false, a.ist())
        val z2 = m("auto_time_zone")
        z2.setzen(true)
        assertEquals(setOf("auto_time_zone"), merker.merker)
        assertTrue(z.autoZeitzone)
        assertEquals(true, z2.ist())
        z2.setzen(false)
        assertTrue("API 35: die Zeitzone bleibt automatisch, Vigil erzwingt nur nicht mehr", z.autoZeitzone)
        assertEquals(false, z2.ist())
        m("forensik_schutz").setzen(true)
        assertEquals(setOf("forensik_schutz"), merker.merker)
        merker.wirft = true
        assertNull(m("forensik_schutz").ist())
        assertTrue(m("forensik_schutz").setzen(false).isFailure)
    }

    @Test
    fun `Privates DNS nie auf dem Hauptfaden und nur mit Erfolgscode`() {
        z.hauptfaden = true
        assertTrue(m("private_dns_enforced").setzen(true).isFailure)
        z.hauptfaden = false
        z.dnsCode = DevicePolicyManager.PRIVATE_DNS_SET_ERROR_HOST_NOT_SERVING
        assertTrue(m("private_dns_enforced").setzen(true).isFailure)
        assertEquals(false, m("private_dns_enforced").ist())
    }

    @Test
    fun `Privates DNS armiert nach dem Setzen den Wächter mit dem vorherigen Modus (68)`() {
        var arm: DnsBeobachtung? = null
        val t = Massnahmentabelle(z, { werte }, merker, dnsBeobachten = { arm = it }, laufMs = { 1_000_000 })
        val dns = checkNotNull(t.finde(KatalogId("private_dns_enforced")))
        assertTrue(dns.setzen(true).isSuccess)
        val a = checkNotNull(arm)
        assertEquals("dns.quad9.net", a.host)
        assertEquals(DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC, a.vorherModus)
        assertNull(a.vorherHost)
        arm = null
        assertTrue(dns.setzen(false).isSuccess)
        assertNull(arm)
        z.dnsCode = DevicePolicyManager.PRIVATE_DNS_SET_ERROR_HOST_NOT_SERVING
        assertTrue(dns.setzen(true).isFailure)
        assertNull(arm)
    }

    @Test
    fun `Rollback-Guard verweigert fristnahen Host, laesst abgelaufenen und fremden Host (68)`() {
        var zeit = 1_000_000L
        val t = Massnahmentabelle(z, { werte }, merker, laufMs = { zeit })
        val dns = checkNotNull(t.finde(KatalogId("private_dns_enforced")))
        merker.merker = setOf(
            "dns_rollback:dns.example.org:${zeit - 1_000L}",
            "dns_rollback:dns.alt.org:${zeit - Massnahmentabelle.DNS_ROLLBACK_FRIST_MS - 1}",
            "app_allowlist_suspension",
        )
        werte = werte.copy(dnsHost = "dns.example.org")
        val verweigert = dns.setzen(true)
        assertTrue(verweigert.isFailure)
        assertTrue(verweigert.exceptionOrNull()?.message.orEmpty().contains("zurückgesetzt"))
        werte = werte.copy(dnsHost = "dns.alt.org")
        assertTrue(dns.setzen(true).isSuccess)
        werte = werte.copy(dnsHost = "dns.quad9.net")
        assertTrue(dns.setzen(true).isSuccess)
        // abgelaufener Merker nach Fristablauf
        zeit += Massnahmentabelle.DNS_ROLLBACK_FRIST_MS + 1
        werte = werte.copy(dnsHost = "dns.example.org")
        assertTrue(dns.setzen(true).isSuccess)
    }

    @Test
    fun `Rollback-Guard wertet Merker auf der Laufuhr aus - Altformat (Wanduhr) und Zukunft laufen ab (Bugfind N3)`() {
        var zeit = 1_000_000L
        val t = Massnahmentabelle(z, { werte }, merker, laufMs = { zeit })
        val dns = checkNotNull(t.finde(KatalogId("private_dns_enforced")))
        merker.merker = setOf(
            // Altformat: Wanduhr-Wert (1,8 Bio.), auf der Laufuhr (1 Mio.) längst abgelaufen.
            "dns_rollback:dns.legacy.org:1800000000000",
            // Zukunft auf der Laufuhr ist kein fristnaher Merker.
            "dns_rollback:dns.zukunft.org:${zeit + 1_000L}",
        )
        werte = werte.copy(dnsHost = "dns.legacy.org")
        assertTrue("Wanduhr-Wert gilt auf der Laufuhr als abgelaufen", dns.setzen(true).isSuccess)
        werte = werte.copy(dnsHost = "dns.zukunft.org")
        assertTrue("Zukunftswert auf der Laufuhr gilt nicht als fristnah", dns.setzen(true).isSuccess)
        // Ein fristnaher Merker auf der Laufuhr sperrt dagegen weiter.
        merker.merker = setOf("dns_rollback:dns.frisch.org:${zeit - 1_000L}")
        werte = werte.copy(dnsHost = "dns.frisch.org")
        val verweigert = dns.setzen(true)
        assertTrue(verweigert.isFailure)
        assertTrue(verweigert.exceptionOrNull()?.message.orEmpty().contains("zurückgesetzt"))
    }

    @Test
    fun `Standort erzwingen schaltet aus und sperrt, aus nimmt nur die Sperre`() {
        m("location_enforce").setzen(true)
        assertFalse(z.standort)
        assertTrue(UserManager.DISALLOW_CONFIG_LOCATION in z.restriktionen)
        m("location_enforce").setzen(false)
        assertFalse("den Standort schaltet der Nutzer selbst wieder ein", z.standort)
        assertEquals(false, m("location_enforce").ist())
    }

    @Test
    fun `Soll-Abgleich mit echter Tabelle - neue API-36-IDs abweichend, Reparatur nur einschaltend`() {
        val ids = setOf(KatalogId("thread_network"), KatalogId("auto_time_zone"), KatalogId("app_functions"))
        val soll = Soll(Richtlinienwahl(stufe = null, ein = ids), ids)
        val unterstuetzt = tabelle.alle().filter { it.unterstuetzt() }.map { it.id }.toSet()
        val ist: (KatalogId) -> Boolean? = { tabelle.finde(it)?.ist() }

        val b = SollAbgleich.bewerten(soll, ist, unterstuetzt)
        assertEquals(ids, b.abweichend)
        assertEquals(Auftrag.Abgleich(ids), b.auftrag)

        ids.forEach { assertTrue("${it.wert}", m(it.wert).setzen(true).isSuccess) }
        val danach = SollAbgleich.bewerten(soll, ist, unterstuetzt)
        assertTrue(danach.ruhig)
        assertNull(danach.auftrag)

        z.threadNetzwerkUnterstuetztWert = false
        z.appFunktionenUnterstuetztWert = false
        assertTrue("nicht unterstuetzte IDs zaehlen nie",
            SollAbgleich.bewerten(
                soll,
                ist,
                unterstuetzt - KatalogId("thread_network") - KatalogId("app_functions"),
            ).ruhig)
    }

    @Test
    fun `Lesefehler werden null, nie eine Ausnahme`() {
        z.lesenWirft = true
        // Merker gefüllt: auch die Zeit-Rücklesen laufen dann ins Leere (sonst fällt der Merker vor dem Gerät aus).
        merker.merker = setOf("auto_time", "auto_time_zone")
        tabelle.alle().filter { it.wirkung != Wirkungsart.APP_LOGIK }.forEach {
            assertNull("${it.id}", it.ist())
        }
    }
}

package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.os.UserManager
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.kern.modell.Updatefenster
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.plan.Planung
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
        assertEquals(64, tabelle.alle().size)
        assertEquals(Katalog.ids, tabelle.alle().map { it.id }.toSet())
        val je = tabelle.alle().groupingBy { it.wirkung }.eachCount()
        assertEquals(mapOf(Wirkungsart.RESTRIKTION to 25, Wirkungsart.KEYGUARD_BIT to 6,
            Wirkungsart.DPM_METHODE to 24, Wirkungsart.APP_LOGIK to 9), je)
    }

    @Test
    fun `E-65 Restriktion zu Katalog-ID fuer jede Restriktions-Massnahme`() {
        val restriktionen = tabelle.alle().filter { it.wirkung == Wirkungsart.RESTRIKTION }
        assertEquals(25, restriktionen.size)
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
        z.keyguard = DevicePolicyManager.KEYGUARD_DISABLE_WIDGETS_ALL
        m("biometric_lockdown").setzen(true)
        m("keyguard_disable_shortcuts").setzen(true)
        m("biometric_lockdown").setzen(false)
        assertEquals(
            DevicePolicyManager.KEYGUARD_DISABLE_WIDGETS_ALL or DevicePolicyManager.KEYGUARD_DISABLE_SHORTCUTS_ALL,
            z.keyguard,
        )
        z.keyguard = DevicePolicyManager.KEYGUARD_DISABLE_FINGERPRINT
        assertEquals("nur ein Teil der Biometrie-Bits ist nicht „an“", false, m("biometric_lockdown").ist())
    }

    @Test
    fun `F2 trust_agents_disabled setzt nur das Trust-Agent-Bit und laesst Biometrie und Fremdbits stehen`() {
        z.keyguard = DevicePolicyManager.KEYGUARD_DISABLE_BIOMETRICS or DevicePolicyManager.KEYGUARD_DISABLE_WIDGETS_ALL
        val t = m("trust_agents_disabled")
        assertEquals(false, t.ist())
        assertTrue(t.setzen(true).isSuccess)
        assertEquals(true, t.ist())
        assertEquals(true, m("biometric_lockdown").ist())
        assertTrue(t.setzen(false).isSuccess)
        assertEquals(false, t.ist())
        assertEquals(
            DevicePolicyManager.KEYGUARD_DISABLE_BIOMETRICS or DevicePolicyManager.KEYGUARD_DISABLE_WIDGETS_ALL,
            z.keyguard,
        )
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
    fun `Eingabeliste mit Freigabe, Ablehnung ohne Vorzustand bleibt unbegrenzt`() {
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
    fun `C-02 Ablehnung stellt den exakten Vorzustand wieder her, nie null`() {
        val vorher = Eingabelisten(listOf("org.alt.hilfe"), listOf("org.alt.tastatur"))
        z.eingabe = vorher
        z.eingabeAbgelehnt = true
        val r = m("accessibility_ime_allowlist").setzen(true)
        assertTrue(r.isFailure)
        assertTrue(r.exceptionOrNull()?.message.orEmpty().contains("Vorzustand wiederhergestellt"))
        assertEquals("strengere Liste bleibt, keine stille Lockerung", vorher, z.eingabe)
    }

    @Test
    fun `C-02 Teilerfolg - die schon uebernommene Bedienungshilfen-Liste wird zurueckgenommen`() {
        val vorher = Eingabelisten(listOf("org.alt.hilfe"), listOf("org.alt.tastatur"))
        z.eingabe = vorher
        z.eingabeTastaturAbgelehnt = true
        assertTrue(m("accessibility_ime_allowlist").setzen(true).isFailure)
        assertEquals(vorher, z.eingabe)
    }

    @Test
    fun `C-02 Vorzustand nicht lesbar - nichts wird veraendert`() {
        val vorher = Eingabelisten(listOf("org.alt.hilfe"), listOf("org.alt.tastatur"))
        z.eingabe = vorher
        z.lesenWirft = true
        assertTrue(m("accessibility_ime_allowlist").setzen(true).isFailure)
        z.lesenWirft = false
        assertEquals(vorher, z.eingabe)
    }

    @Test
    fun `C-10 Bedienungshilfen und Tastaturen haben getrennte Mengen`() {
        werte = Massnahmenwerte(
            eingabeFreigabe = setOf("org.beide"),
            bedienungshilfenFreigabe = setOf("org.hilfe"),
            tastaturFreigabe = setOf("org.tastatur"),
        )
        val e = m("accessibility_ime_allowlist")
        assertTrue(e.setzen(true).isSuccess)
        assertEquals(Eingabelisten(listOf("org.hilfe"), listOf("org.tastatur")), z.eingabe)
        assertEquals(true, e.ist())
        // eine Tastatur in der Bedienungshilfen-Liste (alter Stand, eine Menge) ist eine Abweichung
        z.eingabe = Eingabelisten(listOf("org.tastatur", "org.hilfe"), listOf("org.tastatur"))
        assertEquals(false, e.ist())
        // ohne eigene Mengen gilt die eine Freigabe für beide (Einstellungen kennen heute nur eine)
        werte = Massnahmenwerte(eingabeFreigabe = setOf("org.beide"))
        assertTrue(e.setzen(true).isSuccess)
        assertEquals(Eingabelisten(listOf("org.beide"), listOf("org.beide")), z.eingabe)
        assertEquals(true, e.ist())
    }

    @Test
    fun `C-01 FRP gilt nur mit genau den eingestellten Konten, eine Aenderung ist eine Abweichung`() {
        val f = m("frp_policy")
        assertTrue(f.setzen(true).isSuccess)
        assertEquals(true, f.ist())
        werte = werte.copy(frpKonten = listOf("123456", "654321"))
        assertEquals("neue Kontenliste, Gerät hat die alte", false, f.ist())
        assertTrue(f.setzen(true).isSuccess)
        assertEquals(listOf("123456", "654321"), z.frpKonten)
        assertEquals(true, f.ist())
        // Reihenfolge ist keine Abweichung
        werte = werte.copy(frpKonten = listOf("654321", "123456"))
        assertEquals(true, f.ist())
        // fremdes Konto am Gerät
        z.frpKonten = listOf("999")
        assertEquals(false, f.ist())
    }

    @Test
    fun `C-01 FRP ohne Konto-ID wird nie eingeschaltet`() {
        werte = werte.copy(frpKonten = emptyList())
        assertTrue(m("frp_policy").setzen(true).isFailure)
        assertFalse(z.frp)
        assertTrue(m("frp_policy").setzen(false).isSuccess)
    }

    @Test
    fun `C-01 geaenderte Konten ergeben im Plan einen Geraeteschritt`() {
        val f = m("frp_policy")
        f.setzen(true)
        werte = werte.copy(frpKonten = listOf("777"))
        val frp = KatalogId("frp_policy")
        val soll = Soll(Richtlinienwahl(stufe = null, ein = setOf(frp)), setOf(frp))
        val plan = Planung.planen(
            Auftrag.Einzeln(frp, true, Herkunft.OBERFLAECHE),
            soll,
            { id -> tabelle.finde(id)?.ist() },
            setOf(frp),
            frpKonten = 1,
        )
        assertEquals(1, plan.schritte.size)
        assertTrue(plan.schritte.single().geraetNoetig)
    }

    @Test
    @Suppress("DEPRECATION") // DISALLOW_ADD_MANAGED_PROFILE: wie in Massnahmen bewusst weiter gesetzt
    fun `C-06 add_user sperrt auch Profiltypen, ohne neue Katalog-ID`() {
        val a = m("add_user")
        assertTrue(a.setzen(true).isSuccess)
        assertEquals(
            setOf(
                UserManager.DISALLOW_ADD_USER,
                UserManager.DISALLOW_ADD_MANAGED_PROFILE,
                "no_add_clone_profile",
                UserManager.DISALLOW_ADD_PRIVATE_PROFILE,
            ),
            z.restriktionen,
        )
        assertEquals(true, a.ist())
        assertEquals(KatalogId("add_user"), tabelle.idFuerRestriktion("no_add_private_profile"))
        assertEquals(KatalogId("add_user"), tabelle.idFuerRestriktion("no_add_clone_profile"))
        assertEquals(KatalogId("add_user"), tabelle.idFuerRestriktion("no_add_managed_profile"))
        // Altstand (nur add_user) ist „aus“ ⇒ der Abgleich ergänzt die Profil-Sperren
        z.restriktionen.clear()
        z.restriktionen += UserManager.DISALLOW_ADD_USER
        assertEquals(false, a.ist())
        assertTrue(a.setzen(false).isSuccess)
        assertTrue(z.restriktionen.isEmpty())
    }

    @Test
    fun `P-05 private_dns_enforced setzt auch die Sperre der Einstellung`() {
        val d = m("private_dns_enforced")
        assertTrue(d.setzen(true).isSuccess)
        assertTrue(UserManager.DISALLOW_CONFIG_PRIVATE_DNS in z.restriktionen)
        assertEquals(true, d.ist())
        assertEquals(
            KatalogId("private_dns_enforced"),
            tabelle.idFuerRestriktion(UserManager.DISALLOW_CONFIG_PRIVATE_DNS),
        )
        // Sperre fehlt (Nutzer-/Fremdstand) ⇒ Abweichung, der Abgleich setzt sie wieder
        z.restriktionen -= UserManager.DISALLOW_CONFIG_PRIVATE_DNS
        assertEquals(false, d.ist())
        assertTrue(d.setzen(false).isSuccess)
        assertTrue(UserManager.DISALLOW_CONFIG_PRIVATE_DNS !in z.restriktionen)
        assertEquals(DevicePolicyManager.PRIVATE_DNS_MODE_OPPORTUNISTIC, z.dns)
    }

    @Test
    fun `P-05 Verbindungstest scheitert - keine Sperre gesetzt`() {
        z.dnsCode = DevicePolicyManager.PRIVATE_DNS_SET_ERROR_HOST_NOT_SERVING
        assertTrue(m("private_dns_enforced").setzen(true).isFailure)
        assertTrue(UserManager.DISALLOW_CONFIG_PRIVATE_DNS !in z.restriktionen)
    }

    @Test
    fun `P-06 Rollback-Guard gilt nur im Netz des Zuruecksetzens`() {
        val zeit = 1_000_000L
        z.netzKennungWert = "wlan-2"
        val t = Massnahmentabelle(z, { werte }, merker, laufMs = { zeit })
        val dns = checkNotNull(t.finde(KatalogId("private_dns_enforced")))
        merker.merker = setOf(DnsRollbackMerker.eintrag("dns.quad9.net", zeit - 1_000L, 1L, -1L, "wlan-1"))
        assertTrue("anderes Netz: kein Guard", dns.setzen(true).isSuccess)
        merker.merker = setOf(DnsRollbackMerker.eintrag("dns.quad9.net", zeit - 1_000L, 1L, -1L, "wlan-2"))
        assertTrue("selbes Netz: Guard", dns.setzen(true).isFailure)
        z.netzKennungWert = null
        merker.merker = setOf(DnsRollbackMerker.eintrag("dns.quad9.net", zeit - 1_000L, 1L, -1L, "wlan-1"))
        assertTrue("Kennung unbekannt: Guard gilt", dns.setzen(true).isFailure)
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
    fun `Anzeige - Organisationsname und Sperrbildschirm-Text setzen genau den Soll-Wert, leer ist Systemstandard`() {
        werte = werte.copy(organisationsname = "Familie Muster", sperrbildschirmText = "Gefunden?\nBitte melden.")
        val name = m("organization_name")
        val text = m("lockscreen_info")
        assertEquals("ohne Wunsch nie an", false, name.ist())
        assertTrue(name.setzen(true).isSuccess)
        assertTrue(text.setzen(true).isSuccess)
        assertEquals("Familie Muster", z.orgName)
        assertEquals("Gefunden?\nBitte melden.", z.sperrText)
        assertEquals(setOf("organization_name", "lockscreen_info"), merker.merker)
        assertEquals(true, name.ist())
        assertEquals(true, text.ist())

        // Neuer Soll-Wert: das Gerät hat noch den alten ⇒ „aus“ (Abweichung), erneutes Setzen übernimmt ihn.
        werte = werte.copy(organisationsname = "Büro Muster")
        assertEquals(false, name.ist())
        assertTrue(name.setzen(true).isSuccess)
        assertEquals("Büro Muster", z.orgName)
        assertEquals(true, name.ist())

        // Leerer Soll-Wert (zurücksetzen, ID bleibt im Soll): Systemstandard = null am Gerät, Rücklesen „an“.
        werte = werte.copy(organisationsname = "", sperrbildschirmText = "")
        assertEquals(false, name.ist())
        assertTrue(name.setzen(true).isSuccess)
        assertNull(z.orgName)
        assertEquals(true, name.ist())
        assertTrue(text.setzen(true).isSuccess)
        assertNull(z.sperrText)
        assertEquals(true, text.ist())

        // Aus: Systemstandard, Merker fällt.
        werte = werte.copy(organisationsname = "Familie Muster")
        assertTrue(name.setzen(true).isSuccess)
        assertTrue(name.setzen(false).isSuccess)
        assertNull(z.orgName)
        assertEquals(setOf("lockscreen_info"), merker.merker)
        assertEquals(false, name.ist())
    }

    @Test
    fun `Anzeige - Leer und null sind am Geraet dasselbe, fremder Wert ist Abweichung`() {
        merker.merker = setOf("organization_name", "lockscreen_info")
        z.orgName = ""
        z.sperrText = null
        assertEquals(true, m("organization_name").ist())
        assertEquals(true, m("lockscreen_info").ist())
        z.orgName = "Fremd"
        z.sperrText = "Fremd"
        assertEquals(false, m("organization_name").ist())
        assertEquals(false, m("lockscreen_info").ist())
    }

    @Test
    fun `Anzeige - Fehler beim Setzen ist ein Fehlschlag, nie eine Ausnahme, und der Text steht in keiner Meldung`() {
        werte = werte.copy(organisationsname = "Geheimname")
        merker.wirft = true
        val r = m("organization_name").setzen(true)
        assertTrue(r.isFailure)
        assertFalse(r.exceptionOrNull()?.message.orEmpty().contains("Geheimname"))
        assertNull(m("organization_name").ist())
        merker.wirft = false
        assertTrue(m("organization_name").setzen(true).isSuccess)
        // Android lehnt ab (kein Device Owner): SecurityException ⇒ Fehlschlag, Merker bleibt als Wunsch stehen
        // (der Soll-Abgleich versucht es später erneut; ein „an“ ohne Rücklesen gibt es nicht).
        val z2 = object : DpmZugriff by z {
            override fun organisationsnameSetzen(name: String?) = throw SecurityException("kein Device Owner")
        }
        val t2 = Massnahmentabelle(z2, { werte }, merker, laufMs = { 1_000_000 })
        assertTrue(checkNotNull(t2.finde(KatalogId("organization_name"))).setzen(true).isFailure)
        z.orgName = null
        assertEquals(false, checkNotNull(t2.finde(KatalogId("organization_name"))).ist())
    }

    @Test
    fun `Soll-Abgleich stellt den Anzeigetext wieder her, wenn er am Geraet abweicht`() {
        werte = werte.copy(organisationsname = "Familie Muster", sperrbildschirmText = "Bitte zurückgeben")
        val ids = setOf(KatalogId("organization_name"), KatalogId("lockscreen_info"))
        val soll = Soll(Richtlinienwahl(stufe = null, ein = ids), ids)
        val unterstuetzt = tabelle.alle().filter { it.unterstuetzt() }.map { it.id }.toSet()
        val ist: (KatalogId) -> Boolean? = { tabelle.finde(it)?.ist() }
        ids.forEach { assertTrue(m(it.wert).setzen(true).isSuccess) }
        assertTrue(SollAbgleich.bewerten(soll, ist, unterstuetzt).ruhig)

        z.orgName = "Fremd"
        z.sperrText = null
        val b = SollAbgleich.bewerten(soll, ist, unterstuetzt)
        assertEquals(ids, b.abweichend)
        assertEquals(Auftrag.Abgleich(ids), b.auftrag)
        ids.forEach { assertTrue(m(it.wert).setzen(true).isSuccess) }
        assertEquals("Familie Muster", z.orgName)
        assertEquals("Bitte zurückgeben", z.sperrText)
        assertTrue(SollAbgleich.bewerten(soll, ist, unterstuetzt).ruhig)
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

    /** Guard über Neustarts (Befund 2): Merker mit Wanduhr und Boot-Zähler, Uhren und Boot frei wählbar. */
    private fun guardVerweigert(
        eintrag: String,
        lauf: Long,
        wand: Long,
        boot: Long,
    ): Boolean {
        z.bootZaehlerWert = boot
        val t = Massnahmentabelle(z, { werte }, merker, laufMs = { lauf }, wandMs = { wand })
        merker.merker = setOf(eintrag)
        werte = werte.copy(dnsHost = "dns.example.org")
        return checkNotNull(t.finde(KatalogId("private_dns_enforced"))).setzen(true).isFailure
    }

    @Test
    fun `Rollback-Guard - derselbe Boot entscheidet die Laufuhr, Wanduhr-Vorstellen umgeht ihn nicht`() {
        val frist = Massnahmentabelle.DNS_ROLLBACK_FRIST_MS
        val e = DnsRollbackMerker.eintrag("dns.example.org", laufMs = 5_000_000, wandMs = 1_700_000_000_000, boot = 7)
        // 1 h später auf der Laufuhr, Wanduhr 30 h vorgestellt: bleibt gesperrt.
        assertTrue(guardVerweigert(e, 5_000_000 + 3_600_000, 1_700_000_000_000 + 30 * 3_600_000, boot = 7))
        // Nach der Frist auf der Laufuhr: frei – auch wenn die Wanduhr zurückgestellt wurde.
        assertFalse(guardVerweigert(e, 5_000_000 + frist + 1, 1_700_000_000_000 - 1_000_000, boot = 7))
        // Laufuhr „rückwärts“ im selben Boot ist unmöglich ⇒ fail-safe gesperrt.
        assertTrue(guardVerweigert(e, 1_000_000, 1_700_000_000_000, boot = 7))
    }

    @Test
    fun `Rollback-Guard - nach Neustart entscheidet die Wanduhr, im Zweifel gesperrt (Bugfind Laufuhr-Reset)`() {
        val frist = Massnahmentabelle.DNS_ROLLBACK_FRIST_MS
        val wand0 = 1_700_000_000_000
        val e = DnsRollbackMerker.eintrag("dns.example.org", laufMs = 50_000_000, wandMs = wand0, boot = 7)
        // Neuer Boot, Laufuhr kleiner als im Merker (früher: „negativ ⇒ abgelaufen“): 1 h später ⇒ gesperrt.
        assertTrue(guardVerweigert(e, 60_000, wand0 + 3_600_000, boot = 8))
        // Neuer Boot, 25 h später laut Wanduhr ⇒ frei.
        assertFalse(guardVerweigert(e, 60_000, wand0 + frist + 1, boot = 8))
        // Wanduhr vor den Merker zurückgestellt ⇒ fail-safe gesperrt.
        assertTrue(guardVerweigert(e, 60_000, wand0 - 10_000_000, boot = 8))
        // Boot-Zähler unbekannt: Laufuhr zurückgesetzt, Wanduhr 25 h später ⇒ frei; 1 h später ⇒ gesperrt.
        assertFalse(guardVerweigert(e, 60_000, wand0 + frist + 1, boot = -1))
        assertTrue(guardVerweigert(e, 60_000, wand0 + 3_600_000, boot = -1))
    }

    @Test
    fun `Rollback-Guard - Boot unbekannt und Laufuhr fristnah aber Wanduhr weit - im Zweifel gesperrt`() {
        val wand0 = 1_700_000_000_000
        val e = DnsRollbackMerker.eintrag("dns.example.org", laufMs = 1_000_000, wandMs = wand0, boot = -1)
        assertTrue(guardVerweigert(e, 2_000_000, wand0 + 40 * 3_600_000, boot = -1))
    }

    @Test
    fun `Rollback-Guard - Altformat ohne Wanduhr bleibt auf der Laufuhr, negativ gilt als abgelaufen`() {
        assertTrue(guardVerweigert("dns_rollback:dns.example.org:900000", 1_000_000, 1_700_000_000_000, boot = 3))
        assertFalse(guardVerweigert("dns_rollback:dns.example.org:90000000", 1_000_000, 1_700_000_000_000, boot = 3))
        assertFalse(guardVerweigert("dns_rollback:dns.example.org:kaputt", 1_000_000, 1_700_000_000_000, boot = 3))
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
        merker.merker = setOf("auto_time", "auto_time_zone", "organization_name", "lockscreen_info")
        tabelle.alle().filter { it.wirkung != Wirkungsart.APP_LOGIK }.forEach {
            assertNull("${it.id}", it.ist())
        }
    }
}

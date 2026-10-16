package de.ble1st.vigil.kern.katalog

import de.ble1st.vigil.kern.modell.Ebene
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefregel
import de.ble1st.vigil.kern.modell.Risiko
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.kern.ports.Massnahmenluecken
import de.ble1st.vigil.kern.pruefstelle.Relevanz
import de.ble1st.vigil.testing.FakeMassnahme
import de.ble1st.vigil.testing.FakeMassnahmen
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KatalogTest {
    @Test
    fun `Zahlen laut Plan - 33 Kern, 11 Zusatz, hoechstens 20 Experte`() {
        assertEquals(KERN, Katalog.auf(Ebene.KERN).size)
        assertEquals(ZUSATZ, Katalog.auf(Ebene.ZUSATZ).size)
        assertEquals(EXPERTE, Katalog.auf(Ebene.EXPERTE).size)
        assertTrue(Katalog.auf(Ebene.EXPERTE).size <= Katalog.EXPERTE_HOECHSTENS)
        assertEquals(KERN + ZUSATZ + EXPERTE, Katalog.alle.size)
    }

    @Test
    fun `IDs sind eindeutig`() {
        assertEquals(Katalog.alle.size, Katalog.ids.size)
    }

    @Test
    fun `die Experte-Eintraege sind da (Plan 4_1, Konzept 2_2, Bericht V-04, V-06, V-07, 0_9_7)`() {
        val erwartet = ids(
            "wifi_state", "bluetooth", "thread_network", "install_apps", "uninstall_apps", "apps_control",
            "app_functions", "config_date_time", "auto_time", "auto_time_zone",
            "permission_policy_auto_deny", "network_logging", "daily_reboot", "usb_data_signaling", "safe_boot",
            "private_dns_enforced", "location_enforce", "required_password_complexity",
            "organization_name", "lockscreen_info",
        )
        assertEquals(erwartet, Katalog.auf(Ebene.EXPERTE))
    }

    @Test
    fun `V-04 - thread_network ist Experte-Restriktion ohne Aussperr-Relevanz`() {
        val t = checkNotNull(Katalog.finde(KatalogId("thread_network")))
        assertEquals(Zuordnung.EXPERTE, t.zuordnung)
        assertEquals(Wirkungsart.RESTRIKTION, t.wirkung)
        assertEquals(Risiko.KOMFORTVERLUST, t.risiko)
        assertTrue(t.pruefregeln.isEmpty())
        assertFalse(t.aussperrRelevant)
    }

    @Test
    fun `V-07 - auto_time_zone ist Experte-DPM-Methode ohne Aussperr-Relevanz`() {
        val t = checkNotNull(Katalog.finde(KatalogId("auto_time_zone")))
        assertEquals(Zuordnung.EXPERTE, t.zuordnung)
        assertEquals(Wirkungsart.DPM_METHODE, t.wirkung)
        assertEquals(Risiko.EMPFOHLEN, t.risiko)
        assertTrue(t.pruefregeln.isEmpty())
        assertFalse(t.aussperrRelevant)
    }

    @Test
    fun `V-06 - app_functions ist Experte-DPM-Methode ohne Aussperr-Relevanz`() {
        val t = checkNotNull(Katalog.finde(KatalogId("app_functions")))
        assertEquals(Zuordnung.EXPERTE, t.zuordnung)
        assertEquals(Wirkungsart.DPM_METHODE, t.wirkung)
        assertEquals(Risiko.KOMFORTVERLUST, t.risiko)
        assertTrue(t.pruefregeln.isEmpty())
        assertFalse(t.aussperrRelevant)
    }

    @Test
    fun `0_9_7 - organization_name und lockscreen_info sind Experte-DPM-Methoden, kosmetisch und nie aussperrend`() {
        listOf("organization_name", "lockscreen_info").forEach { id ->
            val t = checkNotNull(Katalog.finde(KatalogId(id))) { id }
            assertEquals(Zuordnung.EXPERTE, t.zuordnung, id)
            assertEquals(Wirkungsart.DPM_METHODE, t.wirkung, id)
            assertEquals(Risiko.EMPFOHLEN, t.risiko, id)
            assertTrue(t.pruefregeln.isEmpty(), id)
            assertFalse(t.aussperrRelevant, id)
            assertFalse(t.brauchtKonto, id)
        }
        // Der Katalog ist nach den beiden neuen Anzeige-IDs genau an der Experte-Grenze (E-10).
        assertEquals(Katalog.EXPERTE_HOECHSTENS, Katalog.auf(Ebene.EXPERTE).size)
    }

    @Test
    fun `Feature-Recherche N2 bis N21 - Zuordnung, Wirkung, Risiko, nie aussperr-relevant`() {
        val erwartet = mapOf(
            "content_capture_disabled" to Triple(Zuordnung.ALLTAG, Wirkungsart.RESTRIKTION, Risiko.EMPFOHLEN),
            "backup_service_disabled" to Triple(Zuordnung.ALLTAG, Wirkungsart.DPM_METHODE, Risiko.EMPFOHLEN),
            "default_apps_locked" to Triple(Zuordnung.FESTUNG, Wirkungsart.RESTRIKTION, Risiko.EMPFOHLEN),
            "vpn_config_locked" to Triple(Zuordnung.FESTUNG, Wirkungsart.RESTRIKTION, Risiko.KOMFORTVERLUST),
            "network_reset_locked" to Triple(Zuordnung.FESTUNG, Wirkungsart.RESTRIKTION, Risiko.EMPFOHLEN),
            "sim_globally_locked" to Triple(Zuordnung.FESTUNG, Wirkungsart.RESTRIKTION, Risiko.KOMFORTVERLUST),
            "screen_capture_disabled" to Triple(Zuordnung.UNTERWEGS, Wirkungsart.DPM_METHODE, Risiko.KOMFORTVERLUST),
            "nearfield_radio_disabled" to Triple(Zuordnung.UNTERWEGS, Wirkungsart.RESTRIKTION, Risiko.KOMFORTVERLUST),
            "add_wifi_config_locked" to Triple(Zuordnung.UNTERWEGS, Wirkungsart.RESTRIKTION, Risiko.KOMFORTVERLUST),
            "keyguard_secure_notifications_disabled" to
                Triple(Zuordnung.UNTERWEGS, Wirkungsart.KEYGUARD_BIT, Risiko.KOMFORTVERLUST),
        )
        erwartet.forEach { (id, z) ->
            val t = checkNotNull(Katalog.finde(KatalogId(id))) { id }
            assertEquals(z, Triple(t.zuordnung, t.wirkung, t.risiko), id)
            assertTrue(t.pruefregeln.isEmpty(), id)
            assertFalse(t.aussperrRelevant, id)
            assertFalse(t.brauchtKonto, id)
        }
        assertEquals(ALLTAG, Katalog.mit(Zuordnung.ALLTAG).size)
        assertEquals(FESTUNG, Katalog.mit(Zuordnung.FESTUNG).size)
        assertEquals(EINZELSCHALTER, Katalog.mit(Zuordnung.EINZELSCHALTER).size)
        assertEquals(ZUSATZ, Katalog.mit(Zuordnung.UNTERWEGS).size)
        assertEquals(KERN, ALLTAG + FESTUNG + EINZELSCHALTER)
    }

    @Test
    fun `jede relevante ID ausser den reinen Laufzeit-Restriktionen steht im Katalog`() {
        val nurLaufzeit = ids("airplane_mode", "cellular_config")
        assertEquals(Relevanz.AUSSPERR_RELEVANT - nurLaufzeit, Relevanz.AUSSPERR_RELEVANT intersect Katalog.ids)
        nurLaufzeit.forEach { assertTrue(Katalog.finde(it) == null) { "$it darf keine Katalog-ID sein" } }
    }

    @Test
    fun `Pruefregeln am Eintrag passen zur Relevanz`() {
        for (r in Katalog.alle) {
            assertEquals(Relevanz.regelnFuer(r.id), r.pruefregeln, "${r.id}")
            assertEquals(Relevanz.istRelevant(r.id), r.aussperrRelevant, "${r.id}")
        }
        val aussperrRegeln = setOf(Pruefregel.L1_TRIO, Pruefregel.L1_ADB, Pruefregel.L3_PAKETE, Pruefregel.L4_EINGABE)
        Katalog.alle.filter { it.pruefregeln.any(aussperrRegeln::contains) }.forEach {
            assertEquals(Risiko.AUSSPERRGEFAHR, it.risiko, "${it.id}")
        }
    }

    @Test
    fun `Einschalten verschaerft bei jeder ID`() {
        assertTrue(Katalog.alle.all { it.einschaltenVerschaerft })
    }

    @Test
    fun `nur frp_policy braucht ein Konto`() {
        assertEquals(listOf(KatalogId("frp_policy")), Katalog.alle.filter { it.brauchtKonto }.map { it.id })
    }

    @Test
    fun `jede Katalog-ID hat genau eine Massnahme`() {
        assertTrue(Massnahmenluecken.pruefen(FakeMassnahmen()).vollstaendig)
    }

    @Test
    fun `Massnahmen-Pruefung findet Luecken, Doppelte, Fremde und falsche Wirkung`() {
        val liste = FakeMassnahmen().liste.toMutableList()
        val entfernt = liste.removeAt(0).id
        liste += FakeMassnahme(KatalogId("debugging"), Wirkungsart.RESTRIKTION)
        liste += FakeMassnahme(KatalogId("mte"), Wirkungsart.DPM_METHODE)
        liste[liste.indexOfFirst { it.id == KatalogId("security_logging") }] =
            FakeMassnahme(KatalogId("security_logging"), Wirkungsart.APP_LOGIK)
        val l = Massnahmenluecken.pruefen(FakeMassnahmen(liste))
        assertFalse(l.vollstaendig)
        assertEquals(setOf(entfernt), l.ohneMassnahme)
        assertEquals(ids("debugging"), l.doppelt)
        assertEquals(ids("mte"), l.ohneKatalog)
        assertEquals(ids("security_logging"), l.falscheWirkung)
    }

    private companion object {
        const val KERN = 33
        const val ZUSATZ = 11
        const val EXPERTE = 20
        const val ALLTAG = 18
        const val FESTUNG = 13
        const val EINZELSCHALTER = 2
    }
}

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
    fun `Zahlen laut Plan - 26 Kern, 7 Zusatz, hoechstens 20 Experte`() {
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
    fun `die Experte-Eintraege sind da (Plan 4_1, Konzept 2_2, Bericht V-04, V-06, V-07)`() {
        val erwartet = ids(
            "wifi_state", "bluetooth", "thread_network", "install_apps", "uninstall_apps", "apps_control",
            "app_functions", "config_date_time", "auto_time", "auto_time_zone",
            "permission_policy_auto_deny", "network_logging", "daily_reboot", "usb_data_signaling", "safe_boot",
            "private_dns_enforced", "location_enforce", "required_password_complexity",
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
        const val KERN = 26
        const val ZUSATZ = 7
        const val EXPERTE = 18
    }
}

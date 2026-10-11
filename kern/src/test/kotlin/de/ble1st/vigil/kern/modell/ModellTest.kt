package de.ble1st.vigil.kern.modell

import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModellTest {
    @Test
    fun `Katalog-ID nimmt nur kleine Bezeichner`() {
        assertEquals("usb_otg", KatalogId("usb_otg").toString())
        listOf("", "USB", "1usb", "usb-otg", "usb otg").forEach { w ->
            assertThrows(IllegalArgumentException::class.java) { KatalogId(w) }
        }
    }

    @Test
    fun `Plan schaltet erst ab, dann ein, sortiert`() {
        val p = Plan.diff(ids("b", "z", "c"), ids("c", "a", "y"))
        assertEquals(
            listOf(
                Schritt(KatalogId("b"), false), Schritt(KatalogId("z"), false),
                Schritt(KatalogId("a"), true), Schritt(KatalogId("y"), true),
            ),
            p.schritte,
        )
        assertFalse(p.istLockerung)
        assertTrue(Plan(ids("a"), emptySet()).istLockerung)
        assertThrows(IllegalArgumentException::class.java) { Plan(ids("a"), ids("a")) }
    }

    @Test
    fun `Nachweis verraet in toString nichts`() {
        val n = PinNachweis(ids("debugging"), 1, 2, epoche = 3, nummer = 4, unmittelbar = true)
        assertEquals("PinNachweis(…)", n.toString())
        assertEquals(30_000L, PinNachweis.GUELTIG_MS)
    }

    @Test
    fun `nur die Oberflaeche darf abschwaechen und zeigt Dialoge, Kachel nur mit Nachweis (E-23)`() {
        assertEquals(listOf(Herkunft.OBERFLAECHE), Herkunft.entries.filter { it.darfAbschwaechen })
        assertEquals(listOf(Herkunft.OBERFLAECHE), Herkunft.entries.filter { it.dialog })
        assertEquals(listOf(Herkunft.OBERFLAECHE, Herkunft.KACHEL), Herkunft.entries.filter { it.nachweisPflicht })
    }

    @Test
    fun `Richtlinienzustand trennt fehlend, zuviel und unbekannt`() {
        val ist = Ist(
            mapOf(KatalogId("a") to false, KatalogId("b") to true, KatalogId("c") to null, KatalogId("d") to true),
        )
        val z = Richtlinienzustand(soll = ids("a", "c", "d"), ist = ist, geprueft = ids("a", "b", "c", "d"))
        assertEquals(ids("a"), z.fehlt)
        assertEquals(ids("b"), z.zuviel)
        assertEquals(ids("c"), z.unbekannt)
        assertFalse(z.stimmt)
        assertEquals(ids("b", "d"), ist.aktiv)
    }

    @Test
    fun `Fakten lehnen negative Zaehler ab`() {
        assertThrows(IllegalArgumentException::class.java) { Beispiele.fakten().copy(codesUebrig = -1) }
        assertThrows(IllegalArgumentException::class.java) { Beispiele.fakten().copy(frpKonten = -1) }
    }

    @Test
    fun `Wort-Codes sind genau L1 Trio, L1 ADB und L7-Sperre`() {
        assertEquals(
            setOf(Pruefcode.L1_TRIO_BESTAETIGEN, Pruefcode.L1_ADB_BESTAETIGEN, Pruefcode.L7_INSTALL_SPERRE),
            Pruefcode.entries.filter { it.verlangtWort }.toSet(),
        )
    }

    @Test
    fun `Bekannte DNS-Anbieter sind gueltige Hosts, der Standard ist dabei`() {
        assertTrue(Einstellwerte.DNS_ANBIETER.isNotEmpty())
        assertTrue(Einstellwerte.DNS_ANBIETER.all { Einstellwerte.hostGueltig(it.host) })
        assertEquals(Einstellwerte.DNS_ANBIETER.map { it.host }.toSet().size, Einstellwerte.DNS_ANBIETER.size)
        assertTrue(Einstellwerte.istBekannterDnsHost(Einstellwerte().dnsHost))
        assertTrue(Einstellwerte.istBekannterDnsHost("dns.google"))
        assertFalse(Einstellwerte.istBekannterDnsHost("dns.example.org"))
        assertFalse(Einstellwerte.istBekannterDnsHost("DNS.QUAD9.NET"))
    }
}

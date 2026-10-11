package de.ble1st.vigil.kern.protokoll

import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** #58 Netzprotokoll (E-14): Aufbewahrung ≤ 7 Tage, Obergrenzen, Zusammenfassen. */
class NetzprotokollTest {
    private val jetzt = 1_800_000_000_000L
    private val tag = 24L * 60 * 60 * 1000

    private val eintrag = arbitrary {
        Netzeintrag(
            t = jetzt - Arb.long(-tag..20 * tag).bind(),
            paket = "app${Arb.int(0..3).bind()}",
            art = if (Arb.int(0..1).bind() == 0) Netzeintrag.DNS else Netzeintrag.VERBINDUNG,
            ziel = "ziel${Arb.int(0..5).bind()}",
            port = Arb.int(0..2).bind().takeIf { it > 0 }?.let { 443 },
        )
    }

    /** **PN-L1:** nach der Bereinigung kein Eintrag älter als 7 Tage; Obergrenzen eingehalten; neueste bleiben. */
    @Test
    fun `PN-L1 nach Bereinigung nichts aelter als 7 Tage, Obergrenzen eingehalten`() =
        fuerAlle(Arb.list(eintrag, 0..300), Arb.int(1..400)) { alle, groesse ->
            val b = Netzprotokoll.bereinigen(alle, jetzt) { groesse * 1000 }
            assertTrue(b.all { it.t >= jetzt - Netzprotokoll.AUFBEWAHRUNG_MS })
            assertTrue(b.size <= Netzprotokoll.HOECHST_EINTRAEGE)
            assertTrue(b.size.toLong() * groesse * 1000 <= Netzprotokoll.HOECHST_BYTES)
            assertEquals(b.sortedBy { it.t }, b)
            val frisch = alle.filter { it.t >= jetzt - Netzprotokoll.AUFBEWAHRUNG_MS }
            if (b.size == frisch.size) assertEquals(frisch.sortedBy { it.t }.map { it.t }, b.map { it.t })
        }

    @Test
    fun `Aufbewahrung ist hart sieben Tage`() {
        assertEquals(7, Netzprotokoll.AUFBEWAHRUNG_TAGE)
        val acht = Netzeintrag(jetzt - 8 * tag, "a", Netzeintrag.DNS, "x")
        val sechs = Netzeintrag(jetzt - 6 * tag, "a", Netzeintrag.DNS, "x")
        assertEquals(listOf(sechs), Netzprotokoll.bereinigen(listOf(acht, sechs), jetzt))
    }

    @Test
    fun `Zukunfts-Obergrenze - nichts jenseits jetzt + ein Tag (Bugfind N19)`() {
        val grenze = jetzt + Netzprotokoll.TAG_MS
        val drin = Netzeintrag(grenze, "a", Netzeintrag.DNS, "x")
        val draussen = Netzeintrag(grenze + 1, "a", Netzeintrag.DNS, "x")
        assertEquals(listOf(drin), Netzprotokoll.bereinigen(listOf(drin, draussen), jetzt))
        // Eine vorgestellte Uhr hält alte Einträge nicht über die Aufbewahrung hinaus am Leben.
        val acht = Netzeintrag(jetzt - 8 * tag, "a", Netzeintrag.DNS, "x")
        assertTrue(Netzprotokoll.bereinigen(listOf(acht), jetzt + 30 * tag).isEmpty())
    }

    @Test
    fun `gleiche Anfragen binnen 10 min werden gefaltet`() {
        val e = Netzeintrag(jetzt, "a", Netzeintrag.DNS, "x.de")
        val f = Netzprotokoll.falten(listOf(e, e.copy(t = jetzt + 60_000), e.copy(t = jetzt + 11 * 60_000)))
        assertEquals(listOf(2, 1), f.map { it.anzahl })
        assertEquals(jetzt + 60_000, f.first().bisMs)
    }
}

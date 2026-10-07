package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakeZufall
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** PF8 Bremse, PF9 Codes (je 2 000 Fälle, fester Startwert). */
class SicherheitEigenschaftenTest {
    @Test
    fun `PF8 PinBremse monoton und gedeckelt`() = fuerAlle(Arb.int(0..1_000), Arb.int(0..10)) { n, frei ->
        val d = PinBremse.sperrdauer(n, frei)
        assertTrue(d in 0..PinBremse.HOECHSTE_SPERRE_MS)
        assertTrue(PinBremse.sperrdauer(n + 1, frei) >= d)
    }

    @Test
    fun `PF8 Rest nie ueber der Obergrenze, Zaehler faellt nur durch Erfolg`() =
        fuerAlle(Arb.list(Arb.int(0..4), 1..40), Arb.long(-1_000_000_000L..1_000_000_000L)) { ereignisse, sprung ->
            var jetzt = Zeitpunkt(1_800_000_000_000L, 1_000_000L, 1)
            var s = Bremsstand()
            for (e in ereignisse) {
                val vorher = s.fehlversuche
                when (e) {
                    0 -> s = PinBremse.fehlversuch(s, jetzt)
                    1 -> jetzt = jetzt.copy(wandMs = jetzt.wandMs + 20_000, laufMs = jetzt.laufMs + 20_000)
                    2 -> jetzt = jetzt.copy(wandMs = jetzt.wandMs + sprung)
                    3 -> jetzt = Zeitpunkt(jetzt.wandMs + 5_000, 100L, jetzt.boot + 1)
                    else -> s = PinBremse.pruefen(s, jetzt).stand
                }
                val rest = PinBremse.pruefen(s, jetzt).restMs
                assertTrue(rest in 0..PinBremse.HOECHSTE_SPERRE_MS) { "Rest $rest" }
                assertTrue(rest <= s.dauerMs)
                assertTrue(s.fehlversuche >= vorher)
            }
        }

    @Test
    fun `PF9 jeder Code ist genau einmal verbrauchbar`() {
        val pfeffer = FakePfeffer()
        val zufall = FakeZufall(11)
        val codes = Wiederherstellungscodes.erzeugen(zufall)
        val start = Wiederherstellungscodes.hashen(codes, zufall, pfeffer, iterationen = 1_000)!!
        val fremd = listOf("ABCD-EFGH", "2345-6789", "ZZZZ-ZZZZ")
        fuerAlle(Arb.list(Arb.int(0..7), 1..4)) { versuche ->
            var satz = start
            val verbraucht = mutableSetOf<Int>()
            for (v in versuche) {
                val eingabe = if (v < codes.size) codes[v] else fremd[v - codes.size]
                val p = Wiederherstellungscodes.pruefen(eingabe.toCharArray(), satz, pfeffer)
                val darf = v < codes.size && v !in verbraucht
                assertEquals(if (darf) Pinpruefung.PASST else Pinpruefung.PASST_NICHT, p.ergebnis) { "Versuch $v" }
                assertEquals(satz.uebrig - if (darf) 1 else 0, p.satz.uebrig)
                if (darf) verbraucht += v
                satz = p.satz
            }
        }
    }
}

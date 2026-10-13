package de.ble1st.vigil.kern.frist

import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Eigenschaften der Zeitregel (F1): Keine Uhrenmanipulation und kein Neustart verlängert eine Frist; im Zweifel ist
 * sie früher abgelaufen. Je 2 000 Fälle, fester Startwert.
 */
class FristzeitEigenschaftenTest {
    private val laufStart = 1_000L
    private val wandStart = 50_000_000L
    private val boot = 3L

    private fun eintrag(fristMs: Long) = Fristeintrag(
        nr = 1L,
        ids = ids("credentials"),
        vorher = Richtlinienwahl(stufe = null, ein = ids("credentials")),
        nachher = Richtlinienwahl(stufe = null),
        fristMs = fristMs,
        laufMs = laufStart,
        wandMs = wandStart,
        boot = boot,
    )

    private val fristen = Arb.element(Frist.entries)
    private val dauern = Arb.long(0L, 3L * Frist.HOECHSTENS_MS)
    private val versatz = Arb.long(-3L * Frist.HOECHSTENS_MS, 3L * Frist.HOECHSTENS_MS)

    @Test
    fun `Z1 keine Wanduhr verlaengert ueber die Laufuhr hinaus`() =
        fuerAlle(fristen, dauern, versatz) { f, lauf, wand ->
            val e = eintrag(f.ms)
            val rest = Fristzeit.restMs(e, Fristzeit.Zeitpunkt(laufStart + lauf, wandStart + wand, boot))
            assertTrue(rest <= (f.ms - lauf).coerceAtLeast(0L)) { "rest=$rest frist=${f.ms} lauf=$lauf wand=$wand" }
        }

    @Test
    fun `Z2 eine vorgestellte Wanduhr verkuerzt, nie verlaengert`() =
        fuerAlle(fristen, dauern, dauern) { f, lauf, vor ->
            val e = eintrag(f.ms)
            val rest = Fristzeit.restMs(e, Fristzeit.Zeitpunkt(laufStart + lauf, wandStart + vor, boot))
            assertTrue(rest <= (f.ms - vor).coerceAtLeast(0L)) { "rest=$rest frist=${f.ms} vor=$vor" }
        }

    @Test
    fun `Z3 ein anderer Neustartzaehler oder ein unlesbarer macht jede Frist faellig`() =
        fuerAlle(fristen, dauern, versatz) { f, lauf, wand ->
            val e = eintrag(f.ms)
            assertEquals(0L, Fristzeit.restMs(e, Fristzeit.Zeitpunkt(laufStart + lauf, wandStart + wand, boot + 1L)))
            assertEquals(0L, Fristzeit.restMs(e, Fristzeit.Zeitpunkt(laufStart + lauf, wandStart + wand, null)))
        }

    @Test
    fun `Z4 ohne Manipulation ist die Restzeit genau Frist minus Verstrichenes, nie ueber 24 h`() =
        fuerAlle(dauern, Arb.long(0L, 10L * Frist.HOECHSTENS_MS)) { lauf, frist ->
            val e = eintrag(frist)
            val rest = Fristzeit.restMs(e, Fristzeit.Zeitpunkt(laufStart + lauf, wandStart + lauf, boot))
            val soll = (frist.coerceAtMost(Frist.HOECHSTENS_MS) - lauf).coerceAtLeast(0L)
            assertEquals(soll, rest)
            assertTrue(rest <= Frist.HOECHSTENS_MS)
        }

    @Test
    fun `Z5 mehr verstrichene Zeit macht die Restzeit nie groesser`() =
        fuerAlle(fristen, dauern, dauern) { f, a, b ->
            val e = eintrag(f.ms)
            val kleiner = minOf(a, b)
            val groesser = maxOf(a, b)
            val r1 = Fristzeit.restMs(e, Fristzeit.Zeitpunkt(laufStart + kleiner, wandStart + kleiner, boot))
            val r2 = Fristzeit.restMs(e, Fristzeit.Zeitpunkt(laufStart + groesser, wandStart + groesser, boot))
            assertTrue(r2 <= r1)
        }

    @Test
    fun `Z6 rueckwaerts laufende Laufuhr ist faellig`() = fuerAlle(fristen, Arb.long(1L, 1_000L)) { f, zurueck ->
        val e = eintrag(f.ms)
        assertTrue(Fristzeit.faellig(e, Fristzeit.Zeitpunkt(laufStart - zurueck, wandStart, boot)))
    }
}

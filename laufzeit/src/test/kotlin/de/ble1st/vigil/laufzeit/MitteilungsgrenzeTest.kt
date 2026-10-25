package de.ble1st.vigil.laufzeit

import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.laufzeit.melder.Aktivmitteilung
import de.ble1st.vigil.laufzeit.melder.Mitteilungsgrenze
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * **I-3 (Feature-Test 1, 1.1.1): Grenze der aktiven Mitteilungen** (rein): unter 40 nichts, darüber weichen erst
 * Berichte, dann Warnungen (älteste zuerst) in die Sammelmitteilung, Gefahr erst über der harten Grenze, die neue
 * Mitteilung immer; nie über der Android-Grenze von 50.
 */
class MitteilungsgrenzeTest {
    private val gefahr = Meldekanal.GEFAHR.id
    private val warnung = Meldekanal.WARNUNGEN.id
    private val bericht = Meldekanal.BERICHT.id

    private fun aktiv(kanal: String, n: Int, ab: Int = 0) =
        (0 until n).map { Aktivmitteilung(ab + it, null, kanal, (ab + it).toLong()) }

    @Test
    fun `unter der Grenze und beim Ersetzen weicht nichts`() {
        val a = aktiv(warnung, 39)
        assertEquals(emptyList<Aktivmitteilung>(), Mitteilungsgrenze.planen(a, 999, warnung).weichen)
        val voll = aktiv(warnung, 45)
        val ersetzt = Mitteilungsgrenze.planen(voll, 3, warnung)
        assertTrue(ersetzt.weichen.isEmpty())
        assertTrue(ersetzt.zeigen)
    }

    @Test
    fun `ueber 40 weichen zuerst die aeltesten Berichte, dann Warnungen - mit einer Sammelmitteilung je Kanal`() {
        val a = aktiv(gefahr, 10) + aktiv(warnung, 20, ab = 100) + aktiv(bericht, 10, ab = 200)
        val p = Mitteilungsgrenze.planen(a, 999, warnung)
        // 40 + neue + Sammelmitteilung „Bericht“ − 2 = 40.
        assertEquals(listOf(200, 201), p.weichen.map { it.nummer })
        assertTrue(p.zeigen)
        // Ist die Sammelmitteilung schon da, reicht eine.
        val mitSammel = a.drop(1) + Aktivmitteilung(500, null, bericht, 0L, sammel = true)
        assertEquals(listOf(200), Mitteilungsgrenze.planen(mitSammel, 999, warnung).weichen.map { it.nummer })
        // Keine Berichte mehr: die älteste Warnung.
        val ohne = aktiv(gefahr, 10) + aktiv(warnung, 30, ab = 100)
        assertEquals(listOf(100, 101), Mitteilungsgrenze.planen(ohne, 999, gefahr).weichen.map { it.nummer })
    }

    @Test
    fun `Gefahr geht nie verloren - erst ueber der harten Grenze faltet die aelteste, die neue wird gezeigt`() {
        val vierzig = aktiv(gefahr, 40)
        val p = Mitteilungsgrenze.planen(vierzig, 999, warnung)
        assertTrue(p.weichen.isEmpty())
        assertTrue(p.zeigen)
        val voll = aktiv(gefahr, 48)
        val h = Mitteilungsgrenze.planen(voll, 999, gefahr)
        assertEquals(listOf(0, 1), h.weichen.map { it.nummer })
        assertTrue(h.zeigen)
    }

    @Test
    fun `fremd getaggte und Sammelmitteilungen weichen nie - ueber 50 wird ehrlich nicht gezeigt`() {
        val fremd = (0 until 50).map { Aktivmitteilung(it, "fremd", warnung, it.toLong()) }
        val p = Mitteilungsgrenze.planen(fremd, 999, gefahr)
        assertTrue(p.weichen.isEmpty())
        assertFalse(p.zeigen)
    }

    /**
     * Eigenschaft: für jede Menge aktiver Mitteilungen gilt nach dem Plan – Gefahr weicht nur, wenn keine niedrigere
     * mehr weichen kann, und erst über der harten Grenze; Sammel- und fremd getaggte weichen nie; ohne fremde bleibt es
     * unter der weichen Grenze (nur Gefahr: unter der harten); „zeigen“ heißt genau: nicht über 50.
     */
    @Test
    fun `Eigenschaft - Gefahr zuletzt, nie ueber 50, ohne fremde unter der Grenze`() = fuerAlle(
        Arb.list(Arb.element(gefahr, warnung, bericht), 0..70),
        Arb.list(Arb.boolean(), 70..70),
        Arb.element(gefahr, warnung, bericht),
        Arb.int(0..3),
        durchlaeufe = 500,
    ) { kanaele, getaggt, neu, sammel ->
        val tag = { i: Int -> if (getaggt[i] && i % 7 == 0) "x" else null }
        val a = kanaele.mapIndexed { i, k -> Aktivmitteilung(i, tag(i), k, i.toLong()) } +
            (0 until sammel).map { Aktivmitteilung(1_000 + it, null, listOf(gefahr, warnung, bericht)[it], 0L, true) }
        val p = Mitteilungsgrenze.planen(a, 9_999, neu)
        assertTrue(p.weichen.none { it.sammel || it.tag != null })
        val niedrigBleiben = a.filter { !it.sammel && it.tag == null && it.kanal != gefahr } - p.weichen.toSet()
        if (p.weichen.any { it.kanal == gefahr }) assertTrue(niedrigBleiben.isEmpty())
        val sammelDa = a.filter { it.sammel }.mapNotNull { it.kanal }.toSet()
        val sammelNeu = p.weichen.mapNotNull { it.kanal }.toSet() - sammelDa
        val danach = a.size + 1 - p.weichen.size + sammelNeu.size
        assertEquals(danach <= Mitteilungsgrenze.ANDROID, p.zeigen)
        if (a.none { it.tag != null }) {
            val grenze = if (niedrigBleiben.isEmpty()) Mitteilungsgrenze.HART else Mitteilungsgrenze.HOECHSTENS
            assertTrue("$danach > $grenze", danach <= maxOf(grenze, Mitteilungsgrenze.HOECHSTENS))
        }
    }
}

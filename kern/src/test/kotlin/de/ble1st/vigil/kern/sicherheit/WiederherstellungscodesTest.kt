package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakeZufall
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WiederherstellungscodesTest {
    private val pfeffer = FakePfeffer()
    private val zufall = FakeZufall()
    private val codes = Wiederherstellungscodes.erzeugen(zufall)
    private val satz = Wiederherstellungscodes.hashen(codes, zufall, pfeffer, iterationen = 1_000)!!

    @Test
    fun `fuenf verschiedene Codes im Format XXXX-XXXX ohne 0, O, 1, I`() {
        assertEquals(5, codes.size)
        assertEquals(5, codes.toSet().size)
        codes.forEach { c ->
            assertTrue(Regex("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}").matches(c)) { c }
        }
        assertEquals(5, satz.uebrig)
        assertEquals("Codesatz(übrig=5)", satz.toString())
    }

    @Test
    fun `ein Code passt genau einmal, auch klein und ohne Bindestrich`() {
        val eingabe = codes[2].lowercase().replace("-", " ").toCharArray()
        val p = Wiederherstellungscodes.pruefen(eingabe, satz, pfeffer)
        assertEquals(Pinpruefung.PASST, p.ergebnis)
        assertEquals(2, p.platz)
        assertEquals(4, p.satz.uebrig)
        assertTrue(eingabe.all { it == '\u0000' })
        val nochmal = Wiederherstellungscodes.pruefen(codes[2].toCharArray(), p.satz, pfeffer)
        assertEquals(Pinpruefung.PASST_NICHT, nochmal.ergebnis)
        assertEquals(4, nochmal.satz.uebrig)
    }

    /**
     * **Bugfind M7:** Leere Plätze rechnen mit der **höchsten Iterationszahl belegter Plätze** (bzw. dem
     * Standard, wenn keiner belegt ist) – sonst verrät die Laufzeit eines Fehlversuchs die Zahl übriger
     * Codes. Konservativer Laufzeitvergleich mit großen Margen (kein exaktes Timing nötig).
     */
    @Test
    fun `Blindplaetze rechnen mit der hoechsten Iterationszahl (Bugfind M7)`() {
        val falsch = "ZZZZ-ZZZZ".toCharArray()
        fun dauer(s: Codesatz): Long {
            val t = System.nanoTime()
            val r = Wiederherstellungscodes.pruefen(falsch.copyOf(), s, pfeffer)
            assertEquals(Pinpruefung.PASST_NICHT, r.ergebnis)
            return (System.nanoTime() - t) / 1_000_000
        }
        // Referenz: fünf belegte Plätze mit je 1.000 Iterationen (Aufwärmen + Basislinie).
        val niedrig = dauer(satz)
        // Ein belegter Platz mit 100.000 Iterationen, vier leer: die Blinden rechnen mit 100.000.
        val codesNiedrig = Wiederherstellungscodes.erzeugen(zufall)
        val hoch = PinVerfahren.erzeugen(codesNiedrig[0].toCharArray(), zufall, pfeffer, iterationen = 100_000)!!
        val einHochVierLeer = Codesatz(listOf(hoch, null, null, null, null))
        // Zum Vergleich: derselbe belegte Platz, vier belegte mit 1.000 (kein Blinder).
        val vierNiedrig = Codesatz(
            (0 until Wiederherstellungscodes.ANZAHL).map { i ->
                if (i == 0) {
                    hoch
                } else {
                    PinVerfahren.erzeugen(codesNiedrig[i].toCharArray(), zufall, pfeffer, iterationen = 1_000)!!
                }
            },
        )
        val mitBlinden = dauer(einHochVierLeer)
        val ohneBlinden = dauer(vierNiedrig)
        assertTrue(
            mitBlinden >= ohneBlinden * 2,
            "4 Blinden à 100.000 dauern laenger als 4 Belegte à 1.000 (mitBlinden=$mitBlinden, ohne=$ohneBlinden)",
        )
        // Alle Plätze leer: Blinder mit dem Standard (600.000), nicht mit 1.000.
        val alleLeer = Codesatz(List(Wiederherstellungscodes.ANZAHL) { null })
        val blindStandard = dauer(alleLeer)
        assertTrue(
            blindStandard >= niedrig * 10 && blindStandard >= 100,
            "5 Blinden à 600.000 brauchen deutlich laenger als 5 Belegte à 1.000 " +
                "(blind=$blindStandard, niedrig=$niedrig)",
        )
    }

    @Test
    fun `falsches Format, falscher Code und fehlender Pfeffer`() {
        fun pruefe(c: String, p: FakePfeffer = pfeffer) =
            Wiederherstellungscodes.pruefen(c.toCharArray(), satz, p).ergebnis
        assertEquals(Pinpruefung.PASST_NICHT, pruefe("ABCD-EFG0"))
        assertEquals(Pinpruefung.PASST_NICHT, pruefe("ABCD-EFGH"))
        val ohne = FakePfeffer(fehlt = true)
        assertEquals(Pinpruefung.NICHT_PRUEFBAR, pruefe(codes[0], ohne))
        assertNull(Wiederherstellungscodes.hashen(codes, zufall, ohne, iterationen = 1_000))
    }
}

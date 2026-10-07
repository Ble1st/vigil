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

package de.ble1st.vigil.kern.sicherheit

import de.ble1st.vigil.testing.FakePfeffer
import de.ble1st.vigil.testing.FakeZufall
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PinHashTest {
    private val pfeffer = FakePfeffer()
    private val zufall = FakeZufall()
    private fun pin(s: String = "482915") = s.toCharArray()

    @Test
    fun `Parameter - 600 000 Iterationen (OWASP, V-01), 16 Byte Salz, 256 Bit`() {
        assertEquals(600_000, PinVerfahren.ITERATIONEN)
        assertEquals(16, PinVerfahren.SALZ_BYTES)
        assertEquals(32, PinVerfahren.WERT_BYTES)
    }

    @Test
    fun `richtige PIN passt, falsche nicht, Format ueberlebt Kodieren`() {
        val h = PinVerfahren.erzeugen(pin(), zufall, pfeffer)!!
        val text = h.kodieren()
        assertTrue(text.startsWith("v1|600000|"))
        val gelesen = PinHash.lesen(text)!!
        assertEquals(Pinpruefung.PASST, PinVerfahren.pruefen(pin(), gelesen, pfeffer))
        assertEquals(Pinpruefung.PASST_NICHT, PinVerfahren.pruefen(pin("482916"), gelesen, pfeffer))
        assertEquals("PinHash(…)", h.toString())
    }

    @Test
    fun `gleiche PIN ergibt verschiedene Hashes (Salz), anderer Pfeffer passt nie`() {
        val a = PinVerfahren.erzeugen(pin(), zufall, pfeffer)!!
        val b = PinVerfahren.erzeugen(pin(), zufall, pfeffer)!!
        assertNotEquals(a.kodieren(), b.kodieren())
        val fremd = FakePfeffer(schluessel = ByteArray(32) { 7 })
        assertEquals(Pinpruefung.PASST_NICHT, PinVerfahren.pruefen(pin(), a, fremd))
    }

    @Test
    fun `ohne Pfeffer wird nichts gespeichert und nichts geprueft`() {
        val ohne = FakePfeffer(fehlt = true)
        assertNull(PinVerfahren.erzeugen(pin(), zufall, ohne))
        val h = PinVerfahren.erzeugen(pin(), zufall, pfeffer)!!
        assertEquals(Pinpruefung.NICHT_PRUEFBAR, PinVerfahren.pruefen(pin(), h, ohne))
    }

    @Test
    fun `weniger Iterationen werden nach richtiger Eingabe angehoben`() {
        val alt = PinVerfahren.erzeugen(pin(), zufall, pfeffer, iterationen = 1_000)!!
        val neu = PinVerfahren.anheben(pin(), alt, zufall, pfeffer)!!
        assertEquals(PinVerfahren.ITERATIONEN, neu.iterationen)
        assertEquals(Pinpruefung.PASST, PinVerfahren.pruefen(pin(), neu, pfeffer))
        assertNull(PinVerfahren.anheben(pin(), neu, zufall, pfeffer))
    }

    @Test
    fun `kaputte Eintraege werden nicht gelesen`() {
        val gut = PinVerfahren.erzeugen(pin(), zufall, pfeffer, iterationen = 1_000)!!.kodieren()
        val teile = gut.split("|")
        listOf(
            "", "v1", gut.replace("v1|", "v3|"), "v1|999|${teile[2]}|${teile[3]}", "v1|1000|!!|${teile[3]}",
            "v1|1000|${teile[2]}|${teile[2]}", "$gut|x",
        ).forEach { assertNull(PinHash.lesen(it)) { it } }
    }

    @Test
    fun `neue PIN nur aus 6 bis 16 Ziffern`() {
        assertTrue(PinVerfahren.pinZulaessig(pin("123456")))
        assertFalse(PinVerfahren.pinZulaessig(pin("12345")))
        assertFalse(PinVerfahren.pinZulaessig(pin("12345a")))
        assertFalse(PinVerfahren.pinZulaessig(pin("1".repeat(17))))
    }
}

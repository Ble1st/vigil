package de.ble1st.vigil.kern.waechter

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** B-02: Prüfwert als HMAC mit gerätelokalem Schlüssel; Grundlinien im Altformat werden ohne Fehl-Ereignis migriert. */
class PruefsalzTest {
    private val schluesselA = ByteArray(Pruefsalz.SCHLUESSEL_BYTES) { it.toByte() }
    private val schluesselB = ByteArray(Pruefsalz.SCHLUESSEL_BYTES) { (it + 100).toByte() }

    @AfterEach
    fun zuruecksetzen() = Pruefsalz.festlegen(null)

    @Test
    fun `ohne Schluessel gilt das Altformat, mit Schluessel ein anderer Wert im selben Format`() {
        val alt = pruefwert("Familie Muster")
        assertEquals(Pruefsalz.ungesalzen("Familie Muster"), alt)
        Pruefsalz.festlegen(schluesselA)
        val neu = pruefwert("Familie Muster")
        assertNotEquals(alt, neu)
        assertTrue(Regex("[0-9a-f]{16}").matches(neu), neu)
        assertEquals(neu, pruefwert("Familie Muster"))
        assertNotEquals(neu, pruefwert("Familie Muster2"))
    }

    @Test
    fun `ein anderer Schluessel ergibt einen anderen Pruefwert - kein Woerterbuch ohne Schluessel`() {
        Pruefsalz.festlegen(schluesselA)
        val a = pruefwert("+49 170 1234567")
        Pruefsalz.festlegen(schluesselB)
        assertNotEquals(a, pruefwert("+49 170 1234567"))
        assertNotEquals(Pruefsalz.ungesalzen("+49 170 1234567"), pruefwert("+49 170 1234567"))
    }

    @Test
    fun `zu kurzer Schluessel wird abgewiesen`() {
        assertThrows(IllegalArgumentException::class.java) { Pruefsalz.festlegen(ByteArray(8)) }
        assertFalse(Pruefsalz.aktiv())
    }

    @Test
    fun `Kennungen - Grundlinie im Altformat erzeugt nach dem Umstieg kein Ereignis, echte Aenderung schon`() {
        val w = WaechterWelt()
        var ist: Map<Kennung, String?> = mapOf(Kennung.GERAETENAME to "Pixel von Gerd", Kennung.BT_NAME to "")
        val k = KennungenWaechter({ ist }, w.umgebung)
        k.laufen() // Altformat: Grundlinie
        Pruefsalz.festlegen(schluesselA)
        k.laufen() // Umstieg: kein Fehl-Ereignis
        assertTrue(w.ereignisse.isEmpty())
        k.laufen()
        assertTrue(w.ereignisse.isEmpty())
        val namen = w.linien.g.von(Waechter.KENNUNGEN)!!.namen
        assertEquals(pruefwert("Pixel von Gerd"), namen.getValue(Kennung.GERAETENAME.schluessel))
        ist = mapOf(Kennung.GERAETENAME to "Mallory", Kennung.BT_NAME to "")
        k.laufen()
        assertEquals(1, w.ereignisse.size)
    }

    @Test
    fun `Konten - Grundlinie im Altformat wird migriert, Hinzu und Weg bleiben richtig`() {
        val w = WaechterWelt()
        var konten = listOf(Konto("com.google", "gerd@gmail.com"), Konto("org.mail", "gerd"))
        val k = KontenWaechter({ konten }, w.umgebung) { true }
        k.laufen() // Altformat: Grundlinie
        Pruefsalz.festlegen(schluesselA)
        k.laufen()
        assertTrue(w.ereignisse.isEmpty())
        val linie = w.linien.g.von(Waechter.KONTEN)!!
        assertEquals(
            setOf(Konten.schluessel(konten[0]), Konten.schluessel(konten[1])),
            linie.bekannt,
        )
        assertEquals(Konten.merkmal(konten[0]), linie.namen.getValue(Konten.schluessel(konten[0])))
        konten = konten + Konto("com.google", "mallory@gmail.com")
        k.laufen()
        assertEquals(KontenWaechter.HINZU, w.ereignisse.single().nutzlast[de.ble1st.vigil.kern.ereignis.RICHTUNG])
    }

    @Test
    fun `Konten - ein im Altformat bekanntes, inzwischen entferntes Konto wird weiterhin als weg erkannt`() {
        val w = WaechterWelt()
        var konten = listOf(Konto("com.google", "gerd@gmail.com"), Konto("org.mail", "gerd"))
        val k = KontenWaechter({ konten }, w.umgebung) { false }
        k.laufen()
        Pruefsalz.festlegen(schluesselA)
        konten = listOf(Konto("org.mail", "gerd"))
        k.laufen()
        val e = w.ereignisse.single()
        assertEquals(KontenWaechter.WEG, e.nutzlast[de.ble1st.vigil.kern.ereignis.RICHTUNG])
    }
}

package de.ble1st.vigil.kern.selbsttest

import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.ports.Massnahmen
import de.ble1st.vigil.testing.FakeMassnahmen
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SelbsttestTest {
    @Test
    fun `mindestens ein Goldfall je Code, alle 19 Codes`() {
        val codes = Selbsttest.GOLDFAELLE.flatMap { it.erwartet.codes }.toSet()
        assertEquals(Pruefcode.entries.toSet(), codes)
        assertEquals(19, Pruefcode.entries.size)
        assertTrue(Selbsttest.GOLDFAELLE.any { it.erwartet is Urteil.Erlaubt })
        assertEquals(Selbsttest.GOLDFAELLE.size, Selbsttest.GOLDFAELLE.map { it.name }.toSet().size)
    }

    @Test
    fun `die echte Pruefstelle mit vollstaendigen Massnahmen besteht`() {
        assertEquals(Selbsttestergebnis.Bestanden, Selbsttest.ausfuehren(FakeMassnahmen()))
    }

    @Test
    fun `eine falsche Pruefstelle scheitert - ob sie alles erlaubt, alles verweigert oder wirft`() {
        val erlaubt = Selbsttest.ausfuehren(FakeMassnahmen()) { _, _ -> Urteil.Erlaubt(2) }
        assertInstanceOf(Selbsttestergebnis.Gescheitert::class.java, erlaubt)
        val erwartetFalsch = Selbsttest.GOLDFAELLE.count { it.erwartet != Urteil.Erlaubt(2) }
        assertEquals(erwartetFalsch, (erlaubt as Selbsttestergebnis.Gescheitert).gruende.size)
        val nein = Urteil.Verweigert(emptyList(), emptySet(), 0)
        val verweigert = Selbsttest.ausfuehren(FakeMassnahmen()) { _, _ -> nein }
        assertEquals(Selbsttest.GOLDFAELLE.size, (verweigert as Selbsttestergebnis.Gescheitert).gruende.size)
        val wirft = Selbsttest.ausfuehren(FakeMassnahmen()) { _, _ -> error("kaputt") }
        assertTrue((wirft as Selbsttestergebnis.Gescheitert).gruende.all { it.contains("Ausnahme") })
    }

    @Test
    fun `Katalog-Massnahmen-Abgleich ueber den Port`() {
        val luecke = FakeMassnahmen(FakeMassnahmen().liste.drop(1))
        val e = Selbsttest.ausfuehren(luecke) as Selbsttestergebnis.Gescheitert
        assertTrue(e.gruende.single().startsWith("Katalog-IDs ohne Maßnahme")) { "${e.gruende}" }
        val doppelt = FakeMassnahmen(FakeMassnahmen().liste + FakeMassnahmen().liste.first())
        assertTrue(gruende(Selbsttest.ausfuehren(doppelt)).single().startsWith("doppelte"))
        val kaputt = object : Massnahmen {
            override fun alle() = error("nicht lesbar")
        }
        assertTrue(gruende(Selbsttest.ausfuehren(kaputt)).single().startsWith("Maßnahmen nicht lesbar"))
    }

    private fun gruende(e: Selbsttestergebnis): List<String> = (e as Selbsttestergebnis.Gescheitert).gruende
}

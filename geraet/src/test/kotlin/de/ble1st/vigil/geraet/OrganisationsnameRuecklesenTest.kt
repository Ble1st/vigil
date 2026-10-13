package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.modell.KatalogId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** BF-02: Android verweigert dem Device Owner das Rücklesen des Organisationsnamens (`SecurityException`). */
class OrganisationsnameRuecklesenTest {
    private val z = FakeDpmZugriff()
    private val merker = FakeGeraetemerker()
    private var werte = Massnahmenwerte(organisationsname = "Muster GmbH")
    private val tabelle = Massnahmentabelle(z, { werte }, merker, laufMs = { 1_000_000 })
    private val name = checkNotNull(tabelle.finde(KatalogId("organization_name")))

    @Test
    fun `verweigertes Ruecklesen gilt ueber Schreiberfolg und Merker als bestaetigt`() {
        z.orgNameVerweigert = true
        assertEquals("ohne Wunsch nie an", false, name.ist())
        assertTrue(name.setzen(true).isSuccess)
        assertEquals("Muster GmbH", z.orgName)
        assertEquals("nicht dauerhaft unlesbar", true, name.ist())
        assertTrue(name.setzen(false).isSuccess)
        assertEquals(false, name.ist())
    }

    @Test
    fun `andere Lesefehler bleiben nicht lesbar, ein lesbarer fremder Wert bleibt Abweichung`() {
        assertTrue(name.setzen(true).isSuccess)
        z.orgName = "Fremd"
        assertEquals(false, name.ist())
        z.lesenWirft = true
        assertNull(name.ist())
    }
}

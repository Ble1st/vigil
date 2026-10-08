package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.pruefstelle.Pruefstelle
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.VigilArbs
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** #67 Ausweg-Bewerter (M6 Dl. 3): Zählung wie L2, Befund ab WARNUNG, einmal je Verschlechterung. */
class AuswegBewerterTest {
    private fun fakten(
        codes: Int? = 5,
        bio: Boolean? = false,
        schreibbar: Boolean? = true,
        schluessel: Boolean? = true,
        stufe: Schluesselstufe? = Schluesselstufe.TEE,
    ) = Auswegfakten(Beispiele.fakten().copy(codesUebrig = codes), bio, schreibbar, schluessel, stufe)

    /** **PA-W1:** für gleiche Fakten ist die Ausweg-Zählung die L2-Zählung (Vigils Biometrie-Schlüssel als Fakt). */
    @Test
    fun `PA-W1 Ausweg-Zaehlung gleich L2-Zaehlung fuer gleiche Fakten`() = fuerAlle(
        VigilArbs.fakten,
        Arb.boolean().orNull(),
    ) { f, bioSchluessel ->
        val b = AuswegBewerter.bewerten(Auswegfakten(f, bioSchluessel, true, true, Schluesselstufe.TEE))
        val l2 = Pruefstelle.ausstiege(if (bioSchluessel == false) f.copy(biometrieKlasse3 = false) else f)
        assertEquals(l2, b.pruefbar)
        // Die gezählten Auswege im Zustand OK sind genau die Zählung.
        assertEquals(l2, b.je.filterKeys { it.gezaehlt }.count { it.value == Auswegzustand.OK })
        assertEquals(b.pruefbar < AuswegBewerter.MINDESTENS, b.stufe == Meldestufe.WARNUNG)
    }

    @Test
    fun `Codes auf 0 - nur PIN prueftbar, WARNUNG und Lage-Zeile`() {
        val b = AuswegBewerter.bewerten(fakten(codes = 0))
        assertEquals(1, b.pruefbar)
        assertEquals(Meldestufe.WARNUNG, b.stufe)
        assertEquals("Ausweg: nur 1 prüfbar", b.lagezeile)
        assertEquals(Auswegzustand.FEHLT, b.je[Ausweg.CODES])
        val gut = AuswegBewerter.bewerten(fakten())
        assertNull(gut.stufe)
        assertNull(gut.lagezeile)
        assertEquals(Auswegzustand.OK, gut.je[Ausweg.EXPORT])
    }

    @Test
    fun `E-29 E-38 E-45 machen den Waechter rot, ohne die Zaehlung zu aendern`() {
        listOf(
            fakten(schreibbar = false) to "E-29",
            fakten(schluessel = false) to "E-38",
            fakten(stufe = Schluesselstufe.SOFTWARE) to "E-45",
        ).forEach { (f, code) ->
            val b = AuswegBewerter.bewerten(f)
            assertEquals(Meldestufe.WARNUNG, b.stufe) { code }
            assertEquals(2, b.pruefbar)
            assertTrue(b.maengel.single().contains(code)) { b.maengel.toString() }
            assertNull(b.lagezeile)
        }
        val unlesbar = AuswegBewerter.bewerten(Auswegfakten(null, null, null, null, null))
        assertEquals(0, unlesbar.pruefbar)
        assertTrue(unlesbar.je.values.all { it == Auswegzustand.UNLESBAR })
    }

    @Test
    fun `einmal je Verschlechterung melden`() {
        val software = AuswegBewerter.bewerten(fakten(stufe = Schluesselstufe.SOFTWARE))
        assertTrue(AuswegBewerter.melden(software, null))
        assertFalse(AuswegBewerter.melden(software, software.merkmal))
        val schlimmer = AuswegBewerter.bewerten(fakten(codes = 0, stufe = Schluesselstufe.SOFTWARE))
        assertTrue(AuswegBewerter.melden(schlimmer, software.merkmal))
        // Besserung meldet nie.
        assertFalse(AuswegBewerter.melden(software, schlimmer.merkmal))
        assertFalse(AuswegBewerter.melden(AuswegBewerter.bewerten(fakten()), schlimmer.merkmal))
    }
}

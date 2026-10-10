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

    @Test
    fun `V-02 Software ist nicht attestierbar und macht den Waelter rot (E-45, WARNUNG)`() {
        val b = AuswegBewerter.bewerten(fakten(stufe = Schluesselstufe.SOFTWARE))
        assertEquals(Schluesselattestierung.NICHT_ATTESTIERBAR, b.attestierung)
        assertEquals(Meldestufe.WARNUNG, b.stufe)
        val mangel = b.maengel.single()
        assertTrue(mangel.contains("nicht attestierbar")) { mangel }
        assertTrue(mangel.contains("nur Software")) { mangel }
        assertTrue(mangel.contains("E-45")) { mangel }
        assertEquals(2, b.pruefbar)
        assertNull(b.lagezeile)
    }

    @Test
    fun `V-02 TEE und StrongBox sind attestiert, ohne Mangel`() {
        listOf(Schluesselstufe.TEE, Schluesselstufe.STRONGBOX).forEach { stufe ->
            val b = AuswegBewerter.bewerten(fakten(stufe = stufe))
            assertEquals(Schluesselattestierung.ATTESTIERT, b.attestierung)
            assertTrue(b.maengel.isEmpty()) { b.maengel.toString() }
            assertNull(b.stufe)
        }
    }

    @Test
    fun `V-02 gespeicherter Datensatz schlaegt die Stufe - nicht attestiert auf TEE`() {
        val f = fakten(stufe = Schluesselstufe.TEE).copy(attestierung = Schluesselattestierung.NICHT_ATTESTIERBAR)
        val b = AuswegBewerter.bewerten(f)
        assertEquals(Schluesselattestierung.NICHT_ATTESTIERBAR, b.attestierung)
        assertEquals(Meldestufe.WARNUNG, b.stufe)
        val mangel = b.maengel.single()
        assertTrue(mangel.contains("nicht attestierbar")) { mangel }
        // TEE ohne Kette (Core-M6, HMAC): stufe-präzise Begründung, nicht „nur Software“.
        assertTrue(mangel.contains("Stufe TEE, aber das Gerät liefert keine Attestierungskette")) { mangel }
        assertTrue(mangel.contains("E-45")) { mangel }
    }

    @Test
    fun `V-02 unbekannt (V1-Schluessel ohne Datensatz) erzeugt keinen Mangel`() {
        val b = AuswegBewerter.bewerten(fakten(stufe = Schluesselstufe.UNBEKANNT))
        assertEquals(Schluesselattestierung.UNBEKANNT, b.attestierung)
        assertTrue(b.maengel.isEmpty())
        assertNull(b.stufe)
        val unlesbar = AuswegBewerter.bewerten(Auswegfakten(null, null, null, null, null))
        assertEquals(Schluesselattestierung.UNBEKANNT, unlesbar.attestierung)
    }

    @Test
    fun `Anzeige-Gruende – fehlende Biometrie und Notweg werden begruendet (Core-M6)`() {
        // Default: keine Klasse-3-Biometrie, PIN-Speicher lesbar – beides „fehlt“ mit Grund.
        val b = AuswegBewerter.bewerten(fakten())
        assertEquals(Auswegzustand.FEHLT, b.je[Ausweg.BIOMETRIE])
        assertEquals(Auswegzustand.FEHLT, b.je[Ausweg.DISPLAYSPERRE_NOTWEG])
        assertEquals("keine Klasse-3-Biometrie auf diesem Gerät", b.gruende[Ausweg.BIOMETRIE])
        assertEquals("nur bei beschädigtem PIN-Speicher", b.gruende[Ausweg.DISPLAYSPERRE_NOTWEG])
        // Klasse-3-Biometrie vorhanden: kein Grund mehr.
        val mitBio = AuswegBewerter.bewerten(
            fakten(bio = true).copy(fakten = Beispiele.fakten().copy(biometrieKlasse3 = true)),
        )
        assertEquals(Auswegzustand.OK, mitBio.je[Ausweg.BIOMETRIE])
        assertFalse(mitBio.gruende.containsKey(Ausweg.BIOMETRIE))
        // Beschaedigter PIN-Speicher ohne Biometrie: Notweg zaehlt, kein Grund.
        val notweg = AuswegBewerter.bewerten(
            fakten().copy(fakten = Beispiele.fakten().copy(pinSpeicherLesbar = false)),
        )
        assertEquals(Auswegzustand.OK, notweg.je[Ausweg.DISPLAYSPERRE_NOTWEG])
        assertFalse(notweg.gruende.containsKey(Ausweg.DISPLAYSPERRE_NOTWEG))
        // Unlesbare Fakten: keine Gruende.
        assertTrue(AuswegBewerter.bewerten(Auswegfakten(null, null, null, null, null)).gruende.isEmpty())
    }

    @Test
    fun `V-02 Ableitung aus der Stufe und dem Stufentext`() {
        assertEquals(Schluesselattestierung.NICHT_ATTESTIERBAR, Schluesselstufe.SOFTWARE.attestierung())
        assertEquals(Schluesselattestierung.ATTESTIERT, Schluesselstufe.TEE.attestierung())
        assertEquals(Schluesselattestierung.ATTESTIERT, Schluesselstufe.STRONGBOX.attestierung())
        assertEquals(Schluesselattestierung.UNBEKANNT, Schluesselstufe.UNBEKANNT.attestierung())
        assertEquals(Schluesselattestierung.UNBEKANNT, (null as Schluesselstufe?).attestierung())
        assertEquals(Schluesselattestierung.NICHT_ATTESTIERBAR, Schluesselattestierung.ausStufeText("SOFTWARE"))
        assertEquals(Schluesselattestierung.ATTESTIERT, Schluesselattestierung.ausStufeText("TEE"))
        assertEquals(Schluesselattestierung.ATTESTIERT, Schluesselattestierung.ausStufeText("STRONGBOX"))
        assertEquals(Schluesselattestierung.UNBEKANNT, Schluesselattestierung.ausStufeText("UNBEKANNT(9)"))
        assertEquals(Schluesselattestierung.UNBEKANNT, Schluesselattestierung.ausStufeText(null))
    }
}

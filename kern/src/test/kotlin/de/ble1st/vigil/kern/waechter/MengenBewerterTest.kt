package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Mengen-Bewerter (PW1–PW3), Mengen- und ADB-Wächter, Einmal-Token-Quelle (#24). */
class MengenBewerterTest {
    private val schluessel = ('a'..'l').map { "app.$it" }
    private val arbElement = Arb.bind(Arb.element(schluessel), Arb.boolean()) { k, f -> Element(k, "Name $k", k, f) }
    private val arbIst = Arb.list(arbElement, 0..8).map { l -> l.distinctBy { it.schluessel } }

    @Test
    fun `PW1 Grundlinie gleich Ist erzeugt kein Ereignis`() {
        Eigenschaft.fuerAlle(arbIst) { ist ->
            val b = MengenBewerter.bewerten(MengenBewerter.uebernehmen(ist, 1), ist, 2)
            assertTrue(b.neu.isEmpty() && b.weg.isEmpty() && !b.ersterLauf)
            assertTrue(MengenBewerter.bewerten(null, ist, 1).neu.isEmpty()) { "erster Lauf ohne Ereignis" }
        }
    }

    @Test
    fun `PW2 ein neues fremdes Element erzeugt genau ein Ereignis, danach keins mehr`() {
        Eigenschaft.fuerAlle(arbIst, Arb.element(schluessel)) { ist, neuSchluessel ->
            val basis = ist.filter { it.schluessel != neuSchluessel }
            val g = MengenBewerter.uebernehmen(basis, 1)
            val neu = Element(neuSchluessel, "Neu", neuSchluessel, fremd = true)
            val b = MengenBewerter.bewerten(g, basis + neu, 2)
            assertEquals(listOf(neu), b.neu)
            assertTrue(b.grundlinie.fremdAktiv)
            assertTrue(MengenBewerter.bewerten(b.grundlinie, basis + neu, 3).neu.isEmpty()) { "zweiter Lauf still" }
            val still = MengenBewerter.bewerten(g, basis + neu.copy(fremd = false), 2)
            assertTrue(still.neu.isEmpty() && neuSchluessel in still.grundlinie.bekannt) { "nicht fremd ⇒ still" }
        }
    }

    @Test
    fun `PW3 Wegfall ist nur Zustand, nie ein Ereignis`() {
        Eigenschaft.fuerAlle(arbIst, Arb.set(Arb.element(schluessel), 0..5)) { ist, weg ->
            val g = MengenBewerter.uebernehmen(ist, 1)
            val b = MengenBewerter.bewerten(g, ist.filter { it.schluessel !in weg }, 2)
            assertTrue(b.neu.isEmpty())
            assertEquals(ist.map { it.schluessel }.filter { it in weg }.toSet(), b.weg)
            assertTrue(b.grundlinie.bekannt.none { it in weg })
        }
    }

    @Test
    fun `Mengenwaechter - Grundlinie, neues Element, Wegfall, Ausfall, uebernehmen`() {
        val w = WaechterWelt()
        var ist: List<Element>? = listOf(Element("sys/.A", "Sprachausgabe", "sys", fremd = false))
        val m = Mengenwaechter(Waechter.BEDIENUNGSHILFEN, Ereignisart.BEDIENUNGSHILFE_NEU, { ist }, w.umgebung)
        m.laufen()
        assertTrue(w.ereignisse.isEmpty())
        assertTrue(w.zustaende().single().startsWith("Grundlinie gesetzt: 1 Einträge"))
        ist = ist!! + Element("evil/.S", "Hilfe-App", "evil", fremd = true)
        assertEquals(1, m.laufen().ereignisse)
        val e = w.ereignisse.single()
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertEquals(mapOf(PAKET to "evil", NAME to "Hilfe-App"), e.nutzlast)
        assertEquals(0, m.laufen().ereignisse)
        assertTrue(Fremddienststand(w.linien) { false }()) { "fremder Dienst aktiv ⇒ Einmal-Token" }
        ist = listOf(Element("evil/.S", "Hilfe-App", "evil", fremd = true))
        m.laufen()
        assertTrue(w.zustaende().last().contains("Sprachausgabe")) { "Wegfall mit Anzeigename" }
        assertEquals(1, w.ereignisse.size)
        ist = null
        m.laufen()
        assertEquals(1, w.ausfaelle().size)
        ist = listOf(Element("evil/.S", "Hilfe-App", "evil", fremd = true))
        assertTrue(m.uebernehmen())
        assertEquals(setOf("evil/.S"), w.linien.g.von(Waechter.BEDIENUNGSHILFEN)?.bekannt)
        assertTrue(w.linien.g.von(Waechter.BEDIENUNGSHILFEN)?.gemeldet.orEmpty().isEmpty())
    }

    @Test
    fun `unlesbare Grundlinie ist Ausfall, nie still eine neue Grundlinie`() {
        val w = WaechterWelt()
        w.linien.wirft = true
        val m = Mengenwaechter(Waechter.OVERLAY, Ereignisart.OVERLAY_NEU, { emptyList() }, w.umgebung)
        assertEquals("Grundlinie nicht lesbar", m.laufen().ausfall)
        assertTrue(Fremddienststand(w.linien) { false }()) { "unlesbar zählt als aktiv" }
    }

    @Test
    fun `Fremddienststand - ohne Grundlinie entscheidet der Rueckfall`() {
        val w = WaechterWelt()
        assertFalse(Fremddienststand(w.linien) { false }())
        assertTrue(Fremddienststand(w.linien) { true }())
        w.linien.g = w.linien.g.mit(Waechter.AUTOFILL, Grundlinie(emptySet(), fremdAktiv = false))
        assertFalse(Fremddienststand(w.linien) { true }())
    }

    @Test
    fun `ADB - vor der Einfuehrung Hinweis, danach einmal Gefahr, aus setzt zurueck, Soll stoesst Abgleich an`() {
        val w = WaechterWelt()
        var stand = Adbstand(adb = true, entwickler = true)
        var fertig = false
        var abgleiche = 0
        val a = AdbWaechter({ stand }, w.umgebung, { fertig }, { true }, { abgleiche++ })
        a.laufen()
        assertEquals(Meldestufe.HINWEIS, w.ereignisse.single().stufe)
        assertTrue(w.zustaende().single().startsWith("Grundlinie gesetzt: USB-Debugging an"))
        a.laufen()
        assertEquals(1, w.ereignisse.size)
        fertig = true
        a.laufen()
        assertEquals(Meldestufe.GEFAHR, w.ereignisse.last().stufe)
        assertEquals(Ereignisart.ADB_AN, w.ereignisse.last().art)
        a.laufen()
        assertEquals(2, w.ereignisse.size)
        assertEquals(4, abgleiche)
        stand = Adbstand(adb = false, entwickler = true)
        a.laufen()
        assertTrue(w.zustaende().last().contains("ausgeschaltet"))
        stand = Adbstand(adb = true, entwickler = true)
        a.laufen()
        assertEquals(3, w.ereignisse.size)
        assertNull(w.gesundheit.stand().von(Waechter.ADB).ausfall)
    }
}

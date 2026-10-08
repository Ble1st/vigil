package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

/** M6 Dl. 3: E-94 (zweite Ausnahme zu E-29), E-77-Zähler, M5-Gesamttest Befund 5 (Termine nach jedem Auftrag). */
class M6Dl3PfadTest {
    /**
     * **Eigenschaft E-94:** Laufzeitwirkungen bei nicht schreibbarem Protokoll – beliebige Folgen aus Setzen und
     * Zurücknehmen zweier Besitzer, Restriktionen teils vorgesetzt (gehören dem Nutzer): die Wirkung tritt ein, die
     * Besitzliste nennt genau das selbst Gesetzte (⊆ aktiv, nie Vorgesetztes), der Soll wird nie geschrieben, und am
     * Ende (alles zurück) gilt wieder genau das Vorgesetzte.
     */
    @Test
    fun `E-94 Laufzeitwirkung bei Protokollfehler - Besitzliste konsistent, Soll unveraendert`() {
        val zufall = Random(94)
        repeat(DURCHLAEUFE) {
            val w = PfadWelt()
            w.protokoll.fehlerAb = 1
            val vorgesetzt = RESTRIKTIONEN.filter { zufall.nextInt(3) == 0 }.toSet()
            w.laufzeitgeraet.aktiv += vorgesetzt
            val eigene = mutableMapOf<String, Set<String>>()
            repeat(zufall.nextInt(1, 8)) {
                val besitzer = BESITZER.random(zufall)
                val an = zufall.nextBoolean()
                val ziele = if (an) {
                    RESTRIKTIONEN.filter { zufall.nextBoolean() }.toSet()
                } else {
                    eigene[besitzer].orEmpty()
                }
                val r = w.ausfuehren(Auftrag.Laufzeit(besitzer, ziele, an))
                assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, r) { "$besitzer $an $ziele: $r" }
                if (an) {
                    val anderer = eigene.filterKeys { it != besitzer }.values.flatten().toSet()
                    eigene[besitzer] = eigene[besitzer].orEmpty() + (ziele - vorgesetzt - anderer)
                    assertTrue(w.laufzeitgeraet.aktiv.containsAll(ziele)) { "Wirkung fehlt: $ziele" }
                } else {
                    eigene[besitzer] = emptySet()
                }
                BESITZER.forEach { b -> assertEquals(eigene[b].orEmpty(), w.besitz.je[b].orEmpty()) { b } }
                val besessen = w.besitz.je.values.flatten().toSet()
                assertTrue(w.laufzeitgeraet.aktiv.containsAll(besessen)) { "Besitz ohne Wirkung: $besessen" }
                assertTrue(besessen.none { it in vorgesetzt }) { "Vorgesetztes im Besitz" }
                assertTrue(w.speicher.geschrieben.isEmpty()) { "Soll geschrieben" }
            }
            BESITZER.forEach { b -> w.ausfuehren(Auftrag.Laufzeit(b, eigene[b].orEmpty(), false)) }
            assertEquals(vorgesetzt, w.laufzeitgeraet.aktiv.toSet())
            assertTrue(w.besitz.je.isEmpty())
        }
    }

    @Test
    fun `E-77 erfolgreiche Laufzeitwirkung zaehlt statt einer Protokollzeile`() {
        val w = PfadWelt()
        w.ausfuehren(Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf("no_sms"), true))
        w.ausfuehren(Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf("no_sms"), false))
        assertEquals(listOf("diebstahl_sperre setzen", "diebstahl_sperre zurücknehmen"), w.wirkungen)
        assertTrue(w.protokoll.zeilen.isEmpty()) { "${w.protokoll.zeilen}" }
        // Scheitert die Wirkung, schreibt der Pfad eine Zeile und zählt nicht.
        w.laufzeitgeraet.schlaegtFehl = setOf("no_sms")
        w.ausfuehren(Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf("no_sms"), true))
        assertEquals(2, w.wirkungen.size)
        assertEquals(1, w.protokoll.zeilen.size)
    }

    /** M5-Gesamttest Befund 5/9: nach jedem **ausgeführten** Richtlinien-Auftrag (jede Herkunft) Termine heilen. */
    @Test
    fun `Befund 5 nach jedem ausgefuehrten Richtlinien-Auftrag die Termine heilen, nach Ablehnung nicht`() {
        val id = KatalogId("credentials")
        val w = PfadWelt(fakten = Beispiele.fakten())
        val ein = Auftrag.Einzeln(id, true, Herkunft.OBERFLAECHE)
        assertInstanceOf(Ergebnis.Ausgefuehrt::class.java, w.ausfuehren(ein))
        assertEquals(listOf<Auftrag>(ein), w.nachRichtlinie)
        // Abschalten ohne Nachweis: verlangt PIN – nicht ausgeführt, keine Heilung.
        w.ausfuehren(Auftrag.Einzeln(id, false, Herkunft.OBERFLAECHE))
        assertEquals(1, w.nachRichtlinie.size)
        // Laufzeitwirkungen sind keine Richtlinien-Aufträge.
        w.ausfuehren(Auftrag.Laufzeit(Besitzer.DIEBSTAHL_SPERRE, setOf("no_sms"), true))
        assertEquals(1, w.nachRichtlinie.size)
    }

    private companion object {
        const val DURCHLAEUFE = 300
        val BESITZER = listOf(Besitzer.DIEBSTAHL_SPERRE, Besitzer.USB_AUTOSPERRE)
        val RESTRIKTIONEN = listOf("no_sms", "no_outgoing_calls", "no_config_wifi", "no_config_bluetooth")
    }
}

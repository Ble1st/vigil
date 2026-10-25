package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.SLOT
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **F-Rufumleitung (1.1.0):** Grundlinie (TOFU), aus → an (WARNUNG/GEFAHR), an → aus erst nach Ruhe (HINWEIS),
 * neue SIM, unbereite SIM, keine Doppelmeldung nach Neustart/Update, Ausfall und Ruhe.
 */
class RufumleitungWaechterTest {
    private val welt = WaechterWelt()
    private var gesperrt: Boolean? = false
    private var abos: List<Rufabo>? = listOf(abo("1", 0, false))
    private val nachgeprueft = mutableListOf<Long>()
    private val w = RufumleitungWaechter({ abos?.let { Rufumleitungslage(it, gesperrt) } }, welt.umgebung) {
        nachgeprueft += it
    }

    private fun abo(k: String, slot: Int, an: Boolean?, seit: Long = welt.uhr.lauf, bereit: Boolean? = true) =
        Rufabo(k, slot, an, seit, bereit)

    private fun an() = welt.ereignisse.filter { it.art == Ereignisart.RUFUMLEITUNG_AN }

    private fun aus() = welt.ereignisse.filter { it.art == Ereignisart.RUFUMLEITUNG_AUS }

    @Test
    fun `erster Lauf setzt die Grundlinie ohne Meldung - auch bei schon bestehender Umleitung`() {
        abos = listOf(abo("1", 0, true), abo("2", 1, false))
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(listOf("Grundlinie gesetzt: 2 SIM, Rufumleitung an in Slot 1"), welt.zustaende())
        assertEquals(0, w.laufen().ereignisse)
        val g = welt.linien.g.von(Waechter.RUFUMLEITUNG)!!
        assertEquals(setOf("1"), g.gemeldet)
        assertEquals(Rufmerkmal(0, true), Rufmerkmal.lesen(g.namen.getValue("1")))
    }

    @Test
    fun `aus nach an - WARNUNG entsperrt, GEFAHR gesperrt, Slot und Text in der Nutzlast`() {
        abos = listOf(abo("1", 0, false), abo("2", 1, false))
        w.laufen()
        abos = listOf(abo("1", 0, true), abo("2", 1, false))
        assertEquals(1, w.laufen().ereignisse)
        val e = an().single()
        assertEquals(Meldestufe.WARNUNG, e.stufe)
        assertEquals("1", e.nutzlast[SLOT])
        assertEquals("Rufumleitung in SIM-Slot 1 eingeschaltet", e.nutzlast[TEXT])
        assertEquals(Waechter.RUFUMLEITUNG.titel, e.quelle)
        gesperrt = true
        abos = listOf(abo("1", 0, true), abo("2", 1, true))
        w.laufen()
        val g = an().last()
        assertEquals(Meldestufe.GEFAHR, g.stufe)
        assertEquals("2", g.nutzlast[SLOT])
        assertEquals("Rufumleitung in SIM-Slot 2 eingeschaltet, während das Gerät gesperrt war", g.nutzlast[TEXT])
        assertEquals(2, an().size) // Slot 1 meldet nicht noch einmal
    }

    @Test
    fun `neue SIM nach der Grundlinie - mit Umleitung GEFAHR, ohne still, nach 24 h nur noch WARNUNG`() {
        w.laufen()
        abos = listOf(abo("1", 0, false), abo("7", 1, true))
        w.laufen()
        val e = an().single()
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertTrue(e.nutzlast.getValue(TEXT).endsWith(RufumleitungBewerter.NEUE_SIM))
        assertTrue("Neue SIM in Slot 2 – Grundlinie ergänzt" in welt.zustaende())
        abos = listOf(abo("1", 0, false), abo("8", 0, false))
        w.laufen()
        assertEquals(1, an().size)
        welt.uhr.weiter(RufumleitungBewerter.NEU_MS + 1)
        abos = listOf(abo("1", 0, false), abo("8", 0, true))
        w.laufen()
        assertEquals(Meldestufe.WARNUNG, an().last().stufe)
    }

    @Test
    fun `an nach aus - HINWEIS erst nach 5 min Ruhe, Flattern ohne Meldung, Nachpruefen geplant`() {
        abos = listOf(abo("1", 0, true))
        w.laufen()
        abos = listOf(abo("1", 0, false, seit = welt.uhr.lauf))
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(listOf(RufumleitungBewerter.ENTWARNUNG_MS), nachgeprueft)
        // Flattern: wieder an – keine Meldung (die Grundlinie war nie „aus“).
        abos = listOf(abo("1", 0, true))
        assertEquals(0, w.laufen().ereignisse)
        val seit = welt.uhr.lauf
        abos = listOf(abo("1", 0, false, seit = seit))
        welt.uhr.weiter(RufumleitungBewerter.ENTWARNUNG_MS - 1_000)
        w.laufen()
        assertEquals(1_000L, nachgeprueft.last())
        welt.uhr.weiter(1_000)
        assertEquals(1, w.laufen().ereignisse)
        assertEquals(Meldestufe.HINWEIS, aus().single().stufe)
        assertEquals("Rufumleitung in SIM-Slot 1 ausgeschaltet", aus().single().nutzlast[TEXT])
        assertTrue(an().isEmpty())
    }

    @Test
    fun `SIM nicht bereit oder Wert unbekannt - nichts aendert sich`() {
        abos = listOf(abo("1", 0, true))
        w.laufen()
        val vorher = welt.linien.g
        abos = listOf(abo("1", 0, false, seit = 0, bereit = false))
        w.laufen()
        abos = listOf(abo("1", 0, null))
        w.laufen()
        abos = listOf(abo("1", 0, false, seit = 0, bereit = null))
        w.laufen()
        assertTrue(welt.ereignisse.isEmpty())
        assertTrue(nachgeprueft.isEmpty())
        assertEquals(vorher, welt.linien.g)
    }

    @Test
    fun `keine Doppelmeldung nach Neustart oder Update - Grundlinie auf der Platte, neuer Prozess`() {
        w.laufen()
        abos = listOf(abo("1", 0, true))
        w.laufen()
        assertEquals(1, an().size)
        // Neuer Prozess: neuer Wächter, gleiche Ablage; die Rückrufe melden den Wert neu (seit = jetzt).
        val neu = RufumleitungWaechter({ Rufumleitungslage(listOf(abo("1", 0, true)), false) }, welt.umgebung)
        welt.uhr.lauf = 5_000L
        assertEquals(0, neu.laufen().ereignisse)
        // Beim Start ist die SIM noch nicht bereit und Android meldet „aus“ – kein Hinweis, keine zweite Warnung.
        val start = RufumleitungWaechter({ Rufumleitungslage(listOf(abo("1", 0, false, bereit = false)), true) },
            welt.umgebung)
        assertEquals(0, start.laufen().ereignisse)
        assertEquals(0, neu.laufen().ereignisse)
        assertEquals(1, welt.ereignisse.size)
    }

    @Test
    fun `erster Wert unbekannt - spaeter still in die Grundlinie, bei neuer SIM GEFAHR`() {
        abos = listOf(abo("1", 0, null))
        w.laufen()
        abos = listOf(abo("1", 0, true))
        assertEquals(0, w.laufen().ereignisse)
        abos = listOf(abo("1", 0, true), abo("9", 1, null))
        w.laufen()
        abos = listOf(abo("1", 0, true), abo("9", 1, true))
        w.laufen()
        assertEquals(Meldestufe.GEFAHR, an().single().stufe)
    }

    @Test
    fun `nicht lesbar ist Ausfall, keine SIM ist Ruhe mit einer Zustandszeile`() {
        abos = null
        val b = w.laufen()
        assertEquals("Rufumleitung nicht lesbar (Recht „Telefonstatus lesen“ fehlt?)", b.ausfall)
        abos = emptyList()
        w.laufen()
        w.laufen()
        assertEquals(1, welt.zustaende().count { it == "Keine aktive SIM – Wächter ruht" })
        assertEquals(RufumleitungWaechter.RUHT, welt.gesundheit.gemeldet(Waechter.RUFUMLEITUNG))
        abos = listOf(abo("1", 0, false))
        w.laufen()
        assertNull(welt.gesundheit.gemeldet(Waechter.RUFUMLEITUNG))
        welt.linien.wirft = true
        assertEquals("Grundlinie nicht lesbar", w.laufen().ausfall)
    }

    @Test
    fun `Merkmal - Text hin und zurueck, ungueltig ist null, hoechstens 16 Abos`() {
        listOf(Rufmerkmal(0, true), Rufmerkmal(1, false, 123L), Rufmerkmal(0, null)).forEach {
            assertEquals(it, Rufmerkmal.lesen(it.text))
        }
        assertNull(Rufmerkmal.lesen("s=x|u=1|n="))
        val viele = (1..20).map { abo("$it", 0, false) }
        abos = viele.take(1)
        w.laufen()
        viele.drop(1).forEach { a ->
            abos = listOf(a)
            w.laufen()
        }
        val g = welt.linien.g.von(Waechter.RUFUMLEITUNG)!!
        assertEquals(RufumleitungBewerter.HOECHSTENS, g.bekannt.size)
        assertTrue("20" in g.bekannt)
    }

    private fun linie(): Grundlinie = checkNotNull(welt.linien.g.von(Waechter.RUFUMLEITUNG))

    /**
     * **B-3 (Feature-Test 1, 1.1.1):** ein abgemeldetes oder ersetztes SIM-Abo blieb mit Indikator „an“ in der
     * Grundlinie und hielt „Rufumleitung an (n SIM)“. Jetzt fällt es aus dem Zustand (und aus der Wochenzeile, B-2),
     * bleibt aber gemerkt: kommt es wieder, gilt sein Zustand – weder „neue SIM“ noch „an“ ohne Übergang.
     */
    @Test
    fun `B-3 nicht mehr aktives Abo - faellt aus dem Zustand, bleibt gemerkt, kommt ohne Fehlalarm wieder`() {
        w.laufen()
        abos = listOf(abo("1", 0, false), abo("9", 1, true))
        w.laufen()
        assertEquals(1, an().size)
        assertEquals(setOf("9"), linie().gemeldet)
        assertEquals("Rufumleitung an: SIM-Slot 2", RufumleitungWaechter.wochenzeile(linie()))
        // Die SIM ist weg: nicht mehr im Zustand, aber gemerkt (Zusatz nur beim inaktiven Abo).
        abos = listOf(abo("1", 0, false))
        assertEquals(0, w.laufen().ereignisse)
        assertTrue(linie().gemeldet.isEmpty())
        assertNull(RufumleitungWaechter.wochenzeile(linie()))
        val weg = linie().namen.getValue("9")
        assertTrue(weg.endsWith("|a=0"), weg)
        val m = checkNotNull(Rufmerkmal.lesen(weg))
        assertFalse(m.aktiv)
        assertEquals(true, m.umleitung)
        assertFalse(m.an)
        assertEquals("s=0|u=0|n=", linie().namen.getValue("1"))
        // Sie kommt wieder, die Umleitung ist noch an: kein Fehlalarm, wieder im Zustand.
        abos = listOf(abo("1", 0, false), abo("9", 1, true))
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(setOf("9"), linie().gemeldet)
        assertTrue(checkNotNull(Rufmerkmal.lesen(linie().namen.getValue("9"))).aktiv)
        // Beim Start ist die Abo-Liste kurz leer: alles inaktiv, danach wieder da – still.
        abos = emptyList()
        w.laufen()
        abos = listOf(abo("1", 0, false), abo("9", 1, true))
        assertEquals(0, w.laufen().ereignisse)
        assertEquals(1, an().size)
        assertTrue(aus().isEmpty())
        // Merkmal: ein Text aus 1.1.0 (ohne Zusatz) ist ein aktives Abo.
        assertEquals(Rufmerkmal(1, true, 5L), Rufmerkmal.lesen("s=1|u=1|n=5"))
        assertEquals(Rufmerkmal(1, true, 5L, aktiv = false), Rufmerkmal.lesen("s=1|u=1|n=5|a=0"))
    }

    /** **B-2 (1.1.1):** Wochenbericht-Zeile nur, solange eine Umleitung in einer aktiven SIM an ist. */
    @Test
    fun `B-2 Wochenzeile - nur bei eingeschalteter Umleitung in einer aktiven SIM`() {
        assertNull(RufumleitungWaechter.wochenzeile(null))
        abos = listOf(abo("1", 0, false), abo("2", 1, false))
        w.laufen()
        assertNull(RufumleitungWaechter.wochenzeile(linie()))
        abos = listOf(abo("1", 0, true), abo("2", 1, true))
        w.laufen()
        assertEquals("Rufumleitung an: SIM-Slot 1, 2", RufumleitungWaechter.wochenzeile(linie()))
    }

    @Test
    fun `Meldetexte - Titel, Was tun mit Kurzwahl, Detail mit Slot, keine Rufnummer`() {
        abos = listOf(abo("1", 0, true))
        w.laufen()
        abos = listOf(abo("1", 0, false, seit = 0))
        welt.uhr.weiter(RufumleitungBewerter.ENTWARNUNG_MS)
        w.laufen()
        welt.linien.g = Grundlinien()
        abos = listOf(abo("1", 0, false))
        w.laufen()
        abos = listOf(abo("1", 0, true))
        w.laufen()
        val tAn = Meldetexte.fuer(an().single())
        assertEquals("Rufumleitung eingeschaltet", tAn.titel)
        assertTrue("*#21#" in tAn.wasTun && "##21#" in tAn.wasTun && "##002#" in tAn.wasTun, tAn.wasTun)
        assertEquals("SIM-Slot 1", tAn.detail)
        val tAus = Meldetexte.fuer(aus().single())
        assertEquals("Rufumleitung ausgeschaltet", tAus.titel)
        assertFalse(welt.ereignisse.any { e -> e.nutzlast.values.any { Regex("\\+?\\d{6,}").containsMatchIn(it) } })
    }

    /**
     * **Eigenschaft (keine Doppelmeldung):** für jede Folge von Indikator-Werten (an/aus/unbekannt), SIM bereit oder
     * nicht, Sperrzustand und Zeitsprüngen wechseln sich `RUFUMLEITUNG_AN` und `RUFUMLEITUNG_AUS` je Abo streng ab –
     * nie zweimal „an“ ohne „aus“ dazwischen; „aus“ nur nach mindestens 5 min Ruhe; die erste Grundlinie meldet nie.
     */
    @Test
    fun `Eigenschaft - AN und AUS wechseln sich ab, AUS nur nach Ruhe, erster Lauf still`() = fuerAlle(
        Arb.list(
            Arb.bind(
                Arb.boolean().orNull(0.2),
                Arb.boolean(),
                Arb.boolean().orNull(0.1),
                Arb.long(0L..400_000L),
                ::Schritt,
            ),
            1..25,
        ),
        Arb.int(0..1),
        durchlaeufe = 500,
    ) { schritte, slot ->
        val welt = WaechterWelt()
        var lage = Rufumleitungslage(emptyList(), false)
        val waechter = RufumleitungWaechter({ lage }, welt.umgebung)
        var wert: Boolean? = null
        var seit = welt.uhr.lauf
        schritte.forEachIndexed { i, s ->
            welt.uhr.weiter(s.dt)
            if (s.wert != wert) seit = welt.uhr.lauf
            wert = s.wert
            lage = Rufumleitungslage(listOf(Rufabo("1", slot, wert, seit, s.bereit)), s.gesperrt)
            val vorher = welt.ereignisse.size
            waechter.laufen()
            if (i == 0) assertEquals(vorher, welt.ereignisse.size)
            welt.ereignisse.drop(vorher).filter { it.art == Ereignisart.RUFUMLEITUNG_AUS }.forEach { _ ->
                assertTrue(welt.uhr.lauf - seit >= RufumleitungBewerter.ENTWARNUNG_MS)
            }
        }
        val folge = welt.ereignisse.map { it.art }
        folge.zipWithNext().forEach { (a, b) -> assertTrue(a != b, folge.toString()) }
    }

    private data class Schritt(val wert: Boolean?, val bereit: Boolean, val gesperrt: Boolean?, val dt: Long)
}

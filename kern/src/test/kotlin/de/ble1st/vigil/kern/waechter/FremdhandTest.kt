package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.ANZAHL
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** #32 Fehlversuche (PF-S1), #33 Displaysperre (PD-1), #34 Biometrie-Kanarienvogel. */
class FremdhandTest {
    private class Zaehler(var s: Fehlversuchsstand = Fehlversuchsstand(), var wirft: Boolean = false) :
        Fehlversuchsablage {
        override fun lesen(): Fehlversuchsstand {
            check(!wirft) { "unlesbar" }
            return s
        }

        override fun schreiben(s: Fehlversuchsstand): Result<Unit> = Result.success(Unit).also { this.s = s }
    }

    /**
     * **PF-S1** (neu mit E-82) „SCHWELLE bei jedem Fehlversuch ≥ Schwelle, bis Erfolg“: Für jede Folge von
     * Fehlversuchen (`true`) und Erfolgen (`false`) entsteht für **jeden** Fehlversuch, dessen laufende Folge die
     * Schwelle erreicht oder überschreitet, genau ein `FEHLVERSUCHE_SCHWELLE`; ein Erfolg setzt zurück; jeder
     * Fehlversuch ist genau ein `FEHLVERSUCH`.
     */
    @Test
    fun `PF-S1 Schwelle bei jedem Fehlversuch ab der Schwelle, Erfolg setzt zurueck`() =
        Eigenschaft.fuerAlle(Arb.list(Arb.boolean(), 0..40), Arb.element(SCHWELLEN)) { folge, schwelle ->
            val w = WaechterWelt()
            val z = Zaehler()
            val f = FehlversuchsWaechter(z, { schwelle }, w.umgebung)
            var lauf = 0
            var erwartet = 0
            folge.forEach { falsch ->
                if (falsch) {
                    f.falsch()
                    lauf++
                    if (lauf >= schwelle) erwartet++
                } else {
                    f.richtig()
                    lauf = 0
                }
            }
            assertEquals(folge.count { it }, w.ereignisse.count { it.art == Ereignisart.FEHLVERSUCH })
            assertEquals(erwartet, w.ereignisse.count { it.art == Ereignisart.FEHLVERSUCHE_SCHWELLE })
            assertEquals(lauf, z.s.anzahl)
            w.ereignisse.filter { it.art == Ereignisart.FEHLVERSUCHE_SCHWELLE }
                .forEach { assertEquals(Meldestufe.WARNUNG, it.stufe) }
            w.ereignisse.filter { it.art == Ereignisart.FEHLVERSUCH }
                .forEach { assertEquals(Meldestufe.HINWEIS, it.stufe) }
        }

    @Test
    fun `Fehlversuche - Zaehler vor dem Ereignis gespeichert, Nutzlast Anzahl, Boot setzt nicht zurueck`() {
        val w = WaechterWelt()
        val z = Zaehler(Fehlversuchsstand(anzahl = 4, ersterWandMs = 1L))
        val f = FehlversuchsWaechter(z, { 5 }, w.umgebung)
        f.falsch()
        assertEquals(listOf("5", "5"), w.ereignisse.map { it.nutzlast.getValue(ANZAHL) })
        assertEquals(Ereignisart.FEHLVERSUCHE_SCHWELLE, w.ereignisse.last().art)
        assertTrue(z.s.schwelleGemeldet)
        // E-82: nach einem gescheiterten Neustart (Zähler bleibt) löst der nächste Fehlversuch erneut aus.
        f.falsch()
        assertEquals(2, w.ereignisse.count { it.art == Ereignisart.FEHLVERSUCHE_SCHWELLE })
        assertEquals("6", w.ereignisse.last().nutzlast.getValue(ANZAHL))
        // M5-D2-Befund 2: kein „6/5“ mehr.
        val text = w.ereignisse.first { it.art == Ereignisart.FEHLVERSUCH && it.nutzlast[ANZAHL] == "6" }.nutzlast[TEXT]
        assertEquals("Fehlversuch 6 (über der Schwelle 5) an der Displaysperre", text)
        f.richtig()
        assertEquals(0, z.s.anzahl)
        assertTrue(w.zustaende().any { it.contains("zurückgesetzt") })
    }

    @Test
    fun `Fehlversuche - unlesbarer Zaehler zaehlt ab der Schwelle weiter und meldet Ausfall`() {
        val w = WaechterWelt()
        val f = FehlversuchsWaechter(Zaehler(wirft = true), { 5 }, w.umgebung)
        f.falsch()
        assertTrue(w.ereignisse.any { it.art == Ereignisart.FEHLVERSUCHE_SCHWELLE })
        assertTrue(w.ausfaelle().isNotEmpty())
    }

    private val stufen = listOf(Sperrstufe.KEINE, Sperrstufe.NIEDRIG, Sperrstufe.MITTEL, Sperrstufe.HOCH)
    private val arbLage = arbitrary { rs ->
        val stufe = Arb.element(stufen).orNull(NULL_ANTEIL).sample(rs).value
        val sicher = stufe?.let { it > Sperrstufe.KEINE } ?: Arb.boolean().orNull(NULL_ANTEIL).sample(rs).value
        Sperrlage(sicher, stufe)
    }

    private fun schwaecher(alt: Sperrlage, neu: Sperrlage): Boolean {
        val entfernt = neu.keine && alt.vorhanden
        val a = alt.komplexitaet
        val n = neu.komplexitaet
        return entfernt || (a != null && n != null && n > Sperrstufe.KEINE && n < a)
    }

    /**
     * **PD-1** „Displaysperre: Ereignis nur bei Verschlechterung“: erster Lauf nie (auch „unsicher“ – kein
     * Dauer-Alarm am Emulator), danach genau dann, wenn die Sperre entfernt wurde oder die Stufe sank; zweimal
     * derselbe Ist ⇒ kein Ereignis.
     */
    @Test
    fun `PD-1 Displaysperre meldet nur Verschlechterung`() =
        Eigenschaft.fuerAlle(arbLage, arbLage) { alt, neu ->
            val erst = DisplaysperreBewerter.bewerten(null, alt)
            assertNull(erst.stufe)
            val b = DisplaysperreBewerter.bewerten(erst.stand, neu)
            assertEquals(schwaecher(erst.stand, neu), b.stufe != null) { "$alt → $neu: $b" }
            assertNull(DisplaysperreBewerter.bewerten(b.stand, neu).stufe)
        }

    @Test
    fun `Displaysperre - entfernt GEFAHR, geschwaecht WARNUNG, Soll-Abweichung nur mit verlangter Stufe`() {
        val w = WaechterWelt()
        var ist = Sperrlage(true, Sperrstufe.HOCH)
        var verlangt: Int? = null
        val d = DisplaysperreWaechter({ ist }, w.umgebung) { verlangt }
        d.laufen()
        assertTrue(w.ereignisse.isEmpty())
        ist = Sperrlage(true, Sperrstufe.NIEDRIG)
        d.laufen()
        assertEquals(Meldestufe.WARNUNG, w.ereignisse.single().stufe)
        verlangt = Sperrstufe.MITTEL
        ist = Sperrlage(false, Sperrstufe.KEINE)
        d.laufen()
        val neu = w.ereignisse.drop(1)
        assertEquals(listOf(Ereignisart.DISPLAYSPERRE_SCHWAECHER, Ereignisart.SOLL_ABWEICHUNG), neu.map { it.art })
        assertEquals(Meldestufe.GEFAHR, neu.first().stufe)
        assertEquals("required_password_complexity", neu.last().nutzlast.getValue(IDS))
    }

    @Test
    fun `Displaysperre - erster Lauf ohne Sperre ist Zustand, kein Ereignis, auch danach nicht`() {
        val w = WaechterWelt()
        val d = DisplaysperreWaechter({ Sperrlage(false, Sperrstufe.KEINE) }, w.umgebung) { null }
        d.laufen()
        d.laufen()
        assertTrue(w.ereignisse.isEmpty())
        assertTrue(w.zustaende().single().contains("Keine Displaysperre"))
        assertTrue("sicher=false" in w.linien.g.von(Waechter.DISPLAYSPERRE)!!.bekannt)
    }

    @Test
    fun `Displaysperre - unlesbar ist Ausfall, nie Ereignis`() {
        val w = WaechterWelt()
        DisplaysperreWaechter({ Sperrlage(null, null) }, w.umgebung) { null }.laufen()
        assertTrue(w.ereignisse.isEmpty())
        assertEquals(1, w.ausfaelle().size)
    }

    private class Kanarie(var zustand: Kanarienzustand = Kanarienzustand.GUELTIG, var anlegbar: Boolean = true) :
        Kanarienvogel {
        var angelegt = 0
        var verworfen = 0

        override fun zustand(): Kanarienzustand = zustand

        override fun anlegen(): Boolean = anlegbar.also { if (it) angelegt++ }

        override fun verwerfen() {
            verworfen++
        }
    }

    @Test
    fun `Biometrie - ohne Biometrie ruht der Waechter, kein Ereignis`() {
        val w = WaechterWelt()
        val k = Kanarie(anlegbar = false)
        val b = BiometrieWaechter(k, { false }, w.umgebung)
        b.laufen()
        b.laufen()
        assertTrue(w.ereignisse.isEmpty())
        assertEquals(setOf(BiometrieWaechter.RUHT), w.linien.g.von(Waechter.BIOMETRIE)!!.bekannt)
        assertEquals(1, w.zustaende().size)
    }

    @Test
    fun `Biometrie - ungueltiger Kanarienschluessel ergibt BIOMETRIE_NEU GEFAHR und neuen Schluessel`() {
        val w = WaechterWelt()
        val k = Kanarie()
        val b = BiometrieWaechter(k, { true }, w.umgebung)
        b.laufen()
        assertTrue(w.ereignisse.isEmpty())
        assertEquals(1, k.angelegt)
        b.laufen()
        assertTrue(w.ereignisse.isEmpty())
        k.zustand = Kanarienzustand.UNGUELTIG
        b.laufen()
        val e = w.ereignisse.single()
        assertEquals(Ereignisart.BIOMETRIE_NEU, e.art)
        assertEquals(Meldestufe.GEFAHR, e.stufe)
        assertEquals(1, k.verworfen)
        assertEquals(2, k.angelegt)
        assertTrue(w.zustaende().any { it.contains("neu angelegt") })
    }

    @Test
    fun `Biometrie - ruhender Waechter meldet neu eingerichtete Biometrie, nicht pruefbar ist still`() {
        val w = WaechterWelt()
        var bio = false
        val k = Kanarie(zustand = Kanarienzustand.NICHT_PRUEFBAR)
        val b = BiometrieWaechter(k, { bio }, w.umgebung)
        b.laufen()
        bio = true
        b.laufen()
        assertEquals(BiometrieWaechter.TEXT_NEU, w.ereignisse.single().nutzlast.values.first())
        b.laufen()
        assertEquals(1, w.ereignisse.size)
        assertFalse(w.ausfaelle().any())
    }

    private companion object {
        val SCHWELLEN = listOf(3, 4, 5, 7, 10)
        const val NULL_ANTEIL = 0.2
    }
}

package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.testing.Eigenschaft
import de.ble1st.vigil.testing.FakeUhr
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.pair
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Wächter-Gesundheit #23: Ausfall einmal je Ausfall (entprellt), Rückkehr als Zeile, Ausfall ≠ Zustand. */
class WaechterGesundheitTest {
    private class Ablage(var stand: Gesundheitsstand = Gesundheitsstand(), var wirft: Boolean = false) :
        Gesundheitsablage {
        override fun lesen(): Gesundheitsstand {
            check(!wirft) { "unlesbar" }
            return stand
        }

        override fun schreiben(stand: Gesundheitsstand): Result<Unit> {
            this.stand = stand
            return Result.success(Unit)
        }
    }

    private val uhr = FakeUhr()
    private val ablage = Ablage()
    private val befunde = mutableListOf<Waechterbefund>()
    private val g = Gesundheit(ablage, uhr) { befunde += it }

    @Test
    fun `Ausfall wird einmal gemeldet, weitere Ausfaelle entprellt, Rueckkehr nur als Zeile`() {
        assertEquals(Gesundheitsfolge.KEINE, g.erfolg(Waechter.SOLL_ABGLEICH))
        assertEquals(Gesundheitsfolge.AUSFALL_MELDEN, g.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar"))
        uhr.wand += 1_000
        assertEquals(Gesundheitsfolge.KEINE, g.ausfall(Waechter.SOLL_ABGLEICH, "anderer Grund"))
        val e = ablage.stand.von(Waechter.SOLL_ABGLEICH)
        assertEquals("anderer Grund", e.ausfall)
        assertEquals(uhr.wand - 1_000, e.ausfallSeitWandMs)
        assertEquals(Gesundheitsfolge.RUECKKEHR, g.erfolg(Waechter.SOLL_ABGLEICH))
        assertNull(ablage.stand.von(Waechter.SOLL_ABGLEICH).ausfall)
        assertEquals(listOf(Befundart.AUSFALL, Befundart.IN_ORDNUNG), befunde.map { it.art })
        assertEquals("Soll-Abgleich", befunde.first().quelle)
        assertEquals(Gesundheitsfolge.AUSFALL_MELDEN, g.ausfall(Waechter.SOLL_ABGLEICH, "neu"))
    }

    @Test
    fun `Waechter getrennt, letzter Lauf und Erfolg gefuehrt`() {
        g.ausfall(Waechter.PROTOKOLLKETTE, "nicht prüfbar")
        g.erfolg(Waechter.BOOT_ABGLEICH)
        assertEquals(1, befunde.size)
        val k = ablage.stand.von(Waechter.PROTOKOLLKETTE)
        assertEquals(uhr.wand, k.letzterLaufWandMs)
        assertNull(k.letzterErfolgWandMs)
        assertEquals(uhr.wand, ablage.stand.von(Waechter.BOOT_ABGLEICH).letzterErfolgWandMs)
    }

    @Test
    fun `unlesbare Ablage zaehlt als leer, gemeldetes Merkmal bleibt beim Lauf erhalten`() {
        g.gemeldetSetzen(Waechter.PROTOKOLLKETTE, "bruch:3")
        g.erfolg(Waechter.PROTOKOLLKETTE)
        assertEquals("bruch:3", g.gemeldet(Waechter.PROTOKOLLKETTE))
        ablage.wirft = true
        assertEquals(Gesundheitsstand(), g.stand())
        assertEquals(Gesundheitsfolge.AUSFALL_MELDEN, g.ausfall(Waechter.MELDER, "nicht erlaubt"))
    }

    @Test
    fun `M7 Befund 1 - Ausfall plus nachfolgender Erfolg beendet den Ausfall mit Zeile wieder in Ordnung`() {
        g.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar")
        g.ausfall(Waechter.MELDER, "Benachrichtigungen nicht erlaubt")
        assertTrue(ablage.stand.von(Waechter.SOLL_ABGLEICH).faellt && ablage.stand.von(Waechter.MELDER).faellt)
        uhr.wand += 60_000
        assertEquals(Gesundheitsfolge.RUECKKEHR, g.erfolg(Waechter.SOLL_ABGLEICH))
        assertEquals(Gesundheitsfolge.RUECKKEHR, g.erfolg(Waechter.MELDER))
        assertTrue(ablage.stand.je.values.none { it.faellt }, "kein Ausfall mehr ⇒ Startseite ohne „Achtung“")
        val zeilen = befunde.filter { it.art == Befundart.IN_ORDNUNG }
        assertEquals(listOf("Soll-Abgleich", "Benachrichtigungen"), zeilen.map { it.quelle })
        assertTrue(zeilen.all { it.text == "wieder in Ordnung" })
        assertEquals(uhr.wand, ablage.stand.von(Waechter.MELDER).letzterErfolgWandMs)
    }

    @Test
    fun `M7 Befund 1 - ohne Device Owner zaehlt ein Ausfall nicht, mit Device Owner bleibt er ein Ausfall`() {
        var deviceOwner = false
        val mitDo = Gesundheit(ablage, uhr, verwaltet = { deviceOwner }) { befunde += it }
        assertEquals(Gesundheitsfolge.WARTET, mitDo.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar"))
        assertEquals(Gesundheitsfolge.WARTET, mitDo.ausfall(Waechter.MELDER, "Benachrichtigungen nicht erlaubt"))
        assertFalse(ablage.stand.von(Waechter.SOLL_ABGLEICH).faellt)
        assertTrue(befunde.isEmpty(), "nichts gemeldet, nichts protokolliert")
        assertEquals(setOf("SOLL_ABGLEICH", "MELDER"), mitDo.wartend().keys)
        mitDo.erfolg(Waechter.SOLL_ABGLEICH)
        assertEquals(setOf("MELDER"), mitDo.wartend().keys)
        // (iv) Echter Fehler mit Device Owner bleibt ein Ausfall.
        deviceOwner = true
        assertEquals(Gesundheitsfolge.AUSFALL_MELDEN, mitDo.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar"))
        assertTrue(ablage.stand.von(Waechter.SOLL_ABGLEICH).faellt)
        assertEquals(Befundart.AUSFALL, befunde.single().art)
        // Nicht lesbare Verwaltung zählt als verwaltet (ein Ausfall eher doppelt als gar nicht).
        val unlesbar = Gesundheit(ablage, uhr, verwaltet = { error("Binder") }) { befunde += it }
        assertEquals(Gesundheitsfolge.AUSFALL_MELDEN, unlesbar.ausfall(Waechter.KONTEN, "Konten nicht lesbar"))
    }

    @Test
    fun `W-02 Rollenverlust nach zwei Messungen ist GEFAHR, Ausfaelle zaehlen dann wieder, Rueckkehr als Zeile`() {
        var deviceOwner = true
        val gefahren = mutableListOf<Mitteilung>()
        val ges = Gesundheit(ablage, uhr, verwaltet = { deviceOwner }, gefahr = { gefahren += it }) { befunde += it }
        assertEquals(Rollenfolge.UNVERAENDERT, ges.rolleMessen())
        deviceOwner = false
        // erste Messung „nicht verwaltet“: noch kein Verlust, der Ausfall wartet (kein einzelner Lesefehler)
        assertEquals(Gesundheitsfolge.WARTET, ges.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar"))
        assertTrue(gefahren.isEmpty())
        // zu früh: dieselbe Gelegenheit zählt nicht doppelt
        assertEquals(Rollenfolge.UNVERAENDERT, ges.rolleMessen())
        uhr.weiter(Gesundheit.MESSABSTAND_MS)
        assertEquals(Rollenfolge.VERLOREN, ges.rolleMessen())
        val m = gefahren.single()
        assertEquals(Meldestufe.GEFAHR, m.stufe)
        assertTrue(befunde.any { it.art == Befundart.ZUSTAND && it.quelle == "Geräteverwaltung" })
        // weiter nicht verwaltet: nur einmal gemeldet, der Ausfall eines Wächters zählt (still, ohne eigene Meldung)
        assertEquals(Rollenfolge.UNVERAENDERT, ges.rolleMessen())
        val davor = befunde.size
        assertEquals(Gesundheitsfolge.AUSFALL_MELDEN, ges.ausfall(Waechter.MELDER, "nicht erlaubt"))
        assertTrue(ablage.stand.von(Waechter.MELDER).faellt)
        assertEquals(davor, befunde.size)
        assertEquals(1, gefahren.size)
        deviceOwner = true
        assertEquals(Rollenfolge.WIEDER, ges.rolleMessen())
        assertEquals(Befundart.IN_ORDNUNG, befunde.last().art)
    }

    @Test
    fun `W-02 Erststart ohne je verwaltet zu sein bleibt WARTET, onDisabled und onDisableRequested melden GEFAHR`() {
        val deviceOwner = false
        val gefahren = mutableListOf<Mitteilung>()
        val ges = Gesundheit(ablage, uhr, verwaltet = { deviceOwner }, gefahr = { gefahren += it }) { befunde += it }
        repeat(3) {
            uhr.weiter(Gesundheit.MESSABSTAND_MS)
            assertEquals(Gesundheitsfolge.WARTET, ges.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar"))
        }
        assertTrue(gefahren.isEmpty())
        // Anfrage: Meldung, Rolle bleibt wie sie ist
        assertEquals(Rollenfolge.UNVERAENDERT, ges.rolleEntzogen(angefragt = true))
        assertEquals(1, gefahren.size)
        // onDisabled: sofort verloren, nur einmal
        assertEquals(Rollenfolge.VERLOREN, ges.rolleEntzogen())
        assertEquals(Rollenfolge.UNVERAENDERT, ges.rolleEntzogen())
        assertEquals(2, gefahren.size)
        assertTrue(gefahren.all { it.stufe == Meldestufe.GEFAHR })
        // nach dem Verlust zählt auch hier der Ausfall eines Wächters
        assertEquals(Gesundheitsfolge.AUSFALL_MELDEN, ges.ausfall(Waechter.MELDER, "x"))
    }

    @Test
    fun `Eigenschaft - Zustand ist das Ergebnis des letzten Laufs je Waechter, Meldung nur bei Wechsel`() {
        val laeufe = Arb.list(Arb.pair(Arb.enum<Waechter>(), Arb.boolean()), 0..40)
        Eigenschaft.fuerAlle(laeufe, durchlaeufe = 500) { folge ->
            val a = Ablage()
            val zeilen = mutableListOf<Waechterbefund>()
            val ges = Gesundheit(a, uhr) { zeilen += it }
            var erwartetAusfall = 0
            var erwartetRueckkehr = 0
            val letzter = mutableMapOf<Waechter, Boolean>()
            folge.forEach { (w, erfolg) ->
                val fiel = letzter[w] == false
                if (erfolg) ges.erfolg(w) else ges.ausfall(w, "Grund ${w.ordinal}")
                if (erfolg && fiel) erwartetRueckkehr++
                if (!erfolg && !fiel) erwartetAusfall++
                letzter[w] = erfolg
            }
            Waechter.entries.forEach { w ->
                assertEquals(letzter[w] == false, a.stand.von(w).faellt, "Zustand von $w nach $folge")
            }
            assertEquals(erwartetAusfall, zeilen.count { it.art == Befundart.AUSFALL })
            assertEquals(erwartetRueckkehr, zeilen.count { it.art == Befundart.IN_ORDNUNG })
        }
    }
}

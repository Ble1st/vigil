package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.testing.FakeUhr
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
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
}

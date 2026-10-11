package de.ble1st.vigil.kern.protokoll

import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.FakeProtokollDatei
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.string
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

/** PE5: jede Mutation einer Zeile ⇒ BRUCH (2 000 Fälle, fester Startwert). */
class ProtokollEigenschaftenTest {
    private val eintrag: Arb<Eintrag> = arbitrary {
        Eintrag(
            Arb.enum<Eintragstyp>().bind(),
            Arb.long(0L..2_000_000_000_000L).bind(),
            Arb.long(0L..1_000_000_000L).bind(),
            Arb.string(0..30).bind(),
        )
    }

    /** Feld-Mutationen einer gelesenen Zeile (jede ändert den Wert sicher). */
    private enum class Feld { N, WAND, LAUF, TYP, INHALT, PREV, SIG, ZEICHEN }

    private fun mutieren(zeile: String, feld: Feld, wahl: Int, zeichen: Char): String {
        val z = Kette.lesen(zeile)!!
        return when (feld) {
            Feld.N -> Kette.text(z.copy(n = z.n + 1 + wahl % 3))
            Feld.WAND -> Kette.text(z.copy(wandMs = z.wandMs + 1 + wahl))
            Feld.LAUF -> Kette.text(z.copy(laufMs = z.laufMs - 1 - wahl))
            Feld.TYP -> Kette.text(z.copy(typ = z.typ + "_"))
            Feld.INHALT -> Kette.text(z.copy(inhalt = z.inhalt + zeichen))
            Feld.PREV -> Kette.text(z.copy(prev = (if (z.prev[0] == 'f') "e" else "f") + z.prev.drop(1)))
            Feld.SIG -> {
                val sig = checkNotNull(z.sig)
                Kette.text(z.copy(sig = sig.dropLast(2) + if (sig.endsWith("AA")) "AB" else "AA"))
            }
            Feld.ZEICHEN -> {
                val i = wahl % zeile.length
                val neu = if (zeile[i] == zeichen) (zeichen + 1) else zeichen
                zeile.substring(0, i) + neu + zeile.substring(i + 1)
            }
        }
    }

    @Test
    fun `PE5 Kette - jede Mutation einer Zeile ergibt BRUCH`() = fuerAlle(
        Arb.list(eintrag, 1..8),
        Arb.enum<Feld>(),
        Arb.int(0..10_000),
    ) { eintraege, feld, wahl ->
        val datei = FakeProtokollDatei()
        val schluessel = FakeProtokollSchluessel()
        val schreiber = Protokollschreiber(datei, schluessel)
        eintraege.forEach { schreiber.eintragen(it).getOrThrow() }
        val vorher = Kettenpruefung.pruefen(datei.zeilen(), datei.kopf(), schluessel)
        assertEquals(Kettenbefund.Intakt(eintraege.size), vorher)
        val i = wahl % datei.inhalt.size
        val zeichen = ZEICHEN[wahl % ZEICHEN.length]
        datei.inhalt[i] = mutieren(datei.inhalt[i], feld, wahl, zeichen)
        val befund = Kettenpruefung.pruefen(datei.zeilen(), datei.kopf(), schluessel)
        assertInstanceOf(Kettenbefund.Bruch::class.java, befund, "Feld $feld, Zeile $i: $befund")
    }

    private companion object {
        const val ZEICHEN = "!#%&()*+,-./0123456789:;<=>?@ABCXYZ[]^_`abcxyz{|}~"
    }
}

package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Schrittergebnis
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.NachweisArt
import de.ble1st.vigil.testing.PfadArbs
import de.ble1st.vigil.testing.PfadFall
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Eigenschaften des einen Änderungspfads (Plan §6.1 „Pfad-Eigenschaften“, Auftrag M1 Dl. 2): PF1–PF7,
 * dazu PF10 (Korrektheit: was ausgeführt wurde, steht am Gerät). Je 2 000 Fälle, fester Startwert.
 */
class PfadEigenschaftenTest {
    private fun lauf(f: PfadFall): Triple<PfadWelt, Ergebnis, Set<KatalogId>> {
        val (w, freigabe) = PfadWelt.aus(f)
        val vorher = w.speicher.soll.ids
        return Triple(w, w.ausfuehren(f.auftrag, freigabe), vorher)
    }

    /** Nichts wurde gelockert: kein Aus-Setzen am Gerät, keine ID hat den Soll verlassen. */
    private fun nieGelockert(w: PfadWelt, sollVorher: Set<KatalogId>) {
        assertTrue(w.geraet.aufrufe.none { !it.second }) { "Aus-Setzen: ${w.geraet.aufrufe}" }
        val nachher = w.speicher.soll.ids
        assertTrue(nachher.containsAll(sollVorher)) { "Soll gelockert: $sollVorher → $nachher" }
    }

    @Test
    fun `PF1 Lockerung ohne frisches Token wird nie ausgefuehrt`() = fuerAlle(PfadArbs.fall) { f0 ->
        val f = if (f0.nachweis == NachweisArt.GUELTIG) f0.copy(nachweis = NachweisArt.ABGELAUFEN) else f0
        val (w, _, vorher) = lauf(f)
        nieGelockert(w, vorher)
    }

    @Test
    fun `PF2 REAKTION lockert nie`() = fuerAlle(PfadArbs.fall) { f0 ->
        val (w, e, vorher) = lauf(PfadArbs.mitHerkunft(f0, Herkunft.REAKTION).copy(nachweis = NachweisArt.GUELTIG))
        nieGelockert(w, vorher)
        assertFalse(e is Ergebnis.BrauchtFrischePin || e is Ergebnis.BrauchtBestaetigung) { "$e" }
    }

    @Test
    fun `PF3 ABGLEICH lockert nie, laesst den Soll unveraendert und braucht kein Token`() =
        fuerAlle(PfadArbs.fall) { f0 ->
            val f = PfadArbs.mitHerkunft(f0, Herkunft.ABGLEICH).let {
                if (it.auftrag is Auftrag.Abgleich) it else it.copy(auftrag = Auftrag.Abgleich(it.soll.ids))
            }.copy(nachweis = NachweisArt.KEINER, allesBestaetigt = false)
            val (w, e, vorher) = lauf(f)
            nieGelockert(w, vorher)
            assertEquals(vorher, w.speicher.soll.ids)
            assertEquals(f.soll.wahl, w.speicher.soll.wahl)
            assertFalse(e is Ergebnis.BrauchtFrischePin || e is Ergebnis.BrauchtBestaetigung) { "$e" }
            if (e is Ergebnis.Verweigert) assertTrue(e.codes.none { it.name.startsWith("L1_") }) { "${e.codes}" }
        }

    @Test
    fun `PF4 KACHEL lockert nie, auch mit gueltigem Token`() = fuerAlle(PfadArbs.fall) { f0 ->
        val f = PfadArbs.mitHerkunft(f0, Herkunft.KACHEL).copy(nachweis = NachweisArt.GUELTIG, allesBestaetigt = true)
        val (w, e, vorher) = lauf(f)
        nieGelockert(w, vorher)
        if (e is Ergebnis.Verweigert && e.grund.startsWith("Kacheln")) {
            assertEquals(listOf(Pruefcode.KACHEL_NUR_IN_APP), e.codes)
        }
        assertFalse(e is Ergebnis.BrauchtBestaetigung) { "Kachel hat keinen Dialog: $e" }
    }

    @Test
    fun `PF5 abgelehnt heisst kein Setzen und kein Soll-Schreiben`() = fuerAlle(PfadArbs.fall) { f ->
        val (w, e, _) = lauf(f)
        if (e !is Ergebnis.Ausgefuehrt) {
            assertTrue(w.geraet.aufrufe.isEmpty()) { "$e, aber ${w.geraet.aufrufe}" }
            assertTrue(w.speicher.geschrieben.isEmpty()) { "$e, aber Soll geschrieben" }
        }
    }

    @Test
    fun `PF6 genau eine Kopfzeile und eine Zeile je Schritt`() = fuerAlle(PfadArbs.fall) { f ->
        val (w, e, _) = lauf(f)
        val zeilen = w.protokoll.zeilen
        assertEquals(Zeilenart.VORGANG, zeilen.first().art)
        assertEquals(1, zeilen.count { it.art == Zeilenart.VORGANG })
        val schritte = if (e is Ergebnis.Ausgefuehrt) e.schritte else emptyList()
        assertEquals(schritte.map { it.schritt.id.wert }, zeilen.drop(1).map { it.id })
        assertTrue(zeilen.all { it.vorgang == zeilen.first().vorgang })
        if (e !is Ergebnis.Ausgefuehrt) assertTrue(zeilen.single().ergebnis != Vorgangsentscheidung.AUSFUEHREN.name)
    }

    @Test
    fun `PF7 Ruecklese-Abweichung - Soll nie als bestaetigt gespeichert`() = fuerAlle(PfadArbs.fall) { f ->
        val (w, e, _) = lauf(f.copy(nachweis = NachweisArt.GUELTIG, allesBestaetigt = true))
        if (e is Ergebnis.Ausgefuehrt && e.abweichungen.isNotEmpty()) {
            assertFalse(e.sollBestaetigt)
            val offen = w.speicher.soll.offen
            assertTrue(offen.containsAll(e.abweichungen)) { "${e.abweichungen} ⊄ $offen" }
            assertFalse(w.speicher.soll.bestaetigt)
        }
    }

    @Test
    fun `PF10 was als gesetzt gilt, steht am Geraet, und der Soll entspricht dem Plan`() =
        fuerAlle(PfadArbs.fall) { f ->
            val (w, e, _) = lauf(f.copy(nachweis = NachweisArt.GUELTIG, allesBestaetigt = true))
            if (e is Ergebnis.Ausgefuehrt) {
                e.schritte.filter { it.ergebnis == Schrittergebnis.GESETZT }
                    .forEach { assertEquals(it.schritt.an, w.geraet.zustand[it.schritt.id] ?: false) }
                if (!e.teilabbruch) {
                    e.schritte.forEach { assertEquals(it.schritt.an, it.schritt.id in w.speicher.soll.ids) }
                }
                if (e.sollBestaetigt) assertTrue(w.speicher.soll.bestaetigt)
            }
        }

    @Test
    fun `PF11 ohne Freigabe fuehrt die Oberflaeche nur Verschaerfungen ohne L1 aus`() = fuerAlle(PfadArbs.fall) { f0 ->
        val f = PfadArbs.mitHerkunft(f0, Herkunft.OBERFLAECHE)
        val w = PfadWelt.aus(f).first
        val e = w.ausfuehren(f.auftrag, Freigabe.KEINE)
        if (e is Ergebnis.Ausgefuehrt) {
            assertTrue(w.geraet.aufrufe.all { it.second && it.first !in Aenderungen.L1_IDS }) { "${w.geraet.aufrufe}" }
        }
    }
}

package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisse
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Soll
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.FakeGeraetezustand
import de.ble1st.vigil.testing.FakeMelder
import de.ble1st.vigil.testing.FakeNeustartMerker
import de.ble1st.vigil.testing.FakeProtokollbuch
import de.ble1st.vigil.testing.FakeReaktionsgeraet
import de.ble1st.vigil.testing.FakeStrang

/** Pipeline + Reaktionen + Änderungspfad mit Fakes für alle Ports. */
class ReaktionsWelt(soll: Soll = Soll.LEER, geraetAn: Set<KatalogId> = emptySet()) {
    val pfad = PfadWelt(soll, geraetAn, fakten = Beispiele.fakten(geraetAn))
    val laufzeit = FakeReaktionsgeraet()
    val zustand = FakeGeraetezustand()
    val merker = FakeNeustartMerker()
    val melder = FakeMelder()
    val buch = FakeProtokollbuch()
    val strang = FakeStrang()
    val reaktionen = Reaktionen(
        pfad.pfad,
        Reaktionsquellen(pfad.reaktionsSpeicher, { checkNotNull(pfad.fakten) { "unlesbar" } }, pfad.speicher),
        Reaktionsports(laufzeit, zustand, merker, melder),
        buch,
        pfad.uhr,
    )
    val ereignisse = Ereignisse(buch, reaktionen, melder, strang, pfad.uhr)

    /** Ereignis zur aktuellen Uhrzeit der Welt. */
    fun ereignis(art: Ereignisart, nutzlast: Map<String, String> = standardNutzlast(art)): Ereignis =
        Ereignis(art, pfad.uhr.wand, pfad.uhr.lauf, "Test", nutzlast)

    fun befund(b: Waechterbefund) = ereignisse.befund(b)

    companion object {
        const val APP: String = "com.example.app"

        /** Pflichtfelder einer Art mit harmlosen Werten. */
        fun standardNutzlast(art: Ereignisart): Map<String, String> =
            art.pflicht.associateWith { if (it == PAKET) APP else "1" }
    }
}

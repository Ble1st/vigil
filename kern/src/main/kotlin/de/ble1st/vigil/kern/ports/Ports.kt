package de.ble1st.vigil.kern.ports

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Wirkungsart

/**
 * Port: liefert die Fakten der Prüfstelle zum Ausführungszeitpunkt (`:geraet/FaktenSammler`, M2). Einzelne
 * unlesbare Fakten kommen als `null`; wirft der Aufruf, verweigert der Änderungspfad jede Verschärfung.
 */
fun interface FaktenQuelle {
    fun fakten(): Fakten
}

/**
 * Eine Maßnahme setzt und liest genau eine Katalog-ID (Implementierung in `:geraet`, M2).
 * [ist] `null` = nicht lesbar (z. B. DHCP-Hostname vor dem asynchronen Rücklesen).
 */
interface Massnahme {
    val id: KatalogId
    val wirkung: Wirkungsart

    fun ist(): Boolean?

    fun setzen(an: Boolean): Result<Unit>
}

/** Port: die Maßnahmen-Tabelle in `:geraet` – je Katalog-ID genau eine Maßnahme (Plan §6.4 Regel 4). */
interface Massnahmen {
    fun alle(): List<Massnahme>
}

/** Ergebnis der Vollständigkeitsprüfung „jede ID hat genau eine Maßnahme“. */
data class Massnahmenluecken(
    val ohneMassnahme: Set<KatalogId>,
    val ohneKatalog: Set<KatalogId>,
    val doppelt: Set<KatalogId>,
    val falscheWirkung: Set<KatalogId>,
) {
    val vollstaendig: Boolean
        get() = ohneMassnahme.isEmpty() && ohneKatalog.isEmpty() && doppelt.isEmpty() && falscheWirkung.isEmpty()

    companion object {
        /** Vergleicht eine Maßnahmen-Tabelle mit dem Katalog (Architekturtest in M2 gegen `DpmGeraet`). */
        fun pruefen(massnahmen: Massnahmen): Massnahmenluecken {
            val alle = massnahmen.alle()
            val ids = alle.map { it.id }
            return Massnahmenluecken(
                ohneMassnahme = (Katalog.ids - ids.toSet()).toSortedSet(),
                ohneKatalog = (ids.toSet() - Katalog.ids).toSortedSet(),
                doppelt = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.toSortedSet(),
                falscheWirkung = alle.filter { m -> Katalog.finde(m.id)?.let { it.wirkung != m.wirkung } == true }
                    .mapTo(sortedSetOf()) { it.id },
            )
        }
    }
}

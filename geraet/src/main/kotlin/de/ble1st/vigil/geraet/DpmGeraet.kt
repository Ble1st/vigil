package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.ports.Geraet

/**
 * Das Gerät für den Änderungspfad (Port `Geraet`, Plan §2.2): setzt und liest jede Katalog-ID über genau eine
 * Maßnahme der [Massnahmentabelle]. **Einzige Aufrufstelle von `Massnahme.setzen`** außerhalb von `kern/aenderung`
 * (Konsist-Positivliste); aufgerufen wird [setzen] nur vom Änderungspfad.
 *
 * Fail-closed: Ohne Device Owner wirft [unterstuetzt] – der Pfad bricht dann vor jeder Wirkung ab, statt den Soll
 * mit „nicht unterstützt“ fortzuschreiben. Gesetzt wird nie auf dem Hauptfaden (Plan §2.8).
 */
class DpmGeraet(private val z: DpmZugriff, private val tabelle: Massnahmentabelle) : Geraet {
    fun istDeviceOwner(): Boolean = runCatching { z.istDeviceOwner() }.getOrDefault(false)

    override fun unterstuetzt(): Set<KatalogId> {
        check(istDeviceOwner()) { "Vigil ist nicht Device Owner" }
        return tabelle.alle().filter { it.unterstuetzt() }.mapTo(sortedSetOf()) { it.id }
    }

    override fun ist(id: KatalogId): Boolean? = tabelle.finde(id)?.ist()

    override fun setzen(id: KatalogId, an: Boolean): Result<Unit> {
        val m = tabelle.finde(id)
        return when {
            m == null -> Result.failure(IllegalArgumentException("keine Maßnahme für $id"))
            !istDeviceOwner() -> Result.failure(IllegalStateException("Vigil ist nicht Device Owner"))
            runCatching { z.hauptfaden() }.getOrDefault(true) ->
                Result.failure(IllegalStateException("Setzen nie auf dem Hauptfaden (Plan §2.8)"))
            !m.unterstuetzt() ->
                Result.failure(UnsupportedOperationException("$id auf diesem Gerät nicht unterstützt"))
            else -> m.setzen(an)
        }
    }
}

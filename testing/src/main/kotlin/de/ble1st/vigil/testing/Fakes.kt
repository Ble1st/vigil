package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Wirkungsart
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Massnahme
import de.ble1st.vigil.kern.ports.Massnahmen

/** Fakten-Port mit festen Werten; `wirft` simuliert einen Sammler, der gar nichts lesen kann. */
class FakeFaktenQuelle(var fakten: Fakten = Beispiele.fakten(), var wirft: Boolean = false) : FaktenQuelle {
    override fun fakten(): Fakten {
        check(!wirft) { "Fakten nicht lesbar" }
        return fakten
    }
}

/** In-Memory-Maßnahme: merkt den Zustand, kann still ignorieren oder fehlschlagen (Konzept §5d). */
class FakeMassnahme(
    override val id: KatalogId,
    override val wirkung: Wirkungsart,
    var an: Boolean? = false,
    var ignoriertStill: Boolean = false,
    var schlaegtFehl: Boolean = false,
) : Massnahme {
    val aufrufe: MutableList<Boolean> = mutableListOf()

    override fun ist(): Boolean? = an

    override fun setzen(an: Boolean): Result<Unit> {
        aufrufe += an
        if (schlaegtFehl) return Result.failure(IllegalStateException("Setzen fehlgeschlagen: $id"))
        if (!ignoriertStill) this.an = an
        return Result.success(Unit)
    }
}

/** Maßnahmen-Tabelle für Tests; Standard = je Katalog-ID genau eine Maßnahme mit passender Wirkungsart. */
class FakeMassnahmen(
    val liste: List<FakeMassnahme> = Katalog.alle.map { FakeMassnahme(it.id, it.wirkung) },
) : Massnahmen {
    override fun alle(): List<Massnahme> = liste
}

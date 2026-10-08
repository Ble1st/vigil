package de.ble1st.vigil.testing

import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Besitzablage
import de.ble1st.vigil.kern.automatik.Laufzeitgeraet
import de.ble1st.vigil.kern.automatik.Termin
import de.ble1st.vigil.kern.automatik.Terminablage
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.automatik.Zubehoerablage
import de.ble1st.vigil.kern.modell.KatalogId

/**
 * Nutzerrestriktionen im Speicher (Port `Laufzeitgeraet`); [aktiv] = gesetzte Restriktionen, [ids] = Restriktion →
 * Katalog-ID (E-65), [schlaegtFehl] lässt das Setzen scheitern.
 */
class FakeLaufzeitgeraet(
    val aktiv: MutableSet<String> = sortedSetOf(),
    var ids: Map<String, KatalogId> = mapOf("no_config_location" to KatalogId("location_enforce")),
    var schlaegtFehl: Set<String> = emptySet(),
) : Laufzeitgeraet {
    val aufrufe: MutableList<Pair<String, Boolean>> = mutableListOf()

    override fun ist(restriktion: String): Boolean = restriktion in aktiv

    override fun setzen(restriktion: String, an: Boolean): Result<Unit> {
        aufrufe += restriktion to an
        if (restriktion in schlaegtFehl) return Result.failure(IllegalStateException("Setzen fehlgeschlagen"))
        if (an) aktiv += restriktion else aktiv -= restriktion
        return Result.success(Unit)
    }

    override fun katalogId(restriktion: String): KatalogId? = ids[restriktion]
}

/** Besitzlisten im Speicher; [lesenWirft]/[schreibenScheitert] simulieren eine kaputte Datei. */
class FakeBesitzablage(
    val je: MutableMap<String, Set<String>> = mutableMapOf(),
    var lesenWirft: Boolean = false,
    var schreibenScheitert: Boolean = false,
) : Besitzablage {
    override fun liste(besitzer: String): Result<Set<String>> =
        if (lesenWirft) Result.failure(IllegalStateException("unlesbar")) else Result.success(je[besitzer].orEmpty())

    override fun ersetzen(besitzer: String, eintraege: Set<String>): Result<Unit> {
        if (schreibenScheitert) return Result.failure(IllegalStateException("nicht schreibbar"))
        if (eintraege.isEmpty()) je -= besitzer else je[besitzer] = eintraege.toSortedSet()
        return Result.success(Unit)
    }
}

/** Termine im Speicher. */
class FakeTerminablage(val je: MutableMap<Alarmart, Termin> = mutableMapOf()) : Terminablage {
    override fun lesen(): Map<Alarmart, Termin> = je.toMap()

    override fun schreiben(termin: Termin): Result<Unit> {
        je[termin.art] = termin
        return Result.success(Unit)
    }

    override fun entfernen(art: Alarmart): Result<Unit> {
        je -= art
        return Result.success(Unit)
    }
}

/** Zubehör-Liste im Speicher. */
class FakeZubehoerablage(val liste: MutableList<Zubehoer> = mutableListOf()) : Zubehoerablage {
    override fun lesen(): List<Zubehoer> = liste.toList()

    override fun merken(z: Zubehoer): Result<Unit> {
        val alt = liste.firstOrNull { it.schluessel == z.schluessel }
        liste.removeAll { it.schluessel == z.schluessel }
        liste += z.copy(vertraut = alt?.vertraut ?: false)
        return Result.success(Unit)
    }

    override fun vertrauen(schluessel: String, vertraut: Boolean): Result<Boolean> {
        val i = liste.indexOfFirst { it.schluessel == schluessel }
        if (i < 0) return Result.success(false)
        liste[i] = liste[i].copy(vertraut = vertraut)
        return Result.success(true)
    }

    override fun entfernen(schluessel: String): Result<Boolean> =
        Result.success(liste.removeAll { it.schluessel == schluessel })
}

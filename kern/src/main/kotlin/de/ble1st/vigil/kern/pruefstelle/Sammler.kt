package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.BESTAETIGUNGSWORT
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil

/** Art eines Befunds; die Reihenfolge ist die Strenge. */
internal enum class Art { ERLAUBEN, BESTAETIGEN, VERWEIGERN }

/** Sammelt Befunde der Regeln und bildet daraus das Urteil (Warden `urteil.rs` `Sammler`). */
internal class Sammler {
    private val befunde = mutableListOf<Pair<Pruefcode, Art>>()
    private val betroffen = sortedSetOf<String>()

    fun befund(code: Pruefcode, art: Art, ids: Iterable<KatalogId> = emptyList()) {
        befunde += code to art
        ids.forEach { betroffen += it.wert }
    }

    fun befundPakete(code: Pruefcode, art: Art, pakete: Iterable<String>) {
        befunde += code to art
        betroffen += pakete
    }

    /**
     * `ohneDialog`: Reaktion oder Kiosk-Boot – BESTÄTIGEN gilt als VERWEIGERN.
     * `ueberKachel`: zusätzlich [Pruefcode.KACHEL_NUR_IN_APP].
     */
    fun urteil(ausstiege: Int, ohneDialog: Boolean, ueberKachel: Boolean): Urteil {
        var art = befunde.maxOfOrNull { it.second } ?: Art.ERLAUBEN
        if (art == Art.BESTAETIGEN && (ohneDialog || ueberKachel)) {
            art = Art.VERWEIGERN
            if (ueberKachel) befunde += Pruefcode.KACHEL_NUR_IN_APP to Art.VERWEIGERN
        }
        val codes = Pruefcode.entries.filter { c -> befunde.any { it.first == c } }
        return when (art) {
            Art.ERLAUBEN -> Urteil.Erlaubt(ausstiege)
            Art.BESTAETIGEN -> Urteil.Bestaetigung(
                codes = codes,
                wort = BESTAETIGUNGSWORT.takeIf { codes.any(Pruefcode::verlangtWort) },
                betroffen = betroffen.toSortedSet(),
                ausstiege = ausstiege,
            )
            Art.VERWEIGERN -> Urteil.Verweigert(codes, betroffen.toSortedSet(), ausstiege)
        }
    }
}

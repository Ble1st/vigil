package de.ble1st.vigil.kern.profil

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Plan
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zuordnung
import de.ble1st.vigil.kern.modell.Zusatz

/**
 * Stufen, Zusatz und Einzelschalter (Plan §4.1, Konzept §2.4, Warden `PolicyProfiles`):
 * * Alltag ⊂ Festung; eine Stufe ist ein **Zielzustand** für die Stufen-IDs.
 * * Zusatz Unterwegs ist **additiv**: Ein schaltet nur ein, Aus schaltet nur seine IDs außerhalb der Stufe ab.
 * * Einzelschalter (`forensik_schutz`, `usb_otg`) und Experte-IDs liegen außerhalb; ein Stufenwechsel ändert
 *   sie nie.
 *
 * Alles rein: Die Mengen kommen aus der [Katalog]-Zuordnung, die Prüfung macht die Prüfstelle.
 */
object Profile {
    val ALLTAG: Set<KatalogId> = Katalog.mit(Zuordnung.ALLTAG)
    val FESTUNG: Set<KatalogId> = (ALLTAG + Katalog.mit(Zuordnung.FESTUNG)).toSortedSet()
    val UNTERWEGS: Set<KatalogId> = Katalog.mit(Zuordnung.UNTERWEGS)
    val EINZELSCHALTER: Set<KatalogId> = Katalog.mit(Zuordnung.EINZELSCHALTER)

    fun ids(stufe: Stufe?): Set<KatalogId> = when (stufe) {
        null -> emptySet()
        Stufe.ALLTAG -> ALLTAG
        Stufe.FESTUNG -> FESTUNG
    }

    fun ids(zusatz: Zusatz): Set<KatalogId> = when (zusatz) {
        Zusatz.UNTERWEGS -> UNTERWEGS
    }

    /**
     * Wirksame Soll-Menge: Stufe ∪ Zusätze ∪ Einzelschalter, ohne IDs, die laut [fakten] nicht wirken
     * (`frp_policy` nur mit mindestens einem FRP-Konto; unlesbar ⇒ aus).
     */
    fun wirksam(stufe: Stufe?, zusatz: Set<Zusatz>, einzelschalter: Set<KatalogId>, fakten: Fakten): Set<KatalogId> =
        wirksam(stufe, zusatz, einzelschalter, fakten.frpKonten)

    /** Wie oben mit dem einzigen Fakt, den die Wirksamkeit braucht (`null` = nicht lesbar ⇒ `frp_policy` aus). */
    fun wirksam(stufe: Stufe?, zusatz: Set<Zusatz>, einzelschalter: Set<KatalogId>, frpKonten: Int?): Set<KatalogId> {
        val alle = ids(stufe) + zusatz.flatMap { ids(it) } + einzelschalter
        return alle.filterTo(sortedSetOf()) { wirkt(it, frpKonten) }
    }

    /** Wirksame Soll-Menge einer [Richtlinienwahl] (einzeln abgewählte IDs fallen heraus). */
    fun wirksam(wahl: Richtlinienwahl, fakten: Fakten): Set<KatalogId> = wirksam(wahl, fakten.frpKonten)

    /** Wie oben; der Änderungspfad nutzt diese Form, weil eine Lockerung auch ohne lesbare Fakten gehen muss. */
    fun wirksam(wahl: Richtlinienwahl, frpKonten: Int?): Set<KatalogId> =
        (wirksam(wahl.stufe, wahl.zusatz, wahl.ein, frpKonten) - wahl.aus).toSortedSet()

    /**
     * Stufenwechsel als Zielzustand: Einzelne Abwahlen von Stufen- und Zusatz-IDs verfallen, einzeln
     * eingeschaltete IDs außerhalb der neuen Stufe (Einzelschalter, Experte) bleiben, der Zusatz bleibt.
     */
    fun stufenwechsel(wahl: Richtlinienwahl, neu: Stufe?): Richtlinienwahl =
        wahl.copy(stufe = neu, ein = (wahl.ein - ids(neu)).toSortedSet(), aus = emptySet())

    /** Zusatz ein- oder ausschalten; einzelne Abwahlen seiner IDs verfallen beim Einschalten. */
    fun zusatz(wahl: Richtlinienwahl, zusatz: Zusatz, an: Boolean): Richtlinienwahl = if (an) {
        wahl.copy(zusatz = wahl.zusatz + zusatz, aus = (wahl.aus - ids(zusatz)).toSortedSet())
    } else {
        wahl.copy(zusatz = wahl.zusatz - zusatz)
    }

    /** Diff zwischen zwei Wahlen (erst aus, dann ein) – Grundlage der Vorschau und des Auftrags. */
    fun diff(vorher: Richtlinienwahl, nachher: Richtlinienwahl, fakten: Fakten): Plan =
        Plan.diff(wirksam(vorher, fakten), wirksam(nachher, fakten))

    /** Die Anfrage an die Prüfstelle für einen Profilwechsel, ausgehend vom Ist des Geräts. */
    fun anfrage(plan: Plan, fakten: Fakten): Anfrage.Profil = Anfrage.Profil(plan.aenderung(fakten.katalogAktiv))

    private fun wirkt(id: KatalogId, frpKonten: Int?): Boolean {
        val r = Katalog.finde(id) ?: return true
        return !r.brauchtKonto || (frpKonten ?: 0) >= 1
    }
}

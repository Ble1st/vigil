package de.ble1st.vigil.ui.schutz

import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.profil.Profile

/**
 * Entwurf der Stufen-Seite: Stufe, Zusatz Unterwegs und der Schalter „ADB-Sperre jetzt“ (E-48).
 *
 * @property adbSperre `false` ⇒ `debugging` wird im Auftrag abgewählt, der Rest der Stufe gilt.
 */
data class Stufenentwurf(val stufe: Stufe, val unterwegs: Boolean, val adbSperre: Boolean)

/** Exakter Diff einer Wahl gegen den Soll (Plan §3.3 `AenderungsVorschau`). */
data class Stufendiff(val ein: Set<KatalogId>, val aus: Set<KatalogId>) {
    val leer: Boolean get() = ein.isEmpty() && aus.isEmpty()

    /** Aussperr-relevante IDs unter den neu eingeschalteten – die Prüfstelle fragt dafür nach (L1-Wort usw.). */
    val relevant: Set<KatalogId> get() = ein.filterTo(sortedSetOf()) { Katalog.finde(it)?.aussperrRelevant == true }
}

/**
 * Reine Logik der Stufen-Seite und des Stufen-Schritts der Einführung (Plan §4.1, E-5, E-48) – ohne Android,
 * testbar. Was am Gerät geschieht, entscheidet allein der Änderungspfad; hier entsteht nur die Wahl für den
 * `Auftrag.Wahl` und die Vorschau dazu.
 */
object Stufenlogik {
    val DEBUGGING: KatalogId = KatalogId("debugging")

    /** Ausgangsentwurf aus der gespeicherten Wahl; ohne Stufe Alltag mit ADB-Sperre (Standard an, E-48). */
    fun entwurf(wahl: Richtlinienwahl): Stufenentwurf = Stufenentwurf(
        stufe = wahl.stufe ?: Stufe.ALLTAG,
        unterwegs = Zusatz.UNTERWEGS in wahl.zusatz,
        adbSperre = wahl.stufe == null || DEBUGGING !in wahl.aus,
    )

    /**
     * Die neue Wahl: Stufenwechsel als Zielzustand (einzelne Abwahlen verfallen), Zusatz nur bei Änderung
     * (additiv, Aus nur seine IDs, E-5), dann `debugging` nach dem ADB-Schalter ab- oder zugewählt.
     */
    fun wahl(alt: Richtlinienwahl, e: Stufenentwurf): Richtlinienwahl {
        var w = if (e.stufe != alt.stufe) Profile.stufenwechsel(alt, e.stufe) else alt
        if (e.unterwegs != (Zusatz.UNTERWEGS in w.zusatz)) w = Profile.zusatz(w, Zusatz.UNTERWEGS, e.unterwegs)
        return adb(w, e.adbSperre)
    }

    /** `debugging` gehört zur Stufe: bei [sperre] zugewählt, sonst einzeln abgewählt (E-48). */
    fun adb(w: Richtlinienwahl, sperre: Boolean): Richtlinienwahl = when {
        DEBUGGING !in Profile.ids(w.stufe) -> w
        sperre -> w.copy(aus = (w.aus - DEBUGGING).toSortedSet())
        else -> w.copy(ein = (w.ein - DEBUGGING).toSortedSet(), aus = (w.aus + DEBUGGING).toSortedSet())
    }

    /** Diff der Wahl [neu] gegen den gespeicherten Soll [soll]. */
    fun diff(soll: Set<KatalogId>, neu: Richtlinienwahl, frpKonten: Int): Stufendiff {
        val nachher = Profile.wirksam(neu, frpKonten)
        return Stufendiff((nachher - soll).toSortedSet(), (soll - nachher).toSortedSet())
    }

    /** E-48: Die Stufe enthält `debugging`, der Soll aber nicht – die ADB-Sperre ist offen (Zustand). */
    fun adbOffen(wahl: Richtlinienwahl, soll: Set<KatalogId>): Boolean =
        DEBUGGING in Profile.ids(wahl.stufe) && DEBUGGING !in soll
}

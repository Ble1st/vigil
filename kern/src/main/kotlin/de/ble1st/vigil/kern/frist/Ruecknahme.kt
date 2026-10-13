package de.ble1st.vigil.kern.frist

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.plan.Planung
import de.ble1st.vigil.kern.ports.FaktenQuelle
import de.ble1st.vigil.kern.ports.Geraet
import de.ble1st.vigil.kern.ports.SollSpeicher

/** Stand eines Eintrags nach einem Rücknahme-Versuch. */
internal sealed interface Ruecknahmestand {
    /** Alle IDs sind wieder im Soll und am Gerät bestätigt: der Merker kann weg. */
    data object Fertig : Ruecknahmestand

    /** Es bleibt [rest] (nur noch die offenen IDs, [Fristeintrag.versuche] erhöht); [grund] ohne Klartexte Dritter. */
    data class Offen(val rest: Fristeintrag, val grund: String) : Ruecknahmestand
}

/**
 * Die Rücknahme einer abgelaufenen Lockerung: **eine Verschärfung** über den einen Änderungspfad (Herkunft
 * `REAKTION` – wie `RICHTLINIE_EIN`/`STUFE_ANHEBEN`: nur einschalten, durch die Prüfstelle wie jede Verschärfung,
 * kein Nachweis; `ABGLEICH` ist dem Soll-Abgleich vorbehalten und kann einen Soll nicht wieder erweitern).
 *
 * Der Auftrag ist eine [Auftrag.Wahl]: war der Soll seit der Lockerung unverändert, wird [Fristeintrag.vorher]
 * wiederhergestellt (Stufe bleibt Stufe); sonst werden nur die gelockerten IDs einzeln wieder zugewählt. Scheitert
 * die Wahl als Ganzes (Prüfstelle, Pfad), folgt ein Auftrag je ID – so bringt eine verweigerte ID die anderen nicht
 * mit. Was bleibt, steht im [Ruecknahmestand.Offen] (der Merker bleibt, der Takt versucht es erneut).
 */
internal class Ruecknahme(
    private val geraet: Geraet,
    private val soll: SollSpeicher,
    private val ausfuehren: (Auftrag, Freigabe, FaktenQuelle) -> Ergebnis,
) {
    fun zuruecknehmen(e: Fristeintrag, fakten: FaktenQuelle): Ruecknahmestand =
        runCatching { lauf(e, fakten) }.getOrElse {
            Ruecknahmestand.Offen(e.copy(versuche = e.versuche + 1), "Ausnahme ${it.javaClass.simpleName}")
        }

    private fun lauf(e: Fristeintrag, fakten: FaktenQuelle): Ruecknahmestand {
        val ergebnisse = mutableListOf<Ergebnis>()
        val frp = runCatching { fakten.fakten().frpKonten }.getOrNull()
        var rest = verbleibend(e.ids)
        if (rest.isNotEmpty()) {
            ergebnisse += ausfuehren(wahlauftrag(e, rest, frp), Freigabe.KEINE, fakten)
            rest = verbleibend(e.ids)
        }
        if (rest.isNotEmpty() && ergebnisse.none { it is Ergebnis.Ausgefuehrt }) {
            rest.forEach { id -> ergebnisse += ausfuehren(einzel(id), Freigabe.KEINE, fakten) }
            rest = verbleibend(e.ids)
        }
        return if (rest.isEmpty()) {
            Ruecknahmestand.Fertig
        } else {
            Ruecknahmestand.Offen(e.copy(ids = rest, versuche = e.versuche + 1), grund(ergebnisse))
        }
    }

    private fun einzel(id: KatalogId) = Auftrag.Einzeln(id, an = true, herkunft = Herkunft.REAKTION)

    /** Die Zielwahl: [Fristeintrag.vorher], wenn der Soll unverändert ist und die Wahl nichts lockert, sonst Zuwahl. */
    private fun wahlauftrag(e: Fristeintrag, rest: Set<KatalogId>, frp: Int?): Auftrag {
        val s = soll.lesen()
        val zuwahl = rest.fold(s.wahl) { w: Richtlinienwahl, id -> Planung.einzeln(w, id, true) }
        val exakt = e.vorher.takeIf { s.wahl == e.nachher && it != e.nachher && lockertNichts(it, frp) }
        return Auftrag.Wahl(exakt ?: zuwahl, Herkunft.REAKTION)
    }

    private fun lockertNichts(ziel: Richtlinienwahl, frp: Int?): Boolean {
        val plan = Planung.planen(
            Auftrag.Wahl(ziel, Herkunft.REAKTION),
            soll.lesen(),
            { id -> runCatching { geraet.ist(id) }.getOrNull() },
            geraet.unterstuetzt(),
            frp,
        )
        return plan.aus.isEmpty()
    }

    /**
     * IDs, die noch nicht wieder gelten: nicht im Soll (außer einer Konto-gebundenen ID, die ohne Konto nie im Soll
     * steht), im Soll noch „offen“, oder am Gerät lesbar „aus“.
     */
    private fun verbleibend(ids: Set<KatalogId>): Set<KatalogId> {
        val s = soll.lesen()
        val unterstuetzt = geraet.unterstuetzt()
        return ids.filterTo(sortedSetOf()) { id ->
            when {
                id !in s.ids -> Katalog.finde(id)?.brauchtKonto != true
                id in s.offen -> true
                else -> id in unterstuetzt && runCatching { geraet.ist(id) }.getOrNull() == false
            }
        }
    }

    private fun grund(ergebnisse: List<Ergebnis>): String = when (val letzte = ergebnisse.lastOrNull()) {
        null -> "nichts ausgeführt"
        is Ergebnis.Verweigert -> "Prüfstelle/Pfad verweigert ${letzte.codes.joinToString { it.name }}".trim()
        is Ergebnis.BrauchtBestaetigung -> "Prüfstelle verlangt Bestätigung"
        is Ergebnis.BrauchtFrischePin -> "Nachweis verlangt"
        is Ergebnis.Abgebrochen -> "abgebrochen: ${letzte.grund}"
        is Ergebnis.Ausgefuehrt -> letzte.abbruch ?: "Rücklesen nicht bestätigt"
    }
}

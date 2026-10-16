package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.PAKET
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr

/** Was ein Wächterlauf ergab (Debug, Tests, 6-h-Zusammenfassung). */
data class Laufbericht(val waechter: Waechter, val text: String, val ereignisse: Int = 0, val ausfall: String? = null)

/** Ports und Senken, die jeder Wächterlauf braucht (verdrahtet in `:app/Dienste`). */
class Waechterumgebung(
    val ablage: Grundlinienablage,
    val gesundheit: Gesundheit,
    val ereignis: (Ereignis) -> Unit,
    val befund: (Waechterbefund) -> Unit,
    val uhr: Uhr,
    private val verarbeitet: ((Ereignis) -> Boolean)? = null,
) {
    /**
     * E-72: [ereignis] mit Rückmeldung – `false`, wenn die Pipeline es entprellt hat (nichts geschrieben). Ohne
     * eigene Rückmeldung gilt jedes Ereignis als angekommen.
     */
    fun durch(e: Ereignis): Boolean = verarbeitet?.invoke(e) ?: run {
        ereignis(e)
        true
    }

    fun zustand(w: Waechter, text: String) =
        befund(Waechterbefund(w.titel, Befundart.ZUSTAND, text, uhr.wandMs(), uhr.laufMs()))

    fun ausfall(w: Waechter, grund: String): Laufbericht {
        gesundheit.ausfall(w, grund)
        return Laufbericht(w, "Ausfall: $grund", ausfall = grund)
    }
}

/**
 * Ein Wächter (Plan §2.4 Schablone 1): Leser → Bewerter → Grundlinie → Ereignisse, auf dem einen Strang. Jeder Lauf
 * meldet Erfolg oder Ausfall an die Wächter-Gesundheit (#23).
 */
interface Waechterlauf {
    val waechter: Waechter

    fun laufen(): Laufbericht

    /**
     * Grundlinie = Ist („übernehmen“, nur mit frischer PIN – `:app/Dienste.grundlinieUebernehmen` über
     * `Nachweisstelle.mitPin`; Oberfläche Wächter-Detail). `false` = nicht lesbar oder für diesen Wächter nicht
     * vorgesehen. [nachweis] steht in der Zustandszeile (M4-Dl.-2-Befund 7: der Debug-Befehl schreibt „ohne PIN“).
     */
    fun uebernehmen(nachweis: String = MIT_PIN): Boolean = false

    /** Kann dieser Wächter eine Grundlinie übernehmen (Mengen-Wächter)? Steuert den Knopf im Wächter-Detail. */
    val uebernehmbar: Boolean get() = false

    /**
     * **Einen** Eintrag der Grundlinie als bekannt bestätigen (16.10.2026, Installer-Herkunft „als bekannt
     * bestätigen“): wie [uebernehmen], aber nur für [schluessel] (z. B. ein Paket) – nur mit frischer PIN
     * (`:app/Dienste.eintragBestaetigen` über `Nachweisstelle.mitPin`). `false` = unbekannt, nicht lesbar oder für
     * diesen Wächter nicht vorgesehen.
     */
    fun bestaetigen(schluessel: String, nachweis: String = MIT_PIN): Boolean = false

    companion object {
        const val MIT_PIN: String = "mit PIN"
    }
}

/**
 * **Mengen-Wächter** (#1–#6, #8, #11): Leser liefert die Elemente, [MengenBewerter] vergleicht mit der Grundlinie;
 * erster Lauf ⇒ Zustand „Grundlinie gesetzt“, jeder fremde Neuzugang ⇒ ein Ereignis der festen [art], Wegfall ⇒
 * Zustand. Die Grundlinie wird **vor** den Ereignissen gespeichert (sonst meldete ein Absturz dazwischen doppelt –
 * lieber das als gar nicht: scheitert das Speichern, wird trotzdem gemeldet und der Lauf zählt als Ausfall).
 *
 * @param nutzlast Nutzlast eines Ereignisses (Pflichtfelder der Art); Standard: Paket und Anzeigename.
 */
class Mengenwaechter(
    override val waechter: Waechter,
    private val art: Ereignisart,
    private val leser: WaechterLeser<List<Element>>,
    private val u: Waechterumgebung,
    private val nutzlast: (Element) -> Map<String, String> = ::standardNutzlast,
) : Waechterlauf {
    override fun laufen(): Laufbericht {
        val ist = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            ist == null -> u.ausfall(waechter, "${waechter.titel} nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(ist, alle)
        }
    }

    private fun bewerten(ist: List<Element>, alle: Grundlinien): Laufbericht {
        val b = MengenBewerter.bewerten(alle.von(waechter), ist, u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, b.grundlinie)).isSuccess
        if (b.ersterLauf) u.zustand(waechter, "Grundlinie gesetzt: ${zaehlen(ist)}")
        if (b.weg.isNotEmpty()) u.zustand(waechter, "nicht mehr da: ${b.weg.joinToString { alleNamen(alle, it) }}")
        b.neu.forEach { u.ereignis(Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, nutzlast(it))) }
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        return Laufbericht(waechter, "${zaehlen(ist)}, neu gemeldet ${b.neu.size}, weg ${b.weg.size}", b.neu.size)
    }

    override val uebernehmbar: Boolean get() = true

    override fun uebernehmen(nachweis: String): Boolean {
        val ist = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        val neu = ist?.let { MengenBewerter.uebernehmen(it, u.uhr.wandMs()) }
        val ok = neu != null && alle != null && u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        if (ok) u.zustand(waechter, "Grundlinie übernommen ($nachweis): ${zaehlen(ist.orEmpty())}")
        return ok
    }

    private fun alleNamen(g: Grundlinien, schluessel: String): String =
        g.von(waechter)?.namen?.get(schluessel) ?: schluessel

    private fun zaehlen(ist: List<Element>): String = "${ist.size} Einträge, davon ${ist.count { it.fremd }} Dritt-Apps"

    companion object {
        /** Paket (Pflicht der Zugriffs-Arten) und Anzeigename. */
        fun standardNutzlast(e: Element): Map<String, String> =
            mapOf(PAKET to (e.paket ?: e.schluessel), NAME to e.name)
    }
}

/** Stand von USB-Debugging und Entwickleroptionen (#7). */
data class Adbstand(val adb: Boolean, val entwickler: Boolean)

/**
 * **ADB-Wächter #7** (Warden `AdbWatch`, Plan §5.1): zustandsbezogen statt mengenbezogen –
 * * USB-Debugging an ⇒ `ADB_AN`, **einmal je Phase**: vor abgeschlossener Einführung als HINWEIS (E-63: protokolliert,
 *   nie gemeldet), danach als GEFAHR – auch wenn es schon vorher an war (die Einführung schließt „bewusst offen“ ab);
 * * aus ⇒ Marke gelöscht (ein neues Einschalten meldet wieder), Zustandszeile;
 * * Entwickleroptionen an/aus ⇒ nur Zustandszeile;
 * * steht `debugging` im Soll, stößt jedes „an“ zusätzlich den Soll-Abgleich an ([abgleich], `SOLL_ABWEICHUNG`).
 */
class AdbWaechter(
    private val leser: WaechterLeser<Adbstand>,
    private val u: Waechterumgebung,
    private val einfuehrungFertig: () -> Boolean,
    private val debuggingImSoll: () -> Boolean,
    private val abgleich: () -> Unit,
) : Waechterlauf {
    override val waechter: Waechter = Waechter.ADB

    override fun laufen(): Laufbericht {
        val s = runCatching { leser.lesen() }.getOrNull()
        val alle = runCatching { u.ablage.lesen() }.getOrNull()
        return when {
            s == null -> u.ausfall(waechter, "Einstellungen nicht lesbar")
            alle == null -> u.ausfall(waechter, "Grundlinie nicht lesbar")
            else -> bewerten(s, alle)
        }
    }

    private fun bewerten(s: Adbstand, alle: Grundlinien): Laufbericht {
        val alt = alle.von(waechter)
        // Unbekannter Einführungsstand zählt als abgeschlossen (lieber GEFAHR als still).
        val fertig = runCatching(einfuehrungFertig).getOrDefault(true)
        val marke = if (fertig) GEFAHR else HINWEIS
        val melden = s.adb && marke !in alt?.gemeldet.orEmpty()
        val ist = setOfNotNull(ADB.takeIf { s.adb }, ENTWICKLER.takeIf { s.entwickler })
        val gemeldet = if (s.adb) alt?.gemeldet.orEmpty() + marke else emptySet()
        val neu = Grundlinie(ist, gemeldet, fremdAktiv = s.adb, gesetztWandMs = alt?.gesetztWandMs ?: u.uhr.wandMs())
        val gespeichert = u.ablage.schreiben(alle.mit(waechter, neu)).isSuccess
        zustandszeilen(alt, s)
        if (melden) {
            val stufe = if (fertig) art.stufe else Meldestufe.HINWEIS
            u.ereignis(Ereignis(art, u.uhr.wandMs(), u.uhr.laufMs(), waechter.titel, mapOf(PHASE to marke), stufe))
        }
        if (s.adb && runCatching(debuggingImSoll).getOrDefault(false)) runCatching(abgleich)
        if (!gespeichert) return u.ausfall(waechter, "Grundlinie nicht schreibbar")
        u.gesundheit.erfolg(waechter)
        val text = "adb=${s.adb} entwickler=${s.entwickler} einfuehrung=$fertig"
        return Laufbericht(waechter, text, if (melden) 1 else 0)
    }

    private fun zustandszeilen(alt: Grundlinie?, s: Adbstand) {
        if (alt == null) {
            val text = "Grundlinie gesetzt: USB-Debugging ${an(s.adb)}, Entwickleroptionen ${an(s.entwickler)}"
            u.zustand(waechter, text)
            return
        }
        if (ADB in alt.bekannt && !s.adb) u.zustand(waechter, "USB-Debugging ausgeschaltet")
        if ((ENTWICKLER in alt.bekannt) != s.entwickler) u.zustand(waechter, "Entwickleroptionen ${an(s.entwickler)}")
    }

    private fun an(b: Boolean) = if (b) "an" else "aus"

    companion object {
        private val art = Ereignisart.ADB_AN
        private const val ADB = "adb"
        private const val ENTWICKLER = "entwickler"
        const val HINWEIS: String = "vor Einführung"
        const val GEFAHR: String = "nach Einführung"

        /** Nutzlast-Feld von `ADB_AN`: Phase der Meldung (vor/nach der Einführung). */
        const val PHASE: String = "phase"
    }
}

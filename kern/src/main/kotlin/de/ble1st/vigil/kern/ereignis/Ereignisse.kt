package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.ports.Strang
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Protokollbuch
import de.ble1st.vigil.kern.reaktion.Melder
import de.ble1st.vigil.kern.reaktion.Reaktionen
import de.ble1st.vigil.kern.reaktion.Reaktionsbericht

/** Ergebnis von [Ereignisse.verarbeiten]. */
sealed interface Verarbeitung {
    val ereignis: Ereignis

    /** Innerhalb des Entprellfensters schon einmal da: nichts geschrieben, keine Reaktion. */
    data class Entprellt(override val ereignis: Ereignis) : Verarbeitung

    /**
     * Weitergegeben an Protokoll und Reaktion.
     *
     * @property eintraege geschriebene Zeilen (Zusammenfassung eines abgelaufenen Fensters zuerst, dann das
     *   Ereignis – fehlt, wenn der Flutschutz es nur zählt).
     * @property gefaltet vom Flutschutz nur gezählt (keine eigene Zeile, keine Meldung).
     * @property protokolliert alle Zeilen geschrieben.
     */
    data class Weitergegeben(
        override val ereignis: Ereignis,
        val eintraege: List<Eintrag>,
        val gefaltet: Boolean,
        val protokolliert: Boolean,
        val reaktionen: List<Reaktionsbericht>,
    ) : Verarbeitung
}

/**
 * Die Ereignis-Pipeline (Plan §2.5): **Entprellen → Flutschutz → Protokoll → Reaktionstabelle**. Erzeuger
 * (Bewerter in `:kern`, Automaten) reichen Ereignisse über [einreihen] auf den einen [Strang]; dort läuft
 * [verarbeiten] seriell. Wächter-Gesundheit ist **kein** Ereignis: [befund] schreibt eine eigene Zeile und meldet
 * einen Ausfall, ohne Reaktion (Ausfall ≠ Zustand ≠ Ereignis).
 *
 * Entprell- und Flutschutzstand liegen im Speicher (nach einem Prozessneustart beginnen sie leer – wie Warden);
 * die Logik selbst ist rein ([Entprellung], [Flutschutz]).
 */
class Ereignisse(
    private val buch: Protokollbuch,
    private val reaktionen: Reaktionen,
    private val melder: Melder,
    private val strang: Strang,
    private val uhr: Uhr,
) {
    private var entprellung = Entprellung.Stand()
    private var flut = Flutschutz.Stand()

    /** Von Erzeugern aufzurufen (jeder Faden): reiht die Verarbeitung auf dem Strang ein. */
    fun einreihen(e: Ereignis) = strang.einreihen { verarbeiten(e) }

    @Synchronized
    fun verarbeiten(e: Ereignis): Verarbeitung {
        val ent = Entprellung.pruefen(entprellung, e)
        if (!ent.durch) return Verarbeitung.Entprellt(e)
        entprellung = ent.stand
        val f = Flutschutz.pruefen(flut, e)
        flut = f.stand
        val eintraege = f.zusammenfassungen.map { Eintraege.zusammenfassung(it, e.laufMs) } +
            listOfNotNull(Eintraege.ereignis(e).takeIf { f.einzeln })
        val geschrieben = eintraege.map { buch.eintragen(it).isSuccess }
        val berichte = reaktionen.reagieren(e, gefaltet = !f.einzeln)
        return Verarbeitung.Weitergegeben(e, eintraege, !f.einzeln, geschrieben.all { it }, berichte)
    }

    /** Wächter-Befund (Ausfall, Zustand, wieder in Ordnung): eigene Zeile; ein Ausfall wird gemeldet. */
    @Synchronized
    fun befund(b: Waechterbefund): Result<Unit> {
        if (b.art == Befundart.AUSFALL) runCatching { melder.ausfall(b) }
        return buch.eintragen(Eintraege.waechter(b))
    }

    /** Offene Flutschutz-Zusammenfassungen schreiben (6-h-Takt, vor Bericht und Export). */
    @Synchronized
    fun abschliessen(erzwingen: Boolean = false): List<Eintrag> {
        val jetzt = uhr.laufMs()
        val (zusammen, stand) = Flutschutz.abschliessen(flut, jetzt, erzwingen)
        flut = stand
        return zusammen.map { Eintraege.zusammenfassung(it, jetzt) }.onEach { buch.eintragen(it) }
    }
}

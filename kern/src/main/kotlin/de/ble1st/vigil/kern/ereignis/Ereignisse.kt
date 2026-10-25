package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.ports.Strang
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Protokollbuch
import de.ble1st.vigil.kern.reaktion.Meldeausgang
import de.ble1st.vigil.kern.reaktion.Meldungsport
import de.ble1st.vigil.kern.reaktion.Reaktionen
import de.ble1st.vigil.kern.reaktion.Reaktionsbericht

/** Ergebnis von [Ereignisse.verarbeiten]. */
sealed interface Verarbeitung {
    val ereignis: Ereignis

    /** Innerhalb des Entprellfensters schon einmal da: nichts geschrieben, keine Reaktion. */
    data class Entprellt(override val ereignis: Ereignis) : Verarbeitung

    /** E-60/E-63: Zustandswechsel (HINWEIS, nur `MELDEN`) – nur gezählt (Ereignisstand → Wochenbericht). */
    data class Gezaehlt(override val ereignis: Ereignis, val anzahl: Long) : Verarbeitung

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
 * Die Ereignis-Pipeline (Plan §2.5): **Entprellen → (E-60: nur zählen) → Flutschutz → Protokoll →
 * Reaktionstabelle**. Erzeuger
 * (Bewerter in `:kern`, Automaten) reichen Ereignisse über [einreihen] auf den einen [Strang]; dort läuft
 * [verarbeiten] seriell. Wächter-Gesundheit ist **kein** Ereignis: [befund] schreibt eine eigene Zeile und meldet
 * einen Ausfall, ohne Reaktion (Ausfall ≠ Zustand ≠ Ereignis).
 *
 * Entprell- und Flutschutzstand liegen im Speicher und – mit [speicher] – zusätzlich in einer Datei (E-34): Ein
 * Prozessneustart setzt sie nicht zurück, sonst ließe sich der Flutschutz durch einen erzwungenen Absturz umgehen.
 * Gelesen wird einmal beim ersten Ereignis, geschrieben nach jeder Änderung **nach** den Protokollzeilen (bricht
 * der Prozess dazwischen ab, kommt ein Ereignis höchstens doppelt ins Protokoll, nie gar nicht). Die Logik selbst
 * ist rein ([Entprellung], [Flutschutz]).
 */
class Ereignisse(
    private val buch: Protokollbuch,
    private val reaktionen: Reaktionen,
    private val melder: Meldungsport,
    private val strang: Strang,
    private val uhr: Uhr,
    private val speicher: Ereignisstandspeicher? = null,
) {
    private var entprellung = Entprellung.Stand()
    private var flut = Flutschutz.Stand()
    private var gezaehlt: Map<Ereignisart, Long> = emptyMap()
    private var entprellt: Map<Ereignisart, Long> = emptyMap()
    private var wirkungen: Map<String, Long> = emptyMap()
    private var geladen = speicher == null

    /** Gespeicherten Stand einmal übernehmen; ein Lesefehler lässt den leeren Stand stehen. */
    private fun laden() {
        if (geladen) return
        geladen = true
        runCatching { speicher?.lesen() }.getOrNull()?.let {
            entprellung = it.entprellung
            flut = it.flut
            gezaehlt = it.gezaehlt
            entprellt = it.entprellt
            wirkungen = it.wirkungen
        }
    }

    private fun sichern() {
        runCatching { speicher?.schreiben(Ereignisstand(entprellung, flut, gezaehlt, entprellt, wirkungen)) }
    }

    /** Von Erzeugern aufzurufen (jeder Faden): reiht die Verarbeitung auf dem Strang ein. */
    fun einreihen(e: Ereignis) = strang.einreihen { verarbeiten(e) }

    @Synchronized
    fun verarbeiten(e: Ereignis): Verarbeitung {
        laden()
        val ent = Entprellung.pruefen(entprellung, e)
        if (!ent.durch) {
            entprellt = entprellt + (e.art to (entprellt[e.art] ?: 0L) + 1L)
            sichern()
            return Verarbeitung.Entprellt(e)
        }
        entprellung = ent.stand
        return zaehlen(e) ?: weitergeben(e)
    }

    /** E-60/E-63: Zustandswechsel als HINWEIS mit Reaktion nur `MELDEN` nur zählen; sonst `null` (weiter). */
    private fun zaehlen(e: Ereignis): Verarbeitung.Gezaehlt? {
        val aktionen = runCatching { reaktionen.belegung(e.art).map { it.aktion }.toSet() }.getOrDefault(emptySet())
        if (!Zaehlregel.nurZaehlen(e.art, e.stufe, aktionen)) return null
        val n = (gezaehlt[e.art] ?: 0L) + 1L
        gezaehlt = gezaehlt + (e.art to n)
        sichern()
        return Verarbeitung.Gezaehlt(e, n)
    }

    private fun weitergeben(e: Ereignis): Verarbeitung.Weitergegeben {
        val f = Flutschutz.pruefen(flut, e)
        flut = f.stand
        val eintraege = f.zusammenfassungen.map { Eintraege.zusammenfassung(it, e.laufMs) } +
            listOfNotNull(Eintraege.ereignis(e).takeIf { f.einzeln })
        val geschrieben = eintraege.map { buch.eintragen(it).isSuccess }
        sichern()
        // W-03: eine gefaltete GEFAHR bleibt nie still – die erste je Fenster wird als Sammelmeldung gemeldet.
        if (!f.einzeln && e.stufe == Meldestufe.GEFAHR && flut.je[e.art]?.gefahrGefaltet == 1) {
            runCatching { melder.mitteilen(sammelmeldung(e.art, e.stufe, laufend = true)) }
        }
        f.zusammenfassungen.forEach { z -> zusammenfassungMelden(z) }
        val berichte = reaktionen.reagieren(e, gefaltet = !f.einzeln)
        return Verarbeitung.Weitergegeben(e, eintraege, !f.einzeln, geschrieben.all { it }, berichte)
    }

    /** Nur gezählte Hinweise je Art (E-60) seit dem letzten [zaehlerLeeren] – für Wochenbericht und Debug. */
    @Synchronized
    fun gezaehlt(): Map<Ereignisart, Long> {
        laden()
        return gezaehlt
    }

    /** Alle Zähler für den Wochenbericht (M6 Dl. 3). */
    @Synchronized
    fun zaehler(): Zaehlerstand {
        laden()
        return Zaehlerstand(gezaehlt, entprellt, wirkungen)
    }

    /** E-77: eine erfolgreiche Laufzeitwirkung ohne Protokollzeile zählen (Schlüssel „‹Besitzer› setzen“). */
    @Synchronized
    fun wirkungZaehlen(schluessel: String) {
        laden()
        wirkungen = wirkungen + (schluessel to (wirkungen[schluessel] ?: 0L) + 1L)
        sichern()
    }

    /** Nach dem Wochenbericht (M6): alle Zähler leeren. */
    @Synchronized
    fun zaehlerLeeren() {
        laden()
        gezaehlt = emptyMap()
        entprellt = emptyMap()
        wirkungen = emptyMap()
        sichern()
    }

    /**
     * Wächter-Befund (Ausfall, Zustand, wieder in Ordnung): eigene Zeile; ein Ausfall wird gemeldet. **K-2
     * (Feature-Test 3, 1.1.3):** konnte die Ausfall-Mitteilung nicht gezeigt werden (Kanal „Warnungen“ stumm, während
     * etwa der Kanal „Gefahr“ ausfällt), sagt die Zeile das ehrlich ([mitAusgang]).
     */
    @Synchronized
    fun befund(b: Waechterbefund): Result<Unit> {
        val ausgang = if (b.art == Befundart.AUSFALL) runCatching { melder.ausfall(b) }.getOrNull() else null
        return buch.eintragen(Eintraege.waechter(mitAusgang(b, ausgang)))
    }

    /** Offene Flutschutz-Zusammenfassungen schreiben (6-h-Takt, vor Bericht und Export). */
    @Synchronized
    fun abschliessen(erzwingen: Boolean = false): List<Eintrag> {
        laden()
        val jetzt = uhr.laufMs()
        val (zusammen, stand) = Flutschutz.abschliessen(flut, jetzt, erzwingen)
        flut = stand
        val eintraege = zusammen.map { Eintraege.zusammenfassung(it, jetzt) }.onEach { buch.eintragen(it) }
        zusammen.forEach { z -> zusammenfassungMelden(z) }
        if (eintraege.isNotEmpty()) sichern()
        return eintraege
    }

    /** W-03: Zusammenfassungen mit einer gefalteten GEFAHR werden gemeldet (nur zusammenfassen, nie still). */
    private fun zusammenfassungMelden(z: Zusammenfassung) {
        if (z.letzteStufe != Meldestufe.GEFAHR) return
        runCatching { melder.mitteilen(sammelmeldung(z.art, z.letzteStufe, laufend = false, anzahl = z.anzahl)) }
    }

    private fun sammelmeldung(art: Ereignisart, stufe: Meldestufe, laufend: Boolean, anzahl: Int = 0): Mitteilung =
        Mitteilung(
            stufe = stufe,
            schluessel = "flut|${art.name}",
            titel = "Gefahrenmeldungen zusammengefasst",
            text = if (laufend) {
                "Weitere Gefahr-Ereignisse ($art) werden in dieser Stunde nur noch zusammengefasst."
            } else {
                "$anzahl weitere Gefahr-Ereignisse ($art) wurden zusammengefasst."
            },
        )

    companion object {
        /** K-2: Zusatz der Ausfall-Zeile, wenn ihre Mitteilung nicht gezeigt wurde (`{} – Mitteilung …: {}`). */
        const val NICHT_ANGEZEIGT: String = " – Mitteilung nicht angezeigt: "

        /**
         * K-2: der Befund samt ehrlichem Ausgang seiner Mitteilung – nur, wenn der Grund nicht schon im Text steht
         * (ein stummer Kanal „Warnungen“ ist selbst der Ausfall; „Benachrichtigungen nicht erlaubt“ ebenso).
         */
        fun mitAusgang(b: Waechterbefund, a: Meldeausgang?): Waechterbefund {
            val grund = (a as? Meldeausgang.NichtGezeigt)?.grund ?: return b
            return if (grund in b.text) b else b.copy(text = b.text + NICHT_ANGEZEIGT + grund)
        }
    }
}

package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.reaktion.Aktion

/**
 * Entprell- und Flutschutzstand der Pipeline zusammen (E-34: überlebt einen Prozessneustart).
 *
 * @property gezaehlt nur gezählte Hinweise je Art (E-60: HINWEIS mit Reaktion nur `MELDEN`), seit dem letzten
 *   Wochenbericht – anders als Entprellung und Flutschutz **über einen Geräte-Neustart hinweg**.
 * @property entprellt vom Entpreller verworfene Ereignisse je Art (M6 Dl. 3, Wochenbericht), ebenso über Neustarts.
 * @property wirkungen erfolgreiche Laufzeitwirkungen ohne Protokollzeile (E-77) je „‹Besitzer› setzen|zurücknehmen“.
 */
data class Ereignisstand(
    val entprellung: Entprellung.Stand = Entprellung.Stand(),
    val flut: Flutschutz.Stand = Flutschutz.Stand(),
    val gezaehlt: Map<Ereignisart, Long> = emptyMap(),
    val entprellt: Map<Ereignisart, Long> = emptyMap(),
    val wirkungen: Map<String, Long> = emptyMap(),
)

/** Die Zählerstände für den Wochenbericht (E-60/E-63 Zustandswechsel, entprellt, E-77 Laufzeitwirkungen). */
data class Zaehlerstand(
    val gezaehlt: Map<Ereignisart, Long> = emptyMap(),
    val entprellt: Map<Ereignisart, Long> = emptyMap(),
    val wirkungen: Map<String, Long> = emptyMap(),
) {
    val summe: Long get() = gezaehlt.values.sum() + entprellt.values.sum() + wirkungen.values.sum()
}

/**
 * **E-60, eingeschränkt durch E-63 (Pipeline-Regel):** Nur die **Zustandswechsel** [ZUSTANDSWECHSEL]
 * (`BILDSCHIRM_AUS`, `ENTSPERRT`, `GESTARTET` – Automatensignale, keine Befunde) werden bei Stufe HINWEIS und
 * Reaktion nur `MELDEN` **gezählt** – keine Protokollzeile, keine Reaktionszeile. Alle Hinweise der **Wächter**
 * (`ADB_AN` vor der Einführung, Sicherheitsprotokoll-Hinweise, `UHR_VERSTELLT`, `KENNUNG_GEAENDERT`,
 * `DATENTRAEGER_*`, `FEHLVERSUCH`, `UNERWARTETER_NEUSTART`) laufen durch die Pipeline: Protokoll (Spuren!),
 * Flutschutz, aber nie eine Benachrichtigung (HINWEIS postet nie, E-59). Gibt der Nutzer einem Zustandswechsel
 * eine Reaktion oder stuft ein Bewerter ihn höher, läuft auch er ganz durch.
 */
object Zaehlregel {
    /** Die Automatensignale, die nur gezählt werden (E-63). */
    val ZUSTANDSWECHSEL: Set<Ereignisart> =
        setOf(Ereignisart.BILDSCHIRM_AUS, Ereignisart.ENTSPERRT, Ereignisart.GESTARTET)

    fun nurZaehlen(art: Ereignisart, stufe: Meldestufe, aktionen: Set<Aktion>): Boolean =
        art in ZUSTANDSWECHSEL && stufe == Meldestufe.HINWEIS && aktionen == setOf(Aktion.MELDEN)
}

/**
 * Port: der gespeicherte [Ereignisstand] (`:daten/FlutschutzSpeicher`, E-34). [lesen] liefert `null`, wenn nichts
 * Brauchbares da ist (erster Start, neuer Boot, beschädigte Datei) – dann beginnt die Pipeline leer wie in M1.
 * Ein Fehler beim [schreiben] hält die Pipeline nicht auf (das Protokoll ist das Maßgebliche).
 */
interface Ereignisstandspeicher {
    fun lesen(): Ereignisstand?

    fun schreiben(stand: Ereignisstand): Result<Unit>
}

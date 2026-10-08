package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.reaktion.Aktion

/**
 * Entprell- und Flutschutzstand der Pipeline zusammen (E-34: überlebt einen Prozessneustart).
 *
 * @property gezaehlt nur gezählte Hinweise je Art (E-60: HINWEIS mit Reaktion nur `MELDEN`), seit dem letzten
 *   Wochenbericht – anders als Entprellung und Flutschutz **über einen Geräte-Neustart hinweg**.
 */
data class Ereignisstand(
    val entprellung: Entprellung.Stand = Entprellung.Stand(),
    val flut: Flutschutz.Stand = Flutschutz.Stand(),
    val gezaehlt: Map<Ereignisart, Long> = emptyMap(),
)

/**
 * **E-60 (Pipeline-Regel):** Ein Ereignis der Stufe HINWEIS, dessen eingestellte Reaktion nur `MELDEN` ist, wird
 * nur **gezählt** – keine Protokollzeile, keine Reaktionszeile (HINWEIS meldet ohnehin nie, E-59). Die Art bleibt
 * bestehen (Automaten in M5 brauchen sie); sobald der Nutzer ihr eine Reaktion gibt oder ein Bewerter sie höher
 * stuft, läuft sie wieder ganz durch die Pipeline.
 */
object Zaehlregel {
    fun nurZaehlen(stufe: Meldestufe, aktionen: Set<Aktion>): Boolean =
        stufe == Meldestufe.HINWEIS && aktionen == setOf(Aktion.MELDEN)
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

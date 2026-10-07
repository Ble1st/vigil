package de.ble1st.vigil.kern.ereignis

/** Entprell- und Flutschutzstand der Pipeline zusammen (E-34: überlebt einen Prozessneustart). */
data class Ereignisstand(
    val entprellung: Entprellung.Stand = Entprellung.Stand(),
    val flut: Flutschutz.Stand = Flutschutz.Stand(),
)

/**
 * Port: der gespeicherte [Ereignisstand] (`:daten/FlutschutzSpeicher`, E-34). [lesen] liefert `null`, wenn nichts
 * Brauchbares da ist (erster Start, neuer Boot, beschädigte Datei) – dann beginnt die Pipeline leer wie in M1.
 * Ein Fehler beim [schreiben] hält die Pipeline nicht auf (das Protokoll ist das Maßgebliche).
 */
interface Ereignisstandspeicher {
    fun lesen(): Ereignisstand?

    fun schreiben(stand: Ereignisstand): Result<Unit>
}

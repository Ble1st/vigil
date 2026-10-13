package de.ble1st.vigil.kern.aenderung

import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Zeilenart
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.Uhr

/**
 * Eindeutige Kennung je Vorgang ([Protokollzeile.vorgang]): die Laufuhr ([Uhr.laufMs]) bei Beginn, aber **streng
 * monoton** – beginnen zwei Vorgänge in derselben Millisekunde (oder läuft die Uhr nach), bekommt der spätere die
 * nächste freie Zahl. Kopf und Schrittzeilen eines Vorgangs bleiben damit eindeutig zuordenbar. Deterministisch
 * (kein Zufall); über einen Neustart hinweg beginnt die Laufuhr wieder bei null – dort trennt die Wanduhr der Zeile.
 * Ein Exemplar je [Aenderungen] (alle Teilpfade teilen es).
 */
class Vorgangskennung(private val uhr: Uhr) {
    private var letzte: Long = Long.MIN_VALUE

    @Synchronized
    fun naechste(): Long {
        val jetzt = uhr.laufMs()
        val kennung = if (jetzt > letzte) jetzt else letzte + 1
        letzte = kennung
        return kennung
    }
}

/**
 * Die gemeinsame Protokollhilfe der Teilpfade ([Aenderungen], [Laufzeitpfad], [Kioskpfad], [Paketpfad]): Zeile
 * bauen und schreiben. [schreiben] und [kopf] werfen nie (auch eine werfende Uhr oder ein werfender Port wird zum
 * `failure`); [zeile] allein reicht eine werfende Uhr durch. Vorher je Pfad eine eigene Kopie von
 * `zeile`/`protokollieren`/`ablehnen`.
 */
internal class Pfadprotokoll(private val protokoll: Protokoll, private val uhr: Uhr) {
    /** Eine Zeile mit den Uhren des Aufrufs; [codes] als Namen. */
    @Suppress("LongParameterList") // die Felder der Protokollzeile, alle außer den ersten fünf mit Standardwert
    fun zeile(
        vorgang: Long,
        herkunft: Herkunft,
        art: Zeilenart,
        ergebnis: String,
        text: String,
        id: String? = null,
        an: Boolean? = null,
        sollOffen: Boolean? = null,
        codes: List<Pruefcode> = emptyList(),
    ): Protokollzeile = Protokollzeile(
        art = art,
        vorgang = vorgang,
        wandMs = uhr.wandMs(),
        laufMs = uhr.laufMs(),
        herkunft = herkunft,
        ergebnis = ergebnis,
        text = text,
        id = id,
        an = an,
        sollOffen = sollOffen,
        codes = codes.map { it.name },
    )

    /** Schreiben; wirft nie – ein Fehler (auch ein geworfener) kommt als `failure`. */
    fun schreiben(z: Protokollzeile): Result<Unit> =
        runCatching { protokoll.schreiben(z) }.getOrElse { Result.failure(it) }

    /** Eine Kopfzeile ([Zeilenart.VORGANG]) bauen und schreiben. */
    fun kopf(
        vorgang: Long,
        herkunft: Herkunft,
        ergebnis: String,
        text: String,
        codes: List<Pruefcode> = emptyList(),
    ): Result<Unit> = runCatching {
        schreiben(zeile(vorgang, herkunft, Zeilenart.VORGANG, ergebnis, text, codes = codes))
    }.getOrElse { Result.failure(it) }
}

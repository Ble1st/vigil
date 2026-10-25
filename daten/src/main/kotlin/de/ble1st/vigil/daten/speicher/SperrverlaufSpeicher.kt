package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import de.ble1st.vigil.daten.datei.Dauerhaft
import de.ble1st.vigil.kern.auswertung.Sperrabschnitt
import de.ble1st.vigil.kern.auswertung.Sperrlage
import de.ble1st.vigil.kern.auswertung.Sperrverlaeufe
import de.ble1st.vigil.kern.auswertung.Sperrverlauf
import kotlinx.serialization.Serializable
import java.io.File

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): Sperrverlauf** in `waechter/sperrverlauf.json` – Abschnitte „gesperrt“,
 * „entsperrt“, „Bildschirm aus, Sperre unbestätigt“ mit Beginn und Ende (Wanduhr), nur solange die
 * Netzprotokoll-Auswertung wirksam ist. Dient allein der Zuordnung „war das Gerät zum Zeitpunkt eines Netzereignisses
 * gesperrt?“ (die Stapel kommen verspätet). **Fenster statt Löschfunktion:** jedes Schreiben geht durch
 * [Sperrverlaeufe.beschneiden] (48 h). **Verlässt das Gerät nie** (nicht im Export, nicht im Backup); „Protokoll
 * löschen“ (E-108) entfernt die Datei mit dem Netzprotokoll. Fehlt die Datei ⇒ leerer Verlauf; unlesbar ⇒ [lesen]
 * scheitert, [aendern] beginnt neu (dann ist die Lage bis zum nächsten Signal unklar – zählt nicht).
 */
class SperrverlaufSpeicher(private val datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Form.serializer())

    @Synchronized
    fun lesen(): Result<Sperrverlauf> = runCatching { speicher.lesen()?.verlauf() ?: Sperrverlauf() }

    /** Verlauf lesen, [aenderung] anwenden, beschnitten schreiben; liefert den geschriebenen Verlauf. */
    @Synchronized
    fun aendern(jetztMs: Long, aenderung: (Sperrverlauf) -> Sperrverlauf): Result<Sperrverlauf> = runCatching {
        val alt = lesen().getOrDefault(Sperrverlauf())
        val neu = Sperrverlaeufe.beschneiden(aenderung(alt), jetztMs)
        if (neu != alt) speicher.schreiben(Form.von(neu)).getOrThrow()
        neu
    }

    /** Dateigröße in Byte (Debug). */
    fun bytes(): Long = if (datei.isFile) datei.length() else 0L

    /** Teil von „Protokoll löschen“ (E-108): der Verlauf ist aus derselben Auswertung – er geht mit ihr. */
    @Synchronized
    fun loeschen(): Result<Unit> = runCatching<Unit> {
        val temp = File(datei.parentFile, datei.name + ".neu")
        if (datei.isFile) check(datei.delete()) { "Sperrverlauf nicht löschbar" }
        if (temp.isFile) check(temp.delete()) { "Sperrverlauf-Temp nicht löschbar" }
        datei.parentFile?.takeIf { it.isDirectory }?.let { Dauerhaft.verzeichnis(it) }
    }

    @Serializable
    internal data class AbschnittForm(val von: Long, val bis: Long, val l: String, val o: Boolean = false)

    @Serializable
    internal data class Form(val a: List<AbschnittForm> = emptyList()) {
        fun verlauf(): Sperrverlauf = Sperrverlauf(
            a.mapNotNull { f -> Sperrlage.zu(f.l)?.let { Sperrabschnitt(f.von, f.bis, it, f.o) } },
        )

        companion object {
            fun von(v: Sperrverlauf): Form =
                Form(v.abschnitte.map { AbschnittForm(it.vonMs, it.bisMs, it.lage.kurz, it.offen) })
        }
    }
}

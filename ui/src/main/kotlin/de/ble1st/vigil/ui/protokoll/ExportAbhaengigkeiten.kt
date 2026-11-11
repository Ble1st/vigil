package de.ble1st.vigil.ui.protokoll

import android.net.Uri
import de.ble1st.vigil.kern.bericht.Exportgrund
import de.ble1st.vigil.kern.bericht.Exporthinweis
import de.ble1st.vigil.kern.protokoll.Exportbefund
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.sicherheit.Pinantwort
import de.ble1st.vigil.ui.einstellungen.Betriebsbild
import de.ble1st.vigil.ui.nachweis.NachweisAbhaengigkeiten
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Eine archivierte Kette (E-38) auf der Seite Export. */
data class Archivzeile(val name: String, val bytes: Long)

/**
 * Was die Seite „Export“ zeigt (M6 Dl. 2).
 *
 * @property offeneZeilen Zeilen seit dem letzten Export; [fuellstand] ihr Anteil an der Kürzungsgrenze in %.
 * @property hinweis die Export-Erinnerung (#55), typisiert (B-3) – gerendert mit `exporthinweisText`.
 * @property schluesselFehlt E-38/E-45-Lage: Protokollschlüssel signiert nicht bei nicht leerem Protokoll.
 * @property ausweg Ergebnis des letzten E-38/E-45-Auswegs in diesem Prozess (`null` = keiner).
 * @property schluesselId SA-03 (1.1.16): ID des Protokollschlüssels (SHA-256 des öffentlichen Schlüssels, wie `id` in
 *   `schluessel.json`) – am PC `tools/protokoll-pruefen.sh --geraeteschluessel <ID>`; `null` = nicht lesbar.
 */
data class Exportbild(
    val letzterExportWandMs: Long?,
    val exporte: Int,
    val offeneZeilen: Long?,
    val fuellstand: Int?,
    val grund: Exportgrund,
    val hinweis: Exporthinweis,
    val schluesselFehlt: Boolean,
    val archive: List<Archivzeile>,
    val kette: Kettenbefund?,
    val ausweg: String? = null,
    val schluesselId: String? = null,
)

/**
 * Was die Seiten „Export“ und „ExportPruefen“ (Plan §3.4, M6 Dl. 2) von außen brauchen; `:app` implementiert es.
 * Die Prüfung **liest nur** (E-7: kein Import). Der E-38-Ausweg verlangt Bestätigungswort **und** frische PIN.
 *
 * **V-02:** die Seite Export zeigt die Attestierung des Protokollschlüssels (die Signatur rechnet mit ihm). Sie
 * steht im Betriebsbild der Seite Info (Bereich Betrieb) und wird über [betriebsbild] gelesen – dieselbe
 * Signatur wie in `ui.einstellungen.InfoAbhaengigkeiten`; `:app` implementiert beides über `Oberflaeche`.
 */
interface ExportAbhaengigkeiten : NachweisAbhaengigkeiten, de.ble1st.vigil.ui.gemeinsam.Lagebeobachtung {
    suspend fun exportbild(): Exportbild?

    /** V-02: Betriebsbild der Seite Info – daraus die Schlüssel-Attestierung (Keystore-Stufe). */
    suspend fun betriebsbild(): Betriebsbild?

    /** Signierter Export nach [ziel] (SAF `CreateDocument`); setzt bei Erfolg `letzterExportWandMs`. */
    suspend fun exportieren(ziel: Uri): Boolean

    /** Exportdatei [quelle] (SAF `OpenDocument`) prüfen; `null` = nicht lesbar. Verändert nichts. */
    suspend fun exportPruefen(quelle: Uri): Exportbefund?

    /** E-38: neuer Protokollschlüssel, alte Kette archiviert – nur mit [wort] und frischer PIN im selben Vorgang. */
    suspend fun schluesselNeuMitPin(pin: CharArray, wort: String): Pinantwort
}

/** Dateiname des Exports: `vigil-export-JJJJMMTT-HHMM.zip` (Einführung und Seite Export). */
object Exportname {
    private val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    fun jetzt(zeit: LocalDateTime = LocalDateTime.now()): String = "vigil-export-${FORMAT.format(zeit)}.zip"
}

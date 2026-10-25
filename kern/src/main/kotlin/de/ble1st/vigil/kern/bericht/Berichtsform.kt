package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.kern.automatik.Besitzer
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import kotlinx.serialization.Serializable

/** Ein Abschnitt des gespeicherten Wochenberichts: Überschrift und Zeilen (Klartext). */
@Serializable
data class Berichtsabschnitt(val titel: String, val zeilen: List<String>)

/**
 * **Gespeicherte Fassung eines Wochenberichts** (#54, M6 Dl. 3): fertiger Klartext je Abschnitt, damit Seite und
 * Verlauf ohne Protokoll auskommen (die Kette kann inzwischen gekürzt sein). `:daten/BerichtSpeicher` hält die letzten
 * [Berichtsformen.VERLAUF] Berichte (Feld `v`, Migration nur additiv).
 *
 * @property vonHand „Jetzt erstellen“ auf der Seite (ohne Benachrichtigung, Zähler bleiben stehen) statt Wochenlauf.
 * @property auffaellig Kette gebrochen, Wächter ausgefallen oder Gefahren in der Woche (Badge auf der Seite).
 */
@Serializable
data class Berichtsform(
    val v: Int = 1,
    val vonWandMs: Long,
    val bisWandMs: Long,
    val vonHand: Boolean,
    val kopfzeile: String,
    val auffaellig: Boolean,
    val abschnitte: List<Berichtsabschnitt>,
    val kurzzeile: String,
)

/** Wochenbericht → [Berichtsform] (rein). */
object Berichtsformen {
    /** So viele Berichte bleiben gespeichert (Seite: aktueller + Verlauf). */
    const val VERLAUF: Int = 8

    const val EREIGNISSE: String = "Ereignisse der Woche"
    const val HINWEISE: String = "Hinweise der Woche"
    const val GEZAEHLT: String = "Nur gezählt (ohne Protokollzeile)"
    const val WAECHTER: String = "Wächter"
    const val PROTOKOLL: String = "Protokoll, Export und Änderungen"
    const val KIOSK: String = "Kiosk"

    fun aus(b: Wochenbericht, vonHand: Boolean): Berichtsform = Berichtsform(
        vonWandMs = b.vonWandMs,
        bisWandMs = b.bisWandMs,
        vonHand = vonHand,
        kopfzeile = b.kopfzeile,
        auffaellig = b.kette is Kettenbefund.Bruch || b.ausfaelle.isNotEmpty() || b.gefahren > 0,
        abschnitte = listOf(
            Berichtsabschnitt(EREIGNISSE, ereignisse(b)),
            Berichtsabschnitt(HINWEISE, hinweise(b)),
            Berichtsabschnitt(GEZAEHLT, gezaehlt(b)),
            Berichtsabschnitt(WAECHTER, waechter(b)),
            Berichtsabschnitt(PROTOKOLL, protokoll(b)),
            Berichtsabschnitt(KIOSK, kiosk(b)),
        ),
        kurzzeile = b.kurzzeile,
    )

    /** Zustandswechsel im Klartext (nur gezählt, E-63); J-3 (1.1.2): andere Arten mit Anzeigenamen, nie roh. */
    fun zustandswechsel(art: Ereignisart): String = when (art) {
        Ereignisart.BILDSCHIRM_AUS -> "Bildschirm aus"
        Ereignisart.ENTSPERRT -> "Entsperrt"
        Ereignisart.GESTARTET -> "Gerät gestartet"
        else -> Ereignisnamen.von(art)
    }

    /**
     * **J-3 (Feature-Test 2, 1.1.2):** Titel einer Art in den Zählzeilen – der (Sammel-)Titel der Woche, sonst der
     * Anzeigename ([Ereignisnamen]); bis 1.1.1 der rohe Name („Entprellt (UHR_VERSTELLT): 4“).
     */
    fun artTitel(b: Wochenbericht, art: Ereignisart): String = b.artTitel[art] ?: Ereignisnamen.von(art)

    /** J-2 (1.1.2): die Vorlage der Entprellt-Zeile (die Oberfläche übersetzt jeden Einzeltitel des Sammeltitels). */
    const val ENTPRELLT: String = "Entprellt ({}): {}"

    private fun ereignisse(b: Wochenbericht): List<String> {
        val stufen = "Gefahr ${b.gefahren} · Warnung ${b.jeStufe[Meldestufe.WARNUNG] ?: 0} · " +
            "Hinweis ${b.jeStufe[Meldestufe.HINWEIS] ?: 0}"
        return listOf("Protokollzeilen: ${b.zeilen}", "Ereignisse: ${b.jeArt.values.sum()} ($stufen)") +
            b.jeArt.entries.sortedByDescending { it.value }.map { (art, n) -> "${artTitel(b, art)}: $n" } +
            listOfNotNull(
                "Vom Flutschutz zusammengefasst: ${b.zusammengefasst}".takeIf { b.zusammengefasst > 0 },
                "Unlesbare Ereigniszeilen: ${b.unlesbar}".takeIf { b.unlesbar > 0 },
            )
    }

    private fun hinweise(b: Wochenbericht): List<String> = if (b.hinweise.isEmpty()) {
        listOf("Keine Hinweise in dieser Woche.")
    } else {
        // M6-Gesamttest Befund 2: beginnt der Text schon mit dem Bereich, nicht ein zweites Mal voranstellen.
        b.hinweise.map { g ->
            val text = if (g.text.startsWith("${g.bereich}:")) g.text else "${g.bereich}: ${g.text}"
            text + if (g.anzahl > 1) " (${g.anzahl}×)" else ""
        }
    }

    /** H-3 (Emulator-Nachtest 6): Laufzeitwirkungen mit Anzeigenamen ([Besitzer.wirkung]) statt Zählschlüssel. */
    private fun gezaehlt(b: Wochenbericht): List<String> {
        val z = b.gezaehlt.map { (art, n) -> "${zustandswechsel(art)}: $n" } +
            b.entprellt.map { (art, n) -> "Entprellt (${artTitel(b, art)}): $n" } +
            b.wirkungen.map { (k, n) -> "Laufzeitwirkung ${Besitzer.wirkung(k)}: $n" }
        return z.ifEmpty { listOf("Nichts gezählt.") }
    }

    private fun waechter(b: Wochenbericht): List<String> {
        val offen = b.ausfaelle.map { "Ausfall offen – ${it.quelle}: ${it.text}" }
        val zustaende = b.zustaende.map { "Zustand – ${it.quelle}: ${it.text}" }
        return listOf(b.ausfalltext) + offen + zustaende
    }

    private fun protokoll(b: Wochenbericht): List<String> = listOfNotNull(
        "Protokollkette: ${b.kettentext(b.kette)}",
        "Letzter Export: " + (b.exportAlterTage?.let { "vor $it Tagen" } ?: "nie"),
        b.exportZeile,
        "Stufe: ${b.stufe ?: "–"}",
        "Änderungen (Vorgänge): ${b.aenderungen}",
        "Sicherheitszeilen (PIN, Codes, Export, Schlüssel): ${b.sicherheit}",
    )

    private fun kiosk(b: Wochenbericht): List<String> = listOf(
        "Kiosk gestartet: ${b.kioskEin} · beendet: ${b.kioskAus}",
        "Jetzt: " + when (b.kioskAktiv) {
            true -> "aktiv"
            false -> "aus"
            null -> "nicht lesbar"
        },
    )
}

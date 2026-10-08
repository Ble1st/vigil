package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenzeile

/**
 * Was der Bericht außer den Protokollzeilen braucht (vom 7-d-Worker gesammelt, M6).
 *
 * @property jetztWandMs Berichtszeitpunkt (Wanduhr bzw. Hochwassermarke).
 * @property letzterExportWandMs letzter Export; `null` = nie.
 * @property waechter aktueller Befund je Wächter (Ausfall, Zustand, in Ordnung).
 * @property kette Ergebnis der Kettenprüfung.
 * @property gezaehlt nur gezählte Zustandswechsel je Art (E-60/E-63, `Ereignisse.gezaehlt`).
 * @property exportOffeneZeilen Zeilen seit dem letzten Export (#55, M6 Dl. 2); `null` = nicht lesbar.
 * @property exportGrenze Kürzungsgrenze der Protokolldatei (Füllstand der Export-Erinnerung).
 */
data class Berichtsfakten(
    val jetztWandMs: Long,
    val letzterExportWandMs: Long?,
    val waechter: List<Waechterbefund>,
    val kette: Kettenbefund,
    val gezaehlt: Map<Ereignisart, Long> = emptyMap(),
    val exportOffeneZeilen: Long? = null,
    val exportGrenze: Int = 0,
)

/** Eine Gruppe „Hinweise der Woche“ (Warden `HinweisGruppe`): gleiche Hinweise derselben Quelle zusammengefasst. */
data class Hinweisgruppe(val bereich: String, val text: String, val anzahl: Int)

/**
 * Wochenbericht (Warden `data/SecurityReport.kt`; Plan §4.4, §5.4 #54/#55) – reine Daten.
 *
 * @property zeilen Protokollzeilen im Zeitraum; [jeTyp] summiert genau dazu.
 * @property jeArt lesbare Ereigniszeilen je Art; zusammen mit [unlesbar] = Zeilen vom Typ `EREIGNIS`.
 * @property jeStufe dieselben Ereigniszeilen je Meldestufe.
 * @property zusammengefasst vom Flutschutz nur gezählte Ereignisse (aus den Zusammenfassungszeilen).
 * @property exportAlterTage ganze Tage seit dem letzten Export; `null` = nie exportiert.
 * @property gezaehlt Zählerstände der nur gezählten Zustandswechsel (E-63: Bildschirm aus, Entsperrt, Gestartet).
 * @property exportZeile Zeile der Export-Erinnerung (#55, [Exporterinnerung]); `null` = kein Export fällig.
 */
data class Wochenbericht(
    val vonWandMs: Long,
    val bisWandMs: Long,
    val zeilen: Int,
    val jeTyp: Map<String, Int>,
    val jeArt: Map<Ereignisart, Int>,
    val jeStufe: Map<Meldestufe, Int>,
    val unlesbar: Int,
    val zusammengefasst: Int,
    val hinweise: List<Hinweisgruppe>,
    val exportAlterTage: Long?,
    val ausfaelle: List<Waechterbefund>,
    val zustaende: List<Waechterbefund>,
    val kette: Kettenbefund,
    val gezaehlt: Map<Ereignisart, Long> = emptyMap(),
    val exportZeile: String? = null,
) {
    /** Export älter als [Wochenberichte.EXPORT_ERINNERUNG_TAGE] oder nie: Erinnerung (Plan §5.4 #55). */
    val exportErinnerung: Boolean
        get() = exportAlterTage == null || exportAlterTage > Wochenberichte.EXPORT_ERINNERUNG_TAGE

    val gefahren: Int get() = jeStufe[Meldestufe.GEFAHR] ?: 0

    /** Kurzfassung für die eingeklappte Benachrichtigung (Warden `headline`). */
    val kopfzeile: String
        get() = when {
            kette is Kettenbefund.Bruch -> "Protokollkette gebrochen – bitte prüfen"
            ausfaelle.isNotEmpty() -> "${ausfaelle.size} Wächter ausgefallen"
            gefahren > 0 -> "$gefahren Gefahren in 7 Tagen"
            exportErinnerung -> "Export älter als ${Wochenberichte.EXPORT_ERINNERUNG_TAGE} Tage"
            else -> "Keine Auffälligkeiten in den letzten 7 Tagen"
        }

    /** Eine Zeile fürs Protokoll (Warden `compactLine`). */
    val kurzzeile: String
        get() = "7 Tage: Zeilen $zeilen · Ereignisse ${jeArt.values.sum()} (Gefahr $gefahren, " +
            "Warnung ${jeStufe[Meldestufe.WARNUNG] ?: 0}, Hinweis ${jeStufe[Meldestufe.HINWEIS] ?: 0}) · " +
            "zusammengefasst $zusammengefasst · Ausfälle ${ausfaelle.size} · Zustände ${zustaende.size} · " +
            "Export ${exportAlterTage?.let { "vor $it Tagen" } ?: "nie"} · Kette ${kettentext(kette)}" +
            zaehlertext()

    /** E-63: „ · gezählt BILDSCHIRM_AUS 12, ENTSPERRT 9“ (leer ohne Zähler). */
    private fun zaehlertext(): String = if (gezaehlt.isEmpty()) {
        ""
    } else {
        " · gezählt " + gezaehlt.entries.sortedBy { it.key }.joinToString { "${it.key.name} ${it.value}" }
    }

    /** Abschnitt „Hinweise der Woche“ (leer = keine Zeile), höchstens [Wochenberichte.HINWEIS_ZEILEN] Gruppen. */
    val hinweisAbschnitt: String
        get() = if (hinweise.isEmpty()) {
            ""
        } else {
            buildString {
                append("Hinweise der Woche: ${hinweise.sumOf { it.anzahl }}")
                hinweise.take(Wochenberichte.HINWEIS_ZEILEN).forEach { g ->
                    append("\n• ${g.bereich}: ${g.text}")
                    if (g.anzahl > 1) append(" (${g.anzahl}×)")
                }
                val rest = hinweise.size - Wochenberichte.HINWEIS_ZEILEN
                if (rest > 0) append("\n… und $rest weitere (Protokoll)")
            }
        }

    private fun kettentext(k: Kettenbefund): String = when (k) {
        is Kettenbefund.Intakt -> "intakt"
        is Kettenbefund.Abbruch -> "Abbruch"
        is Kettenbefund.Bruch -> "GEBROCHEN"
        is Kettenbefund.Unpruefbar -> "nicht prüfbar"
    }
}

/** Wochenbericht als reine Funktion über Protokollzeilen und [Berichtsfakten]. */
object Wochenberichte {
    const val TAG_MS: Long = 24L * 60 * 60 * 1000
    const val ZEITRAUM_MS: Long = 7 * TAG_MS
    const val EXPORT_ERINNERUNG_TAGE: Long = 30
    const val HINWEIS_ZEILEN: Int = 8

    fun erstellen(alle: List<Kettenzeile>, f: Berichtsfakten): Wochenbericht {
        val von = f.jetztWandMs - ZEITRAUM_MS
        val zeilen = alle.filter { it.wandMs in von..f.jetztWandMs }
        val ereignisse = zeilen.filter { it.typ == Eintragstyp.EREIGNIS.name }
        val gelesen = ereignisse.mapNotNull(Eintraege::alsEreignis)
        val zustaende = zeilen.mapNotNull(Eintraege::alsWaechterbefund).filter { it.art == Befundart.ZUSTAND }
        val hinweise = gelesen.filter { it.stufe == Meldestufe.HINWEIS }.map { it.quelle to it.art.name } +
            zustaende.map { "${it.quelle} (Zustand)" to it.text }
        return Wochenbericht(
            vonWandMs = von,
            bisWandMs = f.jetztWandMs,
            zeilen = zeilen.size,
            jeTyp = zeilen.groupingBy { it.typ }.eachCount().toSortedMap(),
            jeArt = gelesen.groupingBy { it.art }.eachCount().toSortedMap(),
            jeStufe = gelesen.groupingBy { it.stufe }.eachCount().toSortedMap(),
            unlesbar = ereignisse.size - gelesen.size,
            zusammengefasst = zeilen.mapNotNull(Eintraege::alsZusammenfassung).sumOf { it.anzahl },
            hinweise = hinweise.groupingBy { it }.eachCount()
                .map { (k, n) -> Hinweisgruppe(k.first, k.second, n) }
                .sortedWith(compareByDescending<Hinweisgruppe> { it.anzahl }.thenBy { it.bereich }.thenBy { it.text }),
            exportAlterTage = f.letzterExportWandMs?.let { maxOf(0L, f.jetztWandMs - it) / TAG_MS },
            ausfaelle = f.waechter.filter { it.art == Befundart.AUSFALL },
            zustaende = f.waechter.filter { it.art == Befundart.ZUSTAND },
            kette = f.kette,
            gezaehlt = f.gezaehlt.filterValues { it > 0 }.toSortedMap(),
            // #55 (M6 Dl. 2): dieselbe Erinnerung wie Startseite und Benachrichtigung – Hook für den Bericht (Dl. 3).
            exportZeile = Exportlage(f.letzterExportWandMs, f.jetztWandMs, f.exportOffeneZeilen, f.exportGrenze)
                .takeIf { Exporterinnerung.grund(it) != Exportgrund.KEINER }?.let(Exporterinnerung::text),
        )
    }

    /** Der Bericht als Protokolleintrag (Typ `BERICHT`, Kurzzeile). */
    fun eintrag(b: Wochenbericht, laufMs: Long): Eintrag =
        Eintraege.text(Eintragstyp.BERICHT, b.bisWandMs, laufMs, b.kurzzeile)
}

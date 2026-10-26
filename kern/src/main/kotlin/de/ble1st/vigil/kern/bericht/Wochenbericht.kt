package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Ereignisnamen
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.NAME
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.modell.Vorgangsentscheidung
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.waechter.Rechtenamen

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
 * @property entprellt vom Entpreller verworfene Ereignisse je Art (M6 Dl. 3).
 * @property wirkungen erfolgreiche Laufzeitwirkungen ohne Protokollzeile (E-77) je „‹Besitzer› setzen|zurücknehmen“.
 * @property stufe gewählte Stufe jetzt (Name), `null` = keine/unlesbar.
 * @property kioskAktiv Kiosk läuft gerade; `null` = unlesbar.
 */
data class Berichtsfakten(
    val jetztWandMs: Long,
    val letzterExportWandMs: Long?,
    val waechter: List<Waechterbefund>,
    val kette: Kettenbefund,
    val gezaehlt: Map<Ereignisart, Long> = emptyMap(),
    val exportOffeneZeilen: Long? = null,
    val exportGrenze: Int = 0,
    val entprellt: Map<Ereignisart, Long> = emptyMap(),
    val wirkungen: Map<String, Long> = emptyMap(),
    val stufe: String? = null,
    val kioskAktiv: Boolean? = null,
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
 * @property entprellt / [wirkungen] weitere Zähler (entprellte Ereignisse, E-77 Laufzeitwirkungen).
 * @property artTitel Klartext je Ereignisart im Zeitraum (Melder-Titel); B-7 (1.1.1): bei verschiedenen Titeln einer
 *   Art ein Sammeltitel ([Wochenberichte.sammeltitel]).
 * @property ausfaelleWoche Ausfall-Zeilen der Wächter im Zeitraum (Protokoll), zusätzlich zu den offenen [ausfaelle].
 * @property sicherheit Zeilen SICHERHEIT im Zeitraum (PIN, Codes, Export, Schlüssel …).
 * @property aenderungen Vorgangs-Kopfzeilen im Zeitraum (Änderungspfad: Stufe, Einzelschalter, Reaktionen …).
 * @property kioskEin / [kioskAus] Kiosk-Starts und -Enden im Zeitraum (Vorgangszeilen).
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
    val entprellt: Map<Ereignisart, Long> = emptyMap(),
    val wirkungen: Map<String, Long> = emptyMap(),
    val artTitel: Map<Ereignisart, String> = emptyMap(),
    val ausfaelleWoche: Int = 0,
    val sicherheit: Int = 0,
    val aenderungen: Int = 0,
    val kioskEin: Int = 0,
    val kioskAus: Int = 0,
    val stufe: String? = null,
    val kioskAktiv: Boolean? = null,
) {
    /** Alle nur gezählten Vorgänge (keine Protokollzeile): Zustandswechsel, entprellt, Laufzeitwirkungen. */
    val nurGezaehlt: Long get() = gezaehlt.values.sum() + entprellt.values.sum() + wirkungen.values.sum()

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

    /**
     * M6-Gesamttest Befund 4: **eine** Quelle für Kurzzeile und Abschnitt „Wächter“ – Ausfall-Zeilen der Woche, dazu
     * die jetzt noch offenen Ausfälle.
     */
    val ausfalltext: String get() = "Ausfälle in der Woche: $ausfaelleWoche (offen: ${ausfaelle.size})"

    /** Eine Zeile fürs Protokoll (Warden `compactLine`). */
    val kurzzeile: String
        get() = "7 Tage: Zeilen $zeilen · Ereignisse ${jeArt.values.sum()} (Gefahr $gefahren, " +
            "Warnung ${jeStufe[Meldestufe.WARNUNG] ?: 0}, Hinweis ${jeStufe[Meldestufe.HINWEIS] ?: 0}) · " +
            "zusammengefasst $zusammengefasst · $ausfalltext · Zustände ${zustaende.size} · " +
            "Export ${exportAlterTage?.let { "vor $it Tagen" } ?: "nie"} · Kette ${kettentext(kette)}" +
            zaehlertext() + (if (nurGezaehlt > gezaehlt.values.sum()) " · nur gezählt gesamt $nurGezaehlt" else "")

    /**
     * E-63: „ · gezählt Bildschirm aus 12, Gerät entsperrt 9“ (leer ohne Zähler); J-3 (1.1.2): mit Anzeigenamen statt
     * der rohen Namen (bis 1.1.1 „gezählt BILDSCHIRM_AUS 12, ENTSPERRT 9“ – ältere Protokollzeilen bleiben so).
     */
    private fun zaehlertext(): String = if (gezaehlt.isEmpty()) {
        ""
    } else {
        " · gezählt " + gezaehlt.entries.sortedBy { it.key }.joinToString { "${Ereignisnamen.von(it.key)} ${it.value}" }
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

    internal fun kettentext(k: Kettenbefund): String = when (k) {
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
        // „Hinweise der Woche“ – die einzige Sammelstelle für alles, was nie eine Benachrichtigung erzeugt (E-59/E-63):
        // protokollierte HINWEIS-Ereignisse und Wächter-Zustände. Die nur gezählten Zustandswechsel stehen getrennt.
        // Feature-Test 4 (1.1.4): ein Sachverhalt, eine Zeile – „Rechte entzogen: p (…)“ zählt in jeder gespeicherten
        // Form (Kennungen bis 1.1.2, Namen in anderer Folge in 1.1.3) unter der heutigen ([Rechtenamen.einheitlich]).
        val hinweise = gelesen.filter { it.stufe == Meldestufe.HINWEIS }.map { it.quelle to titel(it) } +
            zustaende.map { "${it.quelle} (Zustand)" to Rechtenamen.einheitlich(it.text) }
        val vorgaenge = zeilen.filter { it.typ == Eintragstyp.VORGANG.name }.mapNotNull(::vorgangstext)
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
            entprellt = f.entprellt.filterValues { it > 0 }.toSortedMap(),
            wirkungen = f.wirkungen.filterValues { it > 0 }.toSortedMap(),
            artTitel = gelesen.groupBy { it.art }.mapValues { (_, es) -> sammeltitel(es) }.toSortedMap(),
            ausfaelleWoche = zeilen.mapNotNull(Eintraege::alsWaechterbefund).count { it.art == Befundart.AUSFALL },
            sicherheit = zeilen.count { it.typ == Eintragstyp.SICHERHEIT.name },
            aenderungen = zeilen.count { it.typ == Eintragstyp.VORGANG.name },
            kioskEin = vorgaenge.count { it.startsWith(KIOSK_EIN) },
            kioskAus = vorgaenge.count { it == KIOSK_AUS },
            stufe = f.stufe,
            kioskAktiv = f.kioskAktiv,
            // #55 (M6 Dl. 2): dieselbe Erinnerung wie Startseite und Benachrichtigung – Hook für den Bericht (Dl. 3).
            exportZeile = Exportlage(f.letzterExportWandMs, f.jetztWandMs, f.exportOffeneZeilen, f.exportGrenze)
                .takeIf { Exporterinnerung.grund(it) != Exportgrund.KEINER }?.let(Exporterinnerung::text),
        )
    }

    private const val KIOSK_EIN = "Kiosk ein"
    private const val KIOSK_AUS = "Kiosk aus"

    /** Melder-Titel eines Ereignisses (Klartext), sonst der Anzeigename der Art (J-3, 1.1.2: nie der rohe Name). */
    private fun titel(e: Ereignis): String =
        runCatching { Meldetexte.fuer(e).titel }.getOrDefault(Ereignisnamen.von(e.art))

    /**
     * **B-7 (Feature-Test 1, 1.1.1): Titel einer Art für die Zählzeile.** Bisher stand dort der Titel des **letzten**
     * Ereignisses – irreführend, wenn die Titel einer Art verschieden sind („Möglicher WLAN-Zwilling: 3“ zählte auch
     * Herabstufungen, „Installer-Herkunft: <letzte App>: 26“ mehrere Apps). Jetzt: alle gleich ⇒ dieser Titel;
     * verschieden nur im Namen der App ⇒ der Titel mit „…“ statt des Namens; sonst die verschiedenen Titel, sortiert
     * und mit „; “ verbunden (jeder Teil ein bekannter Meldungstitel – die Oberfläche übersetzt ihn einzeln).
     */
    internal fun sammeltitel(es: List<Ereignis>): String {
        val titel = es.map(::titel).distinct()
        if (titel.size <= 1) return titel.singleOrNull().orEmpty()
        val ohneName = es.map { e ->
            if (NAME in e.nutzlast) titel(e.copy(nutzlast = e.nutzlast + (NAME to AUSLASSUNG))) else titel(e)
        }.distinct()
        return ohneName.singleOrNull() ?: titel.sorted().joinToString("; ")
    }

    /** B-7: steht statt des App-Namens im Sammeltitel. */
    const val AUSLASSUNG: String = "…"

    /** Text einer **ausgeführten** Vorgangs-Kopfzeile (`Protokollzeile.text`), `null` wenn unlesbar oder abgelehnt. */
    private fun vorgangstext(z: Kettenzeile): String? = runCatching {
        Eintraege.json.decodeFromString(Protokollzeile.serializer(), z.inhalt)
            .takeIf { it.ergebnis == Vorgangsentscheidung.AUSFUEHREN.name }?.text
    }.getOrNull()

    /** Der Bericht als Protokolleintrag (Typ `BERICHT`, Kurzzeile). */
    fun eintrag(b: Wochenbericht, laufMs: Long): Eintrag =
        Eintraege.text(Eintragstyp.BERICHT, b.bisWandMs, laufMs, b.kurzzeile)
}

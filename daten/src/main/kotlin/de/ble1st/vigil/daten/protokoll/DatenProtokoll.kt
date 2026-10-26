package de.ble1st.vigil.daten.protokoll

import de.ble1st.vigil.kern.modell.Protokollzeile
import de.ble1st.vigil.kern.ports.Protokoll
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenpruefung
import de.ble1st.vigil.kern.protokoll.Neubeginn
import de.ble1st.vigil.kern.protokoll.ProtokollSchluessel
import de.ble1st.vigil.kern.protokoll.Protokollbuch
import de.ble1st.vigil.kern.protokoll.Protokollschreiber

/**
 * Das Protokoll der App (Ports [Protokoll] für den Änderungspfad und [Protokollbuch] für Ereignisse, Reaktionen,
 * Wächter): der [Protokollschreiber] aus `:kern` über der [JsonlProtokollDatei], dazu die Kürzung.
 *
 * * **Regelkürzung:** Nach einem Eintrag mit mehr als [hoechstZeilen] + [SPIELRAUM] Zeilen wird auf
 *   [hoechstZeilen] gekürzt (verketteter Vermerk zuerst, dann atomares Ersetzen; Warden `AuditKuerzung`).
 * * **E-29:** Scheitert ein Eintrag, wird **vor** der Verweigerung gekürzt (auf die Hälfte, mit Reserve für den
 *   Vermerk) und der Eintrag einmal wiederholt – nur wenn der gescheiterte Versuch keine vollständige Zeile
 *   hinterlassen hat (sonst stünde sie doppelt da; der Kopf wird beim nächsten Eintrag nachgezogen).
 *
 * Ohne nutzbaren Schlüssel schreibt der Schreiber nichts (keine unsignierten Zeilen); der Änderungspfad verweigert
 * dann (E-29), der Start meldet einen Ausfall (E-35).
 */
class DatenProtokoll(
    val datei: JsonlProtokollDatei,
    val schluessel: ProtokollSchluessel,
    private val uhr: Uhr,
    private val hoechstZeilen: Int = HOECHST_ZEILEN,
    /**
     * Weitere Ablagen, die „Protokoll löschen“ (E-108) mit entfernt – in der App das Netzprotokoll
     * (`NetzprotokollSpeicher.loeschen`). Läuft **vor** dem Löschen der Kette (idempotent; scheitert es, bleibt
     * die Kette, und der Nutzer kann es erneut versuchen – nie ein halb gelöschter Stand ohne Meldung). Liefert die
     * Namen der Ablagen, die Daten hatten (Feature-Test 4, 1.1.4: der Löschvermerk nennt sie).
     */
    private val beimLoeschen: () -> Result<List<String>> = { Result.success(emptyList()) },
) : Protokoll,
    Protokollbuch {
    private val schreiber = Protokollschreiber(datei, schluessel)

    /**
     * M6-D2 Befund 2: Beobachter erfahren nach jeder geschriebenen Zeile, dass sich die Lage geändert haben kann
     * (Startseite im Vordergrund liest neu). Nur ein Zähler, kein Inhalt.
     */
    private val beobachter = java.util.concurrent.CopyOnWriteArrayList<(Long) -> Unit>()
    private val stand = java.util.concurrent.atomic.AtomicLong()

    fun beobachten(f: (Long) -> Unit) {
        beobachter += f
    }

    @Synchronized
    override fun eintragen(eintrag: Eintrag): Result<Unit> {
        val vorher = runCatching { datei.laenge() }.getOrDefault(-1L)
        val letzteVorher = runCatching { datei.letzte() }.getOrNull()
        val erst = schreiber.eintragen(eintrag)
        if (erst.isSuccess) {
            val n = stand.incrementAndGet()
            beobachter.forEach { runCatching { it(n) } }
            regelkuerzung()
            return erst
        }
        // Gelandet = die Zeile kam an (letzte Zeile neu UND Datei länger). Nicht nur die Länge vergleichen:
        // endeBereinigen kürzt oder ergänzt das Dateiende, ohne dass die Zeile landet (Bugfind N20).
        val gelandet =
            runCatching { datei.letzte() != letzteVorher && datei.laenge() > vorher }.getOrDefault(true)
        val gekuerzt = notkuerzung()
        return if (gekuerzt && !gelandet) schreiber.eintragen(eintrag) else erst
    }

    override fun schreiben(zeile: Protokollzeile): Result<Unit> = eintragen(Eintraege.vorgang(zeile))

    /** Kettenprüfung der Datei mit dem Schlüssel (6-h-Takt ab M4, Debug-Empfänger, Start). */
    @Synchronized
    fun pruefen(): Kettenbefund = runCatching {
        // Bugfind N22: Zeilen und Kopf in einem Schritt lesen (sonst TOCTOU zwischen zwei Sperren).
        val (zeilen, kopf) = datei.zeilenUndKopf()
        Kettenpruefung.pruefen(zeilen, kopf, schluessel)
    }.getOrElse { Kettenbefund.Unpruefbar("Protokoll nicht lesbar: ${it.javaClass.simpleName}") }

    /** Kürzt auf höchstens [behalten] alte Zeilen plus Vermerk; `true` = gekürzt. */
    @Synchronized
    fun kuerzen(behalten: Int): Result<Boolean> = schreiber.kuerzen(behalten, uhr.wandMs(), uhr.laufMs())

    /**
     * **E-108:** Löscht das Protokoll endgültig (Nutzerfunktion „Protokoll löschen“, DSGVO Art. 17) – Datei,
     * Kopf und Archiv, dazu über [beimLoeschen] das Netzprotokoll. Die Beobachter erfahren die Änderung.
     *
     * **Feature-Test 4 (1.1.4): nicht mehr spurlos.** Die neue Kette beginnt mit dem Löschvermerk ([Neubeginn]:
     * Zeilen, letzte Laufnummer und Kopf-Hash der alten Kette, archivierte Ketten, die mit gelöschten Ablagen – keine
     * Inhalte). Er steht vor dem Löschen im Übergangs-Marker; scheitert die Zeile (Schlüssel rechnet nicht) oder endet
     * der Prozess vorher, schreibt `DatenStart` ihn beim nächsten Start ([JsonlProtokollDatei.offenerVermerk]).
     */
    @Synchronized
    fun loeschen(): Result<Unit> {
        val bestand = runCatching {
            Neubeginn.bestand(datei.zeilen(), datei.kopf(), datei.archive().count { it.name.endsWith(".jsonl") })
        }.getOrNull()
        val weitere = runCatching { beimLoeschen() }.getOrElse { Result.failure(it) }
        val mit = weitere.getOrElse { return Result.failure(it) }
        val vermerk = bestand?.let { Neubeginn.text(it.copy(weitere = mit)) }
            ?: Neubeginn.mitWeiteren(Neubeginn.UNLESBAR, mit)
        val erg = datei.loeschen(vermerk)
        if (erg.isSuccess) {
            if (eintragen(Neubeginn.eintrag(vermerk, uhr.wandMs(), uhr.laufMs())).isSuccess) {
                runCatching { datei.vermerkErledigt() }
            }
            val n = stand.incrementAndGet()
            beobachter.forEach { runCatching { it(n) } }
        }
        return erg
    }

    private fun regelkuerzung() {
        val anzahl = runCatching { datei.anzahl() }.getOrDefault(0)
        if (anzahl > hoechstZeilen + SPIELRAUM) kuerzen(hoechstZeilen)
    }

    private fun notkuerzung(): Boolean {
        val anzahl = runCatching { datei.zeilen().size }.getOrDefault(0)
        if (anzahl < 2) return false
        val behalten = maxOf(1, anzahl / 2)
        return datei.kuerzungsreserve { kuerzen(behalten) }.getOrDefault(false)
    }

    companion object {
        /** Wie Warden `AuditLog.MAX_ENTRIES`. */
        const val HOECHST_ZEILEN: Int = 2000

        /** Gekürzt wird erst 100 Zeilen darüber (Warden `JsonLinesStore.trimSlack`): Kürzen kostet einen Durchlauf. */
        const val SPIELRAUM: Int = 100
    }
}

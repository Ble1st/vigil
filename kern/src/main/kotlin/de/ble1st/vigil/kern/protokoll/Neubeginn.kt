package de.ble1st.vigil.kern.protokoll

/**
 * Was „Protokoll löschen“ (E-108) entfernt – **ohne Inhalt** der alten Zeilen: ihre Zahl, die letzte Laufnummer, der
 * Kopf-Hash ([Kette.hash] der letzten lesbaren Zeile, sonst der gespeicherte Kopf), die Zahl der archivierten Ketten
 * (E-38) und die Namen der weiteren Ablagen, die mit gingen ([Neubeginn.NETZPROTOKOLL] …).
 */
data class Vorkette(
    val zeilen: Int,
    val letzteN: Long,
    val kopfHash: String,
    val archive: Int,
    val weitere: List<String> = emptyList(),
)

/**
 * **Feature-Test 4 (1.1.4), E-108 / Bugfind M1: „Protokoll löschen“ hinterlässt eine Spur.** Bis 1.1.3 begann die neue
 * Kette mit der nächsten beliebigen Zeile (#1) – eine Löschung war im Protokoll nicht zu erkennen, nur an der kleinen
 * Laufnummer. Jetzt ist die **erste** Zeile der neuen Kette dieser Vermerk (Typ [Eintragstyp.SICHERHEIT], signiert und
 * verkettet wie jede Zeile, Muster [Schluesselwechsel]): „Protokoll gelöscht (vorherige Kette: Zeilen 1097, letzte
 * Laufnummer 1098, Kopf-Hash …, archivierte Ketten 0) – mit gelöscht: Netzprotokoll, Auswertung „Netzverkehr“,
 * Sperrverlauf“. Er nennt nur Zahlen und den Hash – **keine** Inhalte der gelöschten Zeilen (DSGVO Art. 17 bleibt
 * erfüllt: gelöscht ist, was die Zeilen sagten); der Hash verbindet einen früheren Export mit der Löschung
 * (`Exportpruefung.praefix`, `tools/protokoll-pruefen.sh`). KONZEPT/PLAN verlangen keine spurlose Löschung; der Bugfind
 * M1 nannte den Vermerk als Ergänzung zur frischen PIN.
 *
 * Crash-fest: `:daten` legt den Text **vor** dem Löschen in den Übergangs-Marker und holt ihn beim Start nach, falls
 * der Prozess zwischen Löschen und Vermerk endet (`JsonlProtokollDatei.loeschen`, `DatenStart`).
 *
 * Name: der Vermerk heißt hier „Neubeginn“ (die Kette beginnt neu), nicht „Löschvermerk“ – `:kern` modelliert kein
 * Löschen (Architekturregel E-8/E-22 „kein Modell kennt Löschen“: keine Klasse, kein Feld mit „lösch“/„wipe“); gelöscht
 * wird nur in `:daten` auf ausdrückliche Nutzerhandlung mit PIN.
 */
object Neubeginn {
    /** Name der mit gelöschten Ablage `waechter/netzprotokoll.jsonl` (Kern-Text, die Oberfläche übersetzt ihn). */
    const val NETZPROTOKOLL: String = "Netzprotokoll"

    /** Name der mit gelöschten Auswertung `waechter/netzverkehr.json` (samt Netzprotokoll-Auswertung). */
    const val NETZVERKEHR: String = "Auswertung „Netzverkehr“"

    /** Name des mit gelöschten Sperrverlaufs `waechter/sperrverlauf.json`. */
    const val SPERRVERLAUF: String = "Sperrverlauf"

    /** Vermerk, wenn die alte Kette nicht lesbar war (gelöscht wurde trotzdem). */
    const val UNLESBAR: String = "Protokoll gelöscht (vorherige Kette nicht lesbar)"

    private const val PRAEFIX = "Protokoll gelöscht ("
    private val LETZTE = Regex("""letzte Laufnummer (\d+)""")
    private val HASH = Regex("""Kopf-Hash ([0-9a-f]{64})""")

    /** Bestand der alten Kette aus ihren rohen Zeilen und dem Kopf; [archive] = Zahl der archivierten Ketten. */
    fun bestand(zeilen: List<String>, kopf: Kettenkopf?, archive: Int, weitere: List<String> = emptyList()) =
        zeilen.filter { it.isNotEmpty() }.let { roh ->
            val letzte = roh.asReversed().firstNotNullOfOrNull(Kette::lesen)
            Vorkette(
                zeilen = roh.size,
                letzteN = letzte?.n ?: kopf?.n ?: 0L,
                kopfHash = letzte?.let(Kette::hash) ?: kopf?.hash ?: Kette.ANFANG,
                archive = archive,
                weitere = weitere,
            )
        }

    /** Der Text des Vermerks (eine Zeile, ohne Zeilenumbruch). */
    fun text(b: Vorkette): String = mitWeiteren(
        "${PRAEFIX}vorherige Kette: Zeilen ${b.zeilen}, letzte Laufnummer ${b.letzteN}, " +
            "Kopf-Hash ${b.kopfHash}, archivierte Ketten ${b.archive})",
        b.weitere,
    )

    /** [text] mit den Namen der weiteren gelöschten Ablagen („ – mit gelöscht: …“; keine ⇒ unverändert). */
    fun mitWeiteren(text: String, weitere: List<String>): String =
        if (weitere.isEmpty()) text else "$text – mit gelöscht: ${weitere.joinToString()}"

    fun eintrag(text: String, wandMs: Long, laufMs: Long): Eintrag =
        Eintraege.text(Eintragstyp.SICHERHEIT, wandMs, laufMs, text)

    /** Ist [z] ein Löschvermerk? */
    fun ist(z: Kettenzeile): Boolean = z.typ == Eintragstyp.SICHERHEIT.name && z.inhalt.startsWith(PRAEFIX)

    /** Letzte Laufnummer der gelöschten Kette laut Vermerk [z] (`null`: kein Vermerk oder nicht lesbar). */
    fun letzteN(z: Kettenzeile): Long? =
        if (ist(z)) LETZTE.find(z.inhalt)?.groupValues?.get(1)?.toLongOrNull() else null

    /** Kopf-Hash der gelöschten Kette laut Vermerk [z] (`null`: kein Vermerk oder nicht lesbar). */
    fun kopfHash(z: Kettenzeile): String? = if (ist(z)) HASH.find(z.inhalt)?.groupValues?.get(1) else null
}

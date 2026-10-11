package de.ble1st.vigil.kern.protokoll

/**
 * Was vom alten Protokoll beim Schlüsselwechsel (E-38) bleibt: Archivname, Zahl der Zeilen, letzte Laufnummer und
 * [letzterHash] ([Kette.hash] der letzten lesbaren Zeile bzw. Kopf-Hash).
 */
data class Altkette(val archiv: String, val zeilen: Int, val letzteN: Long, val letzterHash: String)

/**
 * **E-38 – Ausweg bei verlorenem Protokollschlüssel** (Plan §10, M6 Dl. 2), reiner Teil: der verkettete Vermerk, mit
 * dem die neue Kette beginnt (Typ [Eintragstyp.SICHERHEIT], Laufnummer 1, Signatur mit dem **neuen** Schlüssel),
 * und sein Rücklesen. Die alte Kette wird nicht geprüft und nicht verändert, nur „unprüfbar archiviert“
 * (`:daten/Schluesselausweg`).
 *
 * **E-45 (0.9.3):** derselbe Ausweg migriert eine HMAC-Kette (vor 0.9.3) auf Signaturen – der Vermerktext
 * bleibt (Rücklesen!), die neue Kette trägt `sig` statt `mac`.
 */
object Schluesselwechsel {
    private const val PRAEFIX = "Protokollschlüssel neu angelegt (E-38, mit PIN und Bestätigungswort)"
    private val HASH = Regex("""letzter Hash ([0-9a-f]{64})""")
    private val ARCHIV = Regex("""archiviert als (\S+) """)

    /** Altkette aus den rohen Zeilen und dem Kopf der alten Datei ([Kette.ANFANG], wenn nichts lesbar ist). */
    fun altkette(archiv: String, zeilen: List<String>, kopf: Kettenkopf?): Altkette {
        val roh = zeilen.filter { it.isNotEmpty() }
        val letzte = roh.asReversed().firstNotNullOfOrNull(Kette::lesen)
        return Altkette(
            archiv,
            roh.size,
            letzte?.n ?: kopf?.n ?: 0L,
            letzte?.let(Kette::hash) ?: kopf?.hash ?: Kette.ANFANG,
        )
    }

    fun vermerk(a: Altkette): String = "$PRAEFIX; vorige Kette unprüfbar archiviert als ${a.archiv} (${a.zeilen} " +
        "Zeilen, letzte Laufnummer ${a.letzteN}, letzter Hash ${a.letzterHash})"

    fun eintrag(a: Altkette, wandMs: Long, laufMs: Long): Eintrag =
        Eintraege.text(Eintragstyp.SICHERHEIT, wandMs, laufMs, vermerk(a))

    /** Ist [z] ein Schlüsselwechsel-Vermerk? Dann der Hash der alten Kette, sonst `null`. */
    fun letzterHash(z: Kettenzeile): String? =
        if (z.typ == Eintragstyp.SICHERHEIT.name && z.inhalt.startsWith(PRAEFIX)) {
            HASH.find(z.inhalt)?.groupValues?.get(1)
        } else {
            null
        }

    /** Archivname aus einem Vermerk (für die Seite Export). */
    fun archiv(z: Kettenzeile): String? =
        if (z.typ == Eintragstyp.SICHERHEIT.name && z.inhalt.startsWith(PRAEFIX)) {
            ARCHIV.find(z.inhalt)?.groupValues?.get(1)
        } else {
            null
        }
}

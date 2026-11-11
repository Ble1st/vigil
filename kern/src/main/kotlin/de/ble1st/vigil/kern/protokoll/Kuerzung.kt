package de.ble1st.vigil.kern.protokoll

import kotlinx.serialization.Serializable

/**
 * Kürzungsvermerk (Warden `data/AuditKuerzung.kt`): die Zeilen [von]–[bis] ([anzahl]) wurden entfernt;
 * [letzterHash] ist der [Kette.hash] der letzten entfernten Zeile – an ihn schließt die erste behaltene Zeile an.
 * Der Vermerk ist selbst ein gewöhnlicher, verketteter Eintrag; eine Fälschung bräche die Kette an seiner Stelle.
 */
@Serializable
data class Kuerzungsvermerk(val von: Long, val bis: Long, val anzahl: Int, val letzterHash: String)

/**
 * Kürzung mit verkettetem Vermerk (Plan §5.4 #57) – nur die Logik; Dateizugriff in M2 (`:daten`). Ablauf:
 * 1. [planen] bestimmt, wie viele älteste Zeilen gehen, und den Vermerk;
 * 2. der Schreiber hängt den Vermerk wie jeden Eintrag an (Zeile fsync → Kopf fsync);
 * 3. [ProtokollDatei.ersetzen] schreibt die Datei ohne die ersten [Kuerzungsplan.entfernen] Zeilen.
 * Ein Abbruch zwischen 2 und 3 hinterlässt nur eine ungekürzte, intakte Kette mit Vermerk.
 */
data class Kuerzungsplan(val vermerk: Kuerzungsvermerk, val entfernen: Int)

object Kuerzung {
    /**
     * Plan für eine Datei mit [zeilen] (gültige Kette, älteste zuerst), die danach höchstens [behalten] alte
     * Zeilen (plus Vermerk) hat; `null`, wenn nichts zu kürzen ist.
     */
    fun planen(zeilen: List<Kettenzeile>, behalten: Int): Kuerzungsplan? {
        require(behalten >= 1) { "mindestens eine Zeile behalten" }
        val entfernen = zeilen.size - behalten
        if (entfernen <= 0) return null
        val letzte = zeilen[entfernen - 1]
        return Kuerzungsplan(Kuerzungsvermerk(zeilen.first().n, letzte.n, entfernen, Kette.hash(letzte)), entfernen)
    }

    /**
     * **SA-06 (Sicherheitsaudit 11.11.2026, 1.1.16):** der Vermerk nach „Protokoll löschen“ ([Neubeginn], Zeile n=1
     * der neuen Kette) darf mit einer Kürzung nicht verschwinden – bis 1.1.15 entfernte die Kürzung die ältesten
     * Zeilen ohne Rücksicht auf ihren Typ, nach rund 2 100 neuen Einträgen (die sich auch erzeugen lassen) war von der
     * Löschung nichts mehr zu sehen. Liegt der (letzte) Neubeginn unter den ersten [entfernen] Zeilen und keiner in den
     * behaltenen, liefert die Funktion seinen Text: der Schreiber trägt ihn **vor** dem Kürzungsvermerk als neue,
     * signierte Zeile weiter (gleicher Text, nur Zahlen und Hashes). Sonst `null`.
     */
    fun neubeginnWeitertragen(zeilen: List<Kettenzeile>, entfernen: Int): String? {
        val weg = zeilen.take(entfernen).lastOrNull(Neubeginn::ist) ?: return null
        return weg.inhalt.takeIf { zeilen.drop(entfernen).none(Neubeginn::ist) }
    }

    /** Der Vermerk als Eintrag (Typ [Eintragstyp.KUERZUNG]). */
    fun eintrag(v: Kuerzungsvermerk, wandMs: Long, laufMs: Long): Eintrag =
        Eintrag(Eintragstyp.KUERZUNG, wandMs, laufMs, Eintraege.json.encodeToString(Kuerzungsvermerk.serializer(), v))

    /** Liest den Vermerk einer Zeile; `null` bei anderem Typ oder unlesbarem Inhalt. */
    fun vermerk(z: Kettenzeile): Kuerzungsvermerk? = if (z.typ != Eintragstyp.KUERZUNG.name) {
        null
    } else {
        runCatching { Eintraege.json.decodeFromString(Kuerzungsvermerk.serializer(), z.inhalt) }.getOrNull()
    }
}

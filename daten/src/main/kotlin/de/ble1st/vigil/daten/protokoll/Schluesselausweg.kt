package de.ble1st.vigil.daten.protokoll

import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Altkette
import de.ble1st.vigil.kern.protokoll.Schluesselwechsel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Ergebnis des E-38-Auswegs. */
sealed interface Auswegergebnis {
    /** Neue Kette begonnen; [alt] beschreibt die archivierte. */
    data class Neu(val alt: Altkette) : Auswegergebnis

    /** Kein Ausweg nötig (Schlüssel rechnet oder Protokoll leer) – nichts angefasst. */
    data object NichtNoetig : Auswegergebnis

    /** Gescheitert bei [schritt]; was davor geschah, steht in [grund]. */
    data class Gescheitert(val schritt: String, val grund: String) : Auswegergebnis
}

/**
 * **E-38 – Ausweg bei verlorenem Protokollschlüssel** (Plan §10, M6 Dl. 2): nur wenn das Protokoll **nicht leer** ist
 * und der Protokollschlüssel **nicht signiert** ([noetig]). Der Aufrufer (`:app/Exportdienst`) verlangt vorher frische
 * PIN **und** Bestätigungswort (Konsist). Ablauf unter der Sperre des Protokolls:
 * 1. den (verlorenen oder unbrauchbaren) Schlüssel-Eintrag löschen – [loeschen];
 * 2. Protokoll und Kopf unverändert nach `archiv/kette-‹Zeit›.jsonl` + `.kopf.json` verschieben (schreibgeschützt,
 *    „unprüfbar archiviert“; jeder Export enthält das Archiv);
 * 3. die erste Zeile der neuen Kette schreiben: der verkettete Vermerk ([Schluesselwechsel]) mit Zeilenzahl, letzter
 *    Laufnummer und letztem Hash der alten Kette – die leere Datei erlaubt dabei das Erzeugen des neuen Schlüssels.
 * Danach ist das Protokoll wieder schreibbar, Änderungen sind wieder möglich (E-29). Scheitert Schritt 1, bleibt alles
 * wie es war; scheitert Schritt 3, ist die alte Kette sicher archiviert und der nächste Eintrag beginnt die neue.
 *
 * **E-45 (0.9.3):** derselbe Ausweg migriert eine HMAC-Kette auf Signaturen: Nach dem Update rechnet der neue
 * Signaturschlüssel nicht (er existiert noch nicht, die Datei ist voll), die alte Kette trägt `mac` – [noetig]
 * feuert, und der Ablauf archiviert sie wie bei einem Schlüsselverlust. Die Lösch-Lambda in `:daten/Daten` entfernt
 * dabei den alten HMAC-Schlüssel (`vigil_protokoll_mac`) **und** einen etwaigen Signaturschlüssel.
 */
class Schluesselausweg(
    private val protokoll: DatenProtokoll,
    private val loeschen: () -> Unit,
    private val uhr: Uhr,
) {
    /** Protokoll nicht leer und Schlüssel signiert nicht. */
    fun noetig(): Boolean = synchronized(protokoll) {
        runCatching { !protokoll.datei.leer() && protokoll.schluessel.signieren(PROBE) == null }.getOrDefault(false)
    }

    @Suppress("ReturnCount") // je gescheitertem Schritt ein früher Ausstieg
    fun ausfuehren(): Auswegergebnis = synchronized(protokoll) {
        if (!noetig()) return@synchronized Auswegergebnis.NichtNoetig
        val datei = protokoll.datei
        val alt = runCatching { Schluesselwechsel.altkette(name(), datei.zeilen(), datei.kopf()) }
            .getOrElse { return@synchronized Auswegergebnis.Gescheitert("lesen", it.javaClass.simpleName) }
        runCatching(loeschen).onFailure {
            return@synchronized Auswegergebnis.Gescheitert("Schlüssel löschen", it.javaClass.simpleName)
        }
        datei.archivieren(alt.archiv.removeSuffix(".jsonl")).onFailure {
            return@synchronized Auswegergebnis.Gescheitert("archivieren", it.message ?: it.javaClass.simpleName)
        }
        val vermerk = protokoll.eintragen(Schluesselwechsel.eintrag(alt, uhr.wandMs(), uhr.laufMs()))
        if (vermerk.isFailure) {
            Auswegergebnis.Gescheitert("Vermerk", "alte Kette archiviert, neuer Schlüssel nicht nutzbar")
        } else {
            Auswegergebnis.Neu(alt)
        }
    }

    private fun name(): String {
        val basis = "kette-" + FORMAT.format(Instant.ofEpochMilli(uhr.wandMs()).atZone(ZoneId.systemDefault()))
        val vorhanden = protokoll.datei.archive().map { it.name }.toSet()
        val frei = generateSequence(1) { it + 1 }.map { if (it == 1) basis else "$basis-$it" }
            .first { "$it.jsonl" !in vorhanden }
        return "$frei.jsonl"
    }

    private companion object {
        val PROBE = ByteArray(16)
        val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}

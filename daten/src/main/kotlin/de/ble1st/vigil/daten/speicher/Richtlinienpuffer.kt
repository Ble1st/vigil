package de.ble1st.vigil.daten.speicher

import de.ble1st.vigil.daten.datei.AtomareDatei
import kotlinx.serialization.Serializable
import java.io.File

/**
 * **Puffer der Policy-Engine-Rückrufe aus dem Direktstart** (N14, Befund B-1 des Emulatortests 16.10.2026): Android
 * setzt die Richtlinien beim Gerätestart **vor** der ersten Entsperrung neu und sendet dabei
 * `DEVICE_POLICY_SET_RESULT`/`DEVICE_POLICY_CHANGED`. In diesem Zustand ist der Credential-Encrypted-Speicher
 * gesperrt – Strang, Protokoll und Laufzeit gibt es nicht. Der Empfänger schreibt den Rückruf deshalb nur hierher,
 * in eine kleine Datei im **Device-Protected-Speicher** ([datei] liegt in
 * `createDeviceProtectedStorageContext().filesDir`); nach der Entsperrung entnimmt der Boot-Abgleich (bzw. der
 * nächste Rückruf) die Einträge und bewertet sie wie normale Rückrufe.
 *
 * Inhalt nur **Policy-Identifier, Ergebniscode, Art und Zeitstempel** – nie Zusatzangaben (Paket-, Rechte-,
 * Kontoname) und nie der Zielnutzer (wie der Empfänger selbst). Der DE-Speicher ist vor der Entsperrung lesbar;
 * deshalb gehört hierher nichts, was über „welche Richtlinie meldete Android mit welchem Code“ hinausgeht.
 *
 * Höchstens [MAX] Einträge: ein neuer verdrängt den ältesten, [Inhalt.verworfen] zählt die verdrängten (damit der
 * Abfluss eine Lücke benennen kann statt sie zu verschweigen). Eine unlesbare Datei (fail-closed: nie raten) wird
 * beim Anhängen neu begonnen und dabei als ein verworfener Block gezählt; beim Entnehmen ist sie ein Fehler, und die
 * Datei wird geleert, damit ein Defekt nicht jeden Start erneut meldet.
 *
 * Alle Zugriffe des Prozesses laufen über eine gemeinsame Sperre ([SPERRE]) – der Empfänger (Hauptfaden) und der
 * Abfluss (Strang) bauen jeweils eigene Objekte auf dieselbe Datei.
 */
class Richtlinienpuffer(val datei: File) {
    private val speicher = JsonSpeicher(AtomareDatei(datei), Inhalt.serializer())

    /** Ein gepufferter Rückruf. */
    @Serializable
    data class Eintrag(
        /** `ergebnis` (`onPolicySetResult`) oder `geaendert` (`onPolicyChanged`). */
        val art: String,
        /** Policy-Identifier, schon vom Empfänger bereinigt (nur `[A-Za-z0-9_.-]`, höchstens 80 Zeichen). */
        val richtlinie: String,
        /** `PolicyUpdateResult.resultCode`. */
        val code: Int,
        val wandMs: Long,
        val laufMs: Long,
    )

    /** Dateiform; [verworfen] = seit dem letzten Entnehmen wegen der Grenze verdrängte Einträge. */
    @Serializable
    data class Inhalt(val eintraege: List<Eintrag> = emptyList(), val verworfen: Int = 0)

    /** Anhängen (Direktstart); scheitert nur, wenn die Datei nicht schreibbar ist. */
    fun anhaengen(e: Eintrag): Result<Unit> = synchronized(SPERRE) {
        val alt = runCatching { speicher.lesen() }
        val bisher = alt.getOrNull() ?: Inhalt()
        val unlesbar = if (alt.isFailure) 1 else 0
        val alle = bisher.eintraege + e
        val ueber = (alle.size - MAX).coerceAtLeast(0)
        speicher.schreiben(Inhalt(alle.drop(ueber), bisher.verworfen + ueber + unlesbar))
    }

    /**
     * Alles entnehmen und die Datei leeren (nach der Entsperrung, auf dem Strang). Fehlt die Datei oder ist sie leer,
     * ist das ein leerer Inhalt ohne Schreibzugriff (der häufige Fall: jeder Rückruf nach der Entsperrung fragt hier
     * nach).
     */
    fun entnehmen(): Result<Inhalt> = synchronized(SPERRE) {
        if (!speicher.vorhanden()) return@synchronized Result.success(Inhalt())
        val gelesen = runCatching { checkNotNull(speicher.lesen()) { "Puffer verschwunden" } }
        // Schon leer (der Normalfall nach dem ersten Abfluss): nichts schreiben.
        if (gelesen.getOrNull() == Inhalt()) return@synchronized gelesen
        val geleert = speicher.schreiben(Inhalt())
        val fehler = when {
            gelesen.isFailure -> IllegalStateException("Puffer unlesbar", gelesen.exceptionOrNull())
            geleert.isFailure -> IllegalStateException("Puffer nicht leerbar", geleert.exceptionOrNull())
            else -> null
        }
        if (fehler != null) Result.failure(fehler) else gelesen
    }

    companion object {
        /** Grenze der Einträge (ein Start setzt typisch 10–30 Richtlinien). */
        const val MAX: Int = 50

        /** Dateiname im DE-Speicher. */
        const val DATEINAME: String = "richtlinien_direktstart.json"

        private val SPERRE = Any()
    }
}

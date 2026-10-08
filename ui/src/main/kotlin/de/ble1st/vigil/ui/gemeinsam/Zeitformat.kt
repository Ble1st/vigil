package de.ble1st.vigil.ui.gemeinsam

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * **Eine** deutsche Zeitdarstellung für Seiten, Mitteilungen und Protokolltexte (M7-D1-Befund 3: vorher erschien in
 * der Prozessende-Mitteilung und im Update-Ergebnis das Gerätformat „10/8/26 6:33 PM“). Unabhängig von der
 * Systemsprache: `08.10.2026, 18:33` bzw. `18:33`.
 */
object Zeitformat {
    private val DATUM_ZEIT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")
    private val UHRZEIT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /** `TT.MM.JJJJ, HH:MM` in [zone]. */
    fun datumZeit(wandMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DATUM_ZEIT.format(Instant.ofEpochMilli(wandMs).atZone(zone))

    /** `HH:MM` (24 h) in [zone]. */
    fun uhrzeit(wandMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        UHRZEIT.format(Instant.ofEpochMilli(wandMs).atZone(zone))
}

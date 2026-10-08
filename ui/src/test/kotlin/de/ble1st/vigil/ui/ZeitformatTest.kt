package de.ble1st.vigil.ui

import de.ble1st.vigil.ui.gemeinsam.Zeitformat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** M7-D1-Befund 3: deutsches Format unabhängig von der Systemsprache. */
class ZeitformatTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val ms = ZonedDateTime.of(2026, 10, 8, 18, 33, 0, 0, berlin).toInstant().toEpochMilli()

    @Test
    fun deutschesDatumAuchBeiEnglischerSystemsprache() {
        val vorher = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("08.10.2026, 18:33", Zeitformat.datumZeit(ms, berlin))
            assertEquals("18:33", Zeitformat.uhrzeit(ms, berlin))
        } finally {
            Locale.setDefault(vorher)
        }
    }
}

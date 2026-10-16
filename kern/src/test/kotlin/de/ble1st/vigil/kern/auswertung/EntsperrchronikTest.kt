package de.ble1st.vigil.kern.auswertung

import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Entsperr-Chronik: Tags → Einträge, Methode, Doppelte, Fenster, Tagesübersicht mit Nacht 23–6 Uhr. */
class EntsperrchronikTest {
    private val tagMs = Entsperrchronik.TAG_MS
    private val stunde = 60L * 60 * 1000

    /** Mitternacht UTC eines festen Tages; Ortszeit = UTC + 2 h (Sommerzeit Berlin). */
    private val mitternachtUtc = 20_400L * tagMs
    private val versatz: (Long) -> Long = { 2 * stunde }

    private fun ns(ms: Long) = ms * 1_000_000L

    private fun seclog(tag: Sicherheitstag, ms: Long, vararg daten: String) =
        Sicherheitslogeintrag(1, tag.nummer, ns(ms), daten.toList())

    @Test
    fun `Keyguard-Tags werden Eintraege, alle anderen Tags nicht`() {
        val t = mitternachtUtc
        val aus = { tag: Sicherheitstag -> Entsperrchronik.aus(seclog(tag, t)) }
        assertEquals(Entsperrung(t, Entsperrart.ENTSPERRT), aus(Sicherheitstag.KEYGUARD_DISMISSED))
        assertEquals(Entsperrung(t, Entsperrart.GESPERRT), aus(Sicherheitstag.KEYGUARD_SECURED))
        assertEquals(
            Entsperrung(t, Entsperrart.VERSUCH_OK, Entsperrmethode.PIN),
            Entsperrchronik.aus(seclog(Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT, t, "1", "1")),
        )
        assertEquals(
            Entsperrung(t, Entsperrart.VERSUCH_FEHLGESCHLAGEN, Entsperrmethode.BIOMETRIE),
            Entsperrchronik.aus(seclog(Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT, t, "0", "0")),
        )
        assertEquals(
            Entsperrmethode.UNBEKANNT,
            Entsperrchronik.aus(seclog(Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT, t, "1", "2"))?.methode,
        )
        assertNull(Entsperrchronik.aus(seclog(Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT, t, "x")))
        assertNull(Entsperrchronik.aus(seclog(Sicherheitstag.APP_PROCESS_START, t, "com.example")))
    }

    @Test
    fun `Entsperrt uebernimmt die Methode des Versuchs kurz davor, Doppelte fallen weg`() {
        val t = mitternachtUtc + 10 * stunde
        val neu = listOf(
            Entsperrung(t, Entsperrart.VERSUCH_OK, Entsperrmethode.BIOMETRIE),
            Entsperrung(t + 500, Entsperrart.ENTSPERRT),
            Entsperrung(t + 60_000, Entsperrart.ENTSPERRT),
        )
        val c = Entsperrchronik.aufnehmen(emptyList(), neu, t + tagMs)
        assertEquals(Entsperrmethode.BIOMETRIE, c[1].methode)
        assertEquals(Entsperrmethode.UNBEKANNT, c[2].methode)
        val wieder = Entsperrchronik.aufnehmen(c, neu, t + tagMs)
        assertEquals(c, wieder)
    }

    @Test
    fun `Fenster 30 Tage und hoechstens 3000 Eintraege, neueste bleiben`() {
        val jetzt = mitternachtUtc + 40 * tagMs
        val alt = Entsperrung(jetzt - 31 * tagMs, Entsperrart.ENTSPERRT)
        val zukunft = Entsperrung(jetzt + 2 * tagMs, Entsperrart.ENTSPERRT)
        assertTrue(Entsperrchronik.aufnehmen(listOf(alt), listOf(zukunft), jetzt).isEmpty())
        val viele = (0 until 3_100).map { Entsperrung(jetzt - it * 1000L, Entsperrart.GESPERRT) }
        val c = Entsperrchronik.aufnehmen(emptyList(), viele, jetzt)
        assertEquals(Entsperrchronik.HOECHST_EINTRAEGE, c.size)
        assertEquals(jetzt, c.last().wandMs)
        assertEquals(c.sortedBy { it.wandMs }, c)
    }

    @Test
    fun `Tagesuebersicht in Ortszeit mit Nacht 23 bis 6 Uhr`() {
        // Ortszeit = UTC + 2: 21:30 UTC = 23:30 Ortszeit (nachts), 04:00 UTC = 06:00 (nicht nachts), 03:59 UTC = 05:59.
        val tag1 = mitternachtUtc
        val eintraege = listOf(
            Entsperrung(tag1 + 3 * stunde + 59 * 60_000, Entsperrart.ENTSPERRT),
            Entsperrung(tag1 + 4 * stunde, Entsperrart.ENTSPERRT),
            Entsperrung(tag1 + 8 * stunde, Entsperrart.VERSUCH_FEHLGESCHLAGEN, Entsperrmethode.PIN),
            Entsperrung(tag1 + 8 * stunde + 1, Entsperrart.VERSUCH_FEHLGESCHLAGEN, Entsperrmethode.PIN),
            Entsperrung(tag1 + 21 * stunde + 30 * 60_000, Entsperrart.ENTSPERRT),
            // 22:30 UTC = 00:30 Ortszeit des Folgetags.
            Entsperrung(tag1 + 22 * stunde + 30 * 60_000, Entsperrart.ENTSPERRT),
        )
        val tage = Entsperrchronik.tage(eintraege, versatz)
        assertEquals(2, tage.size)
        val (folgetag, erster) = tage
        assertEquals(20_401L, folgetag.tag)
        assertEquals(1, folgetag.entsperrungen)
        assertEquals(1, folgetag.nachts)
        assertEquals(20_400L, erster.tag)
        assertEquals(3, erster.entsperrungen)
        assertEquals(2, erster.fehlversuche)
        assertEquals(2, erster.nachts)
        assertEquals(tag1 + 3 * stunde + 59 * 60_000, erster.ersteMs)
        assertEquals(tag1 + 21 * stunde + 30 * 60_000, erster.letzteMs)
        assertEquals(5, erster.eintraege.size)
    }

    @Test
    fun `Tag ohne Entsperrung hat weder erste noch letzte`() {
        val t = Entsperrchronik.tage(listOf(Entsperrung(mitternachtUtc + stunde * 12, Entsperrart.GESPERRT)), versatz)
        assertNull(t.single().ersteMs)
        assertEquals(0, t.single().entsperrungen)
        assertFalse(Entsperrchronik.nachts(mitternachtUtc + stunde * 12, versatz))
    }
}

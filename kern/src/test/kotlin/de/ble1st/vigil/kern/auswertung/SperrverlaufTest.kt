package de.ble1st.vigil.kern.auswertung

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * F-Netzprotokoll-Auswertung (1.1.0): Sperrverlauf aus Bildschirm aus/an und Entsperren, Prozessgrenzen, Bestätigen,
 * Phasen, Fenster, Überschreiben (Debug) und die Zuordnung mit der Entsperr-Chronik (eingeklammert).
 */
class SperrverlaufTest {
    private val t0 = 1_800_000_000_000L
    private val min = 60_000L

    private fun lage(v: Sperrverlauf, t: Long) = Sperrzuordnung(v).gesperrt(t)

    @Test
    fun `Bildschirm aus, an gesperrt, entsperrt - gesperrt ab dem Ausschalten bis zum Entsperren`() {
        var v = Sperrverlaeufe.beginnen(Sperrverlauf(), Sperrlage.ENTSPERRT, t0)
        v = Sperrverlaeufe.bildschirmAus(v, t0 + 10 * min, gesperrt = false)
        // Während der Bildschirm aus ist und die Sperre unbestätigt: unklar.
        assertNull(lage(v, t0 + 12 * min))
        v = Sperrverlaeufe.bildschirmAn(v, t0 + 30 * min, gesperrt = true)
        assertEquals(true, lage(v, t0 + 12 * min))
        v = Sperrverlaeufe.entsperrt(v, t0 + 31 * min, sicher = true)
        assertEquals(false, lage(v, t0 + 5 * min))
        assertEquals(true, lage(v, t0 + 30 * min + 30_000))
        assertEquals(false, lage(v, t0 + 31 * min))
        assertEquals(t0 + 10 * min, Sperrzuordnung(v).phase(t0 + 20 * min))
        assertNull(Sperrzuordnung(v).phase(t0 + 5 * min))
        // Nach dem letzten Wissen: unklar.
        assertNull(lage(v, t0 + 60 * min))
    }

    @Test
    fun `kurz aus und wieder an ohne Sperre ist entsperrt, ohne sichere Sperre nie gesperrt`() {
        var v = Sperrverlaeufe.beginnen(Sperrverlauf(), Sperrlage.ENTSPERRT, t0)
        v = Sperrverlaeufe.bildschirmAus(v, t0 + min, gesperrt = false)
        v = Sperrverlaeufe.bildschirmAn(v, t0 + 2 * min, gesperrt = false)
        assertEquals(false, lage(v, t0 + 90_000))
        v = Sperrverlaeufe.bildschirmAus(v, t0 + 3 * min, gesperrt = false)
        v = Sperrverlaeufe.entsperrt(v, t0 + 4 * min, sicher = false)
        assertEquals(false, lage(v, t0 + 3 * min + 30_000))
        // Nicht lesbar beim Einschalten: bleibt unklar.
        v = Sperrverlaeufe.bildschirmAus(v, t0 + 5 * min, gesperrt = false)
        v = Sperrverlaeufe.bildschirmAn(v, t0 + 6 * min, gesperrt = null)
        assertNull(lage(v, t0 + 5 * min + 30_000))
    }

    @Test
    fun `Prozessgrenze - offener Abschnitt endet bei der letzten Bestaetigung, die Luecke ist unklar`() {
        var v = Sperrverlaeufe.beginnen(Sperrverlauf(), Sperrlage.ENTSPERRT, t0)
        v = Sperrverlaeufe.bildschirmAus(v, t0 + min, gesperrt = true)
        v = Sperrverlaeufe.bestaetigen(v, t0 + 20 * min, gesperrt = true)
        assertEquals(true, lage(v, t0 + 20 * min))
        // Neuer Prozess um t0 + 60 min, jetzt entsperrt.
        v = Sperrverlaeufe.beginnen(v, Sperrlage.ENTSPERRT, t0 + 60 * min)
        assertEquals(true, lage(v, t0 + 20 * min))
        assertNull(lage(v, t0 + 40 * min))
        assertEquals(false, lage(v, t0 + 60 * min))
        assertFalse(v.abschnitte.dropLast(1).any { it.offen })
        // Ohne lesbare Lage beginnt kein neuer Abschnitt.
        val ohne = Sperrverlaeufe.beginnen(v, null, t0 + 70 * min)
        assertNull(ohne.offen)
        // Bestätigen macht einen vorläufigen Abschnitt bei Sperre zu „gesperrt“.
        var w = Sperrverlaeufe.bildschirmAus(v, t0 + 61 * min, gesperrt = false)
        w = Sperrverlaeufe.bestaetigen(w, t0 + 80 * min, gesperrt = true)
        assertEquals(true, lage(w, t0 + 70 * min))
    }

    @Test
    fun `Phase - zusammenhaengende gesperrte Abschnitte sind eine Phase, eine Luecke trennt`() {
        var v = Sperrverlaeufe.beginnen(Sperrverlauf(), Sperrlage.GESPERRT, t0)
        v = Sperrverlaeufe.bestaetigen(v, t0 + 10 * min, gesperrt = true)
        v = Sperrverlaeufe.beginnen(v, Sperrlage.GESPERRT, t0 + 10 * min)
        v = Sperrverlaeufe.bestaetigen(v, t0 + 20 * min, gesperrt = true)
        assertEquals(t0, Sperrzuordnung(v).phase(t0 + 15 * min))
        val luecke = Sperrverlaeufe.beginnen(v, Sperrlage.GESPERRT, t0 + 30 * min)
        assertEquals(t0 + 30 * min, Sperrzuordnung(luecke).phase(t0 + 30 * min))
    }

    @Test
    fun `Fenster 48 h, keine Zukunft, Ueberschreiben teilt und kuerzt`() {
        var v = Sperrverlaeufe.beginnen(Sperrverlauf(), Sperrlage.ENTSPERRT, t0)
        v = Sperrverlaeufe.bestaetigen(v, t0 + 120 * min, gesperrt = false)
        val u = Sperrverlaeufe.ueberschreiben(v, t0 + 30 * min, t0 + 40 * min, Sperrlage.GESPERRT)
        assertEquals(false, lage(u, t0 + 20 * min))
        assertEquals(true, lage(u, t0 + 35 * min))
        assertEquals(false, lage(u, t0 + 50 * min))
        assertTrue(u.offen != null)
        // 49 h später hält das letzte Ende (t0 + 2 h) den Abschnitt noch, 51 h später ist alles weg.
        assertEquals(1, Sperrverlaeufe.beschneiden(u, t0 + 49L * 60 * min).abschnitte.size)
        assertTrue(Sperrverlaeufe.beschneiden(u, t0 + 51L * 60 * min).abschnitte.isEmpty())
        val tag = 24 * 60 * min
        val zukunft = Sperrverlauf(listOf(Sperrabschnitt(t0 + 2 * tag, t0 + 3 * tag, Sperrlage.GESPERRT)))
        assertTrue(Sperrverlaeufe.beschneiden(zukunft, t0).abschnitte.isEmpty())
    }

    @Test
    fun `Entsperr-Chronik fuellt Luecken nur eingeklammert, der Verlauf geht vor`() {
        val chronik = listOf(
            Entsperrung(t0, Entsperrart.GESPERRT),
            Entsperrung(t0 + 30 * min, Entsperrart.ENTSPERRT),
            Entsperrung(t0 + 40 * min, Entsperrart.GESPERRT),
        )
        val z = Sperrzuordnung(Sperrverlauf(), chronik)
        assertEquals(true, z.gesperrt(t0 + 10 * min))
        assertEquals(t0, z.phase(t0 + 10 * min))
        assertEquals(false, z.gesperrt(t0 + 35 * min))
        // Nach dem letzten Eintrag (die Chronik kommt verzögert) und davor: unklar.
        assertNull(z.gesperrt(t0 + 50 * min))
        assertNull(z.gesperrt(t0 - min))
        // Wo der Verlauf etwas weiß, gilt er.
        val start = Sperrverlaeufe.beginnen(Sperrverlauf(), Sperrlage.ENTSPERRT, t0)
        val v = Sperrverlaeufe.bestaetigen(start, t0 + 20 * min, false)
        assertEquals(false, Sperrzuordnung(v, chronik).gesperrt(t0 + 10 * min))
        assertNull(Sperrzuordnung(v, chronik).phase(t0 + 10 * min))
    }
}

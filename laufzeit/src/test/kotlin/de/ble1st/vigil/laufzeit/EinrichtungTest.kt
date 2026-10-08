package de.ble1st.vigil.laufzeit

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.waechter.Einrichtungsstand
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitsablage
import de.ble1st.vigil.kern.waechter.Gesundheitsstand
import de.ble1st.vigil.kern.waechter.Verwaltung
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * M7-Gesamttest Befund 1: Erststart nach `dpm set-device-owner` – Einrichtung, Wiederholung bei `onEnabled`, kein
 * Ausfall ohne Device Owner, echter Fehler mit Device Owner bleibt Ausfall (Robolectric nur für `Log`).
 */
@RunWith(AndroidJUnit4::class)
class EinrichtungTest {
    private class Ablage(var stand: Gesundheitsstand = Gesundheitsstand()) : Gesundheitsablage {
        override fun lesen(): Gesundheitsstand = stand

        override fun schreiben(stand: Gesundheitsstand): Result<Unit> {
            this.stand = stand
            return Result.success(Unit)
        }
    }

    private val uhr = FakeUhr()
    private val ablage = Ablage()
    private val befunde = mutableListOf<Waechterbefund>()

    /** Lage der Geräteverwaltung; jeder Lesezugriff nimmt den nächsten Wert der Folge (der letzte bleibt). */
    private var lagen = ArrayDeque(listOf(Verwaltung(deviceOwner = false, adminAktiv = false)))

    private fun lage(): Verwaltung = if (lagen.size > 1) lagen.removeFirst() else lagen.first()

    private fun setze(vararg v: Verwaltung) {
        lagen = ArrayDeque(v.toList())
    }

    private val gesundheit = Gesundheit(ablage, uhr, verwaltet = { lagen.last().deviceOwner }) { befunde += it }
    private val geplant = mutableListOf<Pair<Long, () -> Unit>>()
    private val gelaufen = mutableListOf<String>()

    /** Selbstgewährung wie am Gerät: ohne Device Owner wirft `setPermissionGrantState` eine SecurityException. */
    private var gewaehrungWirft = { !lagen.last().deviceOwner }

    private fun einrichtung() = Einrichtung(
        verwaltung = ::lage,
        gesundheit = gesundheit,
        schritte = listOf(
            Startschritt("Benachrichtigungsrecht", Waechter.MELDER) {
                gelaufen += "recht"
                if (gewaehrungWirft()) throw SecurityException("Calling identity is not authorized")
                "selbst gewährt"
            },
            Startschritt("Wächter") {
                gelaufen += "waechter"
                "Dienststart: 0 Wächter"
            },
        ),
        nachfassen = { ms, a -> geplant += ms to a },
    )

    private val nurAdmin = Verwaltung(deviceOwner = false, adminAktiv = true)
    private val bereit = Verwaltung(deviceOwner = true, adminAktiv = true)

    @Test
    fun `(i) erster Start ohne Device Owner - Einrichtung laeuft, kein Ausfall, kein Absturz, Nachfassen geplant`() {
        val e = einrichtung()
        val text = e.versuchen("Dienststart")
        assertEquals(Einrichtungsstand.EINRICHTUNG, e.stand)
        assertTrue(text, text.startsWith("Einrichtung läuft (Dienststart): Admin nicht aktiv"))
        assertTrue("kein Schritt ohne Geräteverwaltung", gelaufen.isEmpty())
        assertTrue(ablage.stand.je.values.none { it.faellt })
        assertTrue(befunde.isEmpty())
        assertEquals(listOf(Einrichtung.NACHFASSEN_MS.first()), geplant.map { it.first })
        // Admin aktiv, aber noch nicht Device Owner (Shell: setActiveAdmin vor setDeviceOwner): weiter Einrichtung.
        setze(nurAdmin)
        geplant.removeFirst().second()
        assertEquals(Einrichtungsstand.EINRICHTUNG, e.stand)
        assertTrue(gelaufen.isEmpty())
        assertEquals("nächste Frist", Einrichtung.NACHFASSEN_MS[1], geplant.single().first)
    }

    @Test
    fun `(ii) SecurityException beim DO-Uebergang - kein Ausfall, Wiederholung bei onEnabled - Erfolg`() {
        val e = einrichtung()
        // Erste Lesung „bereit“, der Schritt wirft, die zweite Lesung sieht noch keinen Device Owner (Wettlauf).
        setze(bereit, nurAdmin)
        val text = e.versuchen("Dienststart")
        assertEquals(Einrichtungsstand.WARTET, e.stand)
        assertTrue(text, text.contains("wartet auf Geräteverwaltung (Benachrichtigungsrecht)"))
        assertTrue("Ausfall trotz fehlendem Device Owner", ablage.stand.je.values.none { it.faellt })
        assertTrue(befunde.isEmpty())
        assertEquals(listOf("recht", "waechter"), gelaufen)
        // onEnabled (Signal ADMIN_AKTIV) mit Device Owner: nur der offene Schritt läuft erneut, jetzt mit Erfolg.
        setze(bereit)
        e.empfangen(Systemereignis(Signal.ADMIN_AKTIV, uhr.wand, uhr.lauf))
        assertEquals(Einrichtungsstand.BEREIT, e.stand)
        assertEquals(listOf("recht", "waechter", "recht"), gelaufen)
        assertTrue(ablage.stand.je.values.none { it.faellt })
        // Spätere Signale (Dienststart, Nachfassen) laufen nicht doppelt.
        geplant.forEach { it.second() }
        assertTrue(e.versuchen("Jetzt prüfen").endsWith("schon gelaufen"))
        assertEquals(3, gelaufen.size)
    }

    @Test
    fun `(iv) echter Fehler mit Device Owner bleibt Ausfall`() {
        gewaehrungWirft = { true }
        setze(bereit)
        val e = einrichtung()
        val text = e.versuchen("Dienststart")
        assertEquals(Einrichtungsstand.BEREIT, e.stand)
        assertTrue(text, text.contains("Benachrichtigungsrecht: Ausfall (SecurityException"))
        val m = ablage.stand.von(Waechter.MELDER)
        assertTrue(m.faellt)
        assertTrue(m.ausfall.orEmpty().startsWith("Benachrichtigungsrecht: SecurityException"))
        assertEquals(Befundart.AUSFALL, befunde.single().art)
        assertTrue("kein Nachfassen bei echtem Fehler", geplant.isEmpty())
    }
}

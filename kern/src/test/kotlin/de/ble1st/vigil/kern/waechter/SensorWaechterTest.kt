package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.ANRUF
import de.ble1st.vigil.kern.ereignis.AUFNAHMEQUELLE
import de.ble1st.vigil.kern.ereignis.BILDSCHIRM
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Meldetexte
import de.ble1st.vigil.kern.ereignis.SEKUNDEN
import de.ble1st.vigil.kern.ereignis.STUMM
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Nachbildung der Sensorwache (`:laufzeit`) für die Tests: Rückrufe als Zustandswechsel mit Zeitpunkt, Bildschirm,
 * Sperre, Anruf, stumm und ein Prozess-Neustart (Anmeldung neu: Beginn unbekannt).
 */
private class Wachenbild(private val welt: WaechterWelt) {
    var kamera = false
    var kameraSeit = welt.uhr.lauf
    var kameraBekannt = true
    var mikrofon = false
    var mikrofonSeit = welt.uhr.lauf
    var mikrofonBekannt = true
    var aus = false
    var ausSeit: Long? = null
    var ausBekannt = true
    var gesperrt = false
    var phaseSeit: Long? = null
    var phaseBekannt = true
    var anruf: Boolean? = false
    var stumm: Boolean? = false
    var silenced = false
    var boot = 7L
    var kameraLesbar = true
    var mikrofonLesbar = true

    /** I-1 (1.1.1): die ersten Kamera-Rückrufe sind da (sonst meldet die Wache „frei“, nicht bereit). */
    var kameraBereit = true

    /** Zahl der Sperrphasen (zum Prüfen „höchstens eine Meldung je Sensor und Phase“). */
    var phaseNr = 0

    private val jetzt: Long get() = welt.uhr.lauf

    fun kamera(an: Boolean) {
        if (an != kamera) {
            kamera = an
            kameraSeit = jetzt
            kameraBekannt = true
        }
    }

    fun mikrofon(an: Boolean) {
        if (an != mikrofon) {
            mikrofon = an
            mikrofonSeit = jetzt
            mikrofonBekannt = true
        }
    }

    /** Bildschirm aus und sofort gesperrt (Ein/Aus-Taste sperrt sofort). */
    fun ausschalten(sperren: Boolean = true) {
        aus = true
        ausSeit = jetzt
        ausBekannt = true
        if (phaseSeit == null) {
            phaseSeit = jetzt
            phaseBekannt = true
            if (sperren) phaseNr++
        }
        if (sperren) gesperrt = true
    }

    /** Bildschirm an, Gerät bleibt gesperrt (Sperrbildschirm). */
    fun einschalten() {
        aus = false
        ausSeit = null
        if (!gesperrt) phaseSeit = null
    }

    fun entsperren() {
        aus = false
        ausSeit = null
        gesperrt = false
        phaseSeit = null
    }

    /** Prozess-Neustart: die Wache meldet sich neu an, jeder Beginn ist unbekannt (ab der Anmeldung). */
    fun prozessNeustart() {
        kameraSeit = jetzt
        kameraBekannt = false
        mikrofonSeit = jetzt
        mikrofonBekannt = false
        if (gesperrt) {
            phaseSeit = jetzt
            phaseBekannt = false
        }
        if (aus) {
            ausSeit = jetzt
            ausBekannt = false
        }
    }

    fun geraeteneustart() {
        boot++
        welt.uhr.lauf = 1_000L
        kamera = false
        mikrofon = false
        kameraSeit = jetzt
        mikrofonSeit = jetzt
        kameraBekannt = false
        mikrofonBekannt = false
        aus = true
        ausSeit = jetzt
        ausBekannt = false
        gesperrt = true
        phaseSeit = jetzt
        phaseBekannt = false
        phaseNr++
    }

    fun lage(): Sensorlage = Sensorlage(
        kamera = Sensorbelegung(
            kamera && kameraBereit, kameraSeit, kameraBekannt,
            listOf(Aufnahmequelle.RUECKKAMERA).filter { kamera && kameraBereit }, bereit = kameraBereit,
        ).takeIf { kameraLesbar },
        mikrofon = Sensorbelegung(
            mikrofon, mikrofonSeit, mikrofonBekannt, listOf(Aufnahmequelle.MIKROFON).filter { mikrofon }, silenced,
        ).takeIf { mikrofonLesbar },
        gesperrt = gesperrt,
        bildschirmAus = aus,
        phaseSeitLaufMs = phaseSeit,
        phaseBekannt = phaseBekannt,
        ausSeitLaufMs = ausSeit,
        ausBekannt = ausBekannt,
        anruf = anruf,
        mikrofonStumm = stumm,
        boot = boot,
    )
}

/**
 * **F-Kamera/Mikrofon bei Sperre (1.1.0):** Grundlinie (TOFU), Entprellung (Kamera 3 s, Mikrofon 15 s), Stufen
 * (Bildschirm aus/an, 2 min), Anruf-Ausnahme, stummgeschaltet milder, Ende nur als Zustandszeile, keine Doppelmeldung
 * je Sensor und Sperrphase – auch nach Prozess- und Geräteneustart (Eigenschaft) –, Ausfall, Wochenzeile, Texte.
 */
class SensorWaechterTest {
    private val welt = WaechterWelt()
    private val wache = Wachenbild(welt)
    private val nachgeprueft = mutableListOf<Long>()
    private var w = neuerWaechter()

    private fun neuerWaechter() = SensorWaechter({ wache.lage() }, welt.umgebung) { nachgeprueft += it }

    private fun weiter(s: Long) = welt.uhr.weiter(s * 1_000L)

    private fun laufen(): Laufbericht = w.laufen()

    /** Grundlinie setzen (erster Lauf), danach ist alles „frei, entsperrt“. */
    private fun grundlinie() {
        laufen()
        welt.befunde.clear()
    }

    private fun meldungen(art: Ereignisart? = null): List<Ereignis> =
        welt.ereignisse.filter { art == null || it.art == art }

    private fun zeilen(): List<String> = welt.zustaende()

    private fun linie(): Grundlinie = welt.linien.g.von(Waechter.SENSOR_BEI_SPERRE)!!

    @Test
    fun `erster Lauf setzt die Grundlinie ohne Meldung - auch bei schon belegtem Mikrofon bei Sperre`() {
        wache.mikrofon(true)
        wache.ausschalten()
        weiter(30)
        assertEquals(0, laufen().ereignisse)
        assertEquals(listOf("Grundlinie gesetzt: Kamera frei, Mikrofon belegt"), zeilen())
        // In derselben Sperrphase meldet die schon übernommene Stufe nicht nach, nur eine Steigerung.
        weiter(10)
        assertEquals(0, laufen().ereignisse)
        weiter(100)
        laufen()
        assertEquals(listOf(Meldestufe.GEFAHR), meldungen().map { it.stufe })
    }

    @Test
    fun `Mikrofon bei Sperre - unter 15 s nichts, ab 15 s WARNUNG, ab 2 min GEFAHR, dann nichts mehr`() {
        grundlinie()
        wache.ausschalten()
        wache.mikrofon(true)
        weiter(10)
        assertEquals(0, laufen().ereignisse)
        assertEquals(5_500L, nachgeprueft.last())
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        val e = meldungen().single()
        assertEquals(Ereignisart.MIKROFON_BEI_SPERRE, e.art)
        assertEquals(Meldestufe.WARNUNG, e.stufe)
        assertEquals(Waechter.SENSOR_BEI_SPERRE.titel, e.quelle)
        assertEquals(
            mapOf(
                BILDSCHIRM to "aus", SEKUNDEN to "15", ANRUF to "nein", STUMM to "nein", AUFNAHMEQUELLE to "Mikrofon",
            ),
            e.nutzlast,
        )
        // Nächste Prüfung zur 2-min-Grenze (120 s + 1 ms seit dem Ausschalten, dazu die Zugabe).
        assertEquals(105_501L, nachgeprueft.last())
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        weiter(46)
        assertEquals(1, laufen().ereignisse)
        val g = meldungen().last()
        assertEquals(Meldestufe.GEFAHR, g.stufe)
        assertEquals("121", g.nutzlast[SEKUNDEN])
        weiter(600)
        assertEquals(0, laufen().ereignisse)
        assertEquals(2, meldungen().size)
        // Ende: nur eine Zustandszeile mit der Dauer, keine Meldung.
        wache.mikrofon(false)
        weiter(1)
        assertEquals(0, laufen().ereignisse)
        assertEquals(
            listOf(
                "Mikrofon bei Sperre: Sitzung beendet nach 12 min 1 s (bei ausgeschaltetem Bildschirm, als Gefahr " +
                    "gemeldet)",
            ),
            zeilen(),
        )
        val s = SensorWaechter.sitzungen(linie()).single()
        assertEquals(Sensor.MIKROFON, s.sensor)
        assertEquals(721L, s.sekunden)
        assertFalse(s.offen)
        assertEquals(Meldestufe.GEFAHR, s.stufe)
    }

    @Test
    fun `Kamera - Bildschirm aus ab 3 s GEFAHR, Bildschirm an nur HINWEIS, Steigerung meldet nach`() {
        grundlinie()
        wache.ausschalten()
        wache.einschalten() // Sperrbildschirm: Doppeldruck auf die Ein/Aus-Taste öffnet die Kamera
        wache.kamera(true)
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        weiter(2)
        laufen()
        assertEquals(Meldestufe.HINWEIS, meldungen().single().stufe)
        assertEquals("an", meldungen().single().nutzlast[BILDSCHIRM])
        assertEquals("Rückkamera", meldungen().single().nutzlast[AUFNAHMEQUELLE])
        assertNull(meldungen().single().nutzlast[STUMM])
        wache.ausschalten()
        weiter(1)
        assertEquals(0, laufen().ereignisse)
        weiter(3)
        laufen()
        val g = meldungen().last()
        assertEquals(Ereignisart.KAMERA_BEI_SPERRE, g.art)
        assertEquals(Meldestufe.GEFAHR, g.stufe)
        assertEquals("aus", g.nutzlast[BILDSCHIRM])
        assertEquals("4", g.nutzlast[SEKUNDEN])
        weiter(60)
        assertEquals(0, laufen().ereignisse)
        assertEquals(2, meldungen().size)
    }

    @Test
    fun `Hotword-Blitz und kurze Systemzugriffe - keine Meldung, keine Zeile, kein Listeneintrag`() {
        grundlinie()
        wache.ausschalten()
        repeat(3) {
            wache.mikrofon(true)
            weiter(2)
            laufen()
            wache.mikrofon(false)
            weiter(30)
            laufen()
        }
        wache.kamera(true)
        weiter(1)
        laufen()
        wache.kamera(false)
        laufen()
        assertTrue(meldungen().isEmpty())
        assertTrue(zeilen().isEmpty())
        assertTrue(SensorWaechter.sitzungen(linie()).isEmpty())
    }

    @Test
    fun `entsperrt zaehlt nichts - Aufnahme vor dem Sperren zaehlt ab dem Sperren, Entsperren beendet die Sitzung`() {
        grundlinie()
        wache.mikrofon(true)
        weiter(600) // zehn Minuten entsperrt aufgenommen (Diktat)
        assertEquals(0, laufen().ereignisse)
        wache.ausschalten()
        weiter(10)
        assertEquals(0, laufen().ereignisse)
        weiter(6)
        laufen()
        assertEquals("16", meldungen().single().nutzlast[SEKUNDEN])
        wache.entsperren()
        weiter(1)
        laufen()
        assertEquals(
            listOf(
                "Mikrofon bei Sperre: Sitzung beendet nach 17 s (bei ausgeschaltetem Bildschirm, als Warnung gemeldet)",
            ),
            zeilen(),
        )
        weiter(600)
        assertEquals(0, laufen().ereignisse)
        assertEquals(1, meldungen().size)
    }

    @Test
    fun `Anruf - nur Mikrofon keine Meldung, danach zaehlt es neu, mit Kamera meldet beides`() {
        grundlinie()
        wache.ausschalten()
        wache.anruf = true
        wache.mikrofon(true)
        weiter(300)
        assertEquals(0, laufen().ereignisse)
        wache.anruf = false
        weiter(1)
        assertEquals(0, laufen().ereignisse) // erster Lauf ohne Anruf: die Zählung beginnt hier
        weiter(10)
        assertEquals(0, laufen().ereignisse)
        weiter(5)
        laufen()
        assertEquals(Meldestufe.WARNUNG, meldungen().single().stufe)
        assertEquals("nein", meldungen().single().nutzlast[ANRUF])
        wache.entsperren()
        laufen()
        val ende = "(bei ausgeschaltetem Bildschirm, während eines Anrufs, als Warnung gemeldet)"
        assertTrue(zeilen().single().endsWith(ende), zeilen().toString())
        // Kamera und Mikrofon während eines Anrufs: kein „nur Mikrofon“ – beide melden.
        wache.ausschalten()
        wache.anruf = true
        wache.kamera(true)
        wache.mikrofon(false)
        wache.mikrofon(true)
        weiter(20)
        laufen()
        val arten = meldungen().drop(1).map { it.art to it.stufe }
        assertEquals(
            listOf(
                Ereignisart.KAMERA_BEI_SPERRE to Meldestufe.GEFAHR,
                Ereignisart.MIKROFON_BEI_SPERRE to Meldestufe.WARNUNG,
            ),
            arten,
        )
        assertTrue(meldungen().drop(1).all { it.nutzlast[ANRUF] == "ja" })
        assertTrue(Meldetexte.fuer(meldungen().last()).text.endsWith("Dabei lief ein Anruf."))
    }

    @Test
    fun `Anruf-Ausnahme - Sitzung steht als nicht gemeldet in der Liste`() {
        grundlinie()
        wache.ausschalten()
        wache.anruf = true
        wache.mikrofon(true)
        weiter(200)
        laufen()
        wache.mikrofon(false)
        laufen()
        assertTrue(meldungen().isEmpty())
        assertEquals(
            listOf("Mikrofon bei Sperre: Sitzung beendet nach 3 min 20 s (bei ausgeschaltetem Bildschirm, während " +
                "eines Anrufs, nicht gemeldet (Anruf))"),
            zeilen(),
        )
        val s = SensorWaechter.sitzungen(linie()).single()
        assertTrue(s.ausnahme && s.anruf == true && s.stufe == null)
    }

    @Test
    fun `stummgeschaltet - Zusatz im Text und eine Stufe milder (WARNUNG wird HINWEIS, GEFAHR wird WARNUNG)`() {
        grundlinie()
        wache.stumm = true
        wache.ausschalten()
        wache.mikrofon(true)
        weiter(16)
        laufen()
        weiter(120)
        laufen()
        assertEquals(listOf(Meldestufe.HINWEIS, Meldestufe.WARNUNG), meldungen().map { it.stufe })
        assertTrue(meldungen().all { it.nutzlast[STUMM] == "ja" })
        val t = Meldetexte.fuer(meldungen().last())
        assertTrue(t.text.endsWith("Das Mikrofon war stummgeschaltet – die App nahm nur Stille auf."), t.text)
        // Ohne Restriktion, aber jede Aufnahme vom System stummgeschaltet (isClientSilenced): ebenso milder.
        wache.entsperren()
        laufen()
        wache.stumm = false
        wache.silenced = true
        wache.ausschalten()
        weiter(16)
        laufen()
        assertEquals(Meldestufe.HINWEIS, meldungen().last().stufe)
        assertEquals("ja", meldungen().last().nutzlast[STUMM])
    }

    @Test
    fun `Bildschirm an und gesperrt - Mikrofon (Assistent) nur HINWEIS`() {
        grundlinie()
        wache.ausschalten()
        wache.einschalten()
        wache.mikrofon(true)
        weiter(30)
        laufen()
        val e = meldungen().single()
        assertEquals(Meldestufe.HINWEIS to "an", e.stufe to e.nutzlast[BILDSCHIRM])
        assertTrue(Meldetexte.fuer(e).text.contains("Sprachassistent am Sperrbildschirm"))
    }

    @Test
    fun `keine Doppelmeldung - neue Sitzung in derselben Phase still, neue Phase meldet wieder`() {
        grundlinie()
        wache.ausschalten()
        wache.mikrofon(true)
        weiter(20)
        laufen()
        wache.mikrofon(false)
        weiter(5)
        laufen()
        wache.mikrofon(true)
        weiter(20)
        laufen()
        assertEquals(1, meldungen().size)
        assertEquals(2, SensorWaechter.sitzungen(linie()).size)
        wache.entsperren()
        laufen()
        wache.ausschalten()
        weiter(20)
        laufen()
        assertEquals(2, meldungen().size)
    }

    /**
     * **I-2 (Feature-Test 1, 1.1.1):** Lauscher mit zwei Runden à 30 s in einer Sperre. Die zweite Sitzung erreicht die
     * schon gemeldete Stufe nicht – bisher gab es für sie keinen Zeitgeber, kein Lauf sah sie über der Schwelle, und
     * `schliessen` verwarf sie (`if (!e.gezaehlt) return`). Jetzt: zweite Endzeile „nicht gemeldet“, zwei Sitzungen in
     * Liste und Wochenzahl, keine zweite Meldung.
     */
    @Test
    fun `I-2 zweite Sitzung derselben Sperrphase unter der gemeldeten Stufe - gezaehlt mit Endzeile, nicht gemeldet`() {
        grundlinie()
        wache.ausschalten()
        wache.mikrofon(true)
        laufen()
        weiter(16)
        assertEquals(1, laufen().ereignisse)
        weiter(14)
        wache.mikrofon(false)
        laufen()
        weiter(10)
        wache.mikrofon(true)
        laufen()
        // Zeitgeber für die Schwelle der zweiten Sitzung (15 s + Zugabe), obwohl ihre Stufe schon gemeldet ist.
        assertEquals(15_500L, nachgeprueft.last())
        // Worst Case: der Zeitgeber kommt nicht – die Sitzung endet ohne Lauf über der Schwelle.
        weiter(30)
        wache.mikrofon(false)
        assertEquals(0, laufen().ereignisse)
        assertEquals(1, meldungen().size)
        assertEquals(
            listOf(
                "Mikrofon bei Sperre: Sitzung beendet nach 30 s (bei ausgeschaltetem Bildschirm, als Warnung gemeldet)",
                "Mikrofon bei Sperre: Sitzung beendet nach 30 s (bei ausgeschaltetem Bildschirm, nicht gemeldet)",
            ),
            zeilen(),
        )
        val liste = SensorWaechter.sitzungen(linie())
        assertEquals(2, liste.size)
        assertTrue(liste.all { it.gezaehlt && !it.offen })
        assertEquals(
            "Sitzungen der letzten 7 Tage: Mikrofon 2× (zusammen 1 min)",
            SensorWaechter.wochenzeile(linie(), welt.uhr.wand),
        )
        // Unter der Schwelle (10 s) bleibt es still: keine Zeile, kein Eintrag.
        weiter(5)
        wache.mikrofon(true)
        laufen()
        weiter(10)
        wache.mikrofon(false)
        laufen()
        assertEquals(2, zeilen().size)
        assertEquals(2, SensorWaechter.sitzungen(linie()).size)
    }

    /**
     * **I-1 (Feature-Test 1, 1.1.1), Kamera:** der Lauf, der die Wache anmeldet, kommt vor den ersten
     * Kamera-Rückrufen (Android stellt sie erst danach über den Hauptfaden zu). Bisher war die Grundlinie dann „Kamera
     * frei“, obwohl die Kamera schon belegt war. Jetzt wartet die erste Grundlinie auf den Ist; die schon belegte
     * Kamera zählt – wie das Mikrofon – ab der Anmeldung (Beginn unbekannt) und meldet erst, wenn sie danach bei Sperre
     * die Schwelle erreicht.
     */
    @Test
    fun `I-1 Lauf vor dem ersten Kamera-Rueckruf - keine Grundlinie, danach Kamera belegt in der Grundlinie`() {
        wache.ausschalten()
        wache.kamera(true)
        wache.prozessNeustart()
        wache.kameraBereit = false
        weiter(1)
        val b = laufen()
        assertEquals(SensorWaechter.NICHT_BEREIT, b.text)
        assertEquals(0, b.ereignisse)
        assertTrue(zeilen().isEmpty())
        assertNull(welt.linien.g.von(Waechter.SENSOR_BEI_SPERRE))
        assertTrue(welt.ausfaelle().isEmpty())
        wache.kameraBereit = true
        weiter(1)
        assertEquals(0, laufen().ereignisse)
        assertEquals(listOf("Grundlinie gesetzt: Kamera belegt, Mikrofon frei"), zeilen())
        // Dieselbe Sitzung, gezählt ab der Anmeldung: GEFAHR erst nach der Schwelle, mit der Dauer seit der Anmeldung.
        weiter(60)
        assertEquals(1, laufen().ereignisse)
        assertEquals(Meldestufe.GEFAHR, meldungen().single().stufe)
        assertEquals("62", meldungen().single().nutzlast[SEKUNDEN])
        assertEquals(1, SensorWaechter.sitzungen(linie()).size)
    }

    /**
     * **I-1 (1.1.1), Prozess-Neustart:** ein Lauf vor den ersten Kamera-Rückrufen („frei“, nicht bereit) beendet die
     * offene Kamera-Sitzung nicht mehr vorzeitig – eine Sitzung, eine Endzeile, keine zweite Meldung.
     */
    @Test
    fun `I-1 Prozess-Neustart - Lauf vor dem Kamera-Rueckruf beendet die offene Sitzung nicht`() {
        grundlinie()
        wache.ausschalten()
        wache.kamera(true)
        weiter(5)
        assertEquals(1, laufen().ereignisse)
        weiter(10)
        wache.prozessNeustart()
        w = neuerWaechter()
        wache.kameraBereit = false
        laufen()
        assertTrue(zeilen().isEmpty())
        wache.kameraBereit = true
        weiter(20)
        assertEquals(0, laufen().ereignisse)
        wache.kamera(false)
        weiter(1)
        laufen()
        assertEquals(1, meldungen().size)
        assertEquals(
            listOf(
                "Kamera bei Sperre: Sitzung beendet nach 35 s (bei ausgeschaltetem Bildschirm, als Gefahr gemeldet)",
            ),
            zeilen(),
        )
    }

    @Test
    fun `Prozess-Neustart - dieselbe Phase und Sitzung, keine zweite Meldung, die 2-min-Grenze bleibt`() {
        grundlinie()
        wache.ausschalten()
        wache.mikrofon(true)
        weiter(20)
        laufen()
        assertEquals(1, meldungen().size)
        weiter(30)
        wache.prozessNeustart()
        w = neuerWaechter()
        assertEquals(0, laufen().ereignisse)
        // 50 s seit dem Ausschalten: die GEFAHR kommt nach weiteren gut 70 s, nicht erst 120 s nach der Anmeldung.
        weiter(71)
        laufen()
        assertEquals(listOf(Meldestufe.WARNUNG, Meldestufe.GEFAHR), meldungen().map { it.stufe })
    }

    @Test
    fun `Geraeteneustart - offene Sitzung endet mit dem Neustart, danach meldet eine neue Sitzung`() {
        grundlinie()
        wache.ausschalten()
        wache.mikrofon(true)
        weiter(20)
        laufen()
        wache.geraeteneustart()
        w = neuerWaechter()
        laufen()
        assertEquals(
            listOf("Mikrofon bei Sperre: Sitzung endete mit dem Neustart, zuletzt nach 20 s (bei ausgeschaltetem " +
                "Bildschirm, als Warnung gemeldet)"),
            zeilen(),
        )
        wache.mikrofon(true)
        weiter(20)
        laufen()
        assertEquals(2, meldungen().size)
    }

    @Test
    fun `Sperrverzoegerung - Bildschirm aus, noch nicht gesperrt, Sensor belegt - Nachpruefung, dann zaehlt ab aus`() {
        grundlinie()
        wache.mikrofon(true)
        wache.ausschalten(sperren = false)
        weiter(2)
        assertEquals(0, laufen().ereignisse)
        assertEquals(4_000L, nachgeprueft.last())
        weiter(4)
        laufen()
        assertEquals(10_000L, nachgeprueft.last())
        wache.gesperrt = true
        weiter(10)
        laufen()
        assertEquals("16", meldungen().single().nutzlast[SEKUNDEN])
        // Ohne belegten Sensor keine Nachprüfung (kein Takt).
        wache.entsperren()
        wache.mikrofon(false)
        laufen()
        nachgeprueft.clear()
        wache.ausschalten(sperren = false)
        laufen()
        assertTrue(nachgeprueft.isEmpty())
    }

    @Test
    fun `nicht lesbar - beide Ausfall, einer Ausfall und der andere wird bewertet`() {
        grundlinie()
        wache.kameraLesbar = false
        wache.mikrofonLesbar = false
        assertEquals("Kamera und Mikrofon nicht lesbar", laufen().ausfall)
        wache.mikrofonLesbar = true
        wache.ausschalten()
        wache.mikrofon(true)
        weiter(20)
        val b = laufen()
        assertEquals("Kamera nicht lesbar", b.ausfall)
        assertEquals(1, meldungen().size)
        welt.linien.wirft = true
        wache.kameraLesbar = true
        assertEquals("Grundlinie nicht lesbar", laufen().ausfall)
    }

    @Test
    fun `Grundlinie nur geschrieben, wenn sie sich aendert`() {
        var schreiben = 0
        val ablage = object : Grundlinienablage {
            override fun lesen(): Grundlinien = welt.linien.g

            override fun schreiben(g: Grundlinien): Result<Unit> {
                schreiben++
                welt.linien.g = g
                return Result.success(Unit)
            }
        }
        val u = Waechterumgebung(ablage, welt.gesundheit, { welt.ereignisse += it }, { welt.befunde += it }, welt.uhr)
        val sw = SensorWaechter({ wache.lage() }, u)
        sw.laufen()
        sw.laufen()
        weiter(60)
        sw.laufen()
        assertEquals(1, schreiben)
    }

    @Test
    fun `Merkmale - Phase und Sitzung lesen sich zurueck, Unlesbares ist kein Eintrag`() {
        val p = Sperrphase(7, 123_456, mapOf(Sensor.MIKROFON to Meldestufe.WARNUNG))
        assertEquals(p, Sperrphase.lesen(p.text))
        assertEquals("b=7|s=123456|a=|k=-|m=W", p.text)
        val aus = p.copy(ausSeitLaufMs = 123_460)
        assertEquals(aus, Sperrphase.lesen(aus.text))
        val e = Sitzungseintrag(
            Sensor.MIKROFON, 1_700_000_000_000, 125, aus = true, anruf = null, stumm = true,
            stufe = Meldestufe.GEFAHR, ausnahme = true,
            quellen = listOf(Aufnahmequelle.MIKROFON, Aufnahmequelle.SPRACHERKENNUNG), gezaehlt = true, offen = false,
            boot = 3, sensorSeitLaufMs = 10, sperrSeitLaufMs = 20, nachAnrufLaufMs = 30,
        )
        assertEquals(e, Sitzungseintrag.lesen(e.text))
        assertEquals("l1700000000000-m", e.listenschluessel)
        assertNull(Sitzungseintrag.lesen("z=x|t=1|d=2"))
        assertNull(Sperrphase.lesen("unsinn"))
    }

    @Test
    fun `Wochenzeile - je Sensor Zahl und Dauer der letzten 7 Tage, sonst keine`() {
        assertNull(SensorWaechter.wochenzeile(null, 0))
        grundlinie()
        assertNull(SensorWaechter.wochenzeile(linie(), welt.uhr.wand))
        wache.ausschalten()
        wache.mikrofon(true)
        weiter(20)
        laufen()
        wache.mikrofon(false)
        laufen()
        wache.kamera(true)
        weiter(5)
        laufen()
        assertEquals(
            "Sitzungen der letzten 7 Tage: Kamera 1× (zusammen 5 s), Mikrofon 1× (zusammen 20 s)",
            SensorWaechter.wochenzeile(linie(), welt.uhr.wand),
        )
        assertNull(SensorWaechter.wochenzeile(linie(), welt.uhr.wand + 8 * 24 * 3_600_000L))
    }

    @Test
    fun `Dauer, Texte, Titel und Reaktionen`() {
        assertEquals(listOf("0 s", "59 s", "1 min", "2 min 5 s", "1 h", "1 h 3 min"),
            listOf(0L, 59L, 60L, 125L, 3_600L, 3_780L).map(SensorWaechter::dauer))
        val k = Ereignis(Ereignisart.KAMERA_BEI_SPERRE, 1, 1, "Q", mapOf(BILDSCHIRM to "aus", SEKUNDEN to "4"))
        val t = Meldetexte.fuer(k)
        assertEquals("Kamera bei Sperre benutzt", t.titel)
        val text = "Eine App hat die Kamera 4 s lang bei gesperrtem Gerät und ausgeschaltetem Bildschirm benutzt."
        assertEquals(text, t.text)
        assertTrue("Datenschutz-Dashboard" in t.wasTun && "Kamera bei Sperre abschalten" in t.wasTun, t.wasTun)
        assertNull(t.detail)
        val m = Ereignis(Ereignisart.MIKROFON_BEI_SPERRE, 1, 1, "Q", mapOf(BILDSCHIRM to "an"))
        val tm = Meldetexte.fuer(m)
        assertEquals("Mikrofon bei Sperre benutzt", tm.titel)
        assertEquals("Eine App hat das Mikrofon bei gesperrtem Gerät benutzt.", tm.text)
        assertTrue("Mikrofon bei Sperre stummschalten" in tm.wasTun && "Mikrofonzugriff" in tm.wasTun, tm.wasTun)
        listOf(Ereignisart.KAMERA_BEI_SPERRE, Ereignisart.MIKROFON_BEI_SPERRE).forEach { a ->
            assertEquals(Reaktionstabelle.GRUNDMENGE, Reaktionstabelle.erlaubt(a))
            assertEquals(setOf(Reaktion(Aktion.MELDEN)), Reaktionstabelle.standard(a))
            assertFalse(Aktion.PAKETE_PAUSIEREN in Reaktionstabelle.erlaubt(a))
        }
    }

    private enum class Schritt {
        KAMERA_AN,
        KAMERA_AUS,
        MIKROFON_AN,
        MIKROFON_AUS,
        BILDSCHIRM_AUS,
        BILDSCHIRM_AN,
        ENTSPERREN,
        ANRUF,
        STUMM,
        KURZ,
        MITTEL,
        LANG,
        PROZESS_NEUSTART,
        GERAETE_NEUSTART,
        OHNE_LAUF,
    }

    /**
     * **Eigenschaft (keine Doppelmeldung):** für jede Folge aus Belegungen, Bildschirm, Sperre, Anruf, stumm, Zeit,
     * ausgelassenen Läufen sowie Prozess- und Geräteneustarts gilt je Sensor und Sperrphase: die Stufen der Meldungen
     * steigen streng (höchstens eine je Stufe), es meldet nur bei gesperrtem Gerät, nie das Mikrofon während eines
     * Anrufs ohne Kamera, GEFAHR nur bei ausgeschaltetem Bildschirm, und der allererste Lauf meldet nie.
     */
    @Test
    fun `Eigenschaft - je Sensor und Sperrphase streng steigende Stufen, auch ueber Neustarts`() = fuerAlle(
        Arb.list(Arb.enum<Schritt>(), 1..40),
        durchlaeufe = 600,
    ) { schritte ->
        val welt = WaechterWelt()
        val wache = Wachenbild(welt)
        var w = SensorWaechter({ wache.lage() }, welt.umgebung)
        val gesehen = mutableMapOf<Pair<Int, Ereignisart>, MutableList<Meldestufe>>()
        w.laufen()
        assertTrue(welt.ereignisse.isEmpty())
        schritte.forEach { s ->
            when (s) {
                Schritt.OHNE_LAUF -> return@forEach
                Schritt.PROZESS_NEUSTART, Schritt.GERAETE_NEUSTART -> {
                    if (s == Schritt.PROZESS_NEUSTART) wache.prozessNeustart() else wache.geraeteneustart()
                    w = SensorWaechter({ wache.lage() }, welt.umgebung)
                }
                else -> schritt(s, wache, welt)
            }
            val vorher = welt.ereignisse.size
            w.laufen()
            welt.ereignisse.drop(vorher).forEach { e ->
                pruefeMeldung(e, wache)
                gesehen.getOrPut(wache.phaseNr to e.art) { mutableListOf() } += e.stufe
            }
        }
        gesehen.forEach { (k, stufen) ->
            stufen.zipWithNext().forEach { (a, b) -> assertTrue(b > a, "$k: $stufen") }
        }
    }

    /**
     * **I-2 (Feature-Test 1, 1.1.1), Eigenschaft:** in **einer** Sperrphase (Bildschirm aus) beliebig viele
     * Mikrofon-Sitzungen beliebiger Dauer, gelaufen wird nur bei Beginn und Ende (kein Zeitgeber – der schlimmste
     * Fall): jede Sitzung ab der Schwelle (15 s) steht mit ihrer genauen Dauer als Endzeile und in der Liste, jede
     * kürzere nicht; die Wochenzahl zählt genau diese.
     */
    @Test
    fun `Eigenschaft I-2 - jede Sitzung ab der Schwelle wird gezaehlt, auch ohne Lauf ueber der Schwelle`() = fuerAlle(
        Arb.list(Arb.long(1L..200L), 1..6),
        Arb.list(Arb.long(1L..30L), 6..6),
        durchlaeufe = 300,
    ) { dauern, pausen ->
        val welt = WaechterWelt()
        val wache = Wachenbild(welt)
        val w = SensorWaechter({ wache.lage() }, welt.umgebung)
        w.laufen()
        welt.befunde.clear()
        wache.ausschalten()
        dauern.forEachIndexed { i, d ->
            wache.mikrofon(true)
            w.laufen()
            welt.uhr.weiter(d * 1_000L)
            wache.mikrofon(false)
            w.laufen()
            welt.uhr.weiter(pausen[i] * 1_000L)
        }
        val erwartet = dauern.filter { it * 1_000L >= SensorBewerter.MIKROFON_MS }
        val enden = welt.zustaende().filter { it.startsWith("Mikrofon bei Sperre: Sitzung beendet nach ") }
        assertEquals(erwartet.map { "nach ${SensorWaechter.dauer(it)} (" }, enden.map { z ->
            "nach " + z.substringAfter(" nach ").substringBefore(" (") + " ("
        }, "$dauern")
        val g = checkNotNull(welt.linien.g.von(Waechter.SENSOR_BEI_SPERRE))
        assertEquals(erwartet.sorted(), SensorWaechter.sitzungen(g).map { it.sekunden }.sorted())
        val woche = SensorWaechter.wochenzeile(g, welt.uhr.wand)
        if (erwartet.isEmpty()) assertNull(woche) else assertTrue(woche!!.contains("Mikrofon ${erwartet.size}×"), woche)
    }

    /** Ein Schritt der Eigenschaft (außer Neustarts und ausgelassenem Lauf) an der Wache bzw. der Uhr. */
    private fun schritt(s: Schritt, wache: Wachenbild, welt: WaechterWelt) {
        when (s) {
            Schritt.KAMERA_AN -> wache.kamera(true)
            Schritt.KAMERA_AUS -> wache.kamera(false)
            Schritt.MIKROFON_AN -> wache.mikrofon(true)
            Schritt.MIKROFON_AUS -> wache.mikrofon(false)
            Schritt.BILDSCHIRM_AUS -> wache.ausschalten()
            Schritt.BILDSCHIRM_AN -> wache.einschalten()
            Schritt.ENTSPERREN -> wache.entsperren()
            Schritt.ANRUF -> wache.anruf = wache.anruf != true
            Schritt.STUMM -> wache.stumm = wache.stumm != true
            Schritt.KURZ -> welt.uhr.weiter(2_000)
            Schritt.MITTEL -> welt.uhr.weiter(16_000)
            Schritt.LANG -> welt.uhr.weiter(125_000)
            else -> Unit
        }
    }

    /** Jede Meldung: nur gesperrt, nie das Mikrofon im Anruf ohne Kamera, GEFAHR nur bei ausgeschaltetem Bildschirm. */
    private fun pruefeMeldung(e: Ereignis, wache: Wachenbild) {
        assertTrue(wache.gesperrt, "Meldung bei entsperrtem Gerät: $e")
        if (e.art == Ereignisart.MIKROFON_BEI_SPERRE) {
            assertFalse(wache.anruf == true && !wache.kamera, "Mikrofon während eines Anrufs: $e")
        }
        if (e.stufe == Meldestufe.GEFAHR) assertTrue(wache.aus, "GEFAHR bei eingeschaltetem Bildschirm: $e")
    }
}

package de.ble1st.vigil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * **W-B1/W-B2 (Emulator-Feature-Test 10, 1.1.10), Regeln ohne Android:** [Wachregel] (Ende, Warten, Anheften, Zeigen),
 * die [Anheftwache] mit virtueller Uhr (Frist, kein Verlängern, kein gleich-noch-einmal-Zeigen, höchstens
 * [Anheftwache.NEU_HOECHSTENS] neue Instanzen, Ende beim Beenden) und die [Anheftpruefung] nach `startLockTask()`.
 */
class KioskwacheTest {
    private val offen = Wachlage(gesperrt = false, aktiv = true, erlaubt = true, flaeche = Flaechenlage.HINTEN)

    private fun schritt(l: Wachlage, seitMs: Long = 0L, neu: Int = 0, zeigenWartet: Boolean = false) =
        Wachregel.schritt(l, seitMs, neu, zeigenWartet)

    @Test
    fun `Regel - endet bei gesperrt, Kiosk aus, Beenden, Frist und unlesbar ohne Freigabe`() {
        assertEquals(Wachschritt.Ende(Wachregel.GESPERRT), schritt(offen.copy(gesperrt = true)))
        assertEquals(Wachschritt.Ende(Wachregel.KIOSK_AUS), schritt(offen.copy(aktiv = false)))
        assertEquals(Wachschritt.Ende(Wachregel.BEENDEN), schritt(offen.copy(beenden = true, gesperrt = false)))
        // Beenden geht vor allem anderen (T-B1: nie wieder anheften, was eben gelöst wurde).
        assertEquals(Wachschritt.Ende(Wachregel.BEENDEN), schritt(offen.copy(beenden = true, notruf = true)))
        assertEquals(Wachschritt.Ende(Wachregel.FRIST), schritt(offen, seitMs = Anheftwache.FRIST_MS))
        assertEquals(Wachschritt.Ende(Wachregel.UNLESBAR), schritt(offen.copy(aktiv = null, erlaubt = false)))
        // K-02: unlesbar, aber Freigabe steht ⇒ weiter (fail-closed).
        assertEquals(Wachschritt.Zeigen, schritt(offen.copy(aktiv = null)))
        // Lock-Task-Zustand unlesbar gilt nicht als gesperrt.
        assertEquals(Wachschritt.Zeigen, schritt(offen.copy(gesperrt = null)))
    }

    @Test
    fun `Regel - wartet bei Notruf-Wahl, Anruf, Sperrbildschirm und fehlender Freigabeliste`() {
        assertEquals(Wachschritt.Warten(Wachregel.NOTRUF), schritt(offen.copy(notruf = true)))
        assertEquals(Wachschritt.Warten(Wachregel.ANRUF), schritt(offen.copy(anruf = true)))
        assertEquals(Wachschritt.Warten(Wachregel.SPERRBILDSCHIRM), schritt(offen.copy(sperrbildschirm = true)))
        assertEquals(Wachschritt.Warten(Wachregel.FREIGABE), schritt(offen.copy(erlaubt = false)))
        // Auch eine vorn liegende Fläche wird bei offener Notruf-Wahl nicht angestoßen.
        val vorn = offen.copy(notruf = true, flaeche = Flaechenlage.VORN)
        assertEquals(Wachschritt.Warten(Wachregel.NOTRUF), schritt(vorn))
    }

    @Test
    fun `Regel - vorn anheften, hinten zeigen, nicht gleich noch einmal, ohne Flaeche hoechstens zwei neue`() {
        assertEquals(Wachschritt.Anheften, schritt(offen.copy(flaeche = Flaechenlage.VORN)))
        assertEquals(Wachschritt.Zeigen, schritt(offen))
        assertEquals(Wachschritt.Warten(Wachregel.KOMMT), schritt(offen, zeigenWartet = true))
        val keine = offen.copy(flaeche = Flaechenlage.KEINE)
        assertEquals(Wachschritt.Zeigen, schritt(keine, neu = Anheftwache.NEU_HOECHSTENS - 1))
        assertEquals(Wachschritt.Warten(Wachregel.KEINE_FLAECHE), schritt(keine, neu = Anheftwache.NEU_HOECHSTENS))
        // Eine lebende Fläche (onNewIntent, keine neue Instanz) darf weiter gezeigt werden.
        assertEquals(Wachschritt.Zeigen, schritt(offen, neu = Anheftwache.NEU_HOECHSTENS))
    }

    /** Die Wache mit virtueller Uhr: [lage] bestimmt der Test, Takte laufen über [laufen]. */
    private class Pruefstand(var lage: Wachlage) {
        var zeit = 0L
        private val faellig = ArrayList<Pair<Long, () -> Unit>>()
        var gezeigt = 0
        var angestossen = 0
        val log = mutableListOf<String>()
        val wache = Anheftwache(
            uhr = { zeit },
            lage = { lage },
            zeigen = { gezeigt++ },
            anheften = { angestossen++ },
            spaeter = { ms, f -> faellig += (zeit + ms) to f },
            melden = { log += "$zeit $it" },
        )

        fun laufen(bisMs: Long, jeTakt: (Pruefstand) -> Unit = {}) {
            while (true) {
                val n = faellig.minByOrNull { it.first }?.takeIf { it.first <= bisMs } ?: break
                faellig.remove(n)
                zeit = n.first
                jeTakt(this)
                n.second()
            }
            zeit = bisMs
        }
    }

    @Test
    fun `Wache - zeigt hoechstens alle ZEIGEN_ABSTAND_MS, endet bei gesperrt, wird nie verlaengert`() {
        val p = Pruefstand(offen)
        assertTrue(p.wache.an("Prozessstart"))
        assertFalse("eine zweite verlängert nicht", p.wache.an("Kiosk-Bildschirm"))
        p.laufen(2_900)
        // Takte bei 0, 500, …, 2500: gezeigt bei 0, 1000, 2000 (die Fläche kam nie nach vorn).
        assertEquals(3, p.gezeigt)
        p.lage = offen.copy(gesperrt = true)
        p.laufen(3_500)
        assertFalse(p.wache.laeuft)
        assertTrue(p.log.toString(), p.log.last().contains("aus (gesperrt"))
        assertTrue("danach eine neue Wache", p.wache.an("pausiert ohne Lock Task"))
    }

    @Test
    fun `Wache - eben gezeigt (Vorlauf, onCreate) - erst nach ZEIGEN_ABSTAND_MS erneut, kein doppelter Start`() {
        val p = Pruefstand(offen.copy(fortsetzungen = 3))
        p.wache.an("Prozessstart", ebenGezeigt = true)
        p.laufen(900)
        assertEquals("nicht gleich ein zweiter Start", 0, p.gezeigt)
        p.laufen(1_100)
        assertEquals("kam sie nicht nach vorn: nach 1 s erneut", 1, p.gezeigt)
        // Kam sie dagegen nach vorn (onResume) und wurde wieder pausiert, sofort.
        val q = Pruefstand(offen.copy(fortsetzungen = 3))
        q.wache.an("Kiosk-Bildschirm", ebenGezeigt = true)
        q.lage = offen.copy(fortsetzungen = 4)
        q.laufen(600)
        assertEquals(1, q.gezeigt)
    }

    @Test
    fun `Wache - kam die Flaeche nach vorn (onResume), darf sie gleich wieder gezeigt werden`() {
        val p = Pruefstand(offen)
        p.wache.an("Prozessstart")
        p.laufen(400)
        assertEquals(1, p.gezeigt)
        // Die Fläche kam nach vorn und wurde wieder pausiert (ein Fremdstart): fortsetzungen geändert.
        p.lage = offen.copy(fortsetzungen = 1)
        p.laufen(600)
        assertEquals(2, p.gezeigt)
    }

    @Test
    fun `Wache - Frist 20 s, dann aus - vorn ohne Lock Task wird angestossen statt gezeigt`() {
        val p = Pruefstand(offen.copy(flaeche = Flaechenlage.VORN))
        p.wache.an("Anheften abgelehnt")
        p.laufen(30_000)
        assertFalse(p.wache.laeuft)
        assertEquals(0, p.gezeigt)
        assertEquals((Anheftwache.FRIST_MS / Anheftwache.TAKT_MS).toInt(), p.angestossen)
        assertTrue(p.log.last(), p.log.last().contains(Wachregel.FRIST))
    }

    @Test
    fun `Wache - Beenden (aus) und Notruf - sofort Schluss bzw kein Zeigen`() {
        val p = Pruefstand(offen)
        p.wache.an("Prozessstart")
        p.laufen(100)
        p.wache.aus(Wachregel.BEENDEN)
        p.laufen(5_000)
        assertEquals(1, p.gezeigt)
        assertFalse(p.wache.laeuft)
        val n = Pruefstand(offen.copy(notruf = true))
        n.wache.an("pausiert ohne Lock Task")
        n.laufen(25_000)
        assertEquals("Notruf-Wahl offen: nie zeigen", 0, n.gezeigt)
        assertEquals("einmal geloggt", 1, n.log.count { it.contains("wartet (${Wachregel.NOTRUF})") })
    }

    @Test
    fun `Wache - ohne lebende Flaeche hoechstens NEU_HOECHSTENS neue Instanzen, Startschleife nie erreicht`() {
        val p = Pruefstand(offen.copy(flaeche = Flaechenlage.KEINE))
        p.wache.an("Prozessstart")
        // Jedes Zeigen ohne lebende Fläche erzeugt (im schlimmsten Fall) eine neue Instanz, die sofort wieder geht.
        p.laufen(25_000) { s ->
            s.lage = s.lage.copy(instanzen = s.gezeigt)
        }
        assertEquals(Anheftwache.NEU_HOECHSTENS, p.gezeigt)
        assertTrue(p.log.toString(), p.log.any { it.contains(Wachregel.KEINE_FLAECHE) })
    }

    @Test
    fun `Eigenschaft - zufaellige Lagen - nie zeigen bei Notruf, Anruf, Sperre, Beenden, Kiosk aus, gesperrt`() {
        val z = Random(1_110)
        repeat(20_000) {
            val l = Wachlage(
                gesperrt = listOf(true, false, null).random(z),
                aktiv = listOf(true, false, null).random(z),
                erlaubt = z.nextBoolean(),
                flaeche = Flaechenlage.entries.random(z),
                beenden = z.nextInt(4) == 0,
                notruf = z.nextInt(4) == 0,
                sperrbildschirm = z.nextInt(6) == 0,
                anruf = z.nextInt(6) == 0,
            )
            val s = Wachregel.schritt(l, z.nextLong(0, 25_000), z.nextInt(0, 4), z.nextBoolean())
            val handelt = s == Wachschritt.Zeigen || s == Wachschritt.Anheften
            val darf = !l.beenden && l.gesperrt != true && l.aktiv != false && l.erlaubt && !l.notruf && !l.anruf &&
                !l.sperrbildschirm
            assertTrue("$l → $s", !handelt || darf)
        }
    }

    @Test
    fun `Anheftpruefung - gesperrt gemeldet, sobald Android LOCKED meldet, sonst nach SCHRITTE abgelehnt`() {
        var zeit = 0L
        val faellig = ArrayDeque<Pair<Long, () -> Unit>>()
        fun laufen() {
            while (faellig.isNotEmpty()) {
                val (t, f) = faellig.removeFirst()
                zeit = t
                f()
            }
        }
        var ergebnis: Pair<Boolean, Long>? = null
        Anheftpruefung({ zeit >= 250 }, { ms, f -> faellig.addLast(zeit + ms to f) }) { ok, ms -> ergebnis = ok to ms }
            .beginnen()
        laufen()
        assertEquals(true to 300L, ergebnis)
        zeit = 0
        Anheftpruefung({ false }, { ms, f -> faellig.addLast(zeit + ms to f) }) { ok, ms -> ergebnis = ok to ms }
            .beginnen()
        laufen()
        assertEquals(false to Anheftpruefung.SCHRITTE * Anheftpruefung.TAKT_MS, ergebnis)
        // Sofort gesperrt (Android sperrte schon beim Start): ohne Warten.
        Anheftpruefung({ true }, { _, _ -> error("kein Warten") }) { ok, ms -> ergebnis = ok to ms }.beginnen()
        assertEquals(true to 0L, ergebnis)
    }
}

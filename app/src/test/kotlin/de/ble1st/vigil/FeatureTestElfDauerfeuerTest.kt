package de.ble1st.vigil

import de.ble1st.vigil.FeatureTestZehnModellTest.Stand
import de.ble1st.vigil.FeatureTestZehnModellTest.Szenario
import de.ble1st.vigil.FeatureTestZehnModellTest.Welt
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * **X-B1 (Emulator-Feature-Test 11, W-15; umgesetzt in 1.1.15): Dauerfeuer von Settings-Starts nach dem Neustart** –
 * im Modell von `FeatureTestZehnModellTest` (Android als Test-Doppel, Vigil mit den echten Klassen [Anheftwache],
 * [Kiosklesung], [Kioskanheftung], [Anheftpruefung]). Die Reproduktion des Testers: `NS w-15 0 1 2 … 12` – 13 ×
 * `am start -n com.android.settings/.Settings`, je eine nach einer Messzeile von `vb1.sh` (Zeilen alle 0,6…0,9 s, das
 * `am start` aus der Shell trifft 0,1…0,45 s später ein; `st/w-15.txt`, `lc/w-15.log`), dabei pausieren die
 * Einstellungen langsam (400…600 ms, `Activity pause timeout` nach 500 ms, `wm_failed_to_pause`).
 *
 * **Ursache (AOSP android15-release):** ein Start der Fläche pausiert die obere Activity und setzt die Fläche erst nach
 * deren Pause fort (`TaskFragment.resumeTopActivity` → `pauseBackTasks` → `startPausing`, Ende mit `completePause` bzw.
 * der Pause-Zeitüberschreitung, `ActivityRecord.PAUSE_TIMEOUT` = 500 ms); `completePause(resumeNext = true)` setzt die
 * **dann** obere Aufgabe fort. Holt ein Fremdstart die Einstellungen in dieser Zeit wieder nach vorn
 * (`wm_task_to_front`, `bringingFoundTaskToFront`), werden sie fortgesetzt; die Fläche ist angelegt
 * (`wm_create_activity`), aber nicht gestartet – und die Sperre beim Start kommt erst in `realStartActivityLocked`.
 * **1.1.15:** `android:resumeWhilePausing="true"` – `startPausing` schließt die Pause sofort ab (`pauseImmediately`),
 * die Fläche startet und ist gesperrt, bevor der nächste Fremdstart eintrifft.
 *
 * Eigenschaft (Ziel des Auftrags): nach der ersten Anlage der Fläche stehen die Einstellungen höchstens [FRIST_MS]
 * ohne Lock Task vorn, die Wache zeigt höchstens [ZEIGEN_HOECHSTENS]-mal erneut, danach nie wieder die Einstellungen,
 * die Bremse löst nie aus. Mit dem Stand von 1.1.10…1.1.14 ([Stand.ALT_1110]) ist das Modell rot (Kontrolle).
 * **Grenze der Nachbildung:** Android ist ein Test-Doppel (Zeiten aus den Mitschnitten); am Emulator zählt die
 * Messung `NS` (Prüfanweisung „Umsetzung in 1.1.15“, Tabelle AD).
 */
class FeatureTestElfDauerfeuerTest {
    /** Die Folge `NS … 0 1 2 … 12`: wann die Fremdstarts bei Android eintreffen (ms ab boot_completed). */
    private fun dauerfeuer(z: Random, streng: Boolean): Szenario {
        var zeile = 0L
        val starts = (0 until ESCAPES).map {
            val ankunft = zeile + z.nextLong(100, 450)
            zeile += z.nextLong(600, 900)
            ankunft
        }
        return Szenario(fremdstarts = starts.sorted(), streng = streng, langePause = true)
    }

    private fun lauf(stand: Stand, saat: Int, streng: Boolean): Welt =
        Welt(stand, Random(saat), dauerfeuer(Random(saat + SAAT_VERSATZ), streng)).ablauf()

    @Test
    fun `X-B1 Dauerfeuer - 1_1_15 hoechstens 2 s Settings vorn nach Anlage der Flaeche, STANDARD und STRENG`() {
        var mitAnlageVorLetztemEscape = 0
        var laengste = 0L
        var meisteGezeigt = 0
        listOf(false, true).forEach { streng ->
            repeat(SAATEN) { saat ->
                val w = lauf(Stand.NEU, saat, streng)
                laengste = maxOf(laengste, w.settingsNachAnlage)
                meisteGezeigt = maxOf(meisteGezeigt, w.wacheGezeigt)
                val t = "Saat $saat${if (streng) " STRENG" else ""}: ${w.protokoll.joinToString(" | ")}"
                assertTrue("angelegt – $t", w.anlageAb != null)
                assertTrue("Settings ${w.settingsNachAnlage} ms nach der Anlage – $t", w.settingsNachAnlage <= FRIST_MS)
                assertTrue("nach LOCKED Settings vorn – $t", !w.settingsNachLocked)
                assertTrue("Wache ${w.wacheGezeigt} × gezeigt – $t", w.wacheGezeigt <= ZEIGEN_HOECHSTENS)
                assertTrue("Bremse – $t", !w.bremseAusgeloest && w.meisteInstanzenIn10s() <= 2)
                assertTrue("am Ende gesperrt – $t", w.gesperrt)
                if (checkNotNull(w.anlageAb) < LETZTER_ESCAPE_FRUEHESTENS) mitAnlageVorLetztemEscape++
            }
        }
        // Das Szenario trifft den Fall des Testers: die Fläche wird mitten im Dauerfeuer angelegt.
        assertTrue("Anlage vor dem letzten Escape: $mitAnlageVorLetztemEscape", mitAnlageVorLetztemEscape > SAATEN)
        println("X-B1 1.1.15: Settings vorn nach der Anlage höchstens $laengste ms, höchstens $meisteGezeigt × gezeigt")
    }

    @Test
    fun `Kontrolle - der Stand von 1_1_10 bis 1_1_14 ist unter Dauerfeuer rot (X-B1 nachgebildet)`() {
        val welten = listOf(false, true).flatMap { streng ->
            List(SAATEN) { saat -> lauf(Stand.ALT_1110, saat, streng) }
        }
        val rot = welten.count { it.settingsNachAnlage > FRIST_MS }
        val laengste = welten.maxOf { it.settingsNachAnlage }
        val vielGezeigt = welten.count { it.wacheGezeigt > ZEIGEN_HOECHSTENS }
        println("X-B1 1.1.14: rot in $rot von ${welten.size}, längste $laengste ms, > 3 × gezeigt in $vielGezeigt")
        // Feature-Test 11: W-15 9,6 s Settings vorn nach der Anlage, 5 × erneut gezeigt; W-17 dieselbe Folge 0,7 s.
        assertTrue("1.1.14 rot in $rot von ${welten.size}", rot > welten.size / 5)
        assertTrue("1.1.14 bis über 5 s ($laengste ms)", laengste > 5_000L)
        assertTrue("1.1.14 mehr als $ZEIGEN_HOECHSTENS × gezeigt in $vielGezeigt Läufen", vielGezeigt > 0)
        // Ohne Dauerfeuer (Folge B) war 1.1.10 im Feature-Test 11 grün – das Modell auch (Rückschritt-Kontrolle).
        val folgeB = listOf(0, 1, 2, 4, 6, 8, 12, 30, 50).map { it * ZEILE_MS }
        repeat(SAATEN) { saat ->
            listOf(Stand.NEU, Stand.ALT_1110).forEach { stand ->
                val w = Welt(stand, Random(saat), Szenario(fremdstarts = folgeB)).ablauf()
                assertTrue("$stand Folge B, Saat $saat: ${w.protokoll}", !w.settingsNachLocked && w.gesperrt)
            }
        }
    }

    private companion object {
        const val SAATEN = 300
        const val SAAT_VERSATZ = 10_000
        const val ESCAPES = 13
        const val ZEILE_MS = 600L

        /** Ziel des Auftrags: höchstens ≈ 2 s Settings vorn nach der Anlage der Fläche. */
        const val FRIST_MS = Kiosklesung.FRIST_MS

        /** Anleitung von 1.1.10 („Wache greift ein“): höchstens 3 × erneut gezeigt. */
        const val ZEIGEN_HOECHSTENS = 3

        /** Frühestmögliche Ankunft des letzten Fremdstarts (12 Zeilen à 600 ms + 100 ms). */
        const val LETZTER_ESCAPE_FRUEHESTENS = 12 * 600L + 100L
    }
}

package de.ble1st.vigil.kern.betrieb

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Selbstprüfung #59 (E-98, **PI-1**) und Absturz-Erfassung #60 (M7). */
class BetriebTest {
    private val release = "AB".repeat(32)
    private val fremd = "CD".repeat(32)

    private val fakten: Arb<Integritaetsfakten> = arbitrary {
        Integritaetsfakten(
            releaseBuild = Arb.boolean().bind(),
            debuggable = Arb.boolean().bind(),
            debugger = Arb.boolean().bind(),
            eigeneSigner = Arb.element(setOf(release), setOf(fremd), setOf(release.lowercase()), emptySet())
                .orNull(0.1).bind(),
            erwartet = Arb.element(release, "", "kein-hash", release.chunked(2).joinToString(":")).bind(),
        )
    }

    @Test
    fun `PI-1 debuggable im Release ist immer GEFAHR, im Debug nie ein Befund zu debuggable oder Debugger`() =
        fuerAlle(fakten) { f ->
            val e = Integritaet.pruefen(f)
            if (f.releaseBuild && f.debuggable) {
                assertEquals(Meldestufe.GEFAHR, e.stufe) { "$f → $e" }
                assertTrue(e.befunde.any { it.stufe == Meldestufe.GEFAHR && "debuggable" in it.text })
            }
            if (!f.releaseBuild) {
                // C-15: nur ein debuggable Build mit gültig hinterlegtem Release-Fingerabdruck wird markiert.
                val markiert = f.debuggable && Integritaet.normalisieren(f.erwartet) != null
                if (markiert) {
                    assertEquals(Meldestufe.WARNUNG, e.stufe) { "$f → $e" }
                    assertTrue(e.befunde.single().text.contains("Debug-Build")) { "$f → $e" }
                } else {
                    assertTrue(e.befunde.isEmpty()) { "$f → $e" }
                }
                assertTrue(e.signatur != Signaturstatus.FREMD && e.signatur != Signaturstatus.PASST)
            }
            if (f.releaseBuild && e.signatur == Signaturstatus.FREMD) assertEquals(Meldestufe.GEFAHR, e.stufe)
        }

    @Test
    fun `E-98 Signaturvergleich im Release`() {
        fun s(signer: Set<String>?, erwartet: String) =
            Integritaet.pruefen(Integritaetsfakten(true, false, false, signer, erwartet)).signatur
        assertEquals(Signaturstatus.PASST, s(setOf(release), release))
        assertEquals(Signaturstatus.PASST, s(setOf(release.lowercase()), release.chunked(2).joinToString(":")))
        assertEquals(Signaturstatus.FREMD, s(setOf(fremd), release))
        assertEquals(Signaturstatus.KEIN_FINGERABDRUCK, s(setOf(release), ""))
        assertEquals(Signaturstatus.UNGUELTIG_HINTERLEGT, s(setOf(release), "1234"))
        assertEquals(Signaturstatus.UNLESBAR, s(null, release))
        val d = Integritaet.pruefen(Integritaetsfakten(false, true, true, setOf(release), ""))
        assertEquals(Signaturstatus.KEIN_FINGERABDRUCK, d.signatur)
        assertNull(d.stufe)
        assertEquals("kein Release-Fingerabdruck hinterlegt", d.text)
        val debugger = Integritaet.pruefen(Integritaetsfakten(true, false, true, setOf(release), release))
        assertEquals(Meldestufe.WARNUNG, debugger.stufe)
        assertEquals("AB:AB:AB:AB … AB:AB:AB:AB", Integritaet.kurz(release))
    }

    @Test
    fun `C-15 Debug-Build mit Release-Fingerabdruck wird markiert, ohne Fingerabdruck oder nicht debuggable nicht`() {
        val markiert = Integritaet.pruefen(Integritaetsfakten(false, true, false, setOf(release), release))
        assertEquals(Meldestufe.WARNUNG, markiert.stufe)
        assertEquals(Signaturstatus.NICHT_GEPRUEFT, markiert.signatur)
        assertTrue(markiert.text.contains("Debug-Build (debuggable)")) { markiert.text }
        // r8test: debug-signiert, aber nicht debuggable – kein Debug-Receiver, keine Markierung
        assertNull(Integritaet.pruefen(Integritaetsfakten(false, false, false, setOf(release), release)).stufe)
        // ohne hinterlegten Fingerabdruck (Entwicklungsrechner) keine Markierung
        assertNull(Integritaet.pruefen(Integritaetsfakten(false, true, false, setOf(release), "")).stufe)
        // im Release bleibt debuggable eine GEFAHR, und die Markierung kommt nicht doppelt
        val rel = Integritaet.pruefen(Integritaetsfakten(true, true, false, setOf(release), release))
        assertEquals(Meldestufe.GEFAHR, rel.stufe)
        assertEquals(1, rel.befunde.size)
    }

    private fun ende(grund: Int, zeit: Long, status: Int = 0) = Prozessende(grund, status, zeit, 7, "x")

    @Test
    fun `Prozessenden - je Ende einmal, Marke, harmlose ohne Zeile, Mitteilung entprellt 24 h`() {
        val enden = listOf(
            ende(Prozessenden.GRUND_CRASH, 100),
            ende(Prozessenden.GRUND_ANR, 200),
            ende(1, 300), // EXIT_SELF – harmlos
            ende(Prozessenden.GRUND_SIGNALED, 400, status = 9), // SIGKILL – harmlos
            ende(Prozessenden.GRUND_SIGNALED, 500, status = 11), // SIGSEGV
        )
        val a = Prozessenden.auswerten(enden, null, null, 1_000)
        assertEquals(listOf(Endeart.ABSTURZ, Endeart.ANR, Endeart.ABSTURZ_SIGNAL), a.meldungen.map { it.art })
        assertEquals(500L, a.neueMarke)
        assertTrue(a.melden)
        val wieder = Prozessenden.auswerten(enden, a.neueMarke, 1_000, 2_000)
        assertTrue(wieder.meldungen.isEmpty())
        assertFalse(wieder.melden)
        val neu = enden + ende(Prozessenden.GRUND_CRASH, 600)
        assertFalse(Prozessenden.auswerten(neu, 500, 1_000, 1_000 + Prozessenden.ENTPRELLUNG_MS - 1).melden)
        assertTrue(Prozessenden.auswerten(neu, 500, 1_000, 1_000 + Prozessenden.ENTPRELLUNG_MS).melden)
        assertFalse(Prozessenden.auswerten(listOf(ende(Prozessenden.GRUND_LOW_MEMORY, 9)), null, null, 10).melden)
    }

    @Test
    fun `Prozessenden - hoechstens 10 je Start, kein Stacktrace im Text, versionCode aus der Zusammenfassung`() {
        val viele = (1..15).map { ende(Prozessenden.GRUND_CRASH, it.toLong()) }
        val a = Prozessenden.auswerten(viele, null, null, 100)
        assertEquals(Prozessenden.MAX_JE_START, a.meldungen.size)
        assertEquals(5, a.ausgelassen)
        val stack = "java.lang.IllegalStateException: kaputt\n\tat de.ble1st.vigil.X.y(X.kt:1)\n\tat a.b.c"
        val t = Endemeldung(Prozessende(Prozessenden.GRUND_CRASH, 0, 1, null, stack), Endeart.ABSTURZ).text("heute")
        assertFalse(t.contains("\tat ") || t.contains("X.kt")) { t }
        assertTrue(t.contains("versionCode unbekannt"))
        assertEquals(7L, Prozessenden.versionAus(Prozessenden.zusammenfassung(7)))
        assertNull(Prozessenden.versionAus("x".toByteArray()))
        assertTrue(Prozessenden.kuerzen("a".repeat(500)).length <= Prozessenden.BESCHREIBUNG_MAX)
    }
}

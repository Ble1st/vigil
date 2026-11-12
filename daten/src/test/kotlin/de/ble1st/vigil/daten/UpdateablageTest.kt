package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.Betriebsspeicher
import de.ble1st.vigil.daten.update.Updateablage
import de.ble1st.vigil.daten.update.Updatemarken
import de.ble1st.vigil.kern.update.Kopie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

/** M7: Datei-Roundtrips der Update-Ablage (Kopie, Hash 1, Obergrenze), der Update-Marken und der Betriebsmarken. */
class UpdateablageTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun sha(b: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02X".format(it) }

    @Test
    fun `Kopie mit Hash 1, erneuter Hash gleich, veraenderte Kopie anderer Hash, verwerfen`() {
        val a = Updateablage(File(tmp.root, "selbstupdate"))
        val inhalt = ByteArray(200_000) { (it % 251).toByte() }
        val k = a.kopieren(inhalt.inputStream(), 1_000_000)
        assertEquals(Kopie.Kopiert(inhalt.size.toLong(), sha(inhalt)), k)
        assertEquals(sha(inhalt), a.hash())
        a.datei.appendBytes(byteArrayOf(1))
        assertFalse(sha(inhalt) == a.hash())
        a.verwerfen()
        assertFalse(a.datei.exists())
        assertNull(a.hash())
    }

    /**
     * Fehlertestläufe 12.11.2026: die Ablage übernimmt eine lokale Kopie aus `:app/Dateieingang` per Umbenennen (kein
     * zweites Kopieren, kein zweites Lesen auf dem Strang); Hash 1 ist der beim Kopieren mitgerechnete. Größe weicht
     * ab ⇒ unlesbar, zu groß ⇒ verworfen, fehlt ⇒ unlesbar; die Eingangsdatei ist danach in jedem Fall weg.
     */
    @Test
    fun `uebernehmen - Umbenennen mit mitgerechnetem Hash, Groesse, Obergrenze, fehlende Datei`() {
        val a = Updateablage(File(tmp.root, "selbstupdate"))
        val eingang = File(tmp.root, "eingang").apply { mkdirs() }
        val inhalt = ByteArray(150_000) { (it % 241).toByte() }
        val e1 = File(eingang, "update-1.teil").apply { writeBytes(inhalt) }
        val k = a.uebernehmen(e1, inhalt.size.toLong(), sha(inhalt), 1_000_000)
        assertEquals(Kopie.Kopiert(inhalt.size.toLong(), sha(inhalt)), k)
        assertFalse(e1.exists())
        assertEquals(sha(inhalt), a.hash())
        val e2 = File(eingang, "update-2.teil").apply { writeBytes(inhalt) }
        assertEquals(Kopie.Unlesbar, a.uebernehmen(e2, inhalt.size + 1L, sha(inhalt), 1_000_000))
        assertFalse(e2.exists())
        assertFalse(a.datei.exists())
        val e3 = File(eingang, "update-3.teil").apply { writeBytes(inhalt) }
        assertEquals(Kopie.ZuGross, a.uebernehmen(e3, inhalt.size.toLong(), sha(inhalt), 1_000))
        assertFalse(e3.exists())
        assertEquals(Kopie.Unlesbar, a.uebernehmen(null, 0L, null, 1_000))
        assertEquals(Kopie.Unlesbar, a.uebernehmen(File(eingang, "fehlt.teil"), 1L, "AB", 1_000))
    }

    @Test
    fun `zu grosse Quelle wird nicht ganz gelesen und hinterlaesst keine Kopie, unlesbar ohne Strom`() {
        val a = Updateablage(File(tmp.root, "selbstupdate"))
        assertEquals(Kopie.ZuGross, a.kopieren(ByteArray(2_000).inputStream(), 1_000))
        assertFalse(a.datei.exists())
        assertEquals(Kopie.Unlesbar, a.kopieren(null, 1_000))
        val kaputt = object : java.io.InputStream() {
            override fun read(): Int = throw java.io.IOException("weg")
        }
        assertEquals(Kopie.Unlesbar, a.kopieren(kaputt, 1_000))
        assertFalse(a.datei.exists())
    }

    @Test
    fun `Update-Marken - gestartet, Ergebnis einmal je Session und Status, ueberlebt einen neuen Speicher`() {
        val datei = File(tmp.root, "zustand/update.json")
        val m = Updatemarken(datei)
        assertEquals(Updatemarken.UpdateForm(), m.lesen().getOrThrow())
        m.gestartet(42, 8, 1_000).getOrThrow()
        val e = Updatemarken.Ergebnisform(42, "ERFOLG", 8, "installiert", 2_000)
        assertTrue(m.ergebnis(e).getOrThrow())
        assertFalse(Updatemarken(datei).ergebnis(e).getOrThrow())
        val neu = Updatemarken(datei).lesen().getOrThrow()
        assertNull(neu.offen)
        assertEquals(8L, neu.zielVersionCode)
        // N2: die gespeicherte Marke trägt den Session-Start (Dedup-Kennung), nicht den Aufrufer-Wert.
        assertEquals(e.copy(startWandMs = 1_000), neu.letztes)
    }

    @Test
    fun `Ergebnis-Dedup nutzt Session-ID + Status + Session-Start (Bugfind N2)`() {
        val datei = File(tmp.root, "zustand/update2.json")
        val m = Updatemarken(datei)
        // Erste Session (ID 7, Start 1.000): FEHLGESCHLAGEN wird abgelegt, Wiederholung ist Duplikat.
        m.gestartet(7, 9, 1_000).getOrThrow()
        val e1 = Updatemarken.Ergebnisform(7, "FEHLGESCHLAGEN", 9, "kaputt", 2_000)
        assertTrue(m.ergebnis(e1).getOrThrow())
        assertFalse("gleiches Ergebnis ist ein Duplikat", m.ergebnis(e1).getOrThrow())
        // Neustart: Session-IDs beginnen wieder niedrig – ein neues FEHLGESCHLAGEN mit recycelter ID,
        // aber anderem Session-Start darf nicht unterschlagen werden.
        m.gestartet(7, 9, 5_000).getOrThrow()
        val e2 = Updatemarken.Ergebnisform(7, "FEHLGESCHLAGEN", 9, "immer noch kaputt", 6_000)
        assertTrue("neue Session mit recycelter ID ist kein Duplikat", m.ergebnis(e2).getOrThrow())
        assertEquals(e2.copy(startWandMs = 5_000), Updatemarken(datei).lesen().getOrThrow().letztes)
        assertFalse("in derselben Session bleibt es ein Duplikat", m.ergebnis(e2).getOrThrow())
    }

    @Test
    fun `Betriebsmarken - Roundtrip, hoechstens 10 Enden, unlesbar ist Fehler`() {
        val datei = File(tmp.root, "zustand/betrieb.json")
        val b = Betriebsspeicher(datei)
        b.aendern { it.copy(exitMarke = 5, enden = (1..15).map { n -> "Ende $n" }, integritaetGemeldet = "x") }
            .getOrThrow()
        val neu = Betriebsspeicher(datei).lesen().getOrThrow()
        assertEquals(5L, neu.exitMarke)
        assertEquals((6..15).map { "Ende $it" }, neu.enden)
        assertEquals("x", neu.integritaetGemeldet)
        datei.writeText("kaputt")
        assertTrue(Betriebsspeicher(datei).lesen().isFailure)
    }
}

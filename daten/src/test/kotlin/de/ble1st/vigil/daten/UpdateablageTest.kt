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
        assertEquals(e, neu.letztes)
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

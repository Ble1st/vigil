package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.export.Exporteur
import de.ble1st.vigil.daten.export.Exportleser
import de.ble1st.vigil.daten.speicher.ExportSpeicher
import de.ble1st.vigil.kern.bericht.Erinnerungsstand
import de.ble1st.vigil.kern.protokoll.Exportformat
import de.ble1st.vigil.kern.protokoll.Exportpruefung
import de.ble1st.vigil.kern.protokoll.Exporturteil
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Praefixbefund
import de.ble1st.vigil.kern.protokoll.Signaturbefund
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** M6 Dl. 2: signierter Export als Datei-Roundtrip (Lehre M5-D2: echte Dateien, echtes ZIP). */
class ExportDateiTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun export(w: ProtokollWelt): ByteArray {
        val aus = ByteArrayOutputStream()
        val b = Exporteur(w.datei, w.schluessel).schreiben(aus, """{"v":1}""".toByteArray(), 42L).getOrThrow()
        assertTrue(b.signiert)
        return aus.toByteArray()
    }

    private fun zip(dateien: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z ->
            dateien.forEach { (n, b) ->
                z.putNextEntry(ZipEntry(n))
                z.write(b)
                z.closeEntry()
            }
        }
    }.toByteArray()

    @Test
    fun `Export schreiben, als ZIP lesen, pruefen - intakt, signiert, Praefix`() {
        val w = ProtokollWelt(File(tmp.root, "protokoll"))
        w.schreiben(12)
        val dateien = Exportleser.lesen(ByteArrayInputStream(export(w))).getOrThrow()
        assertEquals(
            setOf("protokoll.jsonl", "kopf.json", "lagebericht.json", "manifest.json", "signatur.json"),
            dateien.keys,
        )
        val b = Exportpruefung.pruefen(dateien, w.schluessel, w.datei.zeilen())
        assertEquals(Exporturteil.INTAKT, b.urteil)
        assertEquals(Signaturbefund.GUELTIG, b.signatur)
        assertEquals(Praefixbefund.Teil(12), b.praefix)
        // Weitere Zeilen: weiterhin Präfix.
        w.schreiben(5)
        assertEquals(Praefixbefund.Teil(12), Exportpruefung.pruefen(dateien, w.schluessel, w.datei.zeilen()).praefix)
    }

    @Test
    fun `ein Byte in einer Protokollzeile des ZIP veraendert - BRUCH (V-M6-05)`() {
        val w = ProtokollWelt(File(tmp.root, "protokoll"))
        w.schreiben(6)
        val dateien = Exportleser.lesen(ByteArrayInputStream(export(w))).getOrThrow().toMutableMap()
        val roh = dateien.getValue(Exportformat.PROTOKOLL).copyOf()
        val i = (roh.size / 2 until roh.size).first { roh[it] == 'n'.code.toByte() }
        roh[i] = 'm'.code.toByte()
        dateien[Exportformat.PROTOKOLL] = roh
        val gelesen = Exportleser.lesen(ByteArrayInputStream(zip(dateien))).getOrThrow()
        val b = Exportpruefung.pruefen(gelesen, w.schluessel, w.datei.zeilen())
        assertEquals(Exporturteil.BRUCH, b.urteil)
        assertTrue(b.kette is Kettenbefund.Bruch)
    }

    @Test
    fun `Archiv - Kette verschoben, schreibgeschuetzt, Datei leer, Archiv im Export`() {
        val w = ProtokollWelt(File(tmp.root, "protokoll"))
        w.schreiben(4)
        val ziel = w.datei.archivieren("kette-20261008-120000").getOrThrow()
        assertTrue(ziel.isFile && !ziel.canWrite())
        assertTrue(w.datei.leer())
        assertEquals(null, w.datei.kopf())
        assertEquals(
            listOf("kette-20261008-120000.jsonl", "kette-20261008-120000.kopf.json"),
            w.datei.archive().map { it.name },
        )
        assertTrue(w.datei.archivieren("kette-20261008-120000").isFailure)
        assertTrue(w.datei.archivieren("../x").isFailure)
        w.schreiben(2)
        val dateien = Exportleser.lesen(ByteArrayInputStream(export(w))).getOrThrow()
        assertTrue("archiv/kette-20261008-120000.jsonl" in dateien.keys)
        val b = Exportpruefung.pruefen(dateien, w.schluessel, w.datei.zeilen())
        assertEquals(Exporturteil.INTAKT, b.urteil)
        assertEquals(Kettenbefund.Intakt(4), b.archive.single().verkettung)
    }

    @Test
    fun `Leser lehnt Ordner und Nicht-ZIP ab`() {
        val doppelt = ByteArrayOutputStream().also { o ->
            ZipOutputStream(o).use { z ->
                repeat(2) {
                    z.putNextEntry(ZipEntry(if (it == 0) "a/" else "a/x"))
                    z.closeEntry()
                }
            }
        }.toByteArray()
        assertTrue(Exportleser.lesen(ByteArrayInputStream(doppelt)).isFailure)
        assertTrue(Exportleser.lesen(ByteArrayInputStream("kein zip".toByteArray())).isFailure)
    }

    @Test
    fun `ExportSpeicher - merken zaehlt, Erinnerung bleibt, alte Datei lesbar`() {
        val f = File(tmp.root, "export.json")
        f.writeText("""{"v":1,"letzterExportWandMs":5}""")
        val s = ExportSpeicher(f)
        assertEquals(5L, s.letzterExportWandMs())
        assertEquals(0, s.stand()!!.exporte)
        s.merken(10L, 7L).getOrThrow()
        s.erinnert(Erinnerungsstand("alt:10", 11L)).getOrThrow()
        s.merken(20L, 9L).getOrThrow()
        val neu = ExportSpeicher(f).stand()!!
        assertEquals(20L, neu.letzterExportWandMs)
        assertEquals(2, neu.exporte)
        assertEquals(9L, neu.bisN)
        assertEquals(Erinnerungsstand("alt:10", 11L), neu.erinnerung)
        assertFalse(f.readText().contains("pin"))
    }
}

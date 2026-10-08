package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.protokoll.Auswegergebnis
import de.ble1st.vigil.daten.protokoll.DatenStart
import de.ble1st.vigil.daten.protokoll.Schluesselausweg
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.daten.schluessel.Schluesselquelle
import de.ble1st.vigil.daten.schluessel.Schluesselvorgabe
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenpruefung
import de.ble1st.vigil.kern.protokoll.Schluesselwechsel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** E-38 (M6 Dl. 2) mit einer Fake-Schlüsselquelle über echten Dateien – Eigenschaft PX-3. */
class SchluesselauswegTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private class Quelle : Schluesselquelle {
        val schluessel = mutableMapOf<String, SecretKey>()
        var erzeugt = 0

        override fun vorhanden(alias: String): SecretKey? = schluessel[alias]

        override fun erzeugen(vorgabe: Schluesselvorgabe): SecretKey {
            erzeugt++
            return KeyGenerator.getInstance("HmacSHA256").generateKey().also { schluessel[vorgabe.alias] = it }
        }

        override fun loeschen(alias: String) {
            schluessel.remove(alias)
        }
    }

    private fun welt(q: Quelle): Pair<ProtokollWelt, Schluesselausweg> {
        val verzeichnis = File(tmp.root, "protokoll")
        lateinit var w: ProtokollWelt
        w = ProtokollWelt(verzeichnis, KeystoreProtokollSchluessel(q) { w.datei.leer() })
        return w to Schluesselausweg(w.protokoll, { q.loeschen(KeystoreProtokollSchluessel.ALIAS) }, w.uhr)
    }

    @Test
    fun `nicht noetig, solange der Schluessel rechnet oder das Protokoll leer ist - nichts angefasst`() {
        val q = Quelle()
        val (w, ausweg) = welt(q)
        assertFalse(ausweg.noetig())
        w.schreiben(3)
        assertEquals(Auswegergebnis.NichtNoetig, ausweg.ausfuehren())
        assertEquals(Kettenbefund.Intakt(3), w.protokoll.pruefen())
        assertTrue(w.datei.archive().isEmpty())
    }

    /**
     * PX-3: Nach dem Schlüsselverlust und dem Ausweg ist die neue Kette INTAKT (auch nach weiteren Zeilen und einem
     * Neustart), ihre erste Zeile ist der Vermerk und verweist auf den letzten Hash der alten Kette; die alte Kette
     * liegt unverändert im Archiv (nur Verkettung prüfbar).
     */
    @Test
    fun `PX-3 neue Kette intakt, Vermerk verweist auf den letzten alten Hash, alte Kette archiviert`() {
        listOf(1, 2, 7, 40).forEach { anzahl ->
            tmp.root.listFiles()?.forEach { it.deleteRecursively() }
            val q = Quelle()
            val (w, ausweg) = welt(q)
            w.schreiben(anzahl)
            val alt = w.datei.zeilen()
            val altHash = Kette.hash(Kette.lesen(alt.last())!!)
            q.schluessel.clear() // Schlüssel verloren
            assertTrue(w.protokoll.pruefen() is Kettenbefund.Unpruefbar)
            assertTrue(w.protokoll.eintragen(w.eintrag("geht nicht")).isFailure) // E-29: nicht schreibbar
            assertTrue(ausweg.noetig())

            val e = ausweg.ausfuehren() as Auswegergebnis.Neu
            assertEquals(anzahl, e.alt.zeilen)
            assertEquals(anzahl.toLong(), e.alt.letzteN)
            assertEquals(altHash, e.alt.letzterHash)
            assertFalse(ausweg.noetig())
            w.schreiben(5)
            assertEquals(Kettenbefund.Intakt(6), w.protokoll.pruefen())
            assertEquals(Kettenbefund.Intakt(6), DatenStart(w.protokoll, w.uhr).pruefen().nachher)
            val erste = Kette.lesen(w.datei.zeilen().first())!!
            assertEquals(1L, erste.n)
            assertEquals(altHash, Schluesselwechsel.letzterHash(erste))
            // Archiv: Bytes unverändert, schreibgeschützt, Verkettung ohne Schlüssel intakt.
            val archiv = w.datei.archive().first { it.name.endsWith(".jsonl") }
            assertEquals(alt, archiv.readLines())
            assertFalse(archiv.canWrite())
            val kopf = w.datei.archive().first { it.name.endsWith(".kopf.json") }
            assertTrue(kopf.readText().contains(altHash))
            assertEquals(Kettenbefund.Intakt(anzahl), Kettenpruefung.pruefen(alt, Kettenkopf(anzahl.toLong(), altHash)))
        }
    }

    @Test
    fun `zweiter Ausweg am selben Tag bekommt einen eigenen Archivnamen`() {
        val q = Quelle()
        val (w, ausweg) = welt(q)
        repeat(2) {
            w.schreiben(2)
            q.schluessel.clear()
            assertTrue(ausweg.ausfuehren() is Auswegergebnis.Neu)
        }
        assertEquals(4, w.datei.archive().size)
    }
}

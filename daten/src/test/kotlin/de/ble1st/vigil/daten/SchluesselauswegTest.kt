package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.protokoll.Auswegergebnis
import de.ble1st.vigil.daten.protokoll.DatenStart
import de.ble1st.vigil.daten.protokoll.Schluesselausweg
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.daten.schluessel.Schluesselquelle
import de.ble1st.vigil.daten.schluessel.Schluesselvorgabe
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenpruefung
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.protokoll.Schluesselwechsel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.Key
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** E-38/E-45 (M6 Dl. 2, 0.9.3), Fake-Schlüsselquelle über echten Dateien – PX-3 und E-45-Migration. */
class SchluesselauswegTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private class Quelle : Schluesselquelle {
        val paare = mutableMapOf<String, KeyPair>()
        val hmac = mutableMapOf<String, SecretKey>()
        var erzeugt = 0

        override fun vorhanden(alias: String): Key? = paare[alias]?.private ?: hmac[alias]

        override fun oeffentlich(alias: String): PublicKey? = paare[alias]?.public

        override fun erzeugen(vorgabe: Schluesselvorgabe): Key {
            erzeugt++
            return if (vorgabe.paar) {
                KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
                    .also { paare[vorgabe.alias] = it }.private
            } else {
                KeyGenerator.getInstance("HmacSHA256").generateKey().also { hmac[vorgabe.alias] = it }
            }
        }

        override fun loeschen(alias: String) {
            paare.remove(alias)
            hmac.remove(alias)
        }
    }

    private fun welt(q: Quelle): Pair<ProtokollWelt, Schluesselausweg> {
        val verzeichnis = File(tmp.root, "protokoll")
        lateinit var w: ProtokollWelt
        w = ProtokollWelt(verzeichnis, KeystoreProtokollSchluessel(q) { w.datei.leer() })
        // Wie in :daten/Daten: der Ausweg löscht den alten HMAC- und den Signaturschlüssel.
        val ausweg = Schluesselausweg(
            w.protokoll,
            {
                q.loeschen(KeystoreProtokollSchluessel.ALIAS_ALT)
                q.loeschen(KeystoreProtokollSchluessel.ALIAS)
            },
            w.uhr,
        )
        return w to ausweg
    }

    /** Eine Alt-Kette (vor E-45): Zeilen mit `mac` statt `sig`, verkettet über [Kette.hash]. */
    private fun legacyZeilen(anzahl: Int): Pair<List<String>, Kettenkopf> {
        var prev = Kette.ANFANG
        val zeilen = (1..anzahl).map { n ->
            val z = Kettenzeile(
                n.toLong(), 1_000L + n, 10L + n, Eintragstyp.REAKTION.name, "alt $n", prev,
                mac = java.util.Base64.getEncoder().encodeToString(ByteArray(32) { n.toByte() }),
            )
            prev = Kette.hash(z)
            Kette.text(z)
        }
        return zeilen to Kettenkopf(anzahl.toLong(), prev)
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
            q.loeschen(KeystoreProtokollSchluessel.ALIAS) // Schlüssel verloren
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

    /**
     * **E-45:** Altzustand nach dem Update auf 0.9.3 – HMAC-Schlüssel (`vigil_protokoll_mac`) und eine Kette mit
     * `mac`-Zeilen, aber kein Signaturschlüssel. Der Ausweg archiviert die alte Kette unverändert, löscht den
     * HMAC-Schlüssel und beginnt die neue Kette signiert (`sig`) mit dem Vermerk.
     */
    @Test
    fun `E-45 Migration - HMAC-Kette archiviert und HMAC-Schluessel geloescht, neue Kette signiert`() {
        val q = Quelle()
        val (w, ausweg) = welt(q)
        q.hmac[KeystoreProtokollSchluessel.ALIAS_ALT] = KeyGenerator.getInstance("HmacSHA256").generateKey()
        val (altZeilen, altKopf) = legacyZeilen(5)
        w.datei.ersetzen(altZeilen).getOrThrow()
        w.datei.kopfSetzen(altKopf).getOrThrow()

        assertTrue(w.protokoll.pruefen() is Kettenbefund.Unpruefbar) // Signaturschlüssel fehlt
        assertTrue(w.protokoll.eintragen(w.eintrag("geht nicht")).isFailure) // E-29: nicht schreibbar
        assertTrue(ausweg.noetig())

        val e = ausweg.ausfuehren() as Auswegergebnis.Neu
        assertEquals(5, e.alt.zeilen)
        assertEquals(5L, e.alt.letzteN)
        assertEquals(altKopf.hash, e.alt.letzterHash)
        assertFalse(ausweg.noetig())
        assertTrue(KeystoreProtokollSchluessel.ALIAS in q.paare) // neues ECDSA-Paar erzeugt
        assertFalse(KeystoreProtokollSchluessel.ALIAS_ALT in q.hmac) // alter HMAC-Schlüssel weg

        val erste = Kette.lesen(w.datei.zeilen().first())!!
        assertEquals(1L, erste.n)
        assertNotNull(erste.sig)
        assertNull(erste.mac)
        assertEquals(altKopf.hash, Schluesselwechsel.letzterHash(erste))
        w.schreiben(3)
        assertEquals(Kettenbefund.Intakt(4), w.protokoll.pruefen())

        // Archiv: alte HMAC-Zeilen unverändert, nur Verkettung prüfbar (ihr Schlüssel ist gelöscht).
        val archiv = w.datei.archive().first { it.name.endsWith(".jsonl") }
        assertEquals(altZeilen, archiv.readLines())
        assertEquals(Kettenbefund.Intakt(5), Kettenpruefung.pruefen(altZeilen, altKopf))
    }

    @Test
    fun `zweiter Ausweg am selben Tag bekommt einen eigenen Archivnamen`() {
        val q = Quelle()
        val (w, ausweg) = welt(q)
        repeat(2) {
            w.schreiben(2)
            q.loeschen(KeystoreProtokollSchluessel.ALIAS)
            assertTrue(ausweg.ausfuehren() is Auswegergebnis.Neu)
        }
        assertEquals(4, w.datei.archive().size)
    }
}

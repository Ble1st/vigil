package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.schluessel.KeystorePfeffer
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.daten.schluessel.Schluesselquelle
import de.ble1st.vigil.daten.schluessel.Schluesselvorgabe
import de.ble1st.vigil.daten.schluessel.SicherZufall
import de.ble1st.vigil.daten.speicher.PinSpeicher
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.sicherheit.PinStand
import de.ble1st.vigil.kern.sicherheit.PinVerfahren
import de.ble1st.vigil.kern.sicherheit.Pinpruefung
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Keystore-Ports gegen eine Schlüsselquelle im Speicher (der echte AndroidKeyStore läuft weder auf der JVM noch
 * unter Robolectric; er wird im Emulatortest V-M2-01 über den Debug-Empfänger belegt).
 */
class SchluesselTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private class Quelle(var gestoert: Boolean = false) : Schluesselquelle {
        val schluessel = mutableMapOf<String, SecretKey>()
        val erzeugt = mutableListOf<Schluesselvorgabe>()

        override fun vorhanden(alias: String): SecretKey? =
            if (gestoert) error("Keystore gestört") else schluessel[alias]

        override fun erzeugen(vorgabe: Schluesselvorgabe): SecretKey {
            erzeugt += vorgabe
            return KeyGenerator.getInstance("HmacSHA256").generateKey().also { schluessel[vorgabe.alias] = it }
        }

        override fun loeschen(alias: String) {
            schluessel.remove(alias)
        }
    }

    @Test
    fun `Protokollschluessel - ohne Nutzerauflagen, nur bei leerem Protokoll erzeugt`() {
        val q = Quelle()
        val w = ProtokollWelt(tmp.root, KeystoreProtokollSchluessel(q) { false })
        val ohne = w.protokoll.eintragen(w.eintrag("x"))
        assertTrue("kein Schlüssel, nicht erzeugen ⇒ nichts geschrieben", ohne.isFailure)
        val leer = ProtokollWelt(tmp.root, KeystoreProtokollSchluessel(q) { true })
        leer.schreiben(3)
        assertEquals(
            listOf(Schluesselvorgabe(KeystoreProtokollSchluessel.ALIAS, nurEntsperrt = false, mitAttestierung = true)),
            q.erzeugt,
        )
        assertEquals(Kettenbefund.Intakt(3), leer.protokoll.pruefen())

        // Schlüssel verloren bei vollem Protokoll: kein neuer Schlüssel (alte MACs blieben sonst „falsch“).
        q.schluessel.clear()
        val danach = ProtokollWelt(tmp.root, KeystoreProtokollSchluessel(q) { danachLeer(tmp.root) })
        assertTrue(danach.protokoll.pruefen() is Kettenbefund.Unpruefbar)
        assertEquals(1, q.erzeugt.size)
    }

    private fun danachLeer(ordner: File) = !File(ordner, "protokoll.jsonl").isFile

    @Test
    fun `gestoerter Keystore liefert null statt einer Ausnahme`() {
        val q = Quelle(gestoert = true)
        assertNull(KeystoreProtokollSchluessel(q) { true }.mac(byteArrayOf(1)))
        assertNull(KeystorePfeffer(q) { true }.hmac(byteArrayOf(1)))
    }

    @Test
    fun `Pfeffer - nur entsperrt, erzeugt nur solange keine PIN gespeichert ist (E-28)`() {
        val q = Quelle()
        val pinSpeicher = PinSpeicher(File(tmp.root, "pin.json"))
        val pfeffer = KeystorePfeffer(q) { pinSpeicher.leer() }
        val zufall = SicherZufall()
        val hash = checkNotNull(PinVerfahren.erzeugen("246810".toCharArray(), zufall, pfeffer, iterationen = 1_000))
        assertEquals(
            listOf(Schluesselvorgabe(KeystorePfeffer.ALIAS, nurEntsperrt = true, mitAttestierung = true)),
            q.erzeugt,
        )
        pinSpeicher.schreiben(PinStand(hash, null)).getOrThrow()
        assertEquals(Pinpruefung.PASST, PinVerfahren.pruefen("246810".toCharArray(), hash, pfeffer))
        assertEquals(Pinpruefung.PASST_NICHT, PinVerfahren.pruefen("135790".toCharArray(), hash, pfeffer))

        // Schlüssel weg, PIN gespeichert: kein neuer Pfeffer ⇒ „nicht prüfbar“ (kein Fehlversuch), keine neue PIN.
        q.schluessel.clear()
        assertEquals(Pinpruefung.NICHT_PRUEFBAR, PinVerfahren.pruefen("246810".toCharArray(), hash, pfeffer))
        assertNull(PinVerfahren.erzeugen("111111".toCharArray(), zufall, pfeffer, iterationen = 1_000))
        assertEquals(1, q.erzeugt.size)
    }

    @Test
    fun `HMAC ist reproduzierbar und 32 Byte lang, Zufall liefert die verlangte Laenge`() {
        val q = Quelle()
        val p = KeystorePfeffer(q) { true }
        val a = checkNotNull(p.hmac(byteArrayOf(1, 2, 3)))
        assertEquals(32, a.size)
        assertArrayEquals(a, p.hmac(byteArrayOf(1, 2, 3)))
        assertFalse(a.contentEquals(checkNotNull(p.hmac(byteArrayOf(1, 2, 4)))))
        assertEquals(16, SicherZufall().bytes(16).size)
    }
}

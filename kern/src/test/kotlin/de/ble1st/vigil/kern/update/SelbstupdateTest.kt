package de.ble1st.vigil.kern.update

import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Protokollbuch
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.FakeUhr
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Selbstupdate (#63, M7): **PU-1** „Update nur bei gleichem Paket + identischem Zertifikat + versionCode größer + Hash
 * gleich (beide Male) – jede Verletzung ⇒ VERWEIGERT mit Klartext“, **PU-2** „Hash-Änderung zwischen Prüfung und Commit
 * ⇒ Abbruch“ und die Reihenfolge Session → Hash 2 → commit.
 */
class SelbstupdateTest {
    private val eigen = "de.ble1st.vigil"
    private val zert = setOf("AA11")
    private val installiert = Paketstand(eigen, 7, "0.7.0", zert)
    private val gut = Paketstand(eigen, 8, "0.7.1", zert)
    private val hash1 = "AB".repeat(32)
    private val alt = "AA".repeat(32) // Vorgänger-Zertifikat (E-103)
    private val neu = "BB".repeat(32) // neuer Signer nach der Rotation (E-103)
    private val fremd = "CC".repeat(32) // unbekannter Vorgänger (E-103)

    /** Umgebung + Session als Fake; [schritte] protokolliert die Aufrufreihenfolge. */
    private inner class Welt(
        var kandidat: Paketstand? = gut,
        var kopieHash: String? = hash1,
        var zweiterHash: String = hash1,
        var deviceOwner: Boolean? = true,
        var sperre: Boolean? = false,
        var inst: Paketstand? = installiert,
        var fingerabdruck: String = "",
    ) : Updateumgebung, Installiersitzung, Protokollbuch {
        val schritte = mutableListOf<String>()
        val zeilen = mutableListOf<Eintrag>()
        var verworfen = 0
        override val eigenesPaket: String = eigen

        override val erwarteterFingerabdruck: String get() = fingerabdruck

        override fun installiert() = inst

        override fun kandidat() = kandidat

        override fun kopieHash() = kopieHash

        override fun deviceOwner() = deviceOwner

        override fun installSperre() = sperre

        override fun verwerfen() {
            verworfen++
        }

        override fun oeffnen(ziel: Paketstand, groesse: Long): Int = 42.also { schritte += "oeffnen" }

        override fun schreiben(id: Int): String = zweiterHash.also { schritte += "schreiben" }

        override fun commit(id: Int, ziel: Paketstand) {
            schritte += "commit"
        }

        override fun verwerfen(id: Int) {
            schritte += "verwerfen"
        }

        override fun eintragen(eintrag: Eintrag): Result<Unit> = Result.success(Unit).also { zeilen += eintrag }

        val update = Selbstupdate(this, this, this, FakeUhr())

        fun pruefen(groesse: Long = 1_000, hash: String = hash1): Updatepruefung =
            update.pruefen { Kopie.Kopiert(groesse, hash) }
    }

    @Test
    fun `gueltiges Update - alle Regeln erfuellt, Session, Hash 2, erst dann commit`() {
        val w = Welt()
        val p = w.pruefen()
        assertTrue(p.erlaubt) { "${p.regeln}" }
        assertEquals(Updateregel.entries.toSet() - Updateregel.HASH, p.regeln.map { it.regel }.toSet())
        val s = w.update.installieren()
        assertTrue(s is Installstart.Gestartet) { "$s" }
        assertEquals(listOf("oeffnen", "schreiben", "commit"), w.schritte)
        assertTrue(w.zeilen.all { it.typ == Eintragstyp.SICHERHEIT })
        assertTrue(w.zeilen.last().inhalt.contains("zweimal geprüft"))
    }

    /** Ein Fall von PU-1: die Datei und die Lage, die das Gerät liefert. */
    private data class Fall(
        val paket: String,
        val zert: Set<String>,
        val vc: Long,
        val testOnly: Boolean,
        val debuggable: Boolean,
        val kopieHash: String?,
        val deviceOwner: Boolean?,
        val sperre: Boolean?,
        val groesse: Long,
    )

    private val faelle: Arb<Fall> = arbitrary {
        Fall(
            paket = Arb.element(eigen, "de.ble1st.vigil.testapk", "com.example").bind(),
            zert = Arb.element(zert, setOf("aa11"), setOf("BB22"), setOf("AA11", "BB22"), emptySet()).bind(),
            vc = Arb.long(5L..9L).bind(),
            testOnly = Arb.boolean().bind(),
            debuggable = Arb.boolean().bind(),
            kopieHash = Arb.element(hash1, hash1.lowercase(), "CD".repeat(32)).orNull(0.1).bind(),
            deviceOwner = Arb.boolean().orNull(0.1).bind(),
            sperre = Arb.boolean().orNull(0.1).bind(),
            groesse = Arb.element(0L, 1_000L, Updateregeln.MAX_GROESSE, Updateregeln.MAX_GROESSE + 1).bind(),
        )
    }

    @Test
    fun `PU-1 Update nur bei gleichem Paket, identischem Zertifikat, groesserem versionCode und gleichem Hash`() =
        fuerAlle(faelle, Arb.boolean()) { f, installiertDebug ->
            val k = Paketstand(f.paket, f.vc, "x", f.zert, f.testOnly, f.debuggable)
            val w = Welt(
                kandidat = k,
                kopieHash = f.kopieHash,
                deviceOwner = f.deviceOwner,
                sperre = f.sperre,
                inst = installiert.copy(debuggable = installiertDebug),
            )
            val p = w.update.pruefen {
                if (f.groesse > Updateregeln.MAX_GROESSE) Kopie.ZuGross else Kopie.Kopiert(f.groesse, hash1)
            }
            val s = w.update.installieren()
            val sollErlaubt = sollErlaubt(f, installiertDebug)
            assertEquals(sollErlaubt, p.erlaubt) { "$f → ${p.regeln}" }
            val gestartet = s is Installstart.Gestartet
            assertEquals(sollErlaubt && f.kopieHash != null && f.kopieHash.equals(hash1, true), gestartet) { "$f → $s" }
            if (!p.erlaubt) {
                // Verweigert mit Klartext: die verletzte Regel hat einen Text, nichts wurde geschrieben oder committet.
                assertTrue(p.verletzt!!.text.isNotBlank())
                assertTrue(s is Installstart.Verweigert && s.grund.isNotBlank()) { "$s" }
            }
            if (!gestartet) assertFalse("commit" in w.schritte) { "${w.schritte}" }
        }

    /** Die Erwartung von PU-1, unabhängig von `Updateregeln` formuliert. */
    private fun sollErlaubt(f: Fall, installiertDebug: Boolean): Boolean {
        val paket = f.paket == eigen
        val zertifikat = f.zert.isNotEmpty() && f.zert.map { it.uppercase() }.toSet() == zert
        val version = f.vc > installiert.versionCode
        val keineTestversion = !f.testOnly && (!f.debuggable || installiertDebug)
        val lage = f.deviceOwner == true && f.sperre == false && f.groesse in 1..Updateregeln.MAX_GROESSE
        return paket && zertifikat && version && keineTestversion && lage
    }

    @Test
    fun `PU-2 Hash-Aenderung zwischen Pruefung und Commit bricht ab, Session verworfen`() =
        fuerAlle(Arb.element("CD".repeat(32), "", hash1.dropLast(1) + "0")) { anders ->
            val w = Welt(zweiterHash = anders)
            assertTrue(w.pruefen().erlaubt)
            val s = w.update.installieren()
            assertTrue(s is Installstart.Abgebrochen) { "$s" }
            assertEquals(listOf("oeffnen", "schreiben", "verwerfen"), w.schritte)
            assertTrue((s as Installstart.Abgebrochen).grund.contains("SHA-256"))
        }

    @Test
    fun `Kopie nach der Pruefung veraendert - verweigert vor der Session`() {
        val w = Welt()
        assertTrue(w.pruefen().erlaubt)
        w.kopieHash = "CD".repeat(32)
        val s = w.update.installieren()
        assertTrue(s is Installstart.Verweigert && s.grund.contains("verändert")) { "$s" }
        assertTrue(w.schritte.isEmpty())
    }

    @Test
    fun `Manifest der Kopie nach der Pruefung anders - verweigert`() {
        val w = Welt()
        assertTrue(w.pruefen().erlaubt)
        w.kandidat = gut.copy(versionCode = 9)
        assertTrue(w.update.installieren() is Installstart.Verweigert)
        assertTrue(w.schritte.isEmpty())
    }

    @Test
    fun `Installieren ohne Pruefung oder nach Ablehnung ist verweigert`() {
        val w = Welt()
        assertTrue(w.update.installieren() is Installstart.Verweigert)
        val w2 = Welt(kandidat = gut.copy(versionCode = 7))
        assertFalse(w2.pruefen().erlaubt)
        assertTrue(w2.update.installieren() is Installstart.Verweigert)
        assertTrue(w2.verworfen >= 1)
    }

    @Test
    fun `Klartexte - Downgrade, gleiche Version, fremdes Zertifikat, Paket`() {
        fun grund(k: Paketstand) = Welt(kandidat = k).pruefen().verletzt!!
        assertEquals(Updateregel.VERSION, grund(gut.copy(versionCode = 6)).regel)
        assertTrue(grund(gut.copy(versionCode = 6)).text.startsWith("Downgrade"))
        assertTrue(grund(gut.copy(versionCode = 7)).text.startsWith("gleiche Version"))
        assertEquals(Updateregel.ZERTIFIKAT, grund(gut.copy(zertifikate = setOf("BB22"))).regel)
        assertEquals(Updateregel.PAKET, grund(gut.copy(paket = "de.ble1st.vigil.testapk")).regel)
        val keineApk = Welt(kandidat = null).pruefen()
        assertEquals(Updateregel.APK, keineApk.verletzt!!.regel)
        assertTrue(keineApk.regeln.filter { it.regel == Updateregel.ZERTIFIKAT }.all { it.stand == Regelstand.OFFEN })
    }

    @Test
    fun `E-103 Rotation mit passender History - erlaubt, Session, erst dann commit`() {
        val w = Welt(
            kandidat = Paketstand(eigen, 8, "0.8.0", setOf(neu), zertifikatshistorie = setOf(alt, neu)),
            inst = installiert.copy(zertifikate = setOf(alt)),
            fingerabdruck = neu,
        )
        val p = w.pruefen()
        assertTrue(p.erlaubt) { "${p.regeln}" }
        val z = p.regeln.single { it.regel == Updateregel.ZERTIFIKAT }
        assertEquals(Regelstand.ERFUELLT, z.stand)
        assertTrue(z.text.contains("Rotation")) { z.text }
        val s = w.update.installieren()
        assertTrue(s is Installstart.Gestartet) { "$s" }
        assertEquals(listOf("oeffnen", "schreiben", "commit"), w.schritte)
    }

    @Test
    fun `E-103 Rotation mit unbekannter History - verweigert wie bisher`() {
        val w = Welt(
            kandidat = Paketstand(eigen, 8, "0.8.0", setOf(neu), zertifikatshistorie = setOf(fremd)),
            inst = installiert.copy(zertifikate = setOf(alt)),
            fingerabdruck = neu,
        )
        val p = w.pruefen()
        assertFalse(p.erlaubt)
        assertEquals(Updateregel.ZERTIFIKAT, p.verletzt?.regel)
        assertTrue(w.update.installieren() is Installstart.Verweigert)
        assertTrue(w.schritte.isEmpty())
    }

    @Test
    fun `E-103 ohne hinterlegten Fingerabdruck - Rotation verweigert, identischer Signer erlaubt`() {
        val rotiert = Welt(
            kandidat = Paketstand(eigen, 8, "0.8.0", setOf(neu), zertifikatshistorie = setOf(alt, neu)),
            inst = installiert.copy(zertifikate = setOf(alt)),
        )
        val p = rotiert.pruefen()
        assertFalse(p.erlaubt)
        assertEquals(Updateregel.ZERTIFIKAT, p.verletzt?.regel)
        assertTrue(Welt().pruefen().erlaubt) // identischer Signer ohne Fingerabdruck wie bisher
    }

    @Test
    fun `Sitzungsergebnis - Text und deutscher Grund`() {
        val ok = Sitzungsergebnis(5, Sitzungsstatus.ERFOLG, 0, 8, "0.7.1", null)
        assertTrue(ok.text(8).startsWith("Selbstupdate installiert: jetzt Version 0.7.1 (8)"))
        assertTrue(ok.text(7).contains("laufende Version 7"))
        // N17: installiert() nur bei passender laufender Version (oder unbekanntem Ziel, -1).
        assertTrue(ok.installiert(8))
        assertFalse(ok.installiert(7), "Versions-Mismatch ist kein gruener Wächter")
        assertTrue(ok.copy(zielVersionCode = -1).installiert(7), "unbekanntes Ziel (-1) zaehlt als installiert")
        val f0 = Sitzungsergebnis(5, Sitzungsstatus.FEHLGESCHLAGEN, 1, 8, "0.7.1", null)
        assertFalse(f0.installiert(8), "kein Erfolg ist nie installiert")
        val f = Sitzungsergebnis(5, Sitzungsstatus.INKOMPATIBEL, 7, 8, "0.7.1",
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE: /data/app/vmdl1.tmp")
        assertEquals("Signatur passt nicht zur installierten App", f.grund())
        assertFalse(f.text(7).contains("/data/app")) { f.text(7) }
        assertTrue(Updateregeln.hashGleich(hash1, hash1.lowercase()))
        assertFalse(Updateregeln.hashGleich(null, null))
        assertFalse(Updateregeln.hashGleich("", ""))
    }
}

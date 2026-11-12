package de.ble1st.vigil.kern.update

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **E-103** (V-08): Die Regel ZERTIFIKAT akzeptiert neben dem identischen Signer eine v3-Rotation, deren
 * `signingCertificateHistory` ein Zertifikat trägt, das dem hinterlegten Release-Fingerabdruck (E-98) entspricht.
 * Ein unbekannter Vorgänger (kein Zertifikat der History matcht) wird wie bisher als fremd verweigert; ohne
 * hinterlegten Fingerabdruck (Debug-Build) entfällt die Lineage-Prüfung.
 */
class UpdateregelnTest {
    private val paket = "de.ble1st.vigil"
    private val alt = "AA".repeat(32) // Zertifikat der installierten App (Vorgänger nach der Rotation)
    private val neu = "BB".repeat(32) // neuer Signer nach der Rotation
    private val fremd = "CC".repeat(32) // unbekannter Vorgänger

    /** Volle Lage: installierte App mit dem Vorgänger-Zertifikat, alles andere in Ordnung. */
    private fun lage(kandidat: Paketstand, erwartet: String = neu) = Updatelage(
        eigenesPaket = paket,
        installiert = Paketstand(paket, 7, "0.7.0", setOf(alt)),
        kandidat = kandidat,
        groesse = 1_000,
        sha256 = "AB".repeat(32),
        deviceOwner = true,
        installSperre = false,
        erwarteterFingerabdruck = erwartet,
    )

    private fun zertifikat(p: Updatepruefung) = p.regeln.single { it.regel == Updateregel.ZERTIFIKAT }

    /**
     * Kandidat nach einer Rotation: neuer Signer, History = Vorgänger + aktueller Signer (so von der Plattform
     * verifiziert).
     */
    private fun rotiert(history: Set<String>) = Paketstand(paket, 8, "0.8.0", setOf(neu), zertifikatshistorie = history)

    @Test
    fun `E-103 History mit passendem Zertifikat wird akzeptiert (Rotation)`() {
        val p = Updateregeln.pruefen(lage(rotiert(setOf(alt, neu))))
        assertEquals(Regelstand.ERFUELLT, zertifikat(p).stand)
        assertTrue(zertifikat(p).text.contains("Rotation")) { zertifikat(p).text }
        assertTrue(p.erlaubt) { "${p.regeln}" }
    }

    /**
     * SA-10 (1.1.16): die installierte App muss ein Vorgänger in der Lineage sein – passt nur der Fingerabdruck (die
     * Datei ist schlicht mit dem Release-Schlüssel signiert, die installierte App mit einem anderen), ist das keine
     * Rotation.
     */
    @Test
    fun `SA-10 History ohne den installierten Signer wird abgelehnt`() {
        val p = Updateregeln.pruefen(lage(rotiert(setOf(neu))))
        assertEquals(Regelstand.VERLETZT, zertifikat(p).stand)
        assertFalse(p.erlaubt)
        assertFalse(Updateregeln.rotationPasst(setOf(neu), setOf(alt), neu))
        assertTrue(Updateregeln.rotationPasst(setOf(alt.lowercase(), neu), setOf(alt), neu))
        assertFalse(Updateregeln.rotationPasst(setOf(alt, neu), emptySet(), neu))
    }

    @Test
    fun `E-103 History mit unbekanntem Zertifikat wird abgelehnt`() {
        val p = Updateregeln.pruefen(lage(rotiert(setOf(fremd))))
        assertEquals(Regelstand.VERLETZT, zertifikat(p).stand)
        assertTrue(zertifikat(p).text.startsWith("fremdes Zertifikat")) { zertifikat(p).text }
        assertFalse(p.erlaubt)
        assertEquals(Updateregel.ZERTIFIKAT, p.verletzt?.regel)
    }

    @Test
    fun `E-103 leere History wird abgelehnt`() {
        val p = Updateregeln.pruefen(lage(rotiert(emptySet())))
        assertEquals(Regelstand.VERLETZT, zertifikat(p).stand)
        assertFalse(p.erlaubt)
    }

    @Test
    fun `ohne hinterlegten Fingerabdruck gilt Rotation als fremd, identisch bleibt erlaubt (Debug)`() {
        val rotiert = Updateregeln.pruefen(lage(rotiert(setOf(alt, neu)), erwartet = ""))
        assertEquals(Regelstand.VERLETZT, zertifikat(rotiert).stand)
        assertFalse(rotiert.erlaubt)
        val identisch = Updateregeln.pruefen(lage(Paketstand(paket, 8, "0.8.0", setOf(alt)), erwartet = ""))
        assertEquals(Regelstand.ERFUELLT, zertifikat(identisch).stand)
        assertTrue(identisch.erlaubt) { "${identisch.regeln}" }
    }

    @Test
    fun `Fingerabdruck-Format egal - Doppelpunkte und Kleinbuchstaben`() {
        val mitTrennern = neu.chunked(2).joinToString(":").lowercase()
        val p = Updateregeln.pruefen(lage(rotiert(setOf(alt, neu)), erwartet = mitTrennern))
        assertEquals(Regelstand.ERFUELLT, zertifikat(p).stand)
    }

    @Test
    fun `ungueltiger hinterlegter Fingerabdruck akzeptiert keine History`() {
        val p = Updateregeln.pruefen(lage(rotiert(setOf(alt, neu)), erwartet = "kein-sha256"))
        assertEquals(Regelstand.VERLETZT, zertifikat(p).stand)
        assertFalse(p.erlaubt)
    }

    @Test
    fun `historyPasst - ein Zertifikat der History muss dem Fingerabdruck entsprechen`() {
        assertTrue(Updateregeln.historyPasst(setOf(alt, neu), neu))
        assertTrue(Updateregeln.historyPasst(setOf(alt, neu), alt)) // ein Vorgänger matcht auch
        assertFalse(Updateregeln.historyPasst(setOf(fremd), neu))
        assertFalse(Updateregeln.historyPasst(emptySet(), neu))
        assertFalse(Updateregeln.historyPasst(setOf(neu), "")) // Debug: keine Prüfung
        assertFalse(Updateregeln.historyPasst(setOf(neu), "ZZ")) // ungültig ⇒ fail-closed
    }

    @Test
    fun `Rotation hebt die anderen Regeln nicht aus - Downgrade mit passender History wird verweigert`() {
        val p = Updateregeln.pruefen(lage(rotiert(setOf(alt, neu)).copy(versionCode = 7)))
        assertEquals(Regelstand.ERFUELLT, zertifikat(p).stand)
        assertEquals(Updateregel.VERSION, p.verletzt?.regel)
        assertFalse(p.erlaubt)
    }
}

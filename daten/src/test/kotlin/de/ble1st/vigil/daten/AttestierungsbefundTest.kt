package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.schluessel.Attestierungspruefung
import de.ble1st.vigil.daten.schluessel.Bootzustand
import de.ble1st.vigil.daten.schluessel.Gueltigkeit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * V-02 Nachtrag: Zertifikatsgültigkeit und `verifiedBootState` der Attestierungskette. Test-PKI (EC P-256,
 * synthetisch erzeugt 2026-10-13, gültig 10 Jahre ab 2026-10-13 00:00 UTC): `root` signiert vier Leafs mit
 * Attestation-Erweiterung (Challenge = Bytes 0x00..0x1F), deren `hardwareEnforced.rootOfTrust` (Tag 704) den
 * `verifiedBootState` 0 (Verified), 1 (SelfSigned), 3 (Failed) trägt – bzw. gar keinen RootOfTrust (`ohneRot`).
 */
class AttestierungsbefundTest {
    private val challenge = ByteArray(32) { it.toByte() }
    private val tag = 24L * 60 * 60 * 1000

    private val root = zertifikat(ROOT_PEM)
    private val verifiziert = zertifikat(VERIFIED_PEM)
    private val selbstSigniert = zertifikat(SELFSIGNED_PEM)
    private val fehlgeschlagen = zertifikat(FAILED_PEM)
    private val ohneRot = zertifikat(OHNEROT_PEM)
    private val gepinnt = setOf(Attestierungspruefung.wurzelSha256(root.publicKey))

    private fun kette(leaf: X509Certificate) = listOf<Certificate>(leaf, root)

    private val innerhalb: Long get() = verifiziert.notBefore.time + tag

    @Test
    fun `verifiedBootState wird je Zustand aus dem RootOfTrust gelesen`() {
        assertEquals(Bootzustand.VERIFIZIERT, Attestierungspruefung.bootzustand(verifiziert))
        assertEquals(Bootzustand.SELBST_SIGNIERT, Attestierungspruefung.bootzustand(selbstSigniert))
        assertEquals(Bootzustand.FEHLGESCHLAGEN, Attestierungspruefung.bootzustand(fehlgeschlagen))
        assertNull("kein RootOfTrust", Attestierungspruefung.bootzustand(ohneRot))
        assertEquals("VERIFIED", Bootzustand.VERIFIZIERT.kennung)
        assertEquals("SELF_SIGNED", Bootzustand.SELBST_SIGNIERT.kennung)
        assertEquals("FAILED", Bootzustand.FEHLGESCHLAGEN.kennung)
    }

    @Test
    fun `befund weist den Bootzustand aus, ohne das Urteil zu aendern (Info, nicht blockierend)`() {
        val ok = Attestierungspruefung.befund(kette(verifiziert), challenge, gepinnt)
        assertTrue(ok.attestiert)
        assertEquals(Bootzustand.VERIFIZIERT, ok.bootzustand)
        assertNull("ohne Zeitpunkt nicht geprueft", ok.gueltigkeit)
        // Selbst signiert / fehlgeschlagen: weiterhin attestiert (Info), der Zustand steht im Befund.
        val self = Attestierungspruefung.befund(kette(selbstSigniert), challenge, gepinnt, innerhalb)
        assertTrue(self.attestiert)
        assertEquals(Bootzustand.SELBST_SIGNIERT, self.bootzustand)
        val failed = Attestierungspruefung.befund(kette(fehlgeschlagen), challenge, gepinnt, innerhalb)
        assertTrue(failed.attestiert)
        assertEquals(Bootzustand.FEHLGESCHLAGEN, failed.bootzustand)
        // Ohne RootOfTrust: attestiert, Bootzustand unbekannt.
        val ohne = Attestierungspruefung.befund(kette(ohneRot), challenge, gepinnt, innerhalb)
        assertTrue(ohne.attestiert)
        assertNull(ohne.bootzustand)
    }

    @Test
    fun `gueltige Kette zum Zeitpunkt ist attestiert`() {
        val b = Attestierungspruefung.befund(kette(verifiziert), challenge, gepinnt, innerhalb)
        assertTrue(b.attestiert)
        assertEquals(Gueltigkeit.GUELTIG, b.gueltigkeit)
        assertTrue(Attestierungspruefung.pruefen(kette(verifiziert), challenge, gepinnt, innerhalb))
    }

    @Test
    fun `abgelaufene Kette ist nicht attestiert`() {
        val spaet = verifiziert.notAfter.time + tag
        val b = Attestierungspruefung.befund(kette(verifiziert), challenge, gepinnt, spaet)
        assertFalse(b.attestiert)
        assertEquals(Gueltigkeit.ABGELAUFEN, b.gueltigkeit)
        assertFalse(Attestierungspruefung.pruefen(kette(verifiziert), challenge, gepinnt, spaet))
    }

    @Test
    fun `noch nicht gueltige Kette ist nicht attestiert, ein Tag Uhrabweichung wird toleriert`() {
        val zuFrueh = verifiziert.notBefore.time - 2 * tag
        val b = Attestierungspruefung.befund(kette(verifiziert), challenge, gepinnt, zuFrueh)
        assertFalse(b.attestiert)
        assertEquals(Gueltigkeit.NOCH_NICHT_GUELTIG, b.gueltigkeit)
        val knapp = verifiziert.notBefore.time - tag / 2
        assertTrue(Attestierungspruefung.pruefen(kette(verifiziert), challenge, gepinnt, knapp))
    }

    @Test
    fun `ohne Zeitpunkt bleibt das bisherige Verhalten - Gueltigkeit wird nicht geprueft`() {
        val sehrSpaet = verifiziert.notAfter.time + 1000 * tag
        assertTrue(Attestierungspruefung.pruefen(kette(verifiziert), challenge, gepinnt))
        assertEquals(Gueltigkeit.ABGELAUFEN, Attestierungspruefung.gueltigkeit(kette(verifiziert), sehrSpaet))
    }

    @Test
    fun `leere Kette und fremde Zertifikatstypen werfen nie`() {
        assertEquals(Gueltigkeit.UNBEKANNT, Attestierungspruefung.gueltigkeit(emptyList(), innerhalb))
        val b = Attestierungspruefung.befund(emptyList(), challenge, gepinnt, innerhalb)
        assertFalse(b.attestiert)
        assertNull(b.bootzustand)
    }

    private fun zertifikat(pem: String): X509Certificate {
        val factory = CertificateFactory.getInstance("X.509")
        return factory.generateCertificate(ByteArrayInputStream(pem.trimIndent().toByteArray())) as X509Certificate
    }

    private companion object {
        val ROOT_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBQDCB5qADAgECAgEBMAoGCCqGSM49BAMCMB8xHTAbBgNVBAMMFFZpZ2lsIFRl
            c3QgQm9vdCBSb290MB4XDTI2MTAxMzAwMDAwMFoXDTM2MTAxMDAwMDAwMFowHzEd
            MBsGA1UEAwwUVmlnaWwgVGVzdCBCb290IFJvb3QwWTATBgcqhkjOPQIBBggqhkjO
            PQMBBwNCAAQicpZP2/r25YIaaN1y9VU4zXSsUFru963diVKJClmBVFYN6WBTXfWc
            J2ZupYEv8AWXOS6n0Qbz4Du4+gryXGWboxMwETAPBgNVHRMBAf8EBTADAQH/MAoG
            CCqGSM49BAMCA0kAMEYCIQD3mfm1oOcjtqhywjNv0nb8lERso6HwDqGMEsaAWTkr
            jgIhAKV/4ISHqETPdAEBsTQhzLjscAkp8ksJrgnF8nKalf4H
            -----END CERTIFICATE-----
        """.trimIndent()

        val VERIFIED_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBzjCCAXWgAwIBAgIBAjAKBggqhkjOPQQDAjAfMR0wGwYDVQQDDBRWaWdpbCBU
            ZXN0IEJvb3QgUm9vdDAeFw0yNjEwMTMwMDAwMDBaFw0zNjEwMTAwMDAwMDBaMCMx
            ITAfBgNVBAMMGFZpZ2lsIFRlc3QgTGVhZiBWRVJJRklFRDBZMBMGByqGSM49AgEG
            CCqGSM49AwEHA0IABJbv4sklqbLfihsrHEKPjqrKMLrPn2ErLpQ0fe7aRe7m6Iom
            j62qY0Ch9Rl7yUjNj5V5ndW/sQiTxGPFH3gB2qCjgZ0wgZowgZcGCisGAQQB1nkC
            AREEgYgwgYUCAQQKAQECAgEsCgEBBCAAAQIDBAUGBwgJCgsMDQ4PEBESExQVFhcY
            GRobHB0eHwQAMAAwUL+FQEwwSgQgqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq
            qqqqqqoBAf8KAQAEILu7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7MAoG
            CCqGSM49BAMCA0cAMEQCIQDqhggmhc2hFAoZQxzFsKAKzc7G4TrXdFYyy/0HwQgc
            YQIfCByflCpvzCncwzS6nFFTX2pfsy3rGibOwuZ5ix4blQ==
            -----END CERTIFICATE-----
        """.trimIndent()

        val SELFSIGNED_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIB0TCCAXegAwIBAgIBAjAKBggqhkjOPQQDAjAfMR0wGwYDVQQDDBRWaWdpbCBU
            ZXN0IEJvb3QgUm9vdDAeFw0yNjEwMTMwMDAwMDBaFw0zNjEwMTAwMDAwMDBaMCUx
            IzAhBgNVBAMMGlZpZ2lsIFRlc3QgTGVhZiBTRUxGU0lHTkVEMFkwEwYHKoZIzj0C
            AQYIKoZIzj0DAQcDQgAEmJYMTiYJcSiS1lELsyKeAOL/OJY/BK9vKm27V9cXmuZl
            raP0QDAdnrkzKCkdoxF2brV9tHbTnmyzIYwyoK+CeaOBnTCBmjCBlwYKKwYBBAHW
            eQIBEQSBiDCBhQIBBAoBAQICASwKAQEEIAABAgMEBQYHCAkKCwwNDg8QERITFBUW
            FxgZGhscHR4fBAAwADBQv4VATDBKBCCqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq
            qqqqqqqqqgEB/woBAQQgu7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7sw
            CgYIKoZIzj0EAwIDSAAwRQIhAJxqXb2BBreILHIUjfPOTK3iLEMOLiLrn+6WWFZa
            IxNUAiBbNKlKyWcU4MAbjDRu4e86NVyUnY1RlqR5Ymini6q/rw==
            -----END CERTIFICATE-----
        """.trimIndent()

        val FAILED_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBzjCCAXOgAwIBAgIBAjAKBggqhkjOPQQDAjAfMR0wGwYDVQQDDBRWaWdpbCBU
            ZXN0IEJvb3QgUm9vdDAeFw0yNjEwMTMwMDAwMDBaFw0zNjEwMTAwMDAwMDBaMCEx
            HzAdBgNVBAMMFlZpZ2lsIFRlc3QgTGVhZiBGQUlMRUQwWTATBgcqhkjOPQIBBggq
            hkjOPQMBBwNCAATgVA3YxCKytiavImuIY40boousswREVi+WfpWmY96krOw202KN
            CGet0wD9MgupRTWPLCOi5nFF1cbNA3kGWcHIo4GdMIGaMIGXBgorBgEEAdZ5AgER
            BIGIMIGFAgEECgEBAgIBLAoBAQQgAAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBka
            GxwdHh8EADAAMFC/hUBMMEoEIKqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqq
            qqqqAQH/CgEDBCC7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7u7uzAKBggq
            hkjOPQQDAgNJADBGAiEAs1PlTZwx5MRlsUlPwKBsNgTc+HTXoQtfNf8USqbNpTgC
            IQD9UxlSSOHFFTfY3wLtRtj5dDZRUNVrpqTao1VX39Ye/A==
            -----END CERTIFICATE-----
        """.trimIndent()

        val OHNEROT_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBejCCAR+gAwIBAgIBAjAKBggqhkjOPQQDAjAfMR0wGwYDVQQDDBRWaWdpbCBU
            ZXN0IEJvb3QgUm9vdDAeFw0yNjEwMTMwMDAwMDBaFw0zNjEwMTAwMDAwMDBaMCIx
            IDAeBgNVBAMMF1ZpZ2lsIFRlc3QgTGVhZiBPSE5FUk9UMFkwEwYHKoZIzj0CAQYI
            KoZIzj0DAQcDQgAE5a07VwZPQZL0Gvq1jzXers3xEfyvBPx2xIZxicpODEA5DsTB
            lgUwqyQnEsrzK6Y5JMTmYBBjSQ7tmvKIChdKPaNJMEcwRQYKKwYBBAHWeQIBEQQ3
            MDUCAQQKAQECAgEsCgEBBCAAAQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0e
            HwQAMAAwADAKBggqhkjOPQQDAgNJADBGAiEA5UbluiN5ggYTSilv7CatDuLwpeod
            vssBb4QdzpQVLFoCIQDg/l6+F2fVJGfrBB1IlztNGQ8dRBny1Olpz6JTYVj2FQ==
            -----END CERTIFICATE-----
        """.trimIndent()
    }
}

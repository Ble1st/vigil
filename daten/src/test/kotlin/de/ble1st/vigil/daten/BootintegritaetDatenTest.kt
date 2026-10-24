package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.schluessel.Attestierungspruefung
import de.ble1st.vigil.daten.speicher.Bootgrundlinienspeicher
import de.ble1st.vigil.kern.waechter.Bootgrundlinie
import de.ble1st.vigil.kern.waechter.Bootmerkmale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * N12 Boot-Integrität in `:daten`: `RootOfTrust` und Patchlevel aus der Key-Description, Hardware-Stufe, unbelegte
 * Kette ⇒ keine Merkmale (Ausfall), und die Grundlinie `waechter/bootgrundlinie.json`. Test-PKI (EC P-256,
 * synthetisch erzeugt 2026-10-16, gültig ab 2026-10-13): `ROOT` signiert zwei Leafs mit Challenge 0x00..0x1F,
 * `RootOfTrust` (Schlüssel 0xCC×32, gesperrt, Verified, Hash 0xDD×32) und den Tags 705/706/718/719
 * (140000, 202609, 20260905, 20260905) – `TEE` mit `attestationSecurityLevel` 1, `SOFTWARE` mit 0.
 */
class BootintegritaetDatenTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val challenge = ByteArray(32) { it.toByte() }
    private val root = zertifikat(ROOT_PEM)
    private val tee = zertifikat(TEE_PEM)
    private val software = zertifikat(SOFTWARE_PEM)
    private val gepinnt = setOf(Attestierungspruefung.wurzelSha256(root.publicKey))
    private val jetzt: Long get() = tee.notBefore.time + 24L * 60 * 60 * 1000

    private val erwartet = Bootmerkmale(
        bootSchluessel = "cc".repeat(32),
        gesperrt = true,
        zustand = "VERIFIED",
        bootHash = "dd".repeat(32),
        osPatch = 202_609L,
        vendorPatch = 20_260_905L,
        bootPatch = 20_260_905L,
    )

    @Test
    fun `RootOfTrust und Patchlevel werden aus hardwareEnforced gelesen`() {
        assertEquals(erwartet, Attestierungspruefung.bootmerkmale(tee))
        assertEquals(erwartet, Attestierungspruefung.bootmerkmale(software))
    }

    @Test
    fun `attestierte Hardware-Kette liefert Merkmale`() {
        val p = Attestierungspruefung.integritaetsprobe(listOf<Certificate>(tee, root), challenge, gepinnt, jetzt)
        assertEquals(erwartet, p.merkmale)
        assertNull(p.fehler)
    }

    @Test
    fun `fremde Wurzel, falsche Challenge, abgelaufen oder Software-Stufe - keine Merkmale (Ausfall)`() {
        val kette = listOf<Certificate>(tee, root)
        assertNull(Attestierungspruefung.integritaetsprobe(kette, challenge, setOf("00"), jetzt).merkmale)
        assertNull(Attestierungspruefung.integritaetsprobe(kette, ByteArray(32), gepinnt, jetzt).merkmale)
        val spaet = Attestierungspruefung.integritaetsprobe(kette, challenge, gepinnt, tee.notAfter.time + 1)
        assertNull(spaet.merkmale)
        assertTrue(spaet.fehler.orEmpty(), spaet.fehler.orEmpty().contains("Zertifikat abgelaufen"))
        val sw = Attestierungspruefung.integritaetsprobe(listOf(software, root), challenge, gepinnt, jetzt)
        assertNull(sw.merkmale)
        assertEquals("Attestierung nicht in Hardware", sw.fehler)
        assertNull(Attestierungspruefung.integritaetsprobe(emptyList(), challenge, gepinnt, jetzt).merkmale)
    }

    @Test
    fun `Grundlinie - Rundweg, fehlende Datei ist null, unlesbare Datei wirft`() {
        val datei = File(tmp.root, "waechter/bootgrundlinie.json")
        val s = Bootgrundlinienspeicher(datei)
        assertNull(s.lesen())
        val g = Bootgrundlinie(erwartet.copy(bootHash = null, vendorPatch = null), 1_760_000_000_000L)
        assertTrue(s.schreiben(g).isSuccess)
        assertEquals(g, Bootgrundlinienspeicher(datei).lesen())
        assertTrue(datei.readText().contains("\"verifiedBootKey\""))
        datei.writeText("{kaputt")
        assertThrows(Exception::class.java) { Bootgrundlinienspeicher(datei).lesen() }
    }

    private fun zertifikat(pem: String): X509Certificate =
        CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(pem.toByteArray()))
            as X509Certificate

    private companion object {
        val ROOT_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIBTjCB9KADAgECAgEBMAoGCCqGSM49BAMCMCYxJDAiBgNVBAMMG1ZpZ2lsIFRl
            c3QgSW50ZWdyaXRhZXQgUm9vdDAeFw0yNjEwMTMwMDAwMDBaFw0zNjEwMTAwMDAw
            MDBaMCYxJDAiBgNVBAMMG1ZpZ2lsIFRlc3QgSW50ZWdyaXRhZXQgUm9vdDBZMBMG
            ByqGSM49AgEGCCqGSM49AwEHA0IABMFlg1y4g2gI/Hdom4gHBkgEqJN+MUkXIm+1
            +lqh5m5wXxsJMEUFhW/G4WPwuEEH9XzSLKdvO8KZZ8rgihhBmlqjEzARMA8GA1Ud
            EwEB/wQFMAMBAf8wCgYIKoZIzj0EAwIDSQAwRgIhAP1M1QnNp/USOxG+j4cXYW5m
            ndHM1GR8VOAzCfjV7nBDAiEAuFT6R+PqoRLQYOZNyuSLPbgZKKVEllE11rGL8mKM
            8pY=
            -----END CERTIFICATE-----
        """.trimIndent()

        val TEE_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIB+DCCAZ2gAwIBAgIBAjAKBggqhkjOPQQDAjAmMSQwIgYDVQQDDBtWaWdpbCBU
            ZXN0IEludGVncml0YWV0IFJvb3QwHhcNMjYxMDEzMDAwMDAwWhcNMzYxMDEwMDAw
            MDAwWjAeMRwwGgYDVQQDDBNWaWdpbCBUZXN0IExlYWYgVEVFMFkwEwYHKoZIzj0C
            AQYIKoZIzj0DAQcDQgAEz4Yy3vBtITUcjuuQrWOnEgHjjfpiwDOnjqgG82M5bEKA
            e85lInO6jJH6VG4+lY7nm0yDsWkSJLo198lb5XtOgaOBwzCBwDCBvQYKKwYBBAHW
            eQIBEQSBrjCBqwIBBAoBAQICASwKAQEEIAABAgMEBQYHCAkKCwwNDg8QERITFBUW
            FxgZGhscHR4fBAAwADB2v4VATDBKBCDMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzMzM
            zMzMzMzMzAEB/woBAAQg3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d2/
            hUEFAgMCIuC/hUIFAgMDF3G/hU4GAgQBNSgpv4VPBgIEATUoKTAKBggqhkjOPQQD
            AgNJADBGAiEAum9TBkYslLJKfFMieEspb1mQi6MNvra62nau+PeqhWMCIQDrQfWJ
            t/AdU/GA4ygcCK0BGZhNkaYydOOR/pQRP/EHBw==
            -----END CERTIFICATE-----
        """.trimIndent()

        val SOFTWARE_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIB+zCCAaKgAwIBAgIBAjAKBggqhkjOPQQDAjAmMSQwIgYDVQQDDBtWaWdpbCBU
            ZXN0IEludGVncml0YWV0IFJvb3QwHhcNMjYxMDEzMDAwMDAwWhcNMzYxMDEwMDAw
            MDAwWjAjMSEwHwYDVQQDDBhWaWdpbCBUZXN0IExlYWYgU09GVFdBUkUwWTATBgcq
            hkjOPQIBBggqhkjOPQMBBwNCAARGNJK+Es7baIjtAGOp7F+YMTp9vC2LZdGoTCFL
            fMCWsRujle2a/Ndc74S3BtDadinp7EIs1sq3wuGEk/A2hysYo4HDMIHAMIG9Bgor
            BgEEAdZ5AgERBIGuMIGrAgEECgEAAgIBLAoBAAQgAAECAwQFBgcICQoLDA0ODxAR
            EhMUFRYXGBkaGxwdHh8EADAAMHa/hUBMMEoEIMzMzMzMzMzMzMzMzMzMzMzMzMzM
            zMzMzMzMzMzMzMzMAQH/CgEABCDd3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d3d
            3d3d3b+FQQUCAwIi4L+FQgUCAwMXcb+FTgYCBAE1KCm/hU8GAgQBNSgpMAoGCCqG
            SM49BAMCA0cAMEQCIGtbHpTGp5kRLcrKxCrwHuy1RvzCL+H4j9cbd6iFZz1jAiBa
            AG0+5uBPq8hy05N+OkFv0NM8+3meaz/gJlgluCpCGA==
            -----END CERTIFICATE-----
        """.trimIndent()
    }
}

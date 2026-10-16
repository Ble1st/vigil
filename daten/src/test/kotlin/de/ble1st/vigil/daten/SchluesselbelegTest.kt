package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.export.Exporteur
import de.ble1st.vigil.daten.export.Exportleser
import de.ble1st.vigil.daten.export.Schluesselbeleg
import de.ble1st.vigil.daten.schluessel.Attestierungspruefung
import de.ble1st.vigil.daten.schluessel.GoogleAttestierung
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.daten.schluessel.Schluesselquelle
import de.ble1st.vigil.daten.schluessel.Schluesselvorgabe
import de.ble1st.vigil.kern.protokoll.Exportformat
import de.ble1st.vigil.kern.protokoll.Exportpruefung
import de.ble1st.vigil.kern.protokoll.Exportsignatur
import de.ble1st.vigil.kern.protokoll.Exporturteil
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Manifest
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.Key
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * N13: `schluessel.json` im Export (öffentlicher Schlüssel + Attestierungskette) – so, dass ein PC mit reinem JDK jede
 * Zeilen-`sig` und die Export-Signatur prüfen kann; dazu der Gleichlauf der gepinnten Wurzeln mit dem PC-Werkzeug.
 */
class SchluesselbelegTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val paar = FakeProtokollSchluessel.TESTPAAR

    private class Quelle(
        private val oeffentlich: PublicKey?,
        private val kette: () -> List<Certificate>,
    ) : Schluesselquelle {
        override fun vorhanden(alias: String): Key? = null
        override fun oeffentlich(alias: String): PublicKey? = oeffentlich
        override fun kette(alias: String): List<Certificate> = kette()
        override fun erzeugen(vorgabe: Schluesselvorgabe): Key = error("nicht im Test")
        override fun loeschen(alias: String) = Unit
    }

    private fun wurzel(): Certificate = CertificateFactory.getInstance("X.509")
        .generateCertificate(ByteArrayInputStream(WURZEL_PEM.toByteArray()))

    private fun pruefen(oeffentlich: PublicKey, daten: ByteArray, sig: String): Boolean =
        Signature.getInstance(KeystoreProtokollSchluessel.VERFAHREN).run {
            initVerify(oeffentlich)
            update(daten)
            verify(Base64.getDecoder().decode(sig))
        }

    @Test
    fun `Export traegt schluessel_json im Manifest, PC-pruefbar - jede sig und die Export-Signatur`() {
        val w = ProtokollWelt(File(tmp.root, "protokoll"))
        w.schreiben(7)
        val quelle = Quelle(paar.public) { listOf(wurzel()) }
        val aus = ByteArrayOutputStream()
        Exporteur(w.datei, w.schluessel) { Schluesselbeleg.datei(quelle) }
            .schreiben(aus, null, 42L).getOrThrow()
        val dateien = Exportleser.lesen(ByteArrayInputStream(aus.toByteArray())).getOrThrow()
        assertTrue(Schluesselbeleg.DATEI in dateien.keys)
        val manifest = Exportformat.json.decodeFromString(
            Manifest.serializer(),
            String(dateien.getValue(Exportformat.MANIFEST), Charsets.UTF_8),
        )
        assertTrue(manifest.dateien.any { it.name == Schluesselbeleg.DATEI })
        // Am Gerät unverändert intakt (die Datei steht im Manifest, ist also nicht „fremd“).
        val befund = Exportpruefung.pruefen(dateien, w.schluessel, w.datei.zeilen())
        assertEquals(Exporturteil.INTAKT, befund.urteil)
        assertTrue(befund.dateifehler.isEmpty())

        val beleg = checkNotNull(Schluesselbeleg.lesen(dateien.getValue(Schluesselbeleg.DATEI)))
        assertEquals(1, beleg.v)
        assertEquals(KeystoreProtokollSchluessel.ALIAS, beleg.alias)
        assertEquals("SHA256withECDSA", beleg.verfahren)
        val oeffentlich = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(beleg.publicKey)))
        assertArrayEquals(paar.public.encoded, oeffentlich.encoded)
        assertEquals(64, beleg.id.length)
        assertArrayEquals(wurzel().encoded, Base64.getDecoder().decode(beleg.kette.single()))
        // Jede Zeile: sig über Kette.rumpf mit dem exportierten Schlüssel (so prüft es der PC).
        val zeilen = String(dateien.getValue(Exportformat.PROTOKOLL), Charsets.UTF_8).split('\n')
            .filter { it.isNotEmpty() }.map { checkNotNull(Kette.lesen(it)) }
        assertEquals(7, zeilen.size)
        zeilen.forEach { assertTrue(pruefen(oeffentlich, Kette.rumpf(it), checkNotNull(it.sig))) }
        // Export-Signatur über Format-Kennung + Manifest.
        val signatur = Exportformat.json.decodeFromString(
            Exportsignatur.serializer(),
            String(dateien.getValue(Exportformat.SIGNATUR), Charsets.UTF_8),
        )
        val eingabe = Exportformat.eingabe(dateien.getValue(Exportformat.MANIFEST))
        assertTrue(pruefen(oeffentlich, eingabe, checkNotNull(signatur.signatur)))
    }

    @Test
    fun `ohne oeffentlichen Schluessel fehlt die Datei, eine unlesbare Kette ist leer`() {
        assertNull(Schluesselbeleg.datei(Quelle(null) { emptyList() }))
        val ohneKette = Schluesselbeleg.datei(Quelle(paar.public) { error("Keystore") })
        assertEquals(emptyList<String>(), checkNotNull(Schluesselbeleg.lesen(checkNotNull(ohneKette))).kette)
        val w = ProtokollWelt(File(tmp.root, "p2"))
        w.schreiben(2)
        val aus = ByteArrayOutputStream()
        Exporteur(w.datei, w.schluessel) { error("kaputt") }.schreiben(aus, null, 1L).getOrThrow()
        val dateien = Exportleser.lesen(ByteArrayInputStream(aus.toByteArray())).getOrThrow()
        assertTrue(Schluesselbeleg.DATEI !in dateien.keys)
    }

    private fun werkzeugdatei(pfad: String): File = generateSequence(File("").absoluteFile) { it.parentFile }
        .map { File(it, pfad) }
        .first { it.isFile }

    @Test
    fun `PC-Werkzeug pinnt dieselben Google-Wurzeln wie GoogleAttestierung`() {
        val skript = werkzeugdatei("tools/protokoll-pruefen.kts")
        val fingerabdruck = Regex("""(?:[0-9a-f]{2}:){31}[0-9a-f]{2}""")
        val imSkript = fingerabdruck.findAll(skript.readText()).map { it.value.replace(":", "") }.toSet()
        assertEquals(GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256, imSkript)
    }

    @Test
    fun `Fixture des PC-Selbsttests ist fuer die App-Pruefung eine gueltige Attestierung`() {
        // Gleichlauf Python-Testgenerator (erzeugen.py) ↔ Attestierungspruefung: dieselbe KeyDescription.
        val zip = werkzeugdatei("tools/testdaten/protokoll/echt-intakt.zip")
        val dateien = Exportleser.lesen(zip.inputStream()).getOrThrow()
        val beleg = checkNotNull(Schluesselbeleg.lesen(dateien.getValue(Schluesselbeleg.DATEI)))
        val fabrik = CertificateFactory.getInstance("X.509")
        val kette = beleg.kette.map { fabrik.generateCertificate(ByteArrayInputStream(Base64.getDecoder().decode(it))) }
        val gepinnt = setOf(Attestierungspruefung.wurzelSha256(kette.last().publicKey))
        val erzeugt = 1_791_849_600_000L // 2026-10-13T00:00:00Z (creationDateTime der Fixture)
        val probe = Attestierungspruefung.integritaetsprobe(kette, ByteArray(32) { it.toByte() }, gepinnt, erzeugt)
        val m = checkNotNull(probe.merkmale) { probe.fehler.orEmpty() }
        assertTrue(m.gesperrt)
        assertEquals("VERIFIED", m.zustand)
        assertEquals(202609L, m.osPatch)
        assertArrayEquals(kette.first().publicKey.encoded, Base64.getDecoder().decode(beleg.publicKey))
    }

    private companion object {
        /** Wurzel der Test-PKI aus `AttestierungsbefundTest` (EC P-256, synthetisch). */
        val WURZEL_PEM = """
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
    }
}

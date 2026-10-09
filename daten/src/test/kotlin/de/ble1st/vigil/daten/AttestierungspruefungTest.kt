package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.schluessel.Attestierungspruefung
import de.ble1st.vigil.daten.schluessel.GoogleAttestierung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

/**
 * V-02: Prüfung der Attestierungskette gegen eine gepinnte Wurzel – mit einer lokal erzeugten Test-PKI
 * (openssl, 2026-10-09): `root` (Test-Root-CA), `leaf` (von root signiert, MIT Attestation-Erweiterung,
 * Challenge = Bytes 0x00..0x1F), `plain` (von root signiert, OHNE Erweiterung), `foreign` (fremde CA),
 * `wrongleaf` (von foreign signiert, MIT Erweiterung). Die gepinnte Wurzel ist im Test die Test-Root-CA –
 * die echten Google-Wurzeln prüft der Konstantentest.
 */
class AttestierungspruefungTest {
    private val challenge = ByteArray(32) { it.toByte() }
    private val andereChallenge = ByteArray(32) { (it + 1).toByte() }

    private val root = zertifikat(ROOT_PEM)
    private val foreign = zertifikat(FOREIGN_PEM)
    private val leaf = zertifikat(LEAF_PEM)
    private val plain = zertifikat(PLAIN_PEM)
    private val wrongleaf = zertifikat(WRONGLEAF_PEM)
    private val gepinnt = setOf(Attestierungspruefung.wurzelSha256(root.publicKey))
    private val kette = listOf<Certificate>(leaf, root)

    @Test
    fun `gueltige Kette mit Challenge-Echo und gepinnter Wurzel ist attestiert`() {
        assertTrue(Attestierungspruefung.pruefen(kette, challenge, gepinnt))
    }

    @Test
    fun `Kette mit fremder Wurzel ist attestiert, wenn diese gepinnt ist - der Pin entscheidet`() {
        val fremdeWurzel = setOf(Attestierungspruefung.wurzelSha256(foreign.publicKey))
        val fremdeKette = listOf<Certificate>(wrongleaf, foreign)
        assertTrue(Attestierungspruefung.pruefen(fremdeKette, challenge, fremdeWurzel))
    }

    @Test
    fun `unbekannte Wurzel ist nicht attestiert`() {
        val fremdeWurzel = setOf(Attestierungspruefung.wurzelSha256(foreign.publicKey))
        assertFalse(Attestierungspruefung.pruefen(kette, challenge, fremdeWurzel))
        assertFalse(Attestierungspruefung.pruefen(kette, challenge, emptySet()))
    }

    @Test
    fun `gebrochene Signaturkette ist nicht attestiert`() {
        // wrongleaf ist von foreign signiert, die Kette behauptet aber root als Aussteller.
        assertFalse(Attestierungspruefung.pruefen(listOf<Certificate>(wrongleaf, root), challenge, gepinnt))
    }

    @Test
    fun `abweichender Challenge-Echo ist nicht attestiert`() {
        assertFalse(Attestierungspruefung.pruefen(kette, andereChallenge, gepinnt))
        assertFalse(Attestierungspruefung.pruefen(kette, ByteArray(0), gepinnt))
    }

    @Test
    fun `Leaf ohne Attestierungs-Erweiterung ist nicht attestiert`() {
        assertFalse(Attestierungspruefung.istAttestierungszertifikat(plain))
        assertTrue(Attestierungspruefung.istAttestierungszertifikat(leaf))
        assertFalse(Attestierungspruefung.pruefen(listOf<Certificate>(plain, root), challenge, gepinnt))
    }

    @Test
    fun `leere oder ein-elementige Kette ist nicht attestiert`() {
        assertFalse(Attestierungspruefung.pruefen(emptyList(), challenge, gepinnt))
        assertFalse(Attestierungspruefung.pruefen(listOf<Certificate>(leaf), challenge, gepinnt))
    }

    @Test
    fun `Fingerabdruck ist SHA-256 hex des DER und stabil`() {
        val erwartet =
            MessageDigest.getInstance("SHA-256").digest(leaf.encoded).joinToString("") { "%02x".format(it) }
        assertEquals(erwartet, Attestierungspruefung.fingerabdruck(leaf.encoded))
        assertEquals(64, Attestierungspruefung.fingerabdruck(leaf.encoded).length)
        assertEquals(erwartet, Attestierungspruefung.fingerabdruck(leaf.encoded))
    }

    @Test
    fun `zertifikateBase64 kodiert die Kette verlustfrei`() {
        val kodiert = Attestierungspruefung.zertifikateBase64(kette)
        assertEquals(kette.size, kodiert.size)
        kodiert.forEachIndexed { i, base64 ->
            assertTrue(Base64.getDecoder().decode(base64).contentEquals(kette[i].encoded))
        }
    }

    @Test
    fun `gepinnte Google-Wurzeln sind die zwei dokumentierten SHA-256`() {
        assertEquals(
            setOf(
                "feb2ea7551ee316ed4bb443c8293b884dbfdea40b603ee3e4f4a897e4580fbae",
                "3ee44512a1af2beb39c889490c60ea3f82e43f5d5a5532f5ab9419f676cd07ec",
            ),
            GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256,
        )
        GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256.forEach { hash ->
            assertTrue(hash.matches(Regex("[0-9a-f]{64}")))
        }
    }

    private fun zertifikat(pem: String): X509Certificate {
        val factory = CertificateFactory.getInstance("X.509")
        return factory.generateCertificate(ByteArrayInputStream(pem.trimIndent().toByteArray())) as X509Certificate
    }

    private companion object {
        val ROOT_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIDLTCCAhWgAwIBAgIUEra1hQC4cIBRTawXpnkHGko8kJYwDQYJKoZIhvcNAQEL
            BQAwJjEkMCIGA1UEAwwbVmlnaWwgVGVzdCBBdHRlc3RhdGlvbiBSb290MB4XDTI2
            MTAwOTIwMzQ1OFoXDTM2MTAwNjIwMzQ1OFowJjEkMCIGA1UEAwwbVmlnaWwgVGVz
            dCBBdHRlc3RhdGlvbiBSb290MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKC
            AQEAs5e7CKmUYM9mH6CYzR52T/2lJ0BOUjuy82SAuziLkSVS7CO72wBE8L30Dl0X
            w5wr5xFgw7srHYqnaWNolIMtqGDCsi6omf5GGpofb68SZPh+npd4HFfRbZ+7zX7X
            hV+4MVlYSI2HLmIWqRHgPKaZgkKO4ZuGzqaVnmfMSSJ5xc2MVN2qo0v9YDw9tHH+
            ILbB4tZfIl0l+mXnoMfiSQ+Q6Xy7AXN0j5AdMbaMVCXvwFduDIE5sZqLlwnGZSF+
            7TfooIWRjhwuqCR+YUmdfcyVjovz+zCTi9Vm5R0SWGmRBbviary8pndoQ+76iQuS
            1IiKEZpj7lYWeuNTBGGptJzmswIDAQABo1MwUTAdBgNVHQ4EFgQUky0+Fkmsmk7U
            /7Fx/QEYPiS72XMwHwYDVR0jBBgwFoAUky0+Fkmsmk7U/7Fx/QEYPiS72XMwDwYD
            VR0TAQH/BAUwAwEB/zANBgkqhkiG9w0BAQsFAAOCAQEANkeQHlf2N7/d/A+fLpba
            jgLvGLv2M/DCMVaijDHz7o1vmIg/jRQXimE1J5hMlr5eAOJFQVHraeRNbF7kGYJR
            d4drauY+9wE1KG4+pZXzYgkJyPCF72RWYjZmaQTcMr9fAuKagS/BPIV1ujKN1jam
            9Djubh8ymGVWh0OuiMlU2Ijb3PmNa+SmlRyCFBZMddVzwdUGiLX8b5PRbk0hWMKM
            Be5jejfncVenM3Gcm5Kru8QlqNKnphnUXfStwklHea2UaymUkm6E+DckqZLm75X/
            ddxxo69Yrx2wl7EvU5W1jN8zeR1ntTAWyDa/qH6mBczA7MNg0C3BpT5TMebELDcA
            Zg==
            -----END CERTIFICATE-----
        """.trimIndent()

        val FOREIGN_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIDGzCCAgOgAwIBAgIUfcAO6uaJDbrdjRE4rz2ht0GcNYkwDQYJKoZIhvcNAQEL
            BQAwHTEbMBkGA1UEAwwSVmlnaWwgRm9yZWlnbiBSb290MB4XDTI2MTAwOTIwMzQ1
            OFoXDTM2MTAwNjIwMzQ1OFowHTEbMBkGA1UEAwwSVmlnaWwgRm9yZWlnbiBSb290
            MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA0FXiJ7qYJJ16jQwyH+Ra
            +JSnnlou1GQUZiNZ08tn9cNLHFUIwiPt+4ftNQ3abEvXKQpVjVIBgehNt1y3RS5B
            9FU3yy5gNujvxkwTaZHtQ5bEorZNWJ+iRBuehysqFUPN31MmB7ztphkgCk5a7Go0
            G6v7VkfGZvVlURZe2moKtjWFWCnTC06YD40bVHH1NKnhBya8pBQQOOI2QKdDFp9O
            ulc2tqNVoSyp7qK2Dg47yLI5ahBYJZzWyaVWIymuyMO3NBUC5Rs952F3kteV0PF3
            Kp7YqRRZc9DvTJZiPuE/OWdrEWbwBC0MRc8TlrsK53YXdPl5yY2C04UCRKn1ibE7
            /QIDAQABo1MwUTAdBgNVHQ4EFgQUHLzL62RbqXiabi8XNsbfef+Az+wwHwYDVR0j
            BBgwFoAUHLzL62RbqXiabi8XNsbfef+Az+wwDwYDVR0TAQH/BAUwAwEB/zANBgkq
            hkiG9w0BAQsFAAOCAQEAgdm2k+NGMUB/EdIVDMnhIQdSE7rUsDHJZJsl0EcjrKtB
            Xj83ig2OLbadheZHN3H/OwM7mDwh4KRWAgWCN7n1So0S+DGLIHmmIjWBT45ghFBw
            oapKbBIqzkh8CrDaHNUDeql/FpM2g4+xh7tGYeUnSPgjN5MAyQVIWcg+xlItV0N7
            3cSe9tSgPX/R35OLbrQ5y0NtBqkBv4VNdRs2eCO+RTkBzOx3amDZhygFhOTJMxCP
            gGpEvERDJDPOLifMS+PTRtr/eYruKHEVxgfrqcZZ6rNl8vVxCbgM3ycqlUBZ5fUS
            reSG3/0QUl6D48fvtlzVoU5umIru8hKg9OAMzIos1w==
            -----END CERTIFICATE-----
        """.trimIndent()

        val LEAF_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIDWzCCAkOgAwIBAgIUGAjaIi4mfLkLPTv8hQ4xd6SKstcwDQYJKoZIhvcNAQEL
            BQAwJjEkMCIGA1UEAwwbVmlnaWwgVGVzdCBBdHRlc3RhdGlvbiBSb290MB4XDTI2
            MTAwOTIwMzQ1OFoXDTM2MTAwNjIwMzQ1OFowHTEbMBkGA1UEAwwSVmlnaWwgQXR0
            ZXN0ZWQgS2V5MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAu0eABWue
            EUyY8wDmBlxkIs4ZsdbEPdQ4NJHg7FW6LyPVQRrlKjbS+VG6ZIcWFCvD5XxEc5ea
            bu9Z3IKveD5BvFtWTNOrVhj9QCjdx6npZ6OId/HbuEoX/Q/RceIq4wtbC3A9/GAp
            IksWrC09ZBQOooYBq1bvEwPm/7C+fYwXzmW0i5yaOVn+VnTYGnzlMctEEdTFhssl
            ZsJb5Pxa+abzVXw/6CJ6qTwTeTF9p2+h4TXkUrMqhTYAfkvP3/2xXDglAevFqxWu
            VtbFj4YupnxwxSFXO+FgU0N2GFb5CLkV2Q9pVrexPx1Fn9x7KUU55leb4cvtVfu6
            gtNy29iWzT95EQIDAQABo4GJMIGGMEQGCisGAQQB1nkCAREENjA0AgECCgEBAgEE
            CgEBBCAAAQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHwQAMAAwADAdBgNV
            HQ4EFgQUfrFkbj4dh99CrVCU2aLULPYhlkowHwYDVR0jBBgwFoAUky0+Fkmsmk7U
            /7Fx/QEYPiS72XMwDQYJKoZIhvcNAQELBQADggEBAJX7Fa6ODSXxosDJq9NY4xoO
            dK4O4f/UZLRIWjO0PIQKYpII36BcTwEiBDzJhBpv9vLM51jW2C5oGVD0QHZr3CAB
            g01xFxIQEX6MB89lPToSSa1mCReusZcQLmAQh4CRM//qLb61t09JeewVZVqRimvi
            iZ/9V0cMGuSg6q9TsZmEcjgoG71+JczU8sMvzhm4F/Due9MU7xASofGUWq+2gldC
            1uHBBg7QtyS62p/FwDb+orPCJYTlu+gYS6g8vI68T+O2Toy9braC19cnw0NGiCDR
            HQd75KpNe6YvEuIdiE830SHPlrPQbOSdKaxs3cGHAYind2IlQH6r6yV4G6CPxLk=
            -----END CERTIFICATE-----
        """.trimIndent()

        val PLAIN_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIDEDCCAfigAwIBAgIUGAjaIi4mfLkLPTv8hQ4xd6SKstgwDQYJKoZIhvcNAQEL
            BQAwJjEkMCIGA1UEAwwbVmlnaWwgVGVzdCBBdHRlc3RhdGlvbiBSb290MB4XDTI2
            MTAwOTIwMzQ1OFoXDTM2MTAwNjIwMzQ1OFowGjEYMBYGA1UEAwwPVmlnaWwgUGxh
            aW4gS2V5MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAlMLDjjL/hs/9
            KbGv0irJ/orKHOtEVOQN3/8YXgePJc/1RPVDsC0ZgSk3DITK/lWV2OdPY7Wi2bpF
            L8psYdVXe46HDZHl1DrNl33EKp4ufe5Kh7Y+avXhqWvmMdjOmKprwo++AnAHBcQh
            QIOf9y72uLW+RechSXu7mqqH7zdjuL4QH4iOXVkm+B2HWMpC9x5fiCx3+MbHPIBb
            5XFAwk8VCKqhWQI+MPyeQM75VirsiWr3JKeJLgb6++8jTOLuPJjQAlJErJuj+miS
            DwiFYa24cmtxk8aruds8OgxNgmWLlkwHjQyfwJDMDkujmzbVgbpbnzZ/un9M92+U
            Q+VPlbC2EQIDAQABo0IwQDAdBgNVHQ4EFgQUnJSMG8y1+I4oQ3AFOuo0/Ri16Usw
            HwYDVR0jBBgwFoAUky0+Fkmsmk7U/7Fx/QEYPiS72XMwDQYJKoZIhvcNAQELBQAD
            ggEBADYlIecPhQNY30+v044QfAprnYh6Aiuc08ykckRAROI/1+yBR4xO3sA5lk+E
            nVxPS5pvT4pF8P1PISMdqBwjaJwhUzEgytyKKj/LW92qV/EL6plwyD63xrAUn8Fh
            8dy5yaQnezrHaHZDLnuKBhwY/uLmphjGb4I8dBWdcfhYJrxMEtiIkYzdxLeC9tue
            BrXQ8I6rtyGfaVlKVvGNQuM62IqB8cVkOw5QaOPlR51Mu8v++BrABuJIv9qG77QR
            QQh2BPOD+iFFrtTIJySEX9FJEXiDFpwSR+/BGp3uQNPXdUzoyziaICpQ35ESCMAy
            EbqQXSs+wAJTpUYctkz+1BvzvaE=
            -----END CERTIFICATE-----
        """.trimIndent()

        val WRONGLEAF_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIDUDCCAjigAwIBAgIUJS5mJDaRxrtHhs84+LgGnxaJKDYwDQYJKoZIhvcNAQEL
            BQAwHTEbMBkGA1UEAwwSVmlnaWwgRm9yZWlnbiBSb290MB4XDTI2MTAwOTIwMzQ1
            OFoXDTM2MTAwNjIwMzQ1OFowGzEZMBcGA1UEAwwQVmlnaWwgV3JvbmcgTGVhZjCC
            ASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAOdr4n5IAE8CuKyYOLOJdeW9
            ns1OHiBH4FzKeYINrrb5kjZxz6n61fbAiEG3VNDpKgP3v2hLJJIClrirTB6QM7fN
            E+FuWGA/Z56OXHJGkaz+1tQ5iPTXIBo9jcqBZna1lpgkrC2j2mjAVQzYDCl6dhJP
            o+/DS1PTlassmvmhHjjwHGtCSoy4PGo4I/e9z19Xtrlo3IH99bMn4RXmMPCBzJCN
            qjnzq0lCMkyGBfDyTrJWXt9GOk8ZjyeSbnvGU8ztT0MrKrZp6pxL1eYEic5R+zC7
            5LZdumxBv3veJ6ju4LIJdVK0BgTddlDK30RyuEFYRIF2GEuZrgActBnyGQ2arV0C
            AwEAAaOBiTCBhjBEBgorBgEEAdZ5AgERBDYwNAIBAgoBAQIBBAoBAQQgAAECAwQF
            BgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8EADAAMAAwHQYDVR0OBBYEFMuJwN49
            /TBgY4J3Oj1RQbdyguYJMB8GA1UdIwQYMBaAFBy8y+tkW6l4mm4vFzbG33n/gM/s
            MA0GCSqGSIb3DQEBCwUAA4IBAQAsztyeUg5VCJlwGtgUMeYGTuqw3ityUQj1NmEa
            +wS0ckpQaql9zSQJVJuxqPtnL8Q1voEh6chuF9nkoIFvXSwcD9CW9SIHNtQelwks
            4wmf8nvCuO4H0YQ6sv3psUYbnvR2pt8Fgcw5xmjznAV95VieBLzkrwlC+HuvpAMJ
            gqgJAMK/01NPIQkVsMS8hediw4OnaHF7bebZ8zMPbqBSuyPPjlAsd4WpRUPN3TlH
            ZWg9ac4fpj9eLrjiBcvZOjnIf9XeedNM982Uw2zcWzHuqrzzN/2YYj0HNuqhRLc2
            ZQGzLCbsINCgH2cOKAhAZFQeziec4TZtuEN4BJl/EpjXmXpC
            -----END CERTIFICATE-----
        """.trimIndent()
    }
}

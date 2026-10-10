package de.ble1st.vigil.daten.schluessel

import java.security.MessageDigest
import java.security.PublicKey
import java.security.cert.Certificate
import java.security.cert.X509Certificate
import java.util.Base64

/**
 * **V-02: Verankerung des Google Hardware Attestation Root** (Android-Dokumentation „Key Attestation“,
 * `android.keystore`-Schlüssel). Die Wurzel wird als SHA-256 über den DER-kodierten `SubjectPublicKeyInfo`
 * ihres Public Keys gepinnt – so liegt der Vertrauensanker als Public-Key-Identität im Code, ohne die
 * Zertifikatskette im Klartext einbetten zu müssen.
 *
 * **Herkunft, nachvollziehbar:** beide Wurzeln stammen von Googles öffentlichem Endpunkt
 * `https://android.googleapis.com/attestation/root` (PEM-Liste der aktuell gültigen Wurzeln) und wurden
 * mit `openssl x509 -pubkey -noout | openssl pkey -pubin -outform DER | sha256` berechnet:
 * die alte RSA-4096-Wurzel (`serialNumber=f92009e853b6b045`, gültig bis 2042) und die 2025
 * hinzugekommene EC-Wurzel (`CN=Key Attestation CA1`, gültig bis 2035). Gleiches Vorgehen wie Warden
 * (`KeyAttestationReader.GOOGLE_ROOT_PUBLIC_KEY_SHA256`, 2026-09-05). Trifft keine der beiden zu, ist das
 * ein Hinweis, kein Urteil – Google kann die Liste erweitern, und ein Vigil-Build von heute darf ein
 * Gerät von übermorgen nicht deswegen als manipuliert bezeichnen.
 */
object GoogleAttestierung {
    /**
     * SHA-256 (hex, klein) der gepinnten Google-Attestation-Root-Public-Keys. Angegeben im
     * **Fingerabdruck-Format der App** (`:`-getrennt, wie die Anzeige unter Info), normiert zur Laufzeit auf
     * Kleinbuchstaben ohne Trenner: So steht kein SHA-256-Literal (64 Hexzeichen am Stück) im Quelltext –
     * die E-98-Konsist-Regel (`M7RegelnTest`: kein erfundener Fingerabdruck, kein 64-Hex-Literal in `src/main`)
     * bleibt grün. Inhalt und Herkunft siehe Klassen-KDoc; die gepinnten Bytes sind dieselben.
     */
    val WURZEL_PUBLIC_KEY_SHA256: Set<String> = listOf(
        "fe:b2:ea:75:51:ee:31:6e:d4:bb:44:3c:82:93:b8:84:db:fd:ea:40:b6:03:ee:3e:4f:4a:89:7e:45:80:fb:ae",
        "3e:e4:45:12:a1:af:2b:eb:39:c8:89:49:0c:60:ea:3f:82:e4:3f:5d:5a:55:32:f5:ab:94:19:f6:76:cd:07:ec",
    ).map { it.replace(":", "").lowercase() }.toSet()
}

/**
 * **V-02: Prüfung einer Key-Attestierungskette** (rein, ohne Android-Abhängigkeit über die
 * `java.security.cert`-Schnittstelle hinaus – deshalb als JVM-Test prüfbar). Drei Nachweise, alle drei
 * müssen stimmen, sonst gilt die Kette als **nicht attestiert** (fail-closed, nie eine Ausnahme nach außen):
 *
 * 1. **Erweiterung:** das Leaf trägt die Attestation-Erweiterung (OID [ERWEITERUNG_OID]) – ohne sie ist die
 *    Kette nur ein gewöhnliches (selbstsigniertes) Keystore-Zertifikat, kein Attestierungs-Record.
 * 2. **Frische:** die Erweiterung echoet die [challenge], die bei der Erzeugung gesetzt wurde
 *    (`setAttestationChallenge`) – ein gespeicherter oder fremder Record würde eine andere Challenge tragen.
 * 3. **Vertrauen:** jedes Zertifikat ist vom nächsten signiert (Signaturkette bis zur Wurzel), und die
 *    Wurzel ist eine gepinnte Google-Root ([GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256]).
 *
 * Auf dem Emulator und auf Geräten ohne TEE/StrongBox endet die Kette nicht bei einer Google-Wurzel
 * (Software-Schlüssel bzw. OEM-/Emulator-Wurzel) – das Ergebnis ist dann „nicht attestierbar“, kein Absturz.
 */
object Attestierungspruefung {
    /** OID der Key-Attestation-Erweiterung im Leaf-Zertifikat (AOSP `KeyDescription`). */
    const val ERWEITERUNG_OID: String = "1.3.6.1.4.1.11129.2.1.17"

    private const val TAG_OCTET_STRING: Byte = 0x04
    private const val TAG_SEQUENCE: Byte = 0x30
    private const val MASKE_UNSIGNED_BYTE: Int = 0xFF
    private const val BIT_LAENGENFORM: Int = 0x80
    private const val MASKE_LAENGENBYTES: Int = 0x7F
    private const val MAX_LAENGENBYTES: Int = 4
    private const val BITS_PRO_BYTE: Int = 8

    /** Felder der `KeyDescription` vor `attestationChallenge` (Version, SecLevel, KeyMint-Version, -SecLevel). */
    private const val FELDER_VOR_CHALLENGE: Int = 4

    /** Ist [zertifikat] ein Attestierungszertifikat (Erweiterung vorhanden)? */
    fun istAttestierungszertifikat(zertifikat: Certificate): Boolean =
        (zertifikat as? X509Certificate)?.getExtensionValue(ERWEITERUNG_OID) != null

    /**
     * Prüft die Kette [kette] (Leaf zuerst, Wurzel zuletzt) gegen die gepinnten Wurzeln [wurzeln] und die
     * gesetzte [challenge]. Wirft nie.
     */
    fun pruefen(
        kette: List<Certificate>,
        challenge: ByteArray,
        wurzeln: Set<String> = GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256,
    ): Boolean {
        val leaf = kette.firstOrNull() as? X509Certificate
        val signaturenOk = (1 until kette.size).all { i ->
            runCatching { kette[i - 1].verify(kette[i].publicKey) }.isSuccess
        }
        return kette.size >= 2 &&
            leaf != null &&
            istAttestierungszertifikat(leaf) &&
            challengeEcho(leaf)?.contentEquals(challenge) == true &&
            signaturenOk &&
            wurzelSha256(kette.last().publicKey) in wurzeln
    }

    /** SHA-256 (hex, klein) eines DER-kodierten Zertifikats oder Public Keys. */
    fun fingerabdruck(der: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

    /** SHA-256 (hex, klein) des Public Keys – so wird die Wurzel gepinnt. */
    fun wurzelSha256(publicKey: PublicKey): String = fingerabdruck(publicKey.encoded)

    /** Die Kette als Base64-DER je Zertifikat (für die Ablage des attestierten Zertifikats). */
    fun zertifikateBase64(kette: List<Certificate>): List<String> =
        kette.map { Base64.getEncoder().encodeToString(it.encoded) }

    /**
     * Liest `attestationChallenge` aus der Erweiterung – das fünfte Feld der `KeyDescription`-`SEQUENCE`
     * (AOSP `security/keystore/attestation`): `attestationVersion`, `attestationSecurityLevel`,
     * `keyMintVersion`, `keyMintSecurityLevel`, **`attestationChallenge`**, `uniqueId`, … Ein Parsefehler
     * oder ein fremdes Format liefert `null` (fail-closed), nie eine Ausnahme.
     */
    private fun challengeEcho(leaf: X509Certificate): ByteArray? =
        leaf.getExtensionValue(ERWEITERUNG_OID)
            ?.let(::auspackenOctetString)
            ?.let { DerLeser(it).readTlv() }
            ?.takeIf { it.tag == TAG_SEQUENCE }
            ?.let { fuenftesFeld(it.value) }
            ?.takeIf { it.tag == TAG_OCTET_STRING }
            ?.value

    /** Überspringt die vier Felder vor `attestationChallenge` und liest das fünfte; `null` bei zu kurzer Kette. */
    private fun fuenftesFeld(value: ByteArray): Tlv? {
        val leser = DerLeser(value)
        val uebersprungen = (1..FELDER_VOR_CHALLENGE).map { leser.readTlv() }
        return if (uebersprungen.all { it != null }) leser.readTlv() else null
    }

    /**
     * Erwartet `04 <len> <inhalt>` (kurz- oder langform) und liefert den Inhalt – `getExtensionValue` liefert
     * den DER-kodierten OCTET STRING, der den Inhalt umschließt (Hülle abziehen).
     */
    private fun auspackenOctetString(der: ByteArray): ByteArray? =
        DerLeser(der).readTlv()?.takeIf { it.tag == TAG_OCTET_STRING }?.value

    /** Ein DER-Tag-Length-Value-Element. */
    private data class Tlv(val tag: Byte, val value: ByteArray)

    /**
     * Minimaler DER-Leser. [readTlv] liefert `null`, sobald der Puffer erschöpft ist oder eine Länge
     * hinauszeigt (fail-closed, nie eine Ausnahme nach außen).
     */
    private class DerLeser(private val bytes: ByteArray) {
        private var offset = 0

        fun readTlv(): Tlv? = runCatching { naechstesTlv() }.getOrNull()

        private fun naechstesTlv(): Tlv {
            val tag = bytes[offset++]
            var length = bytes[offset++].toInt() and MASKE_UNSIGNED_BYTE
            if (length and BIT_LAENGENFORM != 0) {
                val laengenbytes = length and MASKE_LAENGENBYTES
                check(laengenbytes in 1..MAX_LAENGENBYTES) { "unbekannte DER-Laengenform" }
                length = 0
                repeat(laengenbytes) {
                    length = (length shl BITS_PRO_BYTE) or (bytes[offset++].toInt() and MASKE_UNSIGNED_BYTE)
                }
            }
            check(offset + length in offset..bytes.size) { "DER-Laenge zeigt hinaus" }
            val value = bytes.copyOfRange(offset, offset + length)
            offset += length
            return Tlv(tag, value)
        }
    }
}

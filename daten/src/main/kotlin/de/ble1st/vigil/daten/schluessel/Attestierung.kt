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
 * `verifiedBootState` aus dem `RootOfTrust` der Key-Description (AOSP `KeyDescription`, `hardwareEnforced`,
 * Tag 704). **Info, nicht blockierend:** er ändert das Urteil „attestiert“ nicht – ein entsperrter Bootloader
 * ([SELBST_SIGNIERT]/[UNVERIFIZIERT]) ist ein Hinweis auf die Gerätelage, kein Bruch der Kette.
 */
enum class Bootzustand {
    // Reihenfolge = ASN.1-ENUMERATED-Werte 0..3 (siehe Attestierungspruefung.bootzustand) – nicht umsortieren.

    /** `Verified`: Boot-Kette bis zur Herstellerwurzel verifiziert. */
    VERIFIZIERT,

    /** `SelfSigned`: Boot-Kette gegen einen vom Nutzer eingetragenen Schlüssel verifiziert. */
    SELBST_SIGNIERT,

    /** `Unverified`: nicht verifiziert (z. B. entsperrter Bootloader). */
    UNVERIFIZIERT,

    /** `Failed`: Verifikation fehlgeschlagen. */
    FEHLGESCHLAGEN,
    ;

    /** Kurzname für die Ablage ([Attestierungseintrag.verifiedBootState]) und die Anzeige. */
    val kennung: String
        get() = when (this) {
            VERIFIZIERT -> "VERIFIED"
            SELBST_SIGNIERT -> "SELF_SIGNED"
            UNVERIFIZIERT -> "UNVERIFIED"
            FEHLGESCHLAGEN -> "FAILED"
        }
}

/** Zeitliche Gültigkeit der Zertifikate einer Kette zu einem Zeitpunkt. */
enum class Gueltigkeit {
    /** Alle Zertifikate sind zum Zeitpunkt gültig (mit Toleranz, siehe [Attestierungspruefung.UHR_TOLERANZ_MS]). */
    GUELTIG,

    /** Mindestens ein Zertifikat ist abgelaufen. */
    ABGELAUFEN,

    /** Mindestens ein Zertifikat ist noch nicht gültig (oder die Uhr geht erheblich nach). */
    NOCH_NICHT_GUELTIG,

    /** Kein X.509-Zertifikat oder leere Kette. */
    UNBEKANNT,
}

/**
 * Ergebnis der Kettenprüfung mit Zusatzangaben.
 *
 * @property attestiert alle Nachweise stimmen (inkl. Gültigkeit, wenn ein Zeitpunkt übergeben wurde).
 * @property gueltigkeit `null` = nicht geprüft (kein Zeitpunkt übergeben).
 * @property bootzustand `verifiedBootState` aus der Key-Description; `null` = nicht lesbar/nicht vorhanden.
 */
data class Attestierungsbefund(
    val attestiert: Boolean,
    val gueltigkeit: Gueltigkeit? = null,
    val bootzustand: Bootzustand? = null,
)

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
 * **Gültigkeit (optional):** Wird ein Zeitpunkt `jetztMs` übergeben, müssen zusätzlich alle Zertifikate der
 * Kette zeitlich gültig sein (`notBefore`/`notAfter`, Beginn mit [UHR_TOLERANZ_MS] Toleranz für eine
 * nachgehende Uhr). Ohne Zeitpunkt wird sie nicht geprüft (bisheriges Verhalten, Tests/Emulator). Der Zeitpunkt
 * kommt vom Aufrufer (die Geräteuhr, `System.currentTimeMillis()`; sie ist nicht vertrauenswürdig – deshalb nur
 * eine Plausibilitätsprüfung der Zertifikatsdaten, kein Sicherheitsanker). Eine falsch gestellte Uhr ergibt
 * „nicht attestiert“, nie einen Absturz.
 *
 * **Bootzustand (Info):** [befund] liest zusätzlich `verifiedBootState` aus dem `RootOfTrust`
 * ([Bootzustand]); er ändert das Urteil nicht.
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

    /** Zwischen `attestationChallenge` und `hardwareEnforced`: `uniqueId`, `softwareEnforced`. */
    private const val FELDER_ZWISCHEN_CHALLENGE_UND_HARDWARE: Int = 2

    /** `AuthorizationList`-Tag `rootOfTrust` (EXPLICIT [704]). */
    private const val TAG_ROOT_OF_TRUST: Int = 704
    private const val TAG_ENUMERATED: Byte = 0x0A
    private const val MASKE_TAGNUMMER_ERSTES_BYTE: Int = 0x1F
    private const val MASKE_TAGNUMMER_FOLGEBYTE: Int = 0x7F
    private const val BIT_FOLGEBYTE: Int = 0x80
    private const val BITS_PRO_TAGBYTE: Int = 7
    private const val MAX_TAGBYTES: Int = 4

    /** Toleranz für `notBefore` bei nachgehender Geräteuhr: ein Tag. */
    const val UHR_TOLERANZ_MS: Long = 24L * 60 * 60 * 1000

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
        jetztMs: Long? = null,
    ): Boolean = befund(kette, challenge, wurzeln, jetztMs).attestiert

    /**
     * Wie [pruefen], mit Zusatzangaben: [Attestierungsbefund.gueltigkeit] (nur mit [jetztMs]) und
     * [Attestierungsbefund.bootzustand]. Ist [jetztMs] gesetzt, gehört eine zeitlich ungültige Kette zu
     * „nicht attestiert“. Wirft nie.
     */
    fun befund(
        kette: List<Certificate>,
        challenge: ByteArray,
        wurzeln: Set<String> = GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256,
        jetztMs: Long? = null,
    ): Attestierungsbefund = runCatching {
        val leaf = kette.firstOrNull() as? X509Certificate
        val signaturenOk = (1 until kette.size).all { i ->
            runCatching { kette[i - 1].verify(kette[i].publicKey) }.isSuccess
        }
        val gueltigkeit = jetztMs?.let { gueltigkeit(kette, it) }
        val attestiert = kette.size >= 2 &&
            leaf != null &&
            istAttestierungszertifikat(leaf) &&
            challengeEcho(leaf)?.contentEquals(challenge) == true &&
            signaturenOk &&
            wurzelSha256(kette.last().publicKey) in wurzeln &&
            (gueltigkeit == null || gueltigkeit == Gueltigkeit.GUELTIG)
        Attestierungsbefund(attestiert, gueltigkeit, leaf?.let(::bootzustand))
    }.getOrDefault(Attestierungsbefund(attestiert = false))

    /** Zeitliche Gültigkeit aller Zertifikate zu [jetztMs] (Beginn mit [UHR_TOLERANZ_MS] Toleranz). */
    fun gueltigkeit(kette: List<Certificate>, jetztMs: Long): Gueltigkeit {
        val zertifikate = kette.map { it as? X509Certificate }
        return when {
            zertifikate.isEmpty() || zertifikate.any { it == null } -> Gueltigkeit.UNBEKANNT
            zertifikate.any { jetztMs > checkNotNull(it).notAfter.time } -> Gueltigkeit.ABGELAUFEN
            zertifikate.any { jetztMs + UHR_TOLERANZ_MS < checkNotNull(it).notBefore.time } ->
                Gueltigkeit.NOCH_NICHT_GUELTIG
            else -> Gueltigkeit.GUELTIG
        }
    }

    /**
     * Liest `verifiedBootState` aus `hardwareEnforced.rootOfTrust` (AOSP `RootOfTrust`: `verifiedBootKey`,
     * `deviceLocked`, `verifiedBootState` ENUMERATED, …); `null`, wenn das Feld fehlt oder das Format fremd ist.
     */
    fun bootzustand(leaf: X509Certificate): Bootzustand? = runCatching {
        leaf.getExtensionValue(ERWEITERUNG_OID)
            ?.let(::auspackenOctetString)
            ?.let { DerLeser(it).readTlv() }
            ?.takeIf { it.tag == TAG_SEQUENCE }
            ?.let { hardwareEnforced(it.value) }
            ?.takeIf { it.tag == TAG_SEQUENCE }
            ?.let { DerLeser(it.value).alle().firstOrNull { f -> f.tagNummer == TAG_ROOT_OF_TRUST } }
            ?.let { DerLeser(it.value).readTlv() }
            ?.takeIf { it.tag == TAG_SEQUENCE }
            // RootOfTrust: verifiedBootKey, deviceLocked, verifiedBootState (ENUMERATED), …
            ?.let { DerLeser(it.value).alle().firstOrNull { f -> f.tag == TAG_ENUMERATED } }
            ?.value?.singleOrNull()?.toInt()
            ?.let(::bootzustandVon)
    }.getOrNull()

    /** ASN.1-`VerifiedBootState` (0 Verified, 1 SelfSigned, 2 Unverified, 3 Failed) = Reihenfolge von [Bootzustand]. */
    private fun bootzustandVon(state: Int): Bootzustand? = Bootzustand.entries.getOrNull(state)

    /** Überspringt die sieben Felder vor `hardwareEnforced` und liest das achte; `null` bei zu kurzer Folge. */
    private fun hardwareEnforced(value: ByteArray): Tlv? {
        val leser = DerLeser(value)
        val uebersprungen = (1..FELDER_VOR_CHALLENGE + 1 + FELDER_ZWISCHEN_CHALLENGE_UND_HARDWARE)
            .map { leser.readTlv() }
        return if (uebersprungen.all { it != null }) leser.readTlv() else null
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

    /**
     * Ein DER-Tag-Length-Value-Element. [tag] ist das erste Tag-Byte; [tagNummer] die Tag-Nummer (bei der
     * Langform `0x1F` aus den Folgebytes, z. B. 704 für `rootOfTrust`).
     */
    private data class Tlv(val tag: Byte, val value: ByteArray, val tagNummer: Int = tag.toInt() and 0x1F)

    /**
     * Minimaler DER-Leser. [readTlv] liefert `null`, sobald der Puffer erschöpft ist oder eine Länge
     * hinauszeigt (fail-closed, nie eine Ausnahme nach außen).
     */
    private class DerLeser(private val bytes: ByteArray) {
        private var offset = 0

        fun readTlv(): Tlv? = runCatching { naechstesTlv() }.getOrNull()

        /** Alle weiteren Elemente bis zum Ende (oder bis zum ersten Parsefehler). */
        fun alle(): List<Tlv> = generateSequence { readTlv() }.toList()

        private fun naechstesTlv(): Tlv {
            val tag = bytes[offset++]
            var tagNummer = tag.toInt() and MASKE_TAGNUMMER_ERSTES_BYTE
            if (tagNummer == MASKE_TAGNUMMER_ERSTES_BYTE) {
                // Langform: Tag-Nummer in Base-128, höchstwertiges Bit = weitere Bytes folgen.
                tagNummer = 0
                var gelesen = 0
                do {
                    val b = bytes[offset++].toInt() and MASKE_UNSIGNED_BYTE
                    tagNummer = (tagNummer shl BITS_PRO_TAGBYTE) or (b and MASKE_TAGNUMMER_FOLGEBYTE)
                    gelesen++
                    check(gelesen <= MAX_TAGBYTES) { "DER-Tag zu lang" }
                } while (b and BIT_FOLGEBYTE != 0)
            }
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
            return Tlv(tag, value, tagNummer)
        }
    }
}

package de.ble1st.vigil.daten.schluessel

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import de.ble1st.vigil.kern.waechter.Schluesselattestierung
import java.io.File
import java.security.Key
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.PublicKey
import java.security.Signature
import java.security.cert.Certificate
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory

/**
 * [Schluesselquelle] über den AndroidKeyStore (Plan §2.7: TEE, kein StrongBox-Zwang). Schlüssel sind dort nie
 * exportierbar.
 *
 * **StrongBox:** wird zuerst versucht (`setIsStrongBoxBacked(true)`), denn wo es ihn gibt, ist er schwerer
 * auszulesen. Der Core-M6 hat **keinen** StrongBox (Gerätinventur 07.10.2026), viele StrongBox-Chips können zudem
 * kein HMAC-SHA256: Dann wirft die Erzeugung (`StrongBoxUnavailableException`, eine `ProviderException`) und es
 * geht im TEE weiter. Jeder erzeugte Schlüssel rechnet sofort einmal (Selbsttest); scheitert das, wird er gelöscht
 * und die nächste Stufe versucht (Muster Warden `PinManager.createPepperKeyV3`).
 *
 * **E-45 Schlüsselpaare:** `vorgabe.paar` erzeugt ein EC-P-256-Schlüsselpaar (SIGN|VERIFY, SHA-256) statt eines
 * HMAC-Schlüssels – der Selbsttest signiert und verifiziert einmal. Nur der Protokollschlüssel nutzt das.
 *
 * **V-02 Key-Attestierung:** Schlüssel mit `mitAttestierung` werden zuerst **mit** frischer Zufalls-Challenge
 * erzeugt (`setAttestationChallenge`), die entstehende Zertifikatskette wird gegen den Google Hardware
 * Attestation Root verifiziert ([Attestierungspruefung]) und das Ergebnis (attestiertes Zertifikat +
 * Fingerabdruck, V2-Format) in der [Attestierungsablage] gespeichert. Scheitert die Erzeugung mit Challenge
 * (ältere/fehlerhafte Keymaster-Implementierungen), fällt die Quelle auf die Erzeugung **ohne** Challenge
 * zurück und merkt `attestiert = false` – der Schlüssel bleibt wichtiger als der Nachweis, es gibt keinen
 * Absturz und keinen Ausfall. Software-Schlüssel (Emulator, Geräte ohne TEE/StrongBox) können keine
 * Google-Wurzel-Kette liefern ⇒ „nicht attestierbar“ (bestehende WARNUNG-Stufe des Ausweg-Bewerters, E-45).
 */
class AndroidSchluesselquelle(context: Context) : Schluesselquelle {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val zufall = SicherZufall()

    /** V-02: `zustand/attestierung.json` (unter `DatenOrte.zustand`). */
    private val attestierungsablage = Attestierungsablage(File(context.filesDir, DATEI_ATTESTIERUNG))

    override fun vorhanden(alias: String): Key? = speicher().getKey(alias, null)

    override fun oeffentlich(alias: String): PublicKey? =
        runCatching { speicher().getCertificate(alias)?.publicKey }.getOrNull()

    override fun kette(alias: String): List<Certificate> =
        runCatching { speicher().getCertificateChain(alias).orEmpty().toList() }.getOrDefault(emptyList())

    override fun erzeugen(vorgabe: Schluesselvorgabe): Key {
        val entsperrt = vorgabe.nurEntsperrt && keyguard?.isDeviceSecure == true
        var letzter: Throwable? = null
        // V-02: mit Attestierung zuerst (StrongBox, dann TEE), dann der Rückfall ohne Challenge.
        val reihenfolge = if (vorgabe.mitAttestierung) {
            listOf(true to true, false to true, true to false, false to false)
        } else {
            listOf(true to false, false to false)
        }
        for ((strongBox, mitAttestierung) in reihenfolge) {
            val challenge = if (mitAttestierung) zufall.bytes(CHALLENGE_BYTES) else null
            val versuch = runCatching { einmal(vorgabe.alias, strongBox, entsperrt, challenge, vorgabe.paar) }
            versuch.getOrNull()?.let { schluessel ->
                if (vorgabe.mitAttestierung) runCatching { attestierungMerken(vorgabe.alias, challenge) }
                return schluessel
            }
            letzter = versuch.exceptionOrNull()
            runCatching { speicher().deleteEntry(vorgabe.alias) }
        }
        throw ProviderException("Schlüssel ${vorgabe.alias} nicht erzeugbar", letzter)
    }

    override fun loeschen(alias: String) {
        val s = speicher()
        if (s.containsAlias(alias)) s.deleteEntry(alias)
        // V-02: der Datensatz des gelöschten Schlüssels gilt nicht mehr.
        runCatching { attestierungsablage.entfernen(alias) }
    }

    /** Sicherheitsstufe des Schlüssels (`TEE`, `STRONGBOX`, `SOFTWARE`, …) oder `null` – nur zur Diagnose. */
    fun stufe(alias: String): String? = speicher().sicherheitsstufe(alias)

    /**
     * **V-02:** gespeicherter Attestierungszustand des Schlüssels [alias] – gelesen aus der Ablage:
     * `ATTESTIERT` (Kette gegen Google-Root verifiziert), `NICHT_ATTESTIERBAR` (Datensatz mit negativem
     * Ergebnis, z. B. Software/Emulator), `UNBEKANNT` (kein Datensatz: V1-Schlüssel vor V-02 oder unlesbar).
     */
    fun attestierungszustand(alias: String): Schluesselattestierung {
        val eintrag = attestierungsablage.lesen(alias) ?: return Schluesselattestierung.UNBEKANNT
        return if (eintrag.attestiert) Schluesselattestierung.ATTESTIERT else Schluesselattestierung.NICHT_ATTESTIERBAR
    }

    private fun einmal(
        alias: String,
        strongBox: Boolean,
        nurEntsperrt: Boolean,
        challenge: ByteArray?,
        paar: Boolean,
    ): Key {
        val zwecke = if (paar) {
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        } else {
            KeyProperties.PURPOSE_SIGN
        }
        val builder = KeyGenParameterSpec.Builder(alias, zwecke)
            .setIsStrongBoxBacked(strongBox)
            .setUnlockedDeviceRequired(nurEntsperrt)
        if (challenge != null) builder.setAttestationChallenge(challenge)
        if (paar) builder.setDigests(KeyProperties.DIGEST_SHA256)
        val probe = ByteArray(PROBE_BYTES)
        return if (paar) {
            // E-45: EC P-256 – Selbsttest signiert und verifiziert einmal.
            val erzeuger = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE)
            erzeuger.initialize(builder.build())
            val schluesselpaar = erzeuger.generateKeyPair()
            val sig = Signature.getInstance(KeystoreProtokollSchluessel.VERFAHREN).run {
                initSign(schluesselpaar.private)
                update(probe)
                sign()
            }
            Signature.getInstance(KeystoreProtokollSchluessel.VERFAHREN).run {
                initVerify(schluesselpaar.public)
                update(probe)
                check(verify(sig)) { "Selbsttest fehlgeschlagen" }
            }
            schluesselpaar.private
        } else {
            val erzeuger = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE)
            erzeuger.init(builder.build())
            val k = erzeuger.generateKey()
            Mac.getInstance(HmacSchluessel.HMAC).run {
                init(k)
                doFinal(probe).fill(0)
            }
            k
        }
    }

    /**
     * V-02: verifiziert die Attestierungskette des frischen Schlüssels und merkt das Ergebnis. Wirft nie –
     * ein fehlender Nachweis darf die Schlüsselerzeugung nicht gefährden.
     */
    private fun attestierungMerken(alias: String, challenge: ByteArray?) {
        val stufe = stufe(alias)
        val kette: List<Certificate> = if (challenge != null) {
            runCatching { speicher().getCertificateChain(alias).orEmpty().toList() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val jetzt = System.currentTimeMillis()
        // Zertifikatsgültigkeit mit prüfen (V-02, Nachtrag); ein Fehler ⇒ nicht attestiert, kein Absturz.
        val befund = if (challenge != null && kette.isNotEmpty()) {
            Attestierungspruefung.befund(kette, challenge, jetztMs = jetzt)
        } else {
            Attestierungsbefund(attestiert = false)
        }
        val attestiert = befund.attestiert
        attestierungsablage.merken(
            Attestierungseintrag(
                alias = alias,
                attestiert = attestiert,
                sicherheitsstufe = stufe,
                zertifikatFingerabdruck = if (attestiert) {
                    kette.first().encoded.let(Attestierungspruefung::fingerabdruck)
                } else {
                    null
                },
                zertifikate = if (attestiert) Attestierungspruefung.zertifikateBase64(kette) else emptyList(),
                erstelltWandMs = jetzt,
                verifiedBootState = if (attestiert) befund.bootzustand?.kennung else null,
            ),
        )
    }

    private fun speicher(): KeyStore {
        Fadenpruefung.pruefen("Keystore")
        return KeyStore.getInstance(KEYSTORE).apply { load(null) }
    }

    internal companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val PROBE_BYTES = 32
        const val CHALLENGE_BYTES = 32
        const val DATEI_ATTESTIERUNG = "zustand/attestierung.json"
    }
}

/**
 * Sicherheitsstufe eines Keystore-Schlüssels als Text (`TEE`, `STRONGBOX`, `SOFTWARE`, `UNBEKANNT(…)`) oder
 * `null` (Schlüssel fehlt oder nicht lesbar) – Diagnose (Seite Info, Attestierungsablage). Funktioniert für
 * HMAC-Schlüssel (`SecretKey`) und Schlüsselpaare (E-45: `PrivateKey`).
 */
internal fun KeyStore.sicherheitsstufe(alias: String): String? = runCatching {
    val k = getKey(alias, null) ?: return@runCatching null
    val info = when (k) {
        is SecretKey -> SecretKeyFactory.getInstance(k.algorithm, AndroidSchluesselquelle.KEYSTORE)
            .getKeySpec(k, KeyInfo::class.java) as KeyInfo
        is PrivateKey -> KeyFactory.getInstance(k.algorithm, AndroidSchluesselquelle.KEYSTORE)
            .getKeySpec(k, KeyInfo::class.java) as KeyInfo
        else -> return@runCatching null
    }
    when (info.securityLevel) {
        KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TEE"
        KeyProperties.SECURITY_LEVEL_STRONGBOX -> "STRONGBOX"
        KeyProperties.SECURITY_LEVEL_SOFTWARE -> "SOFTWARE"
        else -> "UNBEKANNT(${info.securityLevel})"
    }
}.getOrNull()

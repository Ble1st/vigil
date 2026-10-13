package de.ble1st.vigil.daten.schluessel

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import de.ble1st.vigil.kern.waechter.Kanarienvogel
import de.ble1st.vigil.kern.waechter.Kanarienzustand
import de.ble1st.vigil.kern.waechter.Schluesselattestierung
import java.security.KeyStore
import java.security.cert.Certificate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * **Kanarienschlüssel** `vigil_kanarie` des Biometrie-Wächters #34 (Warden `BiometricWatch.AndroidKanarienvogel`):
 * AES im Keystore (TEE), `setUserAuthenticationRequired(true)` ohne Gültigkeitsdauer (Biometrie je Vorgang) und
 * `setInvalidatedByBiometricEnrollment(true)` – **getrennt** vom Nachweis-Schlüssel `vigil_biometrie` (der wird nur
 * angelegt, wenn der Nutzer Biometrie als Nachweis zulässt). Er verschlüsselt nie etwas; geprüft wird nur
 * `Cipher.init(ENCRYPT_MODE)`: eine neue Biometrie ändert die Authenticator-ID, dann wirft `init` **ohne**
 * Nutzerinteraktion `KeyPermanentlyInvalidatedException` (AOSP keystore2, `canUserAuthorizationSucceed`).
 * Ohne eingerichtete Biometrie lässt er sich nicht anlegen. Nie auf dem Hauptfaden (Debug: [Fadenpruefung]).
 *
 * **V-02:** wird mit frischer Attestierungs-Challenge angelegt (`setAttestationChallenge`); die Kette wird gegen
 * den Google Hardware Attestation Root verifiziert und – soweit eine [Attestierungsablage] übergeben ist – im
 * V2-Format gespeichert, sonst bleibt das Ergebnis im Prozess ([attestierungszustand]). Scheitert die Erzeugung
 * mit Challenge, legt die Klasse den Schlüssel ohne Challenge neu an: der Kanarienvogel darf auf Geräten ohne
 * Attestierung nicht ausfallen.
 */
class KanarienSchluessel(private val attestierungsablage: Attestierungsablage? = null) : Kanarienvogel {
    private val zufall = SicherZufall()

    /** V-02: Attestierungszustand der letzten Anlage; `UNBEKANNT` bis dahin. */
    @Volatile
    private var attestierung: Schluesselattestierung = Schluesselattestierung.UNBEKANNT

    override fun zustand(): Kanarienzustand {
        Fadenpruefung.pruefen("Keystore")
        return try {
            val key = speicher().getKey(ALIAS, null) as? SecretKey ?: return Kanarienzustand.FEHLT
            Cipher.getInstance(TRANSFORMATION).init(Cipher.ENCRYPT_MODE, key)
            Kanarienzustand.GUELTIG
        } catch (_: KeyPermanentlyInvalidatedException) {
            Kanarienzustand.UNGUELTIG
        } catch (_: UserNotAuthenticatedException) {
            Kanarienzustand.NICHT_PRUEFBAR
        } catch (_: java.security.GeneralSecurityException) {
            Kanarienzustand.NICHT_PRUEFBAR
        } catch (_: java.security.ProviderException) {
            Kanarienzustand.NICHT_PRUEFBAR
        }
    }

    override fun anlegen(): Boolean {
        Fadenpruefung.pruefen("Keystore")
        verwerfen()
        // V-02: zuerst mit Attestierungs-Challenge, Rückfall ohne (kein Ausfall des Kanarienvogels).
        val mitAttestierung = runCatching { anlegenMit(zufall.bytes(CHALLENGE_BYTES)) }.isSuccess
        if (!mitAttestierung) runCatching { anlegenMit(null) }
        return vorhanden()
    }

    override fun verwerfen() {
        runCatching { speicher().deleteEntry(ALIAS) }
        attestierung = Schluesselattestierung.UNBEKANNT
    }

    fun vorhanden(): Boolean = runCatching { speicher().containsAlias(ALIAS) }.getOrDefault(false)

    /** V-02: Attestierungszustand der letzten Anlage (`UNBEKANNT` = nicht angelegt oder ohne Prüfung). */
    fun attestierungszustand(): Schluesselattestierung = attestierung

    private fun anlegenMit(challenge: ByteArray?) {
        val builder = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (challenge != null) builder.setAttestationChallenge(challenge)
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(builder.build())
            generateKey()
        }
        if (challenge != null) runCatching { attestierungMerken(challenge) }
    }

    /** V-02: verifiziert die Kette des frischen Schlüssels, merkt das Ergebnis, setzt den Zustand. Wirft nie. */
    private fun attestierungMerken(challenge: ByteArray) {
        val kette: List<Certificate> =
            runCatching { speicher().getCertificateChain(ALIAS).orEmpty().toList() }.getOrDefault(emptyList())
        val jetzt = System.currentTimeMillis()
        // Zertifikatsgültigkeit mit prüfen (V-02, Nachtrag); ein Fehler ⇒ nicht attestiert, kein Absturz.
        val befund = if (kette.isNotEmpty()) {
            Attestierungspruefung.befund(kette, challenge, jetztMs = jetzt)
        } else {
            Attestierungsbefund(attestiert = false)
        }
        val attestiert = befund.attestiert
        attestierung = if (attestiert) Schluesselattestierung.ATTESTIERT else Schluesselattestierung.NICHT_ATTESTIERBAR
        attestierungsablage?.merken(
            Attestierungseintrag(
                alias = ALIAS,
                attestiert = attestiert,
                sicherheitsstufe = runCatching { speicher().sicherheitsstufe(ALIAS) }.getOrNull(),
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

    private fun speicher(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    companion object {
        const val ALIAS: String = "vigil_kanarie"
        const val CHALLENGE_BYTES: Int = 32
        private const val KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/CBC/PKCS7Padding"
    }
}

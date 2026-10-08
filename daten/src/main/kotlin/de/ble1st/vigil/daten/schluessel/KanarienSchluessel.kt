package de.ble1st.vigil.daten.schluessel

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import de.ble1st.vigil.kern.waechter.Kanarienvogel
import de.ble1st.vigil.kern.waechter.Kanarienzustand
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * **Kanarienschlüssel** `vigil_kanarie` des Biometrie-Wächters #34 (Warden `BiometricWatch.AndroidKanarienvogel`):
 * AES im Keystore (TEE), `setUserAuthenticationRequired(true)` ohne Gültigkeitsdauer (Biometrie je Vorgang) und
 * `setInvalidatedByBiometricEnrollment(true)` – **getrennt** vom Nachweis-Schlüssel `vigil_biometrie` (der wird nur
 * angelegt, wenn der Nutzer Biometrie als Nachweis zulässt). Er verschlüsselt nie etwas; geprüft wird nur
 * `Cipher.init(ENCRYPT_MODE)`: eine neue Biometrie ändert die Authenticator-ID, dann wirft `init` **ohne
 * Nutzerinteraktion** `KeyPermanentlyInvalidatedException` (AOSP keystore2, `canUserAuthorizationSucceed`).
 * Ohne eingerichtete Biometrie lässt er sich nicht anlegen. Nie auf dem Hauptfaden (Debug: [Fadenpruefung]).
 */
class KanarienSchluessel : Kanarienvogel {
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
        return runCatching {
            val zweck = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            val spec = KeyGenParameterSpec.Builder(ALIAS, zweck)
                .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
                .build()
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
                init(spec)
                generateKey()
            }
        }.isSuccess
    }

    override fun verwerfen() {
        runCatching { speicher().deleteEntry(ALIAS) }
    }

    fun vorhanden(): Boolean = runCatching { speicher().containsAlias(ALIAS) }.getOrDefault(false)

    private fun speicher(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    companion object {
        const val ALIAS: String = "vigil_kanarie"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/CBC/PKCS7Padding"
    }
}

package de.ble1st.vigil.daten.schluessel

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** Ergebnis von [BiometrieSchluessel.vorbereiten]. */
sealed interface Biometriebereitschaft {
    /** Der `Mac` für das `BiometricPrompt.CryptoObject`; rechnet erst nach bestandener Class-3-Biometrie. */
    class Bereit(val mac: Mac) : Biometriebereitschaft

    /** Kein Schlüssel: Biometrie ist nicht als Nachweis zugelassen. */
    data object Aus : Biometriebereitschaft

    /**
     * Android hat den Schlüssel nach einer Änderung der Biometrie für ungültig erklärt (E-36,
     * `setInvalidatedByBiometricEnrollment`): Er ist gelöscht, Biometrie ist als Nachweis **aus**, bis der Nutzer sie
     * mit PIN neu zulässt. Grundlage des Kanarienvogels (M5).
     */
    data object Ungueltig : Biometriebereitschaft

    /** Vorübergehender Keystore-Fehler: Schlüssel bleibt, diesmal nur PIN. */
    data object Stoerung : Biometriebereitschaft
}

/**
 * Keystore-Schlüssel [ALIAS] für den Class-3-Biometrie-Nachweis (Plan §2.7, E-3/E-36; Warden
 * `security/BiometricHelper.kt`): HMAC-SHA256, **`setUserAuthenticationRequired(true)`** mit Authentifizierung je
 * Vorgang nur durch `BIOMETRIC_STRONG`, **`setInvalidatedByBiometricEnrollment(true)`**. Die Freigabe zählt nur,
 * wenn der `Mac` aus dem `CryptoObject` nach dem Prompt tatsächlich rechnet (`Nachweisstelle.biometrieBestanden`).
 *
 * Erzeugt wird er nur, wenn der Nutzer Biometrie als Nachweis zulässt und Class-3-Biometrie eingerichtet ist (prüft
 * die Oberfläche); sonst gibt es ihn nicht. StrongBox wird versucht, Rückfall TEE (wie die anderen Schlüssel).
 */
class BiometrieSchluessel {
    fun vorhanden(): Boolean = runCatching { speicher().containsAlias(ALIAS) }.getOrDefault(false)

    /**
     * **E-96:** existiert der Schlüssel **und** ist er gültig (nicht durch eine Biometrie-Änderung entwertet)? Prüft
     * per `Mac.init` ohne Nutzerfreigabe und ohne etwas zu löschen (das tut erst [vorbereiten]). `false` = fehlt oder
     * entwertet, `null` = Keystore-Störung (nicht lesbar).
     */
    fun gueltig(): Boolean? {
        val gelesen = runCatching { speicher().getKey(ALIAS, null) as? SecretKey }
        val schluessel = gelesen.getOrNull()
        return when {
            gelesen.isFailure -> null
            schluessel == null -> false
            else -> try {
                Mac.getInstance(HmacSchluessel.HMAC).init(schluessel)
                true
            } catch (_: KeyPermanentlyInvalidatedException) {
                false
            } catch (_: java.security.GeneralSecurityException) {
                null
            } catch (_: ProviderException) {
                null
            }
        }
    }

    /** Neu anlegen (vorhandenen ersetzen). Wirft nie; `false` = nicht anlegbar. */
    fun erzeugen(): Boolean {
        for (strongBox in listOf(true, false)) {
            val ok = runCatching { anlegen(strongBox) }.isSuccess
            if (ok) return true
            loeschenStill()
        }
        return false
    }

    fun vorbereiten(): Biometriebereitschaft {
        val k = runCatching { speicher().getKey(ALIAS, null) as? SecretKey }
        return try {
            val schluessel = k.getOrThrow() ?: return Biometriebereitschaft.Aus
            Biometriebereitschaft.Bereit(Mac.getInstance(HmacSchluessel.HMAC).apply { init(schluessel) })
        } catch (_: KeyPermanentlyInvalidatedException) {
            loeschenStill()
            Biometriebereitschaft.Ungueltig
        } catch (_: java.security.GeneralSecurityException) {
            Biometriebereitschaft.Stoerung
        } catch (_: ProviderException) {
            Biometriebereitschaft.Stoerung
        }
    }

    fun loeschenStill() {
        runCatching { speicher().deleteEntry(ALIAS) }
    }

    private fun anlegen(strongBox: Boolean) {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setIsStrongBoxBacked(strongBox)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    private fun speicher(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    companion object {
        const val ALIAS: String = "vigil_biometrie"
        private const val KEYSTORE = "AndroidKeyStore"
    }
}

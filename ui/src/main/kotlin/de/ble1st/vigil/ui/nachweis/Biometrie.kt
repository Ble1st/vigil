package de.ble1st.vigil.ui.nachweis

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * `BiometricPrompt` mit **CryptoObject** (Plan §4.5, E-36; Warden `security/BiometricHelper.kt`): nur
 * `BIOMETRIC_STRONG` (Class 3), Rückfall immer die PIN. Erfolg zählt erst, wenn der biometrie-gebundene `Mac` aus
 * dem Ergebnis rechnet – das prüft `Nachweisstelle.biometrieBestanden` über [Nachweisfluss.biometrieErgebnis].
 */
object Biometrie {
    private const val ARTEN = BiometricManager.Authenticators.BIOMETRIC_STRONG
    private val PROBE = "vigil-nachweis".toByteArray(Charsets.UTF_8)

    fun zeigen(
        context: Context,
        zugang: Biometriezugang.Bereit,
        titel: String,
        abbrechen: String,
        fluss: Nachweisfluss,
    ) {
        val activity = fragmentActivity(context) ?: return fluss.biometrieErgebnis(null)
        val rueckruf = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val mac = result.cryptoObject?.mac
                // Ohne CryptoObject kein Erfolg (Warden: sonst wäre die Krypto-Bindung nur Schein).
                fluss.biometrieErgebnis(mac?.let { m -> { m.doFinal(PROBE).fill(0) } })
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // Abbruch oder Sperre des Sensors: weiter mit PIN, kein Fehlversuch der Vigil-Bremse.
            }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(titel)
            .setNegativeButtonText(abbrechen)
            .setAllowedAuthenticators(ARTEN)
            .build()
        runCatching {
            BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), rueckruf)
                .authenticate(info, BiometricPrompt.CryptoObject(zugang.mac))
        }.onFailure { fluss.biometrieErgebnis(null) }
    }

    private fun fragmentActivity(c: Context): FragmentActivity? = when (c) {
        is FragmentActivity -> c
        is ContextWrapper -> fragmentActivity(c.baseContext)
        else -> null
    }
}

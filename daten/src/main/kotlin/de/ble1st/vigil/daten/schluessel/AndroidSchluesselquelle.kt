package de.ble1st.vigil.daten.schluessel

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.ProviderException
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
 */
class AndroidSchluesselquelle(context: Context) : Schluesselquelle {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    override fun vorhanden(alias: String): SecretKey? = speicher().getKey(alias, null) as? SecretKey

    override fun erzeugen(vorgabe: Schluesselvorgabe): SecretKey {
        val entsperrt = vorgabe.nurEntsperrt && keyguard?.isDeviceSecure == true
        var letzter: Throwable? = null
        for (strongBox in listOf(true, false)) {
            val versuch = runCatching { einmal(vorgabe.alias, strongBox, entsperrt) }
            versuch.getOrNull()?.let { return it }
            letzter = versuch.exceptionOrNull()
            runCatching { speicher().deleteEntry(vorgabe.alias) }
        }
        throw ProviderException("Schlüssel ${vorgabe.alias} nicht erzeugbar", letzter)
    }

    override fun loeschen(alias: String) {
        val s = speicher()
        if (s.containsAlias(alias)) s.deleteEntry(alias)
    }

    /** Sicherheitsstufe des Schlüssels (`TEE`, `STRONGBOX`, `SOFTWARE`, …) oder `null` – nur zur Diagnose. */
    fun stufe(alias: String): String? = runCatching {
        val k = vorhanden(alias) ?: return@runCatching null
        val info = SecretKeyFactory.getInstance(k.algorithm, KEYSTORE).getKeySpec(k, KeyInfo::class.java) as KeyInfo
        when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TEE"
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> "STRONGBOX"
            KeyProperties.SECURITY_LEVEL_SOFTWARE -> "SOFTWARE"
            else -> "UNBEKANNT(${info.securityLevel})"
        }
    }.getOrNull()

    private fun einmal(alias: String, strongBox: Boolean, nurEntsperrt: Boolean): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setIsStrongBoxBacked(strongBox)
            .setUnlockedDeviceRequired(nurEntsperrt)
            .build()
        val erzeuger = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE)
        erzeuger.init(spec)
        val k = erzeuger.generateKey()
        Mac.getInstance(HmacSchluessel.HMAC).run {
            init(k)
            doFinal(ByteArray(PROBE_BYTES)).fill(0)
        }
        return k
    }

    private fun speicher(): KeyStore {
        Fadenpruefung.pruefen("Keystore")
        return KeyStore.getInstance(KEYSTORE).apply { load(null) }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val PROBE_BYTES = 32
    }
}

package de.ble1st.vigil.daten.schluessel

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import de.ble1st.vigil.kern.ports.Zufall
import de.ble1st.vigil.kern.waechter.Integritaetsprobe
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.Certificate

/**
 * **N12 Boot-Integrität: frische Key-Attestierung je Messung** (Muster GrapheneOS Auditor). Die Kette eines
 * vorhandenen Schlüssels (etwa `vigil_protokoll_sig`) beschreibt den Stand **bei seiner Erzeugung** – Keystore liefert
 * mit `getCertificateChain` immer dieselbe gespeicherte Kette, auch nach einem Neustart in ein anderes System. Für den
 * Vergleich je Boot wird deshalb je Messung ein **kurzlebiges** EC-P-256-Schlüsselpaar [ALIAS] im TEE mit frischer
 * Zufalls-Challenge erzeugt, seine Kette gegen die gepinnte Google-Wurzel geprüft
 * ([Attestierungspruefung.integritaetsprobe], mit Zertifikatsgültigkeit) und der Schlüssel sofort wieder gelöscht.
 * Er signiert nie etwas und berührt weder Protokoll- noch PIN-Schlüssel.
 *
 * Kein StrongBox-Versuch: der Core-M6 hat keinen, und der `RootOfTrust` ist in beiden Stufen derselbe. Nie auf dem
 * Hauptfaden ([Fadenpruefung]). Wirft nie – ein Keystore-Fehler ist `merkmale = null` mit Grund (⇒ Ausfall).
 */
class Bootattestierung(
    private val zufall: Zufall = SicherZufall(),
    private val wurzeln: Set<String> = GoogleAttestierung.WURZEL_PUBLIC_KEY_SHA256,
    private val jetzt: () -> Long = System::currentTimeMillis,
) {
    fun messen(): Integritaetsprobe {
        Fadenpruefung.pruefen("Keystore")
        val challenge = zufall.bytes(CHALLENGE_BYTES)
        return try {
            runCatching { Attestierungspruefung.integritaetsprobe(kette(challenge), challenge, wurzeln, jetzt()) }
                .getOrElse { Integritaetsprobe(null, "Keystore: ${it.javaClass.simpleName}") }
        } finally {
            runCatching { speicher().deleteEntry(ALIAS) }
        }
    }

    private fun kette(challenge: ByteArray): List<Certificate> {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setAttestationChallenge(challenge)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, AndroidSchluesselquelle.KEYSTORE).run {
            initialize(spec)
            generateKeyPair()
        }
        return speicher().getCertificateChain(ALIAS).orEmpty().toList()
    }

    private fun speicher(): KeyStore = KeyStore.getInstance(AndroidSchluesselquelle.KEYSTORE).apply { load(null) }

    companion object {
        /** Kurzlebiger Attestierungsschlüssel (je Messung erzeugt und gelöscht). */
        const val ALIAS: String = "vigil_boot_attest"
        private const val CHALLENGE_BYTES: Int = 32
    }
}

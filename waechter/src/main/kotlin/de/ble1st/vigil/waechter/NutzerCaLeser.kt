package de.ble1st.vigil.waechter

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import de.ble1st.vigil.kern.waechter.Element
import de.ble1st.vigil.kern.waechter.WaechterLeser
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * **#8 Nutzer-Zertifikate** (Warden `UserCaWatch`, `UserCaWatchStore.fingerprint`): `getInstalledCaCerts` liefert
 * nur den **Nutzer**-Speicher (ohne System-CAs); je Zertifikat ein Element mit SHA-256 (Großbuchstaben-Hex) als
 * Schlüssel und dem CN des Inhabers als Anzeigename. Braucht den Device-Owner-Admin ([admin], aus `:app`).
 */
class NutzerCaLeser(context: Context, private val admin: () -> ComponentName) : WaechterLeser<List<Element>> {
    private val dpm: DevicePolicyManager = context.applicationContext.getSystemService(DevicePolicyManager::class.java)

    override fun lesen(): List<Element> = dpm.getInstalledCaCerts(admin()).orEmpty().map { der ->
        val fp = fingerabdruck(der)
        Element(fp, "Zertifikat „${inhaber(der) ?: fp.take(KURZ)}“", paket = null, fremd = true)
    }

    companion object {
        private const val KURZ = 16

        fun fingerabdruck(der: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02X".format(it) }

        /** CN des Inhabers, sonst der ganze Name; `null`, wenn das Zertifikat nicht lesbar ist. */
        fun inhaber(der: ByteArray): String? = runCatching {
            val c = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der))
            val name = (c as X509Certificate).subjectX500Principal.name
            Regex("(?:^|,)CN=([^,]+)").find(name)?.groupValues?.get(1) ?: name
        }.getOrNull()
    }
}

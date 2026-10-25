package de.ble1st.vigil.waechter

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import de.ble1st.vigil.kern.auswertung.Netzapp
import de.ble1st.vigil.kern.auswertung.Netzappleser
import java.security.MessageDigest

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): was die Auswertung über eine App eines Stapels wissen muss** – nur lesend, nur
 * für Pakete, die im Stapel vorkommen (kein Durchlauf aller Apps): Anzeigename, erste Installation
 * (`firstInstallTime`, „war die App schon vor der Lernphase da?“), Signaturdigest (Bindung des Vertrauens, wie
 * `AppLeser`), System-App und Browser. Ein Schlüssel mit gemeinsamer UID (`com.google.uid.shared:10144`) steht für alle
 * Pakete dieser UID ([Paketlage.uidPakete]): früheste Installation, Signatur und Name des vertretenden Pakets.
 * **Browser** sind die Apps, die einen beliebigen `https`-Link öffnen (`ACTION_VIEW` + `BROWSABLE`, `MATCH_ALL`) – eine
 * App mit nur verifizierten App-Links zählt nicht; die Menge wird höchstens alle [BROWSER_MS] neu gelesen.
 */
class NetzappLeser(context: Context, private val pakete: Paketlage) : Netzappleser {
    private val app: Context = context.applicationContext
    private var browser: Set<String> = emptySet()
    private var browserGelesen: Long = Long.MIN_VALUE

    override fun lesen(schluessel: String): Netzapp? {
        val pm = app.packageManager
        val namen =
            pakete.uidPakete(schluessel)?.let { pakete.anzeigeReihenfolge(schluessel, it) } ?: listOf(schluessel)
        val infos = namen.mapNotNull { p -> runCatching { pm.getPackageInfo(p, FLAGS) }.getOrNull() }
        val erstes = infos.firstOrNull() ?: return null
        val browser = browser(pm)
        return Netzapp(
            name = pakete.name(erstes.packageName),
            installiertMs = infos.minOf { it.firstInstallTime }.takeIf { it > 0L },
            signatur = signatur(erstes),
            system = infos.any { system(it) },
            browser = namen.any { it in browser },
        )
    }

    @Synchronized
    private fun browser(pm: PackageManager): Set<String> {
        val jetzt = SystemClock.elapsedRealtime()
        if (browserGelesen != Long.MIN_VALUE && jetzt - browserGelesen < BROWSER_MS) return browser
        browser = runCatching {
            pm.queryIntentActivities(BROWSER, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
                .mapTo(HashSet()) { it.activityInfo.packageName }
        }.getOrDefault(emptySet())
        browserGelesen = jetzt
        return browser
    }

    private fun system(p: PackageInfo): Boolean =
        (p.applicationInfo?.flags ?: 0) and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) !=
            0

    /** SHA-256 des aktuellen Signaturzertifikats (Hex); `null` = nicht lesbar. */
    private fun signatur(p: PackageInfo): String? = runCatching {
        val signer = p.signingInfo?.apkContentsSigners?.firstOrNull() ?: return@runCatching null
        MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private companion object {
        val FLAGS: PackageManager.PackageInfoFlags = PackageManager.PackageInfoFlags.of(
            (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.MATCH_UNINSTALLED_PACKAGES).toLong(),
        )
        val BROWSER: Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid/"))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        const val BROWSER_MS: Long = 10 * 60_000L
    }
}

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): die Sperrlage jetzt** für den Sperrverlauf – `KeyguardManager.isDeviceLocked`
 * (gesperrt), `isDeviceSecure` (sichere Displaysperre eingerichtet) und `PowerManager.isInteractive` (Bildschirm an).
 * Kein Recht nötig, nur lesen; `null` = nicht lesbar.
 */
class SperrzustandLeser(context: Context) {
    private val app: Context = context.applicationContext

    fun gesperrt(): Boolean? = runCatching {
        app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked
    }.getOrNull()

    fun sicher(): Boolean? = runCatching {
        app.getSystemService(KeyguardManager::class.java)?.isDeviceSecure
    }.getOrNull()

    fun bildschirmAn(): Boolean? = runCatching {
        app.getSystemService(PowerManager::class.java)?.isInteractive
    }.getOrNull()
}

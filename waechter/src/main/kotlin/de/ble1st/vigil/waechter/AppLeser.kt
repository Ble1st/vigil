package de.ble1st.vigil.waechter

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import de.ble1st.vigil.kern.waechter.App
import de.ble1st.vigil.kern.waechter.Appquelle
import de.ble1st.vigil.kern.waechter.Installerherkunft
import de.ble1st.vigil.kern.waechter.WaechterLeser
import java.security.MessageDigest

/**
 * **Alle installierten Apps** für Zero-Trust #12, App-Prüfung #13/#14 und Berechtigungs-Wächter #15 (Warden
 * `AppScanner.scanInstalledApps`) – nur lesend: Manifest-Merkmale (Dienste mit `BIND_ACCESSIBILITY_SERVICE`,
 * Empfänger mit `BIND_DEVICE_ADMIN`, angeforderte Sonderrechte), gefährliche Rechte (angefordert/gewährt), Startsymbol
 * und Installationsquelle (`getInstallSourceInfo`: Installer, ab API 33 `packageSource`, ab API 34 Update-Eigentümer;
 * minSdk 35 ⇒ ohne Weiche). `QUERY_ALL_PACKAGES` (E-44) macht jedes Paket sichtbar; eingefrorene zählen mit
 * (`MATCH_UNINSTALLED_PACKAGES`, eine pausierte App ist nicht weg).
 */
class AppLeser(context: Context) : WaechterLeser<List<App>> {
    private val app: Context = context.applicationContext

    override fun lesen(): List<App> {
        val pm = app.packageManager
        val gefaehrlich = mutableMapOf<String, Boolean>()
        val mitStart = pm.queryIntentActivities(STARTER, PackageManager.ResolveInfoFlags.of(0L))
            .mapTo(HashSet()) { it.activityInfo.packageName }
        return pm.getInstalledPackages(FLAGS).mapNotNull { p ->
            val info = p.applicationInfo ?: return@mapNotNull null
            val angefordert = p.requestedPermissions.orEmpty()
            val gefaehrlicheIdx = angefordert.indices.filter { i ->
                gefaehrlich.getOrPut(angefordert[i]) { gefaehrlich(pm, angefordert[i]) }
            }
            val gewaehrt = gefaehrlicheIdx.filter { i -> gewaehrt(p, i) }.mapTo(sortedSetOf()) { angefordert[it] }
            val system = info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val (installer, quelle, herkunft) = quelle(pm, p.packageName, system)
            App(
                paket = p.packageName,
                name = runCatching { info.loadLabel(pm).toString() }.getOrDefault(p.packageName),
                system = system,
                installer = installer,
                quelle = quelle,
                startsymbol = p.packageName in mitStart,
                bedienungshilfe = p.services.orEmpty().any { it.permission == BEDIENUNGSHILFE },
                overlay = Manifest.permission.SYSTEM_ALERT_WINDOW in angefordert,
                admin = p.receivers.orEmpty().any { it.permission == Manifest.permission.BIND_DEVICE_ADMIN },
                installieren = Manifest.permission.REQUEST_INSTALL_PACKAGES in angefordert,
                angefordert = gefaehrlicheIdx.mapTo(sortedSetOf()) { angefordert[it] },
                gewaehrt = gewaehrt,
                signatur = if (system) null else signatur(pm, p.packageName),
                herkunft = herkunft,
                aktualisiertMs = p.lastUpdateTime,
                apks = listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty(),
            )
        }
    }

    /**
     * W-10: SHA-256 des (aktuellen) Signaturzertifikats, Hex; nur für Dritt-Apps. Bei Schlüsselrotation zählt der
     * aktuelle Unterzeichner. `null` = nicht lesbar.
     */
    private fun signatur(pm: PackageManager, paket: String): String? = runCatching {
        val info = pm.getPackageInfo(paket, PackageManager.PackageInfoFlags.of(SIGNATUREN))
        val signer = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return@runCatching null
        MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    @Suppress("DEPRECATION") // protectionLevel: getProtection() liefert dasselbe, PROTECTION_MASK_BASE ist knapper
    private fun gefaehrlich(pm: PackageManager, recht: String): Boolean = runCatching {
        pm.getPermissionInfo(recht, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE ==
            PermissionInfo.PROTECTION_DANGEROUS
    }.getOrDefault(false)

    private fun gewaehrt(p: PackageInfo, i: Int): Boolean =
        (p.requestedPermissionsFlags?.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0

    /**
     * Installer (bzw. Update-Eigentümer) und [Appquelle] (Warden `isSideloadInstaller`, [quelleVon]); unlesbar ⇒
     * Sideload (System-App: [Appquelle.SYSTEM]). Aus
     * demselben `InstallSourceInfo` die [Installerherkunft] für den Wächter Installer-Herkunft (16.10.2026) –
     * `originatingPackageName` ist ohne `INSTALL_PACKAGES` meist `null`; unlesbar ⇒ alles `null` (= fremd).
     */
    private fun quelle(
        pm: PackageManager,
        paket: String,
        system: Boolean
    ): Triple<String?, Appquelle, Installerherkunft> =
        runCatching {
            val s = pm.getInstallSourceInfo(paket)
            val installer = s.installingPackageName ?: s.updateOwnerPackageName
            val datei = s.packageSource == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
                s.packageSource == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
            val herkunft = Installerherkunft(s.installingPackageName, s.initiatingPackageName, s.originatingPackageName)
            Triple(installer, quelleVon(system, installer, datei), herkunft)
        }.getOrDefault(Triple(null, quelleVon(system, null, false), Installerherkunft()))

    companion object {
        private val FLAGS = PackageManager.PackageInfoFlags.of(
            (
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or
                    PackageManager.MATCH_UNINSTALLED_PACKAGES
                ).toLong(),
        )
        private val SIGNATUREN = (
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.MATCH_UNINSTALLED_PACKAGES
            ).toLong()
        private val STARTER = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        private const val BEDIENUNGSHILFE = Manifest.permission.BIND_ACCESSIBILITY_SERVICE

        /**
         * Die [Appquelle] aus Installer und Paketquelle (rein, testbar). **B-2:** Eine System-App (`FLAG_SYSTEM` bzw.
         * aktualisierte System-App) ohne Installer oder mit Paketinstaller/adb als Installer ist **vorinstalliert**
         * ([Appquelle.SYSTEM]) – Android trägt für Apps aus dem Systemabbild keinen Installer ein; vorher hieß das „von
         * Hand installiert“. Ein Store-Installer bleibt [Appquelle.STORE], ein fremder [Appquelle.ANDERE]. Für
         * Dritt-Apps unverändert (Warden `isSideloadInstaller`).
         */
        fun quelleVon(system: Boolean, installer: String?, datei: Boolean): Appquelle = when {
            system && (installer.isNullOrBlank() || installer in VON_HAND) -> Appquelle.SYSTEM
            datei || installer.isNullOrBlank() || installer in VON_HAND -> Appquelle.SIDELOAD
            installer in STORES -> Appquelle.STORE
            else -> Appquelle.ANDERE
        }

        /** Installer für „APK von Hand“: System-Paketinstaller und adb (Warden `MANUAL_INSTALLERS`). */
        val VON_HAND: Set<String> =
            setOf("com.google.android.packageinstaller", "com.android.packageinstaller", "com.android.shell")

        /** Bekannte App-Stores (Warden `TRUSTED_STORES`). */
        val STORES: Set<String> = setOf(
            "com.android.vending", "org.fdroid.fdroid", "org.fdroid.basic", "com.looker.droidify",
            "com.machiav3lli.fdroid", "com.aurora.store", "dev.imranr.obtainium", "com.sec.android.app.samsungapps",
            "com.huawei.appmarket", "com.amazon.venezia", "app.accrescent.client",
        )
    }
}

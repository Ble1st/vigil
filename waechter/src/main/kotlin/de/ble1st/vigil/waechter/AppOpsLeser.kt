package de.ble1st.vigil.waechter

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import de.ble1st.vigil.kern.waechter.Element
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **AppOps-Recht je App** (E-21; Warden-Plan Stufe 3 B, Review §6): welche installierten Apps ein Sonderrecht
 * haben – `MODE_ALLOWED`, oder `MODE_DEFAULT` mit gewährter Berechtigung. Alle Pakete werden gelesen; System-Apps,
 * Vigil und Freigegebene sind „nicht fremd“ (still in der Grundlinie). Nur `unsafeCheckOpNoThrow` (lesen).
 *
 * * **#5 Overlay** ([OVERLAY]): „Über anderen Apps einblenden“ (`SYSTEM_ALERT_WINDOW`).
 * * **#6 Install-Erlaubnis** ([INSTALLIEREN]): „Unbekannte Apps installieren“ (`REQUEST_INSTALL_PACKAGES`) – Befund
 *   der App-Prüfung (Grundlage für #13/#14 in Dl. 3).
 */
class AppOpsLeser(
    context: Context,
    private val lage: Paketlage,
    private val op: String,
    private val recht: String,
) : WaechterLeser<List<Element>> {
    private val app: Context = context.applicationContext

    override fun lesen(): List<Element> {
        val pm = app.packageManager
        val ops = app.getSystemService(AppOpsManager::class.java)
        val fremd = lage.fremdPruefer()
        return pm.getInstalledPackages(MIT_RECHTEN)
            .filter { erlaubt(ops, pm, it) }
            .map { lage.element(it.packageName, fremd) }
    }

    private fun erlaubt(ops: AppOpsManager, pm: PackageManager, p: PackageInfo): Boolean {
        val uid = p.applicationInfo?.uid ?: return false

        @Suppress("DEPRECATION") // unsafeCheckOpNoThrow: in SDK 37 veraltet, bewusst beibehalten
        val modus = ops.unsafeCheckOpNoThrow(op, uid, p.packageName)
        return when (modus) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT -> recht in p.requestedPermissions.orEmpty() &&
                pm.checkPermission(recht, p.packageName) == PackageManager.PERMISSION_GRANTED
            else -> false
        }
    }

    companion object {
        private val MIT_RECHTEN = PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())

        fun overlay(context: Context, lage: Paketlage) = AppOpsLeser(
            context, lage, AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, Manifest.permission.SYSTEM_ALERT_WINDOW,
        )

        fun installieren(context: Context, lage: Paketlage) = AppOpsLeser(
            context, lage, INSTALLIEREN, Manifest.permission.REQUEST_INSTALL_PACKAGES,
        )

        /** Namen für Debug und Doku. */
        const val OVERLAY: String = AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW

        /** `AppOpsManager.OPSTR_REQUEST_INSTALL_PACKAGES` ist versteckt; der Name ist seit API 26 fest [Wissen]. */
        const val INSTALLIEREN: String = "android:request_install_packages"
    }
}

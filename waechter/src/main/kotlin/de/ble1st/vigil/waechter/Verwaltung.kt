package de.ble1st.vigil.waechter

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.UserManager
import android.provider.Settings
import android.view.autofill.AutofillManager
import de.ble1st.vigil.kern.waechter.Element
import de.ble1st.vigil.kern.waechter.WaechterLeser

/*
 * Leser mit Verwaltungsdiensten (DPM, UserManager) – **nur lesend**: Konsist prüft, dass Dateien mit diesen
 * Importen außerhalb von :geraet keine Setter rufen (Plan §6.4 Regel 1) und dass :waechter nie setzt.
 */

/** **#3 Geräteadministratoren** (Warden `AccessWatch.checkAdmins`): `getActiveAdmins`, Vigil selbst ausgenommen. */
class GeraeteadminLeser(context: Context, private val lage: Paketlage) : WaechterLeser<List<Element>> {
    private val dpm: DevicePolicyManager = context.applicationContext.getSystemService(DevicePolicyManager::class.java)

    override fun lesen(): List<Element> {
        val fremd = lage.fremdPruefer()
        return dpm.activeAdmins.orEmpty().map { lage.element(it.packageName, fremd, it.flattenToString()) }
    }
}

/**
 * **#4 Autofill** (Warden `AccessWatch.checkAutofill`, P-04): `AutofillManager.getAutofillServiceComponentName`,
 * Rückfall Secure-Wert `autofill_service`; bei `DISALLOW_AUTOFILL` gibt es keinen Dienst (leere Liste).
 */
class AutofillLeser(context: Context, private val lage: Paketlage) : WaechterLeser<List<Element>> {
    private val app: Context = context.applicationContext

    override fun lesen(): List<Element> {
        val gesperrt = runCatching {
            app.getSystemService(UserManager::class.java).hasUserRestriction(UserManager.DISALLOW_AUTOFILL)
        }.getOrDefault(false)
        val paket = if (gesperrt) null else dienstPaket()
        return listOfNotNull(paket?.let { lage.element(it, lage.fremdPruefer()) })
    }

    private fun dienstPaket(): String? {
        val flach = runCatching { app.getSystemService(AutofillManager::class.java)?.autofillServiceComponentName }
            .getOrNull()?.flattenToString()
            ?: Settings.Secure.getString(app.contentResolver, AUTOFILL_DIENST)?.takeIf { it.isNotBlank() }
        return flach?.substringBefore('/')?.trim()?.takeIf { it.isNotEmpty() }
    }

    companion object {
        /** `Settings.Secure.AUTOFILL_SERVICE` (versteckt, aber lesbar). */
        const val AUTOFILL_DIENST: String = "autofill_service"
    }
}

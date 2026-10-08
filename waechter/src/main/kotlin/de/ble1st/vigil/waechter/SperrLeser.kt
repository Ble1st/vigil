package de.ble1st.vigil.waechter

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import de.ble1st.vigil.kern.waechter.Sperrlage
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **#33 Displaysperre** (Warden `ScreenLockWatch.lage`): `KeyguardManager.isDeviceSecure` und die erreichte Stufe
 * `DevicePolicyManager.getPasswordComplexity` (API 29; als Device Owner ohne `REQUEST_PASSWORD_COMPLEXITY` erlaubt –
 * das Recht brauchen nur andere Apps; wirft bei nicht entsperrtem Nutzer ⇒ `null`). Nur lesen.
 */
class SperrLeser(context: Context) : WaechterLeser<Sperrlage> {
    private val app: Context = context.applicationContext

    override fun lesen(): Sperrlage = Sperrlage(
        sicher = runCatching { app.getSystemService(KeyguardManager::class.java)?.isDeviceSecure }.getOrNull(),
        komplexitaet = runCatching { app.getSystemService(DevicePolicyManager::class.java)?.passwordComplexity }
            .getOrNull(),
    )
}

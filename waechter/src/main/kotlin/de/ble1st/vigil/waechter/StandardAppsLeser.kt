package de.ble1st.vigil.waechter

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import de.ble1st.vigil.kern.waechter.Element
import de.ble1st.vigil.kern.waechter.WaechterLeser

/**
 * **#11 Standard-Apps** (Warden `DefaultAppWatch`, nur beobachten): Inhaber von SMS, Telefon, Browser, Assistent und
 * Startbildschirm. `RoleManager.getRoleHolders` ist `@SystemApi` (braucht `MANAGE_ROLE_HOLDERS`) – deshalb wie in
 * Warden über die Intent-Auflösung, die das System an den Inhaber vermittelt (SMS über `Telephony.Sms`); der
 * `RoleManager` lässt nur nicht verfügbare Rollen aus. Auswahldialog (Paket `android`) = kein Inhaber. Je Rolle mit
 * Inhaber ein Element `Rolle=Paket`; jeder Wechsel ist „fremd“ (Warden meldet jeden Wechsel).
 */
class StandardAppsLeser(context: Context, private val lage: Paketlage) : WaechterLeser<List<Element>> {
    private val app: Context = context.applicationContext

    override fun lesen(): List<Element> {
        val rm = app.getSystemService(RoleManager::class.java)
        return ROLLEN.filter { (rolle, _) -> runCatching { rm?.isRoleAvailable(rolle) ?: true }.getOrDefault(true) }
            .mapNotNull { (rolle, name) ->
                val paket = inhaber(rolle)?.takeIf { it.isNotEmpty() && it != ANDROID } ?: return@mapNotNull null
                Element("$name=$paket", lage.name(paket), paket, fremd = true)
            }
    }

    private fun inhaber(rolle: String): String? = when (rolle) {
        RoleManager.ROLE_SMS -> Telephony.Sms.getDefaultSmsPackage(app) ?: aufloesen(Intent(Intent.ACTION_SENDTO, SMS))
        RoleManager.ROLE_DIALER -> aufloesen(Intent(Intent.ACTION_DIAL, TEL))
        RoleManager.ROLE_BROWSER -> aufloesen(Intent(Intent.ACTION_VIEW, WEB).addCategory(Intent.CATEGORY_BROWSABLE))
        RoleManager.ROLE_ASSISTANT -> aufloesen(Intent(Intent.ACTION_ASSIST))
        RoleManager.ROLE_HOME -> aufloesen(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        else -> null
    }

    private fun aufloesen(intent: Intent): String? = app.packageManager
        .resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        ?.activityInfo?.packageName

    companion object {
        private const val ANDROID = "android"
        private val SMS: Uri = Uri.parse("smsto:")
        private val TEL: Uri = Uri.parse("tel:")
        private val WEB: Uri = Uri.parse("http://")

        /** Rolle → Anzeigename (Nutzlast `rolle`). */
        val ROLLEN: List<Pair<String, String>> = listOf(
            RoleManager.ROLE_SMS to "SMS",
            RoleManager.ROLE_DIALER to "Telefon",
            RoleManager.ROLE_BROWSER to "Browser",
            RoleManager.ROLE_ASSISTANT to "Assistent",
            RoleManager.ROLE_HOME to "Startbildschirm",
        )
    }
}

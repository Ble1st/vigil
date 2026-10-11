package de.ble1st.vigil.geraet

import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.net.Uri
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityManager
import android.view.autofill.AutofillManager
import android.view.inputmethod.InputMethodManager

/**
 * Dünne Hülle um die **lesenden** Systemdienste, die der [FaktenSammler] braucht (Keyguard, Tastaturen, Telefonie,
 * Pakete, Biometrie). Jede Methode darf werfen; der Sammler macht daraus `null` (fail-closed im Kern).
 */
@Suppress("TooManyFunctions") // eine Methode je Systemabfrage
interface Systemlage {
    fun wandMs(): Long

    fun displaysperre(): Boolean

    fun biometrieKlasse3(): Boolean

    fun aktiveIme(): String?

    /** Installierte Tastaturen mit `FLAG_SYSTEM` (Android lässt sie unter jeder Freigabeliste zu). */
    fun systemImes(): Set<String>

    fun launcher(): String?

    fun dialer(): String?

    fun installer(): String?

    /** Installiert (auch versteckt/eingefroren); wirft, wenn der PackageManager nicht antwortet. */
    fun installiert(paket: String): Boolean

    /** Rechte aus [Notfallpakete.RECHTE], die [paket] anfragt, aber nicht hat. */
    fun fehlendeNotfallRechte(paket: String): Set<String>

    fun telefonie(): Boolean

    fun mobileDatenAn(): Boolean

    fun flugmodusAn(): Boolean

    fun simBereit(): Boolean

    /** Erreichte Stufe der Displaysperre (`getPasswordComplexity`, DPM-Konstante). */
    fun erreichteKomplexitaet(): Int

    /** Bedienungshilfe einer Dritt-App aktiv (nicht `FLAG_SYSTEM`) – FrischePin: Einmal-Token (E-31). */
    fun fremdeBedienungshilfe(): Boolean

    /** Benachrichtigungszugriff einer Dritt-App eingetragen – FrischePin: Einmal-Token (E-31, Bugfind N9). */
    fun fremderBenachrichtigungszugriff(): Boolean

    /** Autofill-Dienst einer Dritt-App aktiv – FrischePin: Einmal-Token (E-31, Bugfind N9). */
    fun fremderAutofill(): Boolean
}

/**
 * Notfall-, SOS- und Update-Pakete (L3, Warden `policy/NotfallPakete.kt`, eingefroren 08.10.2026) und die Rechte,
 * die eine Notfall-App braucht (L11, Warden `policy/NotfallRechte.kt`). Die Pakete stehen auch in
 * `<queries>` im Manifest von `:geraet` (Paketsichtbarkeit ohne `QUERY_ALL_PACKAGES`).
 */
object Notfallpakete {
    val LISTE: List<String> = listOf(
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.cellbroadcastreceiver",
        "com.google.android.cellbroadcastreceiver",
        "com.google.android.cellbroadcastservice",
        "com.android.cellbroadcastservice",
        "com.crosscall.xtrack",
        "com.crosscall.fota",
        "com.crosscall.xspace.menu",
    )

    val RECHTE: List<String> = listOf(
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.CALL_PHONE",
        "android.permission.READ_PHONE_STATE",
        "android.permission.SEND_SMS",
    )
}

/** [Systemlage] gegen das echte System (nur lesend). */
@Suppress("TooManyFunctions") // eine Methode je Systemabfrage (Schnittstelle Systemlage)
class AndroidSystemlage(context: Context) : Systemlage {
    private val app: Context = context.applicationContext
    private val pm: PackageManager get() = app.packageManager

    override fun wandMs(): Long = System.currentTimeMillis()

    override fun displaysperre(): Boolean = app.getSystemService(KeyguardManager::class.java).isDeviceSecure

    override fun biometrieKlasse3(): Boolean = app.getSystemService(BiometricManager::class.java)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    override fun aktiveIme(): String? =
        Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.let(ComponentName::unflattenFromString)?.packageName

    override fun systemImes(): Set<String> = app.getSystemService(InputMethodManager::class.java).inputMethodList
        .filter { (it.serviceInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 }
        .mapTo(sortedSetOf()) { it.packageName }

    override fun launcher(): String? = paketFuer(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))

    override fun dialer(): String? = app.getSystemService(TelecomManager::class.java)?.defaultDialerPackage

    override fun installer(): String? =
        paketFuer(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(APK_URI), APK_TYP))

    override fun installiert(paket: String): Boolean = try {
        pm.getApplicationInfo(paket, AUCH_VERSTECKT)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    override fun fehlendeNotfallRechte(paket: String): Set<String> {
        val info = pm.getPackageInfo(paket, MIT_RECHTEN)
        val angefragt = info.requestedPermissions.orEmpty().toSet()
        return Notfallpakete.RECHTE.filterTo(sortedSetOf()) {
            it in angefragt && pm.checkPermission(it, paket) != PackageManager.PERMISSION_GRANTED
        }
    }

    override fun telefonie(): Boolean = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    // isDataEnabled: ACCESS_NETWORK_STATE genügt laut Doku (Manifest von :geraet); Lint kennt nur einen Teil.
    @SuppressLint("MissingPermission")
    override fun mobileDatenAn(): Boolean = telefon().isDataEnabled

    override fun flugmodusAn(): Boolean =
        Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0

    override fun simBereit(): Boolean = telefon().simState == TelephonyManager.SIM_STATE_READY

    override fun erreichteKomplexitaet(): Int = app.getSystemService(DevicePolicyManager::class.java).passwordComplexity

    override fun fremdeBedienungshilfe(): Boolean = app.getSystemService(AccessibilityManager::class.java)
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { (it.resolveInfo.serviceInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }

    override fun fremderBenachrichtigungszugriff(): Boolean =
        Settings.Secure.getString(app.contentResolver, BENACHRICHTIGUNGSZUGRIFF)
            ?.split(':')?.map { it.substringBefore('/').trim() }
            ?.any(::fremdInstalliert) == true

    override fun fremderAutofill(): Boolean {
        val flach = runCatching { app.getSystemService(AutofillManager::class.java)?.autofillServiceComponentName }
            .getOrNull()?.flattenToString()
            ?: Settings.Secure.getString(app.contentResolver, AUTOFILL_DIENST)?.takeIf { it.isNotBlank() }
        return fremdInstalliert(flach?.substringBefore('/')?.trim())
    }

    /** Installiert (ein getragener, aber deinstallierter Dienst zählt nicht) und keine System-App. */
    private fun fremdInstalliert(paket: String?): Boolean {
        val info = paket?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { pm.getApplicationInfo(it, 0) }.getOrNull() }
        return info != null && (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0
    }

    private fun telefon(): TelephonyManager =
        app.getSystemService(TelephonyManager::class.java) ?: throw UnsupportedOperationException("keine Telefonie")

    private fun paketFuer(intent: Intent): String? = pm.resolveActivity(
        intent,
        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
    )?.activityInfo?.packageName

    private companion object {
        const val APK_URI = "content://de.ble1st.vigil/x.apk"
        const val APK_TYP = "application/vnd.android.package-archive"

        /** `Settings.Secure.ENABLED_NOTIFICATION_LISTENERS` (im SDK versteckt). */
        const val BENACHRICHTIGUNGSZUGRIFF: String = "enabled_notification_listeners"

        /** `Settings.Secure.AUTOFILL_SERVICE` (im SDK versteckt). */
        const val AUTOFILL_DIENST: String = "autofill_service"
        val AUCH_VERSTECKT: PackageManager.ApplicationInfoFlags =
            PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong())
        val MIT_RECHTEN: PackageManager.PackageInfoFlags =
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
    }
}

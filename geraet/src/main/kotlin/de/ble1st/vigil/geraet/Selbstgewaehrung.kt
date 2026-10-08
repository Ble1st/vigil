package de.ble1st.vigil.geraet

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context

/**
 * **Benachrichtigungsrecht selbst gewähren** (Plan §4.6, Inventur #61; Warden `data/SelfGrant.kt`): Als Device Owner
 * gewährt sich Vigil `POST_NOTIFICATIONS` selbst (`setPermissionGrantState`) – Vigil zeigt nirgends einen
 * Berechtigungsdialog, und ohne das Recht gingen Meldungen still verloren (Warden-Gerätetest 30.09.2026).
 * Beim Prozessstart auf dem Strang; idempotent (schon gewährt ⇒ kein Setzen). Ohne Device Owner nichts.
 */
class Selbstgewaehrung(context: Context) {
    private val app: Context = context.applicationContext
    private val dpm: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)

    /** `true` = gewährt (schon vorher oder jetzt); `false` = kein Device Owner oder abgelehnt. Wirft nicht. */
    fun benachrichtigungen(): Boolean = runCatching {
        Hauptfadenpruefung.pruefen("Selbstgewährung")
        if (!dpm.isDeviceOwnerApp(app.packageName)) return@runCatching false
        val admin = AndroidDpmZugriff.admin(app)
        val recht = Manifest.permission.POST_NOTIFICATIONS
        val gewaehrt = DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
        dpm.getPermissionGrantState(admin, app.packageName, recht) == gewaehrt ||
            dpm.setPermissionGrantState(admin, app.packageName, recht, gewaehrt)
    }.getOrDefault(false)
}

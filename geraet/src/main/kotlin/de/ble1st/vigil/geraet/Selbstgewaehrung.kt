package de.ble1st.vigil.geraet

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context

/**
 * **Eigene Rechte selbst gewähren** (Plan §4.6, Inventur #61; Warden `data/SelfGrant.kt`): Als Device Owner gewährt
 * sich Vigil genau zwei Laufzeitrechte selbst (`setPermissionGrantState`) – Vigil zeigt nirgends einen
 * Berechtigungsdialog:
 * * `POST_NOTIFICATIONS` – ohne das Recht gingen Meldungen still verloren (Warden-Gerätetest 30.09.2026);
 * * `BLUETOOTH_CONNECT` (E-67) – damit der Kennungen-Wächter #17 Bluetooth-Name und -Sichtbarkeit lesen kann;
 *   **nicht** das Such-Recht für Bluetooth (Vigil sucht keine Geräte).
 *
 * Beim Prozessstart auf dem Strang; idempotent (schon gewährt ⇒ kein Setzen). Ohne Device Owner nichts. Ein
 * Sensorrecht steht hier nie (Konsist „Sensorrechte nie GRANTED“, prüft auch das Such-Recht).
 */
class Selbstgewaehrung(context: Context) {
    private val app: Context = context.applicationContext
    private val dpm: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)

    /** `true` = gewährt (schon vorher oder jetzt); `false` = kein Device Owner oder abgelehnt. Wirft nicht. */
    fun benachrichtigungen(): Boolean = gewaehren(Manifest.permission.POST_NOTIFICATIONS)

    /** E-67: `BLUETOOTH_CONNECT` für den Kennungen-Wächter; Ergebnis wie [benachrichtigungen]. */
    fun bluetooth(): Boolean = gewaehren(Manifest.permission.BLUETOOTH_CONNECT)

    private fun gewaehren(recht: String): Boolean = runCatching {
        Hauptfadenpruefung.pruefen("Selbstgewährung")
        require(recht in SELBSTRECHTE)
        if (!dpm.isDeviceOwnerApp(app.packageName)) return@runCatching false
        val admin = AndroidDpmZugriff.admin(app)
        val gewaehrt = DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
        dpm.getPermissionGrantState(admin, app.packageName, recht) == gewaehrt ||
            dpm.setPermissionGrantState(admin, app.packageName, recht, gewaehrt)
    }.getOrDefault(false)

    companion object {
        /** Die einzigen Rechte, die Vigil sich selbst gewährt. */
        val SELBSTRECHTE: Set<String> =
            setOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.BLUETOOTH_CONNECT)
    }
}

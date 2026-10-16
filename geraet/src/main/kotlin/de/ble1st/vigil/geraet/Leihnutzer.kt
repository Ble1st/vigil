package de.ble1st.vigil.geraet

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.PersistableBundle
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import de.ble1st.vigil.kern.nutzer.Leihnutzergeraet
import de.ble1st.vigil.kern.nutzer.Leihnutzerregel
import de.ble1st.vigil.kern.nutzer.Leihnutzerstatus
import de.ble1st.vigil.kern.nutzer.Nutzerlage
import de.ble1st.vigil.kern.nutzer.Systemablehnung

/**
 * Port [Leihnutzergeraet] gegen das echte System (Device Owner im Hauptnutzer). **Die einzige Stelle mit
 * `createAndManageUser` und `switchUser`.** Es gibt bewusst keinen Aufruf, der einen Nutzer entfernt (E-8, Konsist
 * „kein Löschcode“): der Leihnutzer ist ephemer (`MAKE_USER_EPHEMERAL`) – Android verwirft ihn samt Daten, sobald er
 * beendet wird (Wechsel zurück, Abmelden) und spätestens beim nächsten Neustart.
 *
 * `add_user` im Soll hindert nicht: `createAndManageUser` legt den Nutzer für den Device Owner an der Restriktion
 * vorbei an (AOSP `DevicePolicyManagerService` → `UserManagerInternal.createUserEvenWhenDisallowed`); Vigil hebt
 * dafür nie eine Restriktion auf. Das Nutzerlimit (`UserManager.getMaxSupportedUsers`) ist keine öffentliche API –
 * Android meldet es beim Anlegen (`UserOperationException`, `USER_OPERATION_ERROR_MAX_USERS`), dann ist nichts
 * geändert.
 *
 * Vigil merkt sich den angelegten Nutzer nur **im Prozess** ([gemerkt]): ein Nebennutzer, den Vigil nicht kennt,
 * gilt als fremd – dann legt Vigil keinen weiteren an (fail-closed).
 */
class AndroidLeihnutzer(context: Context) : Leihnutzergeraet {
    private val app: Context = context.applicationContext
    private val dpmDienst: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)
    private val um: UserManager = app.getSystemService(UserManager::class.java)
    private val admin = AndroidDpmZugriff.admin(app)

    private val dpm: DevicePolicyManager
        get() {
            Hauptfadenpruefung.pruefen("DPM Leihnutzer")
            return dpmDienst
        }

    @Volatile
    private var gemerkt: UserHandle? = null

    override fun lage(): Nutzerlage {
        val deviceOwner = runCatching { dpm.isDeviceOwnerApp(app.packageName) }.getOrNull()
        val andere = if (deviceOwner == true) runCatching { dpm.getSecondaryUsers(admin) }.getOrNull() else null
        return Nutzerlage(
            deviceOwner = deviceOwner,
            hauptnutzer = runCatching { um.isSystemUser }.getOrNull(),
            mehrnutzer = runCatching { UserManager.supportsMultipleUsers() }.getOrNull(),
            nutzerAnzahl = andere?.let { it.size + 1 },
            hoechstens = null,
            status = andere?.let(::status),
            nutzerwechselGesperrt = runCatching { um.hasUserRestriction(UserManager.DISALLOW_USER_SWITCH) }.getOrNull(),
            kioskAktiv = null,
            addUserImSoll = null,
        )
    }

    /** Ohne Nebennutzer [Leihnutzerstatus.KEINER]; der gemerkte ⇒ VORHANDEN/AKTIV; jeder andere ⇒ FREMD. */
    private fun status(andere: List<UserHandle>): Leihnutzerstatus {
        val g = gemerkt?.takeIf { it in andere }
        if (g == null) gemerkt = null
        return when {
            andere.isEmpty() -> Leihnutzerstatus.KEINER
            g == null || andere.size > 1 -> Leihnutzerstatus.FREMD
            // isUserRunning für einen anderen Nutzer verlangt ggf. Systemrechte – unlesbar zählt als „vorhanden“.
            runCatching { um.isUserRunning(g) }.getOrDefault(false) -> Leihnutzerstatus.AKTIV
            else -> Leihnutzerstatus.VORHANDEN
        }
    }

    override fun anlegen(name: String): Systemablehnung? {
        val extras = PersistableBundle().apply { putBoolean(EXTRA_LEIHNUTZER, true) }
        return try {
            val h = dpm.createAndManageUser(admin, name, admin, extras, FLAGS)
                ?: return Systemablehnung(false, "kein Nutzer zurückgegeben")
            gemerkt = h
            Log.i(TAG, "Leihnutzer angelegt (ephemer)")
            null
        } catch (e: UserManager.UserOperationException) {
            val code = e.userOperationResult
            Log.w(TAG, "Leihnutzer abgelehnt: Fehlercode $code")
            Systemablehnung(code == UserManager.USER_OPERATION_ERROR_MAX_USERS, "Fehlercode $code")
        } catch (e: SecurityException) {
            Log.w(TAG, "Leihnutzer abgelehnt: ${e.javaClass.simpleName}")
            Systemablehnung(false, e.javaClass.simpleName)
        }
    }

    override fun wechseln(): Boolean {
        val h = gemerkt ?: return false
        val ok = runCatching { dpm.switchUser(admin, h) }.getOrDefault(false)
        Log.i(TAG, "Wechsel in den Leihnutzer: ${if (ok) "angenommen" else "abgelehnt"}")
        return ok
    }

    companion object {
        private const val TAG = "VigilLeihnutzer"

        /** Admin-Extra des neuen Nutzers (nur Kennzeichen; Vigil erkennt den Leihnutzer am Nicht-Systemnutzer). */
        const val EXTRA_LEIHNUTZER: String = "de.ble1st.vigil.extra.LEIHNUTZER"

        /** Ephemer (Android verwirft ihn beim Beenden) und ohne Einrichtungsassistent – genau diese zwei. */
        const val FLAGS: Int = DevicePolicyManager.MAKE_USER_EPHEMERAL or DevicePolicyManager.SKIP_SETUP_WIZARD
    }
}

/**
 * **Grundschutz im Leihnutzer** (Vigil ist dort Profile Owner): setzt genau die festen Restriktionen
 * [Leihnutzerregel.GRUNDSCHUTZ] – lokal für diesen Nutzer, idempotent, nie etwas anderes. Läuft nur, wenn Vigil
 * **nicht** im Systemnutzer und dort Profile Owner ist; sonst tut es nichts (im Hauptnutzer setzt nur der
 * Änderungspfad). Liefert eine Logzeile.
 */
class Leihnutzerschutz(context: Context) {
    private val app: Context = context.applicationContext

    @Suppress("ReturnCount") // Hauptnutzer, nicht Profile Owner, Ergebnis
    fun einrichten(): String {
        Hauptfadenpruefung.pruefen("DPM Leihnutzer-Grundschutz")
        val um = app.getSystemService(UserManager::class.java)
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        if (um.isSystemUser) return "Grundschutz: Hauptnutzer – nichts zu tun"
        if (!dpm.isProfileOwnerApp(app.packageName)) return "Grundschutz: Vigil ist hier nicht Profile Owner"
        val admin = AndroidDpmZugriff.admin(app)
        val gesetzt = Leihnutzerregel.GRUNDSCHUTZ.map { r ->
            r to runCatching { dpm.addUserRestriction(admin, r) }.isSuccess
        }
        val fehlt = gesetzt.filterNot { it.second }.map { it.first }
        return "Grundschutz: ${gesetzt.size - fehlt.size}/${gesetzt.size} gesetzt" +
            if (fehlt.isEmpty()) "" else ", abgelehnt: ${fehlt.joinToString()}"
    }
}

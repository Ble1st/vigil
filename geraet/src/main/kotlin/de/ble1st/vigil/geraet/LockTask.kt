package de.ble1st.vigil.geraet

import android.app.ActivityManager
import android.app.admin.DevicePolicyIdentifiers
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import de.ble1st.vigil.kern.automatik.Kioskgeraet
import de.ble1st.vigil.kern.automatik.Kiosklage
import de.ble1st.vigil.kern.automatik.Sperrende
import de.ble1st.vigil.kern.modell.KioskStrenge

/**
 * **Lock Task des Vigil-Kiosks** (M6, Inventur #46, Warden `SentinelManager.prepareEngage`/`claimHome`/
 * `releaseDevicePolicies`, `SentinelTriggerProfile`): die **einzige** Stelle für `setLockTaskPackages`,
 * `setLockTaskFeatures` und den Startbildschirm-Alias (Konsist). Freigabeliste ist **nur Vigil** (E-12, kein
 * Fremd-App-Kiosk). Aufgerufen nur vom Änderungspfad (`kern/aenderung/Kioskpfad`) auf dem Strang, nie auf dem
 * Hauptfaden.
 *
 * **Notruf (Invariante „Notruf nie blockieren“).** Android lässt im Lock Task den Notruf ausdrücklich zu: AOSP
 * `LockTaskController.isEmergencyCallTask` nimmt den Notruf-Wähler (`com.android.phone/.EmergencyDialer`, wie ihn der
 * Sperrbildschirm öffnet), `ACTION_CALL_EMERGENCY` und die System-Telefon-App von der Lock-Task-Sperre aus [Wissen,
 * AOSP `services/core/java/com/android/server/wm/LockTaskController.java`; am Core-M6 vom Nutzer zu prüfen, L2C].
 * Deshalb setzt **jede** Strenge [DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD]: Ohne dieses Merkmal schaltet der
 * Lock Task den Sperrbildschirm ab – und mit ihm dessen Taste „Notruf“; mit ihm bleibt die Displaysperre (samt
 * Notruf-Taste) im Kiosk erhalten, und das Gerät ist im Kiosk nicht ohne Displaysperre bedienbar. Dazu zeigt die
 * Kiosk-Fläche einen eigenen Notruf-Knopf (Telefon-App mit 112). Die Merkmale je Strenge:
 *
 * * **STRENG** = `KEYGUARD`: nur, was der Notruf braucht (Sperrbildschirm mit Notruf-Taste); keine
 *   Benachrichtigungen, kein Ein/Aus-Menü, keine Home-/Übersicht-Taste, keine Statusleisten-Infos.
 * * **STANDARD** = `KEYGUARD`, `GLOBAL_ACTIONS`, `SYSTEM_INFO`, `NOTIFICATIONS`, `HOME`: wie Warden STANDARD plus
 *   Statusleisten-Infos; `NOTIFICATIONS` verlangt `HOME` (sonst `IllegalArgumentException`, Warden live belegt) –
 *   die Home-Taste führt nur zum Kiosk-Alias.
 * * **SCHNELL** = STANDARD + `OVERVIEW`: die Übersicht zeigt nur freigegebene Tasks (= Vigil); `OVERVIEW` verlangt
 *   ebenfalls `HOME`.
 *
 * **K-05:** STANDARD und SCHNELL (die einzigen mit `NOTIFICATIONS`) setzen zusätzlich
 * `LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK` (API 30): Tippen auf eine Vigil-Benachrichtigung darf die
 * komplette `MainActivity` nicht in den Lock Task holen – der Kiosk bliebe sonst eine normale App-Oberfläche. Der
 * Notruf startet in einem **eigenen** Task (`FLAG_ACTIVITY_NEW_TASK`, AOSP-Ausnahme für Notruf-Tasks) und das
 * Wiederzeigen der `KioskActivity` ist `singleTask` (`onNewIntent`, kein neuer Start im Task) – beides am Core-Gerät zu
 * prüfen (Gerätetest-Plan K-05); STRENG hat keine Benachrichtigungen und braucht das Merkmal nicht.
 *
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7):** [sperreLoesen] lässt die Kiosk-Fläche den Lock Task lösen und wartet auf
 * `LOCK_TASK_MODE_NONE`, **bevor** der Pfad Alias und Freigabeliste anfasst; [sperreFrei] prüft nach dem Notausgang
 * [freigeben] begrenzt nach. Beides über [Sperrende], gelesen wird `ActivityManager.lockTaskModeState`.
 *
 * @param flaecheLoesen T-B1: bittet die lebende Kiosk-Fläche (`:app/KioskActivity`), auf ihrem Hauptfaden
 *   `stopLockTask()` zu rufen; `false` = keine Fläche. Wird vom Strang aufgerufen, darf nicht blockieren.
 * @param vermerken B-6 (Emulatortest 23.10.2026): bekommt **vor** jedem Setzen bzw. Aufheben der Lock-Task-Freigabe
 *   und der Startbildschirm-Vorgabe deren Policy-Identifier (`lockTask`, `persistentPreferredActivity`), damit der
 *   N14-Rückruf „aufgehoben“ nach „Kiosk aus“ als Echo der eigenen Änderung gilt (wie `AndroidDpmZugriff`, N-1-Klasse).
 *   Ein Fehler im Vermerk hält das Setzen nie auf.
 */
class LockTask(
    context: Context,
    private val flaecheLoesen: () -> Boolean = { false },
    private val vermerken: (String) -> Unit = {},
) : Kioskgeraet {
    private val app: Context = context.applicationContext
    private val dpmDienst: DevicePolicyManager = app.getSystemService(DevicePolicyManager::class.java)
    private val am: ActivityManager? = app.getSystemService(ActivityManager::class.java)
    private val dpm: DevicePolicyManager
        get() {
            Hauptfadenpruefung.pruefen("LockTask")
            return dpmDienst
        }
    private val admin: ComponentName = AndroidDpmZugriff.admin(app)
    private val paket: String = app.packageName

    override fun deviceOwner(): Boolean = runCatching { dpm.isDeviceOwnerApp(paket) }.getOrDefault(false)

    override fun vorbereiten(strenge: KioskStrenge): Result<Unit> = runCatching {
        check(dpm.isDeviceOwnerApp(paket)) { "Vigil ist nicht Device Owner" }
        val soll = merkmale(strenge)
        vermerk(DevicePolicyIdentifiers.LOCK_TASK_POLICY)
        dpm.setLockTaskPackages(admin, arrayOf(paket))
        dpm.setLockTaskFeatures(admin, soll)
        // Rücklesen: ohne Freigabe würde startLockTask() nur das normale Anheften auslösen, das jeder lösen kann.
        check(dpm.isLockTaskPermitted(paket)) { "Lock Task nicht freigegeben" }
        val ist = dpm.getLockTaskFeatures(admin)
        check(ist == soll) { "Lock-Task-Merkmale weichen ab: $ist statt $soll" }
    }

    override fun freigeben(): Result<Unit> = runCatching {
        vermerk(DevicePolicyIdentifiers.LOCK_TASK_POLICY)
        dpm.setLockTaskPackages(admin, emptyArray())
    }

    /** T-B1: die Fläche löst, dann warten bis frei (≈ 3 s höchstens, drei Anforderungen). */
    override fun sperreLoesen(): Result<Unit> = abwarten(Sperrende(::gesperrt, flaecheLoesen))

    /** T-B1: nach [freigeben] nur warten, bis Android dauerhaft frei meldet (nichts anzufordern). */
    override fun sperreFrei(): Result<Unit> =
        abwarten(Sperrende(::gesperrt, anfordern = { true }, stabil = Sperrende.STABIL_NACH_FREIGABE))

    /**
     * Blockierend auf dem Strang. Auf dem Hauptfaden wird nie gewartet (die Fläche löst dort – Warten hielte sie auf):
     * dann zählt nur ein schon freier Zustand.
     */
    private fun abwarten(s: Sperrende): Result<Unit> {
        if (aufHauptfaden()) {
            return if (gesperrt() == false) Result.success(Unit) else Result.failure(IllegalStateException(HAUPTFADEN))
        }
        return when (val l = Sperrende.abwarten(s) { Thread.sleep(it) }) {
            is Sperrende.Lage.Geloest -> Result.success(Unit)
            is Sperrende.Lage.Gescheitert ->
                Result.failure(IllegalStateException("Lock Task nicht gelöst: ${l.grund} (${l.anforderungen}×)"))
            Sperrende.Lage.Warten -> Result.failure(IllegalStateException("Lock Task nicht gelöst"))
        }
    }

    /** `true` gesperrt oder angeheftet, `false` frei, `null` unlesbar (gilt nie als frei). */
    private fun gesperrt(): Boolean? = runCatching {
        checkNotNull(am).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }.getOrNull()

    private fun aufHauptfaden(): Boolean = runCatching { Looper.getMainLooper().isCurrentThread }.getOrDefault(false)

    /** B-6: eigene Änderung vermerken; scheitert es, wird trotzdem gesetzt (nur das Protokoll wird lauter). */
    private fun vermerk(identifier: String) {
        runCatching { vermerken(identifier) }
    }

    /**
     * Startbildschirm-Alias (Warden `claimHome`): nach einem Neustart erscheint der Kiosk direkt als Startbildschirm,
     * nicht erst mit dem späten `BOOT_COMPLETED`. Ist der Alias deaktiviert, übergeht Android die Vorgabe – zweite
     * Sicherung neben `clearPackagePersistentPreferredActivities`. Beim Ausschalten läuft jeder Schritt für sich.
     */
    override fun startbildschirm(an: Boolean): Result<Unit> = if (an) {
        runCatching {
            app.packageManager.setComponentEnabledSetting(
                alias(), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
            )
            val filter = IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
            }
            vermerk(DevicePolicyIdentifiers.PERSISTENT_PREFERRED_ACTIVITY_POLICY)
            dpm.addPersistentPreferredActivity(admin, filter, alias())
        }
    } else {
        val vorgabe = runCatching {
            vermerk(DevicePolicyIdentifiers.PERSISTENT_PREFERRED_ACTIVITY_POLICY)
            dpm.clearPackagePersistentPreferredActivities(admin, paket)
        }
        val alias = runCatching {
            app.packageManager.setComponentEnabledSetting(
                alias(), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
            )
        }
        vorgabe.exceptionOrNull()?.let { Result.failure(it) } ?: alias
    }

    override fun lage(): Kiosklage = Kiosklage(
        erlaubt = runCatching { dpm.isLockTaskPermitted(paket) }.getOrNull(),
        merkmale = runCatching { dpm.getLockTaskFeatures(admin) }.getOrNull(),
        startbildschirm = runCatching {
            app.packageManager.getComponentEnabledSetting(alias()) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrNull(),
    )

    private fun alias(): ComponentName = ComponentName(paket, ALIAS)

    companion object {
        /** Der Startbildschirm-Alias (`:app`-Manifest, `activity-alias` auf `KioskActivity`, standardmäßig aus). */
        const val ALIAS: String = "de.ble1st.vigil.KioskStartAlias"

        private const val HAUPTFADEN = "Lock Task nicht gelöst: auf dem Hauptfaden wird nicht gewartet"

        private const val STRENG: Int = DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD
        private const val STANDARD: Int = STRENG or
            DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or
            DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO or
            DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS or
            DevicePolicyManager.LOCK_TASK_FEATURE_HOME or
            DevicePolicyManager.LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK

        /**
         * Lock-Task-Merkmale je Strenge (Tabelle oben). Jede enthält `KEYGUARD` (Notruf über den Sperrbildschirm);
         * STANDARD und SCHNELL zusätzlich `BLOCK_ACTIVITY_START_IN_TASK` (K-05).
         */
        fun merkmale(strenge: KioskStrenge): Int = when (strenge) {
            KioskStrenge.STRENG -> STRENG
            KioskStrenge.STANDARD -> STANDARD
            KioskStrenge.SCHNELL -> STANDARD or DevicePolicyManager.LOCK_TASK_FEATURE_OVERVIEW
        }

        /**
         * Android-Hauptversion (`Build.VERSION.RELEASE`, „15“ ⇒ 15; unlesbar ⇒ 0) – die Notruf-Bestätigung L2C gilt
         * nur unter derselben (Warden `NotrufBestaetigung`); bewusst kein `SDK_INT` (Plan §6.4 Regel 7).
         */
        fun androidVersion(): Int = Build.VERSION.RELEASE.substringBefore('.').toIntOrNull() ?: 0

        /**
         * Darf Vigil anheften? (`isLockTaskPermitted`, ein schneller Lesezugriff; die `KioskActivity` fragt vor
         * `startLockTask()` – ohne Freigabe wäre es nur das normale Bildschirm-Anheften, das jeder lösen kann.)
         */
        fun erlaubt(context: Context): Boolean = runCatching {
            context.getSystemService(DevicePolicyManager::class.java).isLockTaskPermitted(context.packageName)
        }.getOrDefault(false)
    }
}

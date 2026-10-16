package de.ble1st.vigil.waechter

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.io.File

/**
 * N20 „Gerät prüfen“: was Vigil über nicht steuerbare Best Practices **lesen** kann (nur `Settings.System` und
 * `Settings.Global`, keine Nutzerdaten). Je Wert `null` = nicht lesbar (fail-closed: die Seite zählt ihn als offen).
 *
 * @property passwoerterSichtbar `Settings.System.TEXT_SHOW_PASSWORD` („Passwörter anzeigen“, CIS 1.8 L2) an.
 * @property entwickleroptionen `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED` an (W-12, CIS 1.9 L1).
 * @property usbDebugging `Settings.Global.ADB_ENABLED` an – derselbe Wert, den der Wächter USB-Debugging (#7) liest;
 *   die Checkliste zeigt ihn nur und verweist auf den Wächter.
 */
data class Geraetebefunde(
    val passwoerterSichtbar: Boolean?,
    val entwickleroptionen: Boolean?,
    val usbDebugging: Boolean?,
)

/**
 * Leser für [Geraetebefunde]. **Kein Wächter-Leser** (kein Signal, keine Grundlinie, kein Enum-Eintrag): die Seite
 * „Gerät prüfen“ liest beim Öffnen. Entwickleroptionen und ADB kommen über den vorhandenen [AdbLeser] (eine Stelle
 * für beide Werte). „Passwörter anzeigen“ fehlt in Android als gesetzter Wert, solange niemand ihn ändert – dann gilt
 * wie im System (`TextView`) der Standard **an**.
 */
class GeraetepruefungLeser(context: Context) {
    private val app: Context = context.applicationContext

    fun lesen(): Geraetebefunde {
        val adb = runCatching { AdbLeser(app).lesen() }.getOrNull()
        val passwoerter = runCatching {
            Settings.System.getInt(app.contentResolver, Settings.System.TEXT_SHOW_PASSWORD, PASSWORT_STANDARD) != 0
        }.getOrNull()
        return Geraetebefunde(passwoerter, adb?.entwickler, adb?.adb)
    }

    private companion object {
        /** AOSP-Standard für `show_password`, wenn der Wert nie gesetzt wurde: an. */
        const val PASSWORT_STANDARD = 1
    }
}

/** Speicher-Tagging (MTE, Arm v8.5+) – nur gelesen, Vigil setzt `setMtePolicy` nie (feature-recherche C-06). */
enum class Mtestand {
    /** `DevicePolicyManager.isMtePolicyEnforced()` – eine Richtlinie erzwingt MTE. */
    ERZWUNGEN,

    /** Der Kernel meldet die CPU-Fähigkeit `mte` (`/proc/cpuinfo`, Zeile `Features`). */
    UNTERSTUETZT,

    /** CPU ohne `mte` (z. B. Core-M6: QCM4490, Armv8.2) oder kein arm64-Gerät. */
    NICHT_UNTERSTUETZT,

    /** Weder Richtlinie noch CPU-Fähigkeit lesbar. */
    UNLESBAR,
}

/**
 * Leser für [Mtestand]. Öffentlich und belastbar sind nur zwei Quellen: der Richtlinienstatus
 * `DevicePolicyManager.isMtePolicyEnforced()` (statisch, API 35 = minSdk) und die Hardware-Fähigkeiten, die der
 * Kernel in `/proc/cpuinfo` (`Features: … mte …`, `HWCAP2_MTE`) für jede App lesbar ausgibt. `ro.arm64.memtag.*`
 * (SystemProperties) ist nicht öffentlich und wird nicht gelesen. Nichts davon setzt etwas.
 */
class MteLeser(
    private val richtlinie: () -> Boolean? = { runCatching { DevicePolicyManager.isMtePolicyEnforced() }.getOrNull() },
    private val cpuinfo: () -> String? = { runCatching { File(CPUINFO).readText() }.getOrNull() },
    private val abis: () -> List<String> = { Build.SUPPORTED_ABIS.toList() },
) {
    fun lesen(): Mtestand = bewerten(richtlinie(), cpuinfo(), abis())

    companion object {
        const val CPUINFO: String = "/proc/cpuinfo"

        /** Reine Bewertung (testbar): Richtlinie vor CPU-Fähigkeit vor ABI. */
        fun bewerten(erzwungen: Boolean?, cpuinfo: String?, abis: List<String>): Mtestand {
            val merkmale = cpuinfo?.lineSequence()
                ?.filter { it.trimStart().startsWith("Features", ignoreCase = true) && ':' in it }
                ?.map { z -> z.substringAfter(':').trim().split(Regex("\\s+")).toSet() }
                ?.toList()
                .orEmpty()
            return when {
                erzwungen == true -> Mtestand.ERZWUNGEN
                merkmale.any { "mte" in it } -> Mtestand.UNTERSTUETZT
                merkmale.isNotEmpty() -> Mtestand.NICHT_UNTERSTUETZT
                abis.isNotEmpty() && "arm64-v8a" !in abis -> Mtestand.NICHT_UNTERSTUETZT
                else -> Mtestand.UNLESBAR
            }
        }
    }
}

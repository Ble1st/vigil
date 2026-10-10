package de.ble1st.vigil

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.util.Log
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.ui.nachweis.BildschirmschutzBereitstellen
import de.ble1st.vigil.ui.waechter.KioskFlaeche
import de.ble1st.vigil.ui.waechter.KioskFlaechenModell

/** Was [Kioskanheftung.fortsetzen] getan hat (Log, Tests). */
enum class Anheftung {
    /** Kiosk laut Zustand nicht aktiv (oder unlesbar) – die Activity schließt sich. */
    BEENDEN,

    /** Schon im Lock Task – nichts zu tun. */
    SCHON,

    /** Android erlaubt Vigil das Anheften nicht (`isLockTaskPermitted`) – kein normales Anheften, Hinweis im Log. */
    NICHT_ERLAUBT,

    /** `startLockTask()` aufgerufen. */
    ANGEHEFTET,
}

/**
 * Die Entscheidung der [KioskActivity] in `onResume` (Warden `KioskAblauf.anheftenFallsNoetig`), ohne Android-Typen
 * prüfbar: **nur** bei aktivem Kiosk und nur, wenn Android Vigil das Anheften erlaubt – sonst wäre `startLockTask()`
 * nur das normale Bildschirm-Anheften, das jeder selbst lösen kann.
 */
class Kioskanheftung(
    private val aktiv: () -> Boolean?,
    private val erlaubt: () -> Boolean,
    private val imLockTask: () -> Boolean,
    private val anheften: () -> Unit,
) {
    fun fortsetzen(): Anheftung = when {
        aktiv() != true -> Anheftung.BEENDEN
        imLockTask() -> Anheftung.SCHON
        !erlaubt() -> Anheftung.NICHT_ERLAUBT
        else -> Anheftung.ANGEHEFTET.also { anheften() }
    }
}

/**
 * **Kiosk-Bildschirm** (Plan §3.3, Inventur #46, Warden `ui/SentinelActivity`): Vollbild-Fläche aus `:ui`
 * ([KioskFlaeche]). Die **einzige** Stelle mit `startLockTask()`/`stopLockTask()` (Konsist): angeheftet wird in
 * [onResume] nur bei aktivem Kiosk und mit `isLockTaskPermitted`; gelöst nur, nachdem der Pfad `Kiosk(aus)` mit PIN
 * oder Code ausgeführt hat (der Pfad leert zuvor die Freigabeliste). Zurück wird verschluckt, nicht in „Zuletzt
 * verwendet“, sichere Fenster ([Fensterregeln]). Ein Austritt ohne Nachweis (`onLockTaskModeExiting`) startet diese
 * Activity sofort wieder (`Kioskbetrieb.austritt`). Der Startbildschirm-Alias `KioskStartAlias` zeigt auf sie und ist
 * nur aktiviert, solange der Kiosk läuft (`:geraet/LockTask`).
 *
 * **Notruf:** der Knopf öffnet die System-Telefon-App mit 112 (`ACTION_DIAL`, keine Berechtigung; AOSP
 * `LockTaskController.isEmergencyCallTask` lässt die System-Telefon-App im Lock Task zu [Wissen]); der Sperrbildschirm
 * mit seiner Notruf-Taste bleibt in jeder Strenge erhalten (`LOCK_TASK_FEATURE_KEYGUARD`). Nichts hier sperrt den
 * Notruf-Weg.
 */
class KioskActivity : FragmentActivity() {
    private lateinit var anheftung: Kioskanheftung
    private val modell: KioskFlaechenModell by viewModels {
        viewModelFactory { initializer { KioskFlaechenModell((application as VigilApplication).dienste.bedienung) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Fensterregeln.anwenden(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dienste = (application as VigilApplication).dienste
        anheftung = Kioskanheftung(
            aktiv = { dienste.daten.kiosk.lesen().getOrNull()?.aktiv },
            erlaubt = { LockTask.erlaubt(this) },
            imLockTask = ::imLockTask,
            anheften = ::startLockTask,
        )
        val bedienung = dienste.bedienung
        // Zurück (Taste, Geste, Predictive Back) ist im Kiosk immer verschluckt – nur ein Hinweis auf der Fläche.
        onBackPressedDispatcher.addCallback(this, zurueckSperre(modell))
        setContent {
            VigilTheme {
                BildschirmschutzBereitstellen({ bedienung.bildschirmschutz }) {
                    KioskFlaeche(modell, ::notruf, ::beendet)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Fensterregeln.anwenden(this)
        val a = anheftung.fortsetzen()
        Log.i(TAG, "Kiosk-Bildschirm: $a")
        if (a == Anheftung.BEENDEN) finish()
    }

    private fun zurueckSperre(m: KioskFlaechenModell) = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = m.zurueckVerschluckt()
    }

    /** Nach `Kiosk(aus)` durch den Pfad: lösen (falls die leere Freigabeliste es nicht schon tat) und schließen. */
    private fun beendet() {
        if (imLockTask()) runCatching { stopLockTask() }
        Toast.makeText(this, R.string.kiosk_beendet, Toast.LENGTH_SHORT).show()
        finish()
    }

    /** Notruf-Weg: System-Telefon-App mit 112; ohne sie die Standard-Wahl. Nie blockiert, keine PIN. */
    private fun notruf() {
        val wahl = Intent(Intent.ACTION_DIAL, Uri.parse(NOTRUF)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val system = runCatching { getSystemService(TelecomManager::class.java).systemDialerPackage }.getOrNull()
        val gestartet = runCatching { startActivity(Intent(wahl).apply { system?.let(::setPackage) }) }.isSuccess ||
            runCatching { startActivity(wahl) }.isSuccess
        if (!gestartet) Toast.makeText(this, R.string.kiosk_notruf_sperrbildschirm, Toast.LENGTH_LONG).show()
    }

    private fun imLockTask(): Boolean = runCatching {
        getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }.getOrDefault(false)

    companion object {
        private const val TAG = "Vigil"
        private const val NOTRUF = "tel:112"

        /** Start aus dem Prozess (Pfad, Reaktion, Kachel, Boot, Austritt): eigener Task, ganz nach vorn. */
        fun intent(context: Context): Intent = Intent(context, KioskActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

package de.ble1st.vigil

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.util.Log
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.ble1st.vigil.design.VigilTheme
import de.ble1st.vigil.geraet.LockTask
import de.ble1st.vigil.kern.automatik.Sperrende
import de.ble1st.vigil.ui.nachweis.BildschirmschutzBereitstellen
import de.ble1st.vigil.ui.waechter.KioskFlaeche
import de.ble1st.vigil.ui.waechter.KioskFlaechenModell
import java.lang.ref.WeakReference

/** Was [Kioskanheftung.fortsetzen] getan hat (Log, Tests). */
enum class Anheftung {
    /** Kiosk laut gelesenem Zustand nicht aktiv – die Activity schließt sich (ein Lesefehler ist nie BEENDEN, K-02). */
    BEENDEN,

    /** Schon im Lock Task – nichts zu tun. */
    SCHON,

    /** Android erlaubt Vigil das Anheften nicht (`isLockTaskPermitted`) – kein normales Anheften, Hinweis im Log. */
    NICHT_ERLAUBT,

    /** `startLockTask()` aufgerufen. */
    ANGEHEFTET,

    /**
     * K-02: Zustand nicht lesbar und Anheften nicht erlaubt – die Fläche bleibt offen (kein `finish()`: das würde
     * einen Lock Task beenden, den es vielleicht gibt), Ausfall wird gemeldet, das nächste `onResume` liest neu.
     */
    UNLESBAR,
}

/**
 * Die Entscheidung der [KioskActivity] in `onResume` (Warden `KioskAblauf.anheftenFallsNoetig`), ohne Android-Typen
 * prüfbar: **nur** bei aktivem Kiosk und nur, wenn Android Vigil das Anheften erlaubt – sonst wäre `startLockTask()`
 * nur das normale Bildschirm-Anheften, das jeder selbst lösen kann. Den Zustand ([aktiv]; `null` = unlesbar) liest
 * die Activity **auf dem Strang** und reicht ihn hierher – diese Entscheidung selbst ist reine Logik ohne Dateizugriff.
 *
 * **K-02 (fail-closed):** Ein unlesbarer Zustand ist nie „aus“. Nur `aktiv == false` schließt. Bei `null` gilt:
 * schon im Lock Task ⇒ halten ([Anheftung.SCHON]); erlaubt Android das Anheften (die Freigabeliste steht, der Kiosk
 * wurde also eingerichtet) ⇒ anheften; sonst die Fläche offen lassen ([Anheftung.UNLESBAR]).
 */
class Kioskanheftung(
    private val erlaubt: () -> Boolean,
    private val imLockTask: () -> Boolean,
    private val anheften: () -> Unit,
) {
    fun fortsetzen(aktiv: Boolean?): Anheftung = when {
        aktiv == false -> Anheftung.BEENDEN
        imLockTask() -> Anheftung.SCHON
        !erlaubt() -> if (aktiv == null) Anheftung.UNLESBAR else Anheftung.NICHT_ERLAUBT
        else -> Anheftung.ANGEHEFTET.also { anheften() }
    }
}

/**
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7): die Kiosk-Fläche schließt sich erst, wenn der Lock Task gelöst ist** – auf
 * dem Hauptfaden, ohne zu blockieren. [beginnen] lässt [Sperrende] alle [Sperrende.TAKT_MS] einen Schritt machen
 * ([spaeter] = Handler): [loesen] (`stopLockTask()`) wird höchstens dreimal angefordert; erst bei „frei“ kommt
 * [schliessen] (`finish()`), sonst [gescheitert] – die Fläche bleibt dann offen, nie ein gesperrtes Gerät ohne
 * Kiosk-Fläche. Ein laufender Schluss wird nicht doppelt begonnen; nach einem Scheitern darf neu begonnen werden.
 */
class Kioskschluss(
    private val gesperrt: () -> Boolean?,
    private val loesen: () -> Unit,
    private val spaeter: (Long, () -> Unit) -> Unit,
    private val schliessen: () -> Unit,
    private val gescheitert: (String) -> Unit,
) {
    /** Ein Schluss läuft (zwischen [beginnen] und „gelöst“ bzw. „gescheitert“). */
    var laeuft: Boolean = false
        private set

    fun beginnen() {
        if (laeuft) return
        laeuft = true
        // Die Fläche ist selbst die Kiosk-Fläche – anfordern heißt hier: selbst lösen.
        val ende = Sperrende(gesperrt, anfordern = {
            loesen()
            true
        })
        weiter(ende)
    }

    private fun weiter(ende: Sperrende) {
        when (val l = ende.schritt()) {
            Sperrende.Lage.Warten -> spaeter(Sperrende.TAKT_MS) { weiter(ende) }
            is Sperrende.Lage.Geloest -> {
                laeuft = false
                schliessen()
            }
            is Sperrende.Lage.Gescheitert -> {
                laeuft = false
                gescheitert(l.grund)
            }
        }
    }
}

/**
 * **Kiosk-Bildschirm** (Plan §3.3, Inventur #46, Warden `ui/SentinelActivity`): Vollbild-Fläche aus `:ui`
 * ([KioskFlaeche]). Die **einzige** Stelle mit `startLockTask()`/`stopLockTask()` (Konsist): angeheftet wird in
 * [onResume] nur bei aktivem Kiosk (Zustand auf dem Strang gelesen, Entscheidung auf dem Hauptfaden) und mit
 * `isLockTaskPermitted`; gelöst nur, nachdem der Pfad `Kiosk(aus)` mit PIN
 * oder Code ausgeführt hat (der Pfad leert zuvor die Freigabeliste). Zurück wird verschluckt, nicht in „Zuletzt
 * verwendet“, sichere Fenster ([Fensterregeln]). Ein Austritt ohne Nachweis (`onLockTaskModeExiting`) startet diese
 * Activity sofort wieder (`Kioskbetrieb.austritt`). Der Startbildschirm-Alias `KioskStartAlias` zeigt auf sie und ist
 * nur aktiviert, solange der Kiosk läuft (`:geraet/LockTask`).
 *
 * **Notruf:** der Knopf öffnet die System-Telefon-App mit 112 (`ACTION_DIAL`, keine Berechtigung; AOSP
 * `LockTaskController.isEmergencyCallTask` lässt die System-Telefon-App im Lock Task zu [Wissen]); der Sperrbildschirm
 * mit seiner Notruf-Taste bleibt in jeder Strenge erhalten (`LOCK_TASK_FEATURE_KEYGUARD`). Nichts hier sperrt den
 * Notruf-Weg.
 *
 * **K-02/K-03:** Ein Lesefehler des Zustands schließt die Fläche nie (siehe [Kioskanheftung]); er wird mit kurzem
 * Backoff wiederholt, erst danach als Ausfall gemeldet. Ist der Kiosk gelesen **aus**, schließt sich die Activity und
 * räumt einen noch aktiven Startbildschirm-Alias ab (sonst führte Home in diese sich schließende Fläche).
 *
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7): erst lösen, dann schließen.** Der Pfad `Kiosk(aus)` bittet die lebende
 * Fläche über [flaecheLoesen], `stopLockTask()` zu rufen, und wartet auf `LOCK_TASK_MODE_NONE`, ehe er Alias und
 * Freigabeliste anfasst (`kern/aenderung/Kioskpfad`); die Fläche bleibt dabei vorn, Android räumt keine Aufgabe ab und
 * startet keinen Startbildschirm in den noch gesperrten Zustand (bis 1.1.6: „App is not available“, LOCKED bis „OK“).
 * Geschlossen wird nur über [Kioskschluss] – bei „frei“. **Home im Kiosk** startet den Alias; der zeigt keine eigene
 * Fläche, sondern holt diese hier nach vorn und schließt sich ([alsStartbildschirm]) – so liegt im Lock Task nur
 * **eine** Kiosk-Aufgabe, und `stopLockTask()` der Fläche hebt ihn ohne Abräumen auf (bis 1.1.6 lag der Alias als
 * zweite gesperrte Aufgabe obenauf).
 */
class KioskActivity : FragmentActivity() {
    private lateinit var anheftung: Kioskanheftung
    private val haupt = Handler(Looper.getMainLooper())

    /** T-B1: eigener Handler für den Schluss – `onPause` räumt [haupt] ab, der Schluss läuft weiter. */
    private val schlussfaden = Handler(Looper.getMainLooper())
    private var schluss: Kioskschluss? = null
    private val modell: KioskFlaechenModell by viewModels {
        viewModelFactory { initializer { KioskFlaechenModell((application as VigilApplication).dienste.bedienung) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Fensterregeln.anwenden(this)
        super.onCreate(savedInstanceState)
        if (alsStartbildschirm()) {
            // T-B1: Home im Kiosk (bzw. Startbildschirm nach dem Neustart) – die eine Fläche zeigen, der Alias geht.
            runCatching { startActivity(intent(this)) }
                .onFailure { Log.w(TAG, "Kiosk-Alias: ${it.javaClass.simpleName}") }
            finish()
            return
        }
        flaeche = WeakReference(this)
        enableEdgeToEdge()
        val dienste = (application as VigilApplication).dienste
        anheftung = Kioskanheftung(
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

    override fun onPause() {
        Kioskbetrieb.sichtbarGesetzt(false)
        haupt.removeCallbacksAndMessages(null)
        super.onPause()
    }

    override fun onDestroy() {
        schlussfaden.removeCallbacksAndMessages(null)
        if (flaeche?.get() === this) flaeche = null
        super.onDestroy()
    }

    /** T-B1: als `KioskStartAlias` gestartet (Home)? Dann nur die eine Fläche nach vorn holen, keine zweite Aufgabe. */
    private fun alsStartbildschirm(): Boolean =
        componentName?.className == LockTask.ALIAS || intent?.component?.className == LockTask.ALIAS

    override fun onResume() {
        super.onResume()
        Kioskbetrieb.sichtbarGesetzt(true)
        Fensterregeln.anwenden(this)
        zustandLesen(versuch = 0)
    }

    /**
     * Der Kiosk-Zustand liegt in einer Datei: nicht auf dem Hauptfaden lesen, sondern auf dem Strang; die
     * Entscheidung (anheften/beenden) kommt danach zurück auf den Hauptfaden. K-02: ein Lesefehler (`null`) wird bis
     * zu [LESE_VERSUCHE]-mal mit Backoff wiederholt (die Datei wird atomar ersetzt – kurz unlesbar ist möglich);
     * die Entscheidung bleibt danach fail-closed ([Kioskanheftung]).
     */
    private fun zustandLesen(versuch: Int) {
        val dienste = (application as VigilApplication).dienste
        dienste.strang.einreihen {
            val aktiv = runCatching { dienste.daten.kiosk.lesen().getOrNull()?.aktiv }.getOrNull()
            runOnUiThread {
                if (aktiv == null && versuch + 1 < LESE_VERSUCHE) {
                    haupt.postDelayed({ zustandLesen(versuch + 1) }, LESE_WARTE_MS shl versuch)
                } else {
                    entscheiden(aktiv)
                }
            }
        }
    }

    /**
     * Hauptfaden: das gelesene [aktiv] umsetzen. Nur solange die Activity noch im Vordergrund ist – wurde sie
     * inzwischen pausiert oder beendet, entscheidet das nächste `onResume` neu (nie anheften im Hintergrund).
     */
    private fun entscheiden(aktiv: Boolean?) {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val a = anheftung.fortsetzen(aktiv)
        Log.i(TAG, "Kiosk-Bildschirm: $a")
        val dienste = (application as VigilApplication).dienste
        when (a) {
            // T-B1: erst wenn der Lock Task gelöst ist (Android schließt eine gesperrte Wurzel ohnehin nicht).
            Anheftung.BEENDEN -> schliessenNachLoesen { startbildschirmAufraeumen(dienste) }
            Anheftung.UNLESBAR -> dienste.strang.einreihen { dienste.kiosk.zustandUnlesbar() }
            else -> Unit
        }
    }

    /**
     * T-B1: schließen erst bei `LOCK_TASK_MODE_NONE` ([Kioskschluss]); [nachher] läuft unmittelbar vor `finish()`.
     * Bleibt der Lock Task gesperrt, bleibt die Fläche offen und es gibt einen Ausfall (das nächste `onResume` versucht
     * es erneut).
     */
    private fun schliessenNachLoesen(nachher: () -> Unit) {
        if (schluss?.laeuft == true || isFinishing || isDestroyed) return
        val dienste = (application as VigilApplication).dienste
        schluss = Kioskschluss(
            gesperrt = ::gesperrt,
            loesen = ::sperreAufheben,
            spaeter = { ms, f -> schlussfaden.postDelayed(f, ms) },
            schliessen = {
                if (!isFinishing && !isDestroyed) {
                    nachher()
                    finish()
                }
            },
            gescheitert = { grund ->
                Log.w(TAG, "Kiosk-Bildschirm: Lock Task nicht gelöst ($grund) – Fläche bleibt offen")
                dienste.strang.einreihen { dienste.kiosk.sperreNichtGeloest() }
            },
        ).also { it.beginnen() }
    }

    /** T-B1: `stopLockTask()` nur, solange Android einen Lock Task meldet (Hauptfaden). */
    private fun sperreAufheben() {
        if (!imLockTask()) return
        runCatching { stopLockTask() }.onFailure { Log.w(TAG, "stopLockTask: ${it.javaClass.simpleName}") }
    }

    /**
     * K-03: Der Kiosk ist aus – war der Startbildschirm-Alias dennoch aktiv (ein früheres Beenden scheiterte dort),
     * wird er auf dem Strang zurückgenommen und danach der echte Launcher gestartet. Ohne Alias nichts.
     */
    private fun startbildschirmAufraeumen(dienste: Dienste) {
        val app = applicationContext
        dienste.strang.einreihen {
            val aufgeraeumt = runCatching { dienste.kiosk.startbildschirmAufraeumen() }.getOrDefault(false)
            if (aufgeraeumt) {
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { app.startActivity(home) }
            }
        }
    }

    private fun zurueckSperre(m: KioskFlaechenModell) = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = m.zurueckVerschluckt()
    }

    /**
     * Nach `Kiosk(aus)` durch den Pfad: lösen (falls der Pfad es nicht schon tat), **auf „frei“ warten** (T-B1), dann
     * schließen.
     */
    private fun beendet() = schliessenNachLoesen {
        Toast.makeText(this, R.string.kiosk_beendet, Toast.LENGTH_SHORT).show()
    }

    /** Notruf-Weg: System-Telefon-App mit 112; ohne sie die Standard-Wahl. Nie blockiert, keine PIN. */
    private fun notruf() {
        val wahl = Intent(Intent.ACTION_DIAL, Uri.parse(NOTRUF)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val system = runCatching { getSystemService(TelecomManager::class.java).systemDialerPackage }.getOrNull()
        val gestartet = runCatching { startActivity(Intent(wahl).apply { system?.let(::setPackage) }) }.isSuccess ||
            runCatching { startActivity(wahl) }.isSuccess
        if (!gestartet) Toast.makeText(this, R.string.kiosk_notruf_sperrbildschirm, Toast.LENGTH_LONG).show()
    }

    private fun imLockTask(): Boolean = gesperrt() ?: false

    /** `true` gesperrt oder angeheftet, `false` frei, `null` unlesbar (für den Schluss nie „frei“). */
    private fun gesperrt(): Boolean? = runCatching {
        getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }.getOrNull()

    companion object {
        private const val TAG = "Vigil"
        private const val NOTRUF = "tel:112"

        /** T-B1: die lebende Kiosk-Fläche dieses Prozesses (singleTask: höchstens eine; nie der Alias). */
        @Volatile
        private var flaeche: WeakReference<KioskActivity>? = null

        /**
         * T-B1, vom Strang (`:geraet/LockTask.sperreLoesen`): die lebende Fläche ruft auf ihrem Hauptfaden
         * `stopLockTask()`. `false` = keine Fläche (dann bleibt dem Pfad der Notausgang Freigabeliste). Blockiert nie.
         */
        fun flaecheLoesen(): Boolean {
            val a = flaeche?.get()?.takeUnless { it.isDestroyed } ?: return false
            a.runOnUiThread { a.sperreAufheben() }
            return true
        }

        /**
         * T-B1: nach einem Lösen ohne Oberfläche (Kiosk-Boot, Absturzschleife) die lebende Fläche schließen lassen –
         * erst bei „frei“ ([Kioskschluss]). Ohne Fläche nichts. Von jedem Faden.
         */
        fun flaecheSchliessen(): Boolean {
            val a = flaeche?.get()?.takeUnless { it.isDestroyed } ?: return false
            a.runOnUiThread { a.schliessenNachLoesen {} }
            return true
        }

        /** K-02: Lesefehler-Wiederholungen (Backoff 0,5 s, 1 s – insgesamt drei Versuche). */
        private const val LESE_VERSUCHE = 3
        private const val LESE_WARTE_MS = 500L

        /** Start aus dem Prozess (Pfad, Reaktion, Kachel, Boot, Austritt): eigener Task, ganz nach vorn. */
        fun intent(context: Context): Intent = Intent(context, KioskActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

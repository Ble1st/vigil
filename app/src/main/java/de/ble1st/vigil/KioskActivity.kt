package de.ble1st.vigil

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.automatik.Sperrende
import de.ble1st.vigil.laufzeit.anker.Direktstart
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
 * die Activity **auf dem Kiosk-Lesefaden** ([Kiosklesung], V-B1 1.1.9; bis 1.1.8 auf dem Strang, hinter der
 * Start-Arbeit) und reicht ihn hierher – diese Entscheidung selbst ist reine Logik ohne Dateizugriff.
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
 *
 * **U-B1 (Emulator-Feature-Test 8, 1.1.8): und erst, wenn der Startbildschirm-Alias aus ist.** Die Fläche ist im Kiosk
 * selbst der Startbildschirm; beendet sie sich, solange der Alias noch Startbildschirm ist, startet Android sie sofort
 * neu (in 1.1.7 die Endlosschleife). Nach „frei“ wartet der Schluss deshalb, bis [startbildschirm] `false` liest (der
 * Pfad nimmt den Alias gleich nach „frei“ zurück); steht er noch, stößt er einmal [aufraeumen] an (K-03: Kiosk aus,
 * Alias verwaist). Gewartet wird erst [ALIAS_SCHNELL] Schritte im [Sperrende.TAKT_MS]-Takt, dann im
 * [ALIAS_LANGSAM_MS]-Takt bis [ALIAS_SCHRITTE] (≈ 30 s – beim Prozessstart kann der Strang so lange belegt sein);
 * wird es nichts, bleibt die Fläche offen ([gescheitert] mit [ALIAS_AKTIV]). Geschlossen wird nur, wenn **beides**
 * gilt: Lock Task frei und Alias aus.
 */
class Kioskschluss(
    private val gesperrt: () -> Boolean?,
    private val loesen: () -> Unit,
    private val spaeter: (Long, () -> Unit) -> Unit,
    private val schliessen: () -> Unit,
    private val gescheitert: (String) -> Unit,
    private val startbildschirm: () -> Boolean? = { false },
    private val aufraeumen: () -> Unit = {},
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
            is Sperrende.Lage.Geloest -> startbildschirmFrei(0)
            is Sperrende.Lage.Gescheitert -> {
                laeuft = false
                gescheitert(l.grund)
            }
        }
    }

    /** U-B1: schließen erst, wenn der Alias aus ist (und der Lock Task weiter frei). */
    private fun startbildschirmFrei(schritt: Int) {
        val frei = runCatching(gesperrt).getOrNull() == false
        val aliasAus = runCatching(startbildschirm).getOrNull() == false
        when {
            frei && aliasAus -> {
                laeuft = false
                schliessen()
            }
            schritt >= ALIAS_SCHRITTE -> {
                laeuft = false
                gescheitert(if (frei) ALIAS_AKTIV else Sperrende.NOCH_GESPERRT)
            }
            else -> {
                if (schritt == 0 && !aliasAus) runCatching(aufraeumen)
                val ms = if (schritt < ALIAS_SCHNELL) Sperrende.TAKT_MS else ALIAS_LANGSAM_MS
                spaeter(ms) { startbildschirmFrei(schritt + 1) }
            }
        }
    }

    companion object {
        /** U-B1: so viele Schritte im schnellen Takt ([Sperrende.TAKT_MS], ≈ 1 s), danach langsam. */
        const val ALIAS_SCHNELL: Int = 20

        /** U-B1: der langsame Takt des Wartens auf den Alias. */
        const val ALIAS_LANGSAM_MS: Long = 250L

        /** U-B1: höchstens so viele Schritte (≈ 1 s + 116 × 0,25 s ≈ 30 s). */
        const val ALIAS_SCHRITTE: Int = 136

        /** U-B1: Grund, wenn der Alias nach dem Beenden nicht zurückgenommen wurde – die Fläche bleibt offen. */
        const val ALIAS_AKTIV: String = "Startbildschirm-Alias noch aktiv"
    }
}

/**
 * **Kiosk-Bildschirm** (Plan §3.3, Inventur #46, Warden `ui/SentinelActivity`): Vollbild-Fläche aus `:ui`
 * ([KioskFlaeche]). Die **einzige** Stelle mit `startLockTask()`/`stopLockTask()` (Konsist): angeheftet wird in
 * [onResume] nur bei aktivem Kiosk (Zustand auf dem Kiosk-Lesefaden gelesen, Entscheidung auf dem Hauptfaden) und mit
 * `isLockTaskPermitted`; gelöst nur, nachdem der Pfad `Kiosk(aus)` mit PIN
 * oder Code ausgeführt hat (der Pfad leert zuvor die Freigabeliste). Zurück wird verschluckt, nicht in „Zuletzt
 * verwendet“, sichere Fenster ([Fensterregeln]). Ein Austritt ohne Nachweis (`onLockTaskModeExiting`) startet diese
 * Activity sofort wieder (`Kioskbetrieb.austritt`). Der Startbildschirm-Alias `KioskStartAlias` zeigt auf sie und ist
 * nur aktiviert, solange der Kiosk läuft (`:geraet/LockTask`).
 *
 * **Notruf:** der Knopf öffnet die Notruf-Wahl des Systems mit 112 (U-B2, 1.1.8: `ACTION_DIAL_EMERGENCY` an die
 * System-App dafür, keine Berechtigung; ihr Paket steht in der Lock-Task-Freigabeliste, siehe `:geraet/LockTask`).
 * Bis 1.1.7 öffnete er die System-Telefon-App (`ACTION_DIAL`) – im Lock Task fing Android das ab („Phone is not
 * available right now“, Feature-Test 8). Der Sperrbildschirm mit seiner Notruf-Taste bleibt in jeder Strenge erhalten
 * (`LOCK_TASK_FEATURE_KEYGUARD`). Nichts hier sperrt den Notruf-Weg.
 *
 * **K-02/K-03:** Ein Lesefehler des Zustands schließt die Fläche nie (siehe [Kioskanheftung]); er wird mit kurzem
 * Backoff wiederholt, erst danach als Ausfall gemeldet. Ist der Kiosk gelesen **aus**, schließt sich die Activity und
 * räumt einen noch aktiven Startbildschirm-Alias ab (sonst führte Home in diese sich schließende Fläche).
 *
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7): erst lösen, dann schließen.** Der Pfad `Kiosk(aus)` bittet die lebende
 * Fläche über [flaecheLoesen], `stopLockTask()` zu rufen, und wartet auf `LOCK_TASK_MODE_NONE`, ehe er Alias und
 * Freigabeliste anfasst (`kern/aenderung/Kioskpfad`); die Fläche bleibt dabei vorn, Android räumt keine Aufgabe ab und
 * startet keinen Startbildschirm in den noch gesperrten Zustand (bis 1.1.6: „App is not available“, LOCKED bis „OK“).
 * Geschlossen wird nur über [Kioskschluss] – bei „frei“.
 *
 * **U-B1 (Emulator-Feature-Test 8, 1.1.8) – Rückschritt aus 1.1.7 behoben: die Fläche ist selbst der
 * Startbildschirm.** 1.1.7 ließ den Alias nach „Home“ die Fläche nach vorn holen und sich sofort schließen (`finish()`
 * in `onCreate`). Eine beendete Startbildschirm-Activity startet Android aber sofort neu, und der Start der Fläche aus
 * dem Alias landete bei ihm selbst (gleiche Ziel-Activity, `singleTask`, obenauf ⇒ `onNewIntent`) – eine
 * Endlosschleife, ≈ 28 Starts je Sekunde, Fläche unbedienbar, Vigil alle ≈ 7 s vom System getötet. Jetzt gilt: es gibt
 * **genau eine** Kiosk-Fläche, und solange der Alias aktiv ist, ist sie die Startbildschirm-Activity selbst. [zeigen]
 * startet sie dann wie ein Startbildschirm ([zeigenIntent]: `ACTION_MAIN` + `CATEGORY_HOME`, nur im eigenen Paket, ohne
 * Komponente – Android führt sie damit als Startbildschirm in der Startbildschirm-Aufgabe); „Home“ trifft dieselbe
 * Instanz (`singleTask`, `onNewIntent`, keine neue Activity, keine zweite gesperrte Aufgabe), und sie schließt sich
 * nie, solange der Kiosk aktiv ist – beim Beenden erst nach „frei“ **und** wenn der Alias aus ist ([Kioskschluss]),
 * sonst startete Android sie sofort neu. Danach zeigt Android den echten Launcher (Lock Task schon frei, kein
 * `BlockedAppActivity`). Als Bremse zählt `Kioskbetrieb.flaecheGestartet` jede neue Instanz
 * (`kern/automatik/Startschleife`); eine Schleife löst den Kiosk über den Notausgang.
 *
 * **V-B1 (Emulator-Feature-Test 9, 1.1.9): nach einem Neustart sofort gesperrt.** Bis 1.1.8 las [onResume] den
 * Zustand auf dem einen Strang; stand dort schon die Start-Arbeit (Protokollkette, Selbsttest, Betriebsstart – am
 * Emulator bis 25 s), war die Fläche sichtbar, der Lock Task aber `NONE` (3 von 6 Neustarts, Settings per `am start`
 * 16 s lang vorn). Jetzt liest der Kiosk-Lesefaden ([Kiosklesung], [Kiosklesefaden]) – Millisekunden, unabhängig vom
 * Strang –, und angeheftet wird gleich danach auf dem Hauptfaden. Freigabeliste und Merkmale gelten dann schon: sie
 * stehen als DPM-Richtlinie über den Neustart (`LOCKED`, nicht `PINNED`, vor dem Betriebsstart); der Kioskpfad setzt
 * sie beim Betriebsstart wie bisher noch einmal (dieselben Werte, der Lock Task bleibt). Das Log nennt beim Anheften
 * Zeit, Strenge und die gesetzten Merkmale neben dem Soll. Dazu zeigt `Kiosklesefaden.vorlauf` die Fläche schon beim
 * Prozessstart, nicht erst nach dem Betriebsstart.
 *
 * **W-B1 (Emulator-Feature-Test 10, 1.1.10): Android sperrt die Fläche schon beim Start.** In 1.1.9 heftete sie erst in
 * `onResume` an, nach dem Lesen auf dem Lesefaden und hinter dem ersten Frame auf dem Hauptfaden (am Emulator 2…9 s);
 * startete in diesen Sekunden eine andere Activity, wurde die Fläche pausiert, bevor sie anheften konnte (oder Android
 * lehnte das Anheften ab, W-B2), und niemand holte sie zurück, bis der Betriebsstart sie 12…22 s nach dem Entsperren
 * wieder zeigte. Jetzt trägt sie im Manifest `android:lockTaskMode="if_whitelisted"` (der Alias erbt es, AOSP
 * `ParsedActivityImpl.makeAlias`): steht Vigil in der Freigabeliste (DPM-Richtlinie, gilt über den Neustart), setzt
 * Android den Lock Task beim **Start** der Fläche selbst (`ActivityTaskSupervisor.realStartActivityLocked` →
 * `LockTaskController.startLockTaskMode`, Aufgabe `LOCK_TASK_AUTH_LAUNCHABLE`) – vor `onCreate`, unabhängig vom
 * Hauptfaden, auch wenn Android sie als Startbildschirm startet; eine danach gestartete andere Activity fängt es ab.
 * Das Log nennt in `neu (…)` den Zustand, `onResume` meldet dann `SCHON (LOCKED, …)`. Ohne Freigabeliste (Kiosk aus)
 * ist die Fläche eine gewöhnliche Activity wie bisher. Wo sie doch selbst anheftet (eine lebende Fläche ohne Lock
 * Task), steht `ANGEHEFTET` erst, wenn Android den Lock Task meldet ([Anheftpruefung], W-B2), sonst „Anheften
 * abgelehnt“; die begrenzte [Kioskwache] versucht es dann erneut bzw. zeigt eine überholte Fläche wieder. Die
 * Notruf-Wahl aus der Fläche geht vor: solange sie offen ist, zeigt nichts in Vigil die Fläche ([zeigen]) und die Wache
 * wartet.
 *
 * **X-B1 (Emulator-Feature-Test 11, 1.1.15): unter Dauerfeuer sofort gesperrt.** Die Sperre beim Start setzt Android
 * erst in `realStartActivityLocked`, und dorthin kam die Fläche bis 1.1.14 erst, wenn die obere Activity pausiert war
 * (`TaskFragment.resumeTopActivity`: „Skip resume: need to start pausing“; Ende mit `completePause` bzw. nach der
 * Pause-Zeitüberschreitung von 500 ms). Holte ein neuer Fremdstart (`am start … Settings` im 0,6-s-Takt) die andere
 * Aufgabe in dieser Zeit wieder nach vorn, setzte `completePause` **sie** fort – die Fläche war angelegt, aber nicht
 * gestartet, bis die Fremdstarts aufhörten (W-15: 9,6 s; jedes Zeigen der Kiosk-Wache verlor dasselbe Rennen). Jetzt
 * trägt sie `android:resumeWhilePausing="true"` (öffentliches Manifest-Attribut, kein Recht): Android pausiert die
 * obere sofort (`startPausing`: `pauseImmediately` ⇒ `completePause` noch im selben Aufruf), startet die Fläche und
 * sperrt sie (`mLockTaskModeTasks`), bevor ein weiterer Fremdstart eintrifft – der ist dann eine Lock-Task-Verletzung.
 * Grenzen (AOSP): unterstützt die obere Activity Bild-im-Bild, wartet Android weiter auf ihre Pause
 * (`lastResumedCanPip`); pausiert gerade eine andere Activity, wartet jeder Start (`allPausedActivitiesComplete`) –
 * dann greift die Kiosk-Wache, ihr nächstes Zeigen sperrt sofort.
 */
class KioskActivity : FragmentActivity() {
    private lateinit var anheftung: Kioskanheftung
    private val haupt = Handler(Looper.getMainLooper())

    /** T-B1: eigener Handler für den Schluss – `onPause` räumt [haupt] ab, der Schluss läuft weiter. */
    private val schlussfaden = Handler(Looper.getMainLooper())
    private var schluss: Kioskschluss? = null

    /** W-B2 (1.1.10): eigener Handler für die Prüfung nach dem Anheften – sie läuft auch nach `onPause` zu Ende. */
    private val pruefFaden = Handler(Looper.getMainLooper())
    private var pruefung: Anheftpruefung? = null

    /** W-B1 (1.1.10): ein Lesen mit Entscheidung läuft (die Kiosk-Wache stößt dann kein zweites an). Hauptfaden. */
    private var entscheidungOffen = false

    /** W-B1: vorn (`onResume` bis `onPause`) – für die Kiosk-Wache, von jedem Faden gelesen. */
    @Volatile
    private var vorn = false

    /** W-B1: diese Fläche löst den Lock Task bzw. schließt sich – die Kiosk-Wache hört auf (T-B1 bleibt). */
    @Volatile
    private var loesen = false

    /** W-B1: die Notruf-Wahl ist aus dieser Fläche geöffnet, die Fläche seitdem nicht wieder vorn – sie geht vor. */
    @Volatile
    private var notrufOffen = false

    /**
     * W-B1: seit dem Öffnen der Notruf-Wahl war die Fläche pausiert. Erst ein `onResume` danach heißt „zurück aus der
     * Notruf-Wahl“ – ein noch wartendes `onResume` von vorher (etwa nach einem `onNewIntent`) gibt sie nicht frei.
     */
    private var notrufPausiert = false
    private val modell: KioskFlaechenModell by viewModels {
        viewModelFactory { initializer { KioskFlaechenModell((application as VigilApplication).dienste.bedienung) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Fensterregeln.anwenden(this)
        super.onCreate(savedInstanceState)
        // V-B1 Nebenbefund (1.1.9): nach der Entsperrung entsteht die Fläche oft vor ACTION_USER_UNLOCKED – den
        // wartenden Prozessstart zuerst nachholen (die Startroutine steht dann vor allem, was die Fläche einreiht).
        // W-B3 (1.1.10): die Fläche ist nicht directBootAware – dass Android sie erzeugt, belegt den entsperrten
        // CE-Speicher, auch wenn isUserUnlocked() noch false meldet (Entsperrung läuft).
        Direktstart.nachholen(this, "Kiosk-Bildschirm", ceKomponente = true)
        // U-B1 (1.1.8): auch als Startbildschirm-Alias die eine Fläche – nie weiterleiten und schließen (das war die
        // Endlosschleife von 1.1.7). Jede frische Instanz zählt für die Bremse gegen Startschleifen (SA-01 unten).
        flaeche = WeakReference(this)
        instanzen++
        val dienste = (application as VigilApplication).dienste
        // W-B1 (1.1.10): mit Freigabeliste hat Android den Lock Task beim Start schon gesetzt (if_whitelisted).
        Log.i(
            TAG,
            "Kiosk-Bildschirm: neu (${if (alsStartbildschirm()) "Startbildschirm" else "aus Vigil"}, " +
                "Lock Task ${sperrname()})",
        )
        // SA-01 (Sicherheitsaudit 11.11.2026, 1.1.16): für die Bremse zählt nur ein **frischer** Start. Ein Neuaufbau
        // nach einem Konfigurationswechsel (Drehen, Tastatur ein/aus, Auto-/Dockmodus) trägt savedInstanceState und
        // lässt sich vom Halter des Geräts beliebig oft auslösen – bis 1.1.15 löste zehnmal Drehen binnen 10 s den
        // Notausgang `absturzschleifeLoesen` aus, der den Kiosk ohne PIN beendet. Die Schleife aus 1.1.7 (ein
        // beendeter Startbildschirm, den Android neu startet) erzeugt immer frische Instanzen und bleibt erkannt.
        if (savedInstanceState == null) dienste.kiosk.flaecheGestartet(SystemClock.elapsedRealtime())
        // W-B1: bis der Lock Task gilt, wacht die Kiosk-Wache (begrenzt); ist er schon gesetzt, endet sie sofort.
        Kioskwache.an(this, "Kiosk-Bildschirm", ebenGezeigt = true)
        enableEdgeToEdge()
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
        vorn = false
        if (notrufOffen) notrufPausiert = true
        haupt.removeCallbacksAndMessages(null)
        // Die offene Entscheidung ist damit verworfen (das nächste onResume liest neu).
        entscheidungOffen = false
        // W-B1 (1.1.10): pausiert, ohne dass ein Lock Task gilt (eine andere Activity kam vor das Anheften) – die
        // Kiosk-Wache holt die Fläche begrenzt zurück; sie wartet bei offener Notruf-Wahl und endet bei Kiosk aus.
        if (!isFinishing && !loesen && gesperrt() == false) {
            Log.i(TAG, "Kiosk-Bildschirm: pausiert ohne Lock Task")
            Kioskwache.an(this, "pausiert ohne Lock Task")
        }
        super.onPause()
    }

    override fun onDestroy() {
        schlussfaden.removeCallbacksAndMessages(null)
        pruefFaden.removeCallbacksAndMessages(null)
        if (flaeche?.get() === this) flaeche = null
        super.onDestroy()
    }

    /** Als `KioskStartAlias` bzw. mit dem Startbildschirm-Intent gestartet (nur für das Log)? */
    private fun alsStartbildschirm(i: Intent? = intent): Boolean =
        componentName?.className == LockTask.ALIAS || i?.component?.className == LockTask.ALIAS ||
            i?.hasCategory(Intent.CATEGORY_HOME) == true

    /**
     * U-B1 (1.1.8): „Home“ im Kiosk und jedes Zeigen aus dem Prozess treffen **diese** Instanz (`singleTask`) – keine
     * neue Activity, kein `finish()`. `onResume` danach liest den Zustand wie immer (hält bzw. heftet wieder an).
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Log.i(TAG, "Kiosk-Bildschirm: neuer Intent (${if (alsStartbildschirm(intent)) "Home" else "aus Vigil"})")
    }

    override fun onResume() {
        super.onResume()
        Kioskbetrieb.sichtbarGesetzt(true)
        vorn = true
        // W-B1: nach einer Pause wieder vorn – eine aus ihr geöffnete Notruf-Wahl ist geschlossen.
        if (notrufPausiert) {
            notrufOffen = false
            notrufPausiert = false
        }
        fortsetzungen++
        Fensterregeln.anwenden(this)
        zustandLesen()
    }

    /**
     * Der Kiosk-Zustand liegt in einer Datei: nicht auf dem Hauptfaden lesen. **V-B1 (1.1.9):** auch nicht auf dem
     * Strang (dort stand nach einem Neustart die Start-Arbeit davor), sondern auf dem Kiosk-Lesefaden ([Kiosklesung]);
     * die Entscheidung (anheften/beenden) kommt danach zurück auf den Hauptfaden. K-02: ein Lesefehler (`null`) wird
     * mit Backoff wiederholt (die Datei wird atomar ersetzt – kurz unlesbar ist möglich), schon dazwischen
     * fail-closed angeheftet, falls erlaubt; die endgültige Entscheidung bleibt fail-closed ([Kioskanheftung]).
     */
    private fun zustandLesen() {
        val app = applicationContext
        val beginn = SystemClock.elapsedRealtime()
        entscheidungOffen = true
        Kiosklesung(
            lesen = { Kiosklesefaden.lesen(app) },
            lesefaden = Kiosklesefaden::einreihen,
            hauptfaden = { ms, f -> haupt.postDelayed(f, ms) },
            entscheiden = { stand, endgueltig ->
                entscheiden(stand, endgueltig, SystemClock.elapsedRealtime() - beginn)
            },
        ).beginnen()
    }

    /**
     * Hauptfaden: den gelesenen [stand] umsetzen (`null` = unlesbar; [ms] = seit `onResume`). Nur solange die
     * Activity noch im Vordergrund ist – wurde sie inzwischen pausiert oder beendet, entscheidet das nächste
     * `onResume` neu (nie anheften im Hintergrund) – und nie während eines laufenden Schlusses ([Kioskschluss]: er
     * löst gerade den Lock Task). [endgueltig] `false` (K-02, noch Leseversuche offen): nur fail-closed anheften,
     * nie schließen, kein Ausfall.
     */
    private fun entscheiden(stand: Kioskstand?, endgueltig: Boolean, ms: Long) {
        if (endgueltig) entscheidungOffen = false
        val vorn = !isFinishing && !isDestroyed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        if (!vorn || schluss?.laeuft == true) return
        if (endgueltig) umsetzen(stand, ms) else vorlaeufig(ms)
    }

    /** K-02, noch Leseversuche offen: nur fail-closed anheften (falls erlaubt) – nie schließen, kein Ausfall. */
    private fun vorlaeufig(ms: Long) {
        if (anheftung.fortsetzen(null) == Anheftung.ANGEHEFTET) {
            pruefen { bestaetigt -> " (Zustand unlesbar, vorläufig, nach $ms ms$bestaetigt)" }
        }
    }

    /**
     * Die endgültige Entscheidung ([Kioskanheftung]): anheften, halten, schließen oder offen lassen. **W-B2 (1.1.10):**
     * `ANGEHEFTET` steht erst im Log, wenn Android den Lock Task meldet ([pruefen]).
     */
    private fun umsetzen(stand: Kioskstand?, ms: Long) {
        val a = anheftung.fortsetzen(stand?.aktiv)
        if (a == Anheftung.ANGEHEFTET) {
            pruefen { bestaetigt -> anheftZusatz(a, stand, ms, bestaetigt) }
        } else {
            Log.i(TAG, "Kiosk-Bildschirm: $a${anheftZusatz(a, stand, ms)}")
        }
        val dienste = (application as VigilApplication).dienste
        when (a) {
            // T-B1: erst wenn der Lock Task gelöst ist (Android schließt eine gesperrte Wurzel ohnehin nicht);
            // U-B1: und der Alias aus ist (ein verwaister Alias wird dabei aufgeräumt, K-03).
            Anheftung.BEENDEN -> schliessenNachLoesen {}
            Anheftung.UNLESBAR -> dienste.strang.einreihen { dienste.kiosk.zustandUnlesbar() }
            else -> Unit
        }
    }

    /**
     * T-B1: schließen erst bei `LOCK_TASK_MODE_NONE` ([Kioskschluss]); U-B1 (1.1.8): und erst, wenn der
     * Startbildschirm-Alias aus ist (sonst startete Android die Fläche sofort neu); [nachher] läuft unmittelbar vor
     * `finish()`. Steht der Alias noch, wird er einmal aufgeräumt (K-03, nur bei Kiosk aus). Bleibt der Lock Task
     * gesperrt bzw. der Alias aktiv, bleibt die Fläche offen und es gibt einen Ausfall (das nächste `onResume` versucht
     * es erneut).
     */
    private fun schliessenNachLoesen(nachher: () -> Unit) {
        if (schluss?.laeuft == true || isFinishing || isDestroyed) return
        // W-B1 (1.1.10): ab hier heftet niemand mehr an – die Kiosk-Wache endet (T-B1: erst lösen, dann schließen).
        loesen = true
        Kioskwache.aus(Wachregel.BEENDEN)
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
                Log.w(TAG, "Kiosk-Bildschirm: nicht geschlossen ($grund) – Fläche bleibt offen")
                dienste.strang.einreihen { dienste.kiosk.schlussGescheitert(grund) }
            },
            startbildschirm = { LockTask.startbildschirmAn(this) },
            aufraeumen = { startbildschirmAufraeumen(dienste) },
        ).also { it.beginnen() }
    }

    /**
     * **W-B2 (Emulator-Feature-Test 10, 1.1.10):** nach `startLockTask()` (ein Einweg-Aufruf) nachfragen, bis Android
     * den Lock Task meldet ([Anheftpruefung]); erst dann `ANGEHEFTET` mit [zusatz] (er bekommt „, LOCKED nach … ms“).
     * Meldet Android ihn nicht (abgelehnt: die Aufgabe war schon nicht mehr vorn), steht „Anheften abgelehnt“ im Log
     * und die Kiosk-Wache versucht es erneut. Eine laufende Prüfung wird nicht verdoppelt.
     */
    private fun pruefen(zusatz: (bestaetigt: String) -> String) {
        if (pruefung != null) return
        pruefung = Anheftpruefung(
            gesperrt = ::gesperrt,
            spaeter = { ms, f -> pruefFaden.postDelayed(f, ms) },
        ) { ok, nachMs ->
            pruefung = null
            if (ok) {
                Log.i(TAG, "Kiosk-Bildschirm: ANGEHEFTET${zusatz(", ${sperrname()} nach $nachMs ms")}")
            } else {
                val weiter = !loesen && !isFinishing
                Log.w(
                    TAG,
                    "Kiosk-Bildschirm: Anheften abgelehnt (Lock Task NONE $nachMs ms nach startLockTask, Fläche " +
                        "${if (vorn) "vorn" else "nicht vorn"}) – " +
                        if (weiter) "die Kiosk-Wache versucht es erneut" else "Beenden läuft, kein neuer Versuch",
                )
                if (weiter) Kioskwache.an(this, "Anheften abgelehnt")
            }
        }.also { it.beginnen() }
    }

    /**
     * V-B1 (1.1.9): der Zusatz der Logzeile – beim Anheften Zeit seit `onResume`, Strenge und die gesetzten Merkmale
     * (`LockTask.merkmaleGesetzt`) neben dem Soll der Strenge; weichen sie ab, setzt der Kioskpfad sie beim
     * Betriebsstart nach. Ohne Freigabeliste ein Hinweis auf denselben Weg. **W-B1/W-B2 (1.1.10):** beim Anheften
     * dazu [bestaetigt] (der von Android gemeldete Zustand, [pruefen]); `SCHON` nennt Zustand, Zeit, Strenge und
     * Merkmale ebenso – nach einem Neustart hat Android die Fläche meist schon beim Start gesperrt.
     */
    private fun anheftZusatz(a: Anheftung, stand: Kioskstand?, ms: Long, bestaetigt: String = ""): String = when (a) {
        Anheftung.ANGEHEFTET -> " (nach $ms ms, ${merkmaleText(stand)}$bestaetigt)"
        Anheftung.SCHON -> " (${sperrname()}, nach $ms ms, ${merkmaleText(stand)})"
        Anheftung.NICHT_ERLAUBT -> " (Freigabeliste fehlt – der Kioskpfad setzt sie beim Betriebsstart)"
        else -> ""
    }

    /** Strenge und gesetzte Merkmale neben dem Soll (V-B1, 1.1.9). */
    private fun merkmaleText(stand: Kioskstand?): String {
        val ist = LockTask.merkmaleGesetzt(this)
        val soll = stand?.let { LockTask.merkmale(it.strenge) }
        val abweichung = if (soll == null || soll == ist) "" else ", Soll $soll – der Kioskpfad setzt sie nach"
        return "${stand?.strenge?.name ?: "Zustand unlesbar"}, Merkmale ${ist ?: "unlesbar"}$abweichung"
    }

    /**
     * **W-B1 (1.1.10), auf Bitte der Kiosk-Wache (Hauptfaden):** vorn, kein Lock Task, nichts offen ⇒ den Zustand neu
     * lesen und entscheiden, wie in `onResume` – nie während eines Schlusses oder Lösens.
     */
    private fun nachAnheften() {
        val vornJetzt = !isFinishing && !isDestroyed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val offen = entscheidungOffen || pruefung != null || schluss?.laeuft == true || loesen
        if (vornJetzt && !offen && gesperrt() == false) zustandLesen()
    }

    /** Der Lock-Task-Zustand fürs Log (`LOCKED`, `PINNED`, `NONE`, `unlesbar`). */
    private fun sperrname(): String = when (
        runCatching { getSystemService(ActivityManager::class.java).lockTaskModeState }.getOrNull()
    ) {
        ActivityManager.LOCK_TASK_MODE_LOCKED -> "LOCKED"
        ActivityManager.LOCK_TASK_MODE_PINNED -> "PINNED"
        ActivityManager.LOCK_TASK_MODE_NONE -> "NONE"
        else -> "unlesbar"
    }

    /**
     * T-B1: `stopLockTask()` nur, solange Android einen Lock Task meldet (Hauptfaden). W-B1 (1.1.10): die Kiosk-Wache
     * endet vorher – sie darf den eben gelösten Lock Task nie wieder anheften.
     */
    private fun sperreAufheben() {
        loesen = true
        Kioskwache.aus(Wachregel.BEENDEN)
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

    /**
     * Notruf-Weg, nie blockiert, keine PIN. **U-B2 (1.1.8):** zuerst die Notruf-Wahl des Systems mit 112
     * ([notrufIntents]; ihr Paket steht in der Freigabeliste, `:geraet/LockTask.notrufPaket`), erst ohne sie die
     * System-Telefon-App bzw. die Standard-Wahl (bis 1.1.7 der einzige Weg – im Lock Task von Android abgefangen,
     * „Phone is not available right now“). Startet nichts, sagt ein Hinweis: Notruf über den Sperrbildschirm.
     * **W-B1 (1.1.10):** bis die Fläche wieder vorn ist, geht die Notruf-Wahl vor – nichts in Vigil zeigt die Fläche
     * ([zeigen]: Vorlauf, Betriebsstart, Reaktion, Austritt, Kiosk-Wache), sie wird nie verdrängt.
     */
    private fun notruf() {
        notrufOffen = true
        notrufPausiert = false
        val gestartet = notrufIntents(this).any { i ->
            runCatching { startActivity(i) }.onFailure { Log.w(TAG, "Notruf: ${it.javaClass.simpleName}") }.isSuccess
        }
        if (!gestartet) {
            notrufOffen = false
            Toast.makeText(this, R.string.kiosk_notruf_sperrbildschirm, Toast.LENGTH_LONG).show()
        }
    }

    private fun imLockTask(): Boolean = gesperrt() ?: false

    /** `true` gesperrt oder angeheftet, `false` frei, `null` unlesbar (für den Schluss nie „frei“). */
    private fun gesperrt(): Boolean? = runCatching {
        getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }.getOrNull()

    companion object {
        private const val TAG = "Vigil"
        private const val NOTRUF = "tel:112"

        /**
         * T-B1: die lebende Kiosk-Fläche dieses Prozesses (singleTask: höchstens eine; U-B1: als Startbildschirm ist es
         * dieselbe Instanz).
         */
        @Volatile
        private var flaeche: WeakReference<KioskActivity>? = null

        /** W-B1 (1.1.10): Zahl der `onResume` der Fläche in diesem Prozess (für die Kiosk-Wache, jeder Faden). */
        @Volatile
        var fortsetzungen: Int = 0
            private set

        /** W-B1 (1.1.10): Zahl der neuen Instanzen (`onCreate`) in diesem Prozess – wie die Bremse sie zählt. */
        @Volatile
        var instanzen: Int = 0
            private set

        private fun lebende(): KioskActivity? = flaeche?.get()?.takeUnless { it.isDestroyed }

        /**
         * T-B1, vom Strang (`:geraet/LockTask.sperreLoesen`): die lebende Fläche ruft auf ihrem Hauptfaden
         * `stopLockTask()`. `false` = keine Fläche (dann bleibt dem Pfad der Notausgang Freigabeliste). Blockiert nie.
         * W-B1 (1.1.10): die Kiosk-Wache sieht das Lösen sofort (nicht erst auf dem Hauptfaden).
         */
        fun flaecheLoesen(): Boolean {
            val a = lebende() ?: return false
            a.loesen = true
            a.runOnUiThread { a.sperreAufheben() }
            return true
        }

        /**
         * **W-B1 (1.1.10):** wo die Fläche steht, ob sie gerade löst (PIN-Ausgang, Notausgang, Kiosk aus) und ob die
         * aus ihr geöffnete Notruf-Wahl noch offen ist – für die Kiosk-Wache und [zeigen] (jeder Faden, nur lesend).
         */
        fun stand(): Flaechenstand {
            val a = lebende()
            val lage = when {
                a == null || a.isFinishing -> Flaechenlage.KEINE
                a.vorn -> Flaechenlage.VORN
                else -> Flaechenlage.HINTEN
            }
            return Flaechenstand(lage, loest = a?.loesen == true, notruf = a?.notrufOffen == true)
        }

        /**
         * **W-B1 (1.1.10), von der Kiosk-Wache:** die lebende Fläche liest auf ihrem Hauptfaden neu und heftet an,
         * falls sie vorn ist und kein Lock Task gilt (sonst nichts). `false` = keine Fläche.
         */
        fun flaecheAnheften(): Boolean {
            val a = lebende() ?: return false
            a.runOnUiThread { a.nachAnheften() }
            return true
        }

        /**
         * T-B1: nach einem Lösen ohne Oberfläche (Kiosk-Boot, Absturzschleife) die lebende Fläche schließen lassen –
         * erst bei „frei“ ([Kioskschluss]). Ohne Fläche nichts. Von jedem Faden.
         */
        fun flaecheSchliessen(): Boolean {
            val a = lebende() ?: return false
            a.runOnUiThread { a.schliessenNachLoesen {} }
            return true
        }

        /**
         * Start aus dem Prozess **ohne** aktiven Startbildschirm-Alias (Kiosk aus, oder der Alias ließ sich nicht
         * setzen): eigener Task, ganz nach vorn. Mit Alias nimmt [zeigenIntent] den Startbildschirm-Intent.
         */
        fun intent(context: Context): Intent = Intent(context, KioskActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /**
         * **U-B1 (1.1.8):** der Startbildschirm-Intent der Kiosk-Fläche – `ACTION_MAIN` + nur `CATEGORY_HOME`, **ohne**
         * Komponente, aber auf das eigene Paket beschränkt (löst nur den Alias auf, nie den Launcher). Ohne Komponente
         * führt Android die Activity als Startbildschirm (Aufgabe `type=home`, AOSP `ActivityRecord.setActivityType`
         * [Wissen]): dieselbe Aufgabe, in die auch „Home“ führt – die Fläche ist so genau **eine** Activity, und
         * „Home“ trifft sie mit `onNewIntent`. Mit Komponente wäre sie eine gewöhnliche Aufgabe und „Home“ legte eine
         * zweite an (1.1.6) – die dann beim Beenden abgeräumt würde (T-B1).
         */
        fun startbildschirmIntent(context: Context): Intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setPackage(context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /**
         * U-B1: der Intent, mit dem Vigil die Kiosk-Fläche zeigt (Pfad, Reaktion, Kachel, Boot, Austritt): bei aktivem
         * Startbildschirm-Alias [startbildschirmIntent], sonst [intent].
         */
        fun zeigenIntent(context: Context): Intent =
            if (LockTask.startbildschirmAn(context) == true) startbildschirmIntent(context) else intent(context)

        /**
         * U-B1: die Kiosk-Fläche zeigen ([zeigenIntent]); findet Android den Alias nicht (eben zurückgenommen), die
         * Fläche direkt ([intent]) – sie liest dann „aus“ und schließt sich. **W-B1 (1.1.10):** ist die Notruf-Wahl aus
         * der Fläche offen, wird nichts gezeigt (`false`) – der Notruf wird nie verdrängt; zurück in die Fläche führt
         * Zurück bzw. Home.
         */
        fun zeigen(context: Context): Boolean {
            if (stand().notruf) {
                Log.i(TAG, "Kiosk-Bildschirm: nicht gezeigt – die Notruf-Wahl ist offen und geht vor")
                return false
            }
            val i = zeigenIntent(context)
            try {
                context.startActivity(i)
            } catch (e: ActivityNotFoundException) {
                if (i.component != null) throw e
                Log.w(TAG, "Kiosk-Bildschirm: Startbildschirm-Alias nicht auffindbar – Fläche direkt")
                context.startActivity(intent(context))
            }
            return true
        }

        /**
         * **U-B2 (1.1.8):** die Notruf-Wege des Knopfs in dieser Reihenfolge – die Notruf-Wahl des Systems mit 112
         * (`LockTask.notrufWahl`; im Kiosk freigegeben), dann die System-Telefon-App mit 112, dann die Standard-Wahl
         * (beide im Lock Task gesperrt, außerhalb des Kiosks aber der gewohnte Weg). Jeder in einem eigenen Task.
         */
        fun notrufIntents(context: Context): List<Intent> {
            val wahl = Intent(Intent.ACTION_DIAL, Uri.parse(NOTRUF)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val system = runCatching { context.getSystemService(TelecomManager::class.java)?.systemDialerPackage }
                .getOrNull()
            return listOfNotNull(
                LockTask.notrufWahl(context, NOTRUF_NUMMER)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                system?.let { Intent(wahl).setPackage(it) },
                wahl,
            )
        }

        private const val NOTRUF_NUMMER = "112"
    }
}

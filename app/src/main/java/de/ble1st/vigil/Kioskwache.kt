package de.ble1st.vigil

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import android.telecom.TelecomManager
import android.util.Log
import de.ble1st.vigil.geraet.LockTask
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** **W-B1 (Emulator-Feature-Test 10, 1.1.10):** wo die Kiosk-Fläche gerade steht – für die [Anheftwache]. */
enum class Flaechenlage {
    /** Keine lebende Instanz in diesem Prozess. */
    KEINE,

    /** Sie lebt, ist aber nicht vorn (pausiert, etwa weil eine andere Activity gestartet wurde). */
    HINTEN,

    /** Sie ist vorn (`onResume` bis `onPause`). */
    VORN,
}

/**
 * **W-B1 (1.1.10):** die lebende Kiosk-Fläche aus Sicht der Wache – [lage], ob sie den Lock Task gerade löst bzw. sich
 * schließt ([loest]) und ob die aus ihr geöffnete Notruf-Wahl noch offen ist ([notruf]).
 */
data class Flaechenstand(val lage: Flaechenlage, val loest: Boolean, val notruf: Boolean)

/**
 * **W-B1 (1.1.10):** was die [Anheftwache] je Takt sieht, ohne Android-Typen. `null` = nicht lesbar.
 *
 * @param gesperrt Lock Task `LOCKED`/`PINNED` (`true`), `NONE` (`false`).
 * @param aktiv der Kiosk laut `zustand/kiosk.json` (nur gelesen, wie der Vorlauf).
 * @param erlaubt Android erlaubt Vigil das Anheften (`isLockTaskPermitted`, die Freigabeliste steht).
 * @param fortsetzungen Zahl der `onResume` der Fläche in diesem Prozess (kam sie nach dem letzten Zeigen nach vorn?).
 * @param instanzen Zahl der neuen Instanzen (`onCreate`) der Fläche in diesem Prozess – die Bremse zählt dieselben.
 * @param beenden die Fläche löst gerade den Lock Task bzw. schließt sich (PIN-Ausgang, Notausgang, Kiosk aus).
 * @param notruf die Notruf-Wahl ist aus der Fläche geöffnet (sie geht vor, U-B2).
 * @param sperrbildschirm der Sperrbildschirm liegt davor (seine Notruf-Taste geht vor).
 * @param anruf ein Anruf läuft (oder ist nicht feststellbar) – sein Bildschirm wird nie verdrängt.
 */
data class Wachlage(
    val gesperrt: Boolean?,
    val aktiv: Boolean?,
    val erlaubt: Boolean,
    val flaeche: Flaechenlage,
    val fortsetzungen: Int = 0,
    val instanzen: Int = 0,
    val beenden: Boolean = false,
    val notruf: Boolean = false,
    val sperrbildschirm: Boolean = false,
    val anruf: Boolean = false,
)

/** **W-B1 (1.1.10):** der nächste Schritt der [Anheftwache]. */
sealed interface Wachschritt {
    /** Die Wache endet ([grund] steht im Log). */
    data class Ende(val grund: String) : Wachschritt

    /** In diesem Takt nichts tun ([grund] steht einmal im Log). */
    data class Warten(val grund: String) : Wachschritt

    /** Die Fläche erneut zeigen (Startbildschirm-Intent; eine lebende Instanz bekommt ihn mit `onNewIntent`). */
    data object Zeigen : Wachschritt

    /** Die Fläche ist vorn, aber nicht gesperrt: sie soll ihren Zustand neu lesen und anheften. */
    data object Anheften : Wachschritt
}

/**
 * **W-B1 (Emulator-Feature-Test 10, 1.1.10): die Regel der Kiosk-Wache** – reine Logik, prüfbar ohne Android. Die Wache
 * läuft nur, solange der Kiosk aktiv ist und der Lock Task noch `NONE` meldet, und höchstens [Anheftwache.FRIST_MS]
 * lang. Sie endet sofort bei „gesperrt“, „Kiosk aus“ und sobald die Fläche den Lock Task löst (PIN-Ausgang, Notausgang
 * – T-B1: Beenden erst nach gelöstem Lock Task, und dann heftet niemand mehr an). Sie wartet, solange die Notruf-Wahl
 * offen ist, ein Anruf läuft oder der Sperrbildschirm davor liegt (der Notruf wird **nie** verdrängt), und solange die
 * Freigabeliste fehlt (sonst wäre es nur das normale Bildschirm-Anheften). Erst dann: ist die Fläche vorn, liest sie
 * neu und heftet an; sonst wird sie erneut gezeigt – eine lebende Instanz bekommt den Intent (`onNewIntent`, keine neue
 * Activity, die Bremse zählt nicht), eine neue Instanz höchstens [Anheftwache.NEU_HOECHSTENS]-mal je Wache (weit unter
 * der Startschleifen-Grenze 10 in 10 s).
 */
object Wachregel {
    const val BEENDEN: String = "Beenden läuft"
    const val GESPERRT: String = "gesperrt"
    const val KIOSK_AUS: String = "Kiosk aus"
    const val UNLESBAR: String = "Zustand unlesbar, Lock Task nicht freigegeben"
    const val FRIST: String = "Frist abgelaufen, Lock Task NONE"
    const val FREIGABE: String = "Freigabeliste fehlt"
    const val NOTRUF: String = "Notruf-Wahl offen"
    const val ANRUF: String = "Anruf"
    const val SPERRBILDSCHIRM: String = "Sperrbildschirm"
    const val KOMMT: String = "Kiosk-Bildschirm kommt"
    const val KEINE_FLAECHE: String = "keine Fläche, Startgrenze der Wache erreicht"

    /**
     * Der Schritt für die Lage [l], [seitMs] nach dem Beginn der Wache; [neu] = seit ihrem Beginn neu entstandene
     * Instanzen (`onCreate`; ein Zeigen, das Android noch nicht ausgeführt hat, zählt nicht – es trifft denselben
     * Eintrag), [zeigenWartet] = eben gezeigt, die Fläche kam noch nicht nach vorn (nicht gleich noch einmal).
     */
    fun schritt(l: Wachlage, seitMs: Long, neu: Int, zeigenWartet: Boolean): Wachschritt =
        ende(l, seitMs)?.let { Wachschritt.Ende(it) }
            ?: warten(l)?.let { Wachschritt.Warten(it) }
            ?: when {
                l.flaeche == Flaechenlage.VORN -> Wachschritt.Anheften
                zeigenWartet -> Wachschritt.Warten(KOMMT)
                l.flaeche == Flaechenlage.KEINE && neu >= Anheftwache.NEU_HOECHSTENS ->
                    Wachschritt.Warten(KEINE_FLAECHE)
                else -> Wachschritt.Zeigen
            }

    private fun ende(l: Wachlage, seitMs: Long): String? = when {
        l.beenden -> BEENDEN
        l.gesperrt == true -> GESPERRT
        l.aktiv == false -> KIOSK_AUS
        // K-02 wie der Vorlauf: unlesbar zählt nur, wenn die Freigabeliste steht (der Kiosk wurde eingerichtet).
        l.aktiv == null && !l.erlaubt -> UNLESBAR
        seitMs >= Anheftwache.FRIST_MS -> FRIST
        else -> null
    }

    private fun warten(l: Wachlage): String? = when {
        !l.erlaubt -> FREIGABE
        l.notruf -> NOTRUF
        l.anruf -> ANRUF
        l.sperrbildschirm -> SPERRBILDSCHIRM
        else -> null
    }
}

/**
 * **W-B1 (Emulator-Feature-Test 10, 1.1.10): die Kiosk-Wache** – bis der Lock Task gilt, alle [TAKT_MS] ein Blick
 * ([Wachregel]), höchstens [FRIST_MS] lang. Bis 1.1.9 zeigte der Vorlauf die Fläche genau einmal, und sie heftete nur
 * an, solange sie noch vorn war; startete in den ersten Sekunden eine andere Activity (am Emulator die Einstellungen),
 * wurde die Fläche pausiert, bevor sie angeheftet hatte, und niemand holte sie vor dem Betriebsstart (12…22 s nach dem
 * Entsperren) zurück. Seit 1.1.10 sperrt Android die Fläche schon beim Start
 * (`android:lockTaskMode="if_whitelisted"`, siehe `KioskActivity`); die Wache ist der begrenzte Rückhalt dahinter – für
 * eine lebende Fläche ohne Lock Task (etwa nach einem abgelehnten Anheften, W-B2, oder einem Austritt ohne Nachweis)
 * und für einen Start der Fläche, der von einer anderen Activity überholt wurde, bevor Android ihn ausführte.
 *
 * Eine laufende Wache wird durch [an] nicht verlängert (nur das Ende lässt eine neue zu) – so kann sie sich nicht
 * selbst am Leben halten. Alles läuft auf einem Faden (dem des Aufrufers, [spaeter] reiht dort ein).
 */
class Anheftwache(
    private val uhr: () -> Long,
    private val lage: () -> Wachlage,
    private val zeigen: () -> Unit,
    private val anheften: () -> Unit,
    private val spaeter: (Long, () -> Unit) -> Unit,
    private val melden: (String) -> Unit,
) {
    private class Lauf(val beginn: Long, ebenGezeigt: Boolean) {
        var gezeigt = 0
        var instanzenAmBeginn = -1
        var angestossen = 0
        var zuletztGezeigt = if (ebenGezeigt) beginn else 0L
        var fortsetzungenBeimZeigen = if (ebenGezeigt) AUS_ERSTER_LAGE else -1
        var wartet: String? = null
    }

    private var lauf: Lauf? = null

    /** Läuft gerade eine Wache? */
    val laeuft: Boolean get() = lauf != null

    /**
     * Eine Wache beginnen ([anlass] fürs Log); `false` = es läuft schon eine (sie wird nicht verlängert). [ebenGezeigt]
     * = der Aufrufer hat die Fläche gerade gezeigt bzw. sie entsteht eben (Vorlauf, `onCreate`, Austritt): dann erst
     * nach [ZEIGEN_ABSTAND_MS] erneut zeigen, falls sie bis dahin nicht nach vorn kam.
     */
    fun an(anlass: String, ebenGezeigt: Boolean = false): Boolean {
        if (lauf != null) return false
        val l = Lauf(uhr(), ebenGezeigt)
        lauf = l
        melden("an ($anlass), höchstens ${FRIST_MS / SEKUNDE_MS} s, alle $TAKT_MS ms")
        takt(l)
        return true
    }

    /** Die laufende Wache beenden (etwa beim Beenden des Kiosks); ohne Wache nichts. */
    fun aus(grund: String) {
        lauf?.let { ende(it, grund) }
    }

    private fun takt(l: Lauf) {
        if (lauf !== l) return
        val jetzt = uhr()
        val lage = runCatching(lage).getOrDefault(UNBEKANNT)
        if (l.instanzenAmBeginn < 0) l.instanzenAmBeginn = lage.instanzen
        if (l.fortsetzungenBeimZeigen == AUS_ERSTER_LAGE) l.fortsetzungenBeimZeigen = lage.fortsetzungen
        val zeigenWartet = l.fortsetzungenBeimZeigen == lage.fortsetzungen &&
            jetzt - l.zuletztGezeigt < ZEIGEN_ABSTAND_MS
        val neu = lage.instanzen - l.instanzenAmBeginn
        when (val s = Wachregel.schritt(lage, jetzt - l.beginn, neu, zeigenWartet)) {
            is Wachschritt.Ende -> {
                ende(l, s.grund)
                return
            }
            is Wachschritt.Warten -> if (l.wartet != s.grund) {
                l.wartet = s.grund
                // „kommt“ ist der gewöhnliche Weg nach einem Zeigen – keine eigene Zeile.
                if (s.grund != Wachregel.KOMMT) melden("wartet (${s.grund})")
            }
            Wachschritt.Anheften -> {
                l.wartet = null
                l.angestossen++
                runCatching(anheften)
            }
            Wachschritt.Zeigen -> {
                l.wartet = null
                l.gezeigt++
                l.zuletztGezeigt = jetzt
                l.fortsetzungenBeimZeigen = lage.fortsetzungen
                melden("Kiosk-Bildschirm nicht vorn, Lock Task NONE – erneut gezeigt (${l.gezeigt}.)")
                runCatching(zeigen)
            }
        }
        spaeter(TAKT_MS) { takt(l) }
    }

    private fun ende(l: Lauf, grund: String) {
        lauf = null
        melden(
            "aus ($grund, nach ${uhr() - l.beginn} ms; ${l.gezeigt} × gezeigt, ${l.angestossen} × Anheften angestoßen)",
        )
    }

    companion object {
        /** Abstand der Blicke (≥ 500 ms: so zählt Android nie einen „rapid activity launch“). */
        const val TAKT_MS: Long = 500L

        /** Höchstdauer einer Wache. */
        const val FRIST_MS: Long = 20_000L

        /** Nach einem Zeigen frühestens so spät noch einmal, solange die Fläche nicht nach vorn kam. */
        const val ZEIGEN_ABSTAND_MS: Long = 1_000L

        /** Ohne lebende Fläche zeigt sie nur, bis so viele neue Instanzen entstanden sind (Bremse: 10 in 10 s). */
        const val NEU_HOECHSTENS: Int = 2

        private const val SEKUNDE_MS = 1_000L
        private const val AUS_ERSTER_LAGE = -2
        private val UNBEKANNT = Wachlage(gesperrt = null, aktiv = null, erlaubt = false, flaeche = Flaechenlage.KEINE)
    }
}

/**
 * **W-B2 (Emulator-Feature-Test 10, 1.1.10): nach dem Anheften prüfen, ob Android den Lock Task meldet.** Das Anheften
 * ist ein Einweg-Aufruf an das System; lehnt Android ihn ab („Invalid task, not in foreground“, die Aufgabe war schon
 * nicht mehr vorn), erfährt die Fläche davon nichts – in 1.1.9 stand trotzdem `ANGEHEFTET` im Log, und niemand
 * versuchte es erneut. Jetzt fragt sie alle [TAKT_MS] nach ([gesperrt]), höchstens [SCHRITTE]-mal, und meldet
 * [ergebnis]: `true` sobald gesperrt, sonst `false` (der Aufrufer versucht es über die Kiosk-Wache erneut).
 */
class Anheftpruefung(
    private val gesperrt: () -> Boolean?,
    private val spaeter: (Long, () -> Unit) -> Unit,
    private val ergebnis: (gesperrt: Boolean, nachMs: Long) -> Unit,
) {
    fun beginnen() = schritt(0)

    private fun schritt(n: Int) {
        when {
            runCatching(gesperrt).getOrNull() == true -> ergebnis(true, n * TAKT_MS)
            n >= SCHRITTE -> ergebnis(false, n * TAKT_MS)
            else -> spaeter(TAKT_MS) { schritt(n + 1) }
        }
    }

    companion object {
        /** Abstand der Nachfragen. */
        const val TAKT_MS: Long = 100L

        /** Höchstens so viele Nachfragen (≈ 1 s), dann gilt das Anheften als abgelehnt. */
        const val SCHRITTE: Int = 10
    }
}

/**
 * **W-B1 (Emulator-Feature-Test 10, 1.1.10): die Kiosk-Wache des Prozesses** – ein eigener Hintergrundfaden ([NAME]),
 * **nicht** der Strang (dort steht nach einem Neustart die Start-Arbeit) und **nicht** der Hauptfaden (der erste Frame
 * der Fläche hält ihn am Emulator 2…9 s auf). Sie liest nur (Lock-Task-Zustand, `zustand/kiosk.json` über
 * [Kiosklesefaden.lesen], Freigabeliste, Sperrbildschirm, Anrufstatus, die Lage der Fläche) und zeigt die Fläche bzw.
 * bittet sie anzuheften (`KioskActivity.flaecheAnheften` – angeheftet wird nur dort, auf deren Hauptfaden). Kein
 * Schreiben, keine DPM-Wirkung, kein Recht über das vorhandene hinaus (`READ_PHONE_STATE` gewährt sich Vigil seit
 * F-Rufumleitung selbst; fehlt es, gilt „Anruf möglich“ und die Wache zeigt nichts).
 *
 * Angestoßen beim Prozessstart (Vorlauf, Kiosk aktiv), wenn eine Fläche entsteht, wenn sie ohne Lock Task pausiert
 * wird, nach einem abgelehnten Anheften (W-B2) und nach einem Austritt ohne Nachweis. Beendet, sobald der Lock Task
 * gilt, der Kiosk aus ist, die Fläche ihn löst – oder nach [Anheftwache.FRIST_MS].
 */
object Kioskwache {
    private const val TAG = "Vigil"

    /** Name des Fadens (Log, Tests). */
    const val NAME: String = "vigil-kiosk-wache"

    private val faden: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, NAME).apply { isDaemon = true } }
    }

    /** Nur auf dem Wachfaden. */
    private var app: Context? = null
    private var wache: Anheftwache? = null

    /**
     * Eine Wache beginnen (von jedem Faden; läuft schon eine, bleibt es bei ihr). [ebenGezeigt] wie
     * [Anheftwache.an].
     */
    fun an(context: Context, anlass: String, ebenGezeigt: Boolean = false) {
        val a = context.applicationContext
        ausfuehren { fuer(a).an(anlass, ebenGezeigt) }
    }

    /** Die laufende Wache beenden (von jedem Faden). */
    fun aus(grund: String) = ausfuehren { wache?.aus(grund) }

    /** [aufgabe] auf dem Wachfaden einreihen (Tests: alles davor ist danach erledigt). */
    fun einreihen(aufgabe: () -> Unit) = ausfuehren(aufgabe)

    private fun ausfuehren(aufgabe: () -> Unit) {
        runCatching {
            faden.execute { runCatching(aufgabe).onFailure { Log.w(TAG, "Kiosk-Wache: ${it.javaClass.simpleName}") } }
        }
    }

    /** Die Wache dieses Prozesses (eine neue Application – Robolectric je Test – beginnt ohne die alte). */
    private fun fuer(a: Context): Anheftwache {
        wache?.takeIf { app === a }?.let { return it }
        wache?.aus("neuer Prozess")
        app = a
        return Anheftwache(
            uhr = SystemClock::elapsedRealtime,
            lage = { lage(a) },
            zeigen = { KioskActivity.zeigen(a) },
            anheften = { KioskActivity.flaecheAnheften() },
            spaeter = { ms, f -> faden.schedule({ runCatching(f) }, ms, TimeUnit.MILLISECONDS) },
            melden = { Log.i(TAG, "Kiosk-Wache: $it") },
        ).also { wache = it }
    }

    /** Die Lage, nur lesend (Wachfaden). */
    fun lage(a: Context): Wachlage {
        val f = KioskActivity.stand()
        return Wachlage(
            gesperrt = runCatching {
                a.getSystemService(ActivityManager::class.java).lockTaskModeState !=
                    ActivityManager.LOCK_TASK_MODE_NONE
            }.getOrNull(),
            aktiv = Kiosklesefaden.lesen(a)?.aktiv,
            erlaubt = LockTask.erlaubt(a),
            flaeche = f.lage,
            fortsetzungen = KioskActivity.fortsetzungen,
            instanzen = KioskActivity.instanzen,
            beenden = f.loest,
            notruf = f.notruf,
            sperrbildschirm = runCatching {
                a.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            }.getOrDefault(false),
            anruf = anruf(a),
        )
    }

    /** `TelecomManager.isInCall`; nicht feststellbar (Recht fehlt) ⇒ `true`: nie einen Anrufbildschirm verdrängen. */
    @SuppressLint("MissingPermission") // READ_PHONE_STATE gewährt sich Vigil als Device Owner selbst (F-Rufumleitung)
    private fun anruf(a: Context): Boolean = runCatching {
        a.getSystemService(TelecomManager::class.java)?.isInCall == true
    }.getOrDefault(true)
}

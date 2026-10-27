package de.ble1st.vigil

import de.ble1st.vigil.kern.automatik.Kioskstand
import de.ble1st.vigil.kern.automatik.Startschleife
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.PriorityQueue
import kotlin.random.Random

/**
 * **W-B1/W-B2 (Emulator-Feature-Test 10, 1.1.10) als Modell – Android als Test-Doppel, Vigil mit den echten Klassen.**
 * Lehre aus 1.1.7 und 1.1.9: das Modell von 1.1.9 (`FeatureTestNeunModellTest`) kannte nur „eine andere Activity lag
 * beim Entsperren vorn“, nicht „eine andere Activity wird gestartet, während die Fläche schon steht, aber noch nicht
 * angeheftet hat“ – es war grün, der Emulator nicht. Dieses Modell bildet nach, was Android tut (AOSP
 * android15-release, Logcat Feature-Test 10, `emutest18/lc/v-2.log`, `v-3.log`, `v-5.log`, `v-12.log`):
 * * **Entsperren in zwei Stufen** (`UserController`): `RUNNING_UNLOCKING` – CE-Speicher offen, Android bindet den
 *   Prozessanker („unlock-user“), `isUserUnlocked()` noch `false` –, dann `RUNNING_UNLOCKED` und später
 *   `ACTION_USER_UNLOCKED` an den Empfänger der Application. `FallbackHome` endet kurz danach; lag sie oben, startet
 *   Android den Startbildschirm (die Fläche).
 * * **Ein Start, der eine Aufgabe nach vorn holt, wartet**, bis die bisher obere Activity pausiert ist (50…600 ms);
 * erst dann startet Android die Activity (`realStartActivityLocked`) bzw. setzt sie fort. Ein Fremdstart in dieser Zeit
 * überholt ihn. Bei einer **lebenden** Fläche kommt ein Start als `onNewIntent` (keine neue Instanz); ein Fremdstart
 * pausiert sie (`onPause` kommt auf dem Hauptfaden, oft später).
 * * **`startLockTask()` ist ein Einweg-Aufruf**; Android prüft erst beim Eintreffen, ob die Aufgabe oben ist, sonst
 * „Invalid task, not in foreground“ – die App erfährt nichts. `mLockTaskModeState` folgt über einen Handler (0…30 ms),
 * die Sperre selbst (`mLockTaskModeTasks`) gilt sofort: ein Fremdstart danach wird abgefangen (STANDARD
 * `BlockedAppActivity`, das Messskript drückt Zurück; STRENG `result code=101`).
 * * **Sperre beim Start** (`android:lockTaskMode="if_whitelisted"`, nur in den Ständen mit [Stand.startsperre]): steht
 *   Vigil in der Freigabeliste, sperrt Android die Aufgabe in `realStartActivityLocked` selbst, vor `onCreate`.
 * * **Der erste Frame** einer neuen Fläche hält den Hauptfaden 0,1…9 s auf; alles, was danach auf den Hauptfaden kommt
 *   (die Entscheidung nach dem Lesen, `onPause`), wartet.
 * * **Prozess-Tod**: die Aufgabe der Fläche geht mit dem Prozess, Android räumt dabei alle gesperrten Aufgaben ab
 *   (`LockTaskController.clearLockedTask`, auch eine offene Notruf-Wahl), bindet den Anker neu (neuer Prozess), und ein
 *   leerer Startbildschirm wird neu gestartet. Die Bremse zählt neue Instanzen ([Startschleife]).
 *
 * Geprüft werden die echten [Kiosklesung], [Kioskanheftung], [Anheftpruefung], [Anheftwache]/[Wachregel] und
 * [Startschleife]; die Verdrahtung der Fläche (`KioskActivity`) ist nachgebildet und unter Robolectric geprüft
 * (`FeatureTestZehnFlaecheTest`). Eigenschaften (Kiosk aktiv, Freigabeliste steht):
 * 1. nie „Fläche erschienen, Lock Task NONE“ länger als [FRIST_MS] (ausgenommen: offene Notruf-Wahl, Beenden);
 * 2. nach dem Entsperren bzw. Prozessstart: ohne Fremdstart nie länger als [FRIST_VORN_MS] ohne Lock Task; mit
 *    Fremdstart gilt der Lock Task spätestens [FRIST_MS] nach dem letzten Fremdstart;
 * 3. nach dem ersten `LOCKED` nie die Einstellungen vorn;
 * 4. nie 10 neue Instanzen in 10 s (die Bremse löst nie aus);
 * 5. eine geöffnete Notruf-Wahl wird nie von der Fläche verdrängt;
 * 6. `ANGEHEFTET` steht nur im Log, wenn Android den Lock Task meldet (W-B2);
 * 7. nach dem Beenden (PIN) nie wieder gesperrt, am Ende Fläche zu und `NONE`.
 *
 * Mit dem Stand von 1.1.9 ([Stand.ALT_119]) ist das Modell auf den Reproduktionen des Testers rot – sonst bildete es
 * W-B1 nicht nach (Kontrollen unten).
 *
 * **X-B1 (Emulator-Feature-Test 11, 1.1.15):** dazu `android:resumeWhilePausing` ([Stand.sofort]): Android setzt die
 * Fläche fort, ohne auf das Pausieren der oberen Activity zu warten (AOSP `TaskFragment.startPausing`,
 * `pauseImmediately`) – nur wenn gerade keine **andere** Pause läuft (`resumeTopActivity`: „Skip resume: some activity
 * pausing“; ein Fremdstart pausiert die bis dahin obere Activity, [Welt] merkt das bis `pausiertBis`). Das Dauerfeuer
 * (13 Fremdstarts im 0,6-s-Takt, die Einstellungen pausieren dabei langsam, [Szenario.langePause]) prüft
 * `FeatureTestElfDauerfeuerTest`.
 */
class FeatureTestZehnModellTest {
    /** Welche Verdrahtung läuft. */
    enum class Stand(
        val startsperre: Boolean,
        val wache: Boolean,
        val pruefen: Boolean,
        val notrufVorrang: Boolean,
        val ceAnker: Boolean,
        /** X-B1 (1.1.15): `android:resumeWhilePausing` – die Fläche wartet nicht auf das Pausieren der oberen. */
        val sofort: Boolean = false,
    ) {
        /**
         * 1.1.15: Sperre beim Start, Kiosk-Wache, Prüfung nach dem Anheften, Notruf-Vorrang, Anker holt nach, Start
         * ohne Warten auf die Pause der oberen Activity (X-B1).
         */
        NEU(true, true, true, true, true, sofort = true),

        /** 1.1.10…1.1.14: wie [NEU], aber der Start der Fläche wartet auf die Pause der oberen Activity (X-B1). */
        ALT_1110(true, true, true, true, true),

        /** 1.1.9: ein Zeigen im Vorlauf, Anheften nur in `onResume` (wenn noch vorn), `ANGEHEFTET` sofort im Log. */
        ALT_119(false, false, false, false, false),

        /** 1.1.10 ohne die Sperre beim Start (nur Wache und Prüfung) – Kontrolle, warum das Manifest nötig ist. */
        OHNE_STARTSPERRE(false, true, true, true, true),
    }

    /** Was in einem Lauf geschieht (Zeiten in ms ab `sys.boot_completed`). */
    class Szenario(
        val fremdstarts: List<Long> = emptyList(),
        val streng: Boolean = false,
        val prozesstodMs: Long? = null,
        val fremdNachTodMs: Long? = null,
        val notrufMs: Long? = null,
        val notrufDauerMs: Long? = null,
        val beendenMs: Long? = null,
        val kioskAktiv: Boolean = true,
        /**
         * X-B1 (Feature-Test 11, W-15): die Einstellungen pausieren unter Dauerfeuer langsam – 400…600 ms statt 50…600
         * (`Activity pause timeout` nach 500 ms, `wm_failed_to_pause`, `lc/w-15.log`).
         */
        val langePause: Boolean = false,
    )

    private class Termin(val t: Long, val nr: Long, val f: () -> Unit)

    private enum class Aufgabe { FALLBACK, FLAECHE, SETTINGS, NOTRUF, BLOCKIERT, LAUNCHER }

    /** Wie lange eine Bedingung am Stück galt (ab frühestens `ab`). */
    private class Dauer {
        private var seit: Long? = null
        var laengste = 0L
            private set

        fun beobachten(gilt: Boolean, zeit: Long, ab: Long) {
            val s = seit
            if (gilt && s == null) seit = zeit
            if (!gilt && s != null) {
                laengste = maxOf(laengste, zeit - maxOf(s, ab))
                seit = null
            }
        }
    }

    /** Ein Ablauf (Android als Test-Doppel, Vigil mit den echten Klassen). */
    class Welt(private val stand: Stand, private val z: Random, private val s: Szenario) {
        var zeit = -9_000L
            private set
        private var nr = 0L
        private val faellig = PriorityQueue<Termin>(compareBy<Termin>({ it.t }, { it.nr }))

        private fun um(t: Long, f: () -> Unit) {
            faellig += Termin(maxOf(t, zeit), nr++, f)
        }

        private fun nach(ms: Long, f: () -> Unit) = um(zeit + ms, f)

        val protokoll = mutableListOf<String>()

        private fun p(text: String) {
            if (protokoll.size < PROTOKOLL_HOECHSTENS) protokoll += "$zeit $text"
        }

        // --- Zeiten (Emulator, Feature-Test 10 §8) ---
        private val entsperrtAb = z.nextLong(200, 2_000)
        private val startArbeit = z.nextLong(8_000, 25_000)

        private fun ersterFrame(): Long = when (z.nextInt(10)) {
            in 0..5 -> z.nextLong(100, 2_000)
            in 6..8 -> z.nextLong(2_000, 4_000)
            else -> z.nextLong(4_000, 9_000)
        }

        private fun binder() = z.nextLong(0, 30)

        private fun handler() = z.nextLong(0, 30)

        private fun pauseWarten() = if (s.langePause) z.nextLong(400, 600) else z.nextLong(50, 600)

        private fun lesedauer() = z.nextLong(0, 600)

        // --- der Vigil-Prozess und seine Fäden (ein Faden: der Reihe nach, mit Dauer; stirbt mit dem Prozess) ---
        private var prozess = 1
        private var prozessLebt = true

        private inner class Faden(private val gen: Int) {
            private var frei = Long.MIN_VALUE

            fun einreihen(dauer: Long, f: () -> Unit) {
                frei = maxOf(zeit, frei) + dauer
                um(frei) { if (gen == prozess) f() }
            }

            fun nach(ms: Long, f: () -> Unit) = um(zeit + ms) { if (gen == prozess) einreihen(0L, f) }

            /**
             * Eine Eingabe (Tippen): der Looper bearbeitet erst die wartenden Nachrichten (Lebenszyklus), dann die
             * Eingabe – sie kommt also hinter alles, was bis dahin eingereiht ist.
             */
            fun eingabe(f: () -> Unit) = um(maxOf(zeit, frei)) { if (gen == prozess) einreihen(0L, f) }
        }

        private var haupt = Faden(1)
        private var lesefaden = Faden(1)
        private var strang = Faden(1)
        private var wachfaden = Faden(1)
        private var wache: Anheftwache? = neueWache()

        // --- Datei und Gerät ---
        private var aktiv = s.kioskAktiv
        private var freigabe = s.kioskAktiv
        private var alias = s.kioskAktiv
        private var ceOffen = false
        private var entsperrt = false
        private var startWartet = true

        // --- Android (system_server) ---
        private val oben = ArrayDeque<Aufgabe>()
        private val top: Aufgabe? get() = oben.firstOrNull()
        private val gesperrteAufgaben = mutableSetOf<Aufgabe>()

        /** `mLockTaskModeState != NONE` (folgt der Sperre über den Handler). */
        var gesperrt = false
            private set
        private var record = false
        var gestartet = false
            private set
        private var serverResumed = false
        private var flaecheOben = false
        private var fortsetzToken = 0

        /** X-B1: bis dahin pausiert die Activity, die ein Fremdstart verdrängte (nur in [Stand.sofort] gezogen). */
        private var pausiertBis = Long.MIN_VALUE
        var abgelehnt = 0
            private set
        var abgelehntAberGeloggt = 0
            private set
        var gezeigtServer = 0
            private set

        // --- die Fläche in der App (nachgebildete KioskActivity) ---
        private var instanz = 0
        private var instanzen = 0
        private var appLebt = false
        private var appVorn = false
        private var entscheidungOffen = false
        private var pruefungOffen = false
        private var loesen = false
        private var notrufOffen = false
        private var notrufPausiert = false
        private var fortsetzungen = 0
        private var pausen = 0
        private var schlussLaeuft = false
        private val bremse = Startschleife()
        var bremseAusgeloest = false
            private set
        val neueInstanzen = mutableListOf<Long>()
        val angeheftetBeiNone = mutableListOf<Long>()
        var angeheftet = 0
            private set

        // --- Messung ---
        private val c = Dauer()
        private var messAb = entsperrtAb
        private var offenSeit: Long? = null
        private var letzterFremdstart: Long? = null
        private var fremdImOffen: Long? = null
        var laengsteOhneFremd = 0L
            private set
        var laengsteNachFremd = 0L
            private set
        private var gesperrtGesehen = false
        var settingsNachLocked = false
            private set
        private var notrufSeit: Long? = null
        var notrufVerdraengt = false
            private set
        var notrufGeoeffnet = false
            private set
        private var beendenSeit: Long? = null
        private var beendetFrei = false
        var relock = false
            private set
        var beendet = false
            private set
        val laengsteC: Long get() = c.laengste

        /** X-B1: erste Anlage der Fläche (ms ab `sys.boot_completed`); `null` = nie angelegt. */
        var anlageAb: Long? = null
            private set
        private var settingsSeit: Long? = null

        /** X-B1: so lange standen die Einstellungen nach der ersten Anlage der Fläche ohne Lock Task vorn (Summe). */
        var settingsNachAnlage = 0L
            private set

        /** X-B1: wie oft die Kiosk-Wache die Fläche erneut zeigte („erneut gezeigt (n.)“). */
        var wacheGezeigt = 0
            private set

        private fun neueWache(): Anheftwache? {
            if (!stand.wache) return null
            val f = wachfaden
            return Anheftwache(
                uhr = { zeit },
                lage = ::wachlage,
                zeigen = { zeigen("Wache") },
                anheften = { haupt.einreihen(0L, ::nachAnheften) },
                spaeter = { ms, g -> f.nach(ms, g) },
                melden = { p("Wache: $it") },
            )
        }

        fun ablauf(): Welt {
            oben.addFirst(Aufgabe.FALLBACK)
            p("FallbackHome vorn, Vigil im Direktstart (Start verschoben)")
            um(entsperrtAb - z.nextLong(0, 600)) { ankerGebunden() }
            um(entsperrtAb) {
                entsperrt = true
                ceOffen = true
                p("RUNNING_UNLOCKED")
            }
            um(entsperrtAb + z.nextLong(100, 1_000)) {
                p("ACTION_USER_UNLOCKED an Vigil")
                haupt.einreihen(0L) { if (startWartet) starten("USER_UNLOCKED") }
            }
            um(entsperrtAb + z.nextLong(100, 500)) { fallbackEndet() }
            s.fremdstarts.forEach { t -> um(t) { fremdStart() } }
            s.prozesstodMs?.let { t -> um(t) { prozesstod() } }
            s.notrufMs?.let { t -> um(t) { notrufTippen() } }
            s.beendenMs?.let { t -> um(t) { beendenTippen() } }
            while (true) {
                val t = faellig.peek()?.takeIf { it.t <= ENDE_MS } ?: break
                faellig.remove(t)
                zeit = t.t
                t.f()
                messen()
            }
            zeit = ENDE_MS
            messen(schluss = true)
            return this
        }

        // ---------------------------------------------------------------------------------------------------------
        // Android

        /** RUNNING_UNLOCKING: CE-Speicher offen, Anker gebunden („unlock-user“), `isUserUnlocked()` noch `false`. */
        private fun ankerGebunden() {
            ceOffen = true
            p("RUNNING_UNLOCKING, Anker gebunden")
            haupt.einreihen(0L) {
                // VigilAdminService.onCreate: 1.1.10 holt als CE-Komponente nach, 1.1.9 nur bei isUserUnlocked().
                if (startWartet && (stand.ceAnker || entsperrt)) starten("Prozessanker")
            }
            haupt.einreihen(z.nextLong(100, 600)) {}
        }

        private fun fallbackEndet() {
            val warOben = top == Aufgabe.FALLBACK
            oben.remove(Aufgabe.FALLBACK)
            p("FallbackHome endet${if (warOben) " – Android startet den Startbildschirm" else " (nicht oben)"}")
            if (warOben) {
                if (alias) serverZeigen("System (Startbildschirm)") else obenauf(Aufgabe.LAUNCHER)
            } else {
                topGeaendert()
            }
        }

        private fun obenauf(a: Aufgabe) {
            oben.remove(a)
            oben.addFirst(a)
            topGeaendert()
        }

        private fun weg(a: Aufgabe) {
            if (oben.remove(a)) topGeaendert()
        }

        /**
         * Android: oben gewechselt – die Fläche wird (nach dem Pausieren der oberen) fortgesetzt bzw. pausiert. X-B1
         * (1.1.15, [Stand.sofort]): ohne Warten auf die Pause der oberen – außer eine andere Pause läuft noch
         * ([pausiertBis], `allPausedActivitiesComplete`); dann setzt `completePause` die **dann** obere fort.
         */
        private fun topGeaendert() {
            val vorn = top == Aufgabe.FLAECHE && record
            if (vorn && !flaecheOben) {
                flaecheOben = true
                val token = ++fortsetzToken
                val warten = when {
                    !stand.sofort -> pauseWarten()
                    pausiertBis > zeit -> pausiertBis - zeit
                    else -> 0L
                }
                if (warten == 0L) {
                    serverFortsetzen()
                } else {
                    nach(warten) { if (token == fortsetzToken && top == Aufgabe.FLAECHE && record) serverFortsetzen() }
                }
            } else if (!vorn && flaecheOben) {
                flaecheOben = false
                fortsetzToken++
                if (serverResumed) {
                    // Die Pause erreicht die App über den Hauptfaden – auch wenn ihr onCreate dort noch wartet.
                    serverResumed = false
                    haupt.einreihen(0L, ::appPause)
                }
            }
        }

        private fun serverFortsetzen() {
            if (!prozessLebt || serverResumed) return
            serverResumed = true
            if (!gestartet) {
                gestartet = true
                // AOSP realStartActivityLocked: Aufgabe LOCK_TASK_AUTH_LAUNCHABLE (if_whitelisted + Freigabe) ⇒
                // sperren.
                if (stand.startsperre && freigabe) sperren(Aufgabe.FLAECHE, "beim Start (realStartActivityLocked)")
                // Die Start-Transaktion erreicht den Hauptfaden der App etwas später.
                haupt.einreihen(z.nextLong(10, 100)) {
                    appCreate()
                    appResume()
                }
                haupt.einreihen(ersterFrame()) {}
            } else {
                haupt.einreihen(0L, ::appResume)
            }
        }

        /** Der Startbildschirm-Intent (Vigil oder System): neue Activity, dieselbe nach vorn bzw. `onNewIntent`. */
        private fun serverZeigen(wer: String) {
            gezeigtServer++
            if (!alias) return
            when {
                !record -> {
                    record = true
                    gestartet = false
                    serverResumed = false
                    // X-B1: die erste Anlage der Fläche (`wm_create_activity … KioskStartAlias`) – ab hier zählt die
                    // Zeit, in der die Einstellungen ohne Lock Task vorn sind.
                    if (anlageAb == null) anlageAb = zeit
                    p("Fläche: neuer Eintrag ($wer)")
                    obenauf(Aufgabe.FLAECHE)
                }
                top == Aufgabe.FLAECHE -> if (serverResumed) {
                    haupt.einreihen(0L) {
                        appPause()
                        appResume()
                    }
                }
                else -> obenauf(Aufgabe.FLAECHE)
            }
        }

        private fun sperren(a: Aufgabe, warum: String) {
            val erste = gesperrteAufgaben.isEmpty()
            gesperrteAufgaben += a
            if (erste) {
                p("Lock Task: $warum")
                nach(handler()) { if (gesperrteAufgaben.isNotEmpty()) gesperrt = true }
            }
        }

        private fun loesenServer() {
            gesperrteAufgaben.clear()
            nach(handler()) { if (gesperrteAufgaben.isEmpty()) gesperrt = false }
        }

        /** `am start … Settings` aus der Shell. */
        private fun fremdStart() {
            letzterFremdstart = zeit
            if (gesperrteAufgaben.isNotEmpty()) {
                if (!s.streng) {
                    obenauf(Aufgabe.BLOCKIERT)
                    nach(SKRIPT_ZURUECK_MS) { weg(Aufgabe.BLOCKIERT) }
                }
                return
            }
            // X-B1 (1.1.15): der Start der Einstellungen pausiert die bis dahin obere Activity (sie trägt kein
            // resumeWhilePausing) – solange wartet auch ein Start der Fläche (nur in [Stand.sofort] gezogen: die
            // Zufallsfolge der älteren Stände bleibt wie in 1.1.10).
            val obenLief = top != null && top != Aufgabe.SETTINGS && (top != Aufgabe.FLAECHE || serverResumed)
            if (stand.sofort && obenLief) pausiertBis = zeit + pauseWarten()
            p("Einstellungen vorn")
            obenauf(Aufgabe.SETTINGS)
        }

        /** Einweg-Aufruf `startLockTask()`: kommt nach [binder] an; nur die oberste Aufgabe darf. */
        private fun anheftenApp() {
            nach(binder()) {
                if (top == Aufgabe.FLAECHE && record && freigabe) {
                    sperren(Aufgabe.FLAECHE, "startLockTask")
                } else {
                    abgelehnt++
                    if (!stand.pruefen) abgelehntAberGeloggt++
                    p("Invalid task, not in foreground")
                }
            }
        }

        private fun prozesstod() {
            if (!prozessLebt) return
            p("Prozess-Tod")
            prozess++
            prozessLebt = false
            haupt = Faden(prozess)
            lesefaden = Faden(prozess)
            strang = Faden(prozess)
            wachfaden = Faden(prozess)
            wache = neueWache()
            appLebt = false
            appVorn = false
            entscheidungOffen = false
            pruefungOffen = false
            loesen = false
            notrufOffen = false
            notrufPausiert = false
            instanz++
            gesperrtGesehen = false
            // AOSP: die Aufgabe geht mit dem Prozess; clearLockedTask räumt alle gesperrten Aufgaben ab.
            if (Aufgabe.FLAECHE in gesperrteAufgaben && Aufgabe.NOTRUF in gesperrteAufgaben) {
                p("Android räumt die gesperrte Notruf-Wahl mit ab")
                notrufSeit = null
                oben.remove(Aufgabe.NOTRUF)
            }
            record = false
            gestartet = false
            serverResumed = false
            loesenServer()
            weg(Aufgabe.FLAECHE)
            s.fremdNachTodMs?.let { nach(it) { fremdStart() } }
            nach(z.nextLong(300, 2_000)) {
                prozessLebt = true
                messAb = zeit
                p("neuer Prozess (Anker)")
                haupt.einreihen(0L) { starten("Prozessstart") }
                // AOSP attachApplication: eine oben wartende Activity des Prozesses wird jetzt gestartet.
                if (record && top == Aufgabe.FLAECHE && !serverResumed) serverFortsetzen()
                if (top == null) serverZeigen("System (leerer Startbildschirm)")
            }
        }

        // ---------------------------------------------------------------------------------------------------------
        // Vigil

        private fun dateiLesen(): Kioskstand? = if (ceOffen) Kioskstand(aktiv = aktiv) else null

        /** `VigilApplication.starten`: Vorlauf (Lesefaden, zeigen, Wache) und die Start-Arbeit auf dem Strang. */
        private fun starten(wer: String) {
            startWartet = false
            p("Prozessstart ($wer)")
            lesefaden.einreihen(lesedauer()) {
                val st = dateiLesen()
                if (st?.aktiv == true || (st == null && freigabe)) {
                    zeigen("Vorlauf")
                    wacheAn("Prozessstart", ebenGezeigt = true)
                }
            }
            strang.einreihen(startArbeit) { betriebsstart() }
        }

        private fun betriebsstart() {
            p("Betriebsstart")
            if (!aktiv) return
            // Kioskpfad.fortsetzen setzt die Freigabeliste erneut (AOSP updateLockTaskPackages: sperrt eine oben
            // laufende LAUNCHABLE-Aufgabe, wenn keine gesperrt ist).
            val obenLaufend = top == Aufgabe.FLAECHE && gestartet
            val launchable = stand.startsperre && freigabe
            if (launchable && gesperrteAufgaben.isEmpty() && obenLaufend) sperren(Aufgabe.FLAECHE, "package updated")
            zeigen("Betriebsstart")
        }

        /** `KioskActivity.zeigen`: bei offener Notruf-Wahl (1.1.10) nichts. */
        private fun zeigen(wer: String): Boolean {
            if (stand.notrufVorrang && notrufOffen) {
                p("zeigen ($wer) zurückgehalten – Notruf-Wahl offen")
                return false
            }
            if (wer == "Wache") wacheGezeigt++
            nach(binder()) { serverZeigen(wer) }
            return true
        }

        private fun wacheAn(anlass: String, ebenGezeigt: Boolean = false) {
            if (stand.wache) wachfaden.einreihen(0L) { wache?.an(anlass, ebenGezeigt) }
        }

        private fun wachlage() = Wachlage(
            gesperrt = gesperrt,
            aktiv = dateiLesen()?.aktiv,
            erlaubt = freigabe,
            flaeche = when {
                !appLebt -> Flaechenlage.KEINE
                appVorn -> Flaechenlage.VORN
                else -> Flaechenlage.HINTEN
            },
            fortsetzungen = fortsetzungen,
            instanzen = instanzen,
            beenden = loesen || schlussLaeuft,
            notruf = notrufOffen,
        )

        private fun appCreate() {
            instanz++
            instanzen++
            appLebt = true
            appVorn = false
            loesen = false
            notrufOffen = false
            notrufPausiert = false
            entscheidungOffen = false
            pruefungOffen = false
            neueInstanzen += zeit
            if (bremse.melden(zeit)) bremseAusgeloest = true
            p("Fläche $instanz: onCreate (Lock Task ${if (gesperrt) "LOCKED" else "NONE"})")
            wacheAn("Kiosk-Bildschirm", ebenGezeigt = true)
        }

        private fun appResume() {
            if (!appLebt || appVorn) return
            p("Fläche $instanz: onResume")
            appVorn = true
            if (stand.notrufVorrang && notrufPausiert) {
                notrufOffen = false
                notrufPausiert = false
            }
            fortsetzungen++
            zustandLesen()
        }

        private fun appPause() {
            if (!appLebt || !appVorn) return
            p("Fläche $instanz: onPause")
            appVorn = false
            if (notrufOffen) notrufPausiert = true
            pausen++
            entscheidungOffen = false
            val endet = loesen || schlussLaeuft
            if (stand.wache && !endet && !gesperrt) wacheAn("pausiert ohne Lock Task")
        }

        private fun zustandLesen() {
            entscheidungOffen = true
            val token = pausen
            val inst = instanz
            Kiosklesung(
                lesen = ::dateiLesen,
                lesefaden = { f -> lesefaden.einreihen(lesedauer(), f) },
                hauptfaden = { ms, f -> haupt.nach(ms) { if (token == pausen && inst == instanz) f() } },
                entscheiden = { st, endgueltig -> entscheiden(st, endgueltig) },
            ).beginnen()
        }

        private fun entscheiden(st: Kioskstand?, endgueltig: Boolean) {
            if (endgueltig) entscheidungOffen = false
            if (!appLebt || !appVorn || schlussLaeuft) return
            val a = Kioskanheftung(erlaubt = { freigabe }, imLockTask = { gesperrt }, anheften = ::anheftenApp)
                .fortsetzen(if (endgueltig) st?.aktiv else null)
            when (a) {
                Anheftung.ANGEHEFTET -> if (stand.pruefen) pruefen() else angeheftetLoggen()
                Anheftung.BEENDEN -> schliessen()
                else -> Unit
            }
        }

        private fun angeheftetLoggen() {
            angeheftet++
            p("ANGEHEFTET")
            if (!gesperrt) angeheftetBeiNone += zeit
        }

        private fun pruefen() {
            if (pruefungOffen) return
            pruefungOffen = true
            val inst = instanz
            Anheftpruefung(
                gesperrt = { gesperrt },
                spaeter = { ms, f -> haupt.nach(ms) { if (inst == instanz) f() } },
            ) { ok, ms ->
                pruefungOffen = false
                if (ok) {
                    angeheftetLoggen()
                } else {
                    p("Anheften abgelehnt ($ms ms)")
                    if (!loesen) wacheAn("Anheften abgelehnt")
                }
            }.beginnen()
        }

        private fun nachAnheften() {
            val offen = entscheidungOffen || pruefungOffen || schlussLaeuft || loesen
            val vorn = appLebt && appVorn
            if (vorn && !offen && !gesperrt) zustandLesen()
        }

        /** Der Nutzer tippt „Emergency call“ (nur auf der sichtbaren Fläche). */
        private fun notrufTippen() {
            if (!appLebt || !appVorn) return
            haupt.eingabe {
                if (!appLebt || !appVorn) return@eingabe
                p("Notruf getippt")
                if (stand.notrufVorrang) {
                    notrufOffen = true
                    notrufPausiert = false
                }
                nach(binder()) {
                    notrufSeit = zeit
                    notrufGeoeffnet = true
                    p("Notruf-Wahl vorn")
                    obenauf(Aufgabe.NOTRUF)
                    if (gesperrteAufgaben.isNotEmpty()) gesperrteAufgaben += Aufgabe.NOTRUF
                    s.notrufDauerMs?.let { d ->
                        nach(d) {
                            if (notrufSeit != null) {
                                notrufSeit = null
                                p("Notruf-Wahl mit Zurück geschlossen")
                                gesperrteAufgaben -= Aufgabe.NOTRUF
                                weg(Aufgabe.NOTRUF)
                            }
                        }
                    }
                }
            }
        }

        /** „Exit kiosk“, PIN richtig: der Pfad auf dem Strang (T-B1: erst lösen, dann Alias und Freigabeliste). */
        private fun beendenTippen() {
            val vorn = appLebt && appVorn
            if (!vorn || !aktiv || !gesperrt) return
            beendenSeit = zeit
            p("Beenden mit PIN")
            strang.einreihen(z.nextLong(50, 300)) {
                aktiv = false
                // flaecheLoesen(): loesen sofort sichtbar, stopLockTask auf dem Hauptfaden (die Wache endet dort).
                loesen = true
                haupt.einreihen(0L) {
                    wachfaden.einreihen(0L) { wache?.aus(Wachregel.BEENDEN) }
                    nach(binder()) { loesenServer() }
                }
                warteFrei(0) {
                    alias = false
                    freigabe = false
                    p("Alias aus, Freigabeliste leer")
                    haupt.einreihen(0L, ::schliessen)
                }
            }
        }

        private fun warteFrei(n: Int, dann: () -> Unit) {
            if (!gesperrt || n > WARTE_SCHRITTE) {
                if (!gesperrt) beendetFrei = true
                dann()
            } else {
                nach(WARTE_TAKT_MS) { warteFrei(n + 1, dann) }
            }
        }

        /** `Kioskschluss`: erst frei und Alias aus, dann `finish()`; danach zeigt Android den Launcher. */
        private fun schliessen() {
            if (schlussLaeuft || !appLebt) return
            schlussLaeuft = true
            loesen = true
            wachfaden.einreihen(0L) { wache?.aus(Wachregel.BEENDEN) }
            fun schritt(n: Int) {
                if (!gesperrt && !alias) {
                    appLebt = false
                    appVorn = false
                    record = false
                    gestartet = false
                    serverResumed = false
                    beendet = true
                    p("Fläche geschlossen")
                    oben.remove(Aufgabe.FLAECHE)
                    obenauf(Aufgabe.LAUNCHER)
                } else if (n < SCHLUSS_SCHRITTE) {
                    haupt.nach(WARTE_TAKT_MS) { schritt(n + 1) }
                } else {
                    schlussLaeuft = false
                }
            }
            schritt(0)
        }

        // ---------------------------------------------------------------------------------------------------------
        // Messung

        private fun messen(schluss: Boolean = false) {
            val ausgenommen = notrufSeit != null || beendenSeit != null
            val kioskOffen = aktiv && prozessLebt && !gesperrt && zeit >= messAb
            val offen = !schluss && kioskOffen && !ausgenommen
            c.beobachten(offen && gestartet, zeit, 0L)
            periode(offen)
            pruefpunkte()
            settingsMessen(schluss || ausgenommen)
        }

        /** X-B1: die Einstellungen vorn ohne Lock Task, ab der ersten Anlage der Fläche (aufsummiert). */
        private fun settingsMessen(aus: Boolean) {
            val gilt = !aus && anlageAb != null && top == Aufgabe.SETTINGS && !gesperrt && aktiv
            val s = settingsSeit
            if (gilt && s == null) settingsSeit = zeit
            if (!gilt && s != null) {
                settingsNachAnlage += zeit - s
                settingsSeit = null
            }
        }

        /** Eigenschaften 3, 5 und 7 nach jedem Termin. */
        private fun pruefpunkte() {
            if (gesperrt && prozessLebt) gesperrtGesehen = true
            if (gesperrtGesehen && top == Aufgabe.SETTINGS && beendenSeit == null) settingsNachLocked = true
            if (notrufSeit != null && top == Aufgabe.FLAECHE) notrufVerdraengt = true
            if (beendetFrei && gesperrt) relock = true
        }

        /** Eigenschaft 2: ohne Lock Task – ohne Fremdstart höchstens FRIST_VORN, sonst FRIST nach dem letzten. */
        private fun periode(offen: Boolean) {
            val a = offenSeit
            if (offen && a == null) {
                offenSeit = zeit
                fremdImOffen = null
            }
            if (offen && letzterFremdstart == zeit) fremdImOffen = zeit
            if (!offen && a != null) {
                val f = fremdImOffen
                if (f == null) {
                    laengsteOhneFremd = maxOf(laengsteOhneFremd, zeit - a)
                } else {
                    laengsteNachFremd = maxOf(laengsteNachFremd, zeit - f)
                }
                offenSeit = null
            }
        }

        /** Eigenschaft 4: höchstens so viele neue Instanzen in einem 10-s-Fenster. */
        fun meisteInstanzenIn10s(): Int = neueInstanzen.indices.maxOfOrNull { i ->
            neueInstanzen.count { it in neueInstanzen[i] until neueInstanzen[i] + Startschleife.FENSTER_MS }
        } ?: 0
    }

    private fun Welt.text() = protokoll.joinToString(" | ")

    /** Alle Eigenschaften für einen Lauf von 1.1.10 (Text für die Fehlermeldung). */
    private fun pruefeNeu(w: Welt, was: String) {
        val t = "$was: ${w.text()}"
        assertTrue("1: Fläche erschienen ohne Lock Task ${w.laengsteC} ms – $t", w.laengsteC <= FRIST_MS)
        assertTrue("2: ohne Lock Task ${w.laengsteOhneFremd} ms – $t", w.laengsteOhneFremd <= FRIST_VORN_MS)
        assertTrue("2: nach Fremdstart ${w.laengsteNachFremd} ms – $t", w.laengsteNachFremd <= FRIST_MS)
        assertTrue("3: Einstellungen nach LOCKED vorn – $t", !w.settingsNachLocked)
        assertTrue("4: Bremse ausgelöst – $t", !w.bremseAusgeloest)
        assertTrue("4: ${w.meisteInstanzenIn10s()} Instanzen in 10 s – $t", w.meisteInstanzenIn10s() <= 9)
        assertTrue("5: Notruf-Wahl verdrängt – $t", !w.notrufVerdraengt)
        assertEquals("6: ANGEHEFTET ohne Lock Task – $t", emptyList<Long>(), w.angeheftetBeiNone)
        assertTrue("7: nach dem Beenden wieder gesperrt – $t", !w.relock)
    }

    private fun zufallsSzenario(z: Random): Szenario {
        val frueh = List(z.nextInt(0, 6)) { z.nextLong(0, 5_000) }
        val spaet = List(z.nextInt(0, 3)) { z.nextLong(5_000, 50_000) }
        val tod = if (z.nextInt(10) < 3) z.nextLong(3_000, 40_000) else null
        val notruf = if (z.nextInt(10) < 2) z.nextLong(500, 8_000) else null
        return Szenario(
            fremdstarts = (frueh + spaet).sorted(),
            streng = z.nextInt(10) < 3,
            prozesstodMs = tod,
            fremdNachTodMs = if (tod != null && z.nextBoolean()) z.nextLong(0, 300) else null,
            notrufMs = notruf,
            notrufDauerMs = if (notruf != null && z.nextInt(4) > 0) z.nextLong(1_000, 20_000) else null,
            beendenMs = if (z.nextInt(10) < 2) z.nextLong(3_000, 50_000) else null,
        )
    }

    @Test
    fun `Eigenschaft - Boot, Entsperren, Fremdstarts 0 bis 5 s, langsamer Frame, Prozess-Tod, Notruf, Beenden`() {
        val zufall = Random(20_261_026)
        var notrufe = 0
        var beendet = 0
        var tode = 0
        repeat(LAEUFE) { lauf ->
            val sz = zufallsSzenario(Random(zufall.nextLong()))
            val w = Welt(Stand.NEU, Random(zufall.nextLong()), sz).ablauf()
            pruefeNeu(w, "Lauf $lauf")
            if (w.notrufGeoeffnet) notrufe++
            if (w.beendet) beendet++
            if (sz.prozesstodMs != null) tode++
            if (sz.beendenMs == null) assertTrue("Lauf $lauf am Ende gesperrt: ${w.text()}", w.gesperrt)
        }
        // Das Modell erreicht die Fälle, die es prüfen soll.
        assertTrue("Notruf geöffnet: $notrufe", notrufe > LAEUFE / 20)
        assertTrue("beendet: $beendet", beendet > LAEUFE / 20)
        assertTrue("Prozess-Tod: $tode", tode > LAEUFE / 5)
    }

    /** Die Reproduktionen des Testers (Feature-Test 10 §9): Escape-Zeilen der 0,5…0,7-s-Messung (hier 600 ms). */
    private val reproduktionen: Map<String, List<Int>> = linkedMapOf(
        "Folge A, NS v-3 2 10 20 40 58" to listOf(2, 10, 20, 40, 58),
        "Folge B, NS v-2 0 1 2 4 6 8 12 30 50" to listOf(0, 1, 2, 4, 6, 8, 12, 30, 50),
        "ein Escape bei Zeile 4, NS v-12 4 30" to listOf(4, 30),
        "Escape bei Zeile 2" to listOf(2),
        "Escape bei Zeile 0 und 1" to listOf(0, 1),
    )

    private fun reproduktion(zeilen: List<Int>, streng: Boolean = false) =
        Szenario(fremdstarts = zeilen.map { it * ZEILE_MS }, streng = streng)

    /** Zeigt ein Lauf W-B1 (Fläche erschienen bzw. nach einem Fremdstart über 2 s ohne Lock Task)? */
    private fun wB1(w: Welt) = w.laengsteC > FRIST_MS || w.laengsteNachFremd > FRIST_MS

    @Test
    fun `Reproduktionen des Testers - 1_1_10 und 1_1_15 gruen in jedem Lauf, STANDARD und STRENG`() {
        // X-B1 (1.1.15): der Stand mit resumeWhilePausing und – als Rückschritt-Kontrolle – der von 1.1.10.
        listOf(Stand.NEU, Stand.ALT_1110).forEach { stand ->
            reproduktionen.forEach { (name, zeilen) ->
                listOf(false, true).forEach { streng ->
                    repeat(SAATEN) { saat ->
                        val w = Welt(stand, Random(saat), reproduktion(zeilen, streng)).ablauf()
                        pruefeNeu(w, "$stand $name${if (streng) " STRENG" else ""}, Saat $saat")
                        assertTrue("$name: am Ende gesperrt – ${w.text()}", w.gesperrt)
                    }
                }
            }
        }
    }

    @Test
    fun `Kontrolle - der Stand von 1_1_9 ist auf den Reproduktionen rot (W-B1 nachgebildet)`() {
        val bericht = reproduktionen.map { (name, zeilen) ->
            val welten = List(SAATEN) { saat -> Welt(Stand.ALT_119, Random(saat), reproduktion(zeilen)).ablauf() }
            val rot = welten.count(::wB1)
            val laengste = welten.maxOf { maxOf(it.laengsteC, it.laengsteNachFremd) }
            Triple(name, rot, laengste)
        }
        bericht.forEach { (name, rot, laengste) ->
            // Feature-Test 10: 8 von 11 Läufen mit Escape über 2 s, bis 22 s; hier je Reproduktion ein Großteil.
            assertTrue("$name: 1.1.9 rot in $rot von $SAATEN", rot > SAATEN / 3)
            assertTrue("$name: bis über 10 s offen ($laengste ms)", laengste > 10_000L)
        }
        // W-B2: 1.1.9 schrieb ANGEHEFTET, auch wenn Android ablehnte (V-5, V-12, V-15).
        val abgelehnt = reproduktionen.values.sumOf { zeilen ->
            List(SAATEN) { saat -> Welt(Stand.ALT_119, Random(saat), reproduktion(zeilen)).ablauf() }
                .sumOf { it.abgelehntAberGeloggt }
        }
        assertTrue("1.1.9: abgelehnt, trotzdem ANGEHEFTET: $abgelehnt", abgelehnt > 0)
    }

    @Test
    fun `Kontrolle - ohne Sperre beim Start haengt der Lock Task am ersten Frame (warum das Manifest noetig ist)`() {
        val zufall = Random(42)
        val welten = List(LAEUFE / 2) {
            Welt(Stand.OHNE_STARTSPERRE, Random(zufall.nextLong()), zufallsSzenario(Random(zufall.nextLong()))).ablauf()
        }
        // Wache und Prüfung allein: kein ANGEHEFTET ohne Lock Task, keine Startschleife, kein Wiederanheften …
        welten.forEachIndexed { i, w ->
            assertTrue("$i: ${w.text()}", !w.bremseAusgeloest && !w.relock && !w.settingsNachLocked)
            assertEquals("$i: ${w.text()}", emptyList<Long>(), w.angeheftetBeiNone)
        }
        // … aber die Frist nicht: das Anheften wartet hinter dem ersten Frame auf dem Hauptfaden (bis 9 s).
        val ueber = welten.count { it.laengsteC > FRIST_MS }
        assertTrue("ohne Sperre beim Start über der Frist: $ueber", ueber > welten.size / 10)
    }

    @Test
    fun `Prozess-Tod mit Escape (V-9) - neue Flaeche gesperrt, Einstellungen nur bis zum Neustart vorn`() {
        repeat(SAATEN) { saat ->
            val sz = Szenario(prozesstodMs = 20_000, fremdNachTodMs = 100, fremdstarts = listOf(21_000, 24_000))
            val w = Welt(Stand.NEU, Random(saat), sz).ablauf()
            pruefeNeu(w, "V-9, Saat $saat")
            assertTrue(w.text(), w.gesperrt)
        }
    }

    @Test
    fun `Notruf-Wahl in den ersten Sekunden nach dem Neustart - nie verdraengt, auch vom Betriebsstart nicht`() {
        var geoeffnet = 0
        repeat(SAATEN) { saat ->
            // offen bis über den Betriebsstart hinaus (Start-Arbeit 8…25 s), dazu Escapes
            val sz = Szenario(notrufMs = 2_500, notrufDauerMs = 40_000, fremdstarts = listOf(1_200, 3_000, 6_000))
            val w = Welt(Stand.NEU, Random(saat), sz).ablauf()
            pruefeNeu(w, "Notruf, Saat $saat")
            if (w.notrufGeoeffnet) geoeffnet++
        }
        assertTrue("Notruf geöffnet in $geoeffnet von $SAATEN", geoeffnet > SAATEN / 2)
        // 1.1.9: der Betriebsstart zeigte die Fläche über die offene Notruf-Wahl.
        val verdraengtAlt = (0 until SAATEN).count { saat ->
            val sz = Szenario(notrufMs = 2_500, notrufDauerMs = 40_000)
            Welt(Stand.ALT_119, Random(saat), sz).ablauf().notrufVerdraengt
        }
        assertTrue("1.1.9 verdrängte die Notruf-Wahl in $verdraengtAlt Läufen", verdraengtAlt > 0)
    }

    @Test
    fun `Kiosk aus - keine Flaeche, kein Zeigen, Lock Task bleibt NONE`() {
        repeat(SAATEN) { saat ->
            val sz = Szenario(fremdstarts = listOf(0L, 1_200, 2_400), kioskAktiv = false, prozesstodMs = 20_000)
            val w = Welt(Stand.NEU, Random(saat), sz).ablauf()
            assertEquals(w.text(), 0, w.gezeigtServer)
            assertTrue(w.text(), !w.gestartet && !w.gesperrt && w.neueInstanzen.isEmpty())
        }
    }

    private companion object {
        const val LAEUFE = 2_000
        const val SAATEN = 300
        const val ZEILE_MS = 600L
        const val ENDE_MS = 60_000L
        const val PROTOKOLL_HOECHSTENS = 400
        const val SKRIPT_ZURUECK_MS = 600L
        const val WARTE_TAKT_MS = 100L
        const val WARTE_SCHRITTE = 30
        const val SCHLUSS_SCHRITTE = 60

        /** Eigenschaft 1 und 2 mit Fremdstart: die Frist der Korrektur (wie `Kiosklesung.FRIST_MS`). */
        const val FRIST_MS = Kiosklesung.FRIST_MS

        /** Eigenschaft 2 ohne Fremdstart: Entsperren bzw. Prozessstart → gesperrt (wie im Modell von 1.1.9). */
        const val FRIST_VORN_MS = 3_000L
    }
}

package de.ble1st.vigil.kern.automatik

/**
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7): den Lock Task zuerst wirklich lösen, erst dann schließen.**
 *
 * Bis 1.1.6 leerte der Pfad beim Beenden die Freigabeliste (`setLockTaskPackages([])`), während die Kiosk-Fläche noch
 * gesperrt war. Android räumt dann die gesperrten Aufgaben selbst ab und holt im **selben** Aufruf den
 * Startbildschirm nach vorn; den Lock-Task-Zustand setzt es aber erst danach über einen eigenen Handler auf NONE
 * [Wissen, AOSP `LockTaskController.updateLockTaskPackages` → `removeLockedTask` →
 * `mHandler.post(performStopLockTask)`].
 * Gewinnt der Start des Launchers diesen Wettlauf, gilt er noch als gesperrte fremde App: Android zeigt
 * `BlockedAppActivity` („App is not available“) als Startbildschirm-Ersatz, und weil die im Lock Task immer starten
 * darf, ist der Zustand danach wieder LOCKED – bis „OK“ getippt wird (Logcat Feature-Test 7, 10:41:03: `clear-task-all`
 * der Kiosk-Aufgaben, `START … HOME … NexusLauncherActivity`, ≈ 600 ms vor „lockTask aufgehoben“).
 *
 * Diese Abfolge macht es umgekehrt: [schritt] fordert das Lösen über die Kiosk-Fläche an ([anfordern] =
 * `stopLockTask()` in der `KioskActivity`, die dabei vorn bleibt – Android entfernt dann **keine** Aufgabe und startet
 * keinen Startbildschirm), liest den Zustand ([gesperrt]: `true` gesperrt oder angeheftet, `false` frei, `null`
 * unlesbar) und meldet erst [Lage.Geloest], wenn er [stabil] Schritte in Folge frei ist. Ein unlesbarer Zustand gilt
 * nie als frei. Bleibt er gesperrt, wird höchstens [versuche]-mal angefordert (alle [takte] Schritte), danach
 * [Lage.Gescheitert] – der Aufrufer sagt das ehrlich (Protokoll, Ausfall) und schließt die Fläche nicht. Ohne
 * Fläche ([anfordern] liefert `false`) scheitert es sofort.
 *
 * Reine Logik ohne Uhr und Faden: der Aufrufer wartet zwischen zwei Schritten [TAKT_MS] – auf dem Strang mit
 * [abwarten], auf dem Hauptfaden über einen Handler (`KioskActivity`, nie blockierend).
 */
class Sperrende(
    private val gesperrt: () -> Boolean?,
    private val anfordern: () -> Boolean,
    private val versuche: Int = VERSUCHE,
    private val takte: Int = TAKTE_JE_VERSUCH,
    private val stabil: Int = 1,
) {
    /** Was ein [schritt] ergab. */
    sealed interface Lage {
        /** Noch nicht frei – nach [TAKT_MS] den nächsten [schritt]. */
        data object Warten : Lage

        /** Android meldet „frei“ ([stabil] Schritte in Folge); [anforderungen] = wie oft gelöst werden musste. */
        data class Geloest(val anforderungen: Int) : Lage

        /** Nicht frei geworden: [grund] für Log und Protokoll; [anforderungen] wie bei [Geloest]. */
        data class Gescheitert(val grund: String, val anforderungen: Int) : Lage
    }

    private val grenze = versuche.coerceAtLeast(1) * takte.coerceAtLeast(1) + (stabil.coerceAtLeast(1) - 1)
    private var schritte = 0
    private var angefordert = 0
    private var frei = 0

    /** Ein Schritt: Zustand lesen, bei Bedarf (erneut) lösen lassen, sonst warten oder aufgeben. */
    @Suppress("ReturnCount") // gelöst, Zeitgrenze, keine Fläche, warten
    fun schritt(): Lage {
        val g = runCatching(gesperrt).getOrNull()
        if (g == false) {
            frei += 1
            if (frei >= stabil) return Lage.Geloest(angefordert)
        } else {
            frei = 0
        }
        if (schritte >= grenze) {
            val grund = when (g) {
                null -> UNLESBAR
                false -> NICHT_STABIL
                true -> NOCH_GESPERRT
            }
            return Lage.Gescheitert(grund, angefordert)
        }
        if (g != false && schritte % takte.coerceAtLeast(1) == 0 && angefordert < versuche) {
            if (!runCatching(anfordern).getOrDefault(false)) return Lage.Gescheitert(KEINE_FLAECHE, angefordert)
            angefordert += 1
        }
        schritte += 1
        return Lage.Warten
    }

    companion object {
        /** Höchstens so oft wird das Lösen angefordert. */
        const val VERSUCHE: Int = 3

        /** Schritte je Versuch (mit [TAKT_MS] ≈ 1 s). */
        const val TAKTE_JE_VERSUCH: Int = 20

        /** Abstand zweier Schritte. */
        const val TAKT_MS: Long = 50L

        /**
         * Nach dem Leeren der Freigabeliste (Notausgang ohne Fläche): so viele Schritte in Folge frei (≈ 0,75 s), ehe
         * es als gelöst gilt – im Wettlauf von T-B1 war der Zustand kurz frei und danach wieder gesperrt.
         */
        const val STABIL_NACH_FREIGABE: Int = 15

        const val NOCH_GESPERRT: String = "noch gesperrt"
        const val NICHT_STABIL: String = "nur kurz frei"
        const val UNLESBAR: String = "Zustand nicht lesbar"
        const val KEINE_FLAECHE: String = "keine Kiosk-Fläche"

        /** Blockierend (nur auf dem Strang): Schritte bis gelöst oder gescheitert, dazwischen [warten] ([TAKT_MS]). */
        fun abwarten(s: Sperrende, warten: (Long) -> Unit): Lage {
            while (true) {
                val l = s.schritt()
                if (l != Lage.Warten) return l
                warten(TAKT_MS)
            }
        }
    }
}

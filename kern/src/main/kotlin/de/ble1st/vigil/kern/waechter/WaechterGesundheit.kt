package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr

/**
 * Gesundheit eines Wächters (Plan §5.1 #23; Warden `GuardHealth`): wann er zuletzt lief, wann zuletzt fehlerfrei, und
 * – solange er ausfällt – warum und seit wann.
 *
 * @property gemeldet Merkmal des zuletzt gemeldeten Befunds (z. B. die Stelle eines Kettenbruchs), damit derselbe
 *   Befund nicht in jedem Takt neu gemeldet wird; `null` = nichts gemeldet.
 */
data class Gesundheitseintrag(
    val letzterLaufWandMs: Long? = null,
    val letzterErfolgWandMs: Long? = null,
    val ausfall: String? = null,
    val ausfallSeitWandMs: Long? = null,
    val gemeldet: String? = null,
) {
    val faellt: Boolean get() = ausfall != null
}

/** Alle Wächter nach Name ([Waechter.name]; unbekannte Namen späterer Versionen bleiben stehen). */
data class Gesundheitsstand(val je: Map<String, Gesundheitseintrag> = emptyMap()) {
    fun von(w: Waechter): Gesundheitseintrag = je[w.name] ?: Gesundheitseintrag()
}

/** Ergebnis eines Laufs. */
sealed interface Laufergebnis {
    data object Erfolg : Laufergebnis

    data class Ausfall(val grund: String) : Laufergebnis
}

/** Was nach einem Lauf zu tun ist. */
enum class Gesundheitsfolge {
    /** Nichts Neues (Erfolg nach Erfolg, oder Ausfall während eines schon gemeldeten Ausfalls). */
    KEINE,

    /** Erster Ausfall seit dem letzten Erfolg: einmal melden (WARNUNG), mit Protokollzeile. */
    AUSFALL_MELDEN,

    /** Erfolg nach einem Ausfall: nur Protokollzeile („wieder in Ordnung“), keine Benachrichtigung. */
    RUECKKEHR,

    /**
     * M7-Gesamttest Befund 1: Ausfall, solange Vigil noch **nicht Device Owner** ist (erster Start direkt nach
     * `dpm set-device-owner`) – kein Ausfall, nichts gespeichert, nichts gemeldet; Zustand „wartet auf
     * Geräteverwaltung“, der Lauf wird beim nächsten Signal wiederholt (`laufzeit/Einrichtung`).
     */
    WARTET,
}

/**
 * Wächter-Gesundheit rein (Plan §4.3: **Ausfall ≠ Zustand**): Ein Ausfall heißt „konnte nicht prüfen“ – er wird
 * **einmal je Ausfall** gemeldet (entprellt bis zum nächsten Erfolg, auch wenn sich der Grund ändert), die Rückkehr
 * steht nur im Protokoll. Zustände (etwa „Rücklesen nicht möglich“) sind keine Ausfälle und laufen nicht hier durch.
 */
object WaechterGesundheit {
    fun lauf(
        stand: Gesundheitsstand,
        w: Waechter,
        ergebnis: Laufergebnis,
        wandMs: Long,
    ): Pair<Gesundheitsstand, Gesundheitsfolge> {
        val alt = stand.von(w)
        val (neu, folge) = when (ergebnis) {
            Laufergebnis.Erfolg -> alt.copy(
                letzterLaufWandMs = wandMs,
                letzterErfolgWandMs = wandMs,
                ausfall = null,
                ausfallSeitWandMs = null,
            ) to if (alt.faellt) Gesundheitsfolge.RUECKKEHR else Gesundheitsfolge.KEINE
            is Laufergebnis.Ausfall -> alt.copy(
                letzterLaufWandMs = wandMs,
                ausfall = ergebnis.grund,
                ausfallSeitWandMs = alt.ausfallSeitWandMs ?: wandMs,
            ) to if (alt.faellt) Gesundheitsfolge.KEINE else Gesundheitsfolge.AUSFALL_MELDEN
        }
        return Gesundheitsstand(stand.je + (w.name to neu)) to folge
    }
}

/** Port: gespeicherte Gesundheit (`:daten`, `waechter/gesundheit.json`). [lesen] wirft bei unlesbarer Datei. */
interface Gesundheitsablage {
    fun lesen(): Gesundheitsstand

    fun schreiben(stand: Gesundheitsstand): Result<Unit>
}

/**
 * Führt die Gesundheit (auf dem Strang): speichert jeden Lauf und gibt Ausfall bzw. Rückkehr als [Waechterbefund] an
 * [befund] (`Ereignisse.befund`: Protokollzeile, ein Ausfall zusätzlich an den Melder – WARNUNG, Kanal Warnungen).
 * Eine unlesbare Ablage zählt als leer (ein Ausfall wird dann eher doppelt als gar nicht gemeldet).
 *
 * **Ablösung:** Ein Ausfall endet mit dem nächsten erfolgreichen Lauf desselben Wächters ([erfolg] ⇒ RUECKKEHR,
 * Zeile „wieder in Ordnung“); der Zustand ist immer das Ergebnis des letzten Laufs je Wächter.
 *
 * @param verwaltet M7-Gesamttest Befund 1: ist Vigil Device Owner? `false` ⇒ ein Ausfall zählt nicht
 *   ([Gesundheitsfolge.WARTET]); nicht lesbar zählt als verwaltet (ein echter Fehler bleibt ein Ausfall).
 */
class Gesundheit(
    private val ablage: Gesundheitsablage,
    private val uhr: Uhr,
    private val verwaltet: () -> Boolean = { true },
    private val befund: (Waechterbefund) -> Unit,
) {
    /** Wächter, deren Ausfall seit dem Prozessstart nur „wartet auf Geräteverwaltung“ war (Debug, Log). */
    private val wartend = mutableMapOf<String, String>()

    @Synchronized
    fun stand(): Gesundheitsstand = runCatching { ablage.lesen() }.getOrDefault(Gesundheitsstand())

    @Synchronized
    fun erfolg(w: Waechter): Gesundheitsfolge = lauf(w, Laufergebnis.Erfolg)

    @Synchronized
    fun ausfall(w: Waechter, grund: String): Gesundheitsfolge {
        if (!runCatching(verwaltet).getOrDefault(true)) {
            wartend[w.name] = grund
            return Gesundheitsfolge.WARTET
        }
        return lauf(w, Laufergebnis.Ausfall(grund))
    }

    /** Ausfälle, die nur auf die Geräteverwaltung warteten (Name → Grund); ein Erfolg nimmt den Wächter heraus. */
    @Synchronized
    fun wartend(): Map<String, String> = wartend.toSortedMap()

    /** Merkmal des zuletzt gemeldeten Befunds von [w] (Kettenbruch: nicht in jedem Takt neu melden). */
    @Synchronized
    fun gemeldet(w: Waechter): String? = stand().von(w).gemeldet

    @Synchronized
    fun gemeldetSetzen(w: Waechter, merkmal: String?) {
        val s = stand()
        ablage.schreiben(Gesundheitsstand(s.je + (w.name to s.von(w).copy(gemeldet = merkmal))))
    }

    private fun lauf(w: Waechter, e: Laufergebnis): Gesundheitsfolge {
        if (e == Laufergebnis.Erfolg) wartend.remove(w.name)
        val (neu, folge) = WaechterGesundheit.lauf(stand(), w, e, uhr.wandMs())
        ablage.schreiben(neu)
        when (folge) {
            Gesundheitsfolge.AUSFALL_MELDEN -> befund(zeile(w, Befundart.AUSFALL, (e as Laufergebnis.Ausfall).grund))
            Gesundheitsfolge.RUECKKEHR -> befund(zeile(w, Befundart.IN_ORDNUNG, "wieder in Ordnung"))
            Gesundheitsfolge.KEINE, Gesundheitsfolge.WARTET -> Unit
        }
        return folge
    }

    private fun zeile(w: Waechter, art: Befundart, text: String) =
        Waechterbefund(w.titel, art, text, uhr.wandMs(), uhr.laufMs())
}

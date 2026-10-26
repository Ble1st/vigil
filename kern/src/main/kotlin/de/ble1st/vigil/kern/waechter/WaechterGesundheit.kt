package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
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

/** Was eine Messung der Geräteverwalter-Rolle ([Gesundheit.rolleMessen]) ergab. */
enum class Rollenfolge {
    /** Nichts Neues (verwaltet, noch nie verwaltet, Verlust schon gemeldet oder noch nicht bestätigt). */
    UNVERAENDERT,

    /** Die Rolle ist verloren (verwaltet → nicht verwaltet, bestätigt): GEFAHR gemeldet, Protokollzeile. */
    VERLOREN,

    /** Die Rolle ist wieder da: Protokollzeile „wieder Geräteverwalter“. */
    WIEDER,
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
 *   **W-02:** Das gilt nur, solange Vigil noch **nie** verwaltet war (Erststart). War Vigil schon einmal
 *   Device Owner und ist es nach zwei Messungen nicht mehr, ist das ein Rollenverlust ([rolleMessen]): GEFAHR über
 *   [gefahr], und die Ausfälle der Wächter zählen wieder (ohne je eine eigene Meldung).
 * @param gefahr Meldung ohne Abhängigkeit von der Rolle (Melder, Stufe GEFAHR) für den Rollenverlust.
 */
class Gesundheit(
    private val ablage: Gesundheitsablage,
    private val uhr: Uhr,
    private val verwaltet: () -> Boolean = { true },
    private val gefahr: (Mitteilung) -> Unit = {},
    private val befund: (Waechterbefund) -> Unit,
) {
    /** Zeitpunkt (Laufuhr) der ersten Messung „nicht verwaltet“ seit der letzten „verwaltet“; `null` = keine. */
    private var unverwaltetSeitLaufMs: Long? = null

    /** Wächter, deren Ausfall seit dem Prozessstart nur „wartet auf Geräteverwaltung“ war (Debug, Log). */
    private val wartend = mutableMapOf<String, String>()

    @Synchronized
    fun stand(): Gesundheitsstand = runCatching { ablage.lesen() }.getOrDefault(Gesundheitsstand())

    @Synchronized
    fun erfolg(w: Waechter): Gesundheitsfolge = lauf(w, Laufergebnis.Erfolg)

    @Synchronized
    fun ausfall(w: Waechter, grund: String): Gesundheitsfolge = ausfall(w, grund, grund)

    /** [ausfall] mit eigenem Text für die Protokollzeile und die Ausfall-Mitteilung ([meldetext]). */
    private fun ausfall(w: Waechter, grund: String, meldetext: String): Gesundheitsfolge {
        val ohneRolle = !runCatching(verwaltet).getOrDefault(true)
        // W-02: War Vigil schon Geräteverwalter, ist „WARTET“ der falsche Zustand: Rolle messen, bei Verlust zählt
        // der Ausfall (still – die GEFAHR-Meldung des Rollenverlusts steht für alle Wächter).
        if (ohneRolle) rolleMessen()
        return if (ohneRolle && !istVerloren()) {
            wartend[w.name] = grund
            Gesundheitsfolge.WARTET
        } else {
            lauf(w, Laufergebnis.Ausfall(grund), melden = !ohneRolle, meldetext = meldetext)
        }
    }

    /**
     * W-05: wie [ausfall], meldet einen **bestehenden** Ausfall aber erneut (der 6-h-Lauf, solange das Problem
     * dauert – ein einmal gemeldeter, unbemerkter Ausfall bliebe sonst für immer still).
     *
     * @param meldetext Text der Protokollzeile und der Ausfall-Mitteilung, wenn er vom gespeicherten [grund] (Seite,
     *   `gesundheit.json`) abweicht. **Feature-Test 4 (1.1.4):** die Probe der Benachrichtigungen schreibt
     *   „Benachrichtigungen eingeschränkt: …“ ins Protokoll, gespeichert wird – wie beim Posten im Melder – der Grund
     *   aller offenen Hindernisse („Kanal „Gefahr“ stummgeschaltet“). Bis 1.1.3 stand dort mal der eine, mal der
     *   andere Text, je nachdem, ob die Ausfall-Mitteilung danach gezeigt wurde (sie überschrieb ihn nur, wenn sie
     *   scheiterte).
     */
    @Synchronized
    fun ausfallWiederholt(w: Waechter, grund: String, meldetext: String = grund): Gesundheitsfolge {
        val folge = ausfall(w, grund, meldetext)
        if (folge == Gesundheitsfolge.KEINE && stand().von(w).faellt) {
            befund(zeile(w.titel, Befundart.AUSFALL, meldetext))
        }
        return folge
    }

    /**
     * **W-02 Rollenverlust:** misst, ob Vigil Geräteverwalter ist (Dienststart, 6-h-Lauf, jeder Ausfall ohne Rolle).
     * Der Stand „war verwaltet“ bzw. „verloren“ liegt in der Ablage (Pseudo-Eintrag [ROLLE]), überlebt also den
     * Prozess. Ein Verlust gilt nach **zwei** Messungen „nicht verwaltet“ im Abstand von mindestens
     * [MESSABSTAND_MS] (ein einzelner Lesefehler genügt nicht); er wird als GEFAHR gemeldet ([gefahr]) und
     * protokolliert. Eine nicht lesbare Rolle ändert nichts. Wer noch nie verwaltet war (Erststart nach
     * `dpm set-device-owner`), löst nichts aus.
     */
    @Synchronized
    fun rolleMessen(): Rollenfolge {
        val ist = runCatching(verwaltet).getOrNull()
        val merkmal = runCatching { stand().je[ROLLE]?.gemeldet }.getOrNull()
        return when {
            ist == null -> Rollenfolge.UNVERAENDERT
            ist -> rolleDa(merkmal)
            merkmal == VERWALTET -> rolleWeg()
            else -> Rollenfolge.UNVERAENDERT
        }
    }

    private fun rolleDa(merkmal: String?): Rollenfolge {
        unverwaltetSeitLaufMs = null
        if (merkmal != VERWALTET) rolleMerken(VERWALTET)
        val wieder = merkmal == VERLOREN
        if (wieder) befund(zeile(ROLLE_TITEL, Befundart.IN_ORDNUNG, "wieder Geräteverwalter (Device Owner)"))
        return if (wieder) Rollenfolge.WIEDER else Rollenfolge.UNVERAENDERT
    }

    private fun rolleWeg(): Rollenfolge {
        val jetzt = uhr.laufMs()
        val seit = unverwaltetSeitLaufMs
        return when {
            seit == null || jetzt < seit -> {
                unverwaltetSeitLaufMs = jetzt
                Rollenfolge.UNVERAENDERT
            }
            jetzt - seit >= MESSABSTAND_MS -> rolleVerloren(ROLLE_TEXT)
            else -> Rollenfolge.UNVERAENDERT
        }
    }

    /**
     * **W-02:** `onDisabled` des Admin-Empfängers – die Rolle ist weg, ohne weitere Messung; `onDisableRequested`
     * ([angefragt]): schon der Versuch ist eine GEFAHR-Meldung (die Rolle bleibt „verwaltet“). Eine Rolle, die schon
     * als verloren gemeldet ist, wird nicht noch einmal gemeldet.
     */
    @Synchronized
    fun rolleEntzogen(angefragt: Boolean = false): Rollenfolge {
        if (angefragt) {
            gefahrMelden("rolle|abgefragt", "Geräteverwaltung soll deaktiviert werden", ROLLE_ANFRAGE_TEXT)
            befund(zeile(ROLLE_TITEL, Befundart.ZUSTAND, ROLLE_ANFRAGE_TEXT))
            return Rollenfolge.UNVERAENDERT
        }
        return rolleVerloren(ROLLE_TEXT)
    }

    private fun rolleVerloren(text: String): Rollenfolge {
        val s = stand()
        if (s.je[ROLLE]?.gemeldet == VERLOREN) return Rollenfolge.UNVERAENDERT
        rolleMerken(VERLOREN)
        unverwaltetSeitLaufMs = null
        befund(zeile(ROLLE_TITEL, Befundart.ZUSTAND, text))
        gefahrMelden("rolle|verloren", "Vigil ist nicht mehr Geräteverwalter", text)
        return Rollenfolge.VERLOREN
    }

    private fun gefahrMelden(schluessel: String, titel: String, text: String) {
        runCatching { gefahr(Mitteilung(Meldestufe.GEFAHR, schluessel, titel, text)) }
    }

    private fun istVerloren(): Boolean = runCatching { stand().je[ROLLE]?.gemeldet }.getOrNull() == VERLOREN

    private fun rolleMerken(merkmal: String) {
        val s = stand()
        val eintrag = Gesundheitseintrag(letzterLaufWandMs = uhr.wandMs(), gemeldet = merkmal)
        runCatching { ablage.schreiben(Gesundheitsstand(s.je + (ROLLE to eintrag))) }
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

    private fun lauf(
        w: Waechter,
        e: Laufergebnis,
        melden: Boolean = true,
        meldetext: String? = null,
    ): Gesundheitsfolge {
        if (e == Laufergebnis.Erfolg) wartend.remove(w.name)
        val (neu, folge) = WaechterGesundheit.lauf(stand(), w, e, uhr.wandMs())
        ablage.schreiben(neu)
        when (folge) {
            Gesundheitsfolge.AUSFALL_MELDEN ->
                if (melden) befund(zeile(w.titel, Befundart.AUSFALL, meldetext ?: (e as Laufergebnis.Ausfall).grund))
            Gesundheitsfolge.RUECKKEHR -> befund(zeile(w.titel, Befundart.IN_ORDNUNG, "wieder in Ordnung"))
            Gesundheitsfolge.KEINE, Gesundheitsfolge.WARTET -> Unit
        }
        return folge
    }

    private fun zeile(quelle: String, art: Befundart, text: String) =
        Waechterbefund(quelle, art, text, uhr.wandMs(), uhr.laufMs())

    companion object {
        /** Pseudo-Eintrag der Rolle in [Gesundheitsstand.je] (kein [Waechter]; die Oberfläche liest nur Wächter). */
        const val ROLLE: String = "_ROLLE"
        private const val VERWALTET = "verwaltet"
        private const val VERLOREN = "verloren"
        private const val ROLLE_TITEL = "Geräteverwaltung"
        private const val ROLLE_TEXT =
            "Vigil ist nicht mehr Geräteverwalter (Device Owner): Wächter, Sperren und Reaktionen wirken nicht mehr."
        private const val ROLLE_ANFRAGE_TEXT = "Die Geräteverwaltung von Vigil soll deaktiviert werden."

        /** Mindestabstand zweier Messungen „nicht verwaltet“, bevor ein Rollenverlust gilt. */
        const val MESSABSTAND_MS: Long = 30_000L
    }
}

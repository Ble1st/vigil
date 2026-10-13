package de.ble1st.vigil.kern.sicherheit

/**
 * Zeitpunkt aus zwei Uhren und dem Neustart-Zähler (`Settings.Global.BOOT_COUNT`, −1 = unbekannt).
 */
data class Zeitpunkt(val wandMs: Long, val laufMs: Long, val boot: Long)

/**
 * Gespeicherter Stand der Bremse (Plan §2.7: „Fehlversuche (Wand + `elapsedRealtime`)“).
 *
 * @property dauerMs zuletzt verhängte Sperrdauer (0 = keine Sperre).
 */
data class Bremsstand(
    val fehlversuche: Int = 0,
    val dauerMs: Long = 0,
    val bisWandMs: Long = 0,
    val beiLaufMs: Long = 0,
    val bisLaufMs: Long = 0,
    val boot: Long = -1,
)

/** Auskunft: verbleibende Sperre und der (bei einem Neustart erneuerte) Stand, den der Aufrufer speichert. */
data class Bremsauskunft(val restMs: Long, val stand: Bremsstand) {
    val gesperrt: Boolean get() = restMs > 0
}

/**
 * Bremse gegen das Durchprobieren von PIN und Codes (Warden `security/PinAttemptGuard.kt`), als reine
 * Funktionen über eingespeiste Zeitpunkte:
 * * [FREI] freie Fehlversuche, danach Sperre ab [ERSTE_SPERRE_MS], je Versuch verdoppelt, höchstens
 *   [HOECHSTE_SPERRE_MS] (exponentiell, monoton, gedeckelt). Der Zähler läuft nie von allein ab – nur ein
 *   Erfolg setzt ihn zurück.
 * * Zwei Uhren: Wanduhr (verstellbar, überlebt Neustarts) und Laufuhr (nicht verstellbar, beginnt nach dem
 *   Neustart bei null). Die Sperre gilt, solange **eine** noch läuft.
 * * Ein Neustart (anderer `BOOT_COUNT`) startet eine **noch laufende** Sperre in voller Länge neu – eine bereits
 *   abgelaufene Sperre darf nicht nach jedem Boot wieder aufleben (Bugfind M6).
 * * **Vigil zusätzlich:** Der Wanduhr-Rest ist auf die Sperrdauer gedeckelt – eine zurückgestellte Uhr kann
 *   nicht länger sperren als die Bremse selbst (in Warden konnte sie es; Aussperrgefahr). Im selben Boot zählt
 *   nur die Laufuhr (P-09): eine zurückgestellte Wanduhr lässt eine abgelaufene Sperre nicht wieder aufleben.
 *   Ein Rest-Risiko bleibt: Wanduhr nach der Sperre über deren Ende vorstellen **und** neu starten setzt sie zurück
 *   (die Laufuhr beginnt bei null); das braucht je Versuch einen Neustart samt Geräte-PIN.
 */
object PinBremse {
    const val FREI: Int = 4
    const val ERSTE_SPERRE_MS: Long = 30_000L
    const val HOECHSTE_SPERRE_MS: Long = 15 * 60_000L
    private const val VERDOPPLUNGEN_BIS_DECKEL = 6

    /** Sperrdauer nach dem [versuch]-ten Fehlversuch: 0 für die freien, dann 30 s, 1 min, 2 min … ≤ 15 min. */
    fun sperrdauer(versuch: Int, frei: Int = FREI): Long {
        val schritt = versuch - frei - 1
        return when {
            schritt < 0 -> 0L
            schritt >= VERDOPPLUNGEN_BIS_DECKEL -> HOECHSTE_SPERRE_MS
            else -> (ERSTE_SPERRE_MS shl schritt).coerceAtMost(HOECHSTE_SPERRE_MS)
        }
    }

    /** Ein Fehlversuch zu [jetzt]: Zähler +1 und ggf. neue Sperre. */
    fun fehlversuch(stand: Bremsstand, jetzt: Zeitpunkt, frei: Int = FREI): Bremsstand {
        val n = stand.fehlversuche + 1
        val dauer = sperrdauer(n, frei)
        return if (dauer == 0L) {
            stand.copy(fehlversuche = n)
        } else {
            Bremsstand(n, dauer, jetzt.wandMs + dauer, jetzt.laufMs, jetzt.laufMs + dauer, jetzt.boot)
        }
    }

    /** Erfolgreiche PIN, Code oder Biometrie: alles zurück. */
    fun erfolg(): Bremsstand = Bremsstand()

    /**
     * Verbleibende Sperre zu [jetzt]; nach einem Neustart beginnt eine noch laufende Sperre neu
     * (der neue Stand ist zu speichern).
     */
    fun pruefen(stand: Bremsstand, jetzt: Zeitpunkt): Bremsauskunft {
        // Nur eine noch laufende Sperre wird erneuert (Wanduhr; die Laufuhr endet mit dem Boot). Eine abgelaufene
        // Sperre darf nach einem Neustart nicht in voller Länge wieder aufleben (Bugfind M6).
        val laeuft = stand.dauerMs > 0 && stand.bisWandMs > jetzt.wandMs
        val neustart = laeuft && stand.boot >= 0 && jetzt.boot >= 0 && stand.boot != jetzt.boot
        val s = if (neustart) {
            stand.copy(
                bisWandMs = jetzt.wandMs + stand.dauerMs,
                beiLaufMs = jetzt.laufMs,
                bisLaufMs = jetzt.laufMs + stand.dauerMs,
                boot = jetzt.boot,
            )
        } else {
            stand
        }
        val wand = (s.bisWandMs - jetzt.wandMs).coerceIn(0L, s.dauerMs)
        // Kleinere Laufuhr als beim Sperren: Neustart dazwischen, die Laufuhr sagt nichts mehr.
        val laufUhrGilt = jetzt.laufMs >= s.beiLaufMs
        val lauf = if (laufUhrGilt) (s.bisLaufMs - jetzt.laufMs).coerceIn(0L, s.dauerMs) else 0L
        // P-09: Im selben Boot ist die Laufuhr maßgeblich – die Wanduhr kann weder verkürzen (vorstellen) noch eine
        // abgelaufene Sperre durch Zurückstellen wieder aufleben lassen (Griefing).
        val selberBoot = laufUhrGilt && s.dauerMs > 0 && s.boot >= 0 && s.boot == jetzt.boot
        return Bremsauskunft(if (selberBoot) lauf else maxOf(wand, lauf), s)
    }
}

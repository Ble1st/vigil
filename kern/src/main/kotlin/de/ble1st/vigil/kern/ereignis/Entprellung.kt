package de.ble1st.vigil.kern.ereignis

/**
 * Entprellung (Warden `RuleEngine.DEBOUNCE_MS`): Gleiches Ereignis (gleicher [Ereignis.schluessel]) innerhalb von
 * [FENSTER_MS] auf der Laufuhr wird verworfen. Ein unterdrücktes Ereignis verlängert das Fenster nicht
 * (idempotent); eine kleinere Laufuhr als gemerkt (Neustart dazwischen) beendet das Fenster.
 *
 * Rein: [Stand] ist ein Wert; `Ereignisse` hält ihn im Speicher und ab M2 auch in einer Datei (E-34: ein
 * Prozessneustart setzt das Fenster nicht zurück, anders als in Warden).
 */
object Entprellung {
    const val FENSTER_MS: Long = 60_000L

    /** Letzte durchgelassene Laufzeit je Schlüssel. */
    data class Stand(val zuletzt: Map<String, Long> = emptyMap())

    /** Ergebnis: [durch] = weitergeben; [stand] = neuer Stand (unverändert, wenn unterdrückt). */
    data class Entscheidung(val durch: Boolean, val stand: Stand)

    fun pruefen(stand: Stand, e: Ereignis, fensterMs: Long = FENSTER_MS): Entscheidung {
        val letzte = stand.zuletzt[e.schluessel]
        val imFenster = letzte != null && e.laufMs >= letzte && e.laufMs - letzte < fensterMs
        if (imFenster) return Entscheidung(durch = false, stand = stand)
        // Abgelaufene Schlüssel vergessen, damit der Stand klein bleibt.
        val behalten = stand.zuletzt.filterValues { e.laufMs >= it && e.laufMs - it < fensterMs }
        return Entscheidung(durch = true, stand = Stand(behalten + (e.schluessel to e.laufMs)))
    }
}

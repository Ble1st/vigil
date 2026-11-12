package de.ble1st.vigil.kern.automatik

/**
 * **U-B1 (Emulator-Feature-Test 8, 1.1.8): Startschleife der Kiosk-Fläche erkennen** – die Bremse gegen einen
 * Rückschritt wie in 1.1.7. Dort schloss sich der Startbildschirm-Alias nach „Home“ in `onCreate` sofort wieder;
 * Android startet eine beendete Startbildschirm-Activity aber sofort neu – ≈ 28 Starts je Sekunde, bis das System den
 * Prozess nach ≈ 7 s tötete (`rapidActivityLaunch`) und das Spiel von vorn begann. Der Wachhund (#47, K-06) sah davon
 * nichts: er zählt Prozessstarts, und der Strang erreichte das Signal nie vor dem nächsten Tod.
 *
 * Diese Zählung läuft in der Activity selbst (Hauptfaden, ohne Datei): jede **neue** Instanz der Kiosk-Fläche
 * ([melden] in `onCreate`; „Home“ auf die bestehende Fläche ist `onNewIntent` und zählt nicht) wird mit
 * `elapsedRealtime` vermerkt. Erreichen die Starts binnen [fensterMs] die [schwelle], meldet [melden] **einmal**
 * `true` – der Aufrufer löst den Kiosk über den Notausgang (`Kioskpfad.absturzschleifeLoesen`, Art „Startschleife“) und
 * meldet es ehrlich. Danach schweigt die Bremse, bis eine ganze Fensterlänge ohne Start vergangen ist (eine anhaltende
 * Schleife flutet weder Protokoll noch Mitteilungen); dann ist sie wieder scharf.
 *
 * **Kein Fehlalarm im Normalbetrieb:** neu erzeugt wird die Fläche beim Kiosk-Start und nach einem Prozess-Tod –
 * wenige Male in Minuten; „Home“, Zurück und das Zeigen aus dem Prozess erzeugen keine neue Instanz. [SCHWELLE] Starts
 * in [FENSTER_MS] liegen weit darüber.
 *
 * **SA-01 (Sicherheitsaudit 11.11.2026, 1.1.16):** ein Neuaufbau nach einem Konfigurationswechsel (Drehen, Tastatur,
 * Auto-/Dockmodus, Sprache, Schrift) wird **nicht** gemeldet – die Activity meldet nur Starts ohne
 * `savedInstanceState`. Den Wechsel kann der Halter des Geräts beliebig oft auslösen; bis 1.1.15 beendete zehnmal
 * Drehen binnen 10 s den Kiosk über den Notausgang ohne PIN.
 *
 * Reine Logik ohne Uhr und Faden (die Activity reicht die Zeit), damit prüfbar.
 */
class Startschleife(private val schwelle: Int = SCHWELLE, private val fensterMs: Long = FENSTER_MS) {
    private val marken = ArrayDeque<Long>()
    private var gemeldet = false

    /**
     * Ein Start der Kiosk-Fläche zur Laufzeit [laufMs] (`elapsedRealtime`). `true` genau dann, wenn damit die
     * [schwelle] binnen [fensterMs] erreicht ist und seit der letzten Ruhe noch nicht gemeldet wurde.
     */
    @Synchronized
    fun melden(laufMs: Long): Boolean {
        val letzte = marken.lastOrNull()
        // Ruhe (eine ganze Fensterlänge ohne Start) oder eine rückwärts laufende Zeit: neu beginnen, wieder scharf.
        if (letzte != null && laufMs - letzte !in 0 until fensterMs) {
            marken.clear()
            gemeldet = false
        }
        while (marken.isNotEmpty() && laufMs - marken.first() >= fensterMs) marken.removeFirst()
        marken.addLast(laufMs)
        if (gemeldet || marken.size < schwelle.coerceAtLeast(1)) return false
        gemeldet = true
        return true
    }

    /** Starts im laufenden Fenster (Log, Tests). */
    @get:Synchronized
    val anzahl: Int get() = marken.size

    companion object {
        /** So viele neue Instanzen der Kiosk-Fläche binnen [FENSTER_MS] gelten als Schleife. */
        const val SCHWELLE: Int = 10

        /** Das Fenster der Zählung (≈ 10 s; die Schleife in 1.1.7 erreichte 10 Starts nach ≈ 0,4 s). */
        const val FENSTER_MS: Long = 10_000L

        /** Grund für Protokoll und Ausfall (Kern-Text, englisch über `Kernmuster`). */
        fun grund(): String = "Kiosk-Bildschirm: Startgrenze $SCHWELLE in ${FENSTER_MS / SEKUNDE_MS} s erreicht"

        private const val SEKUNDE_MS = 1_000L
    }
}

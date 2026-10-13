package de.ble1st.vigil.laufzeit

import de.ble1st.vigil.kern.waechter.Einrichtungsregel
import de.ble1st.vigil.kern.waechter.Einrichtungsstand
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Schrittfolge
import de.ble1st.vigil.kern.waechter.Verwaltung
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.Systemereignis

/**
 * Ein Schritt des Betriebsstarts: [lauf] liefert eine Logzeile oder wirft. [waechter]: wessen Ausfall ein echter
 * Fehler (mit Device Owner) ist – etwa `MELDER` für die Selbstgewährung des Benachrichtigungsrechts.
 */
class Startschritt(val name: String, val waechter: Waechter? = null, val lauf: () -> String)

/**
 * **Betriebsstart erst mit Geräteverwaltung** (M7-Gesamttest Befund 1): Der erste Prozessstart direkt nach
 * `dpm set-device-owner` sieht oft „Admin aktiv, aber noch nicht Device Owner“ (Shell: erst `setActiveAdmin`, dann
 * `setDeviceOwner`) – Selbstgewährung, Wächter, Abgleich und Takte warfen dort `SecurityException` bzw. lasen „nicht
 * Device Owner“ und hinterließen stehende Ausfälle. Deshalb laufen die [schritte] erst, wenn [verwaltung] bereit ist
 * (Device Owner **und** Admin aktiv); bis dahin gilt [Einrichtungsstand.EINRICHTUNG] (kein Ausfall).
 *
 * [versuchen] ist der eine Einstieg für jedes Signal (Dienststart, `onEnabled`, „Jetzt prüfen“, 6-h-Lauf und die
 * Nachfass-Termine [fristenMs]); er läuft **auf dem Strang**. Ein Schritt, der wirft, wird nach [Einrichtungsregel]
 * bewertet: ohne Device Owner **wartet** er (Wiederholung beim nächsten Signal, kein Ausfall), mit Device Owner ist
 * es ein echter **Ausfall** (beim [Startschritt.waechter] gemeldet, der Schritt gilt als erledigt). Jeder Schritt läuft
 * je Prozess höchstens einmal erfolgreich.
 */
class Einrichtung(
    private val verwaltung: () -> Verwaltung,
    private val gesundheit: Gesundheit,
    private val schritte: List<Startschritt>,
    /** Wiederholung nach einer Frist (auf dem Strang einreihen); Tests rufen direkt. */
    private val nachfassen: (ms: Long, aufgabe: () -> Unit) -> Unit,
    private val log: (String) -> Unit = {},
    private val fristenMs: List<Long> = NACHFASSEN_MS,
) : Signalleser {
    @Volatile
    var stand: Einrichtungsstand = Einrichtungsstand.EINRICHTUNG
        private set

    private val offen: MutableList<Startschritt> = schritte.toMutableList()
    private var naechsteFrist = 0
    private var geplant = false

    /** Betriebsstart versuchen (Strang). Liefert eine Logzeile. */
    @Synchronized
    fun versuchen(anlass: String): String {
        // W-02: jede Gelegenheit (Dienststart, 6-h-Lauf, Signale) misst auch die Rolle (kein stiller Verlust).
        runCatching { gesundheit.rolleMessen() }
        if (stand == Einrichtungsstand.BEREIT) return "Betriebsstart ($anlass): schon gelaufen"
        val v = lesen()
        return if (v?.bereit == true) {
            starten(anlass)
        } else {
            stand = Einrichtungsstand.EINRICHTUNG
            nachfassenPlanen()
            zeile("Einrichtung läuft ($anlass): ${lage(v)} – Betriebsstart wartet, kein Ausfall")
        }
    }

    /** Die offenen Schritte ausführen (Geräteverwaltung bereit). */
    private fun starten(anlass: String): String {
        val texte = offen.toList().map { s -> s.name to ausfuehren(s) }
        val wartet = offen.isNotEmpty()
        stand = if (wartet) Einrichtungsstand.WARTET else Einrichtungsstand.BEREIT
        if (wartet) nachfassenPlanen()
        val kopf = if (wartet) "wartet auf Geräteverwaltung (${offen.joinToString { it.name }})" else "fertig"
        return zeile("Betriebsstart ($anlass): $kopf; " + texte.joinToString("; ") { (n, t) -> "$n: $t" })
    }

    /**
     * `onEnabled` (Signal `ADMIN_AKTIV`) stößt den Betriebsstart an; `onDisabled` und `onDisableRequested` (W-02)
     * melden den Verlust bzw. den Versuch als GEFAHR ([Gesundheit.rolleEntzogen]).
     */
    @Synchronized
    override fun empfangen(e: Systemereignis) {
        when (e.signal) {
            Signal.ADMIN_AKTIV -> versuchen("Admin aktiv")
            Signal.ADMIN_DEAKTIVIERT -> runCatching { gesundheit.rolleEntzogen() }
            Signal.ADMIN_DEAKTIVIERUNG_ANGEFRAGT -> runCatching { gesundheit.rolleEntzogen(angefragt = true) }
            else -> Unit
        }
    }

    /** Ist Vigil Device Owner mit aktivem Admin? Nicht lesbar ⇒ `false`. */
    fun bereit(): Boolean = lesen()?.bereit == true

    private fun ausfuehren(s: Startschritt): String {
        val r = runCatching(s.lauf)
        return when (val f = Einrichtungsregel.bewerten(r.exceptionOrNull(), if (r.isSuccess) null else lesen())) {
            Schrittfolge.Erfolg -> {
                offen.remove(s)
                r.getOrThrow()
            }
            is Schrittfolge.Wartet -> "wartet auf Geräteverwaltung (${f.grund})"
            is Schrittfolge.Ausfall -> {
                offen.remove(s)
                s.waechter?.let { w -> runCatching { gesundheit.ausfall(w, "${s.name}: ${f.grund}") } }
                "Ausfall (${f.grund})"
            }
        }
    }

    private fun nachfassenPlanen() {
        if (geplant || naechsteFrist >= fristenMs.size) return
        geplant = true
        val ms = fristenMs[naechsteFrist++]
        nachfassen(ms) {
            synchronized(this) { geplant = false }
            versuchen("Nachfassen nach ${ms / SEKUNDE_MS} s")
        }
    }

    private fun lesen(): Verwaltung? = runCatching(verwaltung).getOrNull()

    private fun lage(v: Verwaltung?): String = when {
        v == null -> "Geräteverwaltung nicht lesbar"
        !v.adminAktiv -> "Admin nicht aktiv"
        else -> "noch nicht Device Owner"
    }

    private fun zeile(text: String): String = text.also { runCatching { log(it) } }

    companion object {
        private const val SEKUNDE_MS = 1_000L

        /**
         * Nachfass-Termine nach einem Versuch ohne Geräteverwaltung (zusammen rund 12 min): deckt das Skript
         * `provisionieren` (bis 8 Versuche im 15-s-Abstand) und eine Provisionierung von Hand ab; danach nur noch
         * Signale (`onEnabled`, Prozessstart, „Jetzt prüfen“, 6 h).
         */
        val NACHFASSEN_MS: List<Long> = listOf(3_000L, 10_000L, 20_000L, 30_000L, 60_000L, 120_000L, 180_000L, 300_000L)
    }
}

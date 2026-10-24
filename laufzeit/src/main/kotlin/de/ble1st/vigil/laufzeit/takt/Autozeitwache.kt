package de.ble1st.vigil.laufzeit.takt

import android.util.Log
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.Systemereignis

/**
 * **B-5 (Emulatortest 23.10.2026): automatische Zeit sofort wiederherstellen** (auf dem Strang, angemeldet am
 * Verteiler). Auf Android 15 (API 35) gibt es für `auto_time` keine Sperre des Schalters „Uhrzeit automatisch
 * einstellen“, die nicht zugleich `config_date_time` wäre (`:geraet/AndroidDpmZugriff.ZeitSchalter`): der Nutzer
 * konnte die automatische Zeit abschalten, und erst der nächste Soll-Abgleich (6-h-Takt) stellte sie wieder her.
 *
 * Jetzt meldet der Anker jede Änderung von `Settings.Global.AUTO_TIME` ([Signal.AUTO_ZEIT]); steht `auto_time` im
 * Soll und liest der Wert „aus“, stößt die Wache **sofort** den Soll-Abgleich (#21) an – derselbe eine Pfad mit
 * Herkunft ABGLEICH, Meldung `SOLL_ABWEICHUNG` wie bei jeder Reparatur. Ein Wechsel auf „an“ (auch Vigils eigenes
 * Setzen) bleibt ohne Lauf – eine Schleife entsteht so nicht: nach der Reparatur liest der Wert „an“, und scheitert
 * sie, ändert sich der Wert nicht mehr (kein neuer Beobachter-Ruf). Gegen eine Häufung von Rückrufen zu **einer**
 * Änderung höchstens ein Abgleich je [pauseMs] (Laufuhr); was hineinfällt, holt der 6-h-Takt nach. Ab API 36 sperrt
 * `setAutoTimePolicy` den Schalter selbst – die Wache schadet dort nicht (der Wert wird nie „aus“).
 *
 * @param autoZeitAus liest `AUTO_TIME == 0`; `null` = nicht lesbar (dann nichts tun).
 * @param imSoll steht `auto_time` im wirksamen Soll? (Lesefehler ⇒ `false`, der 6-h-Takt bleibt der Rückweg.)
 * @param abgleich Soll-Abgleich (`Abgleichlauf.laufen`).
 */
class Autozeitwache(
    private val autoZeitAus: () -> Boolean?,
    private val imSoll: () -> Boolean,
    private val abgleich: () -> Abgleichbericht,
    private val uhr: Uhr,
    private val pauseMs: Long = PAUSE_MS,
) : Signalleser {
    private var letzterAbgleichMs: Long? = null

    override fun empfangen(e: Systemereignis) {
        if (e.signal != Signal.AUTO_ZEIT) return
        bearbeiten()?.let { Log.i(TAG, it) }
    }

    /** Bewerten und ggf. den Abgleich anstoßen; liefert die Logzeile (`null` = nichts zu tun). */
    @Suppress("ReturnCount") // jede Bedingung (Wert, Soll, Pause) endet mit eigenem Ergebnis
    fun bearbeiten(): String? {
        if (runCatching(autoZeitAus).getOrNull() != true) return null
        if (!runCatching(imSoll).getOrDefault(false)) return null
        val jetzt = uhr.laufMs()
        val zuletzt = letzterAbgleichMs
        if (zuletzt != null &&
            jetzt - zuletzt in 0 until pauseMs) return "automatische Zeit aus – Abgleich lief eben erst"
        letzterAbgleichMs = jetzt
        val ergebnis = runCatching(abgleich).fold(
            onSuccess = { b -> b.ausfall?.let { "Ausfall ($it)" } ?: "abweichend=${b.befund?.abweichend?.size ?: 0}" },
            onFailure = { "Ausnahme ${it.javaClass.simpleName}" },
        )
        return "automatische Zeit aus, im Soll – Soll-Abgleich: $ergebnis"
    }

    companion object {
        /** 1 s: fasst mehrfache Rückrufe einer Änderung zusammen, verpasst kein erneutes Abschalten von Hand. */
        const val PAUSE_MS: Long = 1_000L
        private const val TAG = "VigilAutozeit"
    }
}

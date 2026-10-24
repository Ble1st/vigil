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
 * Änderung höchstens ein Abgleich je [pauseMs] (Laufuhr). Ab API 36 sperrt `setAutoTimePolicy` den Schalter selbst –
 * die Wache schadet dort nicht (der Wert wird nie „aus“).
 *
 * **C-1 (Emulator-Nachtest 24.10.2026): Nachlauf statt Verwerfen.** Fiel ein Auslöser in die Pause (Schalter direkt
 * nach der Reparatur erneut aus), verwarf die Wache ihn – `auto_time` blieb bis zum nächsten Auslöser 0. Jetzt merkt
 * sie sich den verworfenen Auslöser und prüft **einmal** nach Ablauf der Pause erneut ([nachholen], auf dem Strang):
 * liest der Wert dann noch „aus“ und steht `auto_time` im Soll, läuft der Abgleich, sonst nichts. Höchstens **ein**
 * Nachlauf steht aus (weitere Auslöser in der Pause fallen in ihn), der Nachlauf selbst plant keinen weiteren, solange
 * kein neuer Auslöser kommt – also weiterhin höchstens ein Abgleich je Pause, keine Schleife und kein Dauerfeuer.
 *
 * @param autoZeitAus liest `AUTO_TIME == 0`; `null` = nicht lesbar (dann nichts tun).
 * @param imSoll steht `auto_time` im wirksamen Soll? (Lesefehler ⇒ `false`, der 6-h-Takt bleibt der Rückweg.)
 * @param abgleich Soll-Abgleich (`Abgleichlauf.laufen`).
 * @param nachholen führt die Aufgabe nach `ms` auf dem Strang aus (`Handler.postDelayed` + `Strang.einreihen`).
 * @param log Logzeile (Standard: Logcat `VigilAutozeit`; Tests ohne Android-Laufzeit geben einen eigenen).
 */
class Autozeitwache(
    private val autoZeitAus: () -> Boolean?,
    private val imSoll: () -> Boolean,
    private val abgleich: () -> Abgleichbericht,
    private val uhr: Uhr,
    private val nachholen: (ms: Long, aufgabe: () -> Unit) -> Unit,
    private val pauseMs: Long = PAUSE_MS,
    private val log: (String) -> Unit = { Log.i(TAG, it) },
) : Signalleser {
    private var letzterAbgleichMs: Long? = null

    /** C-1: ein in die Pause gefallener Auslöser wartet auf seinen Nachlauf (höchstens einer). */
    private var nachlaufGeplant = false

    override fun empfangen(e: Systemereignis) {
        if (e.signal != Signal.AUTO_ZEIT) return
        bearbeiten()?.let(log)
    }

    /** Bewerten und ggf. den Abgleich anstoßen; liefert die Logzeile (`null` = nichts zu tun). */
    @Suppress("ReturnCount") // jede Bedingung (Wert, Soll, Pause) endet mit eigenem Ergebnis
    fun bearbeiten(): String? {
        if (runCatching(autoZeitAus).getOrNull() != true) return null
        if (!runCatching(imSoll).getOrDefault(false)) return null
        val jetzt = uhr.laufMs()
        val zuletzt = letzterAbgleichMs
        if (zuletzt != null && jetzt - zuletzt in 0 until pauseMs) return nachlaufPlanen(pauseMs - (jetzt - zuletzt))
        letzterAbgleichMs = jetzt
        val ergebnis = runCatching(abgleich).fold(
            onSuccess = { b -> b.ausfall?.let { "Ausfall ($it)" } ?: "abweichend=${b.befund?.abweichend?.size ?: 0}" },
            onFailure = { "Ausnahme ${it.javaClass.simpleName}" },
        )
        return "automatische Zeit aus, im Soll – Soll-Abgleich: $ergebnis"
    }

    /** C-1: den verworfenen Auslöser nach Ablauf der Pause einmal erneut bewerten (nie mehr als einer offen). */
    private fun nachlaufPlanen(restMs: Long): String {
        if (nachlaufGeplant) return "automatische Zeit aus – Abgleich lief eben erst, Nachlauf steht schon aus"
        nachlaufGeplant = true
        val geplant = runCatching {
            nachholen(restMs) {
                nachlaufGeplant = false
                bearbeiten()?.let { log("Nachlauf: $it") }
            }
        }
        if (geplant.isFailure) nachlaufGeplant = false
        return if (geplant.isSuccess) {
            "automatische Zeit aus – Abgleich lief eben erst, Nachlauf in $restMs ms"
        } else {
            "automatische Zeit aus – Abgleich lief eben erst, Nachlauf nicht planbar"
        }
    }

    companion object {
        /** 1 s: fasst mehrfache Rückrufe einer Änderung zusammen; erneutes Abschalten holt der Nachlauf nach (C-1). */
        const val PAUSE_MS: Long = 1_000L
        private const val TAG = "VigilAutozeit"
    }
}

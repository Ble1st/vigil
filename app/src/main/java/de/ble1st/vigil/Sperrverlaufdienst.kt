package de.ble1st.vigil

import android.content.Context
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.kern.auswertung.Sperrlage
import de.ble1st.vigil.kern.auswertung.Sperrverlaeufe
import de.ble1st.vigil.kern.auswertung.Sperrverlauf
import de.ble1st.vigil.kern.auswertung.Sperrzuordnung
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.waechter.SperrzustandLeser

/**
 * **F-Netzprotokoll-Auswertung (1.1.0): der Sperrverlauf** (`waechter/sperrverlauf.json`, ≤ 48 h) – als
 * [Signalleser] hinter `Netzdienst.leser` (Bildschirm aus/an, Entsperren, Zeitumstellung; nur Signale, kein Takt),
 * **nur solange die Auswertung wirksam ist** (`network_logging` im Soll und „Domains aufzeichnen“ an; höchstens alle
 * [AKTIV_MS] neu gelesen). Der Netzprotokoll-Wächter fragt beim Stapel [zuordnung]: „war das Gerät zum Zeitpunkt t
 * gesperrt?“.
 *
 * **Prozessgrenzen:** beim ersten Gebrauch in einem Prozess endet ein gespeicherter offener Abschnitt bei seiner
 * letzten Bestätigung (die Zeit, in der Vigil nicht lief, ist unklar), und ein neuer beginnt mit der jetzt gelesenen
 * Lage. Jeder Stapel bestätigt den offenen Abschnitt bis „jetzt“ (der Prozess lief seit dessen Beginn). Lücken füllt
 * die Entsperr-Chronik, wenn `security_logging` an ist ([Sperrzuordnung]).
 */
class Sperrverlaufdienst(private val d: Dienste, app: Context) : Signalleser {
    private val lage = SperrzustandLeser(app)
    private var begonnen = false
    private var aktiv = false
    private var aktivGelesen = Long.MIN_VALUE

    /** Wirksam? Höchstens alle [AKTIV_MS] aus Soll und Schalter gelesen (die Signale kommen oft). */
    @Synchronized
    fun aktiv(neuLesen: Boolean = false): Boolean {
        val jetzt = SystemClock.elapsedRealtime()
        if (neuLesen || aktivGelesen == Long.MIN_VALUE || jetzt - aktivGelesen >= AKTIV_MS) {
            aktiv = runCatching { d.netz.verkehr.bereitschaft()?.aktiv == true }.getOrDefault(false)
            aktivGelesen = jetzt
            if (!aktiv) begonnen = false
        }
        return aktiv
    }

    override fun empfangen(e: Systemereignis) {
        if (e.signal !in SIGNALE || !aktiv()) return
        runCatching { aufnehmen(e) }.onFailure { Log.w(TAG, "Sperrverlauf: ${it.javaClass.simpleName}") }
    }

    @Synchronized
    private fun aufnehmen(e: Systemereignis) {
        val t = e.wandMs
        d.daten.sperrverlauf.aendern(d.uhr.wandMs()) { alt ->
            val v = begonnen(alt)
            when (e.signal) {
                Signal.BILDSCHIRM_AUS -> Sperrverlaeufe.bildschirmAus(v, t, lage.gesperrt())
                Signal.BILDSCHIRM_AN -> Sperrverlaeufe.bildschirmAn(v, t, lage.gesperrt())
                Signal.ENTSPERRT -> Sperrverlaeufe.entsperrt(v, t, lage.sicher())
                // Uhr verstellt: was vorher gemessen wurde, passt nicht mehr zur neuen Zeit – neu beginnen.
                Signal.ZEIT_GEAENDERT -> Sperrverlaeufe.beginnen(v, jetztLage(), t)
                else -> v
            }
        }.onFailure { Log.w(TAG, "Sperrverlauf nicht schreibbar: ${it.javaClass.simpleName}") }
    }

    /** Erster Gebrauch in diesem Prozess: offenen Abschnitt schließen, mit der Lage jetzt beginnen. */
    private fun begonnen(v: Sperrverlauf): Sperrverlauf {
        if (begonnen) return v
        begonnen = true
        return Sperrverlaeufe.beginnen(v, jetztLage(), d.uhr.wandMs())
    }

    /** Lage jetzt: gesperrt, Bildschirm aus (unbestätigt) oder entsperrt; `null` = nicht lesbar. */
    private fun jetztLage(): Sperrlage? = when {
        lage.gesperrt() == true -> Sperrlage.GESPERRT
        lage.gesperrt() == null -> null
        lage.bildschirmAn() == false -> Sperrlage.VORLAEUFIG
        else -> Sperrlage.ENTSPERRT
    }

    /**
     * Für den Stapel (Strang): den offenen Abschnitt bis jetzt bestätigen und die Zuordnung aus Verlauf und
     * Entsperr-Chronik liefern. Ohne lesbaren Verlauf ist alles unklar (zählt nicht).
     */
    @Synchronized
    @Suppress("ReturnCount") // inaktiv, Verlauf unlesbar, Zuordnung
    fun zuordnung(): Sperrzuordnung {
        if (!aktiv(neuLesen = true)) return Sperrzuordnung.UNKLAR
        val jetzt = d.uhr.wandMs()
        val v = d.daten.sperrverlauf.aendern(jetzt) { Sperrverlaeufe.bestaetigen(begonnen(it), jetzt, lage.gesperrt()) }
            .getOrNull() ?: return Sperrzuordnung.UNKLAR
        return Sperrzuordnung(v, d.daten.entsperrungen.lesen().getOrNull().orEmpty())
    }

    /** Debug/Log. */
    override fun toString(): String = "Sperrverlaufdienst(aktiv=$aktiv, begonnen=$begonnen, " +
        "gesperrt=${lage.gesperrt()}, sicher=${lage.sicher()}, bildschirmAn=${lage.bildschirmAn()})"

    private companion object {
        const val TAG = "Vigil"
        const val AKTIV_MS = 10 * 60_000L
        val SIGNALE = setOf(Signal.BILDSCHIRM_AUS, Signal.BILDSCHIRM_AN, Signal.ENTSPERRT, Signal.ZEIT_GEAENDERT)
    }
}

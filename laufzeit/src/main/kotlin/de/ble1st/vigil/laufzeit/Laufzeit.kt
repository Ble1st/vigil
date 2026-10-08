package de.ble1st.vigil.laufzeit

import android.util.Log
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.laufzeit.anker.Verteiler
import de.ble1st.vigil.laufzeit.boot.Bootabgleich
import de.ble1st.vigil.laufzeit.boot.Schrittausgang
import de.ble1st.vigil.laufzeit.takt.Abgleichlauf
import de.ble1st.vigil.laufzeit.takt.Kettenwaechter

/** Die Wächter und Abläufe der Takte, gebündelt (gebaut von `:app/Dienste`). */
class Taktwaechter(val abgleich: Abgleichlauf, val kette: Kettenwaechter, val flutAbschliessen: () -> Unit)

/** Gesundheit, Takt-Wächter und Boot-Abgleich (gebaut von `:app/Dienste`). */
class Ablaeufe(val gesundheit: Gesundheit, val takt: Taktwaechter, val bootabgleich: Bootabgleich)

/**
 * Die Laufzeit-Bausteine eines Prozesses (Plan §2.2 `:laufzeit`), gebaut von `:app/Dienste` (Verdrahtung von Hand):
 * der eine [strang], der [verteiler] der System-Signale und die [ablaeufe] (Wächter-Gesundheit, Takte,
 * Boot-Abgleich; erst beim ersten Gebrauch gebaut). Anker, Device-Admin-Empfänger, Boot-Empfänger und Worker
 * erreichen sie über [LaufzeitWirt]. Alle Läufe hier **auf dem Strang** aufrufen (Worker: `strang.warten`).
 */
class Laufzeit(val strang: VigilStrang, val verteiler: Verteiler, bauen: () -> Ablaeufe) {
    val ablaeufe: Ablaeufe by lazy(bauen)

    /** Zuletzt gelaufener Boot-Abgleich (Debug). */
    @Volatile
    var letzterBoot: List<Schrittausgang> = emptyList()
        private set

    /**
     * 6-h-Lauf (Plan §2.8): Soll-Abgleich (#21), Kettenprüfung (#22), offene Flutschutz-Zusammenfassungen. Hooks:
     * Nachholung der Wächter-Grundlinien (M4 Dl. 2/3), Termin-Selbstheilung (M5).
     */
    fun sechsStunden(): String {
        val t = ablaeufe.takt
        val a = t.abgleich.laufen()
        val k = t.kette.laufen()
        runCatching(t.flutAbschliessen)
        val abgleich = a.ausfall?.let { "Ausfall ($it)" }
            ?: "abweichend=${a.befund?.abweichend?.size ?: 0} unlesbar=${a.befund?.unlesbar?.size ?: 0}"
        return "Soll-Abgleich $abgleich; Kette ${k.javaClass.simpleName}; Grundlinien: ab Dl. 2/3; Termine: ab M5"
    }

    /** 24-h-Lauf: Hook Berechtigungs-Wächter (M4 Dl. 3), Auto-Revoke-Zustand (M6, E-17). */
    fun tagesLauf(): String = hook(TAGESLAUF)

    /** 7-d-Lauf: Hook Wochenbericht und Export-Erinnerung (M6). */
    fun wochenLauf(): String = hook(WOCHENLAUF)

    /** Boot-Abgleich (#49) mit Anlass „Neustart“ oder „App-Update“. */
    fun boot(anlass: String): String {
        letzterBoot = ablaeufe.bootabgleich.laufen(anlass)
        val gescheitert = letzterBoot.count { it.ergebnis.isFailure }
        return "nach $anlass: ${letzterBoot.size} Schritte, $gescheitert gescheitert"
    }

    private fun hook(text: String): String {
        Log.i(TAG, text)
        return text
    }

    private companion object {
        const val TAG = "VigilTakt"
        const val TAGESLAUF = "Berechtigungs-Wächter: ab Dl. 3; Auto-Revoke: ab M6"
        const val WOCHENLAUF = "Wochenbericht und Export-Erinnerung: ab M6"
    }
}

/** Die Application stellt die [Laufzeit] bereit (wie `KachelWirt`). */
interface LaufzeitWirt {
    val laufzeit: Laufzeit
}

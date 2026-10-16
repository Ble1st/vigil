package de.ble1st.vigil.laufzeit.takt

import android.util.Log
import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.anker.RichtlinienEmpfaenger
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.Systemereignis

/**
 * **N14 Sofort-Abgleich nach einem Rückruf der Policy-Engine** (auf dem Strang, angemeldet am Verteiler): Meldet
 * Android, dass eine von Vigil gesetzte Richtlinie überstimmt oder aufgehoben wurde (`onPolicyChanged`) oder ein
 * Setzen scheiterte (`onPolicySetResult` ≠ `RESULT_POLICY_SET`), schreibt der Lauf eine **Zustandszeile** des
 * Soll-Abgleichs (Policy-Identifier und Grund, keine Nutzerdaten) und stößt sofort den **Soll-Abgleich** (#21) an
 * statt erst im 6-h-Takt. Die Meldung an den Nutzer ist dessen `SOLL_ABWEICHUNG` (WARNUNG, mit den Katalog-IDs) –
 * keine neue Ereignisart, und ein Rückruf allein (ohne rückgelesene Abweichung) erzeugt keine Warnung.
 *
 * Erfolgsrückrufe (`RESULT_POLICY_SET`, auch bei jedem eigenen Setzen) bleiben ohne Zeile. Gegen Schleifen (der
 * Abgleich setzt, das Setzen scheitert, der Rückruf kommt wieder): dieselbe Art/Richtlinie/Code-Kombination höchstens
 * einmal je [sperrfristMs], und der Abgleich höchstens einmal je [pauseMs] (Laufuhr).
 *
 * **Eigene Änderungen** (B-7): ein „aufgehoben“-Rückruf zu einer Richtlinie, die Vigil selbst binnen
 * [EigeneRichtlinien.FRIST_MS] geändert hat ([eigen]), ist das Echo der eigenen Rücknahme (z. B. Diebstahl-Sperre
 * zurückgenommen) – keine Zeile, kein Abgleich, nur gezählt (Logzeile mit Zähler). Konflikte und Ablehnungen bleiben
 * auch bei eigener Änderung sichtbar: sie heißen, dass Vigils Wert **nicht** gilt.
 *
 * @param abgleich Soll-Abgleich (`Abgleichlauf.laufen`).
 * @param eigen hat Vigil diese Richtlinie eben selbst geändert? ([EigeneRichtlinien.eigen]; Standard: nie).
 */
class Richtlinienrueckruf(
    private val abgleich: () -> Abgleichbericht,
    private val befund: (Waechterbefund) -> Unit,
    private val uhr: Uhr,
    private val sperrfristMs: Long = SPERRFRIST_MS,
    private val pauseMs: Long = PAUSE_MS,
    private val eigen: (String) -> Boolean = { false },
) : Signalleser {
    private val gesehen = HashMap<String, Long>()

    /** Wie viele Echos eigener Änderungen still blieben (B-7; nur Log und Debug). */
    var eigeneUnterdrueckt: Int = 0
        private set
    private var letzterAbgleichMs: Long? = null

    override fun empfangen(e: Systemereignis) {
        if (e.signal != Signal.RICHTLINIE) return
        bearbeiten(e)?.let { Log.i(TAG, it) }
    }

    /** Bewerten, Zeile schreiben, Abgleich anstoßen; liefert die Logzeile (`null` = nichts zu tun). */
    fun bearbeiten(e: Systemereignis): String? {
        val art = e.zusatz[RichtlinienEmpfaenger.ART].orEmpty()
        val name = e.zusatz[RichtlinienEmpfaenger.RICHTLINIE] ?: "?"
        val code = e.zusatz[RichtlinienEmpfaenger.ERGEBNIS_CODE]?.toIntOrNull() ?: RichtlinienEmpfaenger.UNBEKANNT
        return grund(art, code)?.let { g ->
            if (code == RichtlinienEmpfaenger.AUFGEHOBEN && runCatching { eigen(name) }.getOrDefault(false)) {
                eigeneUnterdrueckt++
                "Richtlinie $name $g – eigene Änderung, keine Zeile ($eigeneUnterdrueckt bisher)"
            } else {
                melden(e, "$art|$name|$code", "Richtlinie $name $g")
            }
        }
    }

    private fun melden(e: Systemereignis, schluessel: String, was: String): String {
        val jetzt = uhr.laufMs()
        val zuletzt = gesehen[schluessel]
        if (zuletzt != null && jetzt - zuletzt in 0 until sperrfristMs) return "$was (entprellt)"
        gesehen[schluessel] = jetzt
        val text = "Android meldet: $was"
        befund(Waechterbefund(Waechter.SOLL_ABGLEICH.titel, Befundart.ZUSTAND, text, e.wandMs, e.laufMs))
        val frei = letzterAbgleichMs?.let { jetzt - it !in 0 until pauseMs } ?: true
        return if (frei) "$text; Soll-Abgleich: ${abgleichen(jetzt)}" else "$text; Abgleich lief eben erst"
    }

    private fun abgleichen(jetzt: Long): String {
        letzterAbgleichMs = jetzt
        return runCatching(abgleich).fold(
            onSuccess = { b -> b.ausfall?.let { "Ausfall ($it)" } ?: "abweichend=${b.befund?.abweichend?.size ?: 0}" },
            onFailure = { "Ausnahme ${it.javaClass.simpleName}" },
        )
    }

    companion object {
        const val SPERRFRIST_MS: Long = 30 * 60_000L
        const val PAUSE_MS: Long = 60_000L
        private const val TAG = "VigilRichtlinie"
        private const val UEBERSTIMMT = "von einer anderen Stelle überstimmt"
        private const val VORRANG = "abgelehnt: eine andere Stelle hat Vorrang"

        /** Grund als Text; `null` = Erfolg (Wert von Vigil gilt), keine Zeile. */
        fun grund(art: String, code: Int): String? {
            val geaendert = art == RichtlinienEmpfaenger.GEAENDERT
            return when (code) {
                RichtlinienEmpfaenger.GESETZT -> null
                RichtlinienEmpfaenger.AUFGEHOBEN -> "aufgehoben"
                RichtlinienEmpfaenger.KONFLIKT -> if (geaendert) UEBERSTIMMT else VORRANG
                RichtlinienEmpfaenger.SPEICHERGRENZE -> "abgelehnt: Speichergrenze erreicht"
                RichtlinienEmpfaenger.HARDWAREGRENZE -> "abgelehnt: vom Gerät nicht unterstützt"
                else -> if (geaendert) "geändert (Grund $code)" else "nicht gesetzt (Grund $code)"
            }
        }
    }
}

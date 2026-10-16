package de.ble1st.vigil

import android.content.Context
import android.util.Log
import de.ble1st.vigil.geraet.AndroidLeihnutzer
import de.ble1st.vigil.kern.nutzer.Leihnutzerergebnis
import de.ble1st.vigil.kern.nutzer.Leihnutzerstart
import de.ble1st.vigil.kern.nutzer.Nutzerlage
import de.ble1st.vigil.kern.sicherheit.Pinantwort

/**
 * **Leihnutzer** über die [Dienste] (im Hauptnutzer, Device Owner): Lage für die Seite, Start mit frischer PIN im
 * selben Vorgang (`Nachweisstelle.mitPin`). Die Regeln stehen in `kern/nutzer` ([Leihnutzerstart]), die Systemaufrufe
 * in `:geraet/AndroidLeihnutzer`. Auf dem Strang aufrufen.
 *
 * [erwartet]: `onUserAdded` (W-11, [Nutzerbetrieb]) meldet sonst jeden neuen Nutzer als GEFAHR – den eigenen, eben mit
 * PIN angelegten Leihnutzer nimmt es binnen [ERWARTET_MS] als Hinweis (Protokoll) statt Alarm.
 */
class Leihnutzerdienst(private val d: Dienste, app: Context) {
    private val geraet = AndroidLeihnutzer(app)

    @Volatile
    private var erwartetLaufMs: Long? = null

    private val start = Leihnutzerstart(
        geraet,
        d.uhr,
        ergaenzen = { l -> ergaenzen(l) },
        melden = { e -> d.verteiler.ereignis(e) },
    )

    /** Lage für die Seite „Leihnutzer“ (nie eine Ausnahme; unlesbar ⇒ `null`-Felder). */
    fun lage(): Nutzerlage = start.lage()

    /** PIN prüfen, nur bei Erfolg starten; [ergebnis] ist `null`, wenn die PIN nicht bestanden ist. */
    fun startenMitPin(pin: CharArray, name: String): Pair<Pinantwort, Leihnutzerergebnis?> {
        var ergebnis: Leihnutzerergebnis? = null
        val a = d.nachweis.mitPin(pin) {
            // Vor dem Anlegen merken: `onUserAdded` kommt danach auf demselben Strang an.
            erwartetLaufMs = d.uhr.laufMs()
            ergebnis = start.starten(name)
            Log.i(TAG, "Leihnutzer: ${ergebnis?.javaClass?.simpleName}")
        }
        return a to ergebnis
    }

    /** Kam ein neuer Nutzer eben aus Vigils eigenem Start? Verbraucht die Erwartung (einmal je Start). */
    fun erwartet(): Boolean {
        val seit = erwartetLaufMs ?: return false
        erwartetLaufMs = null
        val jetzt = d.uhr.laufMs()
        return jetzt >= seit && jetzt - seit <= ERWARTET_MS
    }

    private fun ergaenzen(l: Nutzerlage): Nutzerlage {
        val soll = runCatching { d.daten.soll.lesen() }.getOrNull()
        return l.copy(
            kioskAktiv = d.daten.kiosk.lesen().getOrNull()?.aktiv,
            addUserImSoll = soll?.ids?.any { it.wert == ADD_USER },
        )
    }

    private companion object {
        const val TAG = "Vigil"
        const val ADD_USER = "add_user"
        const val ERWARTET_MS = 2 * 60_000L
    }
}

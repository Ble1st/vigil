package de.ble1st.vigil

import android.util.Log
import de.ble1st.vigil.kern.auswertung.Entsperrchronik
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.waechter.Sicherheitslogablage
import de.ble1st.vigil.kern.waechter.Sicherheitslogeintrag
import de.ble1st.vigil.ui.protokoll.Entsperrlage

/**
 * **Entsperr-Chronik** (Auswerter des Sicherheitsprotokolls #9): hängt sich an die **Ablage** des Wächters
 * `SICHERHEITSPROTOKOLL` ([ablage]) statt an den Wächter selbst – alles, was der Wächter sichert (laufend und vor
 * dem Neustart, #10), läuft so auch durch die Chronik; die Tag → Stufe-Tabelle und der Wächter bleiben unberührt,
 * es gibt kein neues Ereignis. Ein Fehler der Chronik reicht nie in den Wächterlauf hinein.
 */
class Entsperrdienst(private val d: Dienste) {
    /** Die Ablage des Wächters, ergänzt um die Chronik: erst sichern (wie bisher), dann die Keyguard-Tags zählen. */
    fun ablage(innen: Sicherheitslogablage): Sicherheitslogablage = object : Sicherheitslogablage by innen {
        override fun anhaengen(neu: List<Sicherheitslogeintrag>, wandMs: Long): Result<Int> {
            val r = innen.anhaengen(neu, wandMs)
            runCatching { aufnehmen(neu) }
                .onSuccess { if (it.isNotEmpty()) Log.i(TAG, it) }
                .onFailure { Log.w(TAG, "Entsperr-Chronik: ${it.javaClass.simpleName}") }
            return r
        }
    }

    /** Keyguard-Tags aus [eintraege] aufnehmen; leer = nichts Passendes. Auch der Debug-Befehl nutzt diesen Weg. */
    fun aufnehmen(eintraege: List<Sicherheitslogeintrag>): String {
        val neu = eintraege.mapNotNull(Entsperrchronik::aus)
        if (neu.isEmpty()) return ""
        val n = d.daten.entsperrungen.aufnehmen(neu, d.uhr.wandMs())
        return "Entsperr-Chronik: ${neu.size} Keyguard-Einträge, jetzt ${n.getOrNull() ?: "?"} gespeichert"
    }

    fun lage(): Entsperrlage = Entsperrlage(
        imSoll = runCatching { SICHERHEITSPROTOKOLL_ID in d.daten.soll.lesen().ids }.getOrNull(),
        eintraege = d.daten.entsperrungen.lesen().getOrNull(),
    )

    private companion object {
        const val TAG = "Vigil"
        val SICHERHEITSPROTOKOLL_ID = KatalogId("security_logging")
    }
}

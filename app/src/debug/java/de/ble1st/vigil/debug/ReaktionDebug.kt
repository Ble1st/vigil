package de.ble1st.vigil.debug

import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle

/**
 * **Nur Debug-Build:** `reaktion_setzen --es art <ART> --es aktionen "MELDEN,SPERREN" [--es id <katalogId>]
 * [--ez standard true]` (E-13, M5 Dl. 3) – `Auftrag.Reaktionswahl` mit Herkunft OBERFLAECHE durch den **echten**
 * Änderungspfad; verlangt er den frischen Nachweis, simuliert der Empfänger die PIN (wie `setzen`, Zeile `versuch=2`).
 * `standard true` stellt die Standardbelegung wieder her. `RICHTLINIE_EIN` braucht `--es id`. Ergebnis: `AUSGEFUEHRT`
 * bzw. `VERWEIGERT grund=…` (außerhalb der erlaubten Menge, E-81 bei `NOTFALL_PIN`), danach die gespeicherte Zeile.
 */
class ReaktionDebug(private val d: Dienste) {
    fun setzen(i: Intent) {
        val art = Ereignisart.valueOf(requireNotNull(i.getStringExtra("art")) { "--es art <ART> fehlt" })
        val reaktionen = if (i.getBooleanExtra("standard", false)) {
            Reaktionstabelle.standard(art)
        } else {
            val id = i.getStringExtra("id")?.let(::KatalogId)
            requireNotNull(i.getStringExtra("aktionen")) { "--es aktionen \"MELDEN,SPERREN\" fehlt" }
                .split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .map { a -> Aktion.valueOf(a) }
                .map { a -> if (a == Aktion.RICHTLINIE_EIN) Reaktion(a, id) else Reaktion(a) }
                .toSet()
        }
        val auftrag = Auftrag.Reaktionswahl(art, reaktionen, Herkunft.OBERFLAECHE)
        var freigabe = Freigabe.KEINE
        for (versuch in 1..VERSUCHE) {
            val r = d.aenderungen.ausfuehren(auftrag, freigabe, d.fakten)
            Log.i(TAG, "reaktion_setzen $art ${reaktionen.map { it.toString() }.sorted()} versuch=$versuch: ${text(r)}")
            if (r !is Ergebnis.BrauchtFrischePin) break
            d.frischePin.bestaetigt()
            freigabe = freigabe.copy(nachweis = d.frischePin.nachweis(r.ids, auftrag))
        }
        val jetzt = d.daten.reaktionen.lesen()
        Log.i(TAG, "reaktion_setzen $art jetzt=${jetzt.fuer(art).map { it.toString() }.sorted()} " +
            "eigen=${art in jetzt.je} erlaubt=${Reaktionstabelle.erlaubt(art).sorted()}")
    }

    private fun text(r: Ergebnis): String = when (r) {
        is Ergebnis.Ausgefuehrt -> if (r.abbruch == null) "AUSGEFUEHRT" else "TEILABBRUCH ${r.abbruch}"
        is Ergebnis.Verweigert -> "VERWEIGERT grund=${r.grund} codes=${r.codes}"
        is Ergebnis.BrauchtFrischePin -> "BRAUCHT_FRISCHE_PIN"
        is Ergebnis.Abgebrochen -> "ABGEBROCHEN grund=${r.grund}"
        else -> r.javaClass.simpleName
    }

    private companion object {
        const val TAG = "VigilDebug"
        const val VERSUCHE = 2
    }
}

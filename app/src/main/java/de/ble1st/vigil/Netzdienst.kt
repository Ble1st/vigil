package de.ble1st.vigil

import android.content.Context
import android.util.Log
import de.ble1st.vigil.geraet.Netzprotokolle
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.protokoll.Netzprotokoll
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Signalleser
import de.ble1st.vigil.laufzeit.anker.VigilAdminEmpfaenger
import de.ble1st.vigil.ui.protokoll.Netzlage

/**
 * **Netzprotokoll #58 (E-14)**: Experte `network_logging`, Standard aus (Maßnahme `setNetworkLoggingEnabled` über den
 * Änderungspfad). `onNetworkLogsAvailable` reiht nur ein (Signal `NETZPROTOKOLL` mit Batch-Token); auf dem Strang holt
 * [leser] den Stapel genau einmal (`:geraet/Netzprotokolle`) und legt Metadaten ohne Nutzdaten ab. Aufbewahrung
 * **≤ 7 Tage**: Bereinigung bei jedem Abruf und im Tageslauf. Keine Ereignisse. Jeder Stapel geht zusätzlich an den
 * Auswerter [verkehr] (Domains je App, eigene Datei, eigenes Fenster von 30 Tagen).
 */
class Netzdienst(private val d: Dienste, app: Context) {
    private val geraet = Netzprotokolle(app)

    /** Auswerter „Netzverkehr“ (Seite Netzverkehr): bekommt jeden abgeholten Stapel. */
    val verkehr: Netzverkehrdienst = Netzverkehrdienst(d, app)

    /** Am Verteiler angemeldet: nur `NETZPROTOKOLL`. */
    val leser: Signalleser = Signalleser { e ->
        if (e.signal == Signal.NETZPROTOKOLL) {
            val token = e.zusatz[VigilAdminEmpfaenger.NETZ_TOKEN]?.toLongOrNull()
            Log.i(TAG, if (token == null) "Netzprotokoll: ohne Batch-Token" else abholen(token))
        }
    }

    /** Stapel [token] abholen und ablegen (bereinigt dabei); liefert eine Logzeile. */
    fun abholen(token: Long): String {
        val neu = runCatching { geraet.abholen(token) }
            .onFailure { Log.w(TAG, "Netzprotokoll nicht abrufbar: ${it.javaClass.simpleName}") }.getOrNull()
            ?: return "Netzprotokoll: Stapel $token nicht lieferbar"
        val n = d.daten.netzprotokoll.anhaengen(neu, d.uhr.wandMs()).getOrNull()
        val auswertung = runCatching { verkehr.aufnehmen(neu) }.getOrElse { "Netzverkehr: ${it.javaClass.simpleName}" }
        return "Netzprotokoll: ${neu.size} Ereignisse aus Stapel $token übernommen, jetzt ${n ?: "?"} Einträge; " +
            auswertung
    }

    /** Tageslauf: alles älter als 7 Tage entfernen. */
    fun bereinigen(): String {
        val weg = d.daten.netzprotokoll.bereinigen(d.uhr.wandMs())
        return "Netzprotokoll bereinigt: ${weg.getOrNull()?.let { "$it entfernt" } ?: "nicht lesbar"}"
    }

    /** Anzeige (Seite Sicherheitsprotokoll): an/aus laut Gerät, Zahl, Größe, die letzten [LETZTE] Einträge. */
    fun lage(): Netzlage {
        val alle = d.daten.netzprotokoll.eintraege()
        return Netzlage(
            an = runCatching { d.geraet.ist(NETZPROTOKOLL_ID) }.getOrNull(),
            eintraege = alle.sumOf { it.anzahl },
            zeilen = alle.size,
            bytes = d.daten.netzprotokoll.bytes(),
            letzte = alle.takeLast(LETZTE).asReversed(),
            aufbewahrungTage = Netzprotokoll.AUFBEWAHRUNG_TAGE,
        )
    }

    companion object {
        private const val TAG = "Vigil"
        private const val LETZTE = 20
        val NETZPROTOKOLL_ID: KatalogId = KatalogId("network_logging")
    }
}

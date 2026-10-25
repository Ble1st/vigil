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
 * **≤ 7 Tage**: Bereinigung bei jedem Abruf und im Tageslauf. Das Netzprotokoll selbst erzeugt keine Ereignisse. Jeder
 * Stapel geht zusätzlich an den Auswerter [verkehr] (Domains je App, eigene Datei, eigenes Fenster von 30 Tagen) und
 * von dort – **F-Netzprotokoll-Auswertung (1.1.0)** – an den Wächter `NETZ_AUSWERTUNG` (dieselbe Stelle, kein zweiter
 * Abruf; die Adressen und Ports des Stapels vergleicht er nur im Speicher).
 */
class Netzdienst(private val d: Dienste, app: Context) {
    private val geraet = Netzprotokolle(app)

    /** Auswerter „Netzverkehr“ (Seite Netzverkehr): bekommt jeden abgeholten Stapel. */
    val verkehr: Netzverkehrdienst = Netzverkehrdienst(d, app)

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** Sperrverlauf für die Zuordnung „war das Gerät zum Zeitpunkt t gesperrt?“
     * (Stapel kommen bis zu ~1,5 h verspätet); bekommt die Signale über [leser] und wählt selbst aus (Bildschirm,
     * Entsperren, Zeit – nur bei wirksamer Auswertung).
     */
    val sperrverlauf: Sperrverlaufdienst = Sperrverlaufdienst(d, app)

    /** Am Verteiler angemeldet: `NETZPROTOKOLL`, dazu die Signale des [sperrverlauf]. */
    val leser: Signalleser = Signalleser { e ->
        sperrverlauf.empfangen(e)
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

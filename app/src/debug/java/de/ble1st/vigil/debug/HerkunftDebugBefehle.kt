package de.ble1st.vigil.debug

import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.waechter.Bluetoothkennung
import de.ble1st.vigil.kern.waechter.Scanergebnis
import de.ble1st.vigil.kern.waechter.Trackerbilanz
import de.ble1st.vigil.kern.waechter.Trackerliste
import de.ble1st.vigil.kern.waechter.Trackerscan
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.waechter.ApkTrackerScanner
import de.ble1st.vigil.waechter.AppLeser
import de.ble1st.vigil.waechter.BluetoothLeser
import java.io.File

/**
 * **Nur Debug-Build** – Befehle zu Installer-Herkunft, Bluetooth-Kopplung und Tracker-Scan (16.10.2026), über den
 * [WaechterDebugReceiver] (DUMP, adb-Shell), auf dem Strang:
 *
 * * `grundlinie_zuruecksetzen --es id <WAECHTER>` – die Grundlinie dieses Wächters entfernen (nächster Lauf setzt sie
 *   neu, ohne Ereignisse);
 * * `installer_bestaetigen --es paket <pkg>` – Herkunft einer App als bekannt bestätigen (**hier ohne PIN**; in
 *   `src/main` nur `Dienste.eintragBestaetigen` mit frischer PIN);
 * * `tracker_scan --es paket <pkg>` – eine App direkt scannen (ohne Zwischenspeicher, ohne Ereignis), Treffer loggen;
 * * `tracker_bilanz` – Zwischenspeicher des Tracker-Scans zusammengefasst;
 * * `bt_lesen` – gekoppelte Geräte: Anzahl und Kurzkennungen (nie Adresse oder Name);
 * * `simulieren --es art <EREIGNISART>` – ein Simulator-Fall (wie die Simulator-Seite).
 */
internal class HerkunftDebugBefehle(private val context: Context, private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "grundlinie_zuruecksetzen" -> zuruecksetzen(i.getStringExtra("id"))
            "installer_bestaetigen" -> bestaetigen(requireNotNull(i.getStringExtra("paket")) { "--es paket fehlt" })
            "tracker_scan" -> scan(requireNotNull(i.getStringExtra("paket")) { "--es paket fehlt" })
            "tracker_bilanz" -> bilanz()
            "bt_lesen" -> bluetooth()
            "simulieren" -> simulieren(requireNotNull(i.getStringExtra("art")) { "--es art fehlt" })
        }
    }

    private fun zuruecksetzen(id: String?) {
        val w = Waechter.valueOf(requireNotNull(id) { "--es id <WAECHTER> fehlt" }.uppercase())
        val ok = d.daten.grundlinien.schreiben(d.daten.grundlinien.lesen().ohne(w)).isSuccess
        Log.i(TAG, "grundlinie_zuruecksetzen ${w.name}: $ok (nächster Lauf setzt sie neu)")
    }

    private fun bestaetigen(paket: String) {
        val ok = d.waechter.bestaetigen(Waechter.INSTALLER_HERKUNFT, paket, OHNE_PIN)
        Log.i(TAG, "installer_bestaetigen $paket ($OHNE_PIN): $ok")
    }

    private fun scan(paket: String) {
        val app = AppLeser(context).lesen()?.firstOrNull { it.paket == paket }
        if (app == null) {
            Log.w(TAG, "tracker_scan $paket: App nicht gefunden")
            return
        }
        val start = d.uhr.laufMs()
        val r = ApkTrackerScanner().scannen(app, start + Trackerscan.EINZEL_MS)
        val dauer = d.uhr.laufMs() - start
        val apk = app.apks.sumOf { File(it).length() }
        Log.i(TAG, "tracker_scan $paket: $r in $dauer ms, APKs ${app.apks.size} ($apk Bytes)")
        if (r is Scanergebnis.Gefunden) {
            r.ids.mapNotNull(Trackerliste::zu).forEach { s ->
                Log.i(TAG, "tracker_scan $paket: ${s.id} = ${s.name} (${s.kategorie.titel})")
            }
        }
    }

    private fun bilanz() {
        val g = d.daten.grundlinien.lesen().von(Waechter.TRACKER_SCAN)
        Log.i(TAG, "tracker_bilanz: ${g?.let { Trackerbilanz.aus(it).text } ?: "keine Grundlinie"}")
    }

    private fun bluetooth() {
        val lage = BluetoothLeser(context).lesen()
        val kurz = lage?.adressen?.map { Bluetoothkennung.kurz(Bluetoothkennung.schluessel(it)) }
        Log.i(TAG, "bt_lesen: ${lage ?: "nicht lesbar (Recht?)"} kennungen=${kurz ?: "-"}")
    }

    private fun simulieren(art: String) {
        Log.i(TAG, Simulator(context, d).ausloesen(Ereignisart.valueOf(art.uppercase())))
    }

    companion object {
        private const val TAG = "VigilDebug"
        private const val OHNE_PIN = "Debug, ohne PIN"

        val BEFEHLE: Set<String> = setOf(
            "grundlinie_zuruecksetzen", "installer_bestaetigen", "tracker_scan", "tracker_bilanz", "bt_lesen",
            "simulieren",
        )
    }
}

package de.ble1st.vigil.debug

import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.Meldezwaenge
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.laufzeit.melder.Meldehindernis
import de.ble1st.vigil.laufzeit.melder.Meldezwang

/**
 * **Nur Debug-Build – I-3 (Feature-Test 1, 1.1.1): Grenze der Mitteilungen.** Am Emulator entstehen 50 offene
 * Mitteilungen nur über viele verschiedene Sachen (ein wiederholtes `simulieren` derselben Art ersetzt dieselbe
 * Mitteilung, eine Flut über die Pipeline faltet der Flutschutz). Über den [WaechterDebugReceiver], auf dem Strang:
 *
 * * `mitteilungen_test --ei anzahl <n> [--es stufe WARNUNG|GEFAHR] [--ei ab <k>] [--ez reaktion true] [--es zwinge
 *   kanal_stumm|app_aus|grenze|aus] [--es kanal warnungen|gefahr]` – `n` verschiedene Meldungen „Schutz weicht vom
 *   Soll ab“ (Sache `debug_mitteilung_<k…>`) durch den **echten** Melder (Grenze, Sammelmitteilung, Extras); ohne
 *   `reaktion` direkt am Melder (kein Protokoll), mit `reaktion` über die echte Reaktion `MELDEN` (Protokollzeile
 *   `REAKTION` „SOLL_ABWEICHUNG: MELDEN – …“; Pipeline, Entprellung und Flutschutz bleiben außen vor). Loggt je
 *   Ausgang die Zahl und danach den Stand ([de.ble1st.vigil.laufzeit.melder.Melder.aktivStand]);
 * * **I-3c (Feature-Test 2, 1.1.2):** `--es zwinge <grund>` setzt **vor** den Meldungen ein vorgetäuschtes Hindernis
 *   ([Meldezwaenge], bleibt bis `--es zwinge aus` oder zum Prozess-Neustart): `kanal_stumm` (Kanal [Meldekanal]
 *   `--es kanal`, Standard `warnungen`), `app_aus` (Benachrichtigungen der App aus / Recht fehlt), `grenze` (Grenze
 *   der Mitteilungen erreicht). Der Melder behandelt es wie ein echtes – „MELDEN – Mitteilung nicht angezeigt: …“,
 *   Ausfall „Benachrichtigungen“, Probe im 6-h-Lauf und bei `lauf --es id MELDER`. `--ei anzahl 0` setzt nur;
 *   **K-2 (Feature-Test 3, 1.1.3):** mehrere zugleich mit Komma (`--es zwinge kanal_stumm,app_aus`, `--es kanal
 *   gefahr,warnungen`) – etwa beide Kanäle stumm;
 * * `mitteilungen_lesen` – nur den Stand: aktive Mitteilungen laut Buch je Art und Kanal, Zahl in den
 *   Sammelmitteilungen, Androids Liste (samt zurückgestellter „Geister“, U-2) und das Hindernis.
 */
internal class MelderDebugBefehle(private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "mitteilungen_test" -> test(i)
            "mitteilungen_lesen" -> Log.i(TAG, "mitteilungen_lesen: ${d.melder.aktivStand()}")
        }
    }

    private fun test(i: Intent) {
        i.getStringExtra("zwinge")?.let { zwingen(it, i.getStringExtra("kanal")) }
        val n = i.getIntExtra("anzahl", ANZAHL)
        val ab = i.getIntExtra("ab", 1)
        val stufe = Meldestufe.valueOf(i.getStringExtra("stufe")?.uppercase() ?: Meldestufe.WARNUNG.name)
        val reaktion = i.getBooleanExtra("reaktion", false)
        val ausgaenge = (ab until ab + n).map { k ->
            val e = Ereignis(
                Ereignisart.SOLL_ABWEICHUNG, d.uhr.wandMs(), d.uhr.laufMs(), Waechter.SOLL_ABGLEICH.titel,
                mapOf(IDS to "debug_mitteilung_$k"), stufe,
            )
            if (reaktion) {
                d.reaktionen.reagieren(e, gefaltet = false).joinToString { "${it.befehl.aktion}: ${it.text}" }
            } else {
                d.melder.melden(e, stufe).toString()
            }
        }
        val je = ausgaenge.groupingBy { it }.eachCount()
        Log.i(TAG, "mitteilungen_test $n × $stufe (ab $ab, reaktion=$reaktion): $je; ${d.melder.aktivStand()}")
    }

    /** I-3c: das vorgetäuschte Hindernis setzen bzw. mit `aus` aufheben; K-2: mehrere mit Komma. */
    private fun zwingen(grund: String, kanal: String?) {
        val kanaele = kanal.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { id ->
            requireNotNull(Meldekanal.entries.firstOrNull { it.id == id }) { "--es kanal $id unbekannt" }
        }.toSet().ifEmpty { setOf(Meldekanal.WARNUNGEN) }
        Meldezwaenge.jetzt = if (grund == AUS) {
            null
        } else {
            val h = grund.split(',').map { it.trim() }.map { g ->
                requireNotNull(Meldehindernis.zu(g)) { "--es zwinge $g unbekannt – $GRUENDE" }
            }.toSet()
            Meldezwang(h, kanaele)
        }
        Log.i(TAG, "mitteilungen_test zwinge=$grund: ${Meldezwaenge.jetzt ?: "kein Hindernis (echte Prüfung)"}")
    }

    companion object {
        private const val TAG = "VigilDebug"
        private const val ANZAHL = 60
        private const val AUS = "aus"
        private const val GRUENDE = "kanal_stumm | app_aus | grenze (mehrere mit Komma) | aus"
        val BEFEHLE: Set<String> = setOf("mitteilungen_test", "mitteilungen_lesen")
    }
}

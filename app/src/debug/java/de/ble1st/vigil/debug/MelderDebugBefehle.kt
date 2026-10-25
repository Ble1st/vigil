package de.ble1st.vigil.debug

import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.waechter.Waechter

/**
 * **Nur Debug-Build – I-3 (Feature-Test 1, 1.1.1): Grenze der Mitteilungen.** Am Emulator entstehen 50 offene
 * Mitteilungen nur über viele verschiedene Sachen (ein wiederholtes `simulieren` derselben Art ersetzt dieselbe
 * Mitteilung, eine Flut über die Pipeline faltet der Flutschutz). Über den [WaechterDebugReceiver], auf dem Strang:
 *
 * * `mitteilungen_test --ei anzahl <n> [--es stufe WARNUNG|GEFAHR] [--ei ab <k>] [--ez reaktion true]` – `n`
 *   verschiedene Meldungen „Schutz weicht vom Soll ab“ (Sache `debug_mitteilung_<k…>`) durch den **echten** Melder
 *   (Grenze, Sammelmitteilung, Extras); ohne `reaktion` direkt am Melder (kein Protokoll), mit `reaktion` über die
 *   echte Reaktion `MELDEN` (Protokollzeile `REAKTION` „SOLL_ABWEICHUNG: MELDEN – …“; Pipeline, Entprellung und
 *   Flutschutz bleiben außen vor). Loggt je Ausgang die Zahl und danach den Stand ([Melder.aktivStand]);
 * * `mitteilungen_lesen` – nur den Stand: aktive Mitteilungen je Art und Kanal, Zahl in den Sammelmitteilungen.
 */
internal class MelderDebugBefehle(private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        when (befehl) {
            "mitteilungen_test" -> test(i)
            "mitteilungen_lesen" -> Log.i(TAG, "mitteilungen_lesen: ${d.melder.aktivStand()}")
        }
    }

    private fun test(i: Intent) {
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

    companion object {
        private const val TAG = "VigilDebug"
        private const val ANZAHL = 60
        val BEFEHLE: Set<String> = setOf("mitteilungen_test", "mitteilungen_lesen")
    }
}

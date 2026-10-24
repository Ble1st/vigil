package de.ble1st.vigil.debug

import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.kern.waechter.Rufabo
import de.ble1st.vigil.kern.waechter.RufumleitungBewerter
import de.ble1st.vigil.kern.waechter.RufumleitungWaechter
import de.ble1st.vigil.kern.waechter.Rufumleitungslage
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.waechter.RufumleitungLeser

/**
 * **Nur Debug-Build – F-Rufumleitung (1.1.0)**: am Emulator gibt es keinen echten Auslöser ohne Telefon-App (die
 * Testkarten verbieten den Dialer), also simulieren diese Befehle den Indikator. Über den [WaechterDebugReceiver],
 * auf dem Strang:
 *
 * * `rufumleitung_test --ei slot <1|2> --ez an <true|false> [--ez gesperrt true|false] [--ez neu true]
 *   [--ez sofort true]` – der **echte** Wächter mit einer synthetischen Lage: die echten Abos (falls vorhanden), der
 *   Slot mit dem gewünschten Indikator (ohne SIM im Slot ein Abo `debug-<slot>`), `gesperrt` sonst wie gelesen,
 *   `neu` = ein neues Abo (neue SIM/eSIM), `sofort` = „aus“ ohne die 5 min Ruhe. Ereignis, Benachrichtigung,
 *   Protokoll und Grundlinie sind echt;
 * * `rufumleitung_signal --ei slot <n> --ez an <b>` – ein Rückruf in die echte Wache (nur ein aktiver Slot), danach
 *   läuft alles wie bei Android: Signal nach 5 s, Leser (echter Sperrzustand), Wächter;
 * * `rufumleitung_lesen` – Wache (angemeldet, Rückrufe, Werte), Lage des Lesers und Grundlinie.
 */
internal class RufumleitungDebugBefehle(private val context: Context, private val d: Dienste) {
    fun ausfuehren(befehl: String, i: Intent) {
        val slot = i.getIntExtra("slot", 1)
        when (befehl) {
            "rufumleitung_test" -> test(slot, i)
            "rufumleitung_signal" -> signal(slot, i.getBooleanExtra("an", true))
            "rufumleitung_lesen" -> lesen()
        }
    }

    private fun waechter(): RufumleitungWaechter =
        checkNotNull(d.waechter.lauf(Waechter.RUFUMLEITUNG) as? RufumleitungWaechter) { "nicht verdrahtet" }

    private fun test(slot: Int, i: Intent) {
        val an = i.getBooleanExtra("an", true)
        val echt = RufumleitungLeser(context, d.rufumleitung::abos).lesen()
        val jetzt = d.uhr.laufMs()
        val vorhanden = echt?.abos?.firstOrNull { it.slot == slot - 1 }
        val schluessel = when {
            i.getBooleanExtra("neu", false) -> "debug-neu-$slot-${d.uhr.wandMs()}"
            else -> vorhanden?.schluessel ?: "debug-$slot"
        }
        val seit = if (!an && i.getBooleanExtra("sofort", false)) jetzt - RufumleitungBewerter.ENTWARNUNG_MS else jetzt
        val abo = Rufabo(schluessel, slot - 1, an, seit, bereit = true)
        val andere = echt?.abos.orEmpty().filter { it.schluessel != schluessel && it.slot != slot - 1 }
        val gesperrt = if (i.hasExtra("gesperrt")) i.getBooleanExtra("gesperrt", false) else echt?.gesperrt
        val lage = Rufumleitungslage(andere + abo, gesperrt)
        val b = waechter().pruefen(lage)
        Log.i(TAG, "rufumleitung_test slot=$slot an=$an gesperrt=$gesperrt abo=$schluessel: ${b.text} " +
            "ereignisse=${b.ereignisse} ausfall=${b.ausfall ?: "-"}")
    }

    private fun signal(slot: Int, an: Boolean) {
        val abo = d.rufumleitung.abos()?.firstOrNull { it.slot == slot - 1 }
        if (abo == null) {
            Log.w(TAG, "rufumleitung_signal: kein aktives Abo in Slot $slot (${d.rufumleitung})")
            return
        }
        d.rufumleitung.indikator(abo.schluessel, abo.slot, an)
        Log.i(TAG, "rufumleitung_signal slot=$slot an=$an abo=${abo.schluessel}: Signal in 5 s")
    }

    private fun lesen() {
        val lage = RufumleitungLeser(context, d.rufumleitung::abos).lesen()
        val g = d.daten.grundlinien.lesen().von(Waechter.RUFUMLEITUNG)
        Log.i(TAG, "rufumleitung_lesen: ${d.rufumleitung}; lage=${lage ?: "nicht lesbar"}; grundlinie=${g?.namen}")
    }

    companion object {
        private const val TAG = "VigilDebug"

        val BEFEHLE: Set<String> = setOf("rufumleitung_test", "rufumleitung_signal", "rufumleitung_lesen")
    }
}

package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Dienste
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.IDS
import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.waechter.Waechter
import java.time.Instant

/**
 * **Nur Debug-Build** (Plan §6.4 Regel 8): Laufzeit-Befehle für den Emulatortest M4 (V-M4-09, Melder, Gesundheit).
 * Geschützt mit `android.permission.DUMP` (nur die adb-Shell). Alles läuft auf dem Strang der App (`goAsync`).
 *
 * `adb shell am broadcast -n de.ble1st.vigil/.debug.LaufzeitDebugReceiver --es befehl <befehl> [Extras]`:
 * * `sechs_stunden` – 6-h-Lauf jetzt (Soll-Abgleich, Kettenprüfung, Flutschutz);
 * * `boot` [`--es anlass Neustart|App-Update`] – Boot-Abgleich jetzt, je Schritt eine Zeile;
 * * `kette_pruefen` – nur die Kettenprüfung (#22);
 * * `melder_test --es stufe GEFAHR|WARNUNG|HINWEIS` – eine Testmeldung direkt an den Melder (HINWEIS postet nichts);
 * * `gesundheit` – Tabelle der Wächter-Gesundheit;
 * * `signale` – Zähler des Verteilers (Signale, erzeugte Ereignisarten);
 * * `abweichung_simulieren --es id <katalogId>` – setzt die Maßnahme **am Kern vorbei** aus (Restriktion bzw.
 *   Gerätemerker; nur hier, nie in `src/main`) und startet danach den 6-h-Lauf (V-M4-09).
 */
class LaufzeitDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val d = (context.applicationContext as VigilApplication).dienste
        val befehl = intent.getStringExtra("befehl").orEmpty()
        val wert = intent.getStringExtra("stufe") ?: intent.getStringExtra("id") ?: intent.getStringExtra("anlass")
        d.strang.einreihen {
            runCatching { ausfuehren(d, befehl, wert) }
                .onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    private fun ausfuehren(d: Dienste, befehl: String, wert: String?) {
        val l = d.laufzeit
        when (befehl) {
            "sechs_stunden" -> Log.i(TAG, "sechs_stunden: ${l.sechsStunden()}")
            "boot" -> {
                Log.i(TAG, "boot: ${l.boot(wert ?: "Neustart")}")
                l.letzterBoot.forEach { a ->
                    val text = a.ergebnis.getOrElse { "GESCHEITERT ${it.javaClass.simpleName}: ${it.message}" }
                    Log.i(TAG, "boot schritt ${a.name}: $text")
                }
            }
            "kette_pruefen" -> Log.i(TAG, "kette_pruefen: ${l.ablaeufe.takt.kette.laufen()}")
            "melder_test" -> melderTest(d, wert)
            "gesundheit" -> gesundheit(d)
            "signale" -> {
                val v = l.verteiler
                Log.i(TAG, "signale: ${v.signalzaehler()} ereignisse=${v.ereigniszaehler()}")
            }
            "abweichung_simulieren" -> abweichung(d, wert)
            else -> Log.w(TAG, "unbekannter Befehl „$befehl“ – $BEFEHLE")
        }
    }

    private fun melderTest(d: Dienste, wert: String?) {
        val stufe = runCatching { Meldestufe.valueOf(wert ?: "WARNUNG") }.getOrDefault(Meldestufe.WARNUNG)
        val vorher = d.melder.zaehler()
        val e = Ereignis(
            Ereignisart.SOLL_ABWEICHUNG,
            d.uhr.wandMs(),
            d.uhr.laufMs(),
            "Debug-Test",
            mapOf(IDS to "test"),
            stufe,
        )
        d.melder.melden(e, stufe)
        val kanal = Meldekanal.fuer(stufe)
        val gepostet = (d.melder.zaehler()[kanal] ?: 0) > (vorher[kanal] ?: 0)
        val k = kanal?.id ?: "keiner"
        Log.i(TAG, "melder_test stufe=$stufe kanal=$k gepostet=$gepostet zaehler=${d.melder.zaehler()}")
    }

    private fun gesundheit(d: Dienste) {
        val s = d.gesundheit.stand()
        Waechter.entries.forEach { w ->
            val e = s.von(w)
            Log.i(
                TAG,
                "gesundheit ${w.name} letzterLauf=${zeit(e.letzterLaufWandMs)} " +
                    "letzterErfolg=${zeit(e.letzterErfolgWandMs)} ausfall=${e.ausfall ?: "-"} " +
                    "seit=${zeit(e.ausfallSeitWandMs)} gemeldet=${e.gemeldet ?: "-"}",
            )
        }
    }

    private fun abweichung(d: Dienste, wert: String?) {
        val id = KatalogId(requireNotNull(wert) { "--es id <katalogId> fehlt" })
        val m = requireNotNull(d.massnahmen.finde(id)) { "keine Maßnahme für $id" }
        val r = m.setzen(false)
        val ok = if (r.isSuccess) "ok" else "FEHLER"
        Log.i(TAG, "abweichung_simulieren $id: am Kern vorbei aus $ok ist=${m.ist()}")
        Log.i(TAG, "sechs_stunden: ${d.laufzeit.sechsStunden()}")
        Log.i(TAG, "abweichung_simulieren $id danach ist=${m.ist()}")
    }

    private fun zeit(ms: Long?): String = ms?.let { Instant.ofEpochMilli(it).toString() } ?: "-"

    private companion object {
        const val TAG = "VigilDebug"
        const val BEFEHLE =
            "sechs_stunden | boot | kette_pruefen | melder_test | gesundheit | signale | abweichung_simulieren"
    }
}

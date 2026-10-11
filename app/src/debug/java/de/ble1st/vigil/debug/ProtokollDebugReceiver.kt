package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.daten.Daten
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.daten.schluessel.BiometrieSchluessel
import de.ble1st.vigil.daten.schluessel.KeystorePfeffer
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenpruefung
import kotlin.concurrent.thread

/**
 * **Nur Debug** (`app/src/debug`): Protokoll-Hilfe für den Emulatortest V-M2-01 („Kette nach `emu kill` =
 * Abbruch statt Bruch“). Ausgaben per `adb logcat -s VigilDebug:I`. Befehle (`--es befehl …`):
 *
 * * `anhaengen` – `--ei anzahl N` (1…10 000) Zeilen anhängen, `--ei pause_ms P` (0…1 000) zwischen den Zeilen
 *   (damit `emu kill` mitten in eine Folge fällt); Fortschritt alle 100 Zeilen. Mit `--ez kopf_ueberspringen true`
 *   (M2-Befund 1) wird die **letzte** Zeile verkettet angehängt, der Kettenkopf aber **nicht** nachgezogen – genau
 *   der Zustand nach einem Abbruch zwischen Zeile und Kopf (`pruefen` zeigt sofort `Abbruch`). Danach sofort
 *   `am force-stop` + `am start`: Der Start meldet `Abbruch(…) → Intakt(…)` und schreibt die Zustandszeile (jede
 *   andere Protokollzeile vorher zöge den Kopf nach).
 * * `pruefen` – Kettenprüfung der Datei, wie sie liegt (nichts wird verändert).
 * * `start` – die Startroutine `DatenStart.pruefen()`: prüfen, bei Abbruch Ende bereinigen, Kopf nachziehen,
 *   Abbruch vermerken.
 * * `kuerzen` – `--ei behalten K` (Standard 10): Kürzung mit verkettetem Vermerk.
 * * `schluessel` – Sicherheitsstufe (TEE/STRONGBOX/SOFTWARE) von `vigil_protokoll_sig` (E-45), des alten
 *   `vigil_protokoll_mac` (vor E-45) und `vigil_pin_pfeffer`, dazu `vigil_biometrie`, falls vorhanden
 *   (E-45: SOFTWARE ist am Emulator erwartet, am Core-M6 muss TEE stehen).
 *
 * Geschützt mit `android.permission.DUMP` (hat nur die adb-Shell). Die `Daten`-Instanz ist die der App
 * (`VigilApplication.dienste`), damit die Sperren der Dateien gelten; die Arbeit läuft mit `goAsync` auf einem
 * eigenen Faden (`anhaengen` mit Pausen soll den Strang der App nicht blockieren).
 */
class ProtokollDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val app = context.applicationContext
        val befehl = intent.getStringExtra(BEFEHL).orEmpty()
        val anzahl = intent.getIntExtra("anzahl", 1).coerceIn(1, HOECHST_ANZAHL)
        val pause = intent.getIntExtra("pause_ms", 0).coerceIn(0, HOECHST_PAUSE_MS).toLong()
        val behalten = intent.getIntExtra("behalten", STANDARD_BEHALTEN).coerceAtLeast(1)
        val ohneKopf = intent.getBooleanExtra("kopf_ueberspringen", false)
        thread(name = "VigilDebugProtokoll") {
            runCatching { ausfuehren(app, befehl, Folge(anzahl, pause, ohneKopf), behalten) }
                .onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    /** Parameter von `anhaengen`. */
    private class Folge(val anzahl: Int, val pause: Long, val ohneKopf: Boolean)

    private fun ausfuehren(context: Context, befehl: String, folge: Folge, behalten: Int) {
        val d = daten(context)
        when (befehl) {
            "anhaengen" -> if (folge.ohneKopf) ohneKopf(d, folge) else anhaengen(d, folge.anzahl, folge.pause)
            "pruefen" -> Log.i(TAG, "pruefen: befund=${d.protokoll.pruefen()} ${lage(d)}")
            "start" -> {
                val b = d.start.pruefen()
                Log.i(
                    TAG,
                    "start: vorher=${b.vorher} nachher=${b.nachher} ende=${b.ende} " +
                        "kopfNachgezogen=${b.kopfNachgezogen} ereignis=${b.ereignis?.art} " +
                        "ausfall=${b.ausfall?.text} vermerk=${b.vermerk != null} ${lage(d)}",
                )
            }
            "kuerzen" -> {
                val r = d.protokoll.kuerzen(behalten)
                Log.i(TAG, "kuerzen($behalten): $r befund=${d.protokoll.pruefen()} ${lage(d)}")
            }
            "schluessel" -> {
                d.protokoll.schluessel.signieren(byteArrayOf(0))
                d.pfeffer.hmac(byteArrayOf(0))?.fill(0)
                val quelle = AndroidSchluesselquelle(context)
                val namen = listOf(
                    KeystoreProtokollSchluessel.ALIAS,
                    KeystoreProtokollSchluessel.ALIAS_ALT,
                    KeystorePfeffer.ALIAS,
                ) + listOfNotNull(BiometrieSchluessel.ALIAS.takeIf { d.biometrie.vorhanden() })
                Log.i(TAG, "schluessel: " + namen.joinToString(" ") { "$it stufe=${quelle.stufe(it)}" })
            }
            else -> Log.i(
                TAG, "unbekannter Befehl „$befehl“ – anhaengen | pruefen | start | kuerzen | schluessel",
            )
        }
    }

    private fun anhaengen(d: Daten, anzahl: Int, pause: Long) {
        var ok = 0
        for (i in 1..anzahl) {
            val e = Eintraege.text(Eintragstyp.BERICHT, UHR.wandMs(), UHR.laufMs(), "Debug-Zeile $i/$anzahl")
            val r = d.protokoll.eintragen(e)
            if (r.isFailure) {
                Log.e(TAG, "anhaengen: Zeile $i gescheitert: ${r.exceptionOrNull()?.javaClass?.simpleName}")
                break
            }
            ok++
            if (ok % FORTSCHRITT == 0) Log.i(TAG, "anhaengen: $ok/$anzahl")
            if (pause > 0) Thread.sleep(pause)
        }
        Log.i(TAG, "anhaengen: fertig ok=$ok/$anzahl ${lage(d)}")
    }

    /**
     * M2-Befund 1: die ersten `anzahl − 1` Zeilen normal, die **letzte ohne** den Kopf nachzuziehen – genau der
     * Zustand nach einem Abbruch zwischen Zeile und Kopf (die Prüfung erkennt „Abbruch“ nur, wenn der Kopf genau
     * eine Zeile zurückliegt; mehr fehlende Köpfe wären ein Bruch).
     */
    private fun ohneKopf(d: Daten, f: Folge) {
        if (f.anzahl > 1) anhaengen(d, f.anzahl - 1, f.pause)
        val datei = d.protokollDatei
        val kopf = Kettenpruefung.kopfNachziehen(
            datei.zeilen().lastOrNull { it.isNotEmpty() },
            datei.kopf() ?: Kettenkopf.LEER,
            d.protokoll.schluessel,
        )
        val e = Eintraege.text(Eintragstyp.BERICHT, UHR.wandMs(), UHR.laufMs(), "Debug-Zeile ohne Kopf")
        val z = Kette.anhaengen(kopf, e, d.protokoll.schluessel)
        val ok = z != null && datei.anhaengen(Kette.text(z)).isSuccess
        Log.i(
            TAG,
            "anhaengen ohne Kopf: letzte Zeile ok=$ok ${lage(d)} befund=${d.protokoll.pruefen()} " +
                "– jetzt am force-stop + am start",
        )
    }

    private fun lage(d: Daten): String =
        "zeilen=${d.protokollDatei.zeilen().size} kopf=${d.protokollDatei.kopf()?.n} bytes=${d.protokollDatei.laenge()}"

    private companion object {
        const val TAG = "VigilDebug"
        const val BEFEHL = "befehl"
        const val HOECHST_ANZAHL = 10_000
        const val HOECHST_PAUSE_MS = 1_000
        const val STANDARD_BEHALTEN = 10
        const val FORTSCHRITT = 100

        val UHR: Uhr = object : Uhr {
            override fun wandMs(): Long = System.currentTimeMillis()

            override fun laufMs(): Long = SystemClock.elapsedRealtime()
        }

        /** Die eine `Daten`-Instanz des Prozesses (aus den Dienste, M2 Dl. 2). */
        fun daten(context: Context): Daten = (context.applicationContext as VigilApplication).dienste.daten
    }
}

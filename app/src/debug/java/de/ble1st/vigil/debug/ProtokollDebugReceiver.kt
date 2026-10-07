package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import de.ble1st.vigil.daten.Daten
import de.ble1st.vigil.daten.DatenOrte
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import kotlin.concurrent.thread

/**
 * **Nur Debug** (`app/src/debug`): Protokoll-Hilfe für den Emulatortest V-M2-01 („Kette nach `emu kill` =
 * Abbruch statt Bruch“). Ausgaben per `adb logcat -s VigilDebug:I`. Befehle (`--es befehl …`):
 *
 * * `anhaengen` – `--ei anzahl N` (1…10 000) Zeilen anhängen, `--ei pause_ms P` (0…1 000) zwischen den Zeilen
 *   (damit `emu kill` mitten in eine Folge fällt); Fortschritt alle 100 Zeilen.
 * * `pruefen` – Kettenprüfung der Datei, wie sie liegt (nichts wird verändert).
 * * `start` – die Startroutine `DatenStart.pruefen()`: prüfen, bei Abbruch Ende bereinigen, Kopf nachziehen,
 *   Abbruch vermerken.
 * * `kuerzen` – `--ei behalten K` (Standard 10): Kürzung mit verkettetem Vermerk.
 * * `schluessel` – Sicherheitsstufe des Protokollschlüssels im AndroidKeyStore (TEE/STRONGBOX).
 *
 * Geschützt mit `android.permission.DUMP` (hat nur die adb-Shell). Eine `Daten`-Instanz je Prozess, damit die
 * Sperren der Dateien gelten; die Arbeit läuft mit `goAsync` auf einem eigenen Faden.
 */
class ProtokollDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val app = context.applicationContext
        val befehl = intent.getStringExtra(BEFEHL).orEmpty()
        val anzahl = intent.getIntExtra("anzahl", 1).coerceIn(1, HOECHST_ANZAHL)
        val pause = intent.getIntExtra("pause_ms", 0).coerceIn(0, HOECHST_PAUSE_MS).toLong()
        val behalten = intent.getIntExtra("behalten", STANDARD_BEHALTEN).coerceAtLeast(1)
        thread(name = "VigilDebugProtokoll") {
            runCatching { ausfuehren(app, befehl, anzahl, pause, behalten) }
                .onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    private fun ausfuehren(context: Context, befehl: String, anzahl: Int, pause: Long, behalten: Int) {
        val d = daten(context)
        when (befehl) {
            "anhaengen" -> anhaengen(d, anzahl, pause)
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
                d.protokoll.schluessel.mac(byteArrayOf(0))
                val stufe = AndroidSchluesselquelle(context).stufe(KeystoreProtokollSchluessel.ALIAS)
                Log.i(TAG, "schluessel: ${KeystoreProtokollSchluessel.ALIAS} stufe=$stufe")
            }
            else -> Log.i(TAG, "unbekannter Befehl „$befehl“ – anhaengen | pruefen | start | kuerzen | schluessel")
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

        @Volatile
        private var instanz: Daten? = null

        @Synchronized
        fun daten(context: Context): Daten = instanz ?: Daten(
            DatenOrte.aus(context),
            AndroidSchluesselquelle(context),
            UHR,
        ) { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).toLong() }
            .also { instanz = it }
    }
}

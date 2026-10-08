package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.Fensterregeln
import de.ble1st.vigil.VigilApplication
import java.io.File

/**
 * **Nur Debug** (`app/src/debug`): Hilfen für den Emulatortest der Oberfläche (M3). Ausgabe per
 * `adb logcat -s VigilDebug:I`. Befehle (`--es befehl …`):
 *
 * * `bildschirmschutz` – `--ez an false` schaltet FLAG_SECURE **global** für Fotos ab (alle Activities und Dialoge,
 *   E-50), `--ez an true` wieder an (Standard: an, wie im Release). Wirkt beim nächsten Öffnen bzw. Fortsetzen einer
 *   Seite (Home + App) und für jeden danach geöffneten Dialog.
 * * `export` – derselbe einfache Export wie der Einführungsschritt (E-46), aber ohne SAF-Dialog in
 *   `/sdcard/Android/data/de.ble1st.vigil/files/vigil-protokoll-debug.zip` (per `adb pull`); setzt
 *   `letzterExportWandMs` und schreibt die Zeile SICHERHEIT „Export geschrieben …“.
 * * `stand` – Einführungs- und Nachweisstand ohne Geheimnisse (PIN gesetzt, Codes übrig, notiert, Export, Stufe,
 *   abgeschlossen, Sperre, Biometrie-Schlüssel).
 *
 * Geschützt mit `android.permission.DUMP` (hat nur die adb-Shell); Arbeit auf dem Strang der App.
 */
class OberflaecheDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val app = context.applicationContext
        val d = (app as VigilApplication).dienste
        val befehl = intent.getStringExtra("befehl").orEmpty()
        val an = intent.getBooleanExtra("an", true)
        d.strang.einreihen {
            runCatching {
                when (befehl) {
                    "bildschirmschutz" -> {
                        val marke = File(app.filesDir, Fensterregeln.MARKE)
                        if (an) marke.delete() else marke.parentFile?.mkdirs().also { marke.createNewFile() }
                        Log.i(TAG, "bildschirmschutz: an=${Fensterregeln.bildschirmschutz(app)}")
                    }
                    "export" -> {
                        val ziel = File(app.getExternalFilesDir(null), "vigil-protokoll-debug.zip")
                        val ok = d.exportieren { ziel.outputStream() }
                        Log.i(TAG, "export: ok=$ok datei=${ziel.absolutePath} bytes=${ziel.length()} " +
                            "letzterExportWandMs=${d.daten.export.letzterExportWandMs()}")
                    }
                    "stand" -> {
                        val pin = d.daten.pin.lesen().getOrNull()
                        val einf = runCatching { d.daten.einfuehrung.lesen() }.getOrNull()
                        val soll = runCatching { d.daten.soll.lesen() }.getOrNull()
                        Log.i(
                            TAG,
                            "stand: pinGesetzt=${pin?.pin != null} codesUebrig=${pin?.codes?.uebrig} " +
                                "codesNotiert=${einf?.codesNotiert} export=${d.daten.export.letzterExportWandMs()} " +
                                "stufe=${soll?.wahl?.stufe} sollIds=${soll?.ids?.size} offen=${soll?.offen?.size} " +
                                "einfuehrungOffenSoll=${soll?.einfuehrungOffen} abgeschlossen=${einf?.abgeschlossen} " +
                                "sperreRestMs=${d.nachweis.lage().sperreRestMs} " +
                                "biometrieSchluessel=${d.daten.biometrie.vorhanden()} " +
                                "frisch=${d.frischePin.nochFrisch()} " +
                                "aus=${soll?.wahl?.aus?.sorted()} zusatz=${soll?.wahl?.zusatz} " +
                                "debuggingImSoll=${soll?.ids?.any { it.wert == "debugging" }} " +
                                "hinweise=${d.daten.oberflaeche.hinweise()}",
                        )
                    }
                    "werte" -> Log.i(
                        TAG,
                        "werte: ${runCatching { d.daten.werte.lesen() }.getOrElse { "nicht lesbar" }} " +
                            "geraet: starkeAuthMs=${runCatching { d.zugriff.starkeAuthMs() }.getOrNull()} " +
                            "sperrzeitMs=${runCatching { d.zugriff.sperrzeitMs() }.getOrNull()} " +
                            "komplexitaet=${runCatching { d.zugriff.komplexitaet() }.getOrNull()} " +
                            "update=${runCatching { d.zugriff.updatevorgabe() }.getOrNull()}",
                    )
                    else -> Log.i(TAG, "unbekannter Befehl „$befehl“ – bildschirmschutz | export | stand | werte")
                }
            }.onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    private companion object {
        const val TAG = "VigilDebug"
    }
}

package de.ble1st.vigil.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.ble1st.vigil.VigilApplication
import de.ble1st.vigil.daten.export.Exportleser
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.daten.schluessel.KeystoreProtokollSchluessel
import de.ble1st.vigil.kern.bericht.Erinnerungsstand
import de.ble1st.vigil.kern.bericht.Exporterinnerung
import de.ble1st.vigil.kern.bericht.Exportlage
import de.ble1st.vigil.kern.protokoll.Exportformat
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * **Nur Debug** (`app/src/debug`, M6 Dl. 2): Export ohne SAF, Manipulation, Prüfung, Schlüsselverlust, Erinnerung.
 * `adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.ExportDebugReceiver --es befehl …`, Ausgabe
 * `adb logcat -d -s VigilDebug:I Vigil:I`. Dateien unter `files/` (App-intern; `--es datei` = Name dort).
 *
 * * `export_debug` – signierter Export nach `files/vigil-export-debug.zip` (setzt `letzterExportWandMs`, Zeile).
 * * `export_manipulieren --es datei <name>` – Kopie `files/<name>-manipuliert.zip` mit **einem** veränderten Byte
 *   in einer Protokollzeile (Mitte der Datei; Manifest und Signatur bleiben) – V-M6-05.
 * * `export_pruefen --es datei <name>` – Prüfung wie die Seite ExportPruefen (nur lesen), Ergebnis ins Log.
 * * `schluessel_verlust_simulieren` – löscht `vigil_protokoll_sig` und den alten `vigil_protokoll_mac`
 *   (**nur Debug**): danach ist das Protokoll nicht prüfbar und nicht schreibbar, bis zum E-38/E-45-Ausweg
 *   auf der Seite Export (Wort + PIN).
 * * `export_erinnerung --ez faellig true` – synthetische Erinnerung über den echten Melder (Kanal `bericht`); ohne
 *   `faellig` der echte Lauf (`erinnerungPruefen`).
 *
 * Seit M6 Dl. 3 zusätzlich [BerichtDebugBefehle] (Wochenbericht, Ausweg-Bewerter, Netzprotokoll), seit M7 Dl. 1
 * [BetriebDebugBefehle] (Selbstupdate, Selbstprüfung, Prozessenden, Backup, Selbstschutz), seit 0.9.7
 * [AnzeigeDebugBefehle] (`anzeige_setzen`, `anzeige_lesen`: Organisationsname und Sperrbildschirm-Text).
 *
 * Geschützt mit `android.permission.DUMP` (nur die adb-Shell); Arbeit auf dem Strang der App.
 */
class ExportDebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ende = goAsync()
        val app = context.applicationContext
        val d = (app as VigilApplication).dienste
        val befehl = intent.getStringExtra("befehl").orEmpty()
        val datei = intent.getStringExtra("datei") ?: STANDARD
        val m6 = BerichtDebugBefehle(app, d)
        val m7 = BetriebDebugBefehle(app, d)
        val m8 = AnzeigeDebugBefehle(d)
        d.strang.einreihen {
            runCatching {
                when (befehl) {
                    in m6.befehle -> m6.ausfuehren(befehl, intent)
                    in m7.befehle -> m7.ausfuehren(befehl, intent)
                    in m8.befehle -> m8.ausfuehren(befehl, intent)
                    "export_debug" -> {
                        val ziel = File(app.filesDir, STANDARD)
                        val ok = d.exportieren { ziel.outputStream() }
                        Log.i(TAG, "export_debug: ok=$ok datei=${ziel.absolutePath} bytes=${ziel.length()} " +
                            "bericht=${d.export.letzterBericht}")
                    }
                    "export_manipulieren" -> manipulieren(File(app.filesDir, datei))
                    "export_pruefen" -> {
                        val b = d.export.pruefen { File(app.filesDir, datei).inputStream() }
                        Log.i(TAG, "export_pruefen $datei: " + (b?.let {
                            "urteil=${it.urteil} signatur=${it.signatur} kette=${it.kette} " +
                                "mitSignatur=${it.mitSignatur} " +
                                "praefix=${it.praefix} zeilen=${it.zeilen} dateifehler=${it.dateifehler} " +
                                "archive=${it.archive}"
                        } ?: "nicht lesbar"))
                    }
                    "schluessel_verlust_simulieren" -> {
                        val quelle = AndroidSchluesselquelle(app)
                        quelle.loeschen(KeystoreProtokollSchluessel.ALIAS)
                        quelle.loeschen(KeystoreProtokollSchluessel.ALIAS_ALT)
                        Log.i(TAG, "schluessel_verlust_simulieren: Signatur- und HMAC-Schlüssel gelöscht; " +
                            "noetig=${d.export.schluesselFehlt()} kette=${d.daten.protokoll.pruefen()}")
                    }
                    "export_erinnerung" -> if (intent.getBooleanExtra("faellig", false)) {
                        val l = Exportlage(null, d.uhr.wandMs(), null, 0)
                        val melden = Exporterinnerung.melden(l, Erinnerungsstand())
                        d.melder.berichten("Protokoll exportieren (Debug)", Exporterinnerung.text(l), "Export")
                        Log.i(TAG, "export_erinnerung: synthetisch melden=$melden kanal=bericht")
                    } else {
                        Log.i(TAG, "export_erinnerung: ${d.export.erinnerungPruefen()} lage=${d.export.exportlage()}")
                    }
                    else -> Log.i(TAG, "unbekannter Befehl „$befehl“ – export_debug | export_manipulieren | " +
                        "export_pruefen | schluessel_verlust_simulieren | export_erinnerung | " +
                        (m6.befehle + m7.befehle + m8.befehle).joinToString(" | "))
                }
            }.onFailure { Log.e(TAG, "$befehl: Fehler ${it.javaClass.simpleName}: ${it.message}") }
            ende.finish()
        }
    }

    /** Ein Byte in der Mitte von `protokoll.jsonl` ändern (kein Zeilenende), Rest unverändert neu packen. */
    private fun manipulieren(quelle: File) {
        val dateien = quelle.inputStream().use { Exportleser.lesen(it) }.getOrThrow().toMutableMap()
        val roh = dateien.getValue(Exportformat.PROTOKOLL).copyOf()
        val i = (roh.size / 2 until roh.size).first { roh[it] in 'a'.code.toByte()..'y'.code.toByte() }
        roh[i] = (roh[i] + 1).toByte()
        dateien[Exportformat.PROTOKOLL] = roh
        val aus = ByteArrayOutputStream()
        ZipOutputStream(aus).use { z ->
            dateien.forEach { (n, b) ->
                z.putNextEntry(ZipEntry(n))
                z.write(b)
                z.closeEntry()
            }
        }
        val ziel = File(quelle.parentFile, quelle.name.removeSuffix(".zip") + "-manipuliert.zip")
        ziel.writeBytes(aus.toByteArray())
        Log.i(
            TAG,
            "export_manipulieren: Byte $i von ${roh.size} in ${Exportformat.PROTOKOLL} geändert → ${ziel.name}",
        )
    }

    private companion object {
        const val TAG = "VigilDebug"
        const val STANDARD = "vigil-export-debug.zip"
    }
}
